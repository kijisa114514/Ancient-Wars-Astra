package com.dsh.awr.entity;

import net.minecraft.core.particles.*;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid="awr")
public final class AirBomb {
    private AirBomb(){}
    static void arm(PrimedTnt bomb){
        bomb.getPersistentData().putBoolean("AwrAirBomb",true);
        bomb.setFuse(1200);
    }
    @SubscribeEvent public static void before(EntityTickEvent.Pre ev){
        if(ev.getEntity() instanceof PrimedTnt bomb&&bomb.getPersistentData().getBoolean("AwrAirBomb")&&bomb.getFuse()<100)
            bomb.setFuse(1200);
    }
    private static void broadcast(ServerLevel l,PrimedTnt bomb,ParticleOptions type,int count,float spread,float speed){
        var packet=new ClientboundLevelParticlesPacket(type,true,bomb.getX(),bomb.getY()+.25,bomb.getZ(),spread,spread,spread,speed,count);
        for(var viewer:l.players())viewer.connection.send(packet);
    }
    @SubscribeEvent public static void after(EntityTickEvent.Post ev){
        if(!(ev.getEntity() instanceof PrimedTnt b)||!(b.level() instanceof ServerLevel l)
            ||b.isRemoved()||!b.getPersistentData().getBoolean("AwrAirBomb"))return;
        if(!b.onGround()){
            broadcast(l,b,ParticleTypes.CAMPFIRE_COSY_SMOKE,2,.08f,.006f);
            broadcast(l,b,ParticleTypes.FLAME,3,.08f,.01f);
            return;
        }
        broadcast(l,b,ParticleTypes.EXPLOSION_EMITTER,1,0,0);
        broadcast(l,b,ParticleTypes.LARGE_SMOKE,65,1.35f,.19f);
        broadcast(l,b,ParticleTypes.FLAME,44,1.1f,.23f);
        b.discard();
        l.explode(b,b.getX(),b.getY()+.0625,b.getZ(),4f,Level.ExplosionInteraction.NONE);
    }
}