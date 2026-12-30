package com.iafenvoy.apricityscreens.runtime.value;

import com.google.gson.JsonArray;

import java.util.HashMap;
import java.util.Map;

/**
 * Copy-on-write lists. The serialized snapshot travels with the navigation state.
 */
final class LocalLists {
    private final Map<String, Snapshot> cache = new HashMap<>();
    private final Map<String, String> vars;

    LocalLists(Map<String, String> vars) {
        this.vars = vars;
    }

    JsonArray read(String name) {
        String raw = this.vars.get("__list." + name);
        if (raw == null) return new JsonArray();
        Snapshot old = this.cache.get(name);
        if (old != null && old.raw().equals(raw)) return old.items();
        JsonArray items = BindingExpression.parse(raw).getAsJsonArray();
        if (this.cache.size() >= 128) this.cache.clear();
        this.cache.put(name, new Snapshot(raw, items));
        return items;
    }

    boolean change(String action, String name, String value) {
        String storage = "__list." + name;
        if (action.equals("list_clear") || action.equals("unset")) {
            this.vars.remove(storage);
            this.cache.remove(name);
            return true;
        }
        if (!this.vars.containsKey(storage) && this.vars.size() >= 128) return false;
        JsonArray result;
        if (action.equals("list_set")) {
            result = BindingExpression.parse(value).getAsJsonArray();
        } else {
            JsonArray previous = this.read(name);
            String[] parts = value.split(",", 2);
            int index = Integer.parseInt(parts[0].trim());
            if (index < 0 || index > previous.size()) return false;
            result = new JsonArray();
            result.addAll(previous);
            switch (action) {
                case "list_insert" -> result.asList().add(index, BindingExpression.parse(parts[1]));
                case "list_replace" -> result.set(index, BindingExpression.parse(parts[1]));
                case "list_remove" -> result.remove(index);
                default -> {
                    return false;
                }
            }
        }
        if (result.size() > 256) return false;
        String raw = result.toString();
        BindingExpression.parse(raw);
        this.vars.put(storage, raw);
        if (this.cache.size() >= 128) this.cache.clear();
        this.cache.put(name, new Snapshot(raw, result));
        return true;
    }

    private record Snapshot(String raw, JsonArray items) {
    }
}
