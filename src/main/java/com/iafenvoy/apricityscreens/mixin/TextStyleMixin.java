package com.iafenvoy.apricityscreens.mixin;

import com.iafenvoy.apricityscreens.api.WidgetStyles;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GuiTextRenderState.class)
public abstract class TextStyleMixin {
    @Unique
    private static final String APRICITY_SCREENS_CONSTRUCTOR = "<init>(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;Lorg/joml/Matrix3x2fc;IIIIZZLnet/minecraft/client/gui/navigation/ScreenRectangle;)V";

    @ModifyVariable(method = APRICITY_SCREENS_CONSTRUCTOR, at = @At("HEAD"), argsOnly = true, name = "color")
    private static int apricityScreens$color(int color) {
        WidgetStyles.Style style = WidgetStyles.current();
        return style == null ? color : style.textColor(color);
    }

    @ModifyVariable(method = APRICITY_SCREENS_CONSTRUCTOR, at = @At("HEAD"), argsOnly = true, name = "dropShadow")
    private static boolean apricityScreens$shadow(boolean shadow) {
        WidgetStyles.Style style = WidgetStyles.current();
        return style == null ? shadow : style.textShadow(shadow);
    }

    @ModifyVariable(method = APRICITY_SCREENS_CONSTRUCTOR, at = @At("HEAD"), argsOnly = true, name = "text")
    private static FormattedCharSequence apricityScreens$styledText(FormattedCharSequence text) {
        WidgetStyles.Style style = WidgetStyles.current();
        if (style == null) return text;
        return sink -> text.accept((index, glyphStyle, codepoint) -> {
            TextColor original = glyphStyle.getColor();
            if (original != null) {
                int color = style.styledTextColor(original.getValue()) & 0xffffff;
                if (color != original.getValue()) glyphStyle = glyphStyle.withColor(color);
            }
            return sink.accept(index, glyphStyle, codepoint);
        });
    }
}
