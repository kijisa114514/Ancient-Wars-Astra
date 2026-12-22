package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

/**
 * 原版 {@code TownMap.shouldPreventSpawnAtPos} / 结构的
 * {@code preventNaturalHostileSpawns} 的 1.21 等价：在已登记的受保护 BB 内拒绝自然敌对刷怪。
 */
@EventBusSubscriber(modid = AwrMod.MODID)
public final class WorldgenProtection {
    private WorldgenProtection() {
    }

    @SubscribeEvent
    public static void onPositionCheck(MobSpawnEvent.PositionCheck event) {
        Mob mob = event.getEntity();
        if (!(mob instanceof Monster)) {
            return;
        }
        ServerLevel level = event.getLevel().getLevel();
        BlockPos pos = BlockPos.containing(event.getX(), event.getY(), event.getZ());
        if (WorldgenData.get(level).isProtected(pos)) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }
}
