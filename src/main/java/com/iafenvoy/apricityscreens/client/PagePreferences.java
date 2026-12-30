package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.runtime.value.PreferenceStore;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/**
 * Client event bridge for bounded preference persistence.
 */
@EventBusSubscriber(modid = ApricityScreens.MOD_ID, value = Dist.CLIENT)
public final class PagePreferences {
    private PagePreferences() {
    }

    /**
     * Coalesces writes over a hundred client ticks.
     */
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        PreferenceStore.tick();
    }

    /**
     * Persists outstanding edits on clean shutdown.
     */
    @SubscribeEvent
    public static void shutdown(GameShuttingDownEvent event) {
        PreferenceStore.shutdown();
    }
}
