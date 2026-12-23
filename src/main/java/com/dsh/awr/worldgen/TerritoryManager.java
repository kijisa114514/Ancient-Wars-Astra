package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 原版 {@code TerritoryManager} 的 1.21 移植。
 *
 * <p>群系→领地候选、按模板数 × 权重倍率加权、从触发区块四向 BFS 扩张、中心距离上限、
 * clusterValue 预算。为避免在 tick 中连锁加载上千区块，只扩张到“已加载”的相邻区块；
 * 未加载区块不递归（原版在世界生成阶段本来就已加载）。</p>
 */
public final class TerritoryManager {
    private TerritoryManager() {
    }

    public static Optional<WorldgenData.TerritoryState> get(ServerLevel level, int chunkX, int chunkZ) {
        WorldgenData data = WorldgenData.get(level);
        long chunk = ChunkPos.asLong(chunkX, chunkZ);
        String owned = data.ownedTerritory(chunk);
        if (owned != null) {
            WorldgenData.TerritoryState state = data.territory(owned);
            if (state != null) {
                return Optional.of(state);
            }
        }
        return generate(level, data, chunkX, chunkZ, chunk);
    }

    public static float weight(String territoryName) {
        TerritorySettings.Settings s = TerritorySettings.get(territoryName);
        int count = WorldgenIndex.templateCount(territoryName);
        if (!"generic".equalsIgnoreCase(territoryName)) {
            count += WorldgenIndex.genericTemplateCount();
        }
        return Math.max(0.01F, count * s.territoryWeightMultiplier());
    }

    private static Optional<WorldgenData.TerritoryState> generate(ServerLevel level, WorldgenData data,
                                                                  int chunkX, int chunkZ, long chunk) {
        int x = chunkX * 16 + 8;
        int z = chunkZ * 16 + 8;
        String biome = biomeAt(level, x, z);
        List<String> names = WorldgenIndex.territoriesInBiome(biome);
        if (names.isEmpty()) {
            return Optional.empty();
        }

        String name = pickWeighted(level, names);
        if (name == null) {
            return Optional.empty();
        }
        int index = 1;
        for (String id : data.territoryIds()) {
            if (id.startsWith(name)) {
                index++;
            }
        }
        String territoryId = name + index;
        WorldgenData.TerritoryState territory = data.ensureTerritory(territoryId, name);

        double maxDistSq = TerritorySettings.maxCenterDistanceSq(name);
        Map<Long, BlockPos> included = new LinkedHashMap<>();
        Set<Long> visited = new LinkedHashSet<>();
        Set<Long> queued = new LinkedHashSet<>();
        List<long[]> pending = new ArrayList<>();

        included.put(chunk, new BlockPos(x, 1, z));
        pending.add(new long[]{chunk, x, z});
        queued.add(chunk);

        long sumX=x, sumZ=z;
        int guard = 4096;
        while (!pending.isEmpty() && guard-- > 0) {
            BlockPos center = new BlockPos((int)(sumX/included.size()),1,(int)(sumZ/included.size()));
            int best = -1;
            double bestDist = Double.MAX_VALUE;
            for (int i = 0; i < pending.size(); i++) {
                long[] q = pending.get(i);
                double dx=q[1]-center.getX(), dz=q[2]-center.getZ();
                double dist=dx*dx+dz*dz;
                if (dist < bestDist) {
                    bestDist = dist;
                    best = i;
                }
            }
            long[] q = pending.remove(best);
            long qChunk = q[0];
            queued.remove(qChunk);
            visited.add(qChunk);

            if (bestDist >= maxDistSq) {
                continue;
            }
            if(included.put(qChunk, new BlockPos((int) q[1], 1, (int) q[2]))==null){sumX+=q[1];sumZ+=q[2];}
            int qx = ChunkPos.getX(qChunk);
            int qz = ChunkPos.getZ(qChunk);
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = qx + d[0];
                int nz = qz + d[1];
                long nc = ChunkPos.asLong(nx, nz);
                if (included.containsKey(nc) || visited.contains(nc) || queued.contains(nc)
                        || data.ownedTerritory(nc) != null) {
                    continue;
                }
                int bx = nx * 16 + 8;
                int bz = nz * 16 + 8;
                // Expansion samples hundreds of neighbours. Avoid running density generation
                // for every remote column. The actual building site still uses its surface biome.
                var source=level.getChunkSource();
                var neighborChunk=source.getChunkNow(nx,nz);
                int sampleY = neighborChunk==null ? level.getSeaLevel()+16 :
                        neighborChunk.getHeight(Heightmap.Types.WORLD_SURFACE,8,8)+1;
                String nb=source.getGenerator().getBiomeSource().getNoiseBiome(bx>>2,
                        sampleY>>2,bz>>2,source.randomState().sampler())
                        .unwrapKey().map(k->k.location().toString()).orElse("");

                if (!WorldgenIndex.biomeFitsTerritory(name, nb)) {
                    visited.add(nc);
                    continue;
                }
                double nd = center.distSqr(new BlockPos(bx, 1, bz));
                if (nd < 1.1D * maxDistSq) {
                    pending.add(new long[]{nc, bx, bz});
                    queued.add(nc);
                }
            }
        }

        // 原版：少于 3 个区块的新领地并入相邻已有领地，避免碎片化。
        if (included.size() < 3) {
            String neighbor = neighborTerritory(data, chunkX, chunkZ, territoryId);
            if (neighbor != null) {
                WorldgenData.TerritoryState existing = data.territory(neighbor);
                if (existing != null) {
                    territoryId = neighbor;
                    territory = existing;
                }
            }
        }

        for (long c : included.keySet()) {
            data.ownChunk(c, territoryId);
        }
        if (included.size() < 3) {
            AwrMod.LOGGER.debug("[AWR-TERRITORY] small territory {} ({} chunks)", territoryId, included.size());
        }
        AwrMod.LOGGER.info("[AWR-TERRITORY] created {} ({} / {}) chunks={} biome={}",
                territoryId, name, biome, included.size(), biome);
        return Optional.of(territory);
    }

    private static String neighborTerritory(WorldgenData data, int cx, int cz, String ownId) {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            String id = data.ownedTerritory(ChunkPos.asLong(cx + d[0], cz + d[1]));
            if (id != null && !id.equals(ownId)) {
                return id;
            }
        }
        return null;
    }

    private static String pickWeighted(ServerLevel level, List<String> names) {
        float total = 0;
        for (String n : names) {
            total += weight(n);
        }
        if (total <= 0) {
            return names.isEmpty() ? null : names.get(0);
        }
        float roll = level.random.nextFloat() * total;
        for (String n : names) {
            roll -= weight(n);
            if (roll < 0) {
                return n;
            }
        }
        return names.get(names.size() - 1);
    }

    /**
     * 用噪声群系源采样，不加载区块。
     *
     * <p>1.12 的 {@code world.getBiome(chunkCenter)} 取的是 2D 地表群系；1.21 是 3D 群系，
     * 直接取 y=64 可能落到洞穴/地下群系。这里先用 {@code ChunkGenerator.getBaseHeight}
     * 求该列地表高度，再按该高度采样噪声群系，既接近原版语义又不强制加载区块。</p>
     */
    public static String biomeAt(ServerLevel level, int blockX, int blockZ) {
        try {
            ChunkGenerator generator = level.getChunkSource().getGenerator();
            BiomeSource source = generator.getBiomeSource();
            Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
            var loaded = level.getChunkSource().getChunkNow(blockX>>4,blockZ>>4);
            int surface = loaded!=null ? loaded.getHeight(Heightmap.Types.WORLD_SURFACE,blockX&15,blockZ&15)+1
                    : generator.getBaseHeight(blockX, blockZ,
                    Heightmap.Types.WORLD_SURFACE_WG, level,
                    level.getChunkSource().randomState());
            int sampleY = Math.max(level.getMinBuildHeight() + 1,
                    Math.min(level.getMaxBuildHeight() - 1, surface));
            Holder<Biome> holder = source.getNoiseBiome(blockX >> 2, sampleY >> 2,
                    blockZ >> 2, sampler);
            return holder.unwrapKey().map(k -> k.location().toString()).orElse("");
        } catch (Exception e) {
            return "";
        }
    }
}
