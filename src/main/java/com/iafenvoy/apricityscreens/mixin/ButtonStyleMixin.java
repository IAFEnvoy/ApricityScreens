package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.api.WidgetStyles;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class ButtonStyleMixin {
    @Unique
    private AbstractButton apricityScreens$self() {
        return (AbstractButton) (Object) this;
    }

    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$style(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        WidgetStyles.Style style = WidgetStyles.current();
        if (style != null && style.drawControl(graphics, this.apricityScreens$self())) ci.cancel();
    }
}
