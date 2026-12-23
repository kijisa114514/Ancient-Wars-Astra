package com.dsh.awr.core;


import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * 王国核心的「宏观扫描」：把领地里的我方 NPC 和工作方块捞出来。
 *
 * <p>扫描只在服务端做，结果缓存 40 tick（2 秒）；工作方块是**按区块内的方块实体表**
 * 遍历的，不是逐格扫方块 —— 半径 8 就是 289 个区块、7 万多格，逐格扫会卡死。</p>
 */
public final class NpcRoster {

    /** 一个 NPC。 */
    public record Entry(UUID id, String name, String kind, double x, double y, double z,
                        float hp, float maxHp) {
    }

    /** 一个工作方块。 */
    public record Mark(BlockPos pos, String kind, String tool) {
    }

    private NpcRoster() {
    }

    public static List<Entry> scanNpcs(ServerLevel level, BlockPos core, int radiusChunks, UUID owner) {
        List<Entry> out = new ArrayList<>();
        if (owner == null) {
            return out;
        }
        int minX = (core.getX() >> 4) - radiusChunks;
        int maxX = (core.getX() >> 4) + radiusChunks;
        int minZ = (core.getZ() >> 4) - radiusChunks;
        int maxZ = (core.getZ() >> 4) + radiusChunks;
        AABB box = new AABB(minX * 16.0D, level.getMinBuildHeight(), minZ * 16.0D,
                (maxX + 1) * 16.0D, level.getMaxBuildHeight(), (maxZ + 1) * 16.0D);
        if(!(level.getBlockEntity(core) instanceof KingdomCoreBlockEntity k))return out;
        for (com.dsh.awr.entity.AwrWorkerEntity worker : level.getEntitiesOfClass(
                com.dsh.awr.entity.AwrWorkerEntity.class, box,
                w -> Outfits.belongs(w,k))) {
            out.add(new Entry(worker.getUUID(),
                    worker.getName().getString(),
                    (worker.readyForWork() ? "awr_worker_" : "awr_idler_")
                            + (worker.assignedSite() == null ? "idle" : "busy")+"_"+worker.tool(worker.getMainHandItem()),
                    worker.getX(), worker.getY(), worker.getZ(),
                    worker.getHealth(), worker.getMaxHealth()));
        }
        // 顺序稳定下来，界面下标才有意义
        for(var mob:level.getEntitiesOfClass(com.dsh.awr.entity.AwrCourierEntity.class,box,m->Outfits.belongs(m,k))){
            out.add(new Entry(mob.getUUID(),"信使 "+mob.capacity()+"格","courier",mob.getX(),mob.getY(),mob.getZ(),mob.getHealth(),mob.getMaxHealth()));
        }
        for(var unit:level.getEntitiesOfClass(com.dsh.awr.entity.FactionUnit.class,box,m->Outfits.belongs(m,k))){
            out.add(new Entry(unit.getUUID(),unit.getName().getString(),unit.engineer()?"engineer":"druid".equals(unit.getRole())?"combat_druid":com.dsh.awr.entity.Cavalry.bound(unit)?"cavalry":"combat",unit.getX(),unit.getY(),unit.getZ(),unit.getHealth(),unit.getMaxHealth()));
        }
        out.sort(Comparator.comparing(e -> e.id().toString()));
        return out;
    }

    public static List<Mark> scanWorksites(ServerLevel level, BlockPos core, int radiusChunks) {
        List<Mark> out = new ArrayList<>();
        int minX = (core.getX() >> 4) - radiusChunks;
        int maxX = (core.getX() >> 4) + radiusChunks;
        int minZ = (core.getZ() >> 4) - radiusChunks;
        int maxZ = (core.getZ() >> 4) + radiusChunks;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if(be instanceof com.dsh.awr.warehouse.WarehouseControlBlockEntity)out.add(new Mark(be.getBlockPos(),"DEPOT","镐"));
                    if (be instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity nativeSite) {
                        out.add(new Mark(be.getBlockPos().immutable(), "AWR_" + nativeSite.kind().name(),com.dsh.awr.entity.AwrWorkerEntity.required(nativeSite)));
                    }
                }
            }
        }
        return out;
    }

    /** 编成一行一条的纯文本，见 {@code S2CRosterPacket}。 */
    public static String encode(List<Entry> npcs, List<Mark> worksites) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : npcs) {
            sb.append("N|").append(e.id()).append('|')
                    .append(clean(e.name())).append('|')
                    .append(clean(e.kind())).append('|')
                    .append(Math.round(e.x())).append('|')
                    .append(Math.round(e.y())).append('|')
                    .append(Math.round(e.z())).append('|')
                    .append(Math.round(e.hp())).append('|')
                    .append(Math.round(e.maxHp())).append('\n');
        }
        for (Mark m : worksites) {
            if(m.kind().equals("DEPOT"))continue;
            sb.append("W|").append(clean(m.kind())).append('|')
                    .append(m.pos().getX()).append('|')
                    .append(m.pos().getY()).append('|')
                    .append(m.pos().getZ()).append('|').append(m.tool()).append('\n');
        }
        return sb.toString();
    }

    private static String clean(String text) {
        if (text == null || text.isEmpty()) {
            return "-";
        }
        return text.replace('|', '/').replace('\n', ' ');
    }
}
