package com.iafenvoy.apricityscreens.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface PanelAccessor {
    @Accessor("leftPos")
    void apricityScreens$left(int value);

    @Accessor("topPos")
    void apricityScreens$top(int value);

    @Mutable
    @Accessor("imageWidth")
    void apricityScreens$width(int value);

    @Mutable
    @Accessor("imageHeight")
    void apricityScreens$height(int value);
}
