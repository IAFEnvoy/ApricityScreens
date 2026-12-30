package com.iafenvoy.apricityscreens.registry;

import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.*;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractFurnaceMenu;

import static com.iafenvoy.apricityscreens.api.ScreenBindings.target;
import static com.iafenvoy.apricityscreens.api.ScreenBindings.text;

/**
 * Installs vanilla screen IDs and menu value providers during registry initialization.
 */
public final class VanillaBindings {
    private VanillaBindings() {
    }

    /**
     * Registers the built-ins after the generic client providers.
     */
    public static void register() {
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
        target(Identifier.withDefaultNamespace("options"), OptionsScreen.class);
        target(Identifier.withDefaultNamespace("language"), LanguageSelectScreen.class);
        target(Identifier.withDefaultNamespace("accessibility"), AccessibilityOptionsScreen.class);
        target(Identifier.withDefaultNamespace("sound"), SoundOptionsScreen.class);
        target(Identifier.withDefaultNamespace("multiplayer"), JoinMultiplayerScreen.class);
        target(Identifier.withDefaultNamespace("worlds"), SelectWorldScreen.class);
        target(Identifier.withDefaultNamespace("credits"), CreditsAndAttributionScreen.class);
        target(Identifier.withDefaultNamespace("controls"), ControlsScreen.class);
        target(Identifier.withDefaultNamespace("video"), VideoSettingsScreen.class);
        target(Identifier.withDefaultNamespace("keybinds"), KeyBindsScreen.class);
        target(Identifier.withDefaultNamespace("mouse"), MouseSettingsScreen.class);
        target(Identifier.withDefaultNamespace("chat_options"), ChatOptionsScreen.class);
        target(Identifier.withDefaultNamespace("fonts"), FontOptionsScreen.class);
        target(Identifier.withDefaultNamespace("skin"), SkinCustomizationScreen.class);
        target(Identifier.withDefaultNamespace("resource_packs"), PackSelectionScreen.class);
        target(Identifier.withDefaultNamespace("advancements"), AdvancementsScreen.class);
        target(Identifier.withDefaultNamespace("stats"), StatsScreen.class);
        target(Identifier.withDefaultNamespace("death"), DeathScreen.class);
        target(Identifier.withDefaultNamespace("connect"), ConnectScreen.class);
        target(Identifier.withDefaultNamespace("create_world"), CreateWorldScreen.class);
        target(Identifier.withDefaultNamespace("edit_world"), EditWorldScreen.class);
        target(Identifier.withDefaultNamespace("progress"), ProgressScreen.class);
        target(Identifier.withDefaultNamespace("creative"), CreativeModeInventoryScreen.class);
        target(Identifier.withDefaultNamespace("crafting"), CraftingScreen.class);
        target(Identifier.withDefaultNamespace("beacon"), BeaconScreen.class);
        target(Identifier.withDefaultNamespace("cartography"), CartographyTableScreen.class);
        target(Identifier.withDefaultNamespace("grindstone"), GrindstoneScreen.class);
        target(Identifier.withDefaultNamespace("loom"), LoomScreen.class);
        target(Identifier.withDefaultNamespace("smithing"), SmithingScreen.class);
        target(Identifier.withDefaultNamespace("stonecutter"), StonecutterScreen.class);
        target(Identifier.withDefaultNamespace("hopper"), HopperScreen.class);
        target(Identifier.withDefaultNamespace("dispenser"), DispenserScreen.class);
        target(Identifier.withDefaultNamespace("merchant"), MerchantScreen.class);
        target(Identifier.withDefaultNamespace("crafter"), CrafterScreen.class);
        target(Identifier.withDefaultNamespace("horse"), HorseInventoryScreen.class);
        target(Identifier.withDefaultNamespace("lectern"), LecternScreen.class);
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
}
