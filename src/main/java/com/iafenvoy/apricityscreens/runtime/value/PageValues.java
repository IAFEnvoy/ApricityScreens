package com.iafenvoy.apricityscreens.runtime.value;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;
import com.iafenvoy.apricityscreens.api.PageExtensions;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.client.ResourceScreen;
import com.iafenvoy.apricityscreens.client.ScreenRouter;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public final class PageValues {
    private static final Pattern KEY = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,63}");
    private final Map<Identifier, Sample> samples = new HashMap<>();
    private final Map<String, JsonElement> expressions = new HashMap<>();
    private final LocalLists lists;
    private final Screen screen, parent;
    private final Identifier page;
    private final Map<String, String> vars, session, defaults;
    private final String prefix;
    private PageQueries queries;
    private Function<String, String> host = this::read;
    private long revision;
    private long now;
    private final Map<String, Double> progress = new HashMap<>();

    public PageValues(Screen screen, Screen parent, Identifier page, Map<String, String> vars, Map<String, String> session) {
        this.screen = screen;
        this.parent = parent;
        this.page = page;
        this.vars = vars;
        this.lists = new LocalLists(vars);
        this.session = session;
        this.defaults = screen instanceof ResourceScreen resource ? resource.definition().defaults() : screen == null ? Map.copyOf(vars) : Map.of();
        this.prefix = page == null ? "" : page.getNamespace() + ":";
    }

    /**
     * Publishes the latest normalized scroll position for a named region.
     */
    public void scroll(String id, double value) {
        this.progress.put(id, value);
    }

    public void attach(Document document, Predicate<Element> enabled, Function<String, String> host) {
        this.queries = new PageQueries(document, this.screen, enabled);
        this.host = host;
    }

    public PageValues detached() {
        return new PageValues(null, null, this.page, this.vars, this.session);
    }

    public PageExtensions.Context context(boolean trusted) {
        return new PageExtensions.Context(this.screen, this.parent, this.page, this.vars, trusted);
    }

    public void tick(long time) {
        this.now = time;
        if (ScreenBindings.revision() != this.revision) {
            this.revision = ScreenBindings.revision();
            this.samples.entrySet().removeIf(entry -> ScreenBindings.revision(entry.getKey()) > entry.getValue().revision());
        }
    }

    public void invalidate() {
        this.samples.clear();
    }

    public void reset() {
        String language = this.vars.get("language");
        this.vars.clear();
        this.vars.putAll(this.defaults);
        this.vars.put("__mounted", "true");
        if (language != null) this.vars.put("language", language);
        this.invalidate();
    }

    private JsonElement resolve(String key) {
        if (key.startsWith("list:")) return this.lists.read(key.substring(5));
        String text = this.host.apply(key);
        if (text.isEmpty()) {
            Identifier id = Identifier.tryParse(key);
            Sample sample = id == null ? null : this.samples.get(id);
            if (sample != null) return sample.value();
        }
        return new JsonPrimitive(text);
    }

    private String compute(String source) {
        if (source.length() > 4096) throw new IllegalArgumentException("Expression too long");
        if (this.expressions.size() >= 512 && !this.expressions.containsKey(source)) this.expressions.clear();
        JsonElement root = this.expressions.computeIfAbsent(source, raw -> {
            try {
                return BindingExpression.parse(raw);
            } catch (RuntimeException invalid) {
                return JsonNull.INSTANCE;
            }
        });
        if (!root.isJsonObject()) throw new IllegalArgumentException("Expression object required");
        return BindingExpression.render(root, this::resolve);
    }

    public String read(String key) {
        if (key.stripLeading().startsWith("{")) {
            try {
                return this.compute(key);
            } catch (RuntimeException invalid) {
                return "";
            }
        }
        if (key.startsWith("empty:list:")) return Boolean.toString(this.lists.read(key.substring(11)).isEmpty());
        if (key.startsWith("list:")) return "";
        if (this.queries != null) {
            String result = this.queries.read(key);
            if (result != null) return result;
        }
        switch (key) {
            case "screen:rule" -> {
                return this.queries == null ? "" : ScreenRouter.activeRule().map(Identifier::toString).orElse("");
            }
            case "screen:id" -> {
                return this.screen instanceof ResourceScreen p ? p.definition().theme().id().toString()
                        : this.screen == null ? "" : this.screen.getClass().getName();
            }
            case "screen:menu_title" -> {
                return this.screen == null ? "" : this.screen.getTitle().getString();
            }
        }
        if (key.startsWith("var:")) return this.vars.getOrDefault(key.substring(4), "");
        if (key.startsWith("session:")) return this.session.getOrDefault(this.prefix + key.substring(8), "");
        if (key.startsWith("pref:")) return PreferenceStore.read(this.prefix + key.substring(5));
        if (key.startsWith("scroll:")) return Double.toString(this.progress.getOrDefault(key.substring(7), 0d));
        if (key.startsWith("bottom:"))
            return Boolean.toString(this.progress.getOrDefault(key.substring(7), 0d) >= 0.99999);
        switch (key) {
            case "screen:parent" -> {
                return this.parent == null ? "" : this.parent.getClass().getName();
            }
            case "screen:page" -> {
                return this.page == null ? "" : this.page.toString();
            }
            case "screen:tab" -> {
                return this.vars.getOrDefault("tab", "");
            }
        }
        boolean empty = key.startsWith("empty:");
        Identifier id = Identifier.tryParse(empty ? key.substring(6) : key);
        if (id == null) return "";
        Sample sample = this.samples.get(id);
        if (sample == null || this.now >= sample.expires()) {
            long expires = switch (ScreenBindings.refresh(id)) {
                case PAGE, EVENT -> Long.MAX_VALUE;
                case SECOND -> this.now + 1_000_000_000L;
                case TICK -> this.now + 50_000_000L;
            };
            JsonElement value = ScreenBindings.value(id, this.screen);
            sample = new Sample(value,
                    value.isJsonNull() || value.isJsonArray() && value.getAsJsonArray().isEmpty(), expires, ScreenBindings.revision(id));
            this.samples.put(id, sample);
        }
        return empty ? Boolean.toString(sample.empty()) : sample.value().isJsonPrimitive() ? sample.value().getAsString() : "";
    }

    public boolean change(String action, String argument) {
        try {
            return this.update(action, argument);
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private boolean update(String action, String argument) {
        String[] parts = argument.split(",", 2);
        String path = parts[0].trim();
        if (!path.contains(":")) path = (action.startsWith("list_") ? "list:" : "var:") + path;
        String name = path.substring(path.indexOf(':') + 1);
        if (!KEY.matcher(name).matches()) return false;
        String value = parts.length > 1 ? parts[1] : "";
        if (path.startsWith("list:")) return this.lists.change(action, name, value);
        if (!path.startsWith("pref:") && !path.startsWith("session:") && !path.startsWith("var:")) return false;
        switch (action) {
            case "unset" -> {
                if (path.startsWith("pref:")) return PreferenceStore.remove(this.prefix + name);
                if (path.startsWith("session:")) this.session.remove(this.prefix + name);
                else this.vars.remove(name);
                return true;
            }
            case "compute" -> value = this.compute(value);
            case "toggle" -> value = Boolean.toString(!Requirements.truth(this.read(path)));
            case "add", "subtract", "multiply", "divide" -> {
                String previous = this.read(path);
                value = BindingExpression.calculate(action, previous.isBlank() ? "0" : previous, value);
            }
            case "set" -> {
            }
            default -> {
                return false;
            }
        }
        if (value.length() > 1024) return false;
        if (path.startsWith("pref:")) return PreferenceStore.write(this.prefix + name, value);
        if (path.startsWith("session:")) return put(this.session, this.prefix + name, value);
        return path.startsWith("var:") && put(this.vars, name, value);
    }

    private static boolean put(Map<String, String> map, String key, String value) {
        if (map.size() >= 128 && !map.containsKey(key)) return false;
        map.put(key, value);
        return true;
    }

    private record Sample(JsonElement value, boolean empty, long expires, long revision) {
    }
}
