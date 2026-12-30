package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.LoadingProgress.Resources;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * One dispatcher per observed vanilla loading overlay.
 */
public final class ResourceProgressDispatch {
    private static final CopyOnWriteArrayList<Consumer<Resources>> LISTENERS = new CopyOnWriteArrayList<>();
    private static final AtomicLong CYCLES = new AtomicLong();
    private static final long CHANGE_INTERVAL = 50_000_000L;
    private static final long REPEAT_INTERVAL = 250_000_000L;

    private static volatile int overlayPercent;
    private static volatile long sampledCycle;
    private final long cycle = CYCLES.incrementAndGet();
    private long sentAt;
    private int lastPercent = -1;
    private int lastWidth;
    private int lastHeight;

    public static void register(Consumer<Resources> listener) {
        LISTENERS.add(Objects.requireNonNull(listener));
    }

    public static AutoCloseable subscribe(Consumer<Resources> listener) {
        register(listener);
        return () -> LISTENERS.remove(listener);
    }

    static int percent() {
        return sampledCycle == CYCLES.get() ? overlayPercent : 0;
    }

    public static boolean observing() {
        return ApricityScreens.clientExtensionsEnabled() && (!LISTENERS.isEmpty() || ScreenRouter.activeRule().isPresent());
    }

    public void sample(Minecraft minecraft, float progress, boolean fadeIn) {
        Window window = minecraft.getWindow();
        int width = window.getWidth();
        int height = window.getHeight();
        if (width <= 0 || height <= 0) return;

        int percent = (int) (Math.clamp(progress, 0.0f, 1.0f) * 100);
        long now = System.nanoTime();
        long elapsed = now - this.sentAt;
        boolean resized = width != this.lastWidth || height != this.lastHeight;
        boolean changed = percent != this.lastPercent && (percent == 100 || elapsed >= CHANGE_INTERVAL);
        if (!resized && !changed && elapsed < REPEAT_INTERVAL) return;

        this.sentAt = now;
        this.lastPercent = percent;
        this.lastWidth = width;
        this.lastHeight = height;
        overlayPercent = percent;
        sampledCycle = this.cycle;
        Resources sample = new Resources(this.cycle, percent, fadeIn, width, height);
        for (Consumer<Resources> listener : LISTENERS) {
            try {
                listener.accept(sample);
            } catch (RuntimeException exception) {
                ApricityScreens.LOGGER.warn("Resource progress listener failed", exception);
            }
        }
    }
}
