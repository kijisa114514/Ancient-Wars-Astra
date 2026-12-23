package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 普通结构世界生成。逐行对应原版 {@code WorldStructureGenerator}：
 *
 * <ul>
 *   <li>区块必须属于领地；</li>
 *   <li>出生点 400 格保护；</li>
 *   <li>{@code 0.075 × 领地倍率} 触发；</li>
 *   <li>先 roll，再用区块种子重置 rng，取 x/z/朝向；</li>
 *   <li>模板候选 = 领地 ∪ generic ∩ 群系，按 selectionWeight 加权；</li>
 *   <li>BB 外扩重叠、150/30 集群、城镇 BB 交集、25 格最小间距；</li>
 *   <li>校验通过后登记并建造。</li>
 * </ul>
 */
@EventBusSubscriber(modid = AwrMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class WorldgenHandler {
    public static final float CHANCE = 0.075F;
    public static final int SPAWN_PROTECTION = 400;
    public static final int MAX_DISTANCE_WITHIN_CLUSTER = 150;
    public static final int CLUSTER_MIN_DISTANCE = 30;

    /** 1.12 {@code EnumFacing.HORIZONTALS} 的顺序。 */
    private static final Direction[] HORIZONTALS = {
            Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST
    };

    private static volatile boolean paused;

    @SubscribeEvent
    public static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        paused = false;
        TemplateData.clearCache();
    }

    private WorldgenHandler() {
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!WorldgenSettings.enableWorldGen() || !WorldgenSettings.enableStructureGeneration()) {
            return;
        }
        var pending = WorldgenData.get(level).structureQueue;
        if (pending.size() >= 2048) {
            return;
        }
        ChunkPos cp = event.getChunk().getPos();
        BlockPos spawn = level.getSharedSpawnPos();
        // 1.12 用 chunkX*16 / chunkZ*16（区块最小角），不是区块中心。
        double dx = cp.getMinBlockX() - (double) spawn.getX();
        double dz = cp.getMinBlockZ() - (double) spawn.getZ();
        int protection = WorldgenSettings.spawnProtectionRange();
        if (dx * dx + dz * dz < (double) protection * protection) {
            return;
        }
        pending.add(new WorldgenData.Candidate(cp,level.getGameTime()+25));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            process(level);
        }
    }

    private static void process(ServerLevel level) {
        var pending = WorldgenData.get(level).structureQueue;
        if (paused || !WorldgenSettings.enableWorldGen()
                || !WorldgenSettings.enableStructureGeneration()) {
            return;
        }
        long deadline = System.nanoTime() + 5_000_000L;
        if (StructureBuild.advance(level,WorldgenData.get(level),deadline)) return;
        int attempts = 0;
        while (attempts < 32 && !pending.isEmpty() && System.nanoTime() < deadline) {
            var candidate=pending.peek();
            if(candidate==null || candidate.ready()>level.getGameTime())break;
            pending.poll();
            ChunkPos pos=candidate.pos();
            attempts++;
            try {
                float roll=level.random.nextFloat();
                if(roll>=WorldgenSettings.randomGenerationChance()*TerritorySettings.maxChanceMultiplier()
                        || !level.hasChunk(pos.x,pos.z)) continue;
                Optional<WorldgenData.TerritoryState> territory =
                        TerritoryManager.get(level, pos.x, pos.z);
                if (territory.isEmpty()) {
                    continue;
                }
                float multiplier = TerritorySettings.get(territory.get().name)
                        .structureGenerationChanceMultiplier();
                if (roll
                        < WorldgenSettings.randomGenerationChance() * multiplier) {
                    if (generateAt(level, pos.x, pos.z, territory.get(), false)!=null) break;
                }
            } catch (Exception e) {
                AwrMod.LOGGER.error("[AWR-WORLDGEN] failed at chunk {}", pos, e);
            }
        }
    }

    /** 调试：暂停自然普通结构生成（不影响命令强放与城镇）。 */
    public static boolean togglePaused() {
        paused = !paused;
        return paused;
    }

    public static boolean paused() {
        return paused;
    }

    /** 命令入口：强制/非强制在指定区块生成一次。 */
    public static WorldgenIndex.Entry tryPlace(ServerLevel level, ChunkPos cp, boolean force) {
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
        return generateAt(level, cp.x, cp.z, territory, force);
    }

    private static WorldgenIndex.Entry generateAt(ServerLevel level, int chunkX, int chunkZ,
                                                  WorldgenData.TerritoryState territory, boolean force) {
        long seed = (((long) chunkX) << 32) | (((long) chunkZ) & 0xFFFFFFFFL);
        RandomSource rng = RandomSource.create(seed);
        int x = chunkX * 16 + rng.nextInt(16);
        int z = chunkZ * 16 + rng.nextInt(16);
        int y = HeightTool.targetY(level, x, z, false) + 1;
        if (y <= level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
            return null;
        }
        Direction face = HORIZONTALS[rng.nextInt(4)];

        String biome = level.getBiome(new BlockPos(x, y, z)).unwrapKey()
                .map(k -> k.location().toString()).orElse("");
        WorldgenData data = WorldgenData.get(level);
        WorldgenIndex.Entry entry = select(level, rng, data, territory, biome, x, y, z, face, force);
        if (entry == null) {
            AwrMod.LOGGER.debug("[AWR-WORLDGEN] no candidate at chunk {},{} biome={} force={} territory={}",
                    chunkX, chunkZ, biome, force, territory.id);
            return null;
        }
        ResourceLocation id = ResourceLocation.parse("awr:" + entry.id());
        StructureTemplate template = level.getStructureManager().get(id).orElse(null);
        if (template == null) {
            AwrMod.LOGGER.warn("[AWR-WORLDGEN] missing template {}", id);
            return null;
        }

        Vec3i offset = new Vec3i(entry.ox(), entry.oy(), entry.oz());
        StructureBB bb = new StructureBB(new BlockPos(x, y, z), face, template.getSize(), offset);
        StructureValidators.Validator validator = StructureValidators.Validator.of(entry);
        int adjustedY = validator.adjustedSpawnY(level, x, y, z, face, entry, bb);
        if (adjustedY != y) {
            bb.add(0, adjustedY - y, 0);
            y = adjustedY;
        }

        if (!force) {
            if (!checkPlacement(level, data, bb, template, entry, rng, x, z)) {
                return null;
            }
        }
        if (!force && !validator.validatePlacement(level, x, y, z, face, bb, entry, template)) {
            return null;
        }

        int turns = Rot.turnsForFace(face);
        try {
            TemplateData.bind(template,entry.id());
            validator.preGeneration(level, bb, face, entry, template);
            StructureWriter.BlockStateMapper mapper = entry.blockSwap()
                    ? state -> BlockSwap.map(state, biome) : null;
            int placed = -1;
            if (!force && (long)entry.sx()*entry.sy()*entry.sz()>=32768) {
                data.builds.add(new StructureBuild(entry.id(),bb,turns,biome));
            } else {
                placed = StructureWriter.place(level, template, bb, turns, entry.preserveBlocks(),
                        pos -> validator.clear(level, pos, bb, entry), mapper);
                validator.postGeneration(level, bb, entry, template);
                if (placed > 0) VehicleSlots.place(level, entry.id(), bb, turns);
            }

            data.addStructure(bb, entry.id(), entry.clusterValue());
            if (entry.preventNaturalHostileSpawns()) {
                data.addProtectedRegion(bb);
            }
            if (entry.unique()) {
                data.markUnique(entry.id());
            }
            if (!"force".equals(territory.id)) {
                data.addClusterValue(territory.id, entry.clusterValue());
            }
            AwrMod.LOGGER.info("[AWR-WORLDGEN] {} {} ({} / {}) at {} bb={} face={} blocks={} biome={} force={}",
                    placed<0?"queued":"placed", entry.id(), entry.territory(), entry.type(), new BlockPos(x, y, z), bb, face, placed, biome, force);
            return entry;
        } catch (Exception e) {
            AwrMod.LOGGER.error("[AWR-WORLDGEN] build failed for {} at {}", entry.id(), bb, e);
            return null;
        }
    }

    /**
     * 原版 {@code attemptStructureGenerationAt} 的放置前检查：
     * BB 外扩重叠、150/30 集群、城镇 BB 交集。
     */
    static boolean loaded(ServerLevel level,StructureBB area){
        for(int cx=(area.min.getX()-4)>>4;cx<=(area.max.getX()+4)>>4;cx++)
            for(int cz=(area.min.getZ()-4)>>4;cz<=(area.max.getZ()+4)>>4;cz++)
                if(!level.hasChunk(cx,cz))return false;
        return true;
    }

    private static boolean checkPlacement(ServerLevel level, WorldgenData data, StructureBB bb,
                                          StructureTemplate template, WorldgenIndex.Entry entry,
                                          RandomSource rng, int x, int z) {
        int size = (Math.max(bb.getXSize(), bb.getZSize()) / 16) + 3;
        List<WorldgenData.StructureEntry> nearby = data.entriesNear(x, z, size, true);
        StructureBB withBorder = bb.copy().expand(entry.border(), 0, entry.border());
        double maxDistance = 0;
        for (WorldgenData.StructureEntry other : nearby) {
            if (withBorder.intersects(other.bb())) {
                return false;
            }
            double dist = bb.distanceTo(other.bb());
            if (dist < MAX_DISTANCE_WITHIN_CLUSTER && dist > maxDistance) {
                maxDistance = dist;
            }
        }
        // 原版把城镇也作为一条 StructureEntry 放进 StructureMap，因此城镇参与 150/30 集群距离。
        for (StructureBB town : data.towns()) {
            double dist = bb.distanceTo(town);
            if (dist < MAX_DISTANCE_WITHIN_CLUSTER && dist > maxDistance) {
                maxDistance = dist;
            }
        }
        if (maxDistance > CLUSTER_MIN_DISTANCE
                && rng.nextFloat() * (MAX_DISTANCE_WITHIN_CLUSTER - maxDistance) > CLUSTER_MIN_DISTANCE) {
            return false;
        }
        return !data.intersectsTown(bb);
    }

    private static WorldgenIndex.Entry select(ServerLevel level, RandomSource rng, WorldgenData data,
                                              WorldgenData.TerritoryState territory, String biome,
                                              int x, int y, int z, Direction face, boolean force) {
        List<WorldgenIndex.Entry> candidates = WorldgenIndex.candidates(territory.name, biome);
        if (candidates.isEmpty() && force) {
            candidates = new ArrayList<>(WorldgenIndex.all());
        }
        if (candidates.isEmpty()) {
            return null;
        }

        int duplicateSearchDistance = 0;
        for (WorldgenIndex.Entry e : candidates) {
            duplicateSearchDistance = Math.max(duplicateSearchDistance, e.minDuplicateDistance());
        }
        List<WorldgenData.StructureEntry> nearby = data.entriesNear(
                x, z, Math.max(1, duplicateSearchDistance / 16));
        Map<String, Integer> distances = new java.util.HashMap<>();
        for (WorldgenData.StructureEntry s : nearby) {
            int dx = s.bb().getCenterX() - x;
            int dz = s.bb().getCenterZ() - z;
            int d = (int) Math.sqrt((float) dx * dx + (float) dz * dz);
            distances.merge(s.name(), d, Math::min);
        }

        int dim = StructureValidators.dimensionId(level);
        boolean river = level.getBiome(new BlockPos(x, y, z)).is(BiomeTags.IS_RIVER);
        double maxCenterDistSq = TerritorySettings.maxCenterDistanceSq(territory.name);
        List<WorldgenIndex.Entry> trimmed = new ArrayList<>();
        int totalWeight = 0;
        List<Integer> weights = new ArrayList<>();

        for (WorldgenIndex.Entry e : candidates) {
            if (!force) {
                if (river && !allowsRiver(e)) {
                    continue;
                }
                boolean dimListed = e.dimensions().contains(dim);
                if (e.dimensionWhiteList() != dimListed) {
                    continue;
                }
                if (e.unique() && data.isUniqueGenerated(e.id())) {
                    continue;
                }
                if (e.clusterValue() > territory.remaining()) {
                    continue;
                }
                Integer d = distances.get(e.id());
                if (d != null && d < e.minDuplicateDistance()) {
                    continue;
                }
                // Never synchronously generate neighbouring terrain just to validate a candidate.
                StructureBB area = new StructureBB(new BlockPos(x,y,z),face,
                        new Vec3i(e.sx(),e.sy(),e.sz()),new Vec3i(e.ox(),e.oy(),e.oz()));
                int margin=e.border()>0?Math.min(20,Math.max(e.sx(),e.sz())/8):0;
                if(!loaded(level,area.expand(margin,0,margin)))continue;
                StructureValidators.Validator validator = StructureValidators.Validator.of(e);
                // Entries carry their bounds and surface requirements. Decode NBT only
                // after the weighted selection, not for every candidate in the biome.
                if (!validator.shouldInclude(level, x, y, z, face, e)) {
                    continue;
                }
            }
            int weight = Math.max(1, e.selectionWeight());
            if (!force && e.clusterValue() > 50 && maxCenterDistSq > 0) {
                double ratio = territory.center.distSqr(new BlockPos(x, y, z)) / maxCenterDistSq;
                weight = Math.max(0, (int) (weight - ratio * weight));
            }
            if (weight <= 0) {
                continue;
            }
            trimmed.add(e);
            weights.add(weight);
            totalWeight += weight;
        }
        if (trimmed.isEmpty() || totalWeight <= 0) {
            AwrMod.LOGGER.debug("[AWR-WORLDGEN] selection empty at {},{} biome={} candidates={} force={}",
                    x, z, biome, candidates.size(), force);
            return null;
        }
        int roll = rng.nextInt(totalWeight);
        for (int i = 0; i < trimmed.size(); i++) {
            roll -= weights.get(i);
            if (roll < 0) {
                return trimmed.get(i);
            }
        }
        return trimmed.get(trimmed.size() - 1);
    }

    private static boolean allowsRiver(WorldgenIndex.Entry entry) {
        if (!entry.biomeWhiteList()) {
            return false;
        }
        for (String biome : entry.biomes()) {
            if (biome.contains("river")) {
                return true;
            }
        }
        return false;
    }
}
