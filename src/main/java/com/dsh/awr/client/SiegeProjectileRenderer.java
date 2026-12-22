package com.dsh.awr.client;

import com.dsh.awr.entity.SiegeProjectile;
import com.dsh.awr.entity.SiegeProjectile.Shape;
import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.io.IOException;
import java.util.*;

public final class SiegeProjectileRenderer<T extends SiegeProjectile> extends EntityRenderer<T> {
    private static final ResourceLocation ATLAS=ResourceLocation.fromNamespaceAndPath("awr","textures/entity/projectile/ordnance.png");
    private static final ResourceLocation PLAIN=ResourceLocation.fromNamespaceAndPath("awr","textures/entity/projectile/plain.png");
    private final Map<String,List<ModelPart.Cube>> models=new HashMap<>();
    private String asset(T e){
        if(e.round()==SiegeProjectile.Round.MORTAR)return "m2_60mm";
        if(e.round()!=SiegeProjectile.Round.LEGACY || e.shape()==Shape.BULLET)return "plain";
        return e.shape().id();
    }
    public SiegeProjectileRenderer(EntityRendererProvider.Context context) { super(context); }

    private static List<ModelPart.Cube> load(String name) {
        var id=ResourceLocation.fromNamespaceAndPath("awr","models/entity/projectile/"+name+".geo.json");
        var builder=CubeListBuilder.create();
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(id)) {
            var geo=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            var desc=geo.getAsJsonObject("description");
            for(JsonElement element:geo.getAsJsonArray("bones").get(0).getAsJsonObject().getAsJsonArray("cubes")) {
                var box=element.getAsJsonObject();
                var o=box.getAsJsonArray("origin");
                var d=box.getAsJsonArray("size");
                var uv=box.getAsJsonArray("uv");
                builder.addBox("part",o.get(0).getAsFloat(),o.get(1).getAsFloat(),o.get(2).getAsFloat(),
                        d.get(0).getAsInt(),d.get(1).getAsInt(),d.get(2).getAsInt(),uv.get(0).getAsInt(),uv.get(1).getAsInt());
            }
            return builder.getCubes().stream().map(c->c.bake(desc.get("texture_width").getAsInt(),
                    desc.get("texture_height").getAsInt())).toList();
        } catch(IOException e) { throw new IllegalStateException("Missing projectile "+id,e); }
    }

    @Override public ResourceLocation getTextureLocation(T e) { return e.round()!=SiegeProjectile.Round.LEGACY || e.shape()==Shape.BULLET?PLAIN:ATLAS; }

    @Override public void render(T e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        Shape shape=e.shape();
        var cubes=models.computeIfAbsent(asset(e),SiegeProjectileRenderer::load);
        pose.pushPose();
        // AbstractArrow defines positive yaw toward +X. The nose points along local +Z.
        pose.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial,e.yRotO,e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.rotLerp(partial,e.xRotO,e.getXRot())));
        if(e.embedded()&&!e.sticks()){pose.popPose();return;}
        if(e.embedded()) pose.translate(0,0,shape==Shape.ROCKET ? -0.46 : -0.62);
        float age=e.tickCount+partial;
        if(shape==Shape.STONE || shape==Shape.PEBBLE) {
            pose.mulPose(Axis.ZP.rotationDegrees(e.getId()*37f%360+age*5));
            pose.mulPose(Axis.XP.rotationDegrees(age*(shape==Shape.STONE ? 8 : 15)));
        } else if(shape==Shape.GRAPE || shape==Shape.CANISTER) {
            pose.mulPose(Axis.ZP.rotationDegrees(age*12));
        }
        // Cube.compile already converts to 1/16 block. This atlas uses 64 units per block.
        float size=shape==Shape.BULLET && e.round()==SiegeProjectile.Round.LEGACY?.021875f:e.round().size;
        pose.scale(size,size,size);
        var vertices=buffers.getBuffer(RenderType.entityCutout(getTextureLocation(e)));
        for (var cube:cubes) cube.compile(pose.last(),vertices,light,OverlayTexture.NO_OVERLAY,-1);
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
