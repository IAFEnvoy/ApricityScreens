package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.client.ResourceProgressDispatch;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LoadingOverlay.class)
public abstract class ResourceProgressMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    @Final
    private boolean fadeIn;
    @Unique
    private ResourceProgressDispatch apricityScreens$progress;

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/ReloadInstance;getActualProgress()F"))
    private float apricityScreens$reportProgress(float progress) {
        if (Float.isFinite(progress) && ResourceProgressDispatch.observing()) {
            if (this.apricityScreens$progress == null) this.apricityScreens$progress = new ResourceProgressDispatch();
            this.apricityScreens$progress.sample(this.minecraft, progress, this.fadeIn);
        }
        return progress;
    }
}
