package com.iafenvoy.apricityscreens.registry.adapter;

import com.iafenvoy.apricityscreens.api.ScreenAdapters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.EnchantmentMenu;

public final class VanillaAdapters {
    private VanillaAdapters() {
    }

    /**
     * Registers built-in menu renderers with the adapter registry.
     */
    public static void register() {
        ScreenAdapters.register(Identifier.withDefaultNamespace("furnace"), FurnaceScreen.class, VanillaAdapters::furnace);
        ScreenAdapters.register(Identifier.withDefaultNamespace("smoker"), SmokerScreen.class, VanillaAdapters::furnace);
        ScreenAdapters.register(Identifier.withDefaultNamespace("blast_furnace"), BlastFurnaceScreen.class, VanillaAdapters::furnace);
        ScreenAdapters.register(Identifier.withDefaultNamespace("brewing_stand"), BrewingStandScreen.class, VanillaAdapters::brewing);
        ScreenAdapters.register(Identifier.withDefaultNamespace("anvil"), AnvilScreen.class, VanillaAdapters::anvil);
        ScreenAdapters.register(Identifier.withDefaultNamespace("enchanting_table"), EnchantmentScreen.class, VanillaAdapters::enchant);
    }

    private static void furnace(AbstractFurnaceScreen<?> screen, GuiGraphicsExtractor g, int mx, int my, float tick, ScreenAdapters.Meters meters) {
        int x = screen.getLeftPos(), y = screen.getTopPos();
        AbstractFurnaceMenu f = screen.getMenu();
        meters.bar("furnace:progress", f.getBurnProgress(), x + 79, y + 41, 24, 3, false);
        meters.bar("furnace:fuel", f.getLitProgress(), x + 61, y + 37, 6, 14, true);
    }

    private static void brewing(BrewingStandScreen screen, GuiGraphicsExtractor g, int mx, int my, float tick, ScreenAdapters.Meters meters) {
        int x = screen.getLeftPos(), y = screen.getTopPos();
        BrewingStandMenu b = screen.getMenu();
        meters.bar("brewing:progress", b.getBrewingTicks() == 0 ? 0 : 1 - b.getBrewingTicks() / 400f, x + 97, y + 16, 6, 28, true);
        meters.bar("brewing:fuel", b.getFuel() / 20f, x + 60, y + 44, 18, 4, false);
    }

    private static void anvil(AnvilScreen a, GuiGraphicsExtractor g, int mx, int my, float tick, ScreenAdapters.Meters meters) {
        int x = a.getLeftPos(), y = a.getTopPos();
        for (GuiEventListener child : a.children())
            if (child instanceof EditBox e)
                g.fill(e.getX() - 2, e.getY() - 2, e.getX() + e.getWidth() + 2, e.getY() + e.getHeight() + 2, 0xff273c43);
        if ((a.getMenu().getSlot(0).hasItem() || a.getMenu().getSlot(1).hasItem()) && !a.getMenu().getSlot(2).hasItem())
            g.text(Minecraft.getInstance().font, "×", x + 111, y + 49, 0xffb33623, false);
    }

    private static void enchant(EnchantmentScreen e, GuiGraphicsExtractor g, int mx, int my, float tick, ScreenAdapters.Meters meters) {
        int x = e.getLeftPos(), y = e.getTopPos();
        LocalPlayer player = Minecraft.getInstance().player;
        EnchantmentMenu menu = e.getMenu();
        for (int i = 0; i < 3; i++) {
            int left = x + 60, top = y + 14 + 19 * i, cost = menu.costs[i];
            boolean enabled = cost > 0 && menu.enchantClue[i] != -1 && (player.hasInfiniteMaterials() || (player.experienceLevel >= cost && menu.getGoldCount() > i));
            boolean hover = mx >= left && mx < left + 108 && my >= top && my < top + 19;
            g.fill(left, top, left + 108, top + 18, !enabled ? 0xff606772 : hover ? 0xff257c76 : 0xff274757);
            g.text(Minecraft.getInstance().font, (i + 1) + "  /  " + (cost == 0 ? "-" : cost), left + 6, top + 5, 0xffffffff, false);
        }
    }
}
