package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.screen.dom.ElementAttributes;
import com.iafenvoy.apricityscreens.screen.widget.InputPolicy;
import com.iafenvoy.apricityscreens.screen.widget.NativeControls;
import com.sighs.apricityui.behavior.ScrollModel;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.util.*;

import static org.lwjgl.glfw.GLFW.*;

final class PageInput {
    private final Document doc;
    private final Screen screen;
    private final PageVisit visit;
    private final List<Element> formControls = new ArrayList<>();
    private final Set<Element> masked = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Element, String> defaults = new IdentityHashMap<>();
    private NativeControls controls;
    private final PageRuntime runtime;
    private final Map<String, String> vars;
    private final Map<String, double[]> offsets;
    private final Map<String, String> inputs;
    private final List<Element> fields = new ArrayList<>();
    private final Map<String, Element> regions = new LinkedHashMap<>();
    private final Map<Element, Integer> fades = new LinkedHashMap<>();
    private final List<Element> tabs = new ArrayList<>();
    private final Map<Element, Long> manual = new IdentityHashMap<>();
    private final Map<Element, Double> previous = new IdentityHashMap<>();
    private final Map<Element, double[]> transforms = new IdentityHashMap<>();
    private long last = System.nanoTime();
    private Element pressed, drag, focus;
    private double startX, startY;
    private boolean restored;
    private int capturedButtons;
    Element hover;

    PageInput(Document doc, PageRuntime runtime, Map<String, String> vars, Screen screen) {
        this.doc = doc;
        this.screen = screen;
        this.runtime = runtime;
        this.vars = vars;
        this.visit = PageVisit.of(screen);
        this.offsets = this.visit.offsets;
        this.inputs = this.visit.inputs;
        for (Element e : doc.getElements()) {
            if (editor(e) || "button".equalsIgnoreCase(e.tagName)) this.formControls.add(e);
            if (this.fields.size() < 128 && editor(e)
                    && !"password".equalsIgnoreCase(e.getAttribute("type"))
                    && !"file".equalsIgnoreCase(e.getAttribute("type"))) {
                this.fields.add(e);
                this.defaults.put(e, checkable(e) ? Boolean.toString(e.isChecked()) : Objects.requireNonNullElse(e.getValue(), ""));
                String saved = e.id == null || e.id.isBlank() ? null : this.inputs.get(e.id);
                if (saved != null) {
                    if (checkable(e)) e.setChecked(Boolean.parseBoolean(saved));
                    else e.setValue(saved);
                }
            }
            for (String event : List.of("input", "focus", "blur", "change")) {
                if (e.hasAttribute("data-" + event) && !(event.equals("change") && e.hasAttribute("data-observe")))
                    e.addEventListener(event, ev -> {
                        if (ev.target == e && this.allowed(e)) runtime.event(e, event, false);
                    });
            }
            if (e.hasAttribute("data-scroll")) {
                this.regions.put(e.getAttribute("data-scroll"), e);
                String tint = e.getAttribute("data-edge-fade");
                if (tint != null && tint.matches("#[0-9a-fA-F]{6}"))
                    this.fades.put(e, Integer.parseInt(tint.substring(1), 16));
            }
            if (order(e) >= 0) {
                if (e.hasAttribute("data-click") && !e.hasAttribute("tabindex") && !e.canFocus())
                    e.setAttribute("tabindex", "0");
                this.tabs.add(e);
            }
        }
        this.tabs.sort(Comparator.comparingInt(PageInput::order));
        runtime.attach(this);
        this.syncDisabled();
    }

    boolean resized() {
        return this.visit.resized(this.screen.width, this.screen.height);
    }

    void bind(NativeControls controls) {
        this.controls = controls;
    }

    private static int order(Element e) {
        boolean implicit = e.hasAttribute("data-click") || e.hasAttribute("data-activate")
                || e.hasAttribute("data-action") || editor(e) || "button".equalsIgnoreCase(e.tagName);
        return InputPolicy.order(e.getAttribute("tabindex"), implicit);
    }

    static boolean focusable(Element e) {
        return e != null && (order(e) >= 0 || e.hasAttribute("tabindex"));
    }

    void syncDisabled() {
        for (Element field : this.formControls) {
            if (this.runtime.blocked(field)) {
                if (!field.hasAttribute("disabled")) {
                    this.masked.add(field);
                    field.setDisabled(true);
                }
            } else if (this.masked.remove(field)) field.setDisabled(false);
        }
    }

    private static boolean editor(Element e) {
        return e != null && ("input".equalsIgnoreCase(e.tagName) || "textarea".equalsIgnoreCase(e.tagName) || "select".equalsIgnoreCase(e.tagName));
    }

    void reset() {
        this.visit.focusedId = null;
        this.inputs.clear();
        this.offsets.clear();
        this.previous.clear();
        this.manual.clear();
        this.restored = true;
        this.pressed = this.drag = this.focus = null;
        this.doc.clearFocus();
        for (Element field : this.fields) {
            String value = this.defaults.get(field);
            if (checkable(field)) field.setChecked(Boolean.parseBoolean(value));
            else field.setValue(value);
        }
        this.regions.values().forEach(region -> region.scrollTo(0, 0));
    }

    private static boolean checkable(Element e) {
        String type = e.getAttribute("type");
        return "checkbox".equalsIgnoreCase(type) || "radio".equalsIgnoreCase(type);
    }

    private boolean allowed(Element e) {
        Element modal = this.runtime.modal();
        return e != null && e.isConnected() && !e.isDisabled() && (modal == null || modal == e || modal.contains(e)) && this.runtime.enabled(e);
    }

    private Element hit(double x, double y) {
        Element e = this.doc.hitTest(this.doc.guiToDocumentPosition(new Position(x, y)));
        return this.allowed(e) ? e : null;
    }

    private static Element ancestor(Element e, String attr) {
        while (e != null && !e.hasAttribute(attr)) e = e.parentElement;
        return e;
    }

    private boolean fire(Element e, String type, boolean trusted) {
        Element target = ancestor(e, "data-" + type);
        if (target == null && type.equals("activate")) target = ancestor(e, "data-click");
        return this.allowed(target) && this.runtime.event(target, type, trusted);
    }

    boolean press(double x, double y, int button, boolean twice) {
        boolean captured = this.modal();
        Element e = this.hit(x, y);
        this.pressed = e;
        this.drag = null;
        if (button == 0) {
            this.drag = ancestor(e, "data-draggable");
            if (this.drag == null) this.drag = ancestor(e, "data-entity");
            if (!this.allowed(this.drag)) this.drag = null;
            if (this.drag != null) {
                Position pos = this.doc.guiToDocumentPosition(new Position(x, y));
                double[] delta = this.transforms.computeIfAbsent(this.drag, k -> new double[2]);
                this.startX = pos.x - delta[0];
                this.startY = pos.y - delta[1];
            }
            this.focus = e;
            while (this.focus != null && order(this.focus) < 0 && !this.focus.hasAttribute("tabindex"))
                this.focus = this.focus.parentElement;
            if (!this.allowed(this.focus)) this.focus = null;
            if (this.focus != null && !this.focus.hasAttribute("data-action")) {
                if (this.screen.getFocused() != null) this.screen.setFocused(null);
                if (this.doc.getFocusedElement() != this.focus) this.doc.setFocusedElement(this.focus);
            } else if (this.doc.getFocusedElement() != null) this.doc.clearFocus();
        }
        boolean used = this.fire(e, "press", false);
        if (button == 1) used |= this.fire(e, "right", true);
        if (button == 0) used |= twice && this.fire(e, "double", true) || this.fire(e, "click", true);
        captured |= used || this.drag != null || this.modal();
        if (button >= 0 && button < Integer.SIZE) {
            if (captured) this.capturedButtons |= 1 << button;
            else this.capturedButtons &= ~(1 << button);
        }
        return captured;
    }

    boolean release(double x, double y, int button) {
        Element e = this.pressed;
        this.pressed = this.drag = null;
        boolean captured = button >= 0 && button < Integer.SIZE && (this.capturedButtons & (1 << button)) != 0;
        if (captured) this.capturedButtons &= ~(1 << button);
        return this.allowed(e) && this.fire(e, "release", false) || captured || this.modal();
    }

    boolean modal() {
        return this.runtime.modal() != null;
    }

    boolean manual(double x, double y) {
        Element e = ancestor(this.hit(x, y), "data-scroll");
        if (e != null) this.manual.put(e, System.nanoTime() + 3_000_000_000L);
        return e != null || this.modal();
    }

    private Element currentFocus() {
        Element active = this.doc.getFocusedElement();
        if (active != null && !this.allowed(active)) {
            this.doc.clearFocus();
            active = null;
        }
        if (active != null) return active;
        if (this.screen.getFocused() != null && this.controls != null && !this.modal()) {
            for (Element e : this.tabs) if (this.controls.widget(e) == this.screen.getFocused()) return e;
        }
        return null;
    }

    private boolean tab(int modifiers) {
        boolean reverse = (modifiers & GLFW_MOD_SHIFT) != 0;
        int i = this.tabs.indexOf(this.currentFocus());
        for (int n = 0; n < this.tabs.size(); n++) {
            i = InputPolicy.nextIndex(i, this.tabs.size(), reverse);
            Element e = this.tabs.get(i);
            if (!this.allowed(e)) continue;
            Element.DOMRect box = e.getBoundingClientRect();
            if (box.width <= 0 || box.height <= 0) continue;
            if (e.hasAttribute("data-action")) {
                AbstractWidget widget = this.controls == null ? null : this.controls.widget(e);
                if (this.modal() || widget == null || !widget.active || !widget.visible) continue;
                this.doc.clearFocus();
                this.screen.setFocused(widget);
            } else {
                if (this.screen.getFocused() != null) this.screen.setFocused(null);
                if (this.doc.getFocusedElement() != e) this.doc.setFocusedElement(e);
            }
            this.focus = e;
            this.reveal(e);
            return true;
        }
        return this.modal();
    }

    boolean key(int code, int modifiers) {
        if (code == GLFW_KEY_ESCAPE) return this.runtime.dismiss();
        if (code == GLFW_KEY_TAB) return this.tab(modifiers);
        this.focus = this.currentFocus();
        if (editor(this.focus)) return this.modal();
        if (this.focus != null && this.focus.hasAttribute("data-action"))
            return this.modal() || !this.allowed(this.focus);
        if (code == GLFW_KEY_ENTER || code == GLFW_KEY_KP_ENTER || code == GLFW_KEY_SPACE) {
            return this.fire(this.focus, "activate", true) || this.modal();
        }
        Element region = ancestor(this.hover, "data-scroll");
        if (!this.allowed(region)) region = ancestor(this.focus, "data-scroll");
        if (!this.allowed(region)) {
            for (Element candidate : this.regions.values())
                if (this.allowed(candidate)) {
                    region = candidate;
                    break;
                }
        }
        if (this.allowed(region)) {
            boolean horizontal = "x".equals(region.getAttribute("data-axis"));
            Element.DOMRect box = region.getBoundingClientRect();
            switch (code) {
                case GLFW_KEY_HOME, GLFW_KEY_END -> {
                    double end = code == GLFW_KEY_HOME ? 0 : ScrollModel.scrollLimit(region, horizontal);
                    if (horizontal) region.setScrollLeft(end);
                    else region.setScrollTop(end);
                }
                case GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN -> {
                    int direction = code == GLFW_KEY_PAGE_UP ? -1 : 1;
                    region.scrollBy(horizontal ? direction * box.width : 0, horizontal ? 0 : direction * box.height);
                }
                case GLFW_KEY_UP -> region.scrollBy(0, -16);
                case GLFW_KEY_DOWN -> region.scrollBy(0, 16);
                case GLFW_KEY_LEFT -> region.scrollBy(-16, 0);
                case GLFW_KEY_RIGHT -> region.scrollBy(16, 0);
                default -> {
                    return this.runtime.modal() != null;
                }
            }
            this.manual.put(region, System.nanoTime() + 3_000_000_000L);
            return true;
        }
        return this.runtime.modal() != null;
    }

    private boolean reveal(Element e) {
        if (!this.allowed(e)) return false;
        boolean found = false;
        double dx = 0, dy = 0;
        Element.DOMRect box = e.getBoundingClientRect();
        for (Element r = e.parentElement; r != null; r = r.parentElement) {
            if (!r.hasAttribute("data-scroll") || !this.allowed(r)) continue;
            Element.DOMRect port = r.getBoundingClientRect();
            double x = InputPolicy.revealDelta(box.left - dx, box.right - dx, port.left, port.right);
            double y = InputPolicy.revealDelta(box.top - dy, box.bottom - dy, port.top, port.bottom);
            if (x != 0 || y != 0) r.scrollBy(x, y);
            dx += x;
            dy += y;
            this.manual.put(r, System.nanoTime() + 3_000_000_000L);
            found = true;
        }
        if (!found) {
            for (Element r = e.parentElement; r != null; r = r.parentElement) {
                if (!this.allowed(r) || ScrollModel.scrollLimit(r, false) <= 0 && ScrollModel.scrollLimit(r, true) <= 0)
                    continue;
                Element.DOMRect port = r.getBoundingClientRect();
                r.scrollBy(InputPolicy.revealDelta(box.left, box.right, port.left, port.right),
                        InputPolicy.revealDelta(box.top, box.bottom, port.top, port.bottom));
                return true;
            }
        }
        return found;
    }

    boolean scroll(String name, String value) {
        if (name.equals("scroll_element")) return this.reveal(this.doc.getElementById(value));
        String[] args = value.split(",", -1);
        Element e = this.regions.get(args[0]);
        if (!this.allowed(e) || args.length != 3) return false;
        double x, y;
        try {
            x = Double.parseDouble(args[1]);
            y = Double.parseDouble(args[2]);
        } catch (NumberFormatException invalid) {
            return false;
        }
        if (!Double.isFinite(x) || !Double.isFinite(y)) return false;
        e.scrollTo(x, y);
        this.manual.put(e, System.nanoTime() + 3_000_000_000L);
        return true;
    }

    void update(int x, int y) {
        this.syncDisabled();
        if (!this.restored && this.visit.focusedId != null && this.doc.getFocusedElement() == null && this.screen.getFocused() == null) {
            Element saved = this.doc.getElementById(this.visit.focusedId);
            if (this.allowed(saved) && focusable(saved) && !saved.hasAttribute("data-action"))
                this.doc.setFocusedElement(saved);
        }
        if (this.drag != null && !this.allowed(this.drag)) this.drag = null;
        if (this.pressed != null && !this.allowed(this.pressed)) this.pressed = null;
        if (this.doc.getFocusedElement() != null && !this.allowed(this.doc.getFocusedElement())) this.doc.clearFocus();
        Element target = this.hit(x, y);
        if (target != this.hover) {
            if (ancestor(this.hover, "data-leave") != ancestor(target, "data-leave"))
                this.fire(this.hover, "leave", false);
            if (ancestor(this.hover, "data-enter") != ancestor(target, "data-enter")) this.fire(target, "enter", false);
            this.hover = target;
        }
        if (this.drag != null) {
            Position pos = this.doc.guiToDocumentPosition(new Position(x, y));
            double[] d = this.transforms.get(this.drag);
            d[0] = pos.x - this.startX;
            d[1] = pos.y - this.startY;
            if (this.drag.hasAttribute("data-entity")) {
                this.drag.setAttribute("data-yaw", Double.toString(d[0]));
                this.drag.setAttribute("data-pitch", Double.toString(d[1]));
            } else this.drag.setInlineStyleProperty("transform", "translate(" + d[0] + "px," + d[1] + "px)");
        }
        long now = System.nanoTime();
        double dt = Math.clamp((now - this.last) * 1e-9, 0, .1);
        this.last = now;
        for (Map.Entry<String, Element> entry : this.regions.entrySet()) {
            String id = entry.getKey();
            Element e = entry.getValue();
            if (!this.restored && this.offsets.containsKey(id)) {
                double[] saved = this.offsets.get(id);
                e.scrollTo(saved[0], saved[1]);
                this.manual.put(e, now + 3_000_000_000L);
            }
            boolean horizontal = "x".equals(e.getAttribute("data-axis"));
            double max = ScrollModel.scrollLimit(e, horizontal);
            double position = horizontal ? e.getScrollLeft() : e.getScrollTop();
            double progress = max <= 0 ? 1 : Math.clamp(position / max, 0, 1);
            Double old = this.previous.get(e);
            if (old == null || progress != old) {
                this.previous.put(e, progress);
                this.runtime.scroll(id, progress);
                double threshold = ElementAttributes.number(e, "data-threshold", 1);
                if (this.allowed(e) && InputPolicy.crossed(old, progress, threshold))
                    this.runtime.event(e, "at-scroll", false);
            }
            if (max <= 0 || !e.hasAttribute("data-auto-scroll") || ApricityScreens.REDUCE_MOTION.get()
                    || "true".equals(this.vars.get("paused")) || e.isScrollbarInteractionActive()
                    || this.manual.getOrDefault(e, 0L) > now || !this.allowed(e)
                    || ("true".equals(e.getAttribute("data-pause-hover")) && this.hover != null && (this.hover == e || e.contains(this.hover))))
                continue;
            double speed = ElementAttributes.number(e, "data-auto-scroll", 0);
            double next = (horizontal ? e.getTargetScrollLeft() : e.getTargetScrollTop()) + dt * speed;
            if ("true".equals(e.getAttribute("data-loop")) && (next > max || next < 0)) next = speed > 0 ? 0 : max;
            if (horizontal) e.setScrollLeft(next);
            else e.setScrollTop(next);
        }
        this.restored = true;
    }

    void edges(GuiGraphicsExtractor graphics) {
        if (this.fades.isEmpty()) return;
        graphics.nextStratum();
        for (Map.Entry<Element, Integer> entry : this.fades.entrySet()) {
            Element e = entry.getKey();
            if (!this.allowed(e) || !e.hasVerticalScrollRange()) continue;
            Element.DOMRect rect = e.getBoundingClientRect();
            Position start = this.doc.documentToGuiPosition(new Position(rect.left, rect.top));
            Position end = this.doc.documentToGuiPosition(new Position(rect.right, rect.bottom));
            int left = (int) start.x, right = (int) end.x, top = (int) start.y, bottom = (int) end.y;
            int height = Math.min((bottom - top) / 3, (int) ElementAttributes.number(e, "data-edge-size", 12));
            if (height < 1) continue;
            int rgb = entry.getValue();
            if (e.getScrollTop() > 0)
                graphics.fillGradient(left, top, right, top + height, 0xff000000 | rgb, rgb);
            if (e.getScrollTop() < ScrollModel.scrollLimit(e, false))
                graphics.fillGradient(left, bottom - height, right, bottom, rgb, 0xff000000 | rgb);
        }
    }

    void save() {
        Element current = this.doc.getFocusedElement();
        this.visit.focusedId = current == null || "password".equalsIgnoreCase(current.getAttribute("type")) ? null : current.id;
        for (Element field : this.masked) field.setDisabled(false);
        this.masked.clear();
        this.inputs.clear();
        for (Element field : this.fields) {
            String value = checkable(field) ? Boolean.toString(field.isChecked()) : field.getValue();
            if (field.id != null && !field.id.isBlank() && value != null && value.length() <= 2048)
                this.inputs.put(field.id, value);
        }
        this.offsets.clear();
        this.regions.forEach((id, e) -> this.offsets.put(id, new double[]{e.getScrollLeft(), e.getScrollTop()}));
    }

    String debug(int x, int y) {
        StringBuilder b = new StringBuilder("focus " + label(this.doc.getFocusedElement()) + " hit ");
        Element target = this.doc.hitTest(this.doc.guiToDocumentPosition(new Position(x, y)));
        Element origin = ancestor(target, "data-as-origin");
        if (origin != null) b.append("source=").append(origin.getAttribute("data-as-origin")).append(' ');
        for (Element e = target; e != null; e = e.parentElement) {
            Element.DOMRect r = e.getBoundingClientRect();
            b.append(label(e)).append('[').append((int) r.left).append(',').append((int) r.top).append(' ')
                    .append((int) r.width).append('x').append((int) r.height).append("] ");
        }
        this.regions.forEach((id, e) -> b.append(id).append('=').append((int) e.getScrollTop()).append('/').append((int) e.scrollHeight));
        return b.toString();
    }

    private static String label(Element e) {
        return e == null ? "-" : e.tagName + (e.id == null ? "" : "#" + e.id);
    }
}
