package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.PageExtensions;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.resource.PackLinks;
import com.iafenvoy.apricityscreens.runtime.action.ActionQueue;
import com.iafenvoy.apricityscreens.runtime.action.DetachedClose;
import com.iafenvoy.apricityscreens.runtime.value.PageValues;
import com.iafenvoy.apricityscreens.runtime.value.Requirements;
import com.iafenvoy.apricityscreens.screen.dom.ElementAttributes;
import com.iafenvoy.apricityscreens.screen.widget.NativeControls;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

import java.net.URI;
import java.util.*;
import java.util.function.BiFunction;

/**
 * The lifetime of a runtime never exceeds that of its AUI document.
 */
final class PageRuntime implements ActionQueue.Target, NativeControls.Access {
    private static final Set<String> EDITABLE = Set.of("input", "textarea", "select");
    private static final Set<String> VARIABLE_ACTIONS = Set.of("set", "compute", "toggle", "unset", "add", "subtract",
            "multiply", "divide", "list_set", "list_insert", "list_replace", "list_remove", "list_clear");
    private final Document document;
    private PageInput input;
    private final Screen screen;
    private final Object level = Minecraft.getInstance().level;
    private final Identifier page;
    private final PageValues values;
    private final Map<String, String> variables;
    private final Requirements requirements;
    private final ActionQueue actions = new ActionQueue(this, ScreenRouter::defer);
    private final PageAudio audio;
    private final BiFunction<String, String, Boolean> host;
    private final Map<Element, String> observations = new LinkedHashMap<>();
    private final Map<String, List<Element>> animations = new HashMap<>();
    private final Map<String, List<Element>> layouts = new HashMap<>();
    private final Set<String> layoutDefaults = new HashSet<>();
    private final Set<String> inactiveLayouts = new HashSet<>();
    private final long tickInterval;
    private long nextTick;
    private final List<Element> reactive = new ArrayList<>();
    private final List<Identifier> watched = new ArrayList<>();
    private long seenRevision = ScreenBindings.revision();
    private final Map<Element, String> hidden = new IdentityHashMap<>();
    private final Set<Element> disabled = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Deque<Popup> popups = new ArrayDeque<>();
    private final boolean opening;
    private boolean loaded, closing, tabChanged, rebuilding, resumed;
    private long retryRebuild;
    private long nextUpdate;
    private String lastError = "-", lastBinding = "-", lastCondition = "-";

    PageRuntime(Document doc, Screen screen, Identifier page, Map<String, String> vars, Map<String, String> session,
                Screen parent, BiFunction<String, String, Boolean> host) {
        this.document = doc;
        this.screen = screen;
        this.page = page;
        this.host = host;
        this.audio = new PageAudio(page.getNamespace());
        this.variables = vars;
        this.values = new PageValues(screen, parent, page, vars, session);
        this.values.attach(doc, this::enabled, this::read);
        this.requirements = new Requirements(this::read, () -> this.values.context(false));
        this.opening = vars.putIfAbsent("__mounted", "true") == null;
        this.tickInterval = doc.body.hasAttribute("data-tick") ? (long) Math.clamp(
                ElementAttributes.number(doc.body, "data-interval-ms", 1000), 50, 10000) * 1_000_000L : 0;
        this.nextTick = System.nanoTime() + this.tickInterval;
        String watch = doc.body.getAttribute("data-watch");
        if (watch != null) {
            for (String key : watch.split(",", 17)) {
                Identifier id = Identifier.tryParse(key.trim());
                if (id != null && this.watched.size() < 16) this.watched.add(id);
            }
        }
        for (Element element : doc.getElements()) {
            if (element.hasAttribute("data-animation-group"))
                this.animations.computeIfAbsent(element.getAttribute("data-animation-group"), ignored -> new ArrayList<>()).add(element);
            if (element.hasAttribute("data-layout")) {
                String key = element.getAttribute("data-layout");
                if (!key.matches("[a-zA-Z0-9_.-]{1,64}") || element.hasAttribute("data-popup")
                        || element.hasAttribute("data-if"))
                    throw new IllegalArgumentException("Invalid data-layout " + key);
                this.layouts.computeIfAbsent(key, ignored -> new ArrayList<>()).add(element);
                if ("false".equals(element.getAttribute("data-layout-enabled"))) this.inactiveLayouts.add(key);
            }
            if (element.hasAttribute("data-observe") && element.hasAttribute("data-change")) {
                if (this.observations.size() >= 64) throw new IllegalArgumentException("Too many observers");
                this.observations.put(element, null);
            }
            if (element.hasAttribute("title") && !element.hasAttribute("data-tooltip"))
                element.setAttribute("data-tooltip", element.getAttribute("title"));
            if (element.hasAttribute("data-as-link")) {
                element.setAttribute("data-click", PackLinks.action(element.getAttribute("data-as-link")));
                if (!element.hasAttribute("role")) element.setAttribute("role", "link");
            }
            if (element.hasAttribute("data-bind") || element.hasAttribute("data-if") ||
                    element.hasAttribute("data-enabled") || element.hasAttribute("data-class-if") ||
                    element.hasAttribute("data-bind-value") || element.hasAttribute("data-bind-checked") ||
                    element.hasAttribute("data-bind-progress") || element.hasAttribute("data-bind-src"))
                this.reactive.add(element);
            if (element.hasAttribute("data-popup")) this.display(element, false);
        }
        this.layoutDefaults.addAll(this.inactiveLayouts);
        for (String key : this.inactiveLayouts) this.layouts.get(key).forEach(node -> this.display(node, false));
    }

    static boolean allowed(Screen screen, Screen parent, Map<String, String> vars, String condition) {
        try {
            Identifier page = screen instanceof ResourceScreen s ? s.definition.theme().rule().page() : null;
            PageValues values = new PageValues(screen, parent, page, vars, screen instanceof ResourceScreen s ? s.session : Map.of());
            return new Requirements(values::read, () -> values.context(false)).allowed(condition);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @Override
    public boolean allowed(String condition) {
        if (condition == null) return true;
        try {
            boolean result = this.requirements.allowed(condition);
            this.lastCondition = condition + "=" + result;
            return result;
        } catch (RuntimeException failure) {
            this.error(this.document.body, "condition", failure.getMessage());
            return false;
        }
    }

    void scroll(String id, double progress) {
        this.values.scroll(id, progress);
    }

    private String read(String key) {
        if (key.equals("screen:resource_progress"))
            return Minecraft.getInstance().getOverlay() instanceof LoadingOverlay
                    ? Integer.toString(ResourceProgressDispatch.percent()) : "";
        if (key.startsWith("layout:")) return Boolean.toString(this.layouts.containsKey(key.substring(7))
                && !this.inactiveLayouts.contains(key.substring(7)));
        if (key.startsWith("animation_paused:")) {
            List<Element> group = this.animations.get(key.substring("animation_paused:".length()));
            return Boolean.toString(group != null && "paused".equals(group.getFirst().getStyle().animationPlayState));
        }
        if (key.startsWith("music:")) return this.audio.read(key.substring(6));
        if (key.startsWith("visible:"))
            return Boolean.toString(this.visible(this.document.getElementById(key.substring(8))));
        return this.values.read(key);
    }

    void update() {
        if (this.closing) return;
        if (Minecraft.getInstance().level != this.level) {
            this.actions.clear();
            return;
        }
        long now = System.nanoTime();
        this.values.tick(now);
        this.actions.update(now);
        if (!this.resumed) {
            this.resumed = true;
            this.actions.emit(this.document.body, this.opening ? "open" : "resume", false);
        }
        if (this.input != null && this.input.resized()) this.actions.emit(this.document.body, "resize", false);
        if (!this.loaded && Minecraft.getInstance().getOverlay() == null) {
            this.loaded = true;
            this.actions.emit(this.document.body, "loaded", false);
        }
        if (this.tabChanged) {
            this.tabChanged = false;
            this.actions.emit(this.document.body, "tab", false);
        }
        if (now < this.nextUpdate) return;
        this.nextUpdate = now + 50_000_000L;
        if (this.loaded && this.screen == Minecraft.getInstance().screen && Minecraft.getInstance().getOverlay() == null) {
            if (this.tickInterval != 0 && now >= this.nextTick) {
                this.nextTick = now + this.tickInterval;
                this.event(this.document.body, "tick", false);
            }
            for (Map.Entry<Element, String> entry : this.observations.entrySet()) {
                Element element = entry.getKey();
                try {
                    String value = this.read(element.getAttribute("data-observe"));
                    String last = entry.setValue(value);
                    if (last != null && !value.equals(last)) this.event(element, "change", false);
                } catch (RuntimeException failure) {
                    this.error(element, "data-observe", failure.getMessage());
                }
            }
        }
        if (this.retryRebuild != 0 && now >= this.retryRebuild) this.requestRebuild();
        if (!this.watched.isEmpty() && this.seenRevision != ScreenBindings.revision()) {
            for (Identifier id : this.watched) {
                if (ScreenBindings.revision(id) > this.seenRevision) {
                    this.requestRebuild();
                    break;
                }
            }
            this.seenRevision = ScreenBindings.revision();
        }
        for (Element element : this.reactive) {
            try {
                this.update(element);
            } catch (RuntimeException failure) {
                this.error(element, "binding", failure.getMessage());
            }
        }
    }

    private void requestRebuild() {
        if (this.rebuilding || this.closing || this.input == null) return;
        this.rebuilding = this.host.apply("watch_refresh", "");
        this.retryRebuild = this.rebuilding ? 0 : System.nanoTime() + 250_000_000L;
    }

    void rebuildRejected() {
        this.rebuilding = false;
        this.retryRebuild = System.nanoTime() + 250_000_000L;
    }

    void attach(PageInput input) {
        this.input = input;
    }

    boolean refresh(String id) {
        Element root = this.document.getElementById(id);
        if (root == null || !root.isConnected()) return false;
        this.values.invalidate();
        for (Element node : this.reactive)
            if (node == root || root.contains(node)) this.update(node);
        return true;
    }

    private void update(Element element) {
        String condition = element.getAttribute("data-if");
        if (condition != null && !element.hasAttribute("data-popup")) this.display(element, this.allowed(condition));
        condition = element.getAttribute("data-enabled");
        if (condition != null) {
            boolean enabled = this.allowed(condition);
            if (enabled ? this.disabled.remove(element) : this.disabled.add(element))
                element.setAttribute("aria-disabled", Boolean.toString(!enabled));
        }
        condition = element.getAttribute("data-class-if");
        if (condition != null) {
            String token = Objects.requireNonNullElse(element.getAttribute("data-class"), "active");
            boolean active = this.allowed(condition);
            if (element.getClassList().contains(token) != active) element.getClassList().toggle(token, active);
        }
        String key = element.getAttribute("data-bind");
        if (key != null) {
            String text = this.read(key);
            if (text.isEmpty()) text = Objects.requireNonNullElse(element.getAttribute("data-default"), "");
            if (!text.equals(element.getTextContent())) {
                element.setTextContent(text);
                this.lastBinding = key + "=" + text.substring(0, Math.min(48, text.length()));
            }
        }
        key = element.getAttribute("data-bind-value");
        if (key != null && element != this.document.getFocusedElement() && !"password".equalsIgnoreCase(element.getAttribute("type"))
                && EDITABLE.contains(element.tagName.toLowerCase(Locale.ROOT))) {
            String value = this.read(key);
            if (value.length() <= 2048 && !value.equals(element.getValue())) element.setValue(value);
        }
        key = element.getAttribute("data-bind-checked");
        if (key != null && "input".equalsIgnoreCase(element.tagName)) {
            boolean checked = Requirements.truth(this.read(key));
            if (checked != element.isChecked()) element.setChecked(checked);
        }
        key = element.getAttribute("data-bind-progress");
        if (key != null) {
            String value = this.read(key);
            double limit = ElementAttributes.number(element, "max", 100);
            double current = value.isBlank() ? 0 : Double.parseDouble(value);
            if (limit <= 0 || !Double.isFinite(current)) throw new IllegalArgumentException("Invalid progress");
            String width = Math.clamp(current / limit, 0, 1) * 100 + "%";
            if (!width.equals(element.getInlineStylePropertyValue("width")))
                element.setInlineStyleProperty("width", width);
        }
        key = element.getAttribute("data-bind-src");
        if (key != null && "texture".equalsIgnoreCase(element.tagName)) {
            String image = this.read(key);
            if (image.contains(":") && Identifier.tryParse(image) != null && !image.contains("..") &&
                    !image.startsWith("http:") && !image.startsWith("https:") && !image.startsWith("file:") &&
                    !image.contains("//") && !image.equals(element.getAttribute("src")))
                element.setAttribute("src", image);
        }
    }

    @Override
    public boolean visible(Element element) {
        if (element == null) return false;
        for (Element e = element; e != null; e = e.parentElement)
            if (this.hidden.containsKey(e) || !e.isVisible || "none".equals(e.getStyle().display)) return false;
        return true;
    }

    boolean blocked(Element element) {
        if (!this.visible(element)) return true;
        Element modal = this.modal();
        for (Element e = element; e != null; e = e.parentElement)
            if (this.disabled.contains(e)) return true;
        return modal != null && modal != element && !modal.contains(element);
    }

    @Override
    public boolean enabled(Element element) {
        if (this.blocked(element) || element.isDisabled()) return false;
        for (Element e = element; e != null; e = e.parentElement)
            if (e.hasAttribute("disabled")) return false;
        return true;
    }

    boolean event(Element element, String event, boolean trusted) {
        if (this.closing || element == null || !this.enabled(element) || Minecraft.getInstance().screen != this.screen)
            return false;
        boolean gesture = trusted && switch (event) {
            case "click", "right", "double", "activate" -> true;
            default -> false;
        };
        for (Element e = element; e != null; e = e.parentElement) {
            if (this.actions.emit(e, event, gesture)) return true;
            if (e == this.modal() || !"click".equals(event) && !"activate".equals(event) && !"right".equals(event))
                break;
        }
        return false;
    }

    private void display(Element element, boolean show) {
        if (show) {
            String old = this.hidden.remove(element);
            if (old == null) return;
            if (old.isBlank()) element.removeInlineStyleProperty("display");
            else element.setInlineStyleProperty("display", old);
        } else if (!this.hidden.containsKey(element)) {
            String old = Objects.requireNonNullElse(element.getInlineStylePropertyValue("display"), "");
            if ("none".equals(old) || element.hasAttribute("data-display"))
                old = Objects.requireNonNullElse(element.getAttribute("data-display"), "block");
            this.hidden.put(element, old);
            element.setInlineStyleProperty("display", "none");
        }
    }

    @Override
    public Element modal() {
        for (Popup popup : this.popups) if (popup.modal()) return popup.element();
        return null;
    }

    private boolean popup(String id) {
        Element node = this.document.getElementById(id);
        if (node == null || !node.hasAttribute("data-popup") || this.popups.size() >= 8 || !this.hidden.containsKey(node)
                || !this.allowed(node.getAttribute("data-if"))) return false;
        boolean modal = !"panel".equals(node.getAttribute("data-popup"));
        if (!modal && this.modal() != null) return false;
        this.popups.push(new Popup(node, this.document.getFocusedElement(), modal));
        if (modal) this.document.clearFocus();
        this.display(node, true);
        if (this.input != null) this.input.syncDisabled();
        return true;
    }

    boolean dismiss() {
        if (this.popups.isEmpty()) return false;
        Popup popup = this.popups.pop();
        this.display(popup.element(), false);
        if (this.input != null) this.input.syncDisabled();
        if (popup.modal()) {
            this.document.clearFocus();
            if (popup.previous() != null && this.enabled(popup.previous()))
                this.document.setFocusedElement(popup.previous());
        }
        return true;
    }

    @Override
    public boolean perform(Element source, ActionQueue.Step step, boolean trusted) {
        String name = step.action();
        String value = step.value();
        this.nextUpdate = 0;
        if (this.closing && !VARIABLE_ACTIONS.contains(name) && !name.equals("stop_music") && !name.equals("stop_sound"))
            return false;
        if (name.equals("set") && value.endsWith(",$checked") && "input".equalsIgnoreCase(source.tagName))
            value = value.substring(0, value.length() - 8) + source.isChecked();
        if (name.equals("set") && value.endsWith(",$input") && "password".equalsIgnoreCase(source.getAttribute("type")))
            return false;
        if (name.equals("set") && value.endsWith(",$input"))
            value = value.substring(0, value.length() - 6) + Objects.requireNonNullElse(source.getValue(), "");
        if (VARIABLE_ACTIONS.contains(name)) {
            String list = null;
            if ((name.startsWith("list_") || name.equals("unset") && value.startsWith("list:"))
                    && this.document.body.hasAttribute("data-watch-list")) {
                String key = value.split(",", 2)[0].trim();
                if (key.startsWith("list:")) key = key.substring(5);
                for (String watched : this.document.body.getAttribute("data-watch-list").split(",", 17))
                    if (watched.strip().equals(key)) {
                        list = "__list." + key;
                        break;
                    }
            }
            String before = list == null ? null : this.variables.get(list);
            boolean changed = this.values.change(name, value);
            if (changed && list != null && !Objects.equals(before, this.variables.get(list))) this.requestRebuild();
            return changed;
        }
        return switch (name) {
            case "open_screen", "close", "back", "root", "refresh" -> trusted && this.host.apply(name, value);
            case "scroll_to", "scroll_element" -> this.host.apply(name, value);
            case "popup" -> this.popup(value);
            case "dismiss" -> this.dismiss();
            case "copy" -> {
                if (!trusted) yield false;
                Minecraft.getInstance().keyboardHandler.setClipboard(value);
                yield true;
            }
            case "open_url" -> trusted && this.openLink(value);
            case "reset" -> {
                boolean hasLists = this.document.body.hasAttribute("data-watch-list")
                        && this.variables.keySet().stream().anyMatch(key -> key.startsWith("__list."));
                this.values.reset();
                if (hasLists) this.requestRebuild();
                this.inactiveLayouts.clear();
                this.inactiveLayouts.addAll(this.layoutDefaults);
                this.layouts.forEach((key, nodes) -> nodes.forEach(node -> this.display(node, !this.inactiveLayouts.contains(key))));
                if (this.input != null) this.input.reset();
                while (this.dismiss()) { /* Restore focus from the innermost popup first. */ }
                yield true;
            }
            case "enable_layout", "disable_layout", "toggle_layout" -> {
                List<Element> nodes = this.layouts.get(value);
                if (nodes == null) yield false;
                boolean show = name.equals("enable_layout") || name.equals("toggle_layout") && this.inactiveLayouts.contains(value);
                if (show) this.inactiveLayouts.remove(value);
                else this.inactiveLayouts.add(value);
                nodes.forEach(node -> this.display(node, show));
                yield true;
            }
            case "set_input" -> {
                String[] args = value.split(",", 2);
                Element target = this.document.getElementById(args[0]);
                if (args.length != 2 || !this.enabled(target) || !EDITABLE.contains(target.tagName.toLowerCase(Locale.ROOT)) || "password".equalsIgnoreCase(target.getAttribute("type")))
                    yield false;
                target.setValue(args[1]);
                yield true;
            }
            case "toast" -> trusted && PageNotice.show(this.page, value);
            case "focus" -> {
                Element target = this.document.getElementById(value);
                if (!this.enabled(target) || !PageInput.focusable(target)) yield false;
                this.document.setFocusedElement(target);
                yield this.document.getFocusedElement() == target;
            }
            case "show", "hide" -> {
                Element target = this.document.getElementById(value);
                if (target == null || target.hasAttribute("data-popup") || target.hasAttribute("data-layout"))
                    yield false;
                if (name.equals("show") && !this.hidden.containsKey(target) && "none".equals(target.getStyle().display))
                    this.hidden.put(target, Objects.requireNonNullElse(target.getAttribute("data-display"), "block"));
                this.display(target, name.equals("show"));
                yield true;
            }
            case "add_class", "remove_class", "toggle_class" -> {
                String[] args = value.split(",", 2);
                Element target = this.document.getElementById(args[0]);
                if (target == null || args.length != 2 || !args[1].strip().matches("[a-zA-Z_][a-zA-Z0-9_-]{0,63}"))
                    yield false;
                String token = args[1].strip();
                if (name.equals("toggle_class")) target.getClassList().toggle(token);
                else target.getClassList().toggle(token, name.equals("add_class"));
                yield true;
            }
            case "tab" -> {
                if (value.equals(this.values.read("screen:tab"))) yield true;
                this.tabChanged = this.values.change("set", "tab," + value);
                yield this.tabChanged;
            }
            case "update" -> {
                this.values.invalidate();
                yield true;
            }
            case "cancel_pending" -> {
                this.actions.cancelPending();
                yield true;
            }
            case "toggle_visible" -> {
                Element target = this.document.getElementById(value);
                if (target == null || target.hasAttribute("data-popup") || target.hasAttribute("data-layout"))
                    yield false;
                if (!this.hidden.containsKey(target) && "none".equals(target.getStyle().display))
                    this.hidden.put(target, Objects.requireNonNullElse(target.getAttribute("data-display"), "block"));
                this.display(target, this.hidden.containsKey(target));
                yield true;
            }
            case "pause_animation", "resume_animation", "reset_animation", "toggle_animation" -> {
                List<Element> group = this.animations.get(value);
                if (group == null || ApricityScreens.REDUCE_MOTION.get()) yield false;
                boolean pause = name.equals("pause_animation") || name.equals("toggle_animation")
                        && !"paused".equals(group.getFirst().getStyle().animationPlayState);
                for (Element target : group) {
                    if (name.equals("reset_animation")) target.removeInlineStyleProperty("animation-play-state");
                    else target.setInlineStyleProperty("animation-play-state", pause ? "paused" : "running");
                }
                yield true;
            }
            case "animate" -> {
                String[] args = value.split(",", 2);
                Element target = this.document.getElementById(args[0]);
                if (target == null || args.length != 2 || ApricityScreens.REDUCE_MOTION.get()) yield false;
                target.getClassList().toggle(args[1].trim());
                yield true;
            }
            case "sound", "stop_sound", "music", "stop_music", "next", "previous", "pause", "resume" ->
                    this.audio.perform(name, value, step.options());
            default ->
                    name.contains(":") && PageExtensions.invoke(Identifier.parse(name), this.values.context(trusted), value);
        };
    }

    static URI checkedLink(String value) {
        return PackLinks.https(value);
    }

    private boolean openLink(String value) {
        URI uri = checkedLink(value);
        Minecraft mc = Minecraft.getInstance();
        if (this.closing || mc.screen != this.screen || mc.level != this.level || mc.getOverlay() != null) return false;
        ScreenRouter.child(() -> ConfirmLinkScreen.confirmLinkNow(this.screen, uri, false));
        return mc.screen instanceof ConfirmLinkScreen;
    }

    @Override
    public void error(Element element, String field, String detail) {
        String message = this.page + " #" + element.id + " " + field + " " + detail;
        this.lastError = message.substring(0, Math.min(160, message.length()));
    }

    String debug() {
        return "action " + this.actions.status() + " condition " + this.lastCondition.substring(0, Math.min(96, this.lastCondition.length()))
                + "\nbind " + this.lastBinding + " error " + this.lastError;
    }

    Runnable detachClose() {
        return DetachedClose.capture(this.document.body.getAttribute("data-close"), this.values);
    }

    void close() {
        this.close(true);
    }

    void close(boolean finishVisit) {
        if (this.closing) return;
        this.closing = true;
        try {
            this.actions.emit(this.document.body, finishVisit ? "close" : "suspend", false);
        } finally {
            this.actions.clear();
            this.audio.close();
            this.popups.clear();
        }
    }

    private record Popup(Element element, Element previous, boolean modal) {
    }
}
