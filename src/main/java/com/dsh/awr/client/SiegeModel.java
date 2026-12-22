package com.dsh.awr.client;

import com.dsh.awr.AwrMod;
import com.dsh.awr.entity.SiegeEngine;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Guild siege rigs and the two legacy cargo vehicles. */
public final class SiegeModel {
    private static final Map<SiegeEngine.Type, SiegeModel> CACHE = new EnumMap<>(SiegeEngine.Type.class);

    private final List<Part> roots;
    private final Map<String, Part> parts;
    private final ResourceLocation texture;

    public static SiegeModel get(SiegeEngine.Type type) {
        return CACHE.computeIfAbsent(type, SiegeModel::new);
    }

    private static SiegeModel cart;
    static SiegeModel flatbed(){
        if(cart==null)cart=new SiegeModel(SiegeEngine.Type.BALLISTA,"flatbed_loaded");
        return cart;
    }
    private SiegeModel(SiegeEngine.Type type){this(type,type.id);}
    private SiegeModel(SiegeEngine.Type type,String model) {
        this.texture = ResourceLocation.fromNamespaceAndPath("awr",
                "textures/entity/vehicle/" + (model.equals("kestrel")?"kestrel.png":textureName(type)));
        ResourceLocation modelId = ResourceLocation.fromNamespaceAndPath("awr",
                "models/entity/siege/" + model + ".json");
        try {
            Resource resource = Minecraft.getInstance().getResourceManager()
                    .getResource(modelId).orElseThrow();
            JsonObject json;
            try (InputStreamReader reader = new InputStreamReader(
                    resource.open(), StandardCharsets.UTF_8)) {
                json = JsonParser.parseReader(reader).getAsJsonObject();
            }
            JsonObject partJson = json.getAsJsonObject("parts");
            Map<String, Part> built = new HashMap<>();
            for (String name : partJson.keySet()) {
                buildPart(name, partJson, built);
            }
            this.parts = built;
            this.roots = new ArrayList<>();
            for (JsonElement rootName : json.getAsJsonArray("roots")) {
                Part part = built.get(rootName.getAsString());
                if (part != null) {
                    this.roots.add(part);
                }
            }
            for(Part part:built.values()) if(part.ammo!=null) {
                shells.computeIfAbsent(part.ammo,this::bakeShell);
                if(part.ammo.equals("stone")) shells.computeIfAbsent("pebble",this::bakeShell);
                if(part.ammo.equals("iron")) for(String variant:List.of("grape","canister")) shells.computeIfAbsent(variant,this::bakeShell);
            }
            int cubes = built.values().stream().mapToInt(p -> p.cubes.size()).sum();
            AwrMod.LOGGER.info("[AWR-MODEL] {} parts={} roots={} cubes={}",
                    model, built.size(), this.roots.size(), cubes);
        } catch (Throwable t) {
            throw new IllegalStateException("failed to load siege model " + modelId, t);
        }
    }

    private static String textureName(SiegeEngine.Type type) {
        return (type.cargo ? type.texture : "guild")+"_1.png";
    }

    private static Part buildPart(String name, JsonObject all, Map<String, Part> built) {
        Part existing = built.get(name);
        if (existing != null) {
            return existing;
        }
        JsonObject p = all.getAsJsonObject(name);
        Part part = new Part(name);
        part.u = p.get("u").getAsInt();
        part.v = p.get("v").getAsInt();
        JsonArray pos = p.getAsJsonArray("pos");
        JsonArray rot = p.getAsJsonArray("rot");
        part.pos = new float[]{pos.get(0).getAsFloat(), pos.get(1).getAsFloat(), pos.get(2).getAsFloat()};
        part.baseRot = new float[]{rot.get(0).getAsFloat(), rot.get(1).getAsFloat(), rot.get(2).getAsFloat()};
        part.rot = part.baseRot.clone();

        CubeListBuilder cubes = CubeListBuilder.create();
        for (JsonElement boxElement : p.getAsJsonArray("boxes")) {
            JsonArray box = boxElement.getAsJsonArray();
            float x = box.get(0).getAsFloat();
            float y = box.get(1).getAsFloat();
            float z = box.get(2).getAsFloat();
            if(all.has("propeller")){
                cubes.texOffs(box.get(6).getAsInt(),box.get(7).getAsInt()).addBox(x,y,z,box.get(3).getAsFloat(),box.get(4).getAsFloat(),box.get(5).getAsFloat());
                continue;
            }
            int w = Math.round(box.get(3).getAsFloat());
            int h = Math.round(box.get(4).getAsFloat());
            int d = Math.round(box.get(5).getAsFloat());
            cubes.addBox("box", x, y, z, w, h, d,
                    box.size()>6 ? box.get(6).getAsInt() : part.u,
                    box.size()>7 ? box.get(7).getAsInt() : part.v);
        }
        for (CubeDefinition definition : cubes.getCubes()) {
            part.cubes.add(all.has("frame") ? definition.bake(1024,all.has("propeller")?512:1024) : definition.bake(256,256));
        }
        if(p.has("ammo")) {
            part.ammo=p.get("ammo").getAsString();
            part.scale=p.getAsJsonArray("units").get(0).getAsFloat();
        }
        if (p.has("children")) {
            for (JsonElement child : p.getAsJsonArray("children")) {
                part.children.add(buildPart(child.getAsString(), all, built));
            }
        }
        built.put(name, part);
        return part;
    }

    private final Map<String,List<ModelPart.Cube>> shells=new HashMap<>();
    private List<ModelPart.Cube> bakeShell(String name) {
        var id=ResourceLocation.fromNamespaceAndPath("awr","models/entity/projectile/"+name+".geo.json");
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(id)) {
            var bones=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
            var builder=CubeListBuilder.create();
            for(var bone:bones) for(var el:bone.getAsJsonObject().getAsJsonArray("cubes")){
                var cube=el.getAsJsonObject();
                var o=cube.getAsJsonArray("origin");var d=cube.getAsJsonArray("size");var uv=cube.getAsJsonArray("uv");
                int h=d.get(1).getAsInt(), depth=d.get(2).getAsInt();
                builder.addBox("ammo",o.get(0).getAsFloat(),-o.get(1).getAsFloat()-h,-o.get(2).getAsFloat()-depth,
                    d.get(0).getAsInt(),h,depth,uv.get(0).getAsInt(),512+uv.get(1).getAsInt());
            }
            return builder.getCubes().stream().map(c->c.bake(1024,1024)).toList();
        } catch(java.io.IOException ex){throw new IllegalStateException("Missing "+id,ex);}
    }
    public ResourceLocation texture() {
        return this.texture;
    }

    public void render(SiegeEngine engine, PoseStack pose, VertexConsumer buffer,
                       int light, int overlay, float partialTick) {
        render(engine,pose,buffer,light,overlay,partialTick,false);
    }
    void render(SiegeEngine engine,PoseStack pose,VertexConsumer buffer,int light,int overlay,float partialTick,boolean chassis){
        ladderChassis=chassis;applyAnimation(engine,partialTick);
        Part upper=parts.get("yaw");
        if(upper!=null)upper.visible=!chassis;
        for (Part root : this.roots) {
            renderPart(root, pose, buffer, light, overlay);
        }
    }

    static SiegeModel plane(){return new SiegeModel(SiegeEngine.Type.BALLISTA,"kestrel");}
    void renderPlane(com.dsh.awr.entity.Kestrel e,PoseStack pose,VertexConsumer buffer,int light,float partial){
        float bank=Mth.lerp(partial,e.oldBank,e.bank()),wheel=Mth.lerp(partial,e.oldWheel,e.wheel);
        parts.get("propeller").rot[2]=Mth.lerp(partial,e.oldProp,e.prop);
        parts.get("tnt").visible=e.loaded();
        parts.get("port_dispenser").slide=e.flash>0&&e.shot()<0?1.5f:0;
        parts.get("starboard_dispenser").slide=e.flash>0&&e.shot()>0?1.5f:0;
        for(int s:new int[]{-1,1}){
            parts.get("door_"+s).rot[2]=-s*1.71f*Mth.lerp(partial,e.oldDoor,e.door());
            parts.get("wheel_"+s).rot[0]=-wheel;
            parts.get("upper_aileron_"+s).rot[0]=bank*s*.008f;
            parts.get("lower_aileron_"+s).rot[0]=bank*s*.008f;
        }
        parts.get("tailwheel").rot[0]=-wheel*2;
        parts.get("elevator").rot[0]=-e.getXRot()*.006f;
        parts.get("rudder").rot[1]=bank*.007f;
        for(var root:roots)renderPart(root,pose,buffer,light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
    }
    void assemblePlane(PoseStack pose,VertexConsumer buffer,int light,int progress){
        parts.get("tnt").visible=false;
        for(String name:new String[]{"tailplane","radial","bay"})parts.get(name).visible=progress>=4;
        for(String name:new String[]{"lower_wing","port_rack","starboard_rack"})parts.get(name).visible=progress>=8;
        for(String name:new String[]{"upper_wing","rigging"})parts.get(name).visible=progress>=12;
        parts.get("propeller").visible=progress>=16;
        for(var root:roots)renderPart(root,pose,buffer,light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
    }
    private void renderPart(Part part, PoseStack pose, VertexConsumer buffer, int light, int overlay) {
        if (!part.visible) return;
        pose.pushPose();
        // ModelPart 的层级约定：位移是像素/16，旋转顺序为 Z→Y→X（1.12 ModelRenderer 同样顺序）。
        pose.translate(part.pos[0] / 16.0F, part.pos[1] / 16.0F, (part.pos[2]+part.slide) / 16.0F);
        pose.mulPose(Axis.ZP.rotation(part.rot[2]));
        pose.mulPose(Axis.YP.rotation(part.rot[1]));
        pose.mulPose(Axis.XP.rotation(part.rot[0]));
        if (part.stretch!=1) pose.scale(part.stretch,1,part.stretch);
        if(part.ammo!=null) {
            String n=part.variant==null?part.ammo:part.variant;
            float size=n.equals("grape")?.22f:n.equals("canister")?.21f:part.scale;
            pose.scale(size,size,size);
            for(var cube:shells.get(n)) cube.compile(pose.last(),buffer,light,overlay,-1);
        }
        for (ModelPart.Cube cube : part.cubes) {
            cube.compile(pose.last(), buffer, light, overlay, -1);
        }
        for (Part child : part.children) {
            renderPart(child, pose, buffer, light, overlay);
        }
        pose.popPose();
    }

    private boolean ladderChassis;
    private static double smooth(double a,double b,double t){double v=Math.clamp((t-a)/(b-a),0,1);return v*v*(3-2*v);}
    private void applyAnimation(SiegeEngine engine,float partialTick) {
        for (Part part : this.parts.values()) {
            part.rot[0] = part.baseRot[0];
            part.rot[1] = part.baseRot[1];
            part.rot[2] = part.baseRot[2];
        }
        SiegeEngine.Type type=engine.getEngineType();
        float elapsed=engine.getCooldown()==0?engine.reloadDuration():Math.max(0,engine.reloadDuration()-engine.getCooldown()+partialTick);
        float progress=Mth.clamp(elapsed/Math.max(1,engine.reloadDuration()),0,1);
        float launch=switch(type.family()) {case CATAPULT -> 18; case TREBUCHET -> 24; default -> 5;};
        float kick=elapsed<launch ? elapsed/launch : Math.max(0,(engine.reloadDuration()-elapsed)/Math.max(1,engine.reloadDuration()-launch));
        float wheel=Mth.lerp(partialTick,engine.oldWheel,engine.wheel);
        if(engine.packed()){
            // In the cart's inverted Y frame the lower rim moves toward +Z.
            float pixels=wheel*16f/2.35f;
            for(String key:WHEELS)setX(key,pixels/(key.startsWith("F")?6:10));
            return;
        }
        for (String key: WHEELS) setX(key,wheel);
        if(engine.isBridge()){
            int state=Math.abs(engine.ladderState()),h=state/128;
            double t=state%128/100d,ext=smooth(.12,.76,t),travel=(6+8*h)*ext;
            for(String k:List.of("slide_mid","slide_tip"))parts.get(k).pos[2]=-(float)travel;
            setX("rear",(float)Math.toRadians(90-120*smooth(.29,.65,t)));
            setX("tail",(float)Math.toRadians(90-90*smooth(.09,.32,t)));
            setX("front",(float)Math.toRadians(-90+109.4712*smooth(.7,1,t)));
            for(int s:new int[]{-1,1}){
                var p=engine.blockPosition().relative(net.minecraft.core.Direction.fromYRot(engine.getYRot()),3+h/2).below();
                double drop=engine.level().getFluidState(p).isEmpty()?0:smooth(.76,1,t);
                parts.get("trolley"+s).pos[2]=(float)(-22-20*ext);
                parts.get("float"+s).pos[1]=(float)(-29+36*drop);
                parts.get("sleeve"+s).pos[1]=(float)(-29+18*drop);
                setX("winch"+s,(float)(travel*2/9));
                for(int z:new int[]{-30,30}){
                    parts.get("jack"+s+"_"+z).pos[1]=(float)(-5+2.5*smooth(0,.12,t));
                    setX("axle"+s+"_"+z+"WheelPivot",wheel*16/2.35f/10);
                }
            }
            parts.get("slide_mid").visible=!ladderChassis;return;
        }
        if(engine.isLadder()){
            int state=engine.ladderState();
            double t=Math.abs(state)%128/100d;
            var pose=com.dsh.awr.entity.HeavyLadder.pose(Math.max(2,Math.abs(state)/128),t);
            setX("elevation",(float)-pose.angle());
            setX("landing",(float)(pose.angle()-Math.toRadians(88)*smooth(.01,.28,t)*(1-smooth(.87,1,t))));
            setX("access",(float)Math.toRadians(80-122*smooth(.08,.48,t)));
            for(String key:WHEELS)setX(key,wheel*16/2.35f/11);
            for(String k:List.of("extension_mid","extension_tip"))parts.get(k).pos[2]=-(float)pose.extension();
            double dy=13+38*Math.sin(pose.angle()),dz=-68+38*Math.cos(pose.angle());
            for(int s:new int[]{-1,1}){
                setX("brace_"+s,(float)Math.atan2(dz,dy));
                setX("winch_"+s,(float)(4*Math.PI*smooth(.15,1,t)));
                for(String k:List.of("sleeve_","piston_"))parts.get(k+s).pos[1]=(float)(12-Math.hypot(dy,dz)/2);
                for(int z:new int[]{-11,11})parts.get("jack_"+s+"_"+z).pos[1]=-6+(float)(4.5*smooth(0,.2,t));
            }
            parts.get("elevation").visible=!ladderChassis;
            return;
        }
        if (type.cargo) return;
        setY("yaw",engine.interpolatedTurret(partialTick)*Mth.DEG_TO_RAD);
        float elevation=Mth.clamp(engine.interpolatedPitch(partialTick),-20,60)*Mth.DEG_TO_RAD;
        setX("pitch",-elevation);
        setX("winch",progress*Mth.TWO_PI*3);
        Part load=parts.get("payload");
        if(load!=null) {
            load.visible=progress>=.90f || elapsed<engine.releaseTick();
            if("stone".equals(load.ammo)) load.variant=engine.mode()==1?"stone":"pebble";
            if(type.family()==SiegeEngine.Type.BALLISTA) load.slide=progress>=.90f?0:-19*kick;
        }
        if(type.family()==SiegeEngine.Type.CANNON) {
            String shell=switch(engine.mode()){ case 1 -> "iron";case 3 -> "canister";default -> "grape"; };
            for(int i=0;i<4;i++) parts.get("reserve"+i).variant=shell;
        }
        switch(type.family()) {
            case BALLISTA -> {
                float angle=kick*0.27f;
                float end=6+25*Mth.cos(angle)+9*Mth.sin(angle);
                float forward=14+25*Mth.sin(angle)-9*Mth.cos(angle);
                for(int side : SIDES) {
                    setY(side==1?"limb1":"limb-1",side*angle);
                    Part cord=parts.get(side==1?"cord1":"cord-1");
                    float depth=forward+13-19*kick;
                    cord.stretch=Mth.sqrt(end*end+depth*depth)/36;
                    cord.pos[0]=side*end;
                    cord.pos[2]=-forward;
                    cord.rot[1]=-side*((float)Math.atan2(18,31)-(float)Math.atan2(forward+13-19*kick,end));
                }
            }
            case CATAPULT,TREBUCHET -> {
                boolean heavy=type.family()==SiegeEngine.Type.TREBUCHET;
                float start=type==SiegeEngine.Type.TREBUCHET_GIANT?-20:heavy?-14:3,end=heavy?80:77;
                launch=engine.releaseTick();
                float u=Math.min(1,elapsed/launch),dt=Math.max(0,elapsed-launch);
                float a=start+(end-start)*(float)Math.pow(u,2.15)+9*ease(dt/3)-12*smooth((dt-3)/6)
                    -(end-start-3)*smooth((dt-10)/(engine.reloadDuration()*.89f-launch-10));
                float theta=35+115*(float)Math.pow(u,3.7)+69*ease(dt/8)-189*smooth((dt-8)/17)
                    +14*smooth((dt-25)/11)-9*smooth((dt-36)/10);
                setX("arm",a*Mth.DEG_TO_RAD);
                setX("weight",-a*Mth.DEG_TO_RAD);
                setX("sling",(theta-a)*Mth.DEG_TO_RAD);
                setX("pouch",(-theta+Math.max(0,theta-150)*.55f)*Mth.DEG_TO_RAD);
            }
            case CANNON -> parts.get("recoil").slide=4*kick;
            case BATTERING_RAM -> {
                float e=elapsed;
                float swing=(e<10?36*smooth(e/10):e<17?36-66*(1-Mth.cos((e-10)*Mth.PI/14)):
                    e<24?-30+36*smooth((e-17)/7):6*(1-smooth((e-24)/Math.max(1,engine.reloadDuration()-24))))*Mth.DEG_TO_RAD;
                if(engine.getCooldown()==0)swing=0;
                setX("suspension0",swing); setX("suspension1",swing); setX("hanger",-swing);
            }
            case HWACHA -> {
                int gone=engine.getCooldown()==0 ? 0 : Math.min(36,1+(int)(elapsed/5));
                if(elapsed>=180) gone=Math.max(0,36-(int)((elapsed-180)*36/Math.max(1,engine.reloadDuration()-180)));
                for(int i=0;i<36;i++) parts.get(ROCKETS[i]).visible=i>=gone;
            }
            default -> {}
        }
    }
    private static final String[] WHEELS={"FLWheelPivot","FRWheelPivot","RLWheelPivot","RRWheelPivot","padleAxle"};
    private static final int[] SIDES={1,-1};
    private static final String[] ROCKETS=java.util.stream.IntStream.range(0,36).mapToObj(i->"rocket"+i).toArray(String[]::new);

    private static float smooth(float x){x=Mth.clamp(x,0,1);return x*x*(3-2*x);}
    private static float ease(float x){x=1-Mth.clamp(x,0,1);return 1-x*x;}
    private void setX(String name, float value) {
        Part part = this.parts.get(name);
        if (part != null) {
            part.rot[0] = value;
        }
    }

    private void setY(String name, float value) {
        Part part = this.parts.get(name);
        if (part != null) {
            part.rot[1] = value;
        }
    }

    private static final class Part {
        final String name;
        boolean visible=true;
        String ammo,variant;
        float scale,slide,stretch=1;
        int u;
        int v;
        float[] pos = new float[3];
        float[] baseRot = new float[3];
        float[] rot = new float[3];
        final List<ModelPart.Cube> cubes = new ArrayList<>();
        final List<Part> children = new ArrayList<>();

        Part(String name) {
            this.name = name;
        }
    }
}
