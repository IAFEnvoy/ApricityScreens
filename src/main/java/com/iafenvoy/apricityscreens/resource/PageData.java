package com.iafenvoy.apricityscreens.resource;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.*;

/**
 * Snapshot selection and pagination happen before any row templates are expanded.
 */
final class PageData {
    private static final int MAX_ROWS = 50_000;
    private int remaining = 100_000;

    Selection select(JsonElement source, Map<String, String> options) {
        if (source == null || source.isJsonNull()) return new Selection(List.of(), 0, 0, 0);
        if (!source.isJsonArray())
            throw new IllegalArgumentException("Expected a list at " + options.getOrDefault("path", "root"));
        JsonArray array = source.getAsJsonArray();
        if (array.size() > MAX_ROWS || (this.remaining -= array.size()) < 0)
            throw new IllegalArgumentException("List exceeds row budget");
        int size = Math.clamp(Integer.parseInt(options.getOrDefault("size", "32")), 1, 128);
        int page = Math.max(0, Integer.parseInt(options.getOrDefault("page", "0")));
        String query = options.getOrDefault("search", "").strip().toLowerCase(Locale.ROOT);
        String searchBy = options.getOrDefault("search-by", "");
        String filter = options.getOrDefault("filter", "");
        String equals = options.getOrDefault("equals", "true");
        String sort = options.getOrDefault("sort", "");
        String group = options.getOrDefault("group", "");
        List<JsonElement> rows = array.asList();
        if (!query.isEmpty() || !filter.isEmpty() || !sort.isEmpty()) {
            rows = new ArrayList<>();
            for (JsonElement item : array) {
                if (!filter.isEmpty() && !equals.equals(text(field(item, filter), ""))) continue;
                if (!query.isEmpty() && !contains(field(item, searchBy), query)) continue;
                rows.add(item);
            }
        }
        if (!sort.isEmpty()) {
            Comparator<JsonElement> order = (a, b) -> compare(field(a, sort), field(b, sort));
            rows.sort("desc".equals(options.get("order")) ? order.reversed() : order);
        }
        if (!group.isEmpty()) {
            Map<String, JsonArray> groups = new LinkedHashMap<>();
            for (JsonElement row : rows)
                groups.computeIfAbsent(text(field(row, group), ""), ignored -> new JsonArray()).add(row);
            rows = new ArrayList<>();
            for (Map.Entry<String, JsonArray> entry : groups.entrySet()) {
                JsonObject bucket = new JsonObject();
                bucket.addProperty("name", entry.getKey());
                bucket.add("members", entry.getValue());
                rows.add(bucket);
            }
        }
        int pages = Math.ceilDiv(rows.size(), size);
        if ("true".equals(options.get("clamp"))) page = Math.min(page, Math.max(0, pages - 1));
        int start = (int) Math.min((long) page * size, rows.size());
        return new Selection(rows.subList(start, Math.min(rows.size(), start + size)), page, pages, rows.size());
    }

    static String text(JsonElement value, String fallback) {
        return value != null && value.isJsonPrimitive() ? value.getAsString() : fallback;
    }

    static JsonElement field(JsonElement value, String key) {
        if (key.isEmpty()) return value;
        int start = 0;
        while (value != null && value.isJsonObject()) {
            int end = key.indexOf('.', start);
            if (end == -1) return value.getAsJsonObject().get(key.substring(start));
            value = value.getAsJsonObject().get(key.substring(start, end));
            start = end + 1;
        }
        return null;
    }

    private static int compare(JsonElement a, JsonElement b) {
        boolean an = a instanceof JsonPrimitive p && p.isNumber();
        boolean bn = b instanceof JsonPrimitive p && p.isNumber();
        if (an && bn) return Double.compare(a.getAsDouble(), b.getAsDouble());
        if (an != bn) return an ? -1 : 1;
        return text(a, "").compareToIgnoreCase(text(b, ""));
    }

    private static boolean contains(JsonElement value, String query) {
        if (value == null) return false;
        if (value.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject().entrySet())
                if (entry.getValue().isJsonPrimitive() && contains(entry.getValue(), query)) return true;
            return false;
        }
        return text(value, "").toLowerCase(Locale.ROOT).contains(query);
    }

    record Selection(List<JsonElement> rows, int page, int pages, int total) {
    }
}
