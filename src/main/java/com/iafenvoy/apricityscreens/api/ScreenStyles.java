package com.iafenvoy.apricityscreens.api;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Client integrations opt in to sharing a local palette, never executable HTML or external CSS. */
public final class ScreenStyles {
    private static final Map<Identifier, Supplier<Palette>> PROVIDERS = new HashMap<>();
    private static final Pattern COLOR = Pattern.compile("(--[a-zA-Z0-9_-]+)\\s*:\\s*(#[a-fA-F0-9]{6})\\s*;");

    private ScreenStyles() {}

    public record Palette(String variant, Identifier stylesheet) {
        public Palette {
            if (!variant.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Invalid variant");
        }
    }

    public static void register(Identifier id, Supplier<Palette> provider) {
        if (PROVIDERS.putIfAbsent(id, provider) != null) throw new IllegalArgumentException("Duplicate palette " + id);
    }

    public static String resolve(String html, Identifier id) {
        Supplier<Palette> provider = PROVIDERS.get(id);
        if (provider == null) return html;
        Palette palette = provider.get();
        StringBuilder colors = new StringBuilder("body {");
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        List<Resource> stack = manager.getResourceStack(palette.stylesheet());
        for (int i = stack.size() - 1; i >= 0; i--) {
            Resource resource = stack.get(i);
            if (resource.sourcePackId().startsWith("server/")) continue;
            try (InputStream stream = resource.open()) {
                Matcher matcher = COLOR.matcher(new String(stream.readNBytes(65536), StandardCharsets.UTF_8));
                while (matcher.find()) colors.append(matcher.group(1)).append(':').append(matcher.group(2)).append(';');
                break;
            } catch (IOException ignored) {
                // Try the next local pack, then use the page defaults.
            }
        }
        return html.replace("{{variant}}", palette.variant()).replace("/* @palette */", colors.append('}').toString());
    }
}
