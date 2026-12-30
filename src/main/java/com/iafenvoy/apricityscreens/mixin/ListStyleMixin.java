package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.api.WidgetStyles;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
public abstract class ListStyleMixin {
    @Unique
    private AbstractSelectionList<?> apricityScreens$self() {
        return (AbstractSelectionList<?>) (Object) this;
    }

    @Unique
    private static final String APRICITY_SCREENS_FILL = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V";

    @ModifyArg(method = "extractSelection", at = @At(value = "INVOKE", target = APRICITY_SCREENS_FILL, ordinal = 0), index = 4)
    private int apricityScreens$outline(int color) {
        return this.apricityScreens$selectionColor(true, color);
    }

    @ModifyArg(method = "extractSelection", at = @At(value = "INVOKE", target = APRICITY_SCREENS_FILL, ordinal = 1), index = 4)
    private int apricityScreens$interior(int color) {
        return this.apricityScreens$selectionColor(false, color);
    }

    @Unique
    private int apricityScreens$selectionColor(boolean outline, int color) {
        WidgetStyles.Style style = WidgetStyles.current();
        return style == null ? color : style.selectionColor(this.apricityScreens$self(), outline, color);
    }

    @Inject(method = "extractListBackground", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$background(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        WidgetStyles.Style style = WidgetStyles.current();
        if (style != null && style.drawListBackground(graphics, this.apricityScreens$self())) ci.cancel();
    }

    @Inject(method = "extractListSeparators", at = @At("HEAD"), cancellable = true)
    private void apricityScreens$separators(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        WidgetStyles.Style style = WidgetStyles.current();
        if (style != null && style.drawListSeparators(graphics, this.apricityScreens$self())) ci.cancel();
    }
}
