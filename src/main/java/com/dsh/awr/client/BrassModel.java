package com.dsh.awr.client;

import com.dsh.awr.entity.SiegeEngine;
import com.dsh.awr.entity.SiegeEngine.Type;
import com.google.gson.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.io.*;
import java.util.*;

final class BrassModel {
    private static final Map<Type,BrassModel> CACHE=new EnumMap<>(Type.class);
    static BrassModel get(Type t){return CACHE.computeIfAbsent(t,BrassModel::new);}
    private final Map<String,Bone> bones=new LinkedHashMap<>();
    private final Map<String,List<Track>> clips=new HashMap<>();
    private final Bone root;
    private final Type type;
    private final String firing;
    private static final String[] MOUNTS={"front_gun","rear_gun","front_mg","rear_mg"};

    private final class Bone {
        final float[] pivot=new float[3],base=new float[3],pose=new float[9],faces;
        final String name;
        final boolean upperAssembly;
        final Bone[] children;
        Bone(DataInputStream in)throws IOException{
            name=in.readUTF();
            upperAssembly=name.equals("turret")||name.equals("traverse")||name.endsWith("_yaw")
                    ||name.equals("elevation")||name.contains("vapor");
            bones.put(name,this);
            for(int i=0;i<3;i++) pivot[i]=in.readFloat();
            for(int i=0;i<3;i++) base[i]=in.readFloat();
            faces=new float[in.readUnsignedShort()*6*19];
            children=new Bone[in.readUnsignedShort()];
            for(int i=0;i<faces.length;i++)faces[i]=in.readFloat();
            for(int i=0;i<children.length;i++)children[i]=new Bone(in);
        }
        void clear(){
            Arrays.fill(pose,0);
            pose[6]=pose[7]=pose[8]=1;
        }
        void draw(PoseStack stack,VertexConsumer out,int light,boolean chassis){
            // Skip the entire subtree before transforms, including all barrel and sight children.
            if(chassis && upperAssembly)return;
            if(pose[6]<=.01f&&pose[7]<=.01f&&pose[8]<=.01f)return;
            stack.pushPose();
            stack.translate(pivot[0]-pose[3],pivot[1]+pose[4],pivot[2]+pose[5]);
            stack.mulPose(Axis.ZP.rotationDegrees(base[2]+pose[2]));
            stack.mulPose(Axis.YP.rotationDegrees(base[1]-pose[1]));
            stack.mulPose(Axis.XP.rotationDegrees(base[0]-pose[0]));
            if(pose[6]!=1||pose[7]!=1||pose[8]!=1)stack.scale(pose[6],pose[7],pose[8]);
            stack.translate(-pivot[0],-pivot[1],-pivot[2]);
            PoseStack.Pose m=stack.last();
            float[] f=faces;
            var normal = new org.joml.Vector3f();
            var vertex = new org.joml.Vector3f();
            for(int q=0;q<f.length;q+=19){
                m.transformNormal(f[q],f[q+1],f[q+2],normal);
                for(int i=0;i<4;i++){
                    int k=q+3+i*3;
                    m.pose().transformPosition(f[k],f[k+1],f[k+2],vertex);
                    out.addVertex(vertex.x,vertex.y,vertex.z,-1,
                        f[q+((i==1||i==2)?17:15)],f[q+(i>=2?18:16)],
                        OverlayTexture.NO_OVERLAY,light,normal.x,normal.y,normal.z);
                }
            }
            for(Bone child:children)child.draw(stack,out,light,chassis);
            stack.popPose();
        }
    }
    private record Track(Bone bone,int channel,float[] keys) {
        void sample(float t){
            int i=0;
            while(i+4<keys.length && keys[i+4]<=t)i+=4;
            int j=Math.min(i+4,keys.length-4);
            float u=i==j?0:Mth.clamp((t-keys[i])/(keys[j]-keys[i]),0,1);
            for(int a=1;a<=3;a++)bone.pose[channel+a-1]=Mth.lerp(u,keys[i+a],keys[j+a]);
        }
    }
    private BrassModel(Type t){
        type=t;
        firing=switch(t){
            case T35,M50_ONTOS -> "salvo";
            case FLAK_41_5CM,MAXIM_M1910 -> "burst";
            case M2_60MM -> "cycle";
            default -> "fire";
        };
        var resources=Minecraft.getInstance().getResourceManager();
        String path="brass/"+t.id;
        try(var in=new DataInputStream(new BufferedInputStream(resources.open(ResourceLocation.fromNamespaceAndPath("awr",path+".bin"))));
            var reader=resources.openAsReader(ResourceLocation.fromNamespaceAndPath("awr",path+".json"))){
            root=new Bone(in);
            for(var clip:JsonParser.parseReader(reader).getAsJsonObject().entrySet()){
                List<Track> tracks=new ArrayList<>();
                clips.put(clip.getKey(),tracks);
                for(var part:clip.getValue().getAsJsonObject().getAsJsonObject("bones").entrySet()){
                    Bone b=Objects.requireNonNull(bones.get(part.getKey()),part.getKey());
                    for(var attr:part.getValue().getAsJsonObject().entrySet()){
                        int ch=switch(attr.getKey()){case "rotation"->0;case "position"->3;default->6;};
                        SortedMap<Float,JsonArray> ordered=new TreeMap<>();
                        for(var key:attr.getValue().getAsJsonObject().entrySet())
                            ordered.put(Float.parseFloat(key.getKey()),key.getValue().getAsJsonArray());
                        float[] keys=new float[4*ordered.size()];
                        int i=0;
                        for(var key:ordered.entrySet()){
                            keys[i++]=key.getKey();
                            for(var element:key.getValue())keys[i++]=element.getAsFloat();
                        }
                        tracks.add(new Track(b,ch,keys));
                    }
                }
            }
        }catch(IOException ex){throw new IllegalStateException(path,ex);}
    }
    private void play(String clip,float time){
        for(Track track:clips.get(clip))track.sample(time);
    }
    void render(SiegeEngine e,PoseStack p,VertexConsumer out,int light,float partial){
        render(e,p,out,light,partial,false);
    }
    void render(SiegeEngine e,PoseStack p,VertexConsumer out,int light,float partial,boolean chassis){
        float yaw=e.interpolatedTurret(partial), pitch=type==Type.M2_60MM?e.brassElevation():e.interpolatedPitch(partial);
        float clock=(e.tickCount+partial)/20;
        float time=e.getCooldown()>0?Math.max(0,(e.reloadDuration()-e.getCooldown()+partial)/20):0;
        float roll=Mth.lerp(partial,e.oldWheel,e.wheel);
        for(Bone b:bones.values())b.clear();
        play("steam",clock%4);
        if(type.tank())play("drive",Mth.positiveModulo(roll*0.58f,.24f));
        if(type==Type.PAK36||type==Type.ZIS3){
            if(Math.abs(e.wheel-e.oldWheel)>.001f)play("roll",Mth.positiveModulo(roll*.191f,1.2f));
            else if(e.tickCount<32)play("deploy",clock);
        }
        if(type!=Type.T35)play(firing,time);
        if(type==Type.MAXIM_M1910 && time>=2)play("reload",time-2);
        if(type==Type.T35){
            play("fire_main",time);
            bones.get("main_yaw").pose[1]=-yaw;
            bones.get("main_pitch").pose[0]=-pitch;
            for(int i=0;i<4;i++){
                String name=MOUNTS[i];
                bones.get(name+"_yaw").pose[1]=-e.mountYaw(i,partial);
                bones.get(name+"_pitch").pose[0]=(i%2==1?1:-1)*e.mountPitch(i,partial);
                float elapsed=e.shotTime(i,partial);
                // The authored MG clip contains three shots. Each real shot triggers its first pulse.
                play("fire_"+name,i>=2 && elapsed>=.15f?0:elapsed);
            }
        }else{
            Bone turn=bones.getOrDefault("turret",bones.get("traverse"));
            turn.pose[1]=-yaw;
            if(type==Type.M2_60MM)play("aim",pitch>=60?(pitch-60)*.375f:3+(60-pitch)*.5f);
            bones.get("elevation").pose[0]=(type==Type.M2_60MM?60:0)-pitch;
            if(bones.containsKey("handwheel_l"))bones.get("handwheel_l").pose[0]=yaw*4;
            if(bones.containsKey("handwheel_r"))bones.get("handwheel_r").pose[0]=pitch*6;
        }
        root.draw(p,out,light,chassis);
    }
}
