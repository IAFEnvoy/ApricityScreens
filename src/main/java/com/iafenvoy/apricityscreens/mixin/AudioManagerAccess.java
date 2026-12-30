package com.iafenvoy.apricityscreens.mixin;

import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Provides access to the active sound engine without touching unrelated channels.
 */
@Mixin(SoundManager.class)
public interface AudioManagerAccess {
    /**
     * Returns the engine for this manager.
     */
    @Accessor("soundEngine")
    SoundEngine apricityScreens$engine();
}
