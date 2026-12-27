package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.client.ScreenRouter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenRenderMixin {
    @Unique
    private Screen apricityScreens$self() {
        return (Screen) (Object) this;
    }

    @Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$panorama(GuiGraphicsExtractor graphics, float a, CallbackInfo ci) {
        if (ScreenRouter.panorama(this.apricityScreens$self(), graphics, a)) ci.cancel();
    }

    @Inject(method = "resize", at = @At("HEAD"))
    private void apricityScreens$beforeResize(int width, int height, CallbackInfo ci) {
        ScreenRouter.beforeResize(this.apricityScreens$self());
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$underlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
        if (Minecraft.getInstance().getOverlay() instanceof LoadingOverlay && ScreenRouter.replace(this.apricityScreens$self(), graphics, mouseX, mouseY, a))
            ci.cancel();
    }
}
