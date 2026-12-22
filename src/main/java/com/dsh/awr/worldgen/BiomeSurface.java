package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12 {@code Biome.topBlock / fillerBlock} 的 1.21 近似。
 *
 * <p>1.21 不暴露这两个字段，且整合包群系很多。这里对原版常见群系做显式映射，
 * 未识别的群系回退到“该列实际表层方块/下一格”。这样沙漠/恶地/雪原/岩石海岸
 * 不会一律变成草方块，城镇整平与缓坡包边的材料更接近 1.12。</p>
 */
public final class BiomeSurface {
    private BiomeSurface() {
    }

    public static BlockState top(ServerLevel level, int x, int z) {
        String key = biomeKey(level, x, z);
        if (key.contains("desert")) {
            return Blocks.SAND.defaultBlockState();
        }
        if (key.contains("badlands") || key.contains("mesa")) {
            return Blocks.RED_SAND.defaultBlockState();
        }
        if (key.contains("beach")) {
            return Blocks.SAND.defaultBlockState();
        }
        if (key.contains("stony_shore") || key.contains("windswept")
                || key.contains("peak") || key.contains("stony")) {
            return Blocks.STONE.defaultBlockState();
        }
        if (key.contains("ocean") || key.contains("frozen_ocean")) {
            return Blocks.GRAVEL.defaultBlockState();
        }
        if (key.contains("swamp") || key.contains("mangrove")) {
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }
        if (key.contains("snow") || key.contains("taiga") || key.contains("tundra")) {
            // 1.12 雪原的 topBlock 仍是草方块，雪层是额外的一层。
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }
        return HeightTool.actualTop(level, x, z);
    }

    public static BlockState filler(ServerLevel level, int x, int z) {
        String key = biomeKey(level, x, z);
        if (key.contains("desert")) {
            return Blocks.SANDSTONE.defaultBlockState();
        }
        if (key.contains("badlands") || key.contains("mesa")) {
            return Blocks.TERRACOTTA.defaultBlockState();
        }
        if (key.contains("beach")) {
            return Blocks.SAND.defaultBlockState();
        }
        if (key.contains("stony_shore") || key.contains("windswept")
                || key.contains("peak") || key.contains("stony")) {
            return Blocks.STONE.defaultBlockState();
        }
        if (key.contains("ocean") || key.contains("frozen_ocean")) {
            return Blocks.GRAVEL.defaultBlockState();
        }
        if (key.contains("snow") || key.contains("taiga") || key.contains("tundra")) {
            return Blocks.DIRT.defaultBlockState();
        }
        return HeightTool.actualFiller(level, x, z);
    }

    private static String biomeKey(ServerLevel level, int x, int z) {
        int y = HeightTool.targetY(level, x, z, true);
        if (y < level.getMinBuildHeight()) {
            y = level.getSeaLevel();
        }
        return level.getBiome(new BlockPos(x, y, z)).unwrapKey()
                .map(k -> k.location().toString()).orElse("");
    }
}
