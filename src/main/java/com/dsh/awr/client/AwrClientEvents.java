package com.dsh.awr.client;

import com.dsh.awr.AwrMod;
import com.dsh.awr.core.client.KingdomCoreScreen;
import com.dsh.awr.registry.AwrBlocks;
import com.dsh.awr.registry.AwrMenus;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端：把菜单和界面接起来（1.20.1 Forge 没有 RegisterMenuScreensEvent，得在 FMLClientSetupEvent 里注册）。
 *
 * <p>另外给 {@code awr:kingdom_core} 设 cutout 渲染层：该方块的贴图
 * {@code kingdom_core_banner.png} 只用了左上 5×3 一块，其余像素 alpha=0（旗面缺口靠透明抠出来）。
 * 1.20.1 里实体模型方块默认走 {@code solid} 层，alpha 被忽略，那些像素会按 RGB(0,0,0) 画成黑块。</p>
 *
 * <p>用 {@code ItemBlockRenderTypes.setRenderLayer} 而不是覆写 {@code getRenderShape()}：
 * 后者只决定「用模型还是隐形/流体形状」，管不到材质层。</p>
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AwrMod.MODID, value = Dist.CLIENT, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
public final class AwrClientEvents {

    @SubscribeEvent
    public static void registerFoundry(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event){
        event.registerBlockEntityRenderer(com.dsh.awr.registry.AwrBlockEntities.WORKSITE.get(),ctx->new AssemblyRenderer());
    }
    @SubscribeEvent
    public static void onClientSetup(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        {
            event.register(AwrMenus.KINGDOM_CORE.get(), KingdomCoreScreen::new);
            event.register(AwrMenus.BUILD.get(), BuildScreen::new);
            event.<com.dsh.awr.worksite.AwrWorksiteMenu,net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<com.dsh.awr.worksite.AwrWorksiteMenu>>register(AwrMenus.WORKSITE.get(), (m,i,t)->m.forge?new FoundryScreen(m,i,t):new AwrWorksiteScreen(m,i,t));
            net.minecraft.client.renderer.entity.EntityRenderers.register(
                    com.dsh.awr.entity.AwrEntities.WORKER.get(), com.dsh.awr.client.AwrWorkerRenderer::new);

            // 旗帜贴图含 alpha=0 像素，必须 cutout；否则透明处会渲染成黑色实心块。
            

            event.register(AwrMenus.WAREHOUSE_STORAGE.get(),
                    com.dsh.awr.client.WarehouseStorageScreen::new);
            event.register(AwrMenus.WAREHOUSE_PANEL.get(),
                    com.dsh.awr.client.WarehousePanelScreen::new);
            net.minecraft.client.renderer.entity.EntityRenderers.register(
                    com.dsh.awr.entity.AwrEntities.COURIER.get(),
                    com.dsh.awr.client.AwrCourierRenderer::new);

            AwrMod.LOGGER.info("[AWR-CLIENT] 王国核心界面已注册，kingdom_core 渲染层 cutout，仓库界面已注册");
        }
    }

    private AwrClientEvents() {
    }
}
