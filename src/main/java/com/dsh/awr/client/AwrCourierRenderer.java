package com.dsh.awr.client;

import com.dsh.awr.entity.AwrCourierEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class AwrCourierRenderer extends HumanoidMobRenderer<AwrCourierEntity, HumanoidModel<AwrCourierEntity>> {

    public AwrCourierRenderer(EntityRendererProvider.Context context) {
        super(context, new net.minecraft.client.model.PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER),false), 0.5F);
        
        addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<AwrCourierEntity,HumanoidModel<AwrCourierEntity>>(this){
            @Override public void render(com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.MultiBufferSource buffers,int light,
                                          AwrCourierEntity courier,float swing,float speed,float partial,float age,float yaw,float pitch){
                if(courier.pack().isEmpty()||courier.isInvisible())return;
                pose.pushPose();
                getParentModel().body.translateAndRotate(pose);
                pose.translate(0,.34,.29);
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180));
                pose.scale(.74F,.74F,.74F);
                context.getItemRenderer().renderStatic(courier.pack(),net.minecraft.world.item.ItemDisplayContext.NONE,
                    light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,pose,buffers,courier.level(),courier.getId());
                pose.popPose();
            }
        });
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
            new net.minecraft.client.model.HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
            new net.minecraft.client.model.HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(AwrCourierEntity entity) {
        return RetinueSkins.get(entity,"courier");
    }
}
