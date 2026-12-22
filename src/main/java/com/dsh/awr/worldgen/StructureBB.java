package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;

/** AW2 {@code StructureBB} 的 1.21 等价实现（min/max 均为闭区间）。 */
public final class StructureBB {
    public BlockPos min;
    public BlockPos max;

    public StructureBB(BlockPos min, BlockPos max) {
        this.min = new BlockPos(Math.min(min.getX(), max.getX()), Math.min(min.getY(), max.getY()),
                Math.min(min.getZ(), max.getZ()));
        this.max = new BlockPos(Math.max(min.getX(), max.getX()), Math.max(min.getY(), max.getY()),
                Math.max(min.getZ(), max.getZ()));
    }

    public StructureBB(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
    }

    /**
     * 与 1.12 {@code StructureBB(pos, face, size, offset)} 逐行一致：
     * 从“建造点击点”按模板偏移走两个对角，再取 min/max。
     */
    public StructureBB(BlockPos pos, Direction face, Vec3i size, Vec3i offset) {
        BlockPos c1 = pos.relative(face.getCounterClockWise(), offset.getX())
                .relative(face, offset.getZ())
                .above(-offset.getY());
        BlockPos c2 = c1.relative(face.getClockWise(), size.getX() - 1)
                .relative(face, -(size.getZ() - 1))
                .above(size.getY() - 1);
        this.min = new BlockPos(Math.min(c1.getX(), c2.getX()), Math.min(c1.getY(), c2.getY()),
                Math.min(c1.getZ(), c2.getZ()));
        this.max = new BlockPos(Math.max(c1.getX(), c2.getX()), Math.max(c1.getY(), c2.getY()),
                Math.max(c1.getZ(), c2.getZ()));
    }

    public int getXSize() {
        return max.getX() - min.getX() + 1;
    }

    public int getYSize() {
        return max.getY() - min.getY() + 1;
    }

    public int getZSize() {
        return max.getZ() - min.getZ() + 1;
    }

    public int getCenterX() {
        return min.getX() + (getXSize() / 2) - 1;
    }

    public int getCenterZ() {
        return min.getZ() + (getZSize() / 2) - 1;
    }

    public BlockPos getCenter() {
        return new BlockPos((min.getX() + max.getX()) / 2, (min.getY() + max.getY()) / 2,
                (min.getZ() + max.getZ()) / 2);
    }

    public StructureBB expand(int x, int y, int z) {
        min = min.subtract(new Vec3i(x, y, z));
        max = max.offset(x, y, z);
        return this;
    }

    public StructureBB add(int x, int y, int z) {
        min = min.offset(x, y, z);
        max = max.offset(x, y, z);
        return this;
    }

    public boolean intersects(StructureBB other) {
        return min.getX() <= other.max.getX() && max.getX() >= other.min.getX()
                && min.getY() <= other.max.getY() && max.getY() >= other.min.getY()
                && min.getZ() <= other.max.getZ() && max.getZ() >= other.min.getZ();
    }

    public boolean intersects(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return min.getX() <= maxX && max.getX() >= minX
                && min.getY() <= maxY && max.getY() >= minY
                && min.getZ() <= maxZ && max.getZ() >= minZ;
    }

    public double distanceTo(StructureBB other) {
        int dx = Math.abs(getCenterX() - other.getCenterX());
        int dz = Math.abs(getCenterZ() - other.getCenterZ());
        return Math.sqrt((double) dx * dx + (double) dz * dz);
    }

    public double distanceTo(int x, int z) {
        int dx = Math.max(0, Math.max(min.getX() - x, x - max.getX()));
        int dz = Math.max(0, Math.max(min.getZ() - z, z - max.getZ()));
        return Math.sqrt((double) dx * dx + (double) dz * dz);
    }

    /** 原版 TownMap.getClosestTown 用的是 BB 中心距离，不是边缘距离。 */
    public double centerDistanceTo(int x, int z) {
        double dx = (double) getCenterX() - x;
        double dz = (double) getCenterZ() - z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public boolean contains(int x, int y, int z) {
        return x >= min.getX() && x <= max.getX() && y >= min.getY() && y <= max.getY()
                && z >= min.getZ() && z <= max.getZ();
    }

    public StructureBB copy() {
        return new StructureBB(min, max);
    }

    @Override
    public String toString() {
        return min + " : " + max;
    }
}
