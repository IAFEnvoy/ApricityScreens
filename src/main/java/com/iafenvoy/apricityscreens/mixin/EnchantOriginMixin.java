package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.client.ScreenRouter;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Vanilla computes centered click targets instead of reading the actual panel position. */
@Mixin(EnchantmentScreen.class)
abstract class EnchantOriginMixin {
    @ModifyVariable(method = "mouseClicked", at = @At("STORE"), ordinal = 0)
    private int apricityScreens$x(int centered) {
        if (!ScreenRouter.ownsContainer(this)) return centered;
        return ((EnchantmentScreen)(Object)this).getLeftPos();
    }

    @ModifyVariable(method = "mouseClicked", at = @At("STORE"), ordinal = 1)
    private int apricityScreens$y(int centered) {
        if (!ScreenRouter.ownsContainer(this)) return centered;
        return ((EnchantmentScreen)(Object)this).getTopPos();
    }
}
