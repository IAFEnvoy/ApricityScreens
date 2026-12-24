package com.iafenvoy.apricityscreens.resource;

import com.google.gson.JsonParser;
import com.iafenvoy.apricityscreens.ApricityScreens;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public record Theme(Identifier id, ScreenRule rule, String html, int packOrder) {
    private static final String ROOT = ApricityScreens.MOD_ID + "/";

    public String path() {
        return ROOT + this.rule.page().getNamespace() + "/" + this.rule.page().getPath() + ".html";
    }

    private static String read(Resource resource) throws IOException {
        // Server resource packs must not inject executable pages into local menus.
        if (resource.sourcePackId().startsWith("server/")) throw new IOException("Server pack");
        try (InputStream stream = resource.open()) {
            byte[] bytes = stream.readNBytes(524289);
            if (bytes.length > 524288) throw new IOException("Theme resource exceeds 512 KiB");
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    public static List<Theme> load(ResourceManager manager) {
        List<String> order = manager.listPacks().map(PackResources::packId).toList();
        List<Theme> themes = new ArrayList<>();
        manager.listResources(ROOT + "rules", id -> id.getPath().endsWith(".json")).forEach((id, resource) -> {
            try {
                ScreenRule rule = ScreenRule.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(read(resource))).getOrThrow();
                if (!rule.enabled()) return;
                Identifier page = rule.page().withPath(path -> ROOT + "pages/" + path + ".html");
                Resource source = manager.getResourceOrThrow(page);
                if (!source.sourcePackId().equals(resource.sourcePackId()))
                    throw new IOException("Page and rule need the same pack");
                String html = read(source);
                String lower = html.toLowerCase(Locale.ROOT);
                if (!lower.contains("<body") || !lower.contains("</body>") || lower.contains("<script") || lower.contains("<link")
                        || lower.contains("aui-mouse-events") || lower.contains("<iframe") || lower.contains("@import"))
                    throw new IOException("Expected a self-contained, passive HTML page");
                themes.add(new Theme(id, rule, html, order.indexOf(resource.sourcePackId())));
            } catch (Exception ex) {
                ApricityScreens.LOGGER.warn("Skipping theme {}: {}", id, ex.toString());
            }
        });
        themes.sort(Comparator.comparingInt((Theme t) -> t.rule.priority()).thenComparingInt(Theme::packOrder).reversed().thenComparing(Theme::id));
        return List.copyOf(themes);
    }
}
