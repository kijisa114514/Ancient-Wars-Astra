package com.dsh.awr.garrison;

import com.dsh.awr.AwrMod;
import com.dsh.awr.block.UnitStationBlockEntity;
import com.dsh.awr.entity.FactionUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 势力驻守调度 v1：
 * 玩家靠近站位方块 -> 按站点 faction/role 生成小队 -> 玩家离开一段时间后清场。
 * 全局有单位上限，避免结构里上万个站点同时把服务器刷爆。
 */
public final class GarrisonService {
    public static final int SQUAD_SIZE = 2;
    public static final int MAX_LIVE_UNITS = 200;
    public static final int SPAWN_COOLDOWN_TICKS = 60;
    public static final int QUIET_TICKS_BEFORE_CLEAR = 240;
    public static final int CLEAR_SCAN_RADIUS = 96;

    private static final Map<ResourceKey<Level>, long[]> LIVE_CACHE = new ConcurrentHashMap<>();

    private GarrisonService() {
    }

    public static void once(ServerLevel level,BlockPos pos,UnitStationBlockEntity be){
        if(be.spent() || !be.once() || level.getBlockEntity(pos)!=be)return;
        if(liveCount(level)>=MAX_LIVE_UNITS){be.setGarrisonCooldown(60);return;}
        var guard=spawnUnit(level,pos,be);
        if(guard==null){be.setGarrisonCooldown(40);return;}
        be.consume();
        level.removeBlock(pos,false);
    }

    public static void tickStation(ServerLevel level, BlockPos pos, UnitStationBlockEntity be,
                                   @Nullable Player spawner, @Nullable Player presence) {
        if (be.faction().isBlank()) return;

        if (presence == null) {
            be.setQuietTicks(be.quietTicks() + 20);
            if (be.quietTicks() >= QUIET_TICKS_BEFORE_CLEAR && !be.unitIds().isEmpty()) {
                clearUnits(level, be);
            }
            return;
        }

        be.setQuietTicks(0);
        pruneDead(level, be);
        if (spawner == null) return;
        if (be.unitIds().size() >= SQUAD_SIZE) return;
        if (be.garrisonCooldown() > 0) {
            be.setGarrisonCooldown(Math.max(0, be.garrisonCooldown() - 20));
            return;
        }
        if (!FactionUnit.isCombatRole(be.role())) return;
        if (liveCount(level) >= MAX_LIVE_UNITS) return;

        FactionUnit unit = spawnUnit(level, pos, be);
        if (unit != null) {
            be.unitIds().add(unit.getUUID());
            be.setGarrisonCooldown(SPAWN_COOLDOWN_TICKS);
            be.setChanged();
        }
    }

    /** 命令用：无视小队上限，直接补 count 个。 */
    public static int spawnSquad(ServerLevel level, BlockPos pos, UnitStationBlockEntity be, int count) {
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            FactionUnit unit = spawnUnit(level, pos, be);
            if (unit == null) break;
            be.unitIds().add(unit.getUUID());
            spawned++;
        }
        if (spawned > 0) {
            be.setChanged();
        }
        return spawned;
    }

    @Nullable
    public static FactionUnit spawnUnit(ServerLevel level, BlockPos pos, UnitStationBlockEntity be) {
        EntityType<FactionUnit> type = AwrMod.FACTION_UNIT.get();
        FactionUnit unit = type.create(level);
        if (unit == null) return null;

        double x = pos.getX() + 0.5D + (level.random.nextDouble() - 0.5D) * 3.0D;
        double z = pos.getZ() + 0.5D + (level.random.nextDouble() - 0.5D) * 3.0D;
        double y = findSpawnY(level, BlockPos.containing(x, pos.getY(), z));
        if(be.once()){x=pos.getX()+.5;z=pos.getZ()+.5;y=pos.getY();}
        // Narrow guard posts often put the initial random point in a wall or over a ledge.
        boolean clear=false;
        for(int attempt=0;attempt<18;attempt++){
            if(attempt>0){
                x=pos.getX()+.5+level.random.nextInt(5)-2;
                z=pos.getZ()+.5+level.random.nextInt(5)-2;
                y=findSpawnY(level,BlockPos.containing(x,pos.getY(),z));
            }
            unit.moveTo(x,y,z,level.random.nextFloat()*360f,0);
            if(be.once() && (Math.abs(y-pos.getY())>1 || !level.getFluidState(unit.blockPosition()).isEmpty()))continue;
            if(level.noCollision(unit)&&!level.noCollision(unit,unit.getBoundingBox().move(0,-.1,0))
                &&level.getEntitiesOfClass(FactionUnit.class,unit.getBoundingBox()).isEmpty()){clear=true;break;}
        }
        if(!clear){be.setGarrisonCooldown(40);return null;}
        unit.configure(be.faction(), be.role(), be.mainhand(), pos, stationId(pos));
        if(be.once())unit.addTag("awr_once_guard");
        unit.setHealth(unit.getMaxHealth());
        if(!level.addFreshEntity(unit))return null;
        if (unit.isCavalryRole()) {
            unit.mountCavalry(level);
        }
        long[] snapshot=LIVE_CACHE.get(level.dimension());
        if(snapshot!=null) snapshot[1]++;
        return unit;
    }

    private static double findSpawnY(ServerLevel level, BlockPos around) {
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos feet = around.above(dy);
            BlockState below = level.getBlockState(feet.below());
            if (below.isSolid() && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                return feet.getY();
            }
        }
        return around.getY();
    }

    public static UUID stationId(BlockPos pos) {
        return UUID.nameUUIDFromBytes(("awr-station:" + pos.asLong()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static void pruneDead(ServerLevel level, UnitStationBlockEntity be) {
        List<UUID> ids = be.unitIds();
        boolean changed = ids.removeIf(id -> {
            Entity e = level.getEntity(id);
            return !(e instanceof FactionUnit unit) || !unit.isAlive();
        });
        if (changed) be.setChanged();
    }

    public static int clearUnits(ServerLevel level, UnitStationBlockEntity be) {
        int removed = 0;
        for (UUID id : List.copyOf(be.unitIds())) {
            Entity e = level.getEntity(id);
            if (e instanceof FactionUnit unit) {
                unit.discard();
                removed++;
            }
        }
        be.unitIds().clear();
        be.setChanged();
        return removed;
    }

    public static int clearNear(ServerLevel level, BlockPos center, int radius) {
        AABB box = new AABB(center).inflate(radius);
        int removed = 0;
        for (FactionUnit unit : level.getEntitiesOfClass(FactionUnit.class, box)) {
            unit.discard();
            removed++;
        }
        invalidateLiveCache(level);
        return removed;
    }

    public static int liveCount(ServerLevel level) {
        long now = level.getGameTime();
        long[] cached = LIVE_CACHE.get(level.dimension());
        if (cached != null && now>=cached[0] && now - cached[0] < 20L) {
            return (int) cached[1];
        }
        int count = 0;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof FactionUnit) count++;
        }
        LIVE_CACHE.put(level.dimension(), new long[]{now, count});
        return count;
    }

    private static void invalidateLiveCache(ServerLevel level) {
        LIVE_CACHE.remove(level.dimension());
    }

    public static void unload(ServerLevel level) {
        LIVE_CACHE.remove(level.dimension());
    }
}
