package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.client.ScreenRouter;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AbstractContainerScreen.class, InventoryScreen.class})
public abstract class LabelsMixin {
    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$labels(CallbackInfo ci) {
        if (ScreenRouter.replacesLabels(this)) ci.cancel();
    }
}
