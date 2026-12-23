package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 城镇触发与选址。原版 {@code WorldTownGenerator + TownPlacementValidator}：
 * 每区块 12.5%、出生点 400、间距 1440、区块四向扩张、最大 32 区块。
 */
@EventBusSubscriber(modid = AwrMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class TownHandler {
    public static final float CHANCE = 0.125F;
    public static final int SPAWN_PROTECTION = 400;
    public static final int MIN_TOWN_DISTANCE = 90 * 16;

    private TownHandler() {
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!WorldgenSettings.enableWorldGen() || !WorldgenSettings.enableTownGeneration()) {
            return;
        }
        var pending = WorldgenData.get(level).townQueue;
        if (pending.size() >= 64) {
            return;
        }
        ChunkPos cp = event.getChunk().getPos();
        BlockPos spawn = level.getSharedSpawnPos();
        double dx = cp.getMinBlockX() - (double) spawn.getX();
        double dz = cp.getMinBlockZ() - (double) spawn.getZ();
        int protection = WorldgenSettings.spawnProtectionRange();
        if (dx * dx + dz * dz < (double) protection * protection) {
            return;
        }
        if (level.random.nextFloat() < WorldgenSettings.townGenerationChance()) {
            pending.add(new WorldgenData.Candidate(cp,level.getGameTime()+25));
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            process(level);
        }
    }

    private static void process(ServerLevel level) {
        var pending = WorldgenData.get(level).townQueue;
        var jobs = WorldgenData.get(level).townJobs;
        if (!jobs.isEmpty()) {
            TownJob job = jobs.getFirst();
            try {
                if (job.step()) {
                    jobs.removeFirst();
                    AwrMod.LOGGER.info("[AWR-TOWNS] finished {}", job.describe());
                }
            } catch (Exception e) {
                jobs.removeFirst();
                AwrMod.LOGGER.error("[AWR-TOWNS] job failed", e);
            }
        }

        // Limit the number of terrain surveys started in a single tick.
        if (!WorldgenSettings.enableWorldGen() || !WorldgenSettings.enableTownGeneration()) {
            return;
        }
        long deadline = System.nanoTime() + 4_000_000L;
        int attempts = 0;
        while (attempts < 4 && !pending.isEmpty() && System.nanoTime() < deadline) {
            var candidate=pending.peek();
            if(candidate==null || candidate.ready()>level.getGameTime())break;
            pending.poll();
            ChunkPos pos=candidate.pos();
            attempts++;
            try {
                if(level.hasChunk(pos.x,pos.z))tryTown(level, pos, false, null);
            } catch (Exception e) {
                AwrMod.LOGGER.error("[AWR-TOWNS] failed at chunk {}", pos, e);
            }
        }
    }

    public static TownIndex.Town tryTown(ServerLevel level, ChunkPos cp, boolean force) {
        return tryTown(level, cp, force, null, false);
    }

    public static TownIndex.Town tryTown(ServerLevel level, ChunkPos cp, boolean force,
                                         TownIndex.Town forced) {
        return tryTown(level, cp, force, forced, false);
    }

    public static TownIndex.Town tryTown(ServerLevel level, ChunkPos cp, boolean force,
                                         TownIndex.Town forced, boolean ignoreBiome) {
        int cx = cp.getMiddleBlockX();
        int cz = cp.getMiddleBlockZ();
        int surface = TownTerrain.townHeight(level, cx, cz);
        if (surface <= 0) {
            surface = level.getSeaLevel();
        }
        String biome = level.getBiome(new BlockPos(cx, Math.max(level.getMinBuildHeight() + 1, surface), cz))
                .unwrapKey().map(k -> k.location().toString()).orElse("");
        int dim = StructureValidators.dimensionId(level);

        // 调试命令的“指定模板”默认也必须符合当前群系；
        // 只有显式 /awr town force <name> 才允许跨群系测试。
        if (forced != null && !ignoreBiome && !forced.isBiomeValid(biome)) {
            TownPlacement.lastReason = "template " + forced.name()
                    + " not valid for biome " + biome;
            return null;
        }

        // 原版 WorldTownGenerator 先取“该位置可用的城镇模板”，为空则直接返回；
        // 放到 find() 之前可以避免在丛林/海洋等没有模板的群系做昂贵的区块扩张。
        if (!force && TownIndex.validAt(level, biome, dim, 999).isEmpty()) {
            TownPlacement.lastReason = "no town template for biome " + biome;
            return null;
        }

        Optional<TownBoundingArea> found = TownPlacement.find(level, cx, cz, force);
        if (found.isEmpty()) {
            AwrMod.LOGGER.debug("[AWR-TOWNS] try {} rejected by placement (biome={} territory={})",
                    cp, biome, territoryIdSafe(level, cp));
            return null;
        }
        TownBoundingArea area = found.get();

        WorldgenData.TerritoryState territory;
        if (force) {
            territory = new WorldgenData.TerritoryState("force", "generic");
        } else {
            Optional<WorldgenData.TerritoryState> t = TerritoryManager.get(level, cp.x, cp.z);
            if (t.isEmpty()) {
                return null;
            }
            territory = t.get();
        }

        TownIndex.Town town = forced;
        if (force && town != null
                && Math.min(area.chunkWidth(), area.chunkLength()) < town.minSize()) {
            TownPlacement.lastReason = "area=" + area.chunkWidth() + "x" + area.chunkLength()
                    + " smaller than forced template minSize=" + town.minSize();
            return null;
        }
        if (town == null) {
            int minArea = Math.min(area.chunkWidth(), area.chunkLength());
            List<TownIndex.Town> candidates = new ArrayList<>();
            for (TownIndex.Town t : TownIndex.validAt(level, biome, dim, minArea)) {
                if (!t.isTerritoryValid(territory.name)) {
                    continue;
                }
                if (!force && territory.remaining() <= t.clusterValue()) {
                    continue;
                }
                candidates.add(t);
            }
            if (candidates.isEmpty()) {
                TownPlacement.lastReason = "area=" + area.chunkWidth() + "x" + area.chunkLength()
                        + " too small / no template for " + biome;
                if (!force) {
                    AwrMod.LOGGER.debug("[AWR-TOWNS] skip {} reason=no-template biome={} dim={}",
                            cp, biome, dim);
                }
                return null;
            }
            int total = 0;
            for (TownIndex.Town t : candidates) {
                total += Math.max(1, t.selectionWeight());
            }
            int roll = level.random.nextInt(total);
            for (TownIndex.Town t : candidates) {
                roll -= Math.max(1, t.selectionWeight());
                if (roll < 0) {
                    town = t;
                    break;
                }
            }
            if (town == null) {
                town = candidates.get(candidates.size() - 1);
            }
        }

        if (area.chunkWidth() - 1 > town.maxSize()) {
            area.chunkMaxX = area.chunkMinX + town.maxSize();
        }
        if (area.chunkLength() - 1 > town.maxSize()) {
            area.chunkMaxZ = area.chunkMinZ + town.maxSize();
        }

        StructureBB townBB = new StructureBB(area.blockMinX(), area.surfaceY(), area.blockMinZ(),
                area.blockMaxX(), area.surfaceY() + 20, area.blockMaxZ());
        WorldgenData data = WorldgenData.get(level);
        // 原版把城镇作为一条巨大的 StructureEntry 放进 StructureMap，参与集群/重叠检查。
        data.addStructure(townBB, town.name(), town.clusterValue());
        data.addTown(townBB);
        if (town.preventNaturalHostileSpawns()) {
            data.addProtectedRegion(townBB);
        }
        if (!"force".equals(territory.id)) {
            data.addClusterValue(territory.id, town.clusterValue());
        }
        data.townJobs.addLast(new TownJob(level, area, town));
        AwrMod.LOGGER.info("[AWR-TOWNS] queued {} ({} / {}) at {} chunks={}x{} surfaceY={} biome={} force={}",
                town.name(), town.faction(), town.territory(), new BlockPos(cx, surface, cz),
                area.chunkWidth(), area.chunkLength(), surface, biome, force);
        return town;
    }

    private static String territoryIdSafe(ServerLevel level, ChunkPos cp) {
        String id = WorldgenData.get(level).ownedTerritory(ChunkPos.asLong(cp.x, cp.z));
        return id == null ? "-" : id;
    }
}
