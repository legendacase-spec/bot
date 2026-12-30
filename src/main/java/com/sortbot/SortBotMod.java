package com.sortbot;

import net.fabricmc.api.ModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class SortBotMod implements ModInitializer {
    public static final String MOD_ID = "sortbot";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        SortBotEntities.register();
        LOGGER.info("SortBot initialized.");
    }
}
