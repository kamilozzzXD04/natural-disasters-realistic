package com.naturaldisasters;

import com.mojang.logging.LogUtils;
import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.network.ModNetwork;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(NaturalDisastersMod.MOD_ID)
public class NaturalDisastersMod {
    public static final String MOD_ID = "naturaldisasters";
    public static final Logger LOGGER = LogUtils.getLogger();

    public NaturalDisastersMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModLoadingContext.get().registerConfig(
                ModConfig.Type.COMMON,
                DisasterConfig.COMMON_SPEC,
                "naturaldisasters-common.toml"
        );
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.CLIENT,
                DisasterConfig.CLIENT_SPEC,
                "naturaldisasters-client.toml"
        );

        modEventBus.addListener(this::onCommonSetup);
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
        LOGGER.info("Natural Disasters Realistic initialized.");
    }
}
