package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.client.StartupFade;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LoadingOverlay.class)
public abstract class LoadingFadeMixin {
    @Unique
    private boolean apricityScreens$fading;

    // Only the closing branch has already drawn the next screen beneath the brand layer.
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;replaceAlpha(II)I", ordinal = 0))
    private int apricityScreens$fade(int color, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        this.apricityScreens$fading = StartupFade.begin((LoadingOverlay) (Object) this, graphics, color >>> 24);
        return this.apricityScreens$fading ? 0 : color;
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;white(F)I"))
    private int apricityScreens$logo(int color) {
        return this.apricityScreens$fading ? 0 : color;
    }
}
