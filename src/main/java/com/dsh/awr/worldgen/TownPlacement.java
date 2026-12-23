package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.server.level.ServerLevel;

import java.util.List;
import java.util.Optional;

/**
 * 原版 {@code TownPlacementValidator} 的 1.21 移植：
 * 区块四向扩张、256 柱平均高度、浅水拒绝、2:1 裁边、周长平均定高。
 */
public final class TownPlacement {
    public static final int MAX_SIZE = 32;
    public static final int MIN_STRUCTURE_DISTANCE = 25;
    private static final int STEP = 4;
    public static volatile String lastReason = "";

    private TownPlacement() {
    }

    public static Optional<TownBoundingArea> find(ServerLevel level, int x, int z) {
        return find(level, x, z, false);
    }

    /**
     * @param force 命令强放：跳过“离已有城镇太近 / 结构太近”，
     *              但仍然执行水深、均高、2:1、周长定高等真实地形校验。
     */
    public static Optional<TownBoundingArea> find(ServerLevel level, int x, int z, boolean force) {
        lastReason = "";
        long started = System.currentTimeMillis();
        WorldgenData data = WorldgenData.get(level);
        double townDist = data.closestTownDistance(x, z);
        if (!force && townDist < WorldgenSettings.townClosestDistance()) {
            AwrMod.LOGGER.debug("[AWR-TOWNS] reject {} reason=town-close dist={}", new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4), (int) townDist);
            lastReason = "town-close dist=" + (int) townDist;
            return Optional.empty();
        }

        int cx = x >> 4;
        int cz = z >> 4;
        int height = TownTerrain.townHeight(level, x, z);
        if (height <= 0) {
            AwrMod.LOGGER.debug("[AWR-TOWNS] reject {} reason=height={}", new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4), height);
            lastReason = "height=" + height;
            return Optional.empty();
        }

        int minAllowed = Math.max(level.getMinBuildHeight(), level.getSeaLevel() - 4);
        TownBoundingArea area = new TownBoundingArea();
        area.minY = Math.max(minAllowed, height - 3);
        area.maxY = Math.min(level.getMaxBuildHeight() - 1, area.minY + 40);
        area.chunkMinX = cx;
        area.chunkMaxX = cx;
        area.chunkMinZ = cz;
        area.chunkMaxZ = cz;

        List<WorldgenData.StructureEntry> structures =
                data.entriesNear(x, z, MAX_SIZE + 2, true);
        if (!force && isStructureInside(structures, x, z, area.minY, area.maxY)) {
            AwrMod.LOGGER.debug("[AWR-TOWNS] reject {} reason=structure-too-close", new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4));
            lastReason = "structure-too-close";
            return Optional.empty();
        }

        expand(level, area, structures, force);
        AwrMod.LOGGER.debug("[AWR-TOWNS] expand {} -> {}x{} chunks (y {}..{})",
                new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4),
                area.chunkWidth(), area.chunkLength(), area.minY, area.maxY);
        shrinkTooLong(area);
        levelToAverageBorderHeight(level, area, force);
        AwrMod.LOGGER.debug("[AWR-TOWNS] candidate {}x{} chunks={}x{} surfaceY={}",
                x, z, area.chunkWidth(), area.chunkLength(), area.surfaceY());
        AwrMod.LOGGER.debug("[AWR-TOWNS] site {}x{} chunks={}x{} surfaceY={} took {}ms",
                x, z, area.chunkWidth(), area.chunkLength(), area.surfaceY(),
                System.currentTimeMillis() - started);
        return Optional.of(area);
    }

    private static void expand(ServerLevel level, TownBoundingArea area,
                               List<WorldgenData.StructureEntry> structures, boolean force) {
        boolean xneg = true;
        boolean xpos = true;
        boolean zneg = true;
        boolean zpos = true;
        boolean didExpand;
        do {
            didExpand = false;
            if (xneg && area.chunkWidth() <= MAX_SIZE) {
                xneg = tryExpandXNeg(level, area, structures, force);
                didExpand = xneg;
            }
            if (xpos && area.chunkWidth() <= MAX_SIZE) {
                xpos = tryExpandXPos(level, area, structures, force);
                didExpand = didExpand || xpos;
            }
            if (zneg && area.chunkLength() <= MAX_SIZE) {
                zneg = tryExpandZNeg(level, area, structures, force);
                didExpand = didExpand || zneg;
            }
            if (zpos && area.chunkLength() <= MAX_SIZE) {
                zpos = tryExpandZPos(level, area, structures, force);
                didExpand = didExpand || zpos;
            }
        } while (didExpand && (area.chunkWidth() <= MAX_SIZE || area.chunkLength() <= MAX_SIZE));
    }

    private static boolean tryExpandXNeg(ServerLevel level, TownBoundingArea area,
                                         List<WorldgenData.StructureEntry> structures, boolean force) {
        int cx = area.chunkMinX - 1;
        for (int z = area.chunkMinZ; z <= area.chunkMaxZ; z++) {
            if (!averageHeightWithin(level, force, cx, z, area.minY, area.maxY)
                    || isStructureInside(structures, cx << 4, z << 4, area.minY, area.maxY)) {
                return false;
            }
        }
        area.chunkMinX = cx;
        return true;
    }

    private static boolean tryExpandXPos(ServerLevel level, TownBoundingArea area,
                                         List<WorldgenData.StructureEntry> structures, boolean force) {
        int cx = area.chunkMaxX + 1;
        for (int z = area.chunkMinZ; z <= area.chunkMaxZ; z++) {
            if (!averageHeightWithin(level, force, cx, z, area.minY, area.maxY)
                    || isStructureInside(structures, cx << 4, z << 4, area.minY, area.maxY)) {
                return false;
            }
        }
        area.chunkMaxX = cx;
        return true;
    }

    private static boolean tryExpandZNeg(ServerLevel level, TownBoundingArea area,
                                         List<WorldgenData.StructureEntry> structures, boolean force) {
        int cz = area.chunkMinZ - 1;
        for (int x = area.chunkMinX; x <= area.chunkMaxX; x++) {
            if (!averageHeightWithin(level, force, x, cz, area.minY, area.maxY)
                    || isStructureInside(structures, x << 4, cz << 4, area.minY, area.maxY)) {
                return false;
            }
        }
        area.chunkMinZ = cz;
        return true;
    }

    private static boolean tryExpandZPos(ServerLevel level, TownBoundingArea area,
                                         List<WorldgenData.StructureEntry> structures, boolean force) {
        int cz = area.chunkMaxZ + 1;
        for (int x = area.chunkMinX; x <= area.chunkMaxX; x++) {
            if (!averageHeightWithin(level, force, x, cz, area.minY, area.maxY)
                    || isStructureInside(structures, x << 4, cz << 4, area.minY, area.maxY)) {
                return false;
            }
        }
        area.chunkMaxZ = cz;
        return true;
    }

    private static boolean averageHeightWithin(ServerLevel level, boolean force, int cx, int cz, int min, int max) {
        if(!force && !level.hasChunk(cx,cz)) return false;
        int total = 0;
        for (int x = cx << 4; x < (cx << 4) + 16; x++) {
            for (int z = cz << 4; z < (cz << 4) + 16; z++) {
                int val = TownTerrain.townHeight(level, x, z);
                if (val < 0) {
                    return false;
                }
                total += val;
            }
        }
        total /= 256;
        return total >= min && total <= max;
    }

    private static boolean isStructureInside(List<WorldgenData.StructureEntry> structures, int x, int z,
                                             int minY, int maxY) {
        for (WorldgenData.StructureEntry s : structures) {
            if (s.bb().intersects(x - MIN_STRUCTURE_DISTANCE, minY, z - MIN_STRUCTURE_DISTANCE,
                    x + 16 + MIN_STRUCTURE_DISTANCE, maxY, z + 16 + MIN_STRUCTURE_DISTANCE)) {
                return true;
            }
        }
        return false;
    }

    private static void shrinkTooLong(TownBoundingArea area) {
        int cw = area.chunkWidth();
        int cl = area.chunkLength();
        if (cw > cl * 2) {
            int diff = cw - (cl * 2);
            while (diff > 0) {
                area.chunkMaxX--;
                diff--;
                if (diff > 0) {
                    area.chunkMinX++;
                    diff--;
                }
            }
        }
        if (cl > cw * 2) {
            int diff = cl - (cw * 2);
            while (diff > 0) {
                area.chunkMaxZ--;
                diff--;
                if (diff > 0) {
                    area.chunkMinZ++;
                    diff--;
                }
            }
        }
    }

    private static void levelToAverageBorderHeight(ServerLevel level, TownBoundingArea area, boolean force) {
        int minX = area.blockMinX() - 1;
        int maxX = area.blockMaxX() + 1;
        int minZ = area.blockMinZ() - 1;
        int maxZ = area.blockMaxZ() + 1;
        int total = 0;
        int points = 0;
        for (int x = minX + STEP; x < maxX; x += STEP) {
            if(!force && !level.hasChunk(x>>4,minZ>>4))continue;
            int v = TownTerrain.surfaceHeight(level, x, minZ);
            if (v >= 0) { total += v; points++; }
        }
        for (int z = minZ + STEP; z < maxZ; z += STEP) {
            if(!force && !level.hasChunk(minX>>4,z>>4))continue;
            int v = TownTerrain.surfaceHeight(level, minX, z);
            if (v >= 0) { total += v; points++; }
        }
        for (int x = maxX - STEP; x > minX; x -= STEP) {
            if(!force && !level.hasChunk(x>>4,maxZ>>4))continue;
            int v = TownTerrain.surfaceHeight(level, x, maxZ);
            if (v >= 0) { total += v; points++; }
        }
        for (int z = maxZ - STEP; z > minZ; z -= STEP) {
            if(!force && !level.hasChunk(maxX>>4,z>>4))continue;
            int v = TownTerrain.surfaceHeight(level, maxX, z);
            if (v >= 0) { total += v; points++; }
        }
        if (points > 0) {
            area.setSurfaceY(total / points);
        }
        AwrMod.LOGGER.debug("[AWR-TOWNS] placement {} surfaceY={} points={}", area, area.surfaceY(), points);
    }
}
