package com.iafenvoy.apricityscreens.render.page;

import com.mojang.blaze3d.platform.NativeImage;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.*;

/**
 * Page-owned textures. Only NeoForge metadata can supply a path inside an installed mod.
 */
final class PageIcons implements AutoCloseable {
    private static final int MAX_BYTES = 1024 * 1024;
    private final Map<String, List<Element>> pending = new LinkedHashMap<>();
    private final List<Identifier> textures = new ArrayList<>();
    private final String namespace = UUID.randomUUID().toString();

    void add(Element element) {
        String id = element.getAttribute("data-mod-icon");
        if ((this.pending.size() < 32 || this.pending.containsKey(id)) && id.matches("[a-z][a-z0-9_]{1,63}"))
            this.pending.computeIfAbsent(id, ignored -> new ArrayList<>()).add(element);
    }

    void update() {
        if (this.pending.isEmpty()) return;
        Iterator<Map.Entry<String, List<Element>>> it = this.pending.entrySet().iterator();
        Map.Entry<String, List<Element>> request = it.next();
        it.remove();
        // At most one decode per frame, shared by all occurrences in this page.
        ModList.get().getModContainerById(request.getKey()).ifPresent(container -> {
            try {
                Identifier id = this.load(container.getModInfo());
                if (id != null) {
                    this.textures.add(id);
                    request.getValue().forEach(element -> element.setAttribute("src", id.toString()));
                }
            } catch (IOException | RuntimeException ignored) {
                // Keep the author's original src when the installed logo is absent or invalid.
            }
        });
    }

    private Identifier load(IModInfo info) throws IOException {
        String path = info.getLogoFile().orElse("");
        if (!path.matches("(?i)[a-z0-9_][a-z0-9_./-]*\\.png") || path.contains("..") || path.contains("//"))
            return null;
        try (InputStream input = info.getOwningFile().getFile().getContents().openFile(path)) {
            if (input == null) return null;
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES || bytes.length < 24) return null;
            ByteBuffer header = ByteBuffer.wrap(bytes);
            if (header.getLong() != 0x89504E470D0A1A0AL || header.getInt() != 13 || header.getInt() != 0x49484452)
                return null;
            int width = header.getInt();
            int height = header.getInt();
            if (width < 1 || height < 1 || width > 512 || height > 512) return null;
            Identifier id = Identifier.fromNamespaceAndPath("apricity_screens", "logos/" + this.namespace + "/" + info.getModId());
            NativeImage pixels = NativeImage.read(bytes);
            DynamicTexture texture = null;
            try {
                texture = new DynamicTexture(id::toString, pixels);
                Minecraft.getInstance().getTextureManager().register(id, texture);
                return id;
            } catch (RuntimeException ex) {
                if (texture != null) texture.close();
                else pixels.close();
                throw ex;
            }
        }
    }

    @Override
    public void close() {
        this.pending.clear();
        for (Identifier id : this.textures) Minecraft.getInstance().getTextureManager().release(id);
        this.textures.clear();
    }
}
