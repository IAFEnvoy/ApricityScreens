package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.api.WidgetStyles;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({EditBox.class, TabButton.class})
public abstract class FieldStyleMixin {
    @Unique
    private AbstractWidget apricityScreens$self() {
        return (AbstractWidget) (Object) this;
    }

    @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void apricityScreens$style(GuiGraphicsExtractor graphics, RenderPipeline renderPipeline, Identifier location, int x, int y, int width, int height, Operation<Void> original) {
        WidgetStyles.Style style = WidgetStyles.current();
        if (style == null || !style.drawControl(graphics, this.apricityScreens$self()))
            original.call(graphics, renderPipeline, location, x, y, width, height);
    }
}
