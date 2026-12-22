package com.dsh.awr.territory;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;

import java.util.UUID;

/**
 * 一块领地。领地的中心就是王国核心所在的位置 —— 核心同时是「划定范围」和「袭击目标点」。
 */
public final class TerritoryClaim {

    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 8;

    private final BlockPos corePos;
    private final UUID owner;
    private String ownerName;
    private int radiusChunks;

    public TerritoryClaim(BlockPos corePos, UUID owner, String ownerName, int radiusChunks) {
        this.corePos = corePos.immutable();
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
        this.radiusChunks = clamp(radiusChunks);
    }

    public static int clamp(int radius) {
        return Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
    }

    public BlockPos corePos() {
        return corePos;
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwnerName(String name) {
        this.ownerName = name == null ? "" : name;
    }

    public int radiusChunks() {
        return radiusChunks;
    }

    public void setRadiusChunks(int radius) {
        this.radiusChunks = clamp(radius);
    }

    public ChunkPos centerChunk() {
        return new ChunkPos(corePos);
    }

    /** 领地覆盖的区块范围内（含端点）的最小/最大区块坐标。 */
    public int minChunkX() {
        return centerChunk().x - radiusChunks;
    }

    public int maxChunkX() {
        return centerChunk().x + radiusChunks;
    }

    public int minChunkZ() {
        return centerChunk().z - radiusChunks;
    }

    public int maxChunkZ() {
        return centerChunk().z + radiusChunks;
    }

    public int chunkCount() {
        int side = radiusChunks * 2 + 1;
        return side * side;
    }

    /** 是否包含某个方块坐标（按区块判定，边界含）。 */
    public boolean contains(BlockPos pos) {
        ChunkPos cp = new ChunkPos(pos);
        return cp.x >= minChunkX() && cp.x <= maxChunkX() && cp.z >= minChunkZ() && cp.z <= maxChunkZ();
    }

    /** 两块领地是否重叠（含「只隔一格」不算重叠，严格按区块范围求交）。 */
    public boolean overlaps(int otherRadius, BlockPos otherCore) {
        ChunkPos oc = new ChunkPos(otherCore);
        int ominX = oc.x - otherRadius;
        int omaxX = oc.x + otherRadius;
        int ominZ = oc.z - otherRadius;
        int omaxZ = oc.z + otherRadius;
        return ominX <= maxChunkX() && omaxX >= minChunkX() && ominZ <= maxChunkZ() && omaxZ >= minChunkZ();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Core", corePos.asLong());
        tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putInt("Radius", radiusChunks);
        return tag;
    }

    public static TerritoryClaim load(CompoundTag tag) {
        return new TerritoryClaim(
                BlockPos.of(tag.getLong("Core")),
                tag.hasUUID("Owner") ? tag.getUUID("Owner") : new UUID(0L, 0L),
                tag.getString("OwnerName"),
                tag.getInt("Radius"));
    }
}
