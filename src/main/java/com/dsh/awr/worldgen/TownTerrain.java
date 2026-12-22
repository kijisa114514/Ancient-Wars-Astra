package com.dsh.awr.worldgen;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * 城镇选址地形采样。
 *
 * <p>用**真实方块高度**，与原版
 * {@code TownPlacementValidator.getTopFilledHeight} 一致：
 * 跳过空气/植物/树木；液体在 y>=56 时继续向下找地面，更深的水返回 -1。
 * 需要时会像原版一样 `getChunk` 强制生成候选区块，而不是把未加载区块当成失败。</p>
 */
public final class TownTerrain {
    private TownTerrain() {
    }

    /** 顶面高度（含液体）；未加载返回 -1。 */
    public static int surfaceHeight(ServerLevel level, int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            level.getChunk(x >> 4, z >> 4);
        }
        // 原版 levelToAverageBorderHeight 用 getTargetY(skipWater=false)：
        // 跳过空气/植物/树木，但不跳过水。
        int y = HeightTool.targetY(level, x, z, false);
        return y > level.getMinBuildHeight() ? y : -1;
    }

    /**
     * 原版 {@code TownPlacementValidator.getTopFilledHeight}：
     * 未加载 / 深水 / 非法目标方块返回 -1。
     */
    public static int townHeight(ServerLevel level, int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            level.getChunk(x >> 4, z >> 4);
        }
        return HeightTool.townTopFilledHeight(level, x, z);
    }

    public static boolean loaded(ServerLevel level, int chunkX, int chunkZ) {
        return level.hasChunk(chunkX, chunkZ);
    }

    public static String describe(ServerLevel level, ChunkPos pos) {
        return pos + " loaded=" + level.hasChunk(pos.x, pos.z);
    }
}
