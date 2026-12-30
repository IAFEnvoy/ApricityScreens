package com.iafenvoy.apricityscreens;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.slf4j.Logger;

@Mod(ApricityScreens.MOD_ID)
public class ApricityScreens {
    public static final String MOD_ID = "apricity_screens";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final ModConfigSpec.Builder CONFIG = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue ENABLED = CONFIG.define("enabled", true);
    public static final ModConfigSpec.BooleanValue ALLOW_FULL = CONFIG.define("allowFullOverride", true);

    public static final ModConfigSpec.BooleanValue FADE_STARTUP = CONFIG.define("fadeStartupOverlay", false);
    public static final ModConfigSpec.BooleanValue REDUCE_MOTION = CONFIG.define("reduceMotion", false);
    public static final ModConfigSpec.BooleanValue DEVELOPER = CONFIG.define("developerMode", false);
    private static final ModConfigSpec CONFIG_SPEC = CONFIG.build();

    public static boolean clientExtensionsEnabled() {
        return !Boolean.getBoolean("apricity_screens.disabled")
                && (CONFIG_SPEC.isLoaded() ? ENABLED.get() : ENABLED.getDefault());
    }

    public ApricityScreens(ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, CONFIG_SPEC);
    }
}
