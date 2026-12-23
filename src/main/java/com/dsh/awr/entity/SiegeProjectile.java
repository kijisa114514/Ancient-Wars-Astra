package com.dsh.awr.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import java.util.Locale;

public abstract class SiegeProjectile extends Arrow {
    public enum Shape {
        BOLT, BULLET, ROCKET, IRON, GRAPE, CANISTER, STONE, PEBBLE;
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }
    // Projectile appearance is independent of the ammo mode used to resolve impact.
    public enum Round {
        LEGACY(.25f,0,1), PAK36(.056875f,3.55f,1.35f), ZIS3(.095625f,3.25f,1.65f),
        MAXIM(.021875f,3.45f,1), FLAK50(.085f,3.7f,.85f), FLAK88(.103125f,3.85f,1.85f),
        MORTAR(.046f,0,1.4f), T35_MAIN(.155f,3.15f,1.75f), T35_GUN(.086875f,3.4f,1.12f),
        T35_MG(.02625f,3.45f,1), ONTOS(.12f,2.95f,1.05f), MOSIN(.023f,4f,1), BAZOOKA(.095f,2.1f,1);
        public final float size,speed,damage;
        Round(float size,float speed,float damage){this.size=size;this.speed=speed;this.damage=damage;}
    }
    private static final Round[] ROUNDS=Round.values();
    private static final EntityDataAccessor<Integer> ROUND=SynchedEntityData.defineId(SiegeProjectile.class,EntityDataSerializers.INT);
    public Round round(){int i=entityData.get(ROUND);return i>=0&&i<ROUNDS.length?ROUNDS[i]:Round.LEGACY;}
    public void setRound(Round r){
        entityData.set(ROUND,r.ordinal());
        if(r!=Round.LEGACY)setNoGravity(r!=Round.MORTAR);
    }
    public boolean tracer(){return round()!=Round.LEGACY && round()!=Round.MORTAR;}
    private int groundTicks;
    public boolean sticks(){return shape()==Shape.BOLT || shape()==Shape.ROCKET;}
    @Override protected void onHitBlock(net.minecraft.world.phys.BlockHitResult hit){
        if(sticks())super.onHitBlock(hit);
        else discard();
    }
    @Override protected boolean canHitEntity(net.minecraft.world.entity.Entity e){
        e=TankHull.body(e);
        if(SiegeEngine.insideTank(e)||com.dsh.awr.combat.Allies.skip(this,e))return false;
        var owner=getOwner();
        if(owner!=null && (e==owner || e.isPassengerOfSameVehicle(owner)))return false;
        if((round()==Round.MOSIN||round()==Round.BAZOOKA)&&owner instanceof FactionUnit gunner && e instanceof net.minecraft.world.entity.LivingEntity&&!gunner.canHarm(e))return false;
        if(owner instanceof FactionUnit npc && SiegeShot.isFriendly(npc.getFaction(),e))return false;
        if(owner instanceof net.minecraft.world.entity.player.Player && e instanceof FactionUnit npc &&
             "player".equalsIgnoreCase(npc.getFaction()))return false;
        return super.canHitEntity(e);
    }
    private static final EntityDataAccessor<String> SHAPE =
            SynchedEntityData.defineId(SiegeProjectile.class, EntityDataSerializers.STRING);

    protected SiegeProjectile(EntityType<? extends SiegeProjectile> type, Level level) {
        super(type,level);
        pickup=Pickup.DISALLOWED;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ROUND,0);
        b.define(SHAPE, Shape.BOLT.name());
    }
    public Shape shape() { return Shape.valueOf(entityData.get(SHAPE)); }
    protected void shape(Shape value) { entityData.set(SHAPE,value.name()); }
    public boolean embedded() { return inGround; }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("AwrRound",round().name());
        tag.putInt("AwrGround",groundTicks);
        tag.putString("AwrShape",shape().name());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        groundTicks=Math.max(0,tag.getInt("AwrGround"));
        for(Round candidate:ROUNDS)if(candidate.name().equals(tag.getString("AwrRound")))setRound(candidate);
        for (Shape candidate : Shape.values()) {
            if (candidate.name().equals(tag.getString("AwrShape")) &&
                (this instanceof SiegeBolt)==(candidate==Shape.BULLET || candidate==Shape.BOLT || candidate==Shape.ROCKET)) {
                shape(candidate);
                break;
            }
        }
    }

    @Override public void tick() {
        if((inGround&&!sticks()) || (tracer() && tickCount>=40)){discard();return;}
        super.tick();
        if(!level().isClientSide&&!isRemoved()&&inGround&&(!sticks()||++groundTicks>=100))discard();
    }
}
