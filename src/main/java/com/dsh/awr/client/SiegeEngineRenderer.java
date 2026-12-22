package com.dsh.awr.client;

import com.dsh.awr.entity.SiegeEngine;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class SiegeEngineRenderer extends EntityRenderer<SiegeEngine> {
    public SiegeEngineRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override public boolean shouldRender(SiegeEngine e,net.minecraft.client.renderer.culling.Frustum f,double x,double y,double z){
        return e.ladderLocked()?e.shouldRender(x,y,z)&&f.isVisible(e.getBoundingBox().inflate(15,14,15)):super.shouldRender(e,f,x,y,z);
    }
    @Override
    public void render(SiegeEngine entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int light) {
        pose.pushPose();
        // 1.21 的 ModelPart.Cube 顶点已按 1/16 折算成方块单位（见 ModelPart.Cube#compile），
        // 这里只做 1.12 实体渲染器的 y/x 翻转，不能再乘 0.0625，否则模型会小 16 倍。
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180-yaw));
        if(entity.landMobile()&&!entity.ladderLocked()){
            pose.translate(0,entity.renderLift(yaw,partialTick),0);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(entity.slopePitch(partialTick)));
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-entity.slopeRoll(partialTick)));
        }
        if(entity.packed()){
            pose.scale(-1,-1,1);
            var cart=SiegeModel.flatbed();
            cart.render(entity,pose,buffer.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(cart.texture())),light,OverlayTexture.NO_OVERLAY,partialTick);
        }else if(entity.getEngineType().brass()){
            pose.scale(-1f/16,1f/16,1f/16);
            BrassModel.get(entity.getEngineType()).render(entity,pose,buffer.getBuffer(
                net.minecraft.client.renderer.RenderType.entityCutoutNoCull(getTextureLocation(entity))),light,partialTick);
        }else{
        pose.scale(-1,-1,1);
        SiegeModel.get(entity.getEngineType()).render(
                entity, pose, buffer.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(
                        getTextureLocation(entity))),
                light, OverlayTexture.NO_OVERLAY, partialTick);
        }
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(SiegeEngine entity) {
        if(entity.getEngineType().brass())return ResourceLocation.fromNamespaceAndPath("awr","textures/entity/vehicle/"+entity.getEngineType().id+".png");
        return ResourceLocation.fromNamespaceAndPath("awr","textures/entity/vehicle/"+(entity.getEngineType().cargo ? entity.getEngineType().texture : "guild")+"_"+entity.tier()+".png");
    }
}
