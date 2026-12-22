package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 原版 {@code StructureBuilder.changeBiome} / {@code TownGenerator.changeBiome} 的 1.21 实现。
 *
 * <p>1.12 的生物群系是每列一个值；1.21 是 3D quart 数据。这里只替换结构/城镇实际占用的
 * 高度带（从地表下一格到结构顶），并沿用原版“结构 BB 内最上方方块为固体才替换”的判定。
 * 实现方式与 {@code /fillbiome} 相同：{@code ChunkAccess.fillBiomesFromNoise} +
 * {@code ChunkMap.resendBiomesForChunks}。</p>
 */
public final class BiomeReplacement {
    private BiomeReplacement() {
    }

    public static String resolve(String name) {
        return BiomeNames.resolve(name);
    }

    /**
     * @param requireSolidTop 原版结构在替换前检查“该列最上方方块为固体且不是液体”；
     *                        城镇直接替换整个 exterior，不做该检查。
     * @return 实际改写的 quart 单元数；模板群系无效或 1.21 注册表不存在时返回 0。
     */
    public static int apply(ServerLevel level, StructureBB bb, String replacement,
                            boolean requireSolidTop) {
        String biomeId = resolve(replacement);
        if (biomeId == null) {
            return 0;
        }
        ResourceLocation rl = ResourceLocation.tryParse(biomeId);
        if (rl == null) {
            return 0;
        }
        Holder<Biome> holder = level.registryAccess()
                .registryOrThrow(Registries.BIOME)
                .getHolder(rl)
                .orElse(null);
        if (holder == null) {
            AwrMod.LOGGER.debug("[AWR-WORLDGEN] biome replacement {} not present in 1.21", biomeId);
            return 0;
        }

        int minX = bb.min.getX();
        int maxX = bb.max.getX();
        int minZ = bb.min.getZ();
        int maxZ = bb.max.getZ();
        int minY = Math.max(level.getMinBuildHeight(), bb.min.getY() - 2);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, bb.max.getY());
        if (maxY < minY) {
            return 0;
        }

        Set<Long> solidColumns = requireSolidTop
                ? solidColumns(level, minX, maxX, minZ, maxZ, maxY) : Set.of();
        if (requireSolidTop && solidColumns.isEmpty()) {
            return 0;
        }

        List<ChunkAccess> chunks = new ArrayList<>();
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                // 与原版一样强制取区块；城镇/结构的 BB 本来就要求这些区块已生成。
                ChunkAccess chunk = level.getChunk(cx, cz);
                if (chunk != null) {
                    chunks.add(chunk);
                }
            }
        }
        if (chunks.isEmpty()) {
            return 0;
        }

        int[] changed = {0};
        for (ChunkAccess chunk : chunks) {
            chunk.fillBiomesFromNoise((qx, qy, qz, sampler) -> {
                int bx = QuartPos.toBlock(qx);
                int by = QuartPos.toBlock(qy);
                int bz = QuartPos.toBlock(qz);
                if (bx < minX || bx > maxX || bz < minZ || bz > maxZ
                        || by < minY || by > maxY) {
                    return chunk.getNoiseBiome(qx, qy, qz);
                }
                if (requireSolidTop && !solidColumns.contains(columnKey(bx, bz))) {
                    return chunk.getNoiseBiome(qx, qy, qz);
                }
                changed[0]++;
                return holder;
            }, level.getChunkSource().randomState().sampler());
            chunk.setUnsaved(true);
        }
        level.getChunkSource().chunkMap.resendBiomesForChunks(chunks);
        AwrMod.LOGGER.info("[AWR-WORLDGEN] biome replacement -> {} at {} cells={} solidOnly={}",
                biomeId, bb, changed[0], requireSolidTop);
        return changed[0];
    }

    private static Set<Long> solidColumns(ServerLevel level, int minX, int maxX,
                                          int minZ, int maxZ, int maxY) {
        Set<Long> out = new HashSet<>();
        int startY = Math.min(level.getMaxBuildHeight() - 1, maxY + 50);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (topSolid(level, x, z, startY)) {
                    out.add(columnKey(x, z));
                }
            }
        }
        return out;
    }

    private static boolean topSolid(ServerLevel level, int x, int z, int startY) {
        for (int y = startY; y >= level.getMinBuildHeight(); y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.is(BlockTags.LEAVES)
                    || state.is(BlockTags.REPLACEABLE_BY_TREES)) {
                continue;
            }
            if (!state.getFluidState().isEmpty()) {
                return false;
            }
            return state.isFaceSturdy(level, pos, Direction.UP);
        }
        return false;
    }

    private static long columnKey(int x, int z) {
        return (((long) x) << 32) | (z & 0xFFFFFFFFL);
    }
}
