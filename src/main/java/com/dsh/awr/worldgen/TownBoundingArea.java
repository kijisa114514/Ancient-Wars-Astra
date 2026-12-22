package com.dsh.awr.worldgen;

/** 原版 {@code TownBoundingArea} 的 1.21 移植。 */
public final class TownBoundingArea {
    private static final int BORDER_SIZE = 8;

    public int chunkMinX;
    public int chunkMaxX;
    public int chunkMinZ;
    public int chunkMaxZ;
    public int minY;
    public int maxY;
    public int wallSize = 3;
    public int exteriorSize = 0;

    public int chunkWidth() {
        return chunkMaxX - chunkMinX + 1;
    }

    public int chunkLength() {
        return chunkMaxZ - chunkMinZ + 1;
    }

    public int blockMinX() {
        return chunkMinX * 16;
    }

    public int blockMaxX() {
        return chunkMaxX * 16 + 15;
    }

    public int blockMinZ() {
        return chunkMinZ * 16;
    }

    public int blockMaxZ() {
        return chunkMaxZ * 16 + 15;
    }

    public int exteriorMinX() {
        return blockMinX() - 1 + BORDER_SIZE;
    }

    public int exteriorMaxX() {
        return blockMaxX() - 1 - BORDER_SIZE;
    }

    public int exteriorMinZ() {
        return blockMinZ() - 1 + BORDER_SIZE;
    }

    public int exteriorMaxZ() {
        return blockMaxZ() - 1 - BORDER_SIZE;
    }

    public int wallMinX() {
        return exteriorMinX() + exteriorSize * 16;
    }

    public int wallMaxX() {
        return exteriorMaxX() - exteriorSize * 16;
    }

    public int wallMinZ() {
        return exteriorMinZ() + exteriorSize * 16;
    }

    public int wallMaxZ() {
        return exteriorMaxZ() - exteriorSize * 16;
    }

    public int townMinX() {
        return wallMinX() + wallSize;
    }

    public int townMaxX() {
        return wallMaxX() - wallSize;
    }

    public int townMinZ() {
        return wallMinZ() + wallSize;
    }

    public int townMaxZ() {
        return wallMaxZ() - wallSize;
    }

    public int surfaceY() {
        return minY + 3;
    }

    public void setSurfaceY(int surfaceY) {
        int diff = surfaceY - surfaceY();
        minY += diff;
        maxY += diff;
    }

    public int centerX() {
        return (blockMinX() + blockMaxX()) / 2;
    }

    public int centerZ() {
        return (blockMinZ() + blockMaxZ()) / 2;
    }

    @Override
    public String toString() {
        return "TownArea[" + chunkMinX + "," + chunkMinZ + " .. " + chunkMaxX + "," + chunkMaxZ
                + " blocks " + blockMinX() + "," + blockMinZ() + " .. " + blockMaxX() + "," + blockMaxZ()
                + " y " + minY + ".." + maxY + "]";
    }
}
