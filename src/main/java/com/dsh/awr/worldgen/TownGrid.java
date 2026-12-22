package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * 原版 {@code TownPartQuadrant / TownPartBlock / TownPartPlot} 的 1.21 移植。
 * 仅负责几何划分与道路边标记，不接触世界。
 */
public final class TownGrid {
    private TownGrid() {
    }

    public static final class Plot {
        public StructureBB bb;
        public final boolean[] road = new boolean[4]; // N,E,S,W via Direction.get2DDataValue
        public boolean closed;
        public boolean skipped;
        public final Block block;
        public int minX;
        public int minZ;
        public int maxX;
        public int maxZ;

        Plot(Block block, StructureBB bb, int x, int z) {
            this.block = block;
            this.bb = bb;
            this.minX = x;
            this.minZ = z;
            this.maxX = x;
            this.maxZ = z;
        }

        public int width() {
            return bb.getXSize();
        }

        public int length() {
            return bb.getZSize();
        }

        public boolean hasRoad(Direction d) {
            return road[d.get2DDataValue()];
        }

        public boolean hasRoadBorder() {
            for (boolean b : road) {
                if (b) {
                    return true;
                }
            }
            return false;
        }

        public void markClosed() {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Plot p = block.plot(x, z);
                    if (p != null) {
                        p.closed = true;
                    }
                }
            }
        }

        public boolean expand(int width, int length) {
            int sx = minX;
            int sz = minZ;
            int ex = maxX;
            int ez = maxZ;
            StructureBB old = bb;
            while (width() < width) {
                if (!expandEast() && !expandWest()) {
                    restore(old, sx, sz, ex, ez);
                    return false;
                }
            }
            while (length() < length) {
                if (!expandNorth() && !expandSouth()) {
                    restore(old, sx, sz, ex, ez);
                    return false;
                }
            }
            return true;
        }

        private void restore(StructureBB old, int sx, int sz, int ex, int ez) {
            bb = old;
            minX = sx;
            minZ = sz;
            maxX = ex;
            maxZ = ez;
        }

        private boolean expandEast() {
            if (maxX + 1 >= block.plotWidth) {
                return false;
            }
            for (int z = minZ; z <= maxZ; z++) {
                Plot p = block.plot(maxX + 1, z);
                if (p == null || p.closed) {
                    return false;
                }
            }
            maxX++;
            Plot p = block.plot(maxX, minZ);
            bb = new StructureBB(new BlockPos(bb.min.getX(), bb.min.getY(), bb.min.getZ()), p.bb.max);
            return true;
        }

        private boolean expandWest() {
            if (minX <= 0) {
                return false;
            }
            for (int z = minZ; z <= maxZ; z++) {
                Plot p = block.plot(minX - 1, z);
                if (p == null || p.closed) {
                    return false;
                }
            }
            minX--;
            Plot p = block.plot(minX, minZ);
            bb = new StructureBB(p.bb.min, new BlockPos(bb.max.getX(), bb.max.getY(), bb.max.getZ()));
            return true;
        }

        private boolean expandNorth() {
            if (minZ <= 0) {
                return false;
            }
            for (int x = minX; x <= maxX; x++) {
                Plot p = block.plot(x, minZ - 1);
                if (p == null || p.closed) {
                    return false;
                }
            }
            minZ--;
            Plot p = block.plot(minX, minZ);
            bb = new StructureBB(new BlockPos(bb.min.getX(), bb.min.getY(), p.bb.min.getZ()), bb.max);
            return true;
        }

        private boolean expandSouth() {
            if (maxZ + 1 >= block.plotLength) {
                return false;
            }
            for (int x = minX; x <= maxX; x++) {
                Plot p = block.plot(x, maxZ + 1);
                if (p == null || p.closed) {
                    return false;
                }
            }
            maxZ++;
            Plot p = block.plot(minX, maxZ);
            bb = new StructureBB(bb.min, new BlockPos(bb.max.getX(), bb.max.getY(), p.bb.max.getZ()));
            return true;
        }
    }

    public static final class Block {
        public final Quadrant quadrant;
        public final StructureBB bb;
        public final boolean[] road = new boolean[4];
        public final float distanceFromCenter;
        public final int gridX;
        public final int gridZ;
        public int plotWidth;
        public int plotLength;
        private Plot[] plots;

        Block(Quadrant quadrant, StructureBB bb, int gridX, int gridZ, boolean[] road, float dist) {
            this.quadrant = quadrant;
            this.bb = bb;
            this.gridX = gridX;
            this.gridZ = gridZ;
            System.arraycopy(road, 0, this.road, 0, 4);
            this.distanceFromCenter = dist;
        }

        public boolean hasRoad(Direction d) {
            return road[d.get2DDataValue()];
        }

        public void subdivide(int plotSize) {
            int xWidth = bb.getXSize();
            int zLength = bb.getZSize();
            int xDivs = (xWidth + plotSize - 1) / plotSize;
            int zDivs = (zLength + plotSize - 1) / plotSize;
            plotWidth = xDivs;
            plotLength = zDivs;
            plots = new Plot[xDivs * zDivs];

            int xStart = quadrant.west ? bb.max.getX() : bb.min.getX();
            int widthToUse = xWidth;
            for (int x = 0; x < xDivs; x++) {
                int xSize = Math.min(widthToUse, plotSize);
                int xEnd = xStart + quadrant.xDir * (xSize - 1);
                int xIndex = quadrant.west ? (xDivs - 1) - x : x;

                int zStart = quadrant.north ? bb.max.getZ() : bb.min.getZ();
                int lengthToUse = zLength;
                for (int z = 0; z < zDivs; z++) {
                    int zSize = Math.min(lengthToUse, plotSize);
                    int zEnd = zStart + quadrant.zDir * (zSize - 1);
                    int zIndex = quadrant.north ? (zDivs - 1) - z : z;

                    Plot plot = new Plot(this, new StructureBB(
                            new BlockPos(xStart, bb.min.getY(), zStart),
                            new BlockPos(xEnd, bb.max.getY(), zEnd)), xIndex, zIndex);
                    plot.road[Direction.NORTH.get2DDataValue()] = road[Direction.NORTH.get2DDataValue()] && zIndex == 0;
                    plot.road[Direction.SOUTH.get2DDataValue()] = road[Direction.SOUTH.get2DDataValue()] && zIndex == zDivs - 1;
                    plot.road[Direction.WEST.get2DDataValue()] = road[Direction.WEST.get2DDataValue()] && xIndex == 0;
                    plot.road[Direction.EAST.get2DDataValue()] = road[Direction.EAST.get2DDataValue()] && xIndex == xDivs - 1;
                    setPlot(plot, xIndex, zIndex);

                    lengthToUse -= plotSize;
                    zStart = zEnd + quadrant.zDir;
                }
                widthToUse -= plotSize;
                xStart = xEnd + quadrant.xDir;
            }
        }

        private void setPlot(Plot p, int x, int z) {
            plots[z * plotWidth + x] = p;
        }

        public Plot plot(int x, int z) {
            if (x < 0 || z < 0 || x >= plotWidth || z >= plotLength) {
                return null;
            }
            return plots[z * plotWidth + x];
        }

        public List<Plot> plots() {
            List<Plot> out = new ArrayList<>();
            for (Plot p : plots) {
                if (p != null) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    public static final class Quadrant {
        public final StructureBB bb;
        public final boolean west;
        public final boolean east;
        public final boolean north;
        public final boolean south;
        public final int xDir;
        public final int zDir;
        public final boolean gridRoads;
        public final List<Block> blocks = new ArrayList<>();
        public int xDivs;
        public int zDivs;

        public Quadrant(StructureBB bb, boolean west, boolean east, boolean north, boolean south,
                        boolean gridRoads) {
            this.bb = bb;
            this.west = west;
            this.east = east;
            this.north = north;
            this.south = south;
            this.xDir = west ? -1 : 1;
            this.zDir = north ? -1 : 1;
            this.gridRoads = gridRoads;
        }

        public void subdivide(int blockSize, int plotSize, TownGrid.TownCenter center) {
            int totalWidth = bb.max.getX() - bb.min.getX();
            int totalLength = bb.max.getZ() - bb.min.getZ();
            int widthToUse = totalWidth - 1;
            int lengthToUse = totalLength - 1;
            xDivs = 0;
            zDivs = 0;
            while (widthToUse > 0) {
                widthToUse -= blockSize;
                widthToUse -= 2;
                xDivs++;
            }
            while (lengthToUse > 0) {
                lengthToUse -= blockSize;
                lengthToUse -= 2;
                zDivs++;
            }

            int xStart;
            int zStart;
            int xSize;
            int zSize;
            int xEnd;
            int zEnd;
            int xIndex;
            int zIndex;
            widthToUse = totalWidth;
            xStart = west ? bb.max.getX() - 1 : bb.min.getX() + 1;
            for (int x = 0; x < xDivs; x++) {
                xSize = Math.min(widthToUse, blockSize);
                xEnd = xStart + xDir * (xSize - 1);
                xIndex = west ? (xDivs - 1) - x : x;

                zStart = north ? bb.max.getZ() - 1 : bb.min.getZ() + 1;
                lengthToUse = totalLength;
                for (int z = 0; z < zDivs; z++) {
                    zSize = Math.min(lengthToUse, blockSize);
                    zEnd = zStart + zDir * (zSize - 1);
                    zIndex = north ? (zDivs - 1) - z : z;

                    StructureBB sbb = new StructureBB(
                            new BlockPos(xStart, bb.min.getY(), zStart),
                            new BlockPos(xEnd, bb.max.getY(), zEnd));
                    boolean[] borders = gridRoads ? gridBorders(xIndex, zIndex)
                            : exteriorBorders(x, z);
                    float dist = (float) Math.sqrt(
                            Math.pow(sbb.getCenterX() - center.x, 2)
                                    + Math.pow(sbb.getCenterZ() - center.z, 2));
                    Block block = new Block(this, sbb, xIndex, zIndex, borders, dist);
                    blocks.add(block);
                    block.subdivide(plotSize);

                    lengthToUse -= blockSize + 2;
                    zStart = zEnd + zDir * 3;
                }
                widthToUse -= blockSize + 2;
                xStart = xEnd + xDir * 3;
            }
        }

        private boolean[] gridBorders(int x, int z) {
            boolean[] b = new boolean[4];
            if (north) {
                b[Direction.SOUTH.get2DDataValue()] = true;
                b[Direction.NORTH.get2DDataValue()] = z > 0;
            } else {
                b[Direction.NORTH.get2DDataValue()] = true;
                b[Direction.SOUTH.get2DDataValue()] = z < zDivs - 1;
            }
            if (west) {
                b[Direction.EAST.get2DDataValue()] = true;
                b[Direction.WEST.get2DDataValue()] = x > 0;
            } else {
                b[Direction.WEST.get2DDataValue()] = true;
                b[Direction.EAST.get2DDataValue()] = x < xDivs - 1;
            }
            return b;
        }

        private boolean[] exteriorBorders(int x, int z) {
            boolean[] b = new boolean[4];
            b[Direction.WEST.get2DDataValue()] = west && x == 0;
            b[Direction.EAST.get2DDataValue()] = east && x == 0;
            b[Direction.NORTH.get2DDataValue()] = north && z == 0;
            b[Direction.SOUTH.get2DDataValue()] = south && z == 0;
            return b;
        }
    }

    public record TownCenter(int x, int z) {
    }
}
