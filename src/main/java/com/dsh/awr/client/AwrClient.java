package com.dsh.awr.client;

import com.dsh.awr.AwrMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = AwrMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AwrClient {
    @SubscribeEvent public static void keys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event){event.register(GuardScreen.KEY);event.register(FlagScreen.GROUP);event.register(FlagScreen.MODE);event.register(RadioScreen.MODE);event.register(RadioScreen.MARK);}
    private AwrClient() {
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(AwrMod.GUARD.get(),FactionUnitRenderer.GuardRenderer::new);
        event.registerEntityRenderer(AwrMod.FACTION_UNIT.get(), FactionUnitRenderer::new);
        event.registerEntityRenderer(AwrMod.SIEGE_SHOT.get(), SiegeProjectileRenderer::new);
        event.registerEntityRenderer(AwrMod.SIEGE_BOLT.get(), SiegeProjectileRenderer::new);
        event.registerEntityRenderer(AwrMod.KESTREL.get(), KestrelRenderer::new);
        event.registerEntityRenderer(AwrMod.SIEGE_ENGINE.get(), SiegeEngineRenderer::new);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(com.dsh.awr.registry.AwrMenus.GUARDS.get(),GuardScreen::new);
        event.register(AwrMod.SIEGE_ENGINE_MENU.get(), SiegeEngineScreen::new);
    }
}

