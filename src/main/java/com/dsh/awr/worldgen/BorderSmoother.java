package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * 原版 {@code SmoothingMatrixBuilder / SmoothingMatrix} 的 1.21 等价实现。
 *
 * <p>保留原版的数学：宽度 {@code min(边长/8, 20)}，高度按二次曲线
 * {@code yDiff * ratio²} 过渡；陡坡用 0→W 单段，缓坡用 0→W/2→W 两段。
 * 同时补上 1.12 的三项地形行为：</p>
 *
 * <ul>
 *   <li>外边界水位 {@code getWaterLevel}：向下削到水位以下时灌水，而不是留空气；</li>
 *   <li>浮岛重启 {@code getYBelowFloatingIsland}：参考高度比地面高出 border 时，从中间高度重新找地面；</li>
 *   <li>雪层：每个平滑点上方在寒冷群系且雪层可存活时补一层雪。</li>
 * </ul>
 *
 * <p>1.12 的 {@code biome.decorate} 在 1.21 没有对应且安全的“生成后再装饰”入口，故省略；
 * 这不影响地形高度与方块，只影响原版装饰（草/花）的二次分布。</p>
 */
public final class BorderSmoother {
    private BorderSmoother() {
    }

    public static void apply(ServerLevel level, StructureBB bb, int width, int groundY,
                             Function<BlockPos, BlockState> borderStateAt,
                             StructureWriter.ClearAction clearAction) {
        if (width <= 0) {
            return;
        }
        int minX = bb.min.getX();
        int maxX = bb.max.getX();
        int minZ = bb.min.getZ();
        int maxZ = bb.max.getZ();
        int minBuild = level.getMinBuildHeight();
        int maxBuild = level.getMaxBuildHeight();

        Map<Long, Integer> desired = new HashMap<>();
        Map<Long, int[]> meta = new HashMap<>();
        Map<Long, Integer> waterLevels = new HashMap<>();
        Map<Long, Integer> originalTops = new HashMap<>();
        for (int x = minX - width - 2; x <= maxX + width + 2; x++) {
            for (int z = minZ - width - 2; z <= maxZ + width + 2; z++) {
                int dx = Math.max(0, Math.max(minX - x, x - maxX));
                int dz = Math.max(0, Math.max(minZ - z, z - maxZ));
                int d = dx + dz;
                if (d <= 0 || d > width) {
                    continue;
                }
                int nx = clamp(x, minX, maxX);
                int nz = clamp(z, minZ, maxZ);
                int dirX = Integer.signum(nx - x);
                int dirZ = Integer.signum(nz - z);

                int outerX = nx + dirX * width;
                int outerZ = nz + dirZ * width;
                int refX = nx + dirX * (width + 2);
                int refZ = nz + dirZ * (width + 2);

                // 1.12 的 STRUCTURE_BORDER 点用 groundY（surfaceY），不是原地形高度；
                // 只有 OUTER_BORDER / SMOOTHED_BORDER 才用 getTargetY。
                int borderY = groundY;
                int outerY = heightBelowFloatingIsland(level, outerX, outerZ, groundY, width);
                if (outerY < minBuild) {
                    outerY = borderY;
                }
                int refY = heightBelowFloatingIsland(level, refX, refZ, groundY, width);
                if (refY < minBuild) {
                    refY = outerY;
                }

                int waterLevel = waterLevelAt(level, outerX, outerY, outerZ, groundY);
                int yDiff = outerY - borderY;
                boolean steep = yDiff >= 0 ? refY - outerY > 2 : refY - outerY < -2;
                int y;
                if (steep) {
                    double ratio = (double) d / width;
                    y = borderY + (int) Math.round(yDiff * ratio * ratio);
                } else {
                    double half = width / 2.0D;
                    int halfYDiff = yDiff / 2;
                    if (d <= half) {
                        double ratio = d / half;
                        y = borderY + (int) Math.round(halfYDiff * ratio * ratio);
                    } else {
                        double ratio = (width - d) / half;
                        y = outerY - (int) Math.round(halfYDiff * ratio * ratio);
                    }
                }
                desired.put(key(x, z), y);
                meta.put(key(x, z), new int[]{nx, nz, d});
                waterLevels.put(key(x, z), waterLevel);
                originalTops.put(key(x, z), HeightTool.topFilledHeight(level, x, z, false));
            }
        }

        // 与原版 processSmoothing 一致：每点取自身 + 四邻的平均值。
        Map<Long, Integer> smoothed = new HashMap<>(desired);
        for (Map.Entry<Long, Integer> e : desired.entrySet()) {
            int x = (int) (e.getKey() >> 32);
            int z = (int) (long) e.getKey();
            int total = e.getValue();
            int count = 1;
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                Integer v = desired.get(key(x + o[0], z + o[1]));
                if (v != null) {
                    total += v;
                    count++;
                }
            }
            smoothed.put(e.getKey(), Math.round((float) total / count));
        }

        for (Map.Entry<Long, Integer> e : smoothed.entrySet()) {
            long k = e.getKey();
            int x = (int) (k >> 32);
            int z = (int) (long) k;
            int[] m = meta.get(k);
            int d = m[2];
            int targetY = clamp(e.getValue(), minBuild + 1, maxBuild - 2);
            int top = HeightTool.targetY(level, x, z, true,
                    originalTops.getOrDefault(k, maxBuild - 1));
            if (top < minBuild) {
                continue;
            }
            int waterLevel = waterLevels.getOrDefault(k, 0);

            if (top > targetY) {
                if (targetY < waterLevel) {
                    // 1.12：削到外边界水位以下时，用水填回水位，形成水岸而不是干坑。
                    for (int y = targetY; y <= waterLevel; y++) {
                        level.setBlock(new BlockPos(x, y, z), Blocks.WATER.defaultBlockState(), StructureWriter.WRITE_FLAGS);
                    }
                } else {
                    for (int y = top; y > targetY; y--) {
                        clearAction.clear(new BlockPos(x, y, z));
                    }
                }
            } else if (targetY > top) {
                BlockState filler = HeightTool.surfaceFiller(level, x, z);
                for (int y = top + 1; y < targetY; y++) {
                    level.setBlock(new BlockPos(x, y, z), filler, StructureWriter.WRITE_FLAGS);
                }
            }

            BlockState borderState = borderStateAt.apply(new BlockPos(m[0], targetY, m[1]));
            BlockState surface = HeightTool.surfaceTop(level, x, z);
            BlockState topState = level.random.nextDouble() > (double) d / width ? borderState : surface;
            if (topState == null || topState.isAir()) {
                topState = surface;
            }
            level.setBlock(new BlockPos(x, targetY, z), topState, StructureWriter.WRITE_FLAGS);

            BlockPos above = new BlockPos(x, targetY + 1, z);
            if ((level.getBlockState(above).isAir() || level.getBlockState(above).is(Blocks.SNOW))
                    && level.getBiome(above).value().coldEnoughToSnow(above)) {
                BlockState snow = Blocks.SNOW.defaultBlockState();
                if (snow.canSurvive(level, above)) {
                    level.setBlock(above, snow, StructureWriter.WRITE_FLAGS);
                }
            }
        }
    }

    /**
     * 原版 {@code SmoothingMatrixBuilder.getYBelowFloatingIsland}：
     * 参考点比地面高出超过 border 时，从 groundY 和该高度中间重新找地面，避免把浮岛当边界。
     */
    private static int heightBelowFloatingIsland(ServerLevel level, int x, int z,
                                                 int groundY, int width) {
        int y = HeightTool.targetY(level, x, z, true);
        if (y - groundY > width) {
            int startAtY = groundY + ((y - groundY) / 2);
            int newY = HeightTool.targetY(level, x, z, true, startAtY);
            if (newY != startAtY) {
                return newY;
            }
        }
        return y;
    }

    /** 原版 {@code SmoothingMatrixBuilder.getWaterLevel}：从外边界向上数水/冰，返回水面高度或 0。 */
    private static int waterLevelAt(ServerLevel level, int x, int y, int z, int groundY) {
        int ty = y + 1;
        while (ty <= groundY && isWaterOrIce(level.getBlockState(new BlockPos(x, ty, z)))) {
            ty++;
        }
        ty--;
        return ty > y ? ty : 0;
    }

    private static boolean isWaterOrIce(BlockState state) {
        return state.is(Blocks.WATER) || state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE)
                || state.is(Blocks.BLUE_ICE) || state.is(Blocks.PACKED_ICE);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
