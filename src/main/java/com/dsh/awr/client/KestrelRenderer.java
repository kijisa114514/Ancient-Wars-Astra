package com.dsh.awr.client;
import com.dsh.awr.entity.Kestrel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class KestrelRenderer extends EntityRenderer<Kestrel>{
    private final SiegeModel model;
    public KestrelRenderer(EntityRendererProvider.Context ctx){super(ctx);model=SiegeModel.plane();shadowRadius=2.5f;}
    public ResourceLocation getTextureLocation(Kestrel e){return model.texture();}
    public boolean shouldRender(Kestrel e,Frustum f,double x,double y,double z){
        return f.isVisible(e.getBoundingBox().inflate(8));
    }
    public void render(Kestrel e,float yaw,float partial,PoseStack pose,MultiBufferSource buffer,int light){
        pose.pushPose();
        pose.translate(0,Kestrel.CENTER,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,e.yRotO,e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial,e.xRotO,e.getXRot())));
        pose.mulPose(Axis.ZP.rotationDegrees(-Mth.lerp(partial,e.oldBank,e.bank())));
        pose.scale(-1,-1,1);
        model.renderPlane(e,pose,buffer.getBuffer(RenderType.entityCutoutNoCull(model.texture())),light,partial);
        pose.popPose();
        super.render(e,yaw,partial,pose,buffer,light);
    }
}