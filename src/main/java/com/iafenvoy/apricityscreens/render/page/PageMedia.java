package com.iafenvoy.apricityscreens.render.page;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.screen.dom.ElementAttributes;
import com.mojang.serialization.JsonOps;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class PageMedia {
    private final Document doc;
    private final Map<Element, ItemStack> items = new LinkedHashMap<>();
    private final Map<Element, Identifier> sprites = new LinkedHashMap<>();
    private final Map<Element, LivingEntity> models = new LinkedHashMap<>();
    private final Set<Element> failed = new HashSet<>();

    public PageMedia(Document doc) {
        this.doc = doc;
        Minecraft mc = Minecraft.getInstance();
        int itemCount = 0;
        for (Element e : doc.getElements()) {
            try {
                if (e.hasAttribute("data-item") && itemCount++ < 128) {
                    Identifier id = Identifier.parse(e.getAttribute("data-item"));
                    if (id.getPath().contains("..") || id.getPath().startsWith("/") || id.getPath().contains("//"))
                        throw new IllegalArgumentException("Invalid item id");
                    if (mc.level == null) {
                        Identifier sprite = id.withPath(p -> "textures/item/" + p + ".png");
                        if (mc.getResourceManager().getResource(sprite).isPresent()) this.sprites.put(e, sprite);
                        else this.models.put(e, null);
                        continue;
                    }
                    int count = Math.clamp((int) ElementAttributes.number(e, "data-count", 1), 1, 99);
                    ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow(), count);
                    if (e.hasAttribute("data-components")) {
                        if (e.getAttribute("data-components").length() > 4096)
                            throw new IllegalArgumentException("Preview components exceed 4096 characters");
                        JsonObject input = new JsonObject();
                        input.addProperty("id", id.toString());
                        input.addProperty("count", count);
                        JsonObject components = JsonParser.parseString(e.getAttribute("data-components")).getAsJsonObject();
                        for (String key : components.keySet())
                            if (!Set.of("minecraft:damage", "minecraft:dyed_color", "minecraft:enchantment_glint_override",
                                    "minecraft:custom_model_data", "minecraft:enchantments").contains(key))
                                throw new IllegalArgumentException("Unsupported display component " + key);
                        input.add("components", components);
                        stack = ItemStack.CODEC.parse(mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE), input).getOrThrow();
                    }
                    if ("true".equals(e.getAttribute("data-glint")))
                        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                    this.items.put(e, stack);
                } else if (e.hasAttribute("data-entity") && this.models.size() < 8) {
                    Identifier id = Identifier.parse(e.getAttribute("data-entity"));
                    LivingEntity entity = null;
                    if (mc.level != null && id.getNamespace().equals("minecraft")) {
                        if (id.getPath().equals("player")) entity = mc.player;
                        else if (BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElseThrow().create(mc.level, EntitySpawnReason.COMMAND) instanceof LivingEntity living)
                            entity = living;
                    }
                    this.models.put(e, entity);
                }
            } catch (RuntimeException ex) {
                ApricityScreens.LOGGER.warn("Invalid preview #{}: {}", e.id, ex.toString());
            }
        }
    }

    public void draw(GuiGraphicsExtractor g, Screen screen, int x, int y, Element hover) {
        for (Element e = hover; e != null; e = e.parentElement) {
            if (e.hasAttribute("data-tooltip")) {
                g.setTooltipForNextFrame(Component.translatable(e.getAttribute("data-tooltip")), x, y);
                break;
            }
            if (this.items.containsKey(e)) {
                g.setTooltipForNextFrame(Minecraft.getInstance().font, this.items.get(e), x, y);
                break;
            }
        }
        if (this.items.isEmpty() && this.models.isEmpty() && this.sprites.isEmpty()) return;
        g.nextStratum();
        for (Element e : this.sprites.keySet()) this.drawOne(g, screen, e, x, y);
        for (Element e : this.items.keySet()) this.drawOne(g, screen, e, x, y);
        for (Element e : this.models.keySet()) this.drawOne(g, screen, e, x, y);
    }

    private void drawOne(GuiGraphicsExtractor g, Screen screen, Element e, int x, int y) {
        if (this.failed.contains(e)) return;
        Element.DOMRect rect = e.getBoundingClientRect();
        Position a = this.doc.documentToGuiPosition(new Position(rect.left, rect.top));
        Position b = this.doc.documentToGuiPosition(new Position(rect.right, rect.bottom));
        int x0 = (int) a.x, y0 = (int) a.y, x1 = (int) b.x, y1 = (int) b.y;
        int size = Math.min(x1 - x0, y1 - y0);
        if (size < 1 || x1 < 0 || y1 < 0 || x0 >= screen.width || y0 >= screen.height) return;
        int left = x0, top = y0, right = x1, bottom = y1;
        for (Element p = e; p != null; p = p.parentElement) {
            if ("none".equals(p.getComputedStyle().display)) return;
            if (!p.canScroll() && !p.hasAttribute("data-scroll")) continue;
            Element.DOMRect clip = p.getBoundingClientRect();
            Position lo = this.doc.documentToGuiPosition(new Position(clip.left, clip.top));
            Position hi = this.doc.documentToGuiPosition(new Position(clip.right, clip.bottom));
            left = Math.max(left, (int) lo.x);
            top = Math.max(top, (int) lo.y);
            right = Math.min(right, (int) hi.x);
            bottom = Math.min(bottom, (int) hi.y);
        }
        if (right <= left || bottom <= top) return;
        g.enableScissor(left, top, right, bottom);
        try {
            float scale = (float) Math.clamp(ElementAttributes.number(e, "data-scale", 1), .01, 8);
            if (this.sprites.containsKey(e)) {
                g.blit(this.sprites.get(e), x0, y0, x0 + size, y0 + size, 0, 1, 0, 1);
            } else if (this.items.containsKey(e)) {
                g.pose().pushMatrix();
                try {
                    g.pose().translate((x0 + x1 - size * scale) / 2, (y0 + y1 - size * scale) / 2);
                    g.pose().scale(size * scale / 16);
                    g.item(this.items.get(e), 0, 0);
                    g.itemDecorations(Minecraft.getInstance().font, this.items.get(e), 0, 0);
                } finally {
                    g.pose().popMatrix();
                }
            } else if (this.models.get(e) != null) {
                LivingEntity entity = this.models.get(e);
                int zoom = Math.max(1, (int) (scale * size * .48));
                if ("true".equals(e.getAttribute("data-follow")))
                    InventoryScreen.extractEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, zoom, .06f, x, y, entity);
                else {
                    double yaw = ElementAttributes.number(e, "data-yaw", 0);
                    if (!ApricityScreens.REDUCE_MOTION.get())
                        yaw += System.nanoTime() * 1e-9 * ElementAttributes.number(e, "data-spin", 0) % 360;
                    InventoryScreen.renderEntityInInventoryFollowsAngle(g, x0, y0, x1, y1, zoom, .06f,
                            (float) yaw / 20, (float) Math.clamp(ElementAttributes.number(e, "data-pitch", 0), -90, 90) / 20, entity);
                }
            } else
                g.text(Minecraft.getInstance().font, e.hasAttribute("data-fallback") ? e.getAttribute("data-fallback") : "—", x0, y0, 0xffffffff);
        } catch (RuntimeException ex) {
            this.failed.add(e);
            ApricityScreens.LOGGER.warn("Preview #{} failed: {}", e.id, ex.toString());
        } finally {
            g.disableScissor();
        }
    }
}
