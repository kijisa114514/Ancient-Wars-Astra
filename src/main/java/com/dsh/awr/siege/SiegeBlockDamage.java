package com.dsh.awr.siege;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AW2X 4.0 {@code siege/SiegeBlockDamage} 的 1:1 移植。
 *
 * <p>AW2 的攻城弹一发就 {@code destroyBlock} 一整坑软方块，连泥土/沙子都吃。
 * 这里改成“伤害记账式渐进破坏”：每击累加 0.5，达到方块硬度才真正破坏；
 * 未达到时显示挖掘裂纹；自然地形永不破坏。</p>
 */
public final class SiegeBlockDamage {
    private static final Map<ResourceKey<Level>, Map<BlockPos, Float>> LEDGER = new ConcurrentHashMap<>();
    public static final double DEFAULT_PER_HIT = 0.5D;
    public static final double DEFAULT_MAX_HARDNESS = 4.0D;

    private SiegeBlockDamage() {
    }

    /** 自然地形：攻城火力不得重塑战场。 */
    public static boolean isNatural(BlockState state) {
        if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)) {
            return true;
        }
        return state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY)
                || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SNOW)
                || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL)
                || state.is(Blocks.SUSPICIOUS_SAND) || state.is(Blocks.SUSPICIOUS_GRAVEL);
    }

    public static void breakSoftBlocks(ServerLevel level, BlockPos center, int radius,
                                       double perHit, double maxHardness, boolean protectNatural,
                                       int sourceId) {
        Map<BlockPos, Float> ledger = LEDGER.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        if (ledger.size() > 8192) {
            ledger.clear();
        }
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            BlockPos target = pos.immutable();
            BlockState state = level.getBlockState(target);
            if (state.isAir()) continue;
            if (protectNatural && isNatural(state)) continue;
            float hardness = state.getDestroySpeed(level, target);
            if (hardness < 0.0F || hardness > maxHardness) continue;

            float need = Math.max(0.1F, hardness);
            float acc = ledger.getOrDefault(target, 0.0F) + (float) perHit;
            if (acc >= need) {
                ledger.remove(target);
                level.destroyBlock(target, false);
            } else {
                ledger.put(target, acc);
                level.destroyBlockProgress(sourceId ^ target.hashCode(), target,
                        Math.min(9, (int) (acc / need * 10.0F)));
            }
        }
    }
}
