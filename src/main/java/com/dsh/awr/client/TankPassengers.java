package com.dsh.awr.client;

import com.dsh.awr.AwrMod;
import com.dsh.awr.entity.SiegeEngine;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

@EventBusSubscriber(modid=AwrMod.MODID,value=Dist.CLIENT)
public final class TankPassengers {
    @SubscribeEvent public static void hide(RenderLivingEvent.Pre<?,?> event) {
        if(SiegeEngine.insideTank(event.getEntity()))event.setCanceled(true);
    }
}
