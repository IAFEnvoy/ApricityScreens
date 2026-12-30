package com.iafenvoy.apricityscreens.runtime.action;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.runtime.value.PageValues;
import com.iafenvoy.apricityscreens.runtime.value.Requirements;

import java.util.List;

/**
 * Exit a suspended visit without retaining the document or a screen reference.
 */
public final class DetachedClose {
    private DetachedClose() {
    }

    public static Runnable capture(String raw, PageValues live) {
        if (raw == null || raw.isBlank()) return null;
        List<ActionQueue.Step> steps = ActionQueue.parse(raw);
        PageValues values = live.detached();
        return () -> {
            Requirements conditions = new Requirements(values::read, () -> values.context(false));
            for (ActionQueue.Step step : steps) {
                if (step.delayMs() != 0) return;
                try {
                    if (step.condition() != null && !conditions.allowed(step.condition())) continue;
                    boolean ok = switch (step.action()) {
                        case "compute", "set", "unset", "toggle", "add", "subtract", "multiply", "divide",
                             "list_set", "list_insert", "list_replace", "list_remove", "list_clear" ->
                                values.change(step.action(), step.value());
                        default -> false;
                    };
                    if (!ok && !step.continueOnError()) return;
                } catch (RuntimeException failure) {
                    ApricityScreens.LOGGER.debug("Detached exit action failed", failure);
                    if (!step.continueOnError()) return;
                }
            }
        };
    }
}
