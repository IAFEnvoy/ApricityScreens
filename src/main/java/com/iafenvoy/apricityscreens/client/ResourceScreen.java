package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.CustomScreens;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.resource.ScreenDefinition;
import com.iafenvoy.apricityscreens.resource.Theme;
import com.iafenvoy.apricityscreens.runtime.action.ActionQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.*;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.Function;

public final class ResourceScreen extends Screen {
    private static Map<Identifier, ScreenDefinition> definitions = Map.of();
    private static final ArrayDeque<NativeRoute> nativeRoutes = new ArrayDeque<>();
    private static long lastWindow;
    private static int transitions;
    private static boolean opening;
    private final Screen parent;
    private final Object world;
    ScreenDefinition definition;
    final Map<String, String> variables, session;
    private long exitAt;
    private boolean toRoot;

    /**
     * Returns the currently loaded resource definition for this visit.
     */
    public ScreenDefinition definition() {
        return this.definition;
    }

    private ResourceScreen(ScreenDefinition definition, Screen parent, Map<String, String> params) {
        super(Component.translatable(definition.title()));
        this.definition = definition;
        this.parent = parent;
        this.world = Minecraft.getInstance().level;
        this.variables = new HashMap<>(definition.defaults());
        this.variables.putAll(params);
        this.session = parent instanceof ResourceScreen p ? p.session : new HashMap<>();
    }

    static void reload(ResourceManager manager) {
        resetRoutes();
        definitions = Boolean.getBoolean("apricity_screens.disabled") ? Map.of() : ScreenDefinition.load(manager);
        if (ApricityScreens.DEVELOPER.get()) {
            for (ScreenDefinition def : definitions.values()) {
                PageDiagnostics.inspect(manager, def.theme(), def.defaults());
                try {
                    if (!def.open().isBlank()) ActionQueue.parse(def.open());
                    if (!def.close().isBlank()) ActionQueue.parse(def.close());
                } catch (RuntimeException invalid) {
                    ApricityScreens.LOGGER.warn("Invalid on_open/on_close in {}: {}", def.theme().id(), invalid.toString());
                }
            }
        }
        CustomScreens.notifyListeners(null, false);
    }

    static boolean shortcut(int key) {
        if (key < 290 || key > 314 || key == 297) return false;
        Screen screen = Minecraft.getInstance().screen;
        if (screen != null && !(screen instanceof ResourceScreen || screen instanceof TitleScreen || screen instanceof PauseScreen))
            return false;
        for (Map.Entry<Identifier, ScreenDefinition> entry : definitions.entrySet())
            if (entry.getValue().hotkey() == key) return CustomScreens.open(entry.getKey());
        return false;
    }

    static boolean validParameters(Map<String, String> params) {
        if (params == null || params.size() > 128) return false;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank() || key.startsWith("__") || key.length() > 64
                    || entry.getValue() == null || entry.getValue().length() > 2048) return false;
        }
        return true;
    }

    public static boolean open(Identifier id, Map<String, String> params, Function<Screen, Screen> factory) {
        Minecraft mc = Minecraft.getInstance();
        Screen parent = mc.screen;
        if (!validParameters(params) || !mc.isSameThread() || opening || mc.getOverlay() != null || !ApricityScreens.clientExtensionsEnabled()
                || ScreenBindings.suspended() || parent instanceof AbstractContainerScreen<?> || parent instanceof ConfirmScreen
                || parent instanceof DisconnectedScreen || parent instanceof AlertScreen || parent instanceof ChatScreen)
            return false;
        Set<Screen> path = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Screen cursor = parent; cursor != null; cursor = parentOf(cursor)) {
            if (!path.add(cursor) || path.size() > 16) return false;
            if (cursor instanceof ResourceScreen p) {
                if (p.exitAt != 0 || p.definition.theme().id().equals(id) || !p.valid()) return false;
            } else {
                NativeRoute route = route(cursor);
                if (route == null) break;
                if (route.id.equals(id)) return false;
            }
            if (path.size() == 16) return false;
        }
        opening = true;
        try {
            Screen next;
            if (factory != null) next = factory.apply(parent);
            else if (!definitions.containsKey(id) && id.getNamespace().equals("minecraft"))
                next = switch (id.getPath()) {
                    case "controls" -> new ControlsScreen(parent, mc.options);
                    case "keybinds" -> new KeyBindsScreen(parent, mc.options);
                    case "mouse" -> new MouseSettingsScreen(parent, mc.options);
                    case "chat_options" -> new ChatOptionsScreen(parent, mc.options);
                    case "fonts" -> new FontOptionsScreen(parent, mc.options);
                    case "skin" -> new SkinCustomizationScreen(parent, mc.options);
                    case "video" -> new VideoSettingsScreen(parent, mc, mc.options);
                    case "credits" -> new CreditsAndAttributionScreen(parent);
                    case "advancements" -> mc.player == null ? null :
                            new AdvancementsScreen(mc.player.connection.getAdvancements(), parent);
                    case "stats" -> mc.player == null ? null :
                            new StatsScreen(parent, mc.player.getStats());
                    case "resource_packs" -> new PackSelectionScreen(
                            mc.getResourcePackRepository(), repository -> {
                        mc.options.updateResourcePacks(repository);
                        mc.setScreen(parent);
                    }, mc.getResourcePackDirectory(), Component.translatable("resourcePack.title"));
                    case "options" -> new OptionsScreen(parent, mc.options, mc.level != null);
                    case "language" -> new LanguageSelectScreen(parent, mc.options, mc.getLanguageManager());
                    case "multiplayer" -> mc.level != null || mc.isDemo() || !mc.allowsMultiplayer() ? null :
                            mc.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(parent) : new SafetyScreen(parent);
                    case "accessibility" -> new AccessibilityOptionsScreen(parent, mc.options);
                    case "sound" -> new SoundOptionsScreen(parent, mc.options);
                    case "worlds" -> mc.level == null && !mc.isDemo() ? new SelectWorldScreen(parent) : null;
                    default -> null;
                };
            else {
                ScreenDefinition def = definitions.get(id);
                if (def == null || !ApricityScreens.ALLOW_FULL.get() || !validParameters(def.defaults())) return false;
                ResourceScreen candidate = new ResourceScreen(def, parent, params);
                if (!def.condition().isBlank() && !PageRuntime.allowed(candidate, parent, candidate.variables, def.condition()))
                    return false;
                next = candidate;
            }
            if (next == null || next == parent || path.contains(next) || !budget()) return false;
            if (!(next instanceof ResourceScreen)) {
                nativeRoutes.removeIf(route -> route.child.get() == null || route.child.get() == next);
                while (nativeRoutes.size() >= 32) nativeRoutes.removeLast();
                nativeRoutes.push(new NativeRoute(id, new WeakReference<>(next), new WeakReference<>(parent)));
            }
            try {
                ScreenRouter.child(() -> mc.setScreen(next));
            } finally {
                if (mc.screen != next) nativeRoutes.removeIf(route -> route.child.get() == next);
            }
            if (mc.screen == next && next instanceof ResourceScreen custom && ScreenRouter.failed(id)) {
                custom.restore(false);
                return false;
            }
            return mc.screen == next;
        } catch (RuntimeException e) {
            ApricityScreens.LOGGER.warn("Cannot open {}: {}", id, e.toString());
            return false;
        } finally {
            opening = false;
        }
    }

    static boolean budget() {
        long now = System.nanoTime();
        if (lastWindow == 0 || now - lastWindow > 1_000_000_000L) {
            lastWindow = now;
            transitions = 0;
        }
        return ++transitions <= 40;
    }

    void replaceTheme(Theme replacement) {
        if (!this.valid() || !replacement.id().equals(this.definition.theme().id()))
            throw new IllegalStateException("Stale screen");
        ScreenDefinition d = this.definition;
        this.definition = new ScreenDefinition(replacement, d.title(), d.background(), d.escape(), d.pause(),
                d.hotkey(), d.condition(), d.defaults(), d.exitMillis(), d.open(), d.close(), d.pack());
        TreeMap<Identifier, ScreenDefinition> updated = new TreeMap<>(definitions);
        updated.put(replacement.id(), this.definition);
        definitions = Collections.unmodifiableMap(updated);
    }

    boolean valid() {
        return Minecraft.getInstance().level == this.world && definitions.get(this.definition.theme().id()) == this.definition;
    }

    public static Screen parentOf(Screen screen) {
        if (screen instanceof ResourceScreen p) return p.world == Minecraft.getInstance().level ? p.parent : null;
        NativeRoute route = route(screen);
        return route == null ? null : route.parent.get();
    }

    static void resetRoutes() {
        nativeRoutes.clear();
    }

    private static NativeRoute route(Screen screen) {
        if (screen != null) for (NativeRoute route : nativeRoutes)
            if (route.child.get() == screen) return route;
        return null;
    }

    public static boolean leave(boolean root) {
        if (!(Minecraft.getInstance().screen instanceof ResourceScreen current)) return false;
        if (current.exitAt != 0) return false;
        if (current.definition.exitMillis() > 0 && !ApricityScreens.REDUCE_MOTION.get() && ScreenRouter.beginExit()) {
            current.toRoot = root;
            current.exitAt = System.nanoTime() + current.definition.exitMillis() * 1_000_000L;
        } else return current.restore(root);
        return true;
    }

    private boolean restore(boolean root) {
        Screen target = parentOf(this);
        while (target instanceof ResourceScreen p && (root || !p.valid()) || root && route(target) != null)
            target = parentOf(target);
        this.exitAt = 0;
        this.minecraft.setScreen(target);
        if (root && this.minecraft.screen == target) PageVisit.returnedToRoot(target);
        return this.minecraft.screen != this;
    }

    @Override
    public void tick() {
        if (!this.valid() || !ApricityScreens.ALLOW_FULL.get() || !ApricityScreens.clientExtensionsEnabled() || ScreenBindings.suspended()
                || ScreenRouter.failed(this.definition.theme().id())) this.restore(false);
        else if (this.exitAt != 0 && System.nanoTime() >= this.exitAt) this.restore(this.toRoot);
    }

    @Override
    public boolean isPauseScreen() {
        return this.definition.pause();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return this.definition.escape();
    }

    @Override
    public void onClose() {
        leave(false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        return ScreenRouter.press(this, event.x(), event.y(), event.button(), twice);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return ScreenRouter.release(this, event.x(), event.y(), event.button());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256 && (event.modifiers() & 1) != 0) {
            this.restore(true);
            return true;
        }
        return ScreenRouter.key(this, event.key(), event.modifiers()) || super.keyPressed(event);
    }

    private record NativeRoute(Identifier id, WeakReference<Screen> child, WeakReference<Screen> parent) {
    }
}
