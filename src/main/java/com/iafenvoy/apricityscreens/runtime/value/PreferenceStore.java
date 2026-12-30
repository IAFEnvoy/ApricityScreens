package com.iafenvoy.apricityscreens.runtime.value;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.iafenvoy.apricityscreens.ApricityScreens;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

/**
 * Bounded, write-coalesced preferences shared by page visits.
 */
public final class PreferenceStore {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("apricity_screens-preferences.json");
    private static final Map<String, String> VALUES = new HashMap<>();
    private static boolean loaded;
    private static int countdown;

    private PreferenceStore() {
    }

    static String read(String key) {
        load();
        return VALUES.getOrDefault(key, "");
    }

    static boolean write(String key, String value) {
        load();
        if (value.length() > 256 || key.length() > 128 || VALUES.size() >= 512 && !VALUES.containsKey(key))
            return false;
        if (!value.equals(VALUES.put(key, value)) && countdown == 0) countdown = 100;
        return true;
    }

    static boolean remove(String key) {
        load();
        if (VALUES.remove(key) != null && countdown == 0) countdown = 100;
        return true;
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.isRegularFile(FILE) || Files.size(FILE) > 1_300_000) return;
            JsonObject data = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            data.entrySet().stream().limit(512).forEach(entry -> {
                if (!entry.getValue().isJsonPrimitive()) return;
                String value = entry.getValue().getAsString();
                if (entry.getKey().length() <= 128 && value.length() <= 256) VALUES.put(entry.getKey(), value);
            });
        } catch (IOException | RuntimeException e) {
            ApricityScreens.LOGGER.warn("Could not load {}", FILE.getFileName());
        }
    }

    /**
     * Coalesces writes over a hundred client ticks.
     */
    public static void tick() {
        if (countdown > 0 && --countdown == 0) flush();
    }

    /**
     * Persists outstanding edits on clean shutdown.
     */
    public static void shutdown() {
        if (countdown > 0) flush();
    }

    private static void flush() {
        JsonObject data = new JsonObject();
        VALUES.forEach(data::addProperty);
        try {
            Path staging = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(staging, data.toString());
            Files.move(staging, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ApricityScreens.LOGGER.warn("Could not save {}", FILE.getFileName());
        }
    }
}
