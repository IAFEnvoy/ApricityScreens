package com.iafenvoy.apricityscreens;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

@Mod(ApricityScreens.MODID)
public class ApricityScreens {
    public static final String MODID = "apricity_screens";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final ModConfigSpec.Builder CONFIG = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue ENABLED = CONFIG.define("enabled", true);
    public static final ModConfigSpec.BooleanValue ALLOW_FULL = CONFIG.define("allowFullOverride", true);

    public ApricityScreens(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, CONFIG.build());
    }
}
