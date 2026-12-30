package com.iafenvoy.apricityscreens.screen.widget;

/**
 * Small state rules shared by keyboard navigation and the native bridge.
 */
public final class InputPolicy {
    private InputPolicy() {
    }

    public static int order(String attribute, boolean implicit) {
        if (attribute != null) {
            try {
                int index = Integer.parseInt(attribute.trim());
                if (index < 0) return -1;
                return index == 0 ? Integer.MAX_VALUE : Math.min(index, Integer.MAX_VALUE - 1);
            } catch (NumberFormatException ignored) {
                // Invalid tabindex keeps the normal focusability of the element.
            }
        }
        return implicit ? Integer.MAX_VALUE : -1;
    }

    public static int nextIndex(int current, int count, boolean reverse) {
        if (count == 0) return -1;
        if (current < 0) return reverse ? count - 1 : 0;
        return Math.floorMod(current + (reverse ? -1 : 1), count);
    }

    public static boolean crossed(Double previous, double progress, double threshold) {
        return previous != null && previous < threshold && progress >= threshold;
    }

    public static double revealDelta(double start, double end, double min, double max) {
        if (start < min) return start - min;
        if (end > max) return Math.min(end - max, start - min);
        return 0;
    }

    /**
     * Preserve changes made by the screen while the bridge owns a property.
     */
    static final class Flag {
        private boolean baseline;
        private boolean written;

        Flag(boolean initial) {
            this.baseline = this.written = initial;
        }

        boolean apply(boolean observed, boolean allowed) {
            if (observed != this.written) this.baseline = observed;
            return this.written = this.baseline && allowed;
        }
    }
}
