package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid=AwrMod.MODID)
public final class RoundEffects {
    private RoundEffects(){}
    static void send(ServerLevel level,ParticleOptions fx,double x,double y,double z,int count,
                     double dx,double dy,double dz,double speed){
        for(var player:level.players()){
            if(player.distanceToSqr(x,y,z)<=512d*512)
                level.sendParticles(player,fx,true,x,y,z,count,dx,dy,dz,speed);
        }
    }
    private static boolean tracked(Projectile p){
        return p instanceof SiegeProjectile || (p instanceof AbstractArrow && p.getOwner() instanceof FactionUnit);
    }
    private static void trail(ServerLevel level,Projectile p,Vec3 from,Vec3 end){
        double length=from.distanceTo(end);
        if(length<.04 || length>8)return;
        var shape=p instanceof SiegeProjectile r?r.shape():SiegeProjectile.Shape.BOLT;
        ParticleOptions fx=p.isInWater()?ParticleTypes.BUBBLE:switch(shape){
            case BULLET -> ParticleTypes.ELECTRIC_SPARK;
            case BOLT -> ParticleTypes.CRIT;
            case STONE,PEBBLE -> ParticleTypes.POOF;
            case ROCKET -> ParticleTypes.SMALL_FLAME;
            default -> ParticleTypes.SMOKE;
        };
        int steps=Math.min(3,(int)Math.ceil(length/1.25));
        for(int i=0;i<steps;i++){
            Vec3 pos=from.lerp(end,(i+.5)/steps);
            send(level,fx,pos.x,pos.y,pos.z,1,.012,.012,.012,.004);
        }
        if(!p.isInWater() && (shape==SiegeProjectile.Shape.ROCKET || p instanceof SiegeShot && fx==ParticleTypes.SMOKE))
            send(level,shape==SiegeProjectile.Shape.ROCKET?ParticleTypes.SMOKE:ParticleTypes.FLAME,end.x,end.y,end.z,1,0,0,0,0);
    }
    @SubscribeEvent public static void flight(EntityTickEvent.Post event){
        if(!(event.getEntity() instanceof Projectile p) || !(p.level() instanceof ServerLevel s)
                || p.isRemoved() || !tracked(p) || p.getDeltaMovement().lengthSqr()<.001)return;
        if(p instanceof SiegeProjectile r && r.embedded())return;
        trail(s,p,new Vec3(p.xo,p.yo,p.zo),p.position());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void impact(ProjectileImpactEvent event){
        Projectile p=event.getProjectile();
        var hit=event.getRayTraceResult();
        if(!(p.level() instanceof ServerLevel s) || hit.getType()==HitResult.Type.MISS)return;
        boolean tank=hit instanceof EntityHitResult h && TankHull.body(h.getEntity()) instanceof SiegeEngine v && v.getEngineType().tank();
        if(!tracked(p) && !tank)return;
        Vec3 pos=hit.getLocation();
        if(hit instanceof EntityHitResult entityHit){
            // EntityHitResult can contain the victim's feet. Trace back to the entry face
            // for effects only, keeping damage and explosion centres unchanged.
            var victim=entityHit.getEntity();
            Vec3 direction=p.getDeltaMovement().normalize();
            Vec3 from=p.position().subtract(direction.scale(6));
            Vec3 to=p.position().add(p.getDeltaMovement()).add(direction.scale(.5));
            pos=victim.getBoundingBox().inflate(.06).clip(from,to).orElse(p.position());
            if(tank && victim instanceof SiegeEngine engine){
                boolean heavy=engine.getEngineType()==SiegeEngine.Type.T35;
                double width=heavy?1.72:1.39,length=heavy?4.5:1.97;
                float yaw=engine.getYRot()*net.minecraft.util.Mth.DEG_TO_RAD;
                float pitch=engine.slopePitch(1)*net.minecraft.util.Mth.DEG_TO_RAD;
                float roll=engine.slopeRoll(1)*net.minecraft.util.Mth.DEG_TO_RAD;
                Vec3 centre=engine.position().add(0,engine.slopeLift(1),0);
                var hull=new AABB(-width,0,-length,width,heavy?1.72:1.48,length).inflate(.08);
                Vec3 a=from.subtract(centre).yRot(yaw).xRot(-pitch).zRot(roll);
                Vec3 b=to.subtract(centre).yRot(yaw).xRot(-pitch).zRot(roll);
                pos=hull.clip(a,b).map(q->q.zRot(-roll).xRot(pitch).yRot(-yaw).add(centre)).orElse(pos);
            }
        }
        if(tracked(p) && pos.subtract(p.position()).dot(p.getDeltaMovement())>0)trail(s,p,p.position(),pos);
        if(hit instanceof BlockHitResult block){
            var state=s.getBlockState(block.getBlockPos());
            Vec3 surface=pos.add(Vec3.atLowerCornerOf(block.getDirection().getNormal()).scale(.045));
            send(s,new BlockParticleOption(ParticleTypes.BLOCK,state),surface.x,surface.y,surface.z,8,.09,.09,.09,.065);
            send(s,ParticleTypes.POOF,surface.x,surface.y,surface.z,3,.1,.1,.1,.025);
        }else{
            send(s,tank?ParticleTypes.ELECTRIC_SPARK:ParticleTypes.CRIT,pos.x,pos.y,pos.z,tank?10:7,.12,.12,.12,.11);
            send(s,ParticleTypes.POOF,pos.x,pos.y,pos.z,3,.1,.1,.1,.04);
        }
        if(p instanceof SiegeShot shot){
            boolean rock=shot.shape()==SiegeProjectile.Shape.STONE||shot.shape()==SiegeProjectile.Shape.PEBBLE;
            send(s,rock?ParticleTypes.CAMPFIRE_COSY_SMOKE:ParticleTypes.EXPLOSION,pos.x,pos.y,pos.z,rock?3:1,.08,.09,.08,.035);
            if(rock)send(s,new BlockParticleOption(ParticleTypes.BLOCK,Blocks.ANDESITE.defaultBlockState()),
                    pos.x,pos.y,pos.z,10,.12,.12,.12,.09);
        }
    }
}

