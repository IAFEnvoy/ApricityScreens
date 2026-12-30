package com.iafenvoy.apricityscreens.resource;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.resource.PageMarkup.Node;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves local pack composition directives into passive markup for ApricityUI.
 */
public final class PageCompiler {
    private static final Pattern EXPRESSION = Pattern.compile("\\{\\{([\\w.:-]+)(?:\\|([^{}]*))?}}");
    private static final Pattern ROOT_TAG = Pattern.compile("(?i)<(div|span|button|a|section|article|li|header|footer|main|nav|aside|p|h[1-6])(?=[\\s>])");
    private static final LinkedHashMap<Identifier, Source> CACHE = new LinkedHashMap<>(32, .75f, true);
    private static ResourceManager owner;
    private static int cachedChars;
    private final ResourceManager manager;
    private final Screen screen;
    private final Map<Identifier, JsonElement> snapshots;
    private final String language;
    private final boolean trace;
    private final PageData lists = new PageData();
    private final Set<Identifier> active = new LinkedHashSet<>();
    private final Set<Identifier> styles = new HashSet<>();
    private final Set<Identifier> sources = new LinkedHashSet<>();
    private final List<String> selections = new ArrayList<>();
    private final StringBuilder output = new StringBuilder();
    private int instances, rows, resources;
    private int budget = 4_194_304;

    private PageCompiler(ResourceManager manager, Screen screen, String language, Map<Identifier, JsonElement> snapshots) {
        this.snapshots = snapshots;
        this.manager = manager;
        this.trace = screen != null && ApricityScreens.DEVELOPER.get();
        this.screen = screen;
        this.language = language.matches("[a-z0-9_-]+") ? language : "";
    }

    /**
     * Drops cached local resources and parsed data on client resource reload.
     */
    public static synchronized void clear() {
        owner = null;
        CACHE.clear();
        cachedChars = 0;
    }

    /**
     * Compiles a document without access to screen-dependent bindings.
     */
    public static String compile(ResourceManager manager, Identifier page, String html, Map<String, String> vars) {
        return compile(manager, page, html, vars, null);
    }

    /**
     * Compiles a page using a snapshot of its variables and optional screen bindings.
     */
    public static String compile(ResourceManager manager, Identifier page, String html, Map<String, String> vars, Screen screen) {
        return compile(manager, page, html, vars, screen, ignored -> {
        });
    }

    /**
     * Compiles a page and reports a bounded summary of includes and rendered list sizes to the inspector.
     */
    public static String compile(ResourceManager manager, Identifier page, String html, Map<String, String> vars, Screen screen,
                                 Consumer<String> details) {
        return compile(manager, page, html, vars, screen, details, Map.of());
    }

    /**
     * Previews a page against explicit list snapshots without accessing a running client.
     */
    public static String preview(ResourceManager manager, Identifier page, String html, Map<String, String> vars,
                                 Map<Identifier, JsonElement> snapshots) {
        return compile(manager, page, html, vars, null, ignored -> {
        }, Map.copyOf(snapshots));
    }

    private static String compile(ResourceManager manager, Identifier page, String html, Map<String, String> vars,
                                  Screen screen, Consumer<String> details, Map<Identifier, JsonElement> snapshots) {
        try {
            if (html.length() > 524288) throw new IllegalArgumentException("Page exceeds 512 KiB");
            if (html.contains("<as-") || html.contains("{{")) {
                PageCompiler compiler = new PageCompiler(manager, screen, vars.getOrDefault("language", ""), snapshots);
                Map<String, JsonElement> values = new HashMap<>();
                vars.forEach((key, value) -> values.put(key, new JsonPrimitive(value)));
                compiler.expand(new PageMarkup(html).parse(null, 0), new Scope(values, null), 0);
                html = compiler.output.toString();
                details.accept("sources=" + compiler.sources + " lists=" + compiler.selections);
            } else details.accept("");
            html = PackLinks.isolate(html);
            PageMarkup.validate(html);
            return html;
        } catch (RuntimeException | StackOverflowError e) {
            throw new IllegalArgumentException("Page " + page + ": " + e.getMessage(), e);
        }
    }

    private void expand(List<Node> nodes, Scope scope, int depth) {
        if (depth > 32) throw new IllegalArgumentException("Expansion depth exceeds 32");
        for (Node node : nodes) {
            if ((this.budget -= 32 + node.text().length()) < 0)
                throw new IllegalArgumentException("Exceeded expansion budget");
            if (node.name().isEmpty()) {
                this.append(scope.replace(node.text(), true));
                continue;
            }
            Map<String, String> args = new LinkedHashMap<>();
            node.attributes().forEach((key, value) -> args.put(key, scope.replace(value, false)));
            switch (node.name()) {
                case "component", "template" -> this.include(node, scope, args, depth);
                case "slot" -> {
                    Slot slot = scope.slot();
                    if (slot == null || slot.nodes().isEmpty()) this.expand(node.children(), scope, depth + 1);
                    else this.expand(slot.nodes(), slot.scope(), depth + 1);
                }
                case "style" -> {
                    Source source = this.require(args, "styles", ".css");
                    if (Boolean.parseBoolean(args.get("scoped"))) {
                        String selector = PageData.text(scope.get("scope"), "");
                        if (!selector.matches("as-[0-9]+") || !source.text.contains(":scope"))
                            throw new IllegalArgumentException(source.id + ": expected :scope inside a component or row");
                        this.append("<style>" + source.text.replace(":scope", "." + selector) + "</style>");
                    } else if (this.styles.add(source.id)) this.append("<style>" + source.text + "</style>");
                }
                case "markdown" -> {
                    Source source = this.require(args, "documents", ".md");
                    try {
                        this.append(PackMarkdown.render(source.text, Boolean.parseBoolean(args.get("toc")),
                                args.getOrDefault("prefix", "")));
                    } catch (RuntimeException ex) {
                        throw new IllegalArgumentException(source.id + ": " + ex.getMessage(), ex);
                    }
                }
                case "data" -> {
                    String alias = args.getOrDefault("as", "data");
                    if (!alias.matches("[A-Za-z][A-Za-z0-9_-]{0,47}"))
                        throw new IllegalArgumentException("Invalid data alias");
                    Source data = this.require(args, "data", ".json");
                    JsonElement object = PageData.field(data.json(), args.getOrDefault("path", ""));
                    HashMap<String, JsonElement> local = new HashMap<>(scope.values());
                    local.put(alias, object == null ? JsonNull.INSTANCE : object);
                    this.expand(node.children(), new Scope(local, scope.slot()), depth + 1);
                }
                case "list" -> this.list(node, scope, args, depth);
                case "if" -> {
                    String value = PageData.text(scope.get(args.getOrDefault("path", "")), "");
                    boolean show = args.containsKey("equals") ? args.get("equals").equals(value)
                            : !value.isBlank() && !value.equals("false") && !value.equals("0");
                    if (show) this.expand(node.children(), scope, depth + 1);
                }
                case "empty" -> { /* Handled by the immediate list owner. */ }
                default -> throw new IllegalArgumentException("Unknown directive <as-" + node.name() + ">");
            }
        }
    }

    private void append(String text) {
        if (text.length() > 1_048_576 - this.output.length())
            throw new IllegalArgumentException("Expanded HTML exceeds 1 MiB");
        this.output.append(text);
    }

    private void include(Node node, Scope scope, Map<String, String> args, int depth) {
        Source source = this.find(args, node.name() + "s", ".html");
        if (source == null && !node.children().isEmpty()) {
            this.expand(node.children(), scope, depth + 1);
            return;
        }
        if (source == null) throw new IllegalArgumentException("Missing " + node.name() + " " + args.get("src"));
        if (this.sources.size() < 8) this.sources.add(source.id);
        if (!this.active.add(source.id))
            throw new IllegalArgumentException("Circular reference " + this.active + " -> " + source.id);
        try {
            Map<String, JsonElement> local = new HashMap<>(scope.values());
            args.forEach((key, value) -> local.put(key, new JsonPrimitive(value)));
            local.put("scope", new JsonPrimitive("as-" + ++this.instances));
            int begin = this.output.length();
            this.expand(source.nodes(), new Scope(local, new Slot(node.children(), scope)), depth + 1);
            this.origin(begin, source.id.toString());
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException(source.id + ": " + ex.getMessage(), ex);
        } finally {
            this.active.remove(source.id);
        }
    }

    private void origin(int begin, String source) {
        if (!this.trace || begin == this.output.length()) return;
        Matcher root = ROOT_TAG.matcher(this.output).region(begin, this.output.length());
        if (!root.find()) return;
        int end = root.end();
        String marker = " data-as-origin=\"";
        String value = PageMarkup.escape(source.substring(0, Math.min(200, source.length())));
        if (this.output.indexOf(marker, end) == end) this.output.insert(end + marker.length(), value + " / ");
        else this.output.insert(end, marker + value + "\"");
        if (this.output.length() > 1_048_576) throw new IllegalArgumentException("Source map too large");
    }

    private void list(Node node, Scope scope, Map<String, String> args, int depth) {
        String path = args.getOrDefault("path", "");
        JsonElement source;
        if (args.containsKey("src")) source = PageData.field(this.require(args, "data", ".json").json(), path);
        else if (args.getOrDefault("bind", "").startsWith("list:")) {
            String key = args.get("bind").substring(5);
            String json = PageData.text(scope.get("__list." + key), "[]");
            source = PageData.field(JsonParser.parseString(json), path);
        } else if (args.containsKey("bind")) {
            Identifier id = Identifier.parse(args.get("bind"));
            if (this.screen == null && !this.snapshots.containsKey(id))
                throw new IllegalArgumentException("Screen required for " + id);
            source = PageData.field(this.screen == null ? this.snapshots.get(id) : ScreenBindings.value(id, this.screen), path);
        } else source = scope.get(path);
        String alias = args.getOrDefault("as", "item");
        PageData.Selection result = this.lists.select(source, args);
        List<JsonElement> selection = result.rows();
        String pager = args.get("pager");
        if (pager != null) {
            if (!pager.matches("[A-Za-z][A-Za-z0-9_-]{0,47}"))
                throw new IllegalArgumentException("Invalid pager " + pager);
            scope.values().put(pager + ".page", new JsonPrimitive(result.page()));
            scope.values().put(pager + ".pages", new JsonPrimitive(result.pages()));
            scope.values().put(pager + ".total", new JsonPrimitive(result.total()));
            scope.values().put(pager + ".next", new JsonPrimitive(result.page() + 1 < result.pages()));
            scope.values().put(pager + ".previous", new JsonPrimitive(result.page() > 0));
        }
        if (this.selections.size() < 8) this.selections.add(alias + "=" + selection.size() + "/" +
                (source != null && source.isJsonArray() ? source.getAsJsonArray().size() : 0));
        if (selection.isEmpty()) {
            for (Node child : node.children())
                if ("empty".equals(child.name())) this.expand(child.children(), scope, depth + 1);
            return;
        }
        for (int i = 0; i < selection.size(); i++) {
            if (++this.rows > 512)
                throw new IllegalArgumentException("More than 512 rendered rows. Reduce the page size");
            Map<String, JsonElement> local = new HashMap<>(scope.values());
            local.put(alias, selection.get(i));
            local.put(alias + ".index", new JsonPrimitive(i));
            local.put("scope", new JsonPrimitive("as-" + ++this.instances));
            int begin = this.output.length();
            this.expand(node.children(), new Scope(local, scope.slot()), depth + 1);
            if (this.trace) this.origin(begin, args.getOrDefault("src", args.getOrDefault("bind", path))
                    + " page " + result.page() + " row " + i);
        }
    }

    private Source require(Map<String, String> args, String directory, String suffix) {
        Source source = this.find(args, directory, suffix);
        if (source == null) throw new IllegalArgumentException("Missing " + directory + "/" + args.get("src") + suffix);
        return source;
    }

    private Source find(Map<String, String> args, String directory, String suffix) {
        if (++this.resources > 1024) throw new IllegalArgumentException("Too many resource references");
        String src = Objects.requireNonNull(args.get("src"), directory + " src required");
        if (!PageMarkup.safePath(src) || src.startsWith("/")) throw new IllegalArgumentException("Invalid src " + src);
        Identifier id = Identifier.parse(src);
        String root = "apricity_screens/" + directory + "/";
        if (!this.language.isEmpty()) {
            Source local = read(this.manager, id.withPath(root + this.language + "/" + id.getPath() + suffix));
            if (local != null) return local;
        }
        return read(this.manager, id.withPath(root + id.getPath() + suffix));
    }

    private static synchronized Source read(ResourceManager manager, Identifier id) {
        if (owner != manager) {
            clear();
            owner = manager;
        }
        if (CACHE.containsKey(id)) return CACHE.get(id);
        Resource resource = manager.getResource(id).orElse(null);
        Source source = null;
        if (resource != null && !resource.sourcePackId().startsWith("server/")) {
            int limit = id.getPath().endsWith(".json") ? 4_194_304 : 524288;
            try (InputStream input = resource.open()) {
                byte[] bytes = input.readNBytes(limit + 1);
                if (bytes.length > limit) throw new IOException("File exceeds " + limit + " bytes");
                source = new Source(id, new String(bytes, StandardCharsets.UTF_8));
                cachedChars += source.text.length();
            } catch (IOException ex) {
                throw new IllegalArgumentException(id + ": " + ex.getMessage(), ex);
            }
        }
        CACHE.put(id, source);
        while (CACHE.size() > 256 || cachedChars > 8_388_608) {
            Source removed = CACHE.pollFirstEntry().getValue();
            if (removed != null) cachedChars -= removed.text.length();
        }
        return source;
    }

    private record Scope(Map<String, JsonElement> values, Slot slot) {
        JsonElement get(String key) {
            if (this.values.containsKey(key)) return this.values.get(key);
            int dot = key.indexOf('.');
            return dot < 0 ? null : PageData.field(this.values.get(key.substring(0, dot)), key.substring(dot + 1));
        }

        String replace(String text, boolean escape) {
            if (!text.contains("{{")) return text;
            Matcher matcher = EXPRESSION.matcher(text);
            StringBuilder result = new StringBuilder();
            while (matcher.find()) {
                String value = PageData.text(this.get(matcher.group(1)), Objects.requireNonNullElse(matcher.group(2), ""));
                if (value.length() > 16384 || value.length() + result.length() > 1_048_576)
                    throw new IllegalArgumentException("Substitution too large at " + matcher.group(1));
                matcher.appendReplacement(result, Matcher.quoteReplacement(escape ? PageMarkup.escape(value) : value));
            }
            return matcher.appendTail(result).toString();
        }
    }

    private record Slot(List<Node> nodes, Scope scope) {
    }

    private static final class Source {
        final Identifier id;
        final String text;
        private List<Node> nodes;
        private JsonElement value;

        Source(Identifier id, String text) {
            this.id = id;
            this.text = text;
        }

        synchronized List<Node> nodes() {
            if (this.nodes == null) this.nodes = new PageMarkup(this.text).parse(null, 0);
            return this.nodes;
        }

        synchronized JsonElement json() {
            try {
                if (this.value == null) {
                    JsonReader reader = new JsonReader(new StringReader(this.text));
                    reader.setStrictness(Strictness.STRICT);
                    reader.setNestingLimit(64);
                    JsonElement parsed = JsonParser.parseReader(reader);
                    if (reader.peek() != JsonToken.END_DOCUMENT || !(parsed.isJsonArray() || parsed.isJsonObject()))
                        throw new JsonSyntaxException("Expected one JSON object or array");
                    this.value = parsed;
                }
                return this.value;
            } catch (JsonParseException | IOException ex) {
                throw new IllegalArgumentException(this.id + ": " + ex.getMessage(), ex);
            }
        }
    }
}
