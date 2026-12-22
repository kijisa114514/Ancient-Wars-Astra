package com.dsh.awr.client;

import com.dsh.awr.entity.AwrWorkerEntity;
import com.dsh.awr.entity.SiegeEngine;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class AwrWorkerRenderer extends MobRenderer<AwrWorkerEntity, HumanoidModel<AwrWorkerEntity>> {

    public AwrWorkerRenderer(EntityRendererProvider.Context context) {
        super(context, new Hauler(context), 0.5F);
        addLayer(new net.minecraft.client.renderer.entity.layers.ItemInHandLayer<>(this,context.getItemInHandRenderer()));
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
            new net.minecraft.client.model.HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
            new net.minecraft.client.model.HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
    }

    private static final class Hauler extends net.minecraft.client.model.PlayerModel<AwrWorkerEntity> {
        Hauler(EntityRendererProvider.Context ctx){super(ctx.bakeLayer(ModelLayers.PLAYER),false);}

        @Override public void setupAnim(AwrWorkerEntity worker,float swing,float speed,float age,float yaw,float pitch){
            // This renderer is shared by idle, working and hauling NPCs.
            head.resetPose();hat.resetPose();body.resetPose();
            rightArm.resetPose();leftArm.resetPose();rightLeg.resetPose();leftLeg.resetPose();
            super.setupAnim(worker,swing,speed,age,yaw,pitch);
            if(!(worker.getVehicle() instanceof SiegeEngine cart && cart.packed()))return;
            float partial=Mth.clamp(age-worker.tickCount,0,1);
            float phase=cart.haulDistance(partial)*Mth.TWO_PI/1.56f;
            float load=cart.haulEffort(partial);
            float stride=Mth.sin(phase)*load;
            float lift=Mth.cos(phase)*load;
            float bob=.75f*stride*stride;
            rightLeg.xRot=-.57f*stride;
            leftLeg.xRot=.57f*stride;
            rightLeg.y+=bob-1.55f*Math.max(0,lift);
            leftLeg.y+=bob-1.55f*Math.max(0,-lift);
            float lean=.12f+.17f*load;
            body.xRot=lean;
            body.z=-12*Mth.sin(lean);
            body.y=bob+12*(1-Mth.cos(lean));
            head.z=body.z;head.y=body.y;
            head.yRot=Mth.clamp(head.yRot,-.35f,.35f);
            head.xRot=.07f+.025f*stride;
            hat.copyFrom(head);
            // Both hands stay behind the hips, separated by the width of the shafts.
            for(var arm:new net.minecraft.client.model.geom.ModelPart[]{rightArm,leftArm}){
                arm.y=body.y+2;
                arm.z=-10*Mth.sin(lean);
                arm.xRot=.32f+lean+.05f*bob;
                arm.yRot=0;
                arm.zRot=arm==rightArm?.46f:-.46f;
            }
            jacket.copyFrom(body);rightSleeve.copyFrom(rightArm);leftSleeve.copyFrom(leftArm);
            rightPants.copyFrom(rightLeg);leftPants.copyFrom(leftLeg);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(AwrWorkerEntity entity) {
        return RetinueSkins.get(entity,entity.workSkin());
    }

    @Override
    protected void scale(AwrWorkerEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(0.94F, 0.94F, 0.94F);
    }
}
