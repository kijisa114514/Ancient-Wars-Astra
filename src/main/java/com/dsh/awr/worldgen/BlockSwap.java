package com.dsh.awr.worldgen;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * 原版 {@code StructureBuilder.BIOME_SWAP_STATES} 的 1.21 等价：
 * 沙漠 / 针叶林 / 热带草原的木材与圆石替换。只替换方块类型，尽量保留同名属性
 * （方向、半砖、楼梯形状、原木轴向、含水）。
 */
public final class BlockSwap {
    private BlockSwap() {
    }

    public static BlockState map(BlockState state, String biomeKey) {
        if (biomeKey == null) {
            return state;
        }
        String b = biomeKey.toLowerCase(java.util.Locale.ROOT);
        if (b.contains("desert")) {
            return desert(state);
        }
        if (b.contains("taiga")) {
            return taiga(state);
        }
        if (b.contains("savanna")) {
            return savanna(state);
        }
        return state;
    }

    private static BlockState desert(BlockState state) {
        Block block = state.getBlock();
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)
                || block == Blocks.COBBLESTONE || block == Blocks.GRAVEL) {
            return copy(state, Blocks.SANDSTONE.defaultBlockState());
        }
        if (state.is(BlockTags.WOODEN_STAIRS) || block == Blocks.COBBLESTONE_STAIRS) {
            return copy(state, Blocks.SANDSTONE_STAIRS.defaultBlockState());
        }
        if (state.is(BlockTags.WOODEN_SLABS) || block == Blocks.COBBLESTONE_SLAB) {
            return copy(state, Blocks.SANDSTONE_SLAB.defaultBlockState());
        }
        return state;
    }

    private static BlockState taiga(BlockState state) {
        Block block = state.getBlock();
        if (state.is(BlockTags.LOGS)) {
            return copy(state, Blocks.SPRUCE_LOG.defaultBlockState());
        }
        if (state.is(BlockTags.PLANKS)) {
            return copy(state, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
        if (state.is(BlockTags.WOODEN_STAIRS)) {
            return copy(state, Blocks.SPRUCE_STAIRS.defaultBlockState());
        }
        if (state.is(BlockTags.WOODEN_FENCES)) {
            return copy(state, Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        return state;
    }

    private static BlockState savanna(BlockState state) {
        Block block = state.getBlock();
        if (state.is(BlockTags.LOGS)) {
            return copy(state, Blocks.ACACIA_LOG.defaultBlockState());
        }
        if (state.is(BlockTags.PLANKS)) {
            return copy(state, Blocks.ACACIA_PLANKS.defaultBlockState());
        }
        if (state.is(BlockTags.WOODEN_STAIRS)) {
            return copy(state, Blocks.ACACIA_STAIRS.defaultBlockState());
        }
        if (state.is(BlockTags.WOODEN_FENCES)) {
            return copy(state, Blocks.ACACIA_FENCE.defaultBlockState());
        }
        if (block == Blocks.COBBLESTONE) {
            BlockState log = Blocks.ACACIA_LOG.defaultBlockState();
            if (log.hasProperty(BlockStateProperties.AXIS)) {
                log = log.setValue(BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.Y);
            }
            return log;
        }
        return state;
    }

    private static BlockState copy(BlockState from, BlockState to) {
        for (Property<?> property : from.getProperties()) {
            to = copyProperty(from, to, property);
        }
        return to;
    }

    private static <T extends Comparable<T>> BlockState copyProperty(BlockState from, BlockState to,
                                                                    Property<T> property) {
        return to.hasProperty(property) ? to.setValue(property, from.getValue(property)) : to;
    }
}
