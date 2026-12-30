package com.sortbot.client;

import com.sortbot.entity.SortBotEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class SortBotEntityRenderer extends MobEntityRenderer<SortBotEntity, SortBotEntityModel> {
    private static final Identifier TEXTURE = new Identifier("textures/entity/iron_golem/iron_golem.png");

    public SortBotEntityRenderer(EntityRenderDispatcher dispatcher) {
        super(dispatcher, new SortBotEntityModel(), 0.4F);
    }

    @Override
    public Identifier getTexture(SortBotEntity entity) {
        return TEXTURE;
    }
}
