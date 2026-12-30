package com.sortbot.client;

import com.sortbot.SortBotEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendereregistry.v1.EntityRendererRegistry;

@Environment(EnvType.CLIENT)
public class SortBotClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.INSTANCE.register(
                SortBotEntities.SORT_BOT,
                (dispatcher, context) -> new SortBotEntityRenderer(dispatcher)
        );
    }
}
