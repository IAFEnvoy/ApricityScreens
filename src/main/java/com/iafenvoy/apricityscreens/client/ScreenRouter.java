package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.CustomScreens;
import com.iafenvoy.apricityscreens.api.ScreenAdapters;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.mixin.RecipeAccessor;
import com.iafenvoy.apricityscreens.resource.PageCompiler;
import com.iafenvoy.apricityscreens.resource.ScreenRule;
import com.iafenvoy.apricityscreens.resource.ScreenRule.Mode;
import com.iafenvoy.apricityscreens.resource.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

import java.util.*;

@EventBusSubscriber(modid = ApricityScreens.MOD_ID, value = Dist.CLIENT)
public final class ScreenRouter {
    private static ScreenAdapters.Entry<?> adapter;

    private static List<Theme> rules = List.of();
    private static final Set<Identifier> failed = new HashSet<>();
    private static boolean allowedFull;
    private static Mode effectiveMode;
    private static Screen childSource;
    private static Object visitLevel;
    private static Screen pendingResize;
    private static Screen owner;
    private static Theme selected;
    private static ThemePage page;
    private static Theme sky;
    private static ThemePage skyPage;
    private static String diagnostic = "";
    private static boolean reloadQueued;

    private static final Queue<Runnable> pending = new ArrayDeque<>();

    public static Optional<Identifier> activeAdapter() {
        return Optional.ofNullable(adapter).map(ScreenAdapters.Entry::id);
    }

    public static boolean ownsContainer(Object screen) {
        return screen == owner && page != null && page.layer() != null;
    }

    public static boolean replacesLabels(Object screen) {
        return ownsContainer(screen) && page.layer().customLabels();
    }

    @SubscribeEvent
    public static void beforeInit(ScreenEvent.Init.Pre event) {
        if (event.getScreen() == owner) clearForeground(false);
    }

    static void child(Runnable open) {
        Screen previous = childSource;
        childSource = Minecraft.getInstance().screen;
        try {
            open.run();
        } finally {
            childSource = previous;
        }
    }

    static boolean defer(Runnable task) {
        return pending.size() < 32 && pending.offer(task);
    }

    @SubscribeEvent
    public static void dispatch(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (visitLevel != mc.level || mc.screen == null) {
            if (visitLevel != mc.level) {
                pending.clear();
                reloadQueued = false;
            }
            visitLevel = mc.level;
            ResourceScreen.resetRoutes();
            if (owner != null) clear();
            PageVisit.clear();
        }
        drain();
    }

    static void drain() {
        for (int count = pending.size(); count > 0; count--) {
            Runnable action = pending.poll();
            if (action != null) {
                try {
                    action.run();
                } catch (RuntimeException failure) {
                    ApricityScreens.LOGGER.warn("Deferred page action failed", failure);
                }
            }
        }
    }

    static boolean failed(Identifier id) {
        return failed.contains(id);
    }

    static boolean beginExit() {
        return page != null && page.beginExit();
    }

    static String debug(int x, int y) {
        if (page == null) return diagnostic;
        return diagnostic + (selected == null ? "" : "priority=" + selected.rule().priority() + " pack="
                + selected.packOrder() + " mode=" + effectiveMode + "\n") + page.debug(x, y);
    }

    static boolean press(Screen screen, double x, double y, int button, boolean twice) {
        return owner == screen && page != null && page.input != null && page.input.press(x, y, button, twice);
    }

    static boolean release(Screen screen, double x, double y, int button) {
        return owner == screen && page != null && page.input != null && page.input.release(x, y, button);
    }

    static boolean key(Screen screen, int code, int modifiers) {
        return owner == screen && page != null && page.input != null && page.input.key(code, modifiers);
    }

    @SubscribeEvent
    public static void pressed(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!(e.getScreen() instanceof ResourceScreen) && press(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton(), e.isDoubleClick()))
            e.setCanceled(true);
    }

    @SubscribeEvent
    public static void released(ScreenEvent.MouseButtonReleased.Pre e) {
        if (!(e.getScreen() instanceof ResourceScreen) && release(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton()))
            e.setCanceled(true);
    }

    @SubscribeEvent
    public static void scroll(ScreenEvent.MouseScrolled.Pre e) {
        if (owner == e.getScreen() && page != null && page.input != null
                && page.input.manual(e.getMouseX(), e.getMouseY())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hotkey(InputEvent.Key e) {
        if (Minecraft.getInstance().screen == null && e.getAction() == 1) ResourceScreen.shortcut(e.getKey());
    }

    @SubscribeEvent
    public static void keys(ScreenEvent.KeyPressed.Pre e) {
        if (e.getKeyCode() == GLFW.GLFW_KEY_F8) return;
        if (!(e.getScreen() instanceof ResourceScreen) && (key(e.getScreen(), e.getKeyCode(), e.getKeyEvent().modifiers()) || blocked(e.getScreen()))) {
            e.setCanceled(true);
        } else if ((page == null || page.input == null || !page.input.modal()) && ResourceScreen.shortcut(e.getKeyCode())) {
            e.setCanceled(true);
        }
    }

    private static boolean blocked(Screen screen) {
        return owner == screen && page != null && page.input != null && page.input.modal();
    }

    @SubscribeEvent
    public static void keyUp(ScreenEvent.KeyReleased.Pre e) {
        if (blocked(e.getScreen())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void typed(ScreenEvent.CharacterTyped.Pre e) {
        if (blocked(e.getScreen())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void composing(ScreenEvent.Preedit.Pre e) {
        if (blocked(e.getScreen())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void dragging(ScreenEvent.MouseDragged.Pre e) {
        if (blocked(e.getScreen())) e.setCanceled(true);
    }

    static boolean refresh(Screen screen, ThemePage current) {
        if (owner != screen || page != current || !ResourceScreen.budget()) return false;
        clearForeground(false);
        select(screen);
        return selected != null && prepare(-1, -1, 0, null);
    }

    private static void releaseSky() {
        if (skyPage != null) skyPage.close();
        skyPage = null;
        sky = null;
    }

    // Closing precedes the next Init.Post. Keep the document through that handoff only.
    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre event) {
        if (sky != null && (owner == null || owner != Minecraft.getInstance().screen)) releaseSky();
    }

    @SubscribeEvent
    public static void register(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(ApricityScreens.MOD_ID, "themes"), (ResourceManagerReloadListener) ScreenRouter::reload);
    }

    static boolean reloadDevelopment() {
        if (reloadQueued || !ApricityScreens.DEVELOPER.get()) return false;
        reloadQueued = defer(() -> {
            reloadQueued = false;
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null || mc.getOverlay() != null) return;
            ResourceManager manager = mc.getResourceManager();
            if (selected == null || page == null || owner != mc.screen) {
                reload(manager);
                return;
            }
            try {
                PageCompiler.clear();
                Theme replacement = page.preview(manager);
                if (owner instanceof ResourceScreen custom) custom.replaceTheme(replacement);
                else rules = rules.stream().map(rule -> rule == selected ? replacement : rule).toList();
                diagnostic = "Reloaded " + replacement.id() + "\n";
                releaseSky();
                clearForeground(false);
                select(mc.screen);
                if (selected != null) prepare(-1, -1, 0, null);
            } catch (RuntimeException failure) {
                String message = "Preview " + (selected == null ? "?" : selected.id()) + ": " + failure.getMessage();
                diagnostic = message.substring(0, Math.min(180, message.length())) + "\n";
                ApricityScreens.LOGGER.warn("Preview failed", failure);
            }
        });
        return reloadQueued;
    }

    private static void reload(ResourceManager manager) {
        List<Theme> loaded = Boolean.getBoolean("apricity_screens.disabled") ? List.of() : Theme.load(manager);
        clear();
        PageVisit.clear();
        pendingResize = null;
        pending.clear();
        reloadQueued = false;
        diagnostic = "";
        PageAudio.releaseAll();
        PageCompiler.clear();
        failed.clear();
        rules = loaded;
        if (ApricityScreens.DEVELOPER.get())
            for (Theme rule : rules) PageDiagnostics.inspect(manager, rule, Map.of());
        ResourceScreen.reload(manager);
        ApricityScreens.LOGGER.info("Apricity Screens: {} rules", rules.size());
    }

    private static void clear() {
        releaseSky();
        clearForeground();
    }

    private static void clearForeground() {
        clearForeground(true);
    }

    private static void clearForeground(boolean finish) {
        Screen previousOwner = owner;
        ThemePage previous = page;
        page = null;
        selected = null;
        adapter = null;
        owner = null;
        if (previous != null) previous.close(finish);
        if (finish && previousOwner != null) PageVisit.leave(previousOwner);
    }

    // GLFW may issue several framebuffer callbacks before the next frame. Restore
    // native bounds before repositionElements, then measure only the final viewport.
    public static void beforeResize(Screen screen) {
        if (screen != Minecraft.getInstance().screen || (rules.isEmpty() && !(screen instanceof ResourceScreen)))
            return;
        pendingResize = screen;
        if (screen == owner) clearForeground(false);
    }

    @SubscribeEvent
    public static void closing(ScreenEvent.Closing event) {
        if (pendingResize == event.getScreen()) pendingResize = null;
        boolean finish = event.getScreen() != childSource;
        if (owner == event.getScreen()) clearForeground(finish);
        else if (finish) PageVisit.leave(event.getScreen());
    }

    public static Optional<Identifier> activeRule() {
        return page == null ? Optional.empty() : Optional.of(selected.id());
    }

    // Opening is cancellable and runs before the new widgets exist. Init.Post is
    // the first point where both the final screen and its native controls exist.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void initialized(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (screen == Minecraft.getInstance().screen) PageVisit.arrive(screen);
        if (screen == pendingResize) return;
        select(screen);
        if (owner == screen && effectiveMode == Mode.REPLACE && selected != null)
            prepare(-1, -1, 0, null);
    }

    private static boolean matchesCondition(Theme theme, Screen screen) {
        return theme.condition().isBlank() || PageRuntime.allowed(screen,
                CustomScreens.parent(screen), Map.of(), theme.condition());
    }

    private static void select(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (screen != mc.screen || (rules.isEmpty() && !(screen instanceof ResourceScreen))) return;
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
            clearForeground();
            owner = screen;
            boolean protectedScreen = screen instanceof ConfirmScreen || screen instanceof DisconnectedScreen || screen instanceof AlertScreen;
            if (screen instanceof ResourceScreen custom) {
                if (!custom.valid() || !allowedFull) return;
                selected = custom.definition.theme();
                if (failed.contains(selected.id())) {
                    selected = null;
                    return;
                }
                effectiveMode = Mode.REPLACE;
            } else for (Theme theme : rules) {
                ScreenRule rule = theme.rule();
                boolean panorama = rule.mode() == Mode.PANORAMA;
                if (failed.contains(theme.id()) || (protectedScreen && !panorama)) continue;
                if (!(panorama && rule.target().equals("*")) && !ScreenBindings.matches(rule.target(), screen))
                    continue;
                if (!matchesCondition(theme, screen)) continue;
                if (rule.fullOverride() && !allowedFull) continue;
                if (rule.fullOverride() && rule.mode() != Mode.REPLACE) continue;
                effectiveMode = rule.mode();
                if (effectiveMode == Mode.REPLACE) {
                    if (!rule.fullOverride() && screen.getClass() != TitleScreen.class) {
                        effectiveMode = Mode.DECORATE;
                    } else {
                        adapter = ScreenAdapters.resolve(rule.adapter(), screen, ScreenBindings.exact(rule.target(), screen));
                        if (adapter == null || (!rule.fullOverride() && ScreenAdapters.ownsWidgets(adapter) && !ScreenAdapters.isTitle(adapter)))
                            continue;
                    }
                }
                selected = theme;
                break;
            }
            Theme nextSky = null;
            if (selected != null && effectiveMode == Mode.REPLACE && selected.rule().sharedPanorama()) {
                for (Theme candidate : rules) {
                    ScreenRule rule = candidate.rule();
                    if (rule.mode() == Mode.PANORAMA && !rule.fullOverride() && !failed.contains(candidate.id())
                            && (rule.target().equals("*") || ScreenBindings.matches(rule.target(), screen)) && matchesCondition(candidate, screen)) {
                        nextSky = candidate;
                        break;
                    }
                }
                if (nextSky == null && !(screen instanceof ResourceScreen)) {
                    ApricityScreens.LOGGER.warn("No panorama for {}, retaining native screen", selected.id());
                    clear();
                    return;
                }
            }
            if (sky != nextSky) releaseSky();
            sky = nextSky;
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
        if (screen == pendingResize) pendingResize = null;
        select(screen);
        if (screen != owner || screen != Minecraft.getInstance().screen || effectiveMode != Mode.REPLACE
                || selected == null || !prepare(x, y, tick, graphics)) return false;
        graphics.nextStratum();
        if (screen instanceof AbstractContainerScreen<?> container) {
            container.extractRenderState(graphics, x, y, tick);
        } else if (!selected.rule().fullOverride() || !ScreenAdapters.ownsWidgets(adapter)) {
            for (Renderable widget : screen.renderables) {
                if (screen instanceof TitleScreen && widget instanceof AbstractWidget control) control.setAlpha(1);
                widget.extractRenderState(graphics, x, y, tick);
            }
        }
        graphics.extractDeferredElements(x, y, tick);
        return true;
    }

    // Only reached when vanilla actually requests its panorama, including title screen fades.
    public static boolean panorama(Screen screen, GuiGraphicsExtractor graphics, float tick) {
        if (screen != Minecraft.getInstance().screen || selected == null || owner != screen
                || effectiveMode != Mode.PANORAMA || !prepare(-1, -1, tick, graphics)) return false;
        graphics.nextStratum();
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
            prepare(event.getMouseX(), event.getMouseY(), event.getPartialTick(), event.getGuiGraphics());
    }

    private static boolean prepare(int x, int y, float tick, GuiGraphicsExtractor graphics) {
        try {
            // AUI batches all documents into one PIP. Create the sky first for paint order.
            if (sky != null) {
                if (skyPage == null) skyPage = new ThemePage(sky);
                skyPage.prepare(owner, null);
            }
            if (page == null) page = new ThemePage(selected, owner);
            if (graphics != null && owner instanceof ResourceScreen custom && custom.definition.background().equals("vanilla"))
                owner.extractBackground(graphics, x, y, tick);
            page.prepare(owner, sky == null ? null : skyPage);
            if (selected.rule().fullOverride() && owner instanceof AbstractContainerScreen<?> container)
                page.layout(container);
            else if (effectiveMode != Mode.OVERLAY && effectiveMode != Mode.PANORAMA)
                page.widgets(owner, selected.rule().fullOverride() && ScreenAdapters.isTitle(adapter), x, y);
            if (graphics != null) {
                page.draw(graphics, x, y);
                if (adapter != null) {
                    graphics.nextStratum();
                    if (page.layer() != null) page.layer().draw(graphics, x, y, tick, adapter);
                    else adapter.draw(owner, graphics, x, y, tick, (key, value, left, top, w, h, up) -> {
                        throw new IllegalStateException("Meters require a container");
                    });
                }
            }
            return true;
        } catch (RuntimeException | StackOverflowError ex) {
            if (selected == null) {
                clear();
                return false;
            }
            failed.add(selected.id());
            ApricityScreens.LOGGER.warn("Theme {} failed; retaining native screen", selected.id(), ex);
            clear();
            return false;
        }
    }
}
