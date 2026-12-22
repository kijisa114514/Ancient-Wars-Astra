package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 原版 AW2 {@code WorldStructureGenerator.getTargetY} / {@code BlockTools.getTopFilledHeight}
 * 的 1.21 等价实现。
 *
 * <p>1.21 不再暴露 {@code Material} 与 {@code Biome#topBlock/fillerBlock}，这里用方块标签和
 * 该列实际表层方块做等价替代。等价关系在 README / 日志中注明。</p>
 */
public final class HeightTool {
    private HeightTool() {
    }

    /** 1.12 Material.AIR / PLANTS / VINE / LEAVES / WOOD / GOURD / CACTUS 的可跳过集合。 */
    public static boolean isSkippable(BlockState state) {
        if (state.isAir()) {
            return true;
        }
        Block block = state.getBlock();
        if (block instanceof LeavesBlock || block instanceof BushBlock
                || block instanceof VineBlock || block instanceof SnowLayerBlock) {
            return true;
        }
        return state.is(BlockTags.LEAVES)
                || state.is(BlockTags.LOGS)
                || state.is(BlockTags.LOGS_THAT_BURN)
                || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.WOODEN_STAIRS)
                || state.is(BlockTags.WOODEN_SLABS)
                || state.is(BlockTags.WOODEN_FENCES)
                || state.is(BlockTags.FENCE_GATES)
                || state.is(BlockTags.WOODEN_DOORS)
                || state.is(BlockTags.WOODEN_TRAPDOORS)
                || state.is(BlockTags.WOODEN_BUTTONS)
                || state.is(BlockTags.WOODEN_PRESSURE_PLATES)
                || state.is(BlockTags.STANDING_SIGNS)
                || state.is(BlockTags.WALL_SIGNS)
                || state.is(BlockTags.ALL_HANGING_SIGNS)
                || state.is(BlockTags.BANNERS)
                || state.is(BlockTags.FLOWERS)
                || state.is(BlockTags.CROPS)
                || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.REPLACEABLE_BY_TREES)
                || state.is(Blocks.SNOW)
                || state.is(Blocks.SHORT_GRASS)
                || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN)
                || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.DEAD_BUSH)
                || state.is(Blocks.SEAGRASS)
                || state.is(Blocks.TALL_SEAGRASS)
                || state.is(Blocks.KELP)
                || state.is(Blocks.KELP_PLANT)
                || state.is(Blocks.SUGAR_CANE)
                || state.is(Blocks.CACTUS)
                || state.is(Blocks.BAMBOO)
                || state.is(Blocks.BAMBOO_SAPLING)
                || state.is(Blocks.COCOA)
                || state.is(Blocks.MELON)
                || state.is(Blocks.PUMPKIN)
                || state.is(Blocks.CARVED_PUMPKIN)
                || state.is(Blocks.JACK_O_LANTERN)
                || state.is(Blocks.LILY_PAD)
                || state.is(Blocks.CHORUS_PLANT)
                || state.is(Blocks.CHORUS_FLOWER);
    }

    public static boolean isLiquid(BlockState state) {
        return !state.getFluidState().isEmpty();
    }

    /** AW2 AWStructureStatics.isValidTargetBlock 的标签等价。 */
    public static boolean isValidTarget(BlockState state) {
        return state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(BlockTags.SNOW)
                || state.is(BlockTags.ICE)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.MUD)
                || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.CALCITE)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.FARMLAND)
                || state.is(Blocks.DIRT_PATH)
                || state.is(Blocks.HAY_BLOCK)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.SMOOTH_SANDSTONE)
                || state.is(Blocks.CUT_SANDSTONE)
                || state.is(Blocks.CHISELED_SANDSTONE)
                || state.is(Blocks.SMOOTH_RED_SANDSTONE)
                || state.is(Blocks.CUT_RED_SANDSTONE)
                || state.is(Blocks.CHISELED_RED_SANDSTONE);
    }

    /**
     * 原版 {@code BlockTools.getTopFilledHeight(x,z,skippables)}：
     * 返回最高且不在跳过集合里的方块 y；没有则 -1。
     */
    public static int topFilledHeight(ServerLevel level, int x, int z, boolean skippable) {
        return topFilledHeight(level, x, z, skippable, Integer.MAX_VALUE);
    }

    public static int topFilledHeight(ServerLevel level, int x, int z, boolean skippable, int startAtY) {
        level.getChunk(x >> 4, z >> 4);
        int start = Math.min(startAtY, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1);
        start = Math.min(start, level.getMaxBuildHeight() - 1);
        for (int y = start; y >= level.getMinBuildHeight(); y--) {
            BlockState state = level.getBlockState(new BlockPos(x, y, z));
            if (state.isAir() || (skippable && isSkippable(state))) {
                continue;
            }
            return y;
        }
        return -1;
    }

    /**
     * 原版 {@code WorldStructureGenerator.getTargetY(x,z,skipWater)}：
     * 跳过空气/植物/树叶/木头，必要时跳过水面，返回第一个实心 y。
     */
    public static int targetY(ServerLevel level, int x, int z, boolean skipWater) {
        return targetY(level, x, z, skipWater, Integer.MAX_VALUE);
    }

    public static int targetY(ServerLevel level, int x, int z, boolean skipWater, int startAtY) {
        level.getChunk(x >> 4, z >> 4);
        int start = Math.min(startAtY, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1);
        start = Math.min(start, level.getMaxBuildHeight() - 1);
        for (int y = start; y >= level.getMinBuildHeight(); y--) {
            BlockState state = level.getBlockState(new BlockPos(x, y, z));
            if (isSkippable(state) || (skipWater && isLiquid(state))) {
                continue;
            }
            return y;
        }
        return -1;
    }

    /**
     * 原版 {@code TownPlacementValidator.getTopFilledHeight}：
     * 液体在 y>=56 时视为可填充继续向下；更低的水或非法目标返回 -1。
     */
    public static int townTopFilledHeight(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int start = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1,
                level.getMaxBuildHeight() - 1);
        for (int y = start; y >= level.getMinBuildHeight(); y--) {
            BlockState state = level.getBlockState(new BlockPos(x, y, z));
            if (isSkippable(state)) {
                continue;
            }
            if (isLiquid(state)) {
                if (y >= 56) {
                    continue;
                }
                return -1;
            }
            if (!isValidTarget(state)) {
                return -1;
            }
            return y;
        }
        return -1;
    }

    /** 该列实际表层方块，用于替代 1.12 的 {@code Biome#topBlock}。 */
    public static BlockState actualTop(ServerLevel level, int x, int z) {
        int y = targetY(level, x, z, true);
        if (y < level.getMinBuildHeight()) {
            return Blocks.DIRT.defaultBlockState();
        }
        BlockState state = level.getBlockState(new BlockPos(x, y, z));
        if (state.is(BlockTags.SAND)) {
            return Blocks.SAND.defaultBlockState();
        }
        if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY) || state.is(Blocks.PODZOL)) {
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }
        if (!isValidTarget(state) || isLiquid(state) || isSkippable(state)) {
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }
        return state;
    }

    /** 该列实际填充方块，用于替代 1.12 的 {@code Biome#fillerBlock}。 */
    public static BlockState actualFiller(ServerLevel level, int x, int z) {
        int y = targetY(level, x, z, true);
        if (y - 1 < level.getMinBuildHeight()) {
            return Blocks.DIRT.defaultBlockState();
        }
        BlockState state = level.getBlockState(new BlockPos(x, y - 1, z));
        if (isLiquid(state) || isSkippable(state)) {
            return Blocks.DIRT.defaultBlockState();
        }
        if (state.is(BlockTags.SAND)) {
            return Blocks.SAND.defaultBlockState();
        }
        if (state.is(BlockTags.BASE_STONE_OVERWORLD)) {
            return Blocks.STONE.defaultBlockState();
        }
        return state;
    }

    /** 1.12 {@code Biome#topBlock}：常见原版群系显式映射，其余回退实际表层。 */
    public static BlockState surfaceTop(ServerLevel level, int x, int z) {
        return BiomeSurface.top(level, x, z);
    }

    /** 1.12 {@code Biome#fillerBlock}：常见原版群系显式映射，其余回退实际下一格。 */
    public static BlockState surfaceFiller(ServerLevel level, int x, int z) {
        return BiomeSurface.filler(level, x, z);
    }
}
