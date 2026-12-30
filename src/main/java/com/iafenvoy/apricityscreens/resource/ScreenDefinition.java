package com.iafenvoy.apricityscreens.resource;

import com.google.gson.JsonObject;
import com.iafenvoy.apricityscreens.ApricityScreens;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.*;

public record ScreenDefinition(Theme theme, String title, String background, boolean escape, boolean pause,
                               int hotkey, String condition, Map<String, String> defaults, int exitMillis,
                               String open, String close, String pack) {
    private static final String ROOT = "apricity_screens/screens/";

    public static Map<Identifier, ScreenDefinition> load(ResourceManager manager) {
        DefinitionReader reader = new DefinitionReader(manager, "screens");
        Map<Identifier, ScreenDefinition> result = new TreeMap<>();
        manager.listResources("apricity_screens/screens", id -> id.getPath().endsWith(".json")).forEach((file, resource) -> {
            try {
                Identifier id = file.withPath(p -> p.substring(ROOT.length(), p.length() - 5));
                JsonObject obj = reader.read(file, resource);
                if (flag(obj, "abstract", false)) return;
                Identifier page = Identifier.parse(obj.get("page").getAsString());
                Resource source = manager.getResourceOrThrow(page.withPath(p -> "apricity_screens/pages/" + p + ".html"));
                String background = value(obj, "background", flag(obj, "shared_panorama", false) ? "shared" : "transparent");
                if (!Set.of("transparent", "vanilla", "shared").contains(background))
                    throw new IllegalArgumentException("background: " + background);
                ScreenRule rule = new ScreenRule(id.toString(), ScreenRule.Mode.REPLACE, page, 0, true, false,
                        "auto", Optional.ofNullable(obj.get("palette")).map(e -> Identifier.parse(e.getAsString())),
                        map(obj, "language_variants"), background.equals("shared"));
                Theme theme = new Theme(id, rule, Theme.read(source), 0);
                result.put(id, new ScreenDefinition(theme, value(obj, "title", id.toString()), background,
                        flag(obj, "close_on_escape", true), flag(obj, "pause_game", true),
                        Integer.parseInt(value(obj, "hotkey", "-1")), action(obj, "requires"), map(obj, "parameters"),
                        Math.clamp(Integer.parseInt(value(obj, "exit_ms", "0")), 0, 2000),
                        action(obj, "on_open"), action(obj, "on_close"), source.sourcePackId()));
            } catch (Exception | StackOverflowError e) {
                ApricityScreens.LOGGER.warn("Invalid screen {}: {}", file, e.toString());
            }
        });
        return Collections.unmodifiableMap(result);
    }

    private static String action(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonPrimitive() ? obj.get(key).toString() : value(obj, key, "");
    }

    private static String value(JsonObject obj, String key, String fallback) {
        return obj.has(key) ? obj.get(key).getAsString() : fallback;
    }

    private static boolean flag(JsonObject obj, String key, boolean fallback) {
        return obj.has(key) ? obj.get(key).getAsBoolean() : fallback;
    }

    private static Map<String, String> map(JsonObject obj, String key) {
        Map<String, String> result = new HashMap<>();
        if (obj.has(key))
            obj.getAsJsonObject(key).entrySet().forEach(e -> result.put(e.getKey(), e.getValue().getAsString()));
        return Map.copyOf(result);
    }
}
