package com.dsh.awr.combat;

import com.dsh.awr.entity.*;
import com.dsh.awr.guard.Guard;
import com.dsh.awr.territory.TerritoryManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import java.util.UUID;

@EventBusSubscriber(modid="awr")
public final class Allies {
    private Allies(){}
    private static final String SHOT="AwrFireSide", OWNER="AwrLord";
    public static void mark(Entity unit,UUID id){if(id!=null)unit.getPersistentData().putUUID(OWNER,id);}
    public static UUID lord(Entity unit){
        if(unit instanceof Player p)return p.getUUID();
        if(unit instanceof Guard g)return g.lord();
        if(unit instanceof AwrWorkerEntity w)return w.ownerId().orElse(null);
        if(unit instanceof FactionUnit u)return u.lord();
        if(unit instanceof OwnableEntity tame)return tame.getOwnerUUID();
        if(unit instanceof AwrCourierEntity c&&c.warehouse()!=null&&unit.level() instanceof ServerLevel l)
            return TerritoryManager.get(l).claimContaining(c.warehouse()).map(claim->claim.owner()).orElse(null);
        if(unit instanceof SiegeEngine&&unit.getPersistentData().hasUUID(OWNER))return unit.getPersistentData().getUUID(OWNER);
        return null;
    }
    private static String side(Entity e,int depth){
        if(e==null||depth>4)return "";
        if(e instanceof Player||e instanceof AwrWorkerEntity||e instanceof AwrCourierEntity)return "player";
        if(e instanceof FactionUnit f)return FactionRelations.normalize(f.getFaction());
        if(e instanceof SiegeEngine v)return FactionRelations.normalize(v.getFaction());
        if(e instanceof OwnableEntity pet&&pet.getOwnerUUID()!=null)return "player";
        if(e instanceof LivingEntity&&e.getFirstPassenger() instanceof FactionUnit rider)return side(rider,depth+1);
        if(e instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse&&horse.isTamed())return "player";
        if(e instanceof TraceableEntity trace){
            var owner=trace.getOwner();
            if(owner!=null&&owner!=e)return side(owner,depth+1);
        }
        if(e instanceof PrimedTnt t&&t.getOwner()!=null)return side(t.getOwner(),depth+1);
        if(e instanceof AreaEffectCloud c&&c.getOwner()!=null)return side(c.getOwner(),depth+1);
        if(e instanceof Projectile||e instanceof AreaEffectCloud||e instanceof PrimedTnt)return e.getPersistentData().getString(SHOT);
        return "";
    }
    public static boolean friendlySide(String faction,Entity victim){
        if(faction==null||faction.isBlank()||!(victim instanceof LivingEntity))return false;
        String b=side(victim,0);
        return !b.isEmpty()&&!FactionRelations.isHostile(faction,b);
    }
    public static boolean friendly(Entity from,Entity victim){
        if(from==null||from==victim||!(victim instanceof LivingEntity))return false;
        // Direct player versus player combat remains governed by the server.
        if(victim instanceof Player&&(from instanceof Player||from instanceof Projectile p&&p.getOwner() instanceof Player
                ||from instanceof PrimedTnt t&&t.getOwner() instanceof Player||from instanceof AreaEffectCloud c&&c.getOwner() instanceof Player))return false;
        return friendlySide(side(from,0),victim);
    }
    private static boolean deliberate(Player p,Entity victim){
        return p.isShiftKeyDown()&&!p.isSpectator()&&p.getUUID().equals(lord(victim));
    }
    public static boolean blocked(DamageSource source,Entity victim){
        var attacker=source.getEntity();var direct=source.getDirectEntity();
        if(attacker instanceof Player p&&direct==p&&source.is(DamageTypes.PLAYER_ATTACK)&&deliberate(p,victim))return false;
        if(attacker!=null)return friendly(attacker,victim);
        return friendly(direct,victim);
    }
    public static boolean skip(Projectile projectile,Entity victim){
        victim=com.dsh.awr.entity.TankHull.body(victim);
        if(!(victim instanceof LivingEntity)||projectile instanceof FishingHook)return false;
        if(projectile instanceof ThrownPotion potion){
            var contents=potion.getItem().getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                net.minecraft.world.item.alchemy.PotionContents.EMPTY);
            for(var effect:contents.getAllEffects())
                if(effect.getEffect().value().getCategory()==MobEffectCategory.HARMFUL)return friendly(projectile,victim);
            return false;
        }
        return friendly(projectile,victim);
    }
    @SubscribeEvent public static void launch(EntityJoinLevelEvent e){
        var shot=e.getEntity();
        if(e.getLevel().isClientSide()||!(shot instanceof Projectile||shot instanceof AreaEffectCloud||shot instanceof PrimedTnt))return;
        String faction=side(shot,0);
        if(!faction.isBlank())shot.getPersistentData().putString(SHOT,faction);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void swing(AttackEntityEvent e){
        if(!e.getEntity().level().isClientSide&&friendly(e.getEntity(),e.getTarget())&&!deliberate(e.getEntity(),e.getTarget()))e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void damage(LivingIncomingDamageEvent e){
        if(blocked(e.getSource(),e.getEntity()))e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void impact(ProjectileImpactEvent e){
        if(e.getRayTraceResult() instanceof EntityHitResult hit&&skip(e.getProjectile(),hit.getEntity()))e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void explosion(ExplosionEvent.Detonate e){
        var x=e.getExplosion();
        if(x.getDirectSourceEntity() instanceof net.minecraft.world.entity.item.PrimedTnt bomb&&bomb.getPersistentData().getBoolean("AwrAirBomb"))e.getAffectedBlocks().clear();
        Entity actor=x.getIndirectSourceEntity();
        Entity source=actor!=null?actor:x.getDirectSourceEntity();
        if(source!=null)e.getAffectedEntities().removeIf(v->friendly(source,v));
    }
    @SubscribeEvent public static void target(LivingChangeTargetEvent e){
        if(friendly(e.getEntity(),e.getNewAboutToBeSetTarget()))e.setCanceled(true);
    }

    // Some mount attacks apply knockback, fire or debuffs separately, without a damage source.
    private static final ThreadLocal<Entity> ACTIVE=new ThreadLocal<>();
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void begin(EntityTickEvent.Pre e){
        Entity a=e.getEntity();
        if(a.level().isClientSide)return;
        if(ACTIVE.get()!=null)ACTIVE.remove();
        if(a instanceof OwnableEntity||a instanceof Projectile||a instanceof AreaEffectCloud||a instanceof FactionUnit||a instanceof SiegeEngine)ACTIVE.set(a);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void end(EntityTickEvent.Post e){
        if(!e.getEntity().level().isClientSide&&ACTIVE.get()==e.getEntity())ACTIVE.remove();
    }
    public static boolean incidental(Entity victim){
        var actor=ACTIVE.get();
        return actor!=null&&actor.level()==victim.level()&&friendly(actor,victim);
    }
    @SubscribeEvent public static void knockback(LivingKnockBackEvent e){
        if(incidental(e.getEntity()))e.setCanceled(true);
    }
    @SubscribeEvent public static void effect(MobEffectEvent.Applicable e){
        if(e.getEffectInstance().getEffect().value().getCategory()!=MobEffectCategory.HARMFUL)return;
        var from=e.getEffectSource();
        if(from!=null?friendly(from,e.getEntity()):incidental(e.getEntity()))
            e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }
}
