package com.iafenvoy.apricityscreens.screen.dom;

import com.sighs.apricityui.init.Element;

/**
 * Shared attribute conversions for page behavior and rendering.
 */
public final class ElementAttributes {
    private ElementAttributes() {
    }

    /**
     * Returns a finite value bounded to ±10000 or the supplied default.
     */
    public static double number(Element element, String key, double fallback) {
        if (!element.hasAttribute(key)) return fallback;
        try {
            double value = Double.parseDouble(element.getAttribute(key));
            return Double.isFinite(value) ? Math.clamp(value, -10000, 10000) : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
