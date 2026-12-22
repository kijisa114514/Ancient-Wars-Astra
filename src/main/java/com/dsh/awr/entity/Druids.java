package com.dsh.awr.entity;

import com.dsh.awr.combat.Allies;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import java.util.*;

@EventBusSubscriber(modid="awr")
public final class Druids extends SavedData {
    public static final String LEADER="AwrDruidLeader";
    private static final String SIT="AwrDruidSit",MODE="AwrDruidMode";
    public record Leader(UUID owner,BlockPos home,String world){}
    public record Link(UUID leader,String name){}
    public final Map<UUID,Leader> leaders=new LinkedHashMap<>();
    public final Map<UUID,Link> pets=new LinkedHashMap<>();
    public static Druids get(ServerLevel l){
        return l.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(Druids::new,Druids::load,null),"awr_druids");
    }
    public static String dimension(ServerLevel l){return l.dimension().location().toString();}
    public CompoundTag save(CompoundTag tag,HolderLookup.Provider p){
        var a=new ListTag();var b=new ListTag();
        leaders.forEach((id,v)->{
            var row=new CompoundTag();row.putUUID("Id",id);row.putUUID("Owner",v.owner());
            row.putLong("Home",v.home().asLong());row.putString("World",v.world());a.add(row);
        });
        pets.forEach((id,v)->{
            var row=new CompoundTag();row.putUUID("Id",id);row.putUUID("Leader",v.leader());
            row.putString("Name",v.name());b.add(row);
        });
        tag.put("Leaders",a);tag.put("Pets",b);return tag;
    }
    public static Druids load(CompoundTag tag,HolderLookup.Provider p){
        var d=new Druids();
        for(var t:tag.getList("Leaders",10)){
            var r=(CompoundTag)t;d.leaders.put(r.getUUID("Id"),new Leader(r.getUUID("Owner"),BlockPos.of(r.getLong("Home")),r.getString("World")));
        }
        for(var t:tag.getList("Pets",10)){
            var r=(CompoundTag)t;d.pets.put(r.getUUID("Id"),new Link(r.getUUID("Leader"),r.getString("Name")));
        }
        return d;
    }
    public int count(UUID leader){return (int)pets.values().stream().filter(v->v.leader().equals(leader)).count();}
    public static boolean eligible(Mob pet,UUID owner){
        if(!pet.isAlive()||pet.isBaby()||pet.isNoAi()||pet instanceof AbstractHorse||
            !(pet instanceof OwnableEntity tame)||!owner.equals(tame.getOwnerUUID())||
            pet instanceof TamableAnimal a&&!a.isTame())return false;
        var attr=pet.getAttribute(Attributes.ATTACK_DAMAGE);
        return attr!=null&&attr.getValue()>0||pet instanceof RangedAttackMob
            ||pet.goalSelector.getAvailableGoals().stream().anyMatch(g->g.getGoal() instanceof MeleeAttackGoal);
    }
    public static boolean busy(Mob m){
        return m.isPassenger()||m.isVehicle()||m.getPersistentData().hasUUID(Cavalry.RIDER)||m.getPersistentData().hasUUID(LEADER);
    }
    private static void command(Mob m,boolean reset){
        // Several modded tameables have an additional follow/stay mode.
        try{
            var tag=m.getPersistentData();
            var set=m.getClass().getMethod("setCommand",int.class);
            if(!reset&&m.getClass().getMethod("getCommand").invoke(m) instanceof Integer value){
                tag.putInt(MODE,value);set.invoke(m,0);
            }else if(reset&&tag.contains(MODE))set.invoke(m,tag.getInt(MODE));
        }catch(ReflectiveOperationException ignored){}
    }
    public boolean bind(FactionUnit leader,Mob m){
        var id=leader.getUUID();var key=leaders.get(id);
        if(key==null||!leader.isAlive()||!"druid".equals(leader.getRole())||!leader.colonyMember(key.owner(),key.home())
            ||m.level()!=leader.level()||count(id)>=5||pets.containsKey(m.getUUID())||!eligible(m,key.owner())||busy(m))return false;
        var tag=m.getPersistentData();
        if(m instanceof TamableAnimal t){
            boolean sitting=t.isOrderedToSit()||t.isInSittingPose();
            try{sitting|=Boolean.TRUE.equals(t.getClass().getMethod("isSitting").invoke(t));}catch(ReflectiveOperationException ignored){}
            tag.putBoolean(SIT,sitting);t.setOrderedToSit(false);t.setInSittingPose(false);
        }
        command(m,false);
        if(m.isLeashed())m.dropLeash(true,true);
        tag.putUUID(LEADER,id);pets.put(m.getUUID(),new Link(id,m.getName().getString()));setDirty();
        m.setTarget(null);m.getNavigation().stop();install(m);return true;
    }
    private static void restore(Mob m){
        var tag=m.getPersistentData();
        if(!tag.hasUUID(LEADER))return;
        tag.remove(LEADER);m.setTarget(null);m.getNavigation().stop();
        command(m,true);
        if(m instanceof TamableAnimal t)t.setOrderedToSit(tag.getBoolean(SIT));
        tag.remove(SIT);tag.remove(MODE);
        m.goalSelector.removeAllGoals(g->g instanceof Escort);
    }
    public void release(ServerLevel l,UUID pet){
        if(pets.remove(pet)==null)return;
        setDirty();
        for(var level:l.getServer().getAllLevels())if(level.getEntity(pet) instanceof Mob m)restore(m);
    }
    @SubscribeEvent public static void removed(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e){
        if(e.getEntity().getRemovalReason()==Entity.RemovalReason.DISCARDED&&e.getEntity() instanceof LivingEntity living)
            cleanup(living);
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void death(LivingDeathEvent e){cleanup(e.getEntity());}
    private static void cleanup(LivingEntity u){
        if(!(u.level() instanceof ServerLevel l))return;
        if(u.getPersistentData().hasUUID(LEADER))get(l).release(l,u.getUUID());
        if(u instanceof FactionUnit f&&"druid".equals(f.getRole())){
            var d=get(l);d.leaders.remove(f.getUUID());d.setDirty();
            for(var pair:List.copyOf(d.pets.entrySet()))if(pair.getValue().leader().equals(f.getUUID()))d.release(l,pair.getKey());
        }
    }
    @SubscribeEvent public static void mount(EntityMountEvent e){
        if(e.isMounting()&&e.getEntityBeingMounted().getPersistentData().hasUUID(LEADER))e.setCanceled(true);
    }
    private static FactionUnit leader(Mob pet){
        var tag=pet.getPersistentData();
        if(tag.hasUUID(LEADER)&&pet.level() instanceof ServerLevel l&&l.getEntity(tag.getUUID(LEADER)) instanceof FactionUnit u
            &&u.isAlive()&&u.lord()!=null&&u.lord().equals(Allies.lord(pet))&&"druid".equals(u.getRole()))return u;
        return null;
    }
    private static final class Escort extends Goal {
        final Mob pet;
        final Cavalry elephant;
        int nextStrike;
        Escort(Mob m){pet=m;elephant=Cavalry.kind(m)==Cavalry.Kind.ELEPHANT?new Cavalry():null;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        public boolean canUse(){return pet.getPersistentData().hasUUID(LEADER)&&(elephant!=null||pet.getTarget()==null)&&!pet.isInWater()&&!pet.isInLava();}
        public boolean canContinueToUse(){return canUse();}
        public boolean requiresUpdateEveryTick(){return elephant!=null;}
        public void tick(){
            var u=leader(pet);if(u==null){pet.getNavigation().stop();return;}
            if(elephant!=null){
                pet.getNavigation().stop();
                var enemy=pet.getTarget();
                boolean attack=valid(u,pet,enemy);
                LivingEntity dest=attack?enemy:u;
                double distance=pet.distanceTo(dest);
                double range=attack?(pet.getBbWidth()+dest.getBbWidth())*.5+1.15:pet.getBbWidth()+2;
                pet.getLookControl().setLookAt(dest,35,30);
                if(distance>range||!pet.hasLineOfSight(dest)){
                    elephant.steer(pet,dest.position(),1.12,pet.tickCount);
                }else if(attack&&pet.tickCount>=nextStrike){
                    pet.doHurtTarget(dest);nextStrike=pet.tickCount+24;
                }
                return;
            }
            double d=pet.distanceToSqr(u);
            double space=2+pet.getBbWidth();
            if(d>space*space){if(pet.tickCount%10==0||pet.getNavigation().isDone())pet.getNavigation().moveTo(u,1.2);}
            else pet.getNavigation().stop();
        }
    }
    private static void install(Mob m){
        if(m.goalSelector.getAvailableGoals().stream().noneMatch(g->g.getGoal() instanceof Escort))
            m.goalSelector.addGoal(-8,new Escort(m));
    }
    private static boolean valid(FactionUnit u,Mob pet,LivingEntity e){
        return e!=null&&u.canHarm(e)&&e.distanceToSqr(u)<=24*24&&pet.canAttack(e)&&!Allies.friendly(pet,e);
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Post event){
        if(!(event.getEntity() instanceof Mob pet)||!(pet instanceof OwnableEntity)||!(pet.level() instanceof ServerLevel l)||!pet.isAlive()
            ||!pet.getPersistentData().hasUUID(LEADER))return;
        if(pet.tickCount%10!=0&&pet.tickCount!=1)return;
        var d=get(l);var link=d.pets.get(pet.getUUID());
        if(link==null||!link.leader().equals(pet.getPersistentData().getUUID(LEADER))){restore(pet);return;}
        var key=d.leaders.get(link.leader());
        if(key==null||!key.owner().equals(Allies.lord(pet))){d.release(l,pet.getUUID());return;}
        install(pet);
        if(pet instanceof TamableAnimal t&&(t.isOrderedToSit()||t.isInSittingPose())){t.setOrderedToSit(false);t.setInSittingPose(false);}
        var u=leader(pet);
        if(u==null||pet.distanceToSqr(u)>28*28){pet.setTarget(null);return;}
        if(pet.tickCount%200==0&&pet.distanceToSqr(u)<=16*16){
            pet.addEffect(new MobEffectInstance(MobEffects.REGENERATION,100,0),u);
            l.sendParticles(ParticleTypes.HAPPY_VILLAGER,pet.getX(),pet.getY()+pet.getBbHeight(),pet.getZ(),7,.4,.3,.4,.04);
        }
        if(valid(u,pet,pet.getTarget()))return;
        LivingEntity best=null;double range=24*24;
        for(var enemy:l.getEntitiesOfClass(LivingEntity.class,u.getBoundingBox().inflate(24))){
            double dist=pet.distanceToSqr(enemy);
            if(dist<range&&valid(u,pet,enemy)&&pet.hasLineOfSight(enemy)){best=enemy;range=dist;}
        }
        if(pet.getTarget()!=best)pet.setTarget(best);
    }
}