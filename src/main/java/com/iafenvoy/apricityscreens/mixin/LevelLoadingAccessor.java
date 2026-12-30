package com.iafenvoy.apricityscreens.mixin;

import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelLoadingScreen.class)
public interface LevelLoadingAccessor {
    @Accessor("loadTracker")
    LevelLoadTracker apricityScreens$loadTracker();

    @Accessor("reason")
    LevelLoadingScreen.Reason apricityScreens$reason();
}
