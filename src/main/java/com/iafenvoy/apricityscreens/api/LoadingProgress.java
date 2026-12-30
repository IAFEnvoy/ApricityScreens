package com.iafenvoy.apricityscreens.api;

import com.iafenvoy.apricityscreens.client.ResourceProgressDispatch;
import com.iafenvoy.apricityscreens.mixin.LevelLoadingAccessor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;

import java.util.function.Consumer;

/**
 * Read-only client loading information.
 */
public final class LoadingProgress {
    private LoadingProgress() {
    }

    /**
     * Returns the loading reason supplied by the client.
     */
    public static LevelLoadingScreen.Reason reason(LevelLoadingScreen screen) {
        return ((LevelLoadingAccessor) screen).apricityScreens$reason();
    }

    /**
     * Samples vanilla terrain progress, independently of the screen's renderer.
     */
    public static Level level(LevelLoadingScreen screen) {
        LevelLoadingAccessor access = (LevelLoadingAccessor) screen;
        LevelLoadTracker tracker = access.apricityScreens$loadTracker();
        return new Level(access.apricityScreens$reason(), tracker.hasProgress(), tracker.serverProgress());
    }

    /**
     * Registers for resource overlay samples on the render thread. To observe initial startup,
     * register from an ApricityUI StartupHook. A sample at 100 percent is not a completion event.
     */
    public static void onResources(Consumer<Resources> listener) {
        ResourceProgressDispatch.register(listener);
    }

    /**
     * Observes resource overlay samples until the returned subscription is closed.
     */
    public static AutoCloseable watchResources(Consumer<Resources> listener) {
        return ResourceProgressDispatch.subscribe(listener);
    }

    /**
     * Snapshot of the terrain load tracker. Check hasProgress before displaying serverProgress.
     */
    public record Level(LevelLoadingScreen.Reason reason, boolean hasProgress, float serverProgress) {
    }

    /**
     * The cycle identifies an overlay instance. Size is in physical pixels.
     */
    public record Resources(long cycle, int percent, boolean fadeIn, int width, int height) {
    }
}
