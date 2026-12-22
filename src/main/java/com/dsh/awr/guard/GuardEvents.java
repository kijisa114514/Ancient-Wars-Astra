package com.dsh.awr.guard;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

@EventBusSubscriber(modid="awr")
public final class GuardEvents {
    @SubscribeEvent public static void tick(PlayerTickEvent.Post e){
        if(e.getEntity() instanceof ServerPlayer p){
            var s=GuardBook.squad(p);
            if(s!=null)s.tick(p);
        }
    }
    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e){
        if(e.getEntity() instanceof ServerPlayer p){
            var s=GuardBook.squad(p);if(s!=null)for(var m:s.group)m.remove();
        }
    }
    @SubscribeEvent public static void protect(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e){
        if(e.getSource().getEntity() instanceof Guard g&&g.member!=null&&!g.canHarm(e.getEntity()))e.setCanceled(true);
    }
    @SubscribeEvent public static void damage(LivingDamageEvent.Post e){
        if(e.getNewDamage()<=0)return;
        var from=e.getSource().getEntity();
        var to=e.getEntity();
        if(to instanceof Guard g && g.member!=null)g.member.rest=0;
        if(from instanceof Guard g && g.member!=null)g.member.rest=0;
        if(from instanceof ServerPlayer p)signal(p,to,false);
        if(to instanceof ServerPlayer p && from instanceof LivingEntity attacker)signal(p,attacker,true);
    }
    private static void signal(ServerPlayer p,LivingEntity target,boolean defensive){
        var s=GuardBook.squad(p);
        if(s!=null)for(var m:s.group)if(m.present()&&(m.mode==1||defensive&&m.mode==2))m.live.order(target);
    }
}
