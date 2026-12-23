package com.dsh.awr.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.PartEntity;

/** End sections of the chassis. Movement/pathfinding keep the central track footprint. */
public final class TankHull extends PartEntity<SiegeEngine> {
    private final int section;
    TankHull(SiegeEngine tank,int section){super(tank);this.section=section;}
    public static Entity body(Entity e){return e instanceof TankHull part?part.getParent():e;}
    void update(){
        SiegeEngine v=getParent();
        if(!v.getEngineType().tank()){
            setBoundingBox(new AABB(0,-4096,0,0,-4096,0));return;
        }
        boolean heavy=v.getEngineType()==SiegeEngine.Type.T35;
        double yaw=Math.toRadians(v.getYRot()),pitch=Math.toRadians(v.slopePitch(1));
        double sn=Math.sin(yaw),cs=Math.cos(yaw),halfWidth=heavy?1.69:1.37;
        double end=heavy?4.85:section>0?2.06:1.91;
        double slice=(end-halfWidth)/2;
        double along=Math.copySign(halfWidth+(Math.abs(section)-.5)*slice,section);
        double x=v.getX()-sn*along*Math.cos(pitch),z=v.getZ()+cs*along*Math.cos(pitch);
        double y=v.getY()+v.slopeLift(1)+along*Math.sin(pitch);
        double dx=Math.abs(cs)*halfWidth+Math.abs(sn)*slice*.5;
        double dz=Math.abs(sn)*halfWidth+Math.abs(cs)*slice*.5;
        double h=heavy?2.22:1.8;
        setPos(x,y,z);
        setBoundingBox(new AABB(x-dx,y,z-dz,x+dx,y+h,z+dz));
    }
    public boolean isPickable(){return getParent().getEngineType().tank()&&getParent().isAlive();}
    public boolean canBeCollidedWith(){return isPickable();}
    public boolean is(Entity e){return e==this||e==getParent();}
    public Entity getRootVehicle(){return getParent().getRootVehicle();}
    public boolean hurt(DamageSource source,float amount){
        return isPickable()&&!source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)&&getParent().hurt(source,amount);
    }
    public ProjectileDeflection deflection(Projectile p){return getParent().deflection(p);}
    public InteractionResult interact(Player player, InteractionHand hand){return getParent().interact(player,hand);}
    protected void defineSynchedData(SynchedEntityData.Builder b){}
    protected void readAdditionalSaveData(CompoundTag n){}
    protected void addAdditionalSaveData(CompoundTag n){}
    public boolean shouldBeSaved(){return false;}
}