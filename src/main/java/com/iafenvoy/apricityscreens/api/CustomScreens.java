package com.iafenvoy.apricityscreens.api;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.client.ResourceScreen;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Client-side screen extensions. Call navigation methods on the client thread.
 */
public final class CustomScreens {
    private static final Map<Identifier, Function<Screen, Screen>> FACTORIES = new ConcurrentHashMap<>();
    private static final List<BiConsumer<Identifier, Boolean>> EVENTS = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<Identifier, Phase>> VISITS = new CopyOnWriteArrayList<>();
    private static final List<Runnable> RELOAD = new CopyOnWriteArrayList<>();

    private static final Set<Identifier> ELEMENTS = ConcurrentHashMap.newKeySet();

    private CustomScreens() {
    }

    /**
     * Registers an ApricityUI element under asx-namespace-path. Both parts must use lowercase
     * letters, digits or underscores. Register once on the client before opening any documents.
     * Factories run for untrusted markup and must only construct passive local UI.
     */
    public static void element(Identifier id, BiFunction<Document, String, ? extends Element> factory) {
        Objects.requireNonNull(factory);
        if (!id.toString().matches("[a-z0-9_]+:[a-z0-9_]+") || !ELEMENTS.add(id))
            throw new IllegalArgumentException("Invalid or duplicate element " + id);
        Element.register("asx-" + id.getNamespace() + "-" + id.getPath(), factory);
    }

    /**
     * Returns whether a pack element was explicitly registered through this API.
     */
    public static boolean registeredElement(String tag) {
        if (!tag.startsWith("asx-")) return false;
        String[] parts = tag.split("-", -1);
        Identifier id = parts.length == 3 ? Identifier.tryBuild(parts[1], parts[2]) : null;
        return id != null && ELEMENTS.contains(id);
    }

    /**
     * Registers an explicitly pack-accessible screen factory. Its parent may be null in game.
     */
    public static void register(Identifier id, Function<Screen, Screen> factory) {
        if (FACTORIES.putIfAbsent(id, factory) != null) throw new IllegalArgumentException("Duplicate screen " + id);
    }

    /**
     * Opens a resource or registered screen. Returns false for missing or denied entries.
     */
    public static boolean open(Identifier id, Map<String, String> parameters) {
        return ResourceScreen.open(id, parameters, FACTORIES.get(id));
    }

    /**
     * Opens a page with its declared defaults.
     */
    public static boolean open(Identifier id) {
        return open(id, Map.of());
    }

    /**
     * Returns to the previous screen, or the world for an in-game root.
     */
    public static boolean back() {
        return ResourceScreen.leave(false);
    }

    /**
     * Leaves the chain of custom screens.
     */
    public static boolean root() {
        return ResourceScreen.leave(true);
    }

    /**
     * Returns the live parent or null if unavailable.
     */
    public static Screen parent(Screen screen) {
        return ResourceScreen.parentOf(screen);
    }

    /**
     * Observes document attachment (true) and disposal (false). Close the handle to detach.
     */
    public static AutoCloseable listen(BiConsumer<Identifier, Boolean> listener) {
        EVENTS.add(listener);
        return () -> EVENTS.remove(listener);
    }

    /**
     * Transitions of a logical foreground page across document replacements.
     */
    public enum Phase {
        /**
         * First attachment.
         */
        ENTER,
        /**
         * Temporarily detached for a child screen or rebuild.
         */
        SUSPEND,
        /**
         * Reattached with retained state.
         */
        RESUME,
        /**
         * Permanently closed, even when skipped by root navigation.
         */
        EXIT
    }

    /**
     * Observes page IDs and visit phases. Close the returned handle to unsubscribe.
     */
    public static AutoCloseable onVisit(BiConsumer<Identifier, Phase> listener) {
        VISITS.add(Objects.requireNonNull(listener));
        return () -> VISITS.remove(listener);
    }

    /**
     * Dispatches a router transition on the client thread.
     */
    public static void notifyVisit(Identifier page, Phase phase) {
        VISITS.forEach(listener -> notifySafely(() -> listener.accept(page, phase)));
    }

    /**
     * Observes client resource reload completion. Close the handle to detach.
     */
    public static AutoCloseable onReload(Runnable listener) {
        RELOAD.add(listener);
        return () -> RELOAD.remove(listener);
    }

    /**
     * Called by the client router after each document transition or reload (null id).
     */
    public static void notifyListeners(Identifier id, boolean attached) {
        if (id == null) RELOAD.forEach(CustomScreens::notifySafely);
        else EVENTS.forEach(l -> notifySafely(() -> l.accept(id, attached)));
    }

    private static void notifySafely(Runnable listener) {
        try {
            listener.run();
        } catch (RuntimeException failure) {
            ApricityScreens.LOGGER.warn("Page listener failed", failure);
        }
    }
}
