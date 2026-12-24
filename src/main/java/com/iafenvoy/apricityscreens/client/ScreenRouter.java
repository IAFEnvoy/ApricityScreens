package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.mixin.RecipeAccessor;
import com.iafenvoy.apricityscreens.resource.ScreenRule;
import com.iafenvoy.apricityscreens.resource.ScreenRule.Mode;
import com.iafenvoy.apricityscreens.resource.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@EventBusSubscriber(modid = ApricityScreens.MOD_ID, value = Dist.CLIENT)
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
        event.addListener(Identifier.fromNamespaceAndPath(ApricityScreens.MOD_ID, "themes"), (ResourceManagerReloadListener) manager -> {
            List<Theme> loaded = Boolean.getBoolean("apricity_screens.disabled") ? List.of() : Theme.load(manager);
            clear();
            failed.clear();
            rules = loaded;
            ApricityScreens.LOGGER.info("Apricity Screens: {} rules", rules.size());
        });
    }

    private static void clear() {
        ThemePage previous = page;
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

    // Opening is cancellable and runs before the new widgets exist. Init.Post is
    // the first point where both the final screen and its native controls exist.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void initialized(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        select(screen);
        if (owner == screen && effectiveMode == Mode.REPLACE && selected != null)
            prepare(-1, -1, null);
    }

    private static void select(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (screen != mc.screen || rules.isEmpty()) return;
        if (screen instanceof RecipeAccessor recipes && recipes.apricityScreens$book().isVisible()) {
            clear();
            return;
        }
        if (!ApricityScreens.ENABLED.get() || ScreenBindings.suspended() || (mc.getOverlay() != null && !(mc.getOverlay() instanceof LoadingOverlay))) {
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
            if (screen instanceof ConfirmScreen || screen instanceof DisconnectedScreen || screen instanceof AlertScreen)
                return;
            for (Theme theme : rules) {
                ScreenRule rule = theme.rule();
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
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void before(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        if (replace(screen, event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick())) {
            ScreenInspector.draw(event);
            event.setCanceled(true);
        }
    }

    // LoadingOverlay draws the underlying screen directly, bypassing Render.Pre.
    public static boolean replace(Screen screen, GuiGraphicsExtractor graphics, int x, int y, float tick) {
        select(screen);
        if (screen != owner || screen != Minecraft.getInstance().screen || effectiveMode != Mode.REPLACE
                || selected == null || !prepare(x, y, graphics)) return false;
        graphics.nextStratum();
        if (screen instanceof AbstractContainerScreen<?>) {
            page.layer().draw(graphics, x, y, tick);
        } else if (!selected.rule().fullOverride()) {
            for (Renderable widget : screen.renderables) {
                if (widget instanceof AbstractWidget control) control.setAlpha(1);
                widget.extractRenderState(graphics, x, y, tick);
            }
        }
        graphics.extractDeferredElements(x, y, tick);
        return true;
    }

    @SubscribeEvent
    public static void background(ScreenEvent.Render.Background event) {
        draw(event, Mode.BACKGROUND);
    }

    @SubscribeEvent
    public static void decorate(ScreenEvent.Render.Foreground event) {
        draw(event, Mode.DECORATE);
    }

    @SubscribeEvent
    public static void overlay(ScreenEvent.Render.Post event) {
        draw(event, Mode.OVERLAY);
    }

    private static void draw(ScreenEvent.Render event, Mode mode) {
        if (event.getScreen() == owner && selected != null && effectiveMode == mode)
            prepare(event.getMouseX(), event.getMouseY(), event.getGuiGraphics());
    }

    private static boolean prepare(int x, int y, GuiGraphicsExtractor graphics) {
        try {
            if (page == null) page = new ThemePage(selected);
            page.prepare(owner);
            if (selected.rule().fullOverride() && owner instanceof AbstractContainerScreen<?> container)
                page.layout(container);
            else if (effectiveMode != Mode.OVERLAY)
                page.widgets(owner, selected.rule().fullOverride() && owner instanceof TitleScreen, x, y);
            if (graphics != null) page.draw(graphics);
            return true;
        } catch (RuntimeException ex) {
            failed.add(selected.id());
            ApricityScreens.LOGGER.warn("Theme {} failed; retaining native screen", selected.id(), ex);
            clear();
            return false;
        }
    }
}
