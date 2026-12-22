package com.dsh.awr.entity;
import com.dsh.awr.AwrMod;
import com.dsh.awr.item.NpcGun;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

final class InfantryFire {
    private InfantryFire(){}
    static boolean fire(FactionUnit unit,LivingEntity target,NpcGun gun){
        if(!(unit.level() instanceof ServerLevel level)||unit.tickCount<unit.gunReady||
            unit.isPassenger()&&!Cavalry.bound(unit)||unit.onSiegeLadder()||!unit.canHarm(target))return false;
        var start=unit.getEyePosition().add(0,-.12,0);
        var aim=target.getBoundingBox().getCenter();
        double d=start.distanceTo(aim);
        if(d>unit.firingRange()+.5||gun.rocket&&d<6)return false;
        var r=gun.rocket?SiegeProjectile.Round.BAZOOKA:SiegeProjectile.Round.MOSIN;
        Vec3 lead=target.getDeltaMovement().multiply(1,0,1).scale(Math.min(6,d/r.speed));
        if(lead.lengthSqr()<2.25)aim=aim.add(lead);
        if(level.clip(new ClipContext(start,aim,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,unit)).getType()!=HitResult.Type.MISS)return false;
        for(var ally:level.getEntitiesOfClass(LivingEntity.class,new AABB(start,aim).inflate(.65),x->x!=unit&&x!=target&&!x.isSpectator()&&x.isAlive()))
            if(!unit.canHarm(ally)&&!com.dsh.awr.combat.Allies.friendly(unit,ally)&&ally.getBoundingBox().inflate(.22).clip(start,aim).isPresent())return false;
        Vec3 dir=aim.subtract(start).normalize();
        SiegeProjectile shot;
        if(gun.rocket){
            shot=new SiegeShot(level,unit,unit.getFaction(),SiegeShot.BAZOOKA);
        }else{
            var slug=new SiegeBolt(level,unit,new ItemStack(Items.IRON_NUGGET),unit.getMainHandItem());
            slug.asBullet();slug.setBaseDamage(10d/r.speed);shot=slug;
        }
        shot.setRound(r);shot.setPos(start);
        shot.shoot(dir.x,dir.y,dir.z,r.speed,gun.rocket?.42f:.24f);
        if(!level.addFreshEntity(shot))return false;
        unit.gunReady=unit.tickCount+gun.cycle();
        level.broadcastEntityEvent(unit,(byte)90);
        Vec3 shoulder=new Vec3(dir.z,0,-dir.x).normalize().scale((unit.getMainArm()==HumanoidArm.RIGHT?-1:1)*(gun.rocket?.36:.295));
        Vec3 flash=start.add(shoulder).add(0,gun.rocket?.06:.01,0).add(dir.scale(Math.min(gun.rocket?1.38:1.88,d*.65)));
        RoundEffects.send(level,ParticleTypes.FLAME,flash.x,flash.y,flash.z,5,.035,.035,.035,.018);
        RoundEffects.send(level,ParticleTypes.SMOKE,flash.x,flash.y,flash.z,gun.rocket?14:5,.07,.07,.07,.023);
        unit.playSound(gun.rocket?SoundEvents.FIREWORK_ROCKET_LAUNCH:AwrMod.MACHINE_GUN.get(),2.1f,gun.rocket?.63f:.76f);
        if(gun.rocket)unit.playSound(SoundEvents.GENERIC_EXPLODE.value(),1.15f,1.35f);
        return true;
    }
}

