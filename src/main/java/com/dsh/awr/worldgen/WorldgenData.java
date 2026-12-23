package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 原版 {@code StructureMap / TownMap / TerritoryData} 的合并持久化。
 *
 * <p>记录：普通结构 BB + 名称 + clusterValue、unique 名称、城镇 BB、领地归属与已消耗 cluster。</p>
 */
public class WorldgenData extends SavedData {
    public record StructureEntry(String name, StructureBB bb, int value, int cx, int cz) {
    }

    public static final class TerritoryState {
        public final String id;
        public final String name;
        public int totalClusterValue;
        public final Set<Long> chunks = new LinkedHashSet<>();
        public BlockPos center = BlockPos.ZERO;

        TerritoryState(String id, String name) {
            this.id = id;
            this.name = name;
        }

        public void recomputeCenter() {
            if (chunks.isEmpty()) {
                center = BlockPos.ZERO;
                return;
            }
            double sx = 0;
            double sz = 0;
            for (long c : chunks) {
                sx += (ChunkPos.getX(c) * 16 + 8.0D) / chunks.size();
                sz += (ChunkPos.getZ(c) * 16 + 8.0D) / chunks.size();
            }
            center = new BlockPos((int) sx, 1, (int) sz);
        }

        public int remaining() {
            float chunkValue = TerritorySettings.get(name).perChunkClusterValueMultiplier();
            return (int) (chunkValue * WorldgenSettings.chunkClusterValue() * chunks.size())
                    - totalClusterValue;
        }
    }

    private final List<StructureEntry> sites = new ArrayList<>();
    final Set<String> armedLayouts = new LinkedHashSet<>();
    private final Set<String> uniques = new LinkedHashSet<>();
    private final List<StructureBB> towns = new ArrayList<>();
    private final List<StructureBB> protectedRegions = new ArrayList<>();
    private final Map<Long, String> ownedChunks = new HashMap<>();
    private final Map<String, TerritoryState> territories = new HashMap<>();
    // Runtime work belongs to this dimension's SavedData instance only. These
    // queues must never be serialized or consumed by another integrated server.
    record Candidate(ChunkPos pos,long ready) {}
    final java.util.Queue<Candidate> structureQueue = new java.util.concurrent.ConcurrentLinkedQueue<>();
    final java.util.Queue<Candidate> townQueue = new java.util.concurrent.ConcurrentLinkedQueue<>();
    final java.util.Deque<StructureBuild> builds = new java.util.ArrayDeque<>();
    final java.util.Deque<TownJob> townJobs = new java.util.ArrayDeque<>();
    public boolean buildingAt(BlockPos pos) {
        for (var job:builds) if (job.bb().contains(pos.getX(),pos.getY(),pos.getZ())) return true;
        return false;
    }
    private int largestX;
    private int largestZ;

    public static WorldgenData get(ServerLevel level) {
        // 1.12 的 StructureMap/TownMap/TerritoryData 按维度分开存储；
        // 主世界沿用旧文件名以保留已有存档数据，其它维度各自一个 SavedData。
        String name = "awr_worldgen";
        if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            name += "_" + level.dimension().location().toString()
                    .replace(':', '_').replace('/', '_');
        }
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(WorldgenData::new, WorldgenData::load),
                name);
    }

    private static WorldgenData load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldgenData data = new WorldgenData();

        ListTag siteList = tag.getList("sites", Tag.TAG_COMPOUND);
        for (int i = 0; i < siteList.size(); i++) {
            CompoundTag e = siteList.getCompound(i);
            StructureBB bb;
            if (e.contains("min") && e.contains("max")) {
                bb = new StructureBB(readPos(e.getIntArray("min")), readPos(e.getIntArray("max")));
            } else {
                BlockPos p = new BlockPos(e.getInt("x"), e.getInt("y"), e.getInt("z"));
                bb = new StructureBB(p, p);
            }
            data.sites.add(new StructureEntry(e.getString("name"),
                    bb, e.getInt("value"), e.getInt("cx"), e.getInt("cz")));
        }

        ListTag jobs = tag.getList("structureBuilds",Tag.TAG_COMPOUND);
        for (int i=0;i<jobs.size();i++) data.builds.add(StructureBuild.load(jobs.getCompound(i)));
        ListTag armed = tag.getList("armedLayouts", Tag.TAG_STRING);
        for (int i=0;i<armed.size();i++) data.armedLayouts.add(armed.getString(i));
        ListTag uniqueList = tag.getList("uniques", Tag.TAG_STRING);
        for (int i = 0; i < uniqueList.size(); i++) {
            data.uniques.add(uniqueList.getString(i));
        }

        ListTag townList = tag.getList("towns", Tag.TAG_COMPOUND);
        for (int i = 0; i < townList.size(); i++) {
            CompoundTag e = townList.getCompound(i);
            if (e.contains("min") && e.contains("max")) {
                data.towns.add(new StructureBB(readPos(e.getIntArray("min")), readPos(e.getIntArray("max"))));
            } else {
                BlockPos p = new BlockPos(e.getInt("x"), e.getInt("y"), e.getInt("z"));
                data.towns.add(new StructureBB(p, p));
            }
        }

        ListTag terrList = tag.getList("territories", Tag.TAG_COMPOUND);
        for (int i = 0; i < terrList.size(); i++) {
            CompoundTag e = terrList.getCompound(i);
            TerritoryState t = new TerritoryState(e.getString("id"), e.getString("name"));
            t.totalClusterValue = e.getInt("cluster");
            for (long c : e.getLongArray("chunks")) {
                t.chunks.add(c);
            }
            t.recomputeCenter();
            data.territories.put(t.id, t);
        }

        ListTag owned = tag.getList("owned", Tag.TAG_COMPOUND);
        for (int i = 0; i < owned.size(); i++) {
            CompoundTag e = owned.getCompound(i);
            data.ownedChunks.put(e.getLong("c"), e.getString("t"));
        }
        data.largestX = tag.getInt("largestX");
        data.largestZ = tag.getInt("largestZ");
        ListTag protect = tag.getList("protected", Tag.TAG_COMPOUND);
        for (int i = 0; i < protect.size(); i++) {
            CompoundTag e = protect.getCompound(i);
            if (e.contains("min") && e.contains("max")) {
                data.protectedRegions.add(new StructureBB(readPos(e.getIntArray("min")), readPos(e.getIntArray("max"))));
            }
        }
        if (data.largestX <= 0 || data.largestZ <= 0) {
            for (StructureEntry s : data.sites) {
                data.trackLargest(s.bb());
            }
            for (StructureBB bb : data.towns) {
                data.trackLargest(bb);
            }
        }
        return data;
    }

    private static BlockPos readPos(int[] a) {
        return a.length >= 3 ? new BlockPos(a[0], a[1], a[2]) : BlockPos.ZERO;
    }

    private static int[] writePos(BlockPos p) {
        return new int[]{p.getX(), p.getY(), p.getZ()};
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag siteList = new ListTag();
        for (StructureEntry s : sites) {
            CompoundTag e = new CompoundTag();
            e.putString("name", s.name());
            e.putIntArray("min", writePos(s.bb().min));
            e.putIntArray("max", writePos(s.bb().max));
            e.putInt("value", s.value());
            e.putInt("cx", s.cx());
            e.putInt("cz", s.cz());
            siteList.add(e);
        }
        tag.put("sites", siteList);

        ListTag uniqueList = new ListTag();
        for (String u : uniques) {
            uniqueList.add(net.minecraft.nbt.StringTag.valueOf(u));
        }
        tag.put("uniques", uniqueList);
        ListTag jobs = new ListTag();
        for (var job : builds) jobs.add(job.save());
        tag.put("structureBuilds",jobs);
        ListTag armed = new ListTag();
        for (String key : armedLayouts) armed.add(net.minecraft.nbt.StringTag.valueOf(key));
        tag.put("armedLayouts",armed);

        ListTag townList = new ListTag();
        for (StructureBB bb : towns) {
            CompoundTag e = new CompoundTag();
            e.putIntArray("min", writePos(bb.min));
            e.putIntArray("max", writePos(bb.max));
            townList.add(e);
        }
        tag.put("towns", townList);

        ListTag terrList = new ListTag();
        for (TerritoryState t : territories.values()) {
            CompoundTag e = new CompoundTag();
            e.putString("id", t.id);
            e.putString("name", t.name);
            e.putInt("cluster", t.totalClusterValue);
            long[] chunks = new long[t.chunks.size()];
            int i = 0;
            for (long c : t.chunks) {
                chunks[i++] = c;
            }
            e.putLongArray("chunks", chunks);
            terrList.add(e);
        }
        tag.put("territories", terrList);

        ListTag owned = new ListTag();
        ownedChunks.forEach((c, id) -> {
            CompoundTag e = new CompoundTag();
            e.putLong("c", c);
            e.putString("t", id);
            owned.add(e);
        });
        tag.put("owned", owned);
        tag.putInt("largestX", largestX);
        tag.putInt("largestZ", largestZ);

        ListTag protect = new ListTag();
        for (StructureBB bb : protectedRegions) {
            CompoundTag e = new CompoundTag();
            e.putIntArray("min", writePos(bb.min));
            e.putIntArray("max", writePos(bb.max));
            protect.add(e);
        }
        tag.put("protected", protect);
        return tag;
    }

    public void addStructure(StructureBB bb, String name, int value) {
        sites.add(new StructureEntry(name, bb.copy(), value, bb.getCenterX() >> 4, bb.getCenterZ() >> 4));
        trackLargest(bb);
        setDirty();
    }

    public boolean isUniqueGenerated(String name) {
        return uniques.contains(name);
    }

    public void markUnique(String name) {
        uniques.add(name);
        setDirty();
    }

    public List<StructureEntry> entriesNear(int x, int z, int chunkRadius) {
        return entriesNear(x, z, chunkRadius, false);
    }

    public List<StructureEntry> entriesNear(int x, int z, int chunkRadius, boolean expandBySize) {
        List<StructureEntry> out = new ArrayList<>();
        int rx = chunkRadius + (expandBySize ? Math.max(0, largestX / 16) : 0);
        int rz = chunkRadius + (expandBySize ? Math.max(0, largestZ / 16) : 0);
        int bx = rx * 16;
        int bz = rz * 16;
        for (StructureEntry e : sites) {
            if (Math.abs(e.bb().getCenterX() - x) <= bx && Math.abs(e.bb().getCenterZ() - z) <= bz) {
                out.add(e);
            }
        }
        return out;
    }

    public List<StructureBB> towns() {
        return towns;
    }

    public void addTown(StructureBB bb) {
        towns.add(bb.copy());
        trackLargest(bb);
        setDirty();
    }

    public void addProtectedRegion(StructureBB bb) {
        protectedRegions.add(bb.copy());
        setDirty();
    }

    public boolean isProtected(BlockPos pos) {
        for (StructureBB bb : protectedRegions) {
            if (bb.contains(pos.getX(), pos.getY(), pos.getZ())) {
                return true;
            }
        }
        return false;
    }

    private void trackLargest(StructureBB bb) {
        largestX = Math.max(largestX, bb.getXSize());
        largestZ = Math.max(largestZ, bb.getZSize());
    }

    public double closestTownDistance(int x, int z) {
        double best = Double.MAX_VALUE;
        for (StructureBB bb : towns) {
            best = Math.min(best, bb.centerDistanceTo(x, z));
        }
        return best;
    }

    public boolean intersectsTown(StructureBB bb) {
        for (StructureBB t : towns) {
            if (bb.intersects(t)) {
                return true;
            }
        }
        return false;
    }

    public String ownedTerritory(long chunk) {
        return ownedChunks.get(chunk);
    }

    public TerritoryState territory(String id) {
        return territories.get(id);
    }

    public Set<String> territoryIds() {
        return territories.keySet();
    }

    public TerritoryState ensureTerritory(String id, String name) {
        TerritoryState t = territories.get(id);
        if (t == null) {
            t = new TerritoryState(id, name);
            territories.put(id, t);
        }
        return t;
    }

    public void ownChunk(long chunk, String territoryId) {
        ownedChunks.put(chunk, territoryId);
        TerritoryState t = territories.get(territoryId);
        if (t != null && t.chunks.add(chunk)) {
            t.recomputeCenter();
        }
        setDirty();
    }

    public void addClusterValue(String territoryId, int value) {
        TerritoryState t = territories.get(territoryId);
        if (t != null) {
            t.totalClusterValue += value;
            setDirty();
        }
    }

    public int structureCount() {
        return sites.size();
    }

    public int townCount() {
        return towns.size();
    }

    /** 兼容旧命令/日志。 */
    public int count() {
        return sites.size();
    }

    /** 调试命令 /awr gen reset：只清普通结构记录，不动城镇/领地。 */
    public void clear() {
        sites.clear();
        builds.clear();
        uniques.clear();
        setDirty();
    }
}
