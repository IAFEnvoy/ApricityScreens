package com.iafenvoy.apricityscreens.resource;

import com.sighs.apricityui.util.Markdown;
import net.minecraft.resources.Identifier;

import java.net.URI;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Uses AUI's bundled Txtmark for the Markdown grammar, then emits only passive local markup.
 */
final class PackMarkdown {
    private static final Pattern TAG = Pattern.compile("<(/?)([a-z0-9]+)([^<>]*)>");
    private static final Pattern HREF = Pattern.compile("\\bhref=\"([^\"]*)\"");
    private static final Pattern SRC = Pattern.compile("\\bsrc=\"([^\"]*)\"");
    private static final Pattern ALT = Pattern.compile("\\balt=\"([^\"]*)\"");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}_-]+");
    private static final Pattern SEPARATOR = Pattern.compile(":?-{3,}:?");
    private static final Set<String> PASSIVE = Set.of("p", "strong", "em", "ol", "ul", "li", "blockquote",
            "code", "pre", "del", "br", "hr", "sup");
    private final StringBuilder html = new StringBuilder();
    private final StringBuilder toc = new StringBuilder();
    private final Set<String> ids = new HashSet<>();
    private final String prefix;
    private int cells;

    private PackMarkdown(String prefix) {
        if (!prefix.matches("[a-zA-Z0-9_-]{0,64}")) throw new IllegalArgumentException("Invalid Markdown prefix");
        this.prefix = prefix;
    }

    static String render(String text, boolean contents, String prefix) {
        PackMarkdown page = new PackMarkdown(prefix);
        page.blocks(text.lines().toList());
        return "<div class=\"as-markdown\">" + (contents ? "<div class=\"as-toc\">" + page.toc + "</div>" : "") + page.html + "</div>";
    }

    private void blocks(List<String> lines) {
        StringBuilder block = new StringBuilder();
        String fence = "";
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.length() > 8192) throw new IllegalArgumentException("Markdown line exceeds 8192 characters");
            String stripped = line.stripLeading();
            if (stripped.startsWith("~~~") || stripped.startsWith("```")) {
                String marker = stripped.substring(0, 3);
                if (fence.isEmpty()) fence = marker;
                else if (fence.equals(marker)) fence = "";
            }
            if (fence.isEmpty() && line.contains("|") && i + 1 < lines.size() && separator(lines.get(i + 1))
                    && split(line).length == split(lines.get(i + 1)).length) {
                this.sanitize(block.toString(), false);
                block.setLength(0);
                this.html.append("<table class=\"as-table\">");
                this.row(line, "th");
                i++;
                int columns = split(line).length;
                boolean framed = line.stripLeading().startsWith("|");
                while (i + 1 < lines.size()) {
                    String next = lines.get(i + 1);
                    if (!next.contains("|") || next.length() > 8192 || split(next).length != columns
                            || framed && !next.stripLeading().startsWith("|")) break;
                    this.row(next, "td");
                    i++;
                }
                this.html.append("</table>");
            } else block.append(line).append('\n');
        }
        this.sanitize(block.toString(), false);
    }

    private static String[] split(String line) {
        String trimmed = line.strip();
        if (trimmed.startsWith("|")) trimmed = trimmed.substring(1);
        if (trimmed.endsWith("|")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean code = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch == '\\' && i + 1 < trimmed.length() && trimmed.charAt(i + 1) == '|') {
                cell.append('|');
                i++;
            } else if (ch == '|' && !code) {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                if (ch == 96) code = !code;
                cell.append(ch);
            }
        }
        cells.add(cell.toString());
        return cells.toArray(String[]::new);
    }

    private static boolean separator(String line) {
        if (!line.contains("|")) return false;
        for (String cell : split(line)) if (!SEPARATOR.matcher(cell.strip()).matches()) return false;
        return true;
    }

    private void row(String line, String kind) {
        this.html.append("<tr>");
        for (String cell : split(line)) {
            if (++this.cells > 2048) throw new IllegalArgumentException("More than 2048 table cells");
            this.html.append('<').append(kind).append('>');
            this.sanitize(cell.strip(), true);
            this.html.append("</").append(kind).append('>');
        }
        this.html.append("</tr>");
    }

    private void sanitize(String raw, boolean inline) {
        if (raw.isBlank()) return;
        // No raw HTML. Never pass through attributes, even those generated in Txtmark safe mode.
        String rendered = Markdown.renderSafe(raw.replace("<", "&lt;"));
        Matcher tags = TAG.matcher(rendered);
        Deque<Integer> counters = new ArrayDeque<>();
        int offset = 0;
        boolean link = false;
        String pendingMarker = "";
        while (tags.find()) {
            this.appendText(rendered.substring(offset, tags.start()));
            offset = tags.end();
            String name = tags.group(2);
            boolean closing = !tags.group(1).isEmpty();
            if (PASSIVE.contains(name)) {
                if (!inline || !name.equals("p"))
                    this.html.append('<').append(tags.group(1)).append(name).append('>');
                if (!pendingMarker.isEmpty()) {
                    this.html.append(pendingMarker);
                    pendingMarker = "";
                }
                // AUI lays out li blocks without browser-generated list markers.
                if (name.equals("ol") || name.equals("ul")) {
                    if (!closing) counters.push(name.equals("ol") ? 1 : 0);
                    else if (!counters.isEmpty()) counters.pop();
                } else if (!closing && name.equals("li") && !counters.isEmpty()) {
                    int current = counters.pop();
                    String marker = current == 0 ? "• " : current + ". ";
                    if (rendered.startsWith("<p>", offset)) pendingMarker = marker;
                    else this.html.append(marker);
                    counters.push(current == 0 ? 0 : current + 1);
                }
            } else if (name.length() == 2 && name.charAt(0) == 'h' && "123456".indexOf(name.charAt(1)) >= 0) {
                if (closing) this.html.append("</").append(name).append('>');
                else {
                    int end = rendered.indexOf("</" + name + ">", offset);
                    String label = end < 0 ? name : TAG.matcher(rendered.substring(offset, end)).replaceAll("");
                    this.heading(name, label.replace("<", "&lt;").replace(">", "&gt;"));
                }
            } else if (name.equals("img") && !closing) {
                String path = attribute(SRC, tags.group(3));
                if (path.contains(":") && path.endsWith(".png") && Identifier.tryParse(path) != null && PageMarkup.safePath(path))
                    this.html.append("<texture class=\"as-image\" src=\"").append(path).append("\"></texture>");
                else this.appendText(attribute(ALT, tags.group(3)));
            } else if (name.equals("a")) {
                if (closing && link) {
                    this.html.append("</button>");
                    link = false;
                } else if (!closing && !link) {
                    String action = this.action(attribute(HREF, tags.group(3)).replace("&amp;", "&"));
                    if (action != null) {
                        this.html.append("<button class=\"as-link\" data-click=\"").append(PageMarkup.escape(action)).append("\">");
                        link = true;
                    }
                }
            }
        }
        this.appendText(rendered.substring(offset));
        if (link) this.html.append("</button>");
    }

    private void appendText(String text) {
        this.html.append(text.replace("<", "&lt;").replace(">", "&gt;"));
    }

    private void heading(String name, String label) {
        String base = this.prefix + slug(label);
        if (base.isEmpty()) base = "heading";
        String id = base;
        for (int n = 2; !this.ids.add(id); n++) id = base + "-" + n;
        this.html.append('<').append(name).append(" class=\"as-heading\" id=\"").append(id).append("\">");
        this.toc.append("<button class=\"as-link\" data-click=\"scroll_element(").append(id).append(")\">")
                .append(label).append("</button>");
    }

    private static String slug(String label) {
        return NON_WORD.matcher(label.strip().toLowerCase(Locale.ROOT)).replaceAll("-").replaceAll("^-|-$", "");
    }

    private static String attribute(Pattern pattern, String attributes) {
        Matcher matcher = pattern.matcher(attributes);
        return matcher.find() ? matcher.group(1) : "";
    }

    private String action(String target) {
        if (target.startsWith("#") && target.length() > 1)
            return "scroll_element(" + this.prefix + slug(target.substring(1)) + ")";
        if (target.length() > 2048 || target.contains("(") || target.contains(")")) return null;
        try {
            URI uri = URI.create(target);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null)
                return "open_url(" + target + ")";
        } catch (IllegalArgumentException ignored) {
            // An invalid destination leaves only the label.
        }
        return null;
    }
}
