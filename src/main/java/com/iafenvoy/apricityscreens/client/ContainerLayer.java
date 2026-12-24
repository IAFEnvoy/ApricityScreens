package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.mixin.RecipeAccessor;
import net.minecraft.client.gui.components.ImageButton;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;

import java.util.*;

/** Active for a single full-replacement page; never constructs a menu or changes its contents. */
final class ContainerLayer implements AutoCloseable {
    private final AbstractContainerScreen<?> screen;
    private final Document document;
    private final Element panel;
    private final Bounds original;
    private final SlotLayout layout;
    private final int panelColor;
    private final Meter fuel, progress;
    private final Map<String, Bounds> meterBounds = new HashMap<>();
    private final Map<String, Meter> meters = new LinkedHashMap<>();
    final boolean customLabels;

    record Skin(int fill, int border) {
        Skin override(Element node) {
            return new Skin(color(node, "slot", fill), color(node, "border", border));
        }
    }

    private static int color(Element node, String name, int fallback) {
        String value = node.getAttribute("data-" + name);
        if (value == null || value.isBlank()) return fallback;
        if (!value.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) throw new IllegalArgumentException("Invalid color " + value);
        int rgb = Integer.parseUnsignedInt(value.substring(1), 16);
        return value.length() == 7 ? 0xff000000 | rgb : rgb;
    }

    private record Meter(Element node, int track, int fill, boolean vertical) {
        void draw(GuiGraphicsExtractor g, Bounds box, float fraction) {
            draw(g, box, fraction, vertical);
        }

        void draw(GuiGraphicsExtractor g, Bounds box, float fraction, boolean vertical) {
            int x = box.x(), y = box.y(), w = box.width(), h = box.height();
            g.fill(x, y, x+w, y+h, track);
            float value = Math.clamp(fraction, 0f, 1f);
            if (vertical) g.fill(x, y+h-Math.round(h*value), x+w, y+h, fill);
            else g.fill(x, y, x+Math.round(w*value), y+h, fill);
        }
    }

    ContainerLayer(Document doc, AbstractContainerScreen<?> screen) {
        this.screen = screen;
        document = doc;
        original = Bounds.panel(screen);
        panel = doc.querySelector("[data-container]");
        customLabels = "html".equals(doc.body.getAttribute("data-labels"));
        panelColor = color(doc.body, "panel", 0xFFE0E8E4);
        int track = color(doc.body, "track", 0xFF91AAA4);
        fuel = new Meter(null, track, color(doc.body, "fuel", 0xFFCE682A), true);
        progress = new Meter(null, track, color(doc.body, "progress", 0xFF187967), false);
        Skin defaults = new Skin(0xFF456065, 0).override(doc.body);
        for (var node : doc.querySelectorAll("[data-meter]")) {
            String key = node.getAttribute("data-meter");
            if (!Set.of("furnace:progress", "furnace:fuel", "brewing:progress", "brewing:fuel").contains(key))
                throw new IllegalArgumentException("Unknown meter: " + key);
            meters.put(key, new Meter(node, color(node,"track",0xFF91AAA4), color(node,"fill",0xFF187967),
                    "up".equals(node.getAttribute("data-direction"))));
        }
        layout = new SlotLayout(doc, screen, defaults);
    }

    void update(NativeControls controls) {
        if (panel != null) {
            var b = Bounds.read(document, panel, screen);
            if (screen instanceof EnchantmentScreen && (b.width() < 168 || b.height() < 71))
                throw new IllegalArgumentException("Panel clips enchantment choices");
            b.apply(screen);
        }
        controls.layout(screen, false, 0, 0, screen.getLeftPos()-original.x(), screen.getTopPos()-original.y());
        layout.apply(screen);
        meters.forEach((key, meter) -> meterBounds.put(key, Bounds.read(document, meter.node, screen)));
    }

    private void bar(GuiGraphicsExtractor g, String key, float value, int x, int y, int w, int h, boolean up) {
        Meter meter = meters.get(key);
        if (meter != null) meter.draw(g, meterBounds.get(key), value);
        else (key.endsWith(":fuel") ? fuel : progress).draw(g, new Bounds(x,y,w,h), value, up);
    }

    void draw(GuiGraphicsExtractor g, int mx, int my, float tick) {
        int x = screen.getLeftPos(), y = screen.getTopPos();
        if (panel == null) g.fill(x, y, x + screen.getImageWidth(), y + screen.getImageHeight(), panelColor);
        for (var slot : screen.getMenu().slots) {
            if (!slot.isActive()) continue;
            int left = x + slot.x, top = y + slot.y;
            var skin = layout.skin(slot.index);
            if (skin.border != 0) g.outline(left-1, top-1, 18, 18, skin.border);
            g.fill(left, top, left + 16, top + 16, skin.fill);
        }
        if (screen.getMenu() instanceof AbstractFurnaceMenu f) {
            bar(g,"furnace:progress", f.getBurnProgress(), x+79,y+41,24,3,false);
            bar(g,"furnace:fuel", f.getLitProgress(), x+61,y+37,6,14,true);
        } else if (screen.getMenu() instanceof BrewingStandMenu b) {
            bar(g,"brewing:progress", b.getBrewingTicks() == 0 ? 0 : 1-b.getBrewingTicks()/400f, x+97,y+16,6,28,true);
            bar(g,"brewing:fuel", b.getFuel()/20f, x+60,y+44,18,4,false);
        } else if (screen instanceof AnvilScreen a) {
            for (var child : a.children()) if (child instanceof EditBox e)
                g.fill(e.getX()-2,e.getY()-2,e.getX()+e.getWidth()+2,e.getY()+e.getHeight()+2,0xff273c43);
            if ((a.getMenu().getSlot(0).hasItem() || a.getMenu().getSlot(1).hasItem()) && !a.getMenu().getSlot(2).hasItem())
                g.text(Minecraft.getInstance().font,"×",x+111,y+49,0xffb33623,false);
        } else if (screen instanceof EnchantmentScreen e) {
            var player = Minecraft.getInstance().player;
            var menu = e.getMenu();
            for (int i=0; i<3; i++) {
                int left=x+60, top=y+14+19*i, cost=menu.costs[i];
                boolean enabled = cost>0 && menu.enchantClue[i]!=-1 && (player.hasInfiniteMaterials() ||
                        (player.experienceLevel>=cost && menu.getGoldCount()>i));
                boolean hover = mx>=left && mx<left+108 && my>=top && my<top+19;
                g.fill(left,top,left+108,top+18,!enabled ? 0xff606772 : hover ? 0xff257c76 : 0xff274757);
                g.text(Minecraft.getInstance().font, (i+1)+"  /  "+(cost==0 ? "-" : cost), left+6,top+5,0xffffffff,false);
            }
        }
        g.nextStratum();
        screen.extractRenderState(g, mx, my, tick);
    }

    @Override public void close() {
        layout.close();
        if (panel != null) original.apply(screen);
        // Vanilla toggled the book using the theme width before this teardown.
        if (screen instanceof RecipeAccessor recipes && recipes.apricityScreens$book().isVisible()) {
            int left = recipes.apricityScreens$book().updateScreenPosition(screen.width, original.width());
            new Bounds(left, original.y(), original.width(), original.height()).apply(screen);
            var pos = recipes.apricityScreens$buttonPosition();
            for (var child : screen.children()) if (child instanceof ImageButton button) {
                button.setPosition(pos.x(), pos.y());
                break;
            }
        }
    }
}
