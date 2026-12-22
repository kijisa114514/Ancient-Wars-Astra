package com.dsh.awr.territory;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 每个维度一份领地数据（{@link SavedData}），按王国核心的位置索引。
 *
 * <p>相比 AW2 的「领地旗帜右键圈地」，这里把领地做成服务端权威数据：
 * 客户端只负责显示，所有改动都走菜单按钮 → 服务端校验 → 同步。</p>
 */
public final class TerritoryManager extends SavedData {

    private static final String DATA_NAME = "awr_territory";

    private final Map<Long, TerritoryClaim> claims = new LinkedHashMap<>();

    public static TerritoryManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(TerritoryManager::new, TerritoryManager::load, null), DATA_NAME);
    }

    public Collection<TerritoryClaim> all() {
        return claims.values();
    }

    @Nullable
    public TerritoryClaim claimAtKey(long key) {
        return claims.get(key);
    }

    @Nullable
    public TerritoryClaim claimAt(BlockPos corePos) {
        return claims.get(corePos.asLong());
    }

    public Optional<TerritoryClaim> claimContaining(BlockPos pos) {
        for (TerritoryClaim claim : claims.values()) {
            if (claim.contains(pos)) {
                return Optional.of(claim);
            }
        }
        return Optional.empty();
    }

    /** 是否与已有领地重叠（{@code exclude} 用于「调整自己的半径」时跳过自己）。 */
    public boolean overlapsOthers(BlockPos corePos, int radius, @Nullable BlockPos exclude) {
        long excludeKey = exclude == null ? Long.MIN_VALUE : exclude.asLong();
        for (TerritoryClaim claim : claims.values()) {
            if (claim.corePos().asLong() == excludeKey) {
                continue;
            }
            if (claim.overlaps(radius, corePos)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public TerritoryClaim create(BlockPos corePos, UUID owner, String ownerName, int radius) {
        if (claims.containsKey(corePos.asLong())) {
            return null;
        }
        if (overlapsOthers(corePos, TerritoryClaim.clamp(radius), null)) {
            return null;
        }
        TerritoryClaim claim = new TerritoryClaim(corePos, owner, ownerName, radius);
        claims.put(corePos.asLong(), claim);
        setDirty();
        return claim;
    }

    public boolean remove(BlockPos corePos) {
        boolean removed = claims.remove(corePos.asLong()) != null;
        if (removed) {
            setDirty();
        }
        return removed;
    }

    /** 调整半径；与别人重叠则拒绝。 */
    public boolean setRadius(BlockPos corePos, int radius) {
        TerritoryClaim claim = claims.get(corePos.asLong());
        if (claim == null) {
            return false;
        }
        int clamped = TerritoryClaim.clamp(radius);
        if (clamped == claim.radiusChunks()) {
            return true;
        }
        if (overlapsOthers(corePos, clamped, corePos)) {
            return false;
        }
        claim.setRadiusChunks(clamped);
        setDirty();
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (TerritoryClaim claim : claims.values()) {
            list.add(claim.save());
        }
        tag.put("Claims", list);
        return tag;
    }

    public static TerritoryManager load(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        TerritoryManager manager = new TerritoryManager();
        ListTag list = tag.getList("Claims", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            TerritoryClaim claim = TerritoryClaim.load(list.getCompound(i));
            manager.claims.put(claim.corePos().asLong(), claim);
        }
        return manager;
    }
}
