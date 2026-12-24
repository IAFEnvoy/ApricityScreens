package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.client.ScreenRouter;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Vanilla computes centered click targets instead of reading the actual panel position.
 */
@Mixin(EnchantmentScreen.class)
public abstract class EnchantOriginMixin {
    @Unique
    private EnchantmentScreen apricityScreens$self() {
        return (EnchantmentScreen) (Object) this;
    }

    @ModifyVariable(method = "mouseClicked", at = @At("STORE"), name = "xo")
    private int apricityScreens$x(int xo) {
        if (!ScreenRouter.ownsContainer(this)) return xo;
        return this.apricityScreens$self().getLeftPos();
    }

    @ModifyVariable(method = "mouseClicked", at = @At("STORE"), name = "yo")
    private int apricityScreens$y(int yo) {
        if (!ScreenRouter.ownsContainer(this)) return yo;
        return this.apricityScreens$self().getTopPos();
    }
}
