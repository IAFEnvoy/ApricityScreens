package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.client.StartupFade;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sighs.apricityui.spi.AuiRenderService;
import com.sighs.apricityui.webview.StartupLoadingOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StartupLoadingOverlay.class)
public abstract class StartupTextureMixin {
    // The 26.1 AUI backend ignores its alpha parameter. Use the registered texture with a tint.
    @WrapOperation(method = "draw", at = @At(value = "INVOKE", target = "Lcom/sighs/apricityui/spi/AuiRenderService;drawScreenTexture(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;IIIIF)V"), require = 0)
    private static void apricityScreens$draw(AuiRenderService service, Object graphics, Object texture, Object location, int x, int y, int width, int height, float alpha, Operation<Void> original) {
        if (graphics instanceof GuiGraphicsExtractor gui && location instanceof Identifier id) {
            Overlay overlay = Minecraft.getInstance().getOverlay();
            int opacity = StartupFade.textureAlpha(gui, overlay instanceof LoadingOverlay loading ? loading : null);
            if (ApricityScreens.FADE_STARTUP.get() && ApricityScreens.ENABLED.get()) {
                if (opacity > 0)
                    gui.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, width, height, width, height, (opacity << 24) | 0xffffff);
                return;
            }
        }
        original.call(service, graphics, texture, location, x, y, width, height, alpha);
    }
}
