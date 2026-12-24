package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.client.ScreenRouter;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class LabelsMixin {
    // Intercept virtual dispatch, including overrides that do not call super.
    // AnvilScreen still needs its cost line; suppress only its super call below.
    @WrapWithCondition(method = "extractContents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private boolean apricityScreens$showLabels(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int x, int y) {
        return screen instanceof AnvilScreen || !ScreenRouter.replacesLabels(screen);
    }

    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$labels(CallbackInfo ci) {
        if (ScreenRouter.replacesLabels(this)) ci.cancel();
    }
}
