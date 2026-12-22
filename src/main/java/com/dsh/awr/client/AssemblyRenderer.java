package com.dsh.awr.client;
import com.dsh.awr.AwrMod;
import com.dsh.awr.entity.SiegeEngine;
import com.dsh.awr.entity.SiegeEngine.Type;
import com.dsh.awr.worksite.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

public final class AssemblyRenderer implements BlockEntityRenderer<AwrWorksiteBlockEntity> {
    private SiegeEngine dummy;
    private Type current;
    private SiegeModel aircraft;
    private boolean plane;
    private int step;
    private void prepare(Type type,int progress){
        if(plane!=(type==null))extent=null;
        plane=type==null;step=progress;
        if(plane){if(aircraft==null)aircraft=SiegeModel.plane();}
        else model(type);
    }
    private float yaw=137,pitch=19;
    private Probe extent;

    private SiegeEngine model(Type type){
        var level=Minecraft.getInstance().level;
        if(dummy==null||dummy.level()!=level||current!=type){
            dummy=AwrMod.SIEGE_ENGINE.get().create(level);
            dummy.setEngineType(type);dummy.setTier(1);dummy.tickCount=100;
            current=type;extent=null;
        }
        return dummy;
    }
    private RenderType layer(Type type){
        if(plane)return RenderType.entityCutoutNoCull(aircraft.texture());
        return RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("awr","textures/entity/vehicle/"+(type.brass()?type.id:"guild_1")+".png"));
    }
    private void draw(PoseStack pose,VertexConsumer vertices,int light,boolean chassis){
        pose.pushPose();
        if(plane){
            pose.translate(0,com.dsh.awr.entity.Kestrel.CENTER,0);
            pose.mulPose(Axis.XP.rotationDegrees(10.1f));
            pose.scale(-1,-1,1);
            aircraft.assemblePlane(pose,vertices,light,step);
        }else if(current.brass()){
            pose.scale(-1f/16,1f/16,1f/16);
            BrassModel.get(current).render(dummy,pose,vertices,light,0,chassis);
        }else{
            pose.scale(-1,-1,1);
            SiegeModel.get(current).render(dummy,pose,vertices,light,OverlayTexture.NO_OVERLAY,0,chassis);
        }
        pose.popPose();
    }
    public AABB getRenderBoundingBox(AwrWorksiteBlockEntity be){
        return be.kind()==AwrWorksiteBlockEntity.Kind.FOUNDRY?be.workArea().inflate(1):new AABB(be.getBlockPos());
    }
    public void render(AwrWorksiteBlockEntity be,float partial,PoseStack pose,MultiBufferSource source,int light,int overlay){
        var f=be.foundry;
        if(!f.running||f.bay<0||be.kind()!=AwrWorksiteBlockEntity.Kind.FOUNDRY)return;
        var pos=f.spot(be,f.bay);
        var off=pos.subtract(be.getBlockPos());
        prepare(f.aircraft()?null:f.type(),f.progress);
        pose.pushPose();
        pose.translate(off.getX()+.5,off.getY(),off.getZ()+.5);
        pose.mulPose(Axis.YP.rotationDegrees(180-be.getBlockState().getValue(AwrWorksiteBlock.FACING).toYRot()));
        draw(pose,source.getBuffer(layer(current)),LevelRenderer.getLightColor(be.getLevel(),pos),true);
        pose.popPose();
    }
    public void turn(double x,double y){
        yaw+=x*1.5f;pitch=(float)Math.clamp(pitch+y,-15,70);extent=null;
    }
    private void orient(PoseStack pose){
        pose.mulPose(Axis.XP.rotationDegrees(pitch));pose.mulPose(Axis.YP.rotationDegrees(yaw));
    }
    public void show(GuiGraphics g,Type type,int x,int y,int width,int height){
        prepare(type,16);
        if(extent==null){
            extent=new Probe();var p=new PoseStack();orient(p);draw(p,extent,LightTexture.FULL_BRIGHT,false);
        }
        var b=extent;if(b.x1<b.x0)return;
        float scale=Math.min((width-9)/Math.max(.1f,b.x1-b.x0),(height-10)/Math.max(.1f,b.y1-b.y0));
        var p=g.pose();
        g.flush();p.pushPose();
        p.translate(x+width*.5,y+height*.5,160);
        p.scale(scale,-scale,scale);
        p.translate(-(b.x0+b.x1)/2,-(b.y0+b.y1)/2,0);
        orient(p);
        Lighting.setupForEntityInInventory();
        draw(p,g.bufferSource().getBuffer(layer(type)),LightTexture.FULL_BRIGHT,false);
        g.flush();p.popPose();Lighting.setupFor3DItems();
    }
    private static final class Probe implements VertexConsumer {
        float x0=1000,y0=1000,x1=-1000,y1=-1000;
        public VertexConsumer addVertex(float x,float y,float z){
            x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y);return this;
        }
        public VertexConsumer setColor(int r,int g,int b,int a){return this;}
        public VertexConsumer setUv(float u,float v){return this;}
        public VertexConsumer setUv1(int u,int v){return this;}
        public VertexConsumer setUv2(int u,int v){return this;}
        public VertexConsumer setNormal(float x,float y,float z){return this;}
    }
}
