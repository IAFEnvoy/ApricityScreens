package com.iafenvoy.apricityscreens.resource;

import com.iafenvoy.apricityscreens.api.CustomScreens;
import com.sighs.apricityui.parser.HTML;
import net.minecraft.resources.Identifier;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses only pack directives. ApricityUI still owns HTML tokenization and layout.
 */
final class PageMarkup {
    private static final Pattern TAG = Pattern.compile("<(/?)as-([a-z-]+)\\b([^<>]*?)(/?)>");
    private static final Pattern ATTRIBUTE = Pattern.compile("\\s+([a-zA-Z][\\w-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");
    private static final Pattern UNSAFE = Pattern.compile(
            "(?i)<\\s*(?:script|iframe|link|embedded-frame|object|audio|video|embed|base|form|theme-switcher)\\b|@import|aui-mouse-events|<style\\s+[^>]*\\bsrc\\s*=");
    private static final Pattern IMAGE = Pattern.compile("/?[a-z0-9_][a-z0-9_./-]*\\.(?:png|jpg|jpeg|gif|webp|bmp|cur|ani)");
    private static final Pattern STYLE = Pattern.compile("(?is)<style\\b[^>]*>(.*?)</style\\s*>");
    private static final Pattern CSS_URL = Pattern.compile("(?i)url\\s*\\(");
    private static final Set<String> PASSIVE = Set.of(("html head meta title style body main header footer nav aside " +
            "article section address div span p h1 h2 h3 h4 h5 h6 br hr a b strong i em u del s ins small sub sup mark " +
            "code pre kbd samp var blockquote q cite time abbr bdi bdo wbr figure figcaption ol ul li dl dt dd " +
            "table thead tbody tfoot tr th td caption colgroup col button label input textarea select option optgroup " +
            "fieldset legend progress meter datalist output details summary dialog template container translation " +
            "img texture sprite svg path canvas slot slot-grid item ingredient recipe").split(" "));
    private final String source;
    private final Matcher tags;
    private int offset;

    PageMarkup(String source) {
        this.source = source;
        this.tags = TAG.matcher(source);
    }

    List<Node> parse(String parent, int depth) {
        if (depth > 24) throw new IllegalArgumentException("Directive nesting exceeds 24");
        List<Node> nodes = new ArrayList<>();
        while (this.tags.find()) {
            if (this.tags.start() > this.offset)
                nodes.add(Node.text(this.source.substring(this.offset, this.tags.start())));
            this.offset = this.tags.end();
            String name = this.tags.group(2);
            if (!this.tags.group(1).isEmpty()) {
                if (!name.equals(parent))
                    throw new IllegalArgumentException("Unexpected </as-" + name + "> at " + this.tags.start());
                return nodes;
            }
            Map<String, String> attributes = new LinkedHashMap<>();
            String raw = this.tags.group(3);
            Matcher attr = ATTRIBUTE.matcher(raw);
            int cursor = 0;
            while (attr.find()) {
                if (attr.start() != cursor || attributes.putIfAbsent(attr.group(1),
                        attr.group(2) == null ? attr.group(3) : attr.group(2)) != null)
                    throw new IllegalArgumentException("Invalid attribute in <as-" + name + "> at " + this.tags.start());
                cursor = attr.end();
            }
            if (!raw.substring(cursor).isBlank())
                throw new IllegalArgumentException("Expected quoted attributes in <as-" + name + ">");
            nodes.add(new Node(name, "", attributes, this.tags.group(4).isEmpty() ? this.parse(name, depth + 1) : List.of()));
        }
        if (parent != null) throw new IllegalArgumentException("Missing </as-" + parent + ">");
        if (this.offset < this.source.length()) nodes.add(Node.text(this.source.substring(this.offset)));
        return nodes;
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    static void validate(String html) {
        String lower = html.toLowerCase(Locale.ROOT);
        if (!lower.contains("<body") || !lower.contains("</body>") || UNSAFE.matcher(html).find())
            throw new IllegalArgumentException("Expected a passive HTML document with a body");
        Matcher styles = STYLE.matcher(html);
        while (styles.find()) validateStyle(styles.group(1));
        Set<String> ids = new HashSet<>();
        int count = 0;
        for (HTML.TemplateTag tag : HTML.templateTags(html)) {
            if (tag.closing()) continue;
            if (++count > 8192) throw new IllegalArgumentException("More than 8192 elements");
            String name = tag.name().toLowerCase(Locale.ROOT);
            if (!PASSIVE.contains(name) && !CustomScreens.registeredElement(name))
                throw new IllegalArgumentException("Unsupported pack element <" + name + ">");
            boolean link = name.equals("a") && tag.attributes().keySet().stream().anyMatch("data-as-link"::equalsIgnoreCase);
            for (Map.Entry<String, String> attr : tag.attributes().entrySet()) {
                String key = attr.getKey().toLowerCase(Locale.ROOT);
                String value = attr.getValue();
                if (key.equals("id") && !value.isBlank() && !ids.add(value))
                    throw new IllegalArgumentException("Duplicate id " + value + ". Use {{scope}} in repeated markup");
                if (key.startsWith("on") || key.equals("href") || key.equals("srcdoc") || key.equals("action"))
                    throw new IllegalArgumentException("Unsupported " + name + " attribute " + key);
                if (name.equals("input") && key.equals("type") && value.strip().equalsIgnoreCase("file"))
                    throw new IllegalArgumentException("File selectors are unavailable");
                if (link && (!name.equals("a") || key.equals("data-click") || key.equals("data-activate") || key.equals("data-action")))
                    throw new IllegalArgumentException("A link must have one activation target");
                if (key.equals("data-as-link")) {
                    if (!link) throw new IllegalArgumentException("Links require an anchor");
                    PackLinks.action(value);
                }
                if (key.equals("style")) validateStyle(value);
                if (key.equals("data-slides") || key.equals("data-fallback") && (name.equals("img") || name.equals("texture"))) {
                    String[] paths = value.split(",", -1);
                    if (paths.length > 64 || key.equals("data-fallback") && paths.length != 1)
                        throw new IllegalArgumentException("Invalid number of paths in " + key);
                    for (String path : paths) {
                        path = path.strip();
                        if (name.equals("img")) validateImage(path);
                        else if (!name.equals("texture") || Identifier.tryParse(path) == null || !safePath(path))
                            throw new IllegalArgumentException("Expected local texture ID in " + key);
                    }
                }
                if (key.equals("src") && !value.isBlank()) {
                    if (name.equals("img")) validateImage(value);
                    else if (!(name.equals("texture") || name.equals("sprite"))
                            || Identifier.tryParse(value) == null || !safePath(value))
                        throw new IllegalArgumentException("Use a local resource ID for " + name + " src");
                }
            }
        }
    }

    static boolean safePath(String value) {
        return !value.contains("..") && !value.contains("//") && !value.contains("/.") && !value.contains(":/");
    }

    private static void validateImage(String path) {
        if (!safePath(path) || !IMAGE.matcher(path).matches())
            throw new IllegalArgumentException("Expected local ApricityUI image path, got " + path);
    }

    private static void validateStyle(String css) {
        Matcher matcher = CSS_URL.matcher(css);
        while (matcher.find()) {
            int end = css.indexOf(')', matcher.end());
            if (end < 0) throw new IllegalArgumentException("Unclosed CSS url()");
            String path = css.substring(matcher.end(), end).trim();
            if (path.length() > 1 && (path.startsWith("\"") && path.endsWith("\"") || path.startsWith("'") && path.endsWith("'")))
                path = path.substring(1, path.length() - 1);
            validateImage(path);
        }
        if (css.contains("://") || css.contains("..") || css.contains("\\") || css.contains("@import"))
            throw new IllegalArgumentException("Only local CSS resources are allowed");
    }

    record Node(String name, String text, Map<String, String> attributes, List<Node> children) {
        static Node text(String value) {
            return new Node("", value, Map.of(), List.of());
        }
    }
}
