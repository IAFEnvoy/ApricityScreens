package com.iafenvoy.apricityscreens.api;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiPredicate;

/**
 * Client-thread registry for explicitly pack-callable actions and conditions.
 * Validate every argument and never expose commands, file access or credentials.
 */
public final class PageExtensions {
    private static final Map<Identifier, BiPredicate<Context, String>> ACTIONS = new HashMap<>();
    private static final Map<Identifier, BiPredicate<Context, String>> CONDITIONS = new HashMap<>();

    private PageExtensions() {
    }

    /**
     * Registers an action returning true on success. Check userGesture for privileged UI operations.
     */
    public static void action(Identifier id, BiPredicate<Context, String> action) {
        if (ACTIONS.putIfAbsent(id, action) != null) throw new IllegalArgumentException(id.toString());
    }

    /**
     * Registers a side-effect-free test usable with the JSON test field.
     */
    public static void condition(Identifier id, BiPredicate<Context, String> condition) {
        if (CONDITIONS.putIfAbsent(id, condition) != null) throw new IllegalArgumentException(id.toString());
    }

    /**
     * Invokes a registered action. Unknown actions fail closed.
     */
    public static boolean invoke(Identifier id, Context context, String value) {
        BiPredicate<Context, String> action = ACTIONS.get(id);
        return action != null && action.test(context, value);
    }

    /**
     * Evaluates a registered condition. Unknown conditions fail closed.
     */
    public static boolean test(Identifier id, Context context, String value) {
        BiPredicate<Context, String> predicate = CONDITIONS.get(id);
        return predicate != null && predicate.test(context, value);
    }

    /**
     * Immutable context snapshot. Entry tests can have a null page or parent.
     */
    public record Context(Screen screen, Screen parent, Identifier page, Map<String, String> variables,
                          boolean userGesture) {
        /**
         * Copies the local variables so extensions cannot retain the page's mutable storage.
         */
        public Context {
            variables = Map.copyOf(variables);
        }
    }
}
