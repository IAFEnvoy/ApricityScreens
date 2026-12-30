package com.iafenvoy.apricityscreens.api;

import com.iafenvoy.apricityscreens.ApricityScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * Optional visual hooks for synchronous client screen extraction.
 */
public final class WidgetStyles {
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();

    private WidgetStyles() {
    }

    /**
     * Applies a style while drawing the given active screen. Nested calls restore the outer style
     * even if drawing throws. Callbacks should emit primitives without re-extracting the widget.
     */
    public static void draw(Screen screen, Style style, Runnable draw) {
        Scope previous = ACTIVE.get();
        Scope next = new Scope(Objects.requireNonNull(screen), Objects.requireNonNull(style));
        if (ApricityScreens.clientExtensionsEnabled() && !ScreenBindings.suspended()) ACTIVE.set(next);
        else ACTIVE.remove();
        try {
            draw.run();
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    /**
     * Returns the style for the current draw scope.
     */
    public static @Nullable Style current() {
        Scope scope = ACTIVE.get();
        return scope != null && Minecraft.getInstance().screen == scope.screen() ? scope.style() : null;
    }

    private record Scope(Screen screen, Style style) {
    }

    /**
     * Optional replacements scoped to the current native widget pass.
     */
    public interface Style {
        /**
         * Buttons, bordered edit boxes and tabs. Return true after replacing the sprite.
         */
        default boolean drawControl(GuiGraphicsExtractor graphics, AbstractWidget widget) {
            return false;
        }

        /**
         * True suppresses the additional menu texture inside a selected tab.
         */
        default boolean hideTabMenuBackground(TabButton tab) {
            return false;
        }

        /**
         * Return true to replace the vanilla list background.
         */
        default boolean drawListBackground(GuiGraphicsExtractor graphics, AbstractSelectionList<?> list) {
            return false;
        }

        /**
         * Return true to replace the vanilla list separators.
         */
        default boolean drawListSeparators(GuiGraphicsExtractor graphics, AbstractSelectionList<?> list) {
            return false;
        }

        /**
         * Returns an ARGB color for the list selection fill or outline.
         */
        default int selectionColor(AbstractSelectionList<?> list, boolean outline, int argb) {
            return argb;
        }

        /**
         * Maps the base ARGB text color for text extracted within the scope.
         */
        default int textColor(int argb) {
            return argb;
        }

        /**
         * Maps explicit per-glyph RGB colors without changing other text style attributes.
         */
        default int styledTextColor(int rgb) {
            return rgb;
        }

        /**
         * Selects whether to draw a shadow for the current text run.
         */
        default boolean textShadow(boolean shadow) {
            return shadow;
        }
    }
}
