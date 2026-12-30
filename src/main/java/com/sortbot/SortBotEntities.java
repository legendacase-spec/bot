package com.sortbot;

import com.sortbot.entity.SortBotEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

public final class SortBotEntities {
    public static final EntityType<SortBotEntity> SORT_BOT = Registry.register(
            Registry.ENTITY_TYPE,
            new Identifier(SortBotMod.MOD_ID, "sort_bot"),
            FabricEntityTypeBuilder.create(SpawnGroup.MISC, SortBotEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.4F))
                    .trackRangeBlocks(64)
                    .build()
    );

    private SortBotEntities() {
    }

    public static void register() {
        FabricDefaultAttributeRegistry.register(SORT_BOT, SortBotEntity.createBotAttributes());
    }
}
