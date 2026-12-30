package com.sortbot.client;

import com.sortbot.entity.SortBotEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;

@Environment(EnvType.CLIENT)
public class SortBotEntityModel extends EntityModel<SortBotEntity> {
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;

    public SortBotEntityModel() {
        this.textureWidth = 64;
        this.textureHeight = 32;

        this.head = new ModelPart(this, 0, 0);
        this.head.addCuboid(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F);
        this.head.setPivot(0.0F, 10.0F, 0.0F);

        this.body = new ModelPart(this, 0, 16);
        this.body.addCuboid(-4.0F, 0.0F, -3.0F, 8.0F, 8.0F, 6.0F);
        this.body.setPivot(0.0F, 10.0F, 0.0F);

        this.leftLeg = new ModelPart(this, 28, 16);
        this.leftLeg.addCuboid(-1.5F, 0.0F, -1.5F, 3.0F, 6.0F, 3.0F);
        this.leftLeg.setPivot(-2.0F, 18.0F, 0.0F);

        this.rightLeg = new ModelPart(this, 28, 16);
        this.rightLeg.addCuboid(-1.5F, 0.0F, -1.5F, 3.0F, 6.0F, 3.0F);
        this.rightLeg.setPivot(2.0F, 18.0F, 0.0F);
    }

    @Override
    public void setAngles(SortBotEntity entity, float limbAngle, float limbDistance, float animationProgress, float headYaw, float headPitch) {
        this.head.yaw = headYaw * ((float) Math.PI / 180.0F);
        this.head.pitch = headPitch * ((float) Math.PI / 180.0F);
        this.leftLeg.pitch = MathHelper.cos(limbAngle * 0.6662F) * 1.4F * limbDistance;
        this.rightLeg.pitch = MathHelper.cos(limbAngle * 0.6662F + (float) Math.PI) * 1.4F * limbDistance;
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, float red, float green, float blue, float alpha) {
        head.render(matrices, vertices, light, overlay, red, green, blue, alpha);
        body.render(matrices, vertices, light, overlay, red, green, blue, alpha);
        leftLeg.render(matrices, vertices, light, overlay, red, green, blue, alpha);
        rightLeg.render(matrices, vertices, light, overlay, red, green, blue, alpha);
    }
}
