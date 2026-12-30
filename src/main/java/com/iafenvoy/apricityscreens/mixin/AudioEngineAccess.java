package com.iafenvoy.apricityscreens.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

/**
 * Access limited to locating a page-owned sound and applying vanilla gain.
 */
@Mixin(SoundEngine.class)
public interface AudioEngineAccess {
    /**
     * Returns the live map, for lookup only on the client thread.
     */
    @Accessor("instanceToChannel")
    Map<SoundInstance, ChannelAccess.ChannelHandle> apricityScreens$channels();

    /**
     * Applies the same source gain and options as vanilla playback.
     */
    @Invoker("calculateVolume")
    float apricityScreens$gain(SoundInstance instance);
}
