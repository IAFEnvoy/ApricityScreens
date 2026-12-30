package com.iafenvoy.apricityscreens.resource;

import net.minecraft.resources.Identifier;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts pack anchors before ApricityUI can install its native URI handler.
 */
public final class PackLinks {
    private static final Pattern HREF = Pattern.compile("(?i)(?<=\\s)href(?=\\s*=)");
    private static final Pattern TARGET = Pattern.compile("[\\p{L}\\p{N}_.:-]{1,256}");

    private PackLinks() {
    }

    // Rename attributes only outside quoted values. PageMarkup rejects any surviving href.
    static String isolate(String html) {
        if (!html.toLowerCase(Locale.ROOT).contains("href")) return html;
        StringBuilder out = new StringBuilder(html.length());
        int start = 0;
        for (int i = 0; i < html.length(); i++) {
            if (html.charAt(i) != '<' || !html.regionMatches(true, i, "<a", 0, 2)
                    || i + 2 >= html.length() || !Character.isWhitespace(html.charAt(i + 2))) continue;
            int count = 0;
            Matcher match = HREF.matcher(html).useTransparentBounds(true);
            for (i += 2; i < html.length() && html.charAt(i) != '>'; i++) {
                char ch = html.charAt(i);
                if (ch == '"' || ch == '\'') {
                    i = html.indexOf(ch, i + 1);
                    if (i < 0) throw new IllegalArgumentException("Unclosed anchor attribute");
                } else if ((ch == 'h' || ch == 'H') && match.region(i, html.length()).lookingAt()) {
                    if (++count > 1) throw new IllegalArgumentException("Duplicate href");
                    out.append(html, start, i).append("data-as-link");
                    start = i + 4;
                    i += 3;
                }
            }
        }
        return out.append(html, start, html.length()).toString();
    }

    /**
     * Resolves a decoded destination to a single built-in action without invoking it.
     */
    public static String action(String raw) {
        String value = raw.strip();
        if (value.length() > 2048) throw new IllegalArgumentException("Link too long");
        if (value.startsWith("#") && TARGET.matcher(value.substring(1)).matches())
            return "scroll_element(" + value.substring(1) + ")";
        if (value.startsWith("screen:") && Identifier.tryParse(value.substring(7)) != null
                && !value.substring(7).isBlank() && PageMarkup.safePath(value.substring(7)))
            return "open_screen(" + value.substring(7) + ")";
        return switch (value) {
            case "action:back", "action:root", "action:close" -> value.substring(7) + "()";
            default -> "open_url(" + https(value) + ")";
        };
    }

    /**
     * Restricts external links to HTTPS destinations without embedded credentials.
     */
    public static URI https(String value) {
        URI uri = URI.create(value);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getPort() > 65535 || uri.getPort() == 0)
            throw new IllegalArgumentException("Expected HTTPS without credentials");
        return uri;
    }
}
