package com.iafenvoy.apricityscreens.resource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.NonNull;

import java.util.Locale;

public record ScreenRule(String target, Mode mode, Identifier page, int priority, boolean enabled,
                         boolean fullOverride, String adapter) {
    public static final Codec<ScreenRule> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("target").forGetter(ScreenRule::target),
            StringRepresentable.fromEnum(Mode::values).fieldOf("mode").forGetter(ScreenRule::mode),
            Identifier.CODEC.fieldOf("page").forGetter(ScreenRule::page),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(ScreenRule::priority),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(ScreenRule::enabled),
            Codec.BOOL.optionalFieldOf("full_override", false).forGetter(ScreenRule::fullOverride),
            Codec.STRING.optionalFieldOf("adapter", "auto").forGetter(ScreenRule::adapter)
    ).apply(i, ScreenRule::new));

    public enum Mode implements StringRepresentable {
        REPLACE, BACKGROUND, DECORATE, OVERLAY;

        @Override
        public @NonNull String getSerializedName() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }
}
