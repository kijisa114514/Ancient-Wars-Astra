package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 原版 {@code WorldStructureGenerator.sprinkleSnow} 的 1.21 实现。
 *
 * <p>1.12 用 {@code canSnowAtBody(pos, true)}；1.21 的 {@code Biome.shouldSnow} 会额外检查
 * 光照，而世界生成阶段光照尚未更新。这里用 {@code coldEnoughToSnow} + 雪层可存活来等价，
 * 避免白天生成时雪被光照条件全部拒绝。</p>
 */
public final class Snow {
    private Snow() {
    }

    public static boolean coldAt(ServerLevel level, BlockPos pos) {
        return level.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    /** @return 放置的雪层数量。 */
    public static int sprinkle(ServerLevel level, StructureBB bb, int border) {
        int minX = bb.min.getX() - border;
        int maxX = bb.max.getX() + border;
        int minZ = bb.min.getZ() - border;
        int maxZ = bb.max.getZ() + border;
        int maxY = bb.max.getY();
        int placed = 0;
        BlockState snow = Blocks.SNOW.defaultBlockState();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (y <= level.getMinBuildHeight() || y >= level.getMaxBuildHeight() - 1 || y > maxY) {
                    continue;
                }
                BlockPos pos = new BlockPos(x, y, z);
                BlockPos above = pos.above();
                BlockState ground = level.getBlockState(pos);
                if (ground.isAir() || !ground.isFaceSturdy(level, pos, Direction.UP)) {
                    continue;
                }
                BlockState current = level.getBlockState(above);
                if (!current.isAir() && !current.is(Blocks.SNOW)) {
                    continue;
                }
                if (!level.getBiome(above).value().coldEnoughToSnow(above)) {
                    continue;
                }
                if (!snow.canSurvive(level, above)) {
                    continue;
                }
                level.setBlock(above, snow, StructureWriter.WRITE_FLAGS);
                placed++;
            }
        }
        return placed;
    }
}
