package com.iafenvoy.apricityscreens.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;
import com.iafenvoy.apricityscreens.registry.VanillaBindings;
import com.iafenvoy.apricityscreens.registry.binding.ClientValues;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Client thread only. The host owns input, slots and network synchronization.
 */
public final class ScreenBindings {
    private static final Map<String, Class<? extends Screen>> TYPES = new HashMap<>();
    private static final Map<Identifier, Provider> VALUES = new HashMap<>();
    private static long revision;
    private static long invalidated;
    private static int holds;

    static {
        ClientValues.register();
        VanillaBindings.register();
    }

    private ScreenBindings() {
    }

    /**
     * Registers a rule target for one exact screen class.
     */
    public static void target(Identifier id, Class<? extends Screen> type) {
        if (TYPES.putIfAbsent(id.toString(), type) != null) throw new IllegalArgumentException(id.toString());
    }

    /**
     * Registers a text provider with the default tick refresh policy.
     */
    public static void text(Identifier id, Function<Screen, String> provider) {
        register(id, Refresh.TICK, screen -> new JsonPrimitive(provider.apply(screen)));
    }

    /**
     * Registers a read-only scalar, image identifier, object or list. Call on the client thread.
     */
    public static void register(Identifier id, Refresh refresh, Function<Screen, JsonElement> provider) {
        if (VALUES.putIfAbsent(id, new Provider(refresh, provider, revision + 1)) != null)
            throw new IllegalArgumentException(id.toString());
        revision++;
    }

    /**
     * Replaces a live snapshot. The ID must first be registered with the EVENT policy.
     */
    public static void publish(Identifier id, JsonElement snapshot) {
        if (refresh(id) != Refresh.EVENT) throw new IllegalArgumentException(id.toString());
        JsonElement copy = snapshot.deepCopy();
        VALUES.put(id, new Provider(Refresh.EVENT, screen -> copy, revision + 1));
        revision++;
    }

    /**
     * Signals that one registered provider has changed. Unlike publish, this keeps
     * the original callback, so it can still compute a different result per screen.
     * Call on the client thread after updating an observable data source.
     */
    public static void invalidate(Identifier id) {
        Provider previous = VALUES.get(id);
        if (previous == null) throw new IllegalArgumentException("Unregistered binding " + id);
        VALUES.put(id, new Provider(previous.refresh(), previous.read(), ++revision));
    }

    /**
     * Invalidates event-driven providers on the client thread.
     */
    public static void invalidate() {
        invalidated = ++revision;
    }

    /**
     * Returns a monotonic change counter. Views need not hold listener references.
     */
    public static long revision() {
        return revision;
    }

    /**
     * Returns the last registration, publication or global invalidation affecting this ID.
     */
    public static long revision(Identifier id) {
        Provider provider = VALUES.get(id);
        return provider == null ? invalidated : Math.max(invalidated, provider.revision());
    }

    /**
     * Returns the provider's suggested view cache lifetime.
     */
    public static Refresh refresh(Identifier id) {
        Provider provider = VALUES.get(id);
        return provider == null ? ClientValues.refresh(id) : provider.refresh();
    }

    /**
     * Reads a shared, read-only value. Missing providers return JSON null.
     */
    public static JsonElement value(Identifier id, Screen screen) {
        Provider provider = VALUES.get(id);
        JsonElement result = provider == null ? ClientValues.lookup(id, screen) : provider.read().apply(screen);
        return result == null ? JsonNull.INSTANCE : result;
    }

    /**
     * Reads text for legacy data-bind nodes. Lists and objects use the structured API.
     */
    public static String read(Identifier id, Screen screen) {
        JsonElement result = value(id, screen);
        return result.isJsonPrimitive() ? result.getAsString() : "";
    }

    /**
     * Tests a registered ID or a literal class name without loading a class.
     */
    public static boolean exact(String target, Screen screen) {
        return TYPES.get(target) == screen.getClass() || target.equals(screen.getClass().getName());
    }

    /**
     * Tests an exact or grouped rule target.
     */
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

    /**
     * Returns whether any native-only scope remains open.
     */
    public static boolean suspended() {
        return holds != 0;
    }

    /**
     * Temporarily disables screen theming until the returned scope is closed.
     */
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

    /**
     * Cache policy for mounted binding nodes. Explicit reads always query the provider.
     */
    public enum Refresh {
        /**
         * Read at mount or explicit update.
         */
        PAGE,
        /**
         * Read after invalidation or publication.
         */
        EVENT,
        /**
         * Read up to twenty times per second.
         */
        TICK,
        /**
         * Read up to once per second.
         */
        SECOND
    }

    private record Provider(Refresh refresh, Function<Screen, JsonElement> read, long revision) {
    }
}
