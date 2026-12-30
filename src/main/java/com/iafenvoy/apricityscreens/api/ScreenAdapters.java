package com.iafenvoy.apricityscreens.api;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.registry.adapter.VanillaAdapters;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Client-thread registrations. Renderers are shared; never retain a screen or a frame.
 */
public final class ScreenAdapters {
    private static final Map<Identifier, Entry<?>> ENTRIES = new HashMap<>();
    private static final Map<Identifier, Predicate<Screen>> FULL = new HashMap<>();
    private static final Map<Class<?>, Entry<?>> DEFAULTS = new HashMap<>();
    private static final Entry<?> SCREEN = basic("screen", Screen.class);
    private static final Entry<?> CONTAINER = basic("container", AbstractContainerScreen.class);
    private static final Entry<?> TITLE = basic("title", TitleScreen.class);

    static {
        DEFAULTS.put(TitleScreen.class, TITLE);
        DEFAULTS.put(InventoryScreen.class, CONTAINER);
        DEFAULTS.put(ContainerScreen.class, CONTAINER);
        DEFAULTS.put(ShulkerBoxScreen.class, CONTAINER);
        VanillaAdapters.register();
    }

    private ScreenAdapters() {
    }

    private static <T extends Screen> Entry<T> basic(String path, Class<T> type) {
        Entry<T> entry = new Entry<>(Identifier.fromNamespaceAndPath(ApricityScreens.MOD_ID, path), type, (_, _, _, _, _, _) -> {
        });
        ENTRIES.put(entry.id(), entry);
        return entry;
    }

    /**
     * The first registration for an exact class is its automatic selection.
     */
    public static <T extends Screen> void register(Identifier id, Class<T> type, Renderer<T> renderer) {
        Entry<T> entry = new Entry<>(Objects.requireNonNull(id), Objects.requireNonNull(type), Objects.requireNonNull(renderer));
        if (ENTRIES.putIfAbsent(id, entry) != null) throw new IllegalArgumentException("Duplicate adapter " + id);
        DEFAULTS.putIfAbsent(type, entry);
    }

    /**
     * Explicitly selected full-page renderers own the widget pass. Never auto-select them.
     */
    public static <T extends Screen> void registerFull(Identifier id, Class<T> type, Predicate<T> accepts, Renderer<T> renderer) {
        Objects.requireNonNull(accepts);
        Entry<T> entry = new Entry<>(Objects.requireNonNull(id), Objects.requireNonNull(type), Objects.requireNonNull(renderer));
        if (AbstractContainerScreen.class.isAssignableFrom(type))
            throw new IllegalArgumentException("Use a container adapter");
        if (ENTRIES.putIfAbsent(id, entry) != null) throw new IllegalArgumentException("Duplicate adapter " + id);
        FULL.put(id, screen -> accepts.test(type.cast(screen)));
    }

    /**
     * Returns whether the renderer takes responsibility for drawing widgets.
     */
    public static boolean ownsWidgets(Entry<?> adapter) {
        return adapter != null && (adapter == TITLE || FULL.containsKey(adapter.id()));
    }

    /**
     * Finds a compatible adapter or returns null to retain the native screen.
     */
    public static @Nullable Entry<?> resolve(String name, Screen screen, boolean exactTarget) {
        boolean container = screen instanceof AbstractContainerScreen<?>;
        Entry<?> generic = container ? CONTAINER : SCREEN;
        if (name.equals("auto")) return DEFAULTS.getOrDefault(screen.getClass(), exactTarget ? generic : null);
        if (name.equals("generic")) return generic;
        Entry<?> entry = ENTRIES.get(Identifier.tryParse(name));
        if (entry == null || !entry.type().isInstance(screen)) return null;
        Predicate<Screen> accepts = FULL.get(entry.id());
        if (accepts != null && !accepts.test(screen)) return null;
        return container == AbstractContainerScreen.class.isAssignableFrom(entry.type()) ? entry : null;
    }

    /**
     * Tests whether this is the built-in title adapter.
     */
    public static boolean isTitle(Entry<?> adapter) {
        return adapter == TITLE;
    }

    /**
     * Draws a typed screen after page layout, using GUI coordinates.
     */
    @FunctionalInterface
    public interface Renderer<T extends Screen> {
        /**
         * Extracts the current frame without taking ownership of the screen.
         */
        void draw(T screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick, Meters meters);
    }

    /**
     * Draws container progress using the named theme meter or fallback bounds.
     */
    @FunctionalInterface
    public interface Meters {
        /**
         * GUI coordinates are used only when the theme does not position this meter.
         */
        void bar(String key, float fraction, int x, int y, int width, int height, boolean up);
    }

    /**
     * Immutable mapping from a pack-facing ID to a typed renderer.
     */
    public record Entry<T extends Screen>(Identifier id, Class<T> type, Renderer<T> renderer) {
        /**
         * Checks the screen type before invoking the registered renderer.
         */
        public void draw(Screen screen, GuiGraphicsExtractor graphics, int x, int y, float tick, Meters meters) {
            this.renderer.draw(this.type.cast(screen), graphics, x, y, tick, meters);
        }
    }
}
