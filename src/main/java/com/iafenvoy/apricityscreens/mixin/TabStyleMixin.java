package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.api.WidgetStyles;
import net.minecraft.client.gui.components.TabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TabButton.class)
public abstract class TabStyleMixin {
    @Unique
    private TabButton apricityScreens$self() {
        return (TabButton) (Object) this;
    }

    @Inject(method = "extractMenuBackground", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$style(CallbackInfo ci) {
        WidgetStyles.Style style = WidgetStyles.current();
        if (style != null && style.hideTabMenuBackground(this.apricityScreens$self())) ci.cancel();
    }
}
