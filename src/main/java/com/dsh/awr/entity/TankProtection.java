package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.minecraft.tags.DamageTypeTags;

@EventBusSubscriber(modid=AwrMod.MODID)
public final class TankProtection {
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void stopBlastImpulse(net.neoforged.neoforge.event.level.ExplosionKnockbackEvent event){
        if(event.getAffectedEntity() instanceof CrewedVehicle)event.setKnockbackVelocity(net.minecraft.world.phys.Vec3.ZERO);
    }
    // Remove riders before the blast iterates victims, including a blast that ejects the crew.
    @SubscribeEvent public static void shield(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event){
        event.getAffectedEntities().removeIf(SiegeEngine::insideTank);
    }
    @SubscribeEvent public static void protect(LivingIncomingDamageEvent event) {
        if (!SiegeEngine.insideTank(event.getEntity()))return;
        var src=event.getSource();
        if (!src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) &&
                (src.is(DamageTypeTags.IS_EXPLOSION) || src.is(DamageTypeTags.IS_PROJECTILE) || src.getEntity()!=null))
            event.setCanceled(true);
    }
}

