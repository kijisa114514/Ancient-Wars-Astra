package com.dsh.awr.core;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/**
 * 王国核心的 3×3 保护：除核心自己那一格，周围 8 格禁止放置方块。
 *
 * <p>模型是一个方块实体画满 3×3（坐标 −16…+32），如果玩家在周围 8 格上再放方块，
 * 就会和模型穿模。这里在放置事件里拦一道，给出提示。</p>
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AwrMod.MODID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.GAME)
public final class KingdomCoreProtection {

    private static boolean denied(net.minecraft.world.entity.player.Player player,BlockPos pos){
        return player.level() instanceof net.minecraft.server.level.ServerLevel sl && !player.hasPermissions(2)
                && com.dsh.awr.territory.TerritoryManager.get(sl).claimContaining(pos)
                    .filter(c->!player.getUUID().equals(c.owner())).isPresent();
    }
    @SubscribeEvent public static void onBreak(BlockEvent.BreakEvent e){
        if(denied(e.getPlayer(),e.getPos()))e.setCanceled(true);
    }
    @SubscribeEvent public static void onUse(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e){
        if(denied(e.getEntity(),e.getPos()) && e.getLevel().getBlockEntity(e.getPos())!=null)e.setCanceled(true);
    }

    private KingdomCoreProtection() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        Level level = event.getEntity() == null ? null : event.getEntity().level();
        BlockPos pos = event.getPos();
        if (level == null || level.isClientSide()) {
            return;
        }
        if(event.getEntity() instanceof ServerPlayer placer && denied(placer,pos)){event.setCanceled(true);return;}
        if (KingdomCoreBlock.isCoreCell(level, pos)) {
            return;
        }
        if (!KingdomCoreBlock.isLockedCell(level, pos)) {
            return;
        }
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("gui.awr.core.locked"), true);
        }
    }
}
