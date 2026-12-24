package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.resource.ScreenRule.Mode;
import com.iafenvoy.apricityscreens.resource.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.*;
import com.iafenvoy.apricityscreens.mixin.RecipeAccessor;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.*;

@EventBusSubscriber(modid = ApricityScreens.MODID, value = Dist.CLIENT)
public final class ScreenRouter {
    private static final Set<Class<?>> SUPPORTED = Set.of(InventoryScreen.class, FurnaceScreen.class,
            BlastFurnaceScreen.class, SmokerScreen.class, ContainerScreen.class, ShulkerBoxScreen.class,
            BrewingStandScreen.class, AnvilScreen.class, EnchantmentScreen.class);

    public static boolean ownsContainer(Object screen) {
        return screen == owner && page != null && page.layer() != null;
    }

    public static boolean replacesLabels(Object screen) {
        return ownsContainer(screen) && page.layer().customLabels;
    }

    @SubscribeEvent
    public static void beforeInit(ScreenEvent.Init.Pre event) {
        if (event.getScreen() == owner) clear();
    }

    private static List<Theme> rules = List.of();
    private static final Set<Identifier> failed = new HashSet<>();
    private static boolean allowedFull;
    private static Mode effectiveMode;
    private static Screen owner;
    private static Theme selected;
    private static ThemePage page;

    @SubscribeEvent
    public static void register(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(ApricityScreens.MODID, "themes"),
                (ResourceManagerReloadListener) manager -> {
                    var loaded = Boolean.getBoolean("apricity_screens.disabled") ? List.<Theme>of() : Theme.load(manager);
                    clear();
                    failed.clear();
                    rules = loaded;
                    ApricityScreens.LOGGER.info("Apricity Screens: {} rules", rules.size());
                });
    }

    private static void clear() {
        var previous = page;
        page = null;
        selected = null;
        owner = null;
        if (previous != null) previous.close();
    }

    @SubscribeEvent
    public static void closing(ScreenEvent.Closing event) {
        if (owner == event.getScreen()) clear();
    }

    public static Optional<Identifier> activeRule() {
        return page == null ? Optional.empty() : Optional.of(selected.id());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void before(ScreenEvent.Render.Pre event) {
        var screen = event.getScreen();
        var mc = Minecraft.getInstance();
        if (screen != mc.screen || rules.isEmpty()) return;
        if (screen instanceof RecipeAccessor recipes && recipes.apricityScreens$book().isVisible()) {
            clear();
            return;
        }
        if (!ApricityScreens.ENABLED.get() || ScreenBindings.suspended() || mc.getOverlay() != null) {
            clear();
            return;
        }
        if (allowedFull != ApricityScreens.ALLOW_FULL.get()) {
            clear();
            allowedFull = ApricityScreens.ALLOW_FULL.get();
        }
        if (owner != screen) {
            clear();
            owner = screen;
            if (screen instanceof ConfirmScreen || screen instanceof DisconnectedScreen || screen instanceof AlertScreen) return;
            for (var theme : rules) {
                var rule = theme.rule();
                if (failed.contains(theme.id()) || !ScreenBindings.matches(rule.target(), screen)) continue;
                if (rule.fullOverride() && !allowedFull) continue;
                if (rule.fullOverride() && rule.mode() != Mode.REPLACE) continue;
                effectiveMode = rule.mode();
                if (effectiveMode == Mode.REPLACE && screen.getClass() != TitleScreen.class) {
                    if (!(screen instanceof AbstractContainerScreen<?>)) continue;
                    if (!rule.fullOverride()) effectiveMode = Mode.DECORATE;
                    else if (!SUPPORTED.contains(screen.getClass())) continue;
                }
                selected = theme;
                break;
            }
        }
        // Replace the title presentation, not its input tree or the parent passed to child screens.
        if (draw(event, Mode.REPLACE)) {
            var graphics = event.getGuiGraphics();
            graphics.nextStratum();
            if (screen instanceof AbstractContainerScreen<?> container) {
                page.layer().draw(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            } else if (!selected.rule().fullOverride()) {
                for (var widget : screen.renderables) {
                    if (widget instanceof AbstractWidget control) control.setAlpha(1);
                    widget.extractRenderState(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
                }
            }
            graphics.extractDeferredElements(event.getMouseX(), event.getMouseY(), event.getPartialTick());
            ScreenInspector.draw(event);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent public static void background(ScreenEvent.Render.Background event) { draw(event, Mode.BACKGROUND); }
    @SubscribeEvent public static void decorate(ScreenEvent.Render.Foreground event) { draw(event, Mode.DECORATE); }
    @SubscribeEvent public static void overlay(ScreenEvent.Render.Post event) { draw(event, Mode.OVERLAY); }

    private static boolean draw(ScreenEvent.Render event, Mode mode) {
        if (event.getScreen() != owner || selected == null || effectiveMode != mode) return false;
        try {
            if (page == null) page = new ThemePage(selected);
            page.draw(owner, event.getGuiGraphics());
            if (selected.rule().fullOverride() && owner instanceof AbstractContainerScreen<?> container)
                page.layout(container);
            else if (mode != Mode.OVERLAY)
                page.widgets(owner, selected.rule().fullOverride() && owner instanceof TitleScreen, event.getMouseX(), event.getMouseY());
            return true;
        } catch (RuntimeException ex) {
            failed.add(selected.id());
            ApricityScreens.LOGGER.warn("Theme {} failed; retaining native screen", selected.id(), ex);
            clear();
            return false;
        }
    }
}
