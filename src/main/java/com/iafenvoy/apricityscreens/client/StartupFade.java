package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;

import java.lang.ref.WeakReference;

/**
 * Associates the vanilla closing alpha with the AUI texture submitted later in the same frame.
 */
public final class StartupFade {
    private static WeakReference<LoadingOverlay> lastDraw = new WeakReference<>(null);
    private static WeakReference<GuiGraphicsExtractor> frame = new WeakReference<>(null);
    private static int alpha;

    private StartupFade() {
    }

    public static boolean begin(LoadingOverlay overlay, GuiGraphicsExtractor graphics, int opacity) {
        if (lastDraw.get() != overlay || !ApricityScreens.FADE_STARTUP.get() || !ApricityScreens.ENABLED.get())
            return false;
        frame = new WeakReference<>(graphics);
        // Give the first AUI paint time to resolve asynchronous images under the opaque page.
        float t = Math.min(1f, opacity * (2f / 255f));
        alpha = Math.round(255f * t * t * (3f - 2f * t));
        return true;
    }

    public static int textureAlpha(Object graphics, LoadingOverlay overlay) {
        if (lastDraw.get() != overlay) lastDraw = new WeakReference<>(overlay);
        return graphics == frame.get() ? alpha : 255;
    }
}
