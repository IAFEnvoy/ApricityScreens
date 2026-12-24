package com.iafenvoy.apricityscreens.api;

import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractFurnaceMenu;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Client thread only. The host owns input, slots and network synchronization.
 */
public final class ScreenBindings {
    private static final Map<String, Class<? extends Screen>> TYPES = new HashMap<>();
    private static final Map<Identifier, Function<Screen, String>> TEXT = new HashMap<>();
    private static int holds;

    static {
        target(Identifier.withDefaultNamespace("title"), TitleScreen.class);
        target(Identifier.withDefaultNamespace("inventory"), InventoryScreen.class);
        target(Identifier.withDefaultNamespace("furnace"), FurnaceScreen.class);
        target(Identifier.withDefaultNamespace("chest"), ContainerScreen.class);
        target(Identifier.withDefaultNamespace("shulker_box"), ShulkerBoxScreen.class);
        target(Identifier.withDefaultNamespace("smoker"), SmokerScreen.class);
        target(Identifier.withDefaultNamespace("blast_furnace"), BlastFurnaceScreen.class);
        target(Identifier.withDefaultNamespace("anvil"), AnvilScreen.class);
        target(Identifier.withDefaultNamespace("brewing_stand"), BrewingStandScreen.class);
        target(Identifier.withDefaultNamespace("enchanting_table"), EnchantmentScreen.class);
        target(Identifier.withDefaultNamespace("pause"), PauseScreen.class);
        target(Identifier.withDefaultNamespace("level_loading"), LevelLoadingScreen.class);
        text(Identifier.parse("container:inventory"), screen -> Component.translatable("container.inventory").getString());
        text(Identifier.parse("container:rows"), screen -> screen instanceof ContainerScreen c ? Integer.toString(c.getMenu().getRowCount()) : "");
        text(Identifier.parse("anvil:cost"), screen -> screen instanceof AnvilScreen c ? Integer.toString(c.getMenu().getCost()) : "");
        text(Identifier.parse("brewing:fuel"), screen -> screen instanceof BrewingStandScreen c ? Integer.toString(c.getMenu().getFuel()) : "");
        text(Identifier.parse("brewing:ticks"), screen -> screen instanceof BrewingStandScreen c ? Integer.toString(c.getMenu().getBrewingTicks()) : "");
        text(Identifier.parse("screen:title"), screen -> screen.getTitle().getString());
        text(Identifier.parse("container:slots"), screen -> screen instanceof AbstractContainerScreen<?> c ? Integer.toString(c.getMenu().slots.size()) : "");
        text(Identifier.parse("furnace:progress"), screen -> screen instanceof AbstractContainerScreen<?> c && c.getMenu() instanceof AbstractFurnaceMenu f ? Math.round(f.getBurnProgress() * 100) + "%" : "");
    }

    private ScreenBindings() {
    }

    public static void target(Identifier id, Class<? extends Screen> type) {
        if (TYPES.putIfAbsent(id.toString(), type) != null) throw new IllegalArgumentException(id.toString());
    }

    public static void text(Identifier id, Function<Screen, String> provider) {
        if (TEXT.putIfAbsent(id, provider) != null) throw new IllegalArgumentException(id.toString());
    }

    public static String read(Identifier id, Screen screen) {
        Function<Screen, String> provider = TEXT.get(id);
        return provider == null ? "" : provider.apply(screen);
    }

    public static boolean exact(String target, Screen screen) {
        return TYPES.get(target) == screen.getClass() || target.equals(screen.getClass().getName());
    }

    public static boolean matches(String target, Screen screen) {
        if (screen instanceof ContainerScreen chest) {
            ComponentContents content = chest.getTitle().getContents();
            boolean barrel = content instanceof TranslatableContents tr && tr.getKey().equals("container.barrel");
            if (target.equals("minecraft:barrel")) return barrel;
            if (target.equals("minecraft:chest") && barrel) return false;
            if (target.equals("minecraft:storage")) return true;
        }
        return exact(target, screen) || (target.equals("minecraft:container") && screen instanceof AbstractContainerScreen<?>);
    }

    public static boolean suspended() {
        return holds != 0;
    }

    public static AutoCloseable suspend() {
        holds++;
        return new AutoCloseable() {
            private boolean released;

            @Override
            public void close() {
                if (!this.released) holds--;
                this.released = true;
            }
        };
    }
}
