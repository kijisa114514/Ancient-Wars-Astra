package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** 原版 Ground / Island / Water 三种结构校验与预生成。 */
public final class StructureValidators {
    private StructureValidators() {
    }

    public interface Validator {
        boolean shouldInclude(ServerLevel level, int x, int y, int z, Direction face,
                              WorldgenIndex.Entry entry);

        default int adjustedSpawnY(ServerLevel level, int x, int y, int z, Direction face,
                                   WorldgenIndex.Entry entry, StructureBB bb) {
            return y;
        }

        boolean validatePlacement(ServerLevel level, int x, int y, int z, Direction face,
                                  StructureBB bb, WorldgenIndex.Entry entry, StructureTemplate template);

        void preGeneration(ServerLevel level, StructureBB bb, Direction face,
                           WorldgenIndex.Entry entry, StructureTemplate template);

        default void postGeneration(ServerLevel level, StructureBB bb, WorldgenIndex.Entry entry,
                                    StructureTemplate template) {
        }

        void clear(ServerLevel level, BlockPos pos, StructureBB bb, WorldgenIndex.Entry entry);

        static Validator of(WorldgenIndex.Entry entry) {
            if (entry.isIsland()) {
                return new Island();
            }
            if (entry.isWater()) {
                return new Water();
            }
            return new Ground();
        }
    }

    private static boolean withinDimensions(WorldgenIndex.Entry e, int dim) {
        boolean listed = e.dimensions().contains(dim);
        return e.dimensionWhiteList() == listed;
    }

    public static int dimensionId(ServerLevel level) {
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            return 0;
        }
        if (level.dimension() == net.minecraft.world.level.Level.NETHER) {
            return -1;
        }
        if (level.dimension() == net.minecraft.world.level.Level.END) {
            return 1;
        }
        return level.dimension().location().toString().hashCode();
    }

    static final class Ground implements Validator {
        @Override
        public boolean shouldInclude(ServerLevel level, int x, int y, int z, Direction face,
                                     WorldgenIndex.Entry entry) {
            return withinDimensions(entry, dimensionId(level))
                    && HeightTool.isValidTarget(level.getBlockState(new BlockPos(x, y - 1, z)));
        }

        @Override
        public boolean validatePlacement(ServerLevel level, int x, int y, int z, Direction face,
                                         StructureBB bb, WorldgenIndex.Entry entry,
                                         StructureTemplate template) {
            if (y - entry.oy() <= level.getMinBuildHeight()) {
                return false;
            }
            if (y < entry.minGenerationHeight() || y > entry.maxGenerationHeight()) {
                return false;
            }
            int minY = bb.min.getY() - entry.fill() - 1
                    + (entry.border() > 0 ? entry.oy() : 0);
            int maxY = bb.min.getY() + entry.oy() + entry.leveling();
            return validateBorder(level, bb, minY, maxY, false, entry.border());
        }

        @Override
        public void preGeneration(ServerLevel level, StructureBB bb, Direction face,
                                  WorldgenIndex.Entry entry, StructureTemplate template) {
            if (entry.preserveBlocks()) {
                return;
            }
            if (entry.border() > 0) {
                int width = Math.min(Math.max(bb.getXSize(), bb.getZSize()) / 8, 20);
                int groundY = bb.min.getY() + entry.oy() - 1;
                int turns = Rot.turnsForFace(face);
                BorderSmoother.apply(level, bb, width, groundY,
                        p -> TemplateData.of(template).stateAtWorld(bb, turns, p),
                        p -> clear(level, p, bb, entry));
            }
            clearAbove(level, bb, entry, template);
            underFill(level, bb, entry);
        }

        @Override
        public void postGeneration(ServerLevel level, StructureBB bb, WorldgenIndex.Entry entry,
                                   StructureTemplate template) {
            // 原版 StructureBuilder.changeBiome：结构 BB 内、最上方方块为固体的列才替换。
            if (!entry.biomeReplacement().isBlank()) {
                BiomeReplacement.apply(level, bb, entry.biomeReplacement(), true);
            }
            // 原版 StructureValidatorGround.postGeneration：
            // canSnowAt(origin.up(), false) 成立时按 border 宽度补雪。
            if (Snow.coldAt(level, bb.min.above())) {
                int snow = Snow.sprinkle(level, bb, entry.border());
                if (snow > 0) {
                    AwrMod.LOGGER.info("[AWR-WORLDGEN] snow {} layers at {} border={}",
                            snow, bb, entry.border());
                }
            }
        }

        @Override
        public void clear(ServerLevel level, BlockPos pos, StructureBB bb, WorldgenIndex.Entry entry) {
            baseClear(level, pos, bb, entry);
        }
    }

    static final class Island implements Validator {
        @Override
        public boolean shouldInclude(ServerLevel level, int x, int y, int z, Direction face,
                                     WorldgenIndex.Entry entry) {
            int startY = y - 1;
            int groundY = HeightTool.targetY(level, x, z, true) + 1;
            int water = startY - groundY + 1;
            return water >= entry.minWaterDepth() && water <= entry.maxWaterDepth();
        }

        @Override
        public boolean validatePlacement(ServerLevel level, int x, int y, int z, Direction face,
                                         StructureBB bb, WorldgenIndex.Entry entry,
                                         StructureTemplate template) {
            int minY = y - entry.maxWaterDepth();
            int maxY = y - entry.minWaterDepth();
            return validateBorder(level, bb, minY, maxY, true, entry.border());
        }

        @Override
        public void preGeneration(ServerLevel level, StructureBB bb, Direction face,
                                  WorldgenIndex.Entry entry, StructureTemplate template) {
            underFill(level, bb, entry);
        }

        @Override
        public void clear(ServerLevel level, BlockPos pos, StructureBB bb, WorldgenIndex.Entry entry) {
            int maxWaterY = bb.min.getY() + entry.oy() - 1;
            if (pos.getY() <= maxWaterY) {
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), StructureWriter.WRITE_FLAGS);
            } else {
                baseClear(level, pos, bb, entry);
            }
        }
    }

    static final class Water implements Validator {
        @Override
        public boolean shouldInclude(ServerLevel level, int x, int y, int z, Direction face,
                                     WorldgenIndex.Entry entry) {
            BlockState below = level.getBlockState(new BlockPos(x, y - 1, z));
            return HeightTool.isLiquid(below);
        }

        @Override
        public boolean validatePlacement(ServerLevel level, int x, int y, int z, Direction face,
                                         StructureBB bb, WorldgenIndex.Entry entry,
                                         StructureTemplate template) {
            int minY = bb.min.getY() - entry.fill() - 1
                    + (entry.border() > 0 ? entry.oy() : 0);
            return validateBorder(level, bb, level.getMinBuildHeight(), minY, true, entry.border());
        }

        @Override
        public void preGeneration(ServerLevel level, StructureBB bb, Direction face,
                                  WorldgenIndex.Entry entry, StructureTemplate template) {
        }

        @Override
        public void clear(ServerLevel level, BlockPos pos, StructureBB bb, WorldgenIndex.Entry entry) {
            if (pos.getY() < bb.min.getY() + entry.oy()) {
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), StructureWriter.WRITE_FLAGS);
            } else {
                baseClear(level, pos, bb, entry);
            }
        }
    }

    static boolean validateBorder(ServerLevel level, StructureBB bb, int minY, int maxY,
                                  boolean skipWater, int borderSize) {
        for (int x = bb.min.getX() - borderSize; x <= bb.max.getX() + borderSize; x++) {
            if (!validateColumn(level, x, bb.min.getZ() - borderSize, minY, maxY, skipWater)
                    || !validateColumn(level, x, bb.max.getZ() + borderSize, minY, maxY, skipWater)) {
                return false;
            }
        }
        for (int z = bb.min.getZ() - borderSize + 1; z <= bb.max.getZ() + borderSize - 1; z++) {
            if (!validateColumn(level, bb.min.getX() - borderSize, z, minY, maxY, skipWater)
                    || !validateColumn(level, bb.max.getX() + borderSize, z, minY, maxY, skipWater)) {
                return false;
            }
        }
        return true;
    }

    private static boolean validateColumn(ServerLevel level, int x, int z, int minY, int maxY,
                                          boolean skipWater) {
        int y = HeightTool.targetY(level, x, z, skipWater);
        if (y < minY || y > maxY) {
            return false;
        }
        return HeightTool.isValidTarget(level.getBlockState(new BlockPos(x, y, z)));
    }

    static void underFill(ServerLevel level, StructureBB bb, WorldgenIndex.Entry entry) {
        for (int x = bb.min.getX(); x <= bb.max.getX(); x++) {
            for (int z = bb.min.getZ(); z <= bb.max.getZ(); z++) {
                int top = HeightTool.targetY(level, x, z, true);
                if (top < level.getMinBuildHeight()) {
                    continue;
                }
                BlockState topState = HeightTool.surfaceTop(level, x, z);
                for (int y = top; y <= bb.min.getY() - 1; y++) {
                    level.setBlock(new BlockPos(x, y, z), topState, StructureWriter.WRITE_FLAGS);
                }
            }
        }
    }

    static void clearAbove(ServerLevel level, StructureBB bb, WorldgenIndex.Entry entry,
                           StructureTemplate template) {
        int fromY = bb.max.getY() + 1;
        int toY = Math.min(level.getMaxBuildHeight() - 1, bb.max.getY() + 50 + Math.max(0, entry.leveling()));
        for (int x = bb.min.getX(); x <= bb.max.getX(); x++) {
            for (int z = bb.min.getZ(); z <= bb.max.getZ(); z++) {
                for (int y = toY; y >= fromY; y--) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!level.getBlockState(p).isAir()) {
                        baseClear(level, p, bb, entry);
                    }
                }
            }
        }
    }

    static void baseClear(ServerLevel level, BlockPos pos, StructureBB bb, WorldgenIndex.Entry entry) {
        if (entry.preserveBlocks()) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        if (state.is(BlockTags.LOGS)) {
            clearTree(level, pos, bb);
            return;
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), StructureWriter.WRITE_FLAGS);
    }

    /** 原版木头清理：在 bb±10 范围内整树扫描；这里用有上限的洪泛等价实现。 */
    private static void clearTree(ServerLevel level, BlockPos start, StructureBB bb) {
        int minX = bb.min.getX() - 10;
        int maxX = bb.max.getX() + 10;
        int minZ = bb.min.getZ() - 10;
        int maxZ = bb.max.getZ() + 10;
        int minY = Math.max(level.getMinBuildHeight(), bb.min.getY() - 16);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, bb.max.getY() + 24);
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        // 1.12 的 tree scanner 会清整棵树；这里保留 bb±10 范围，但把上限从
        // 1024 提高到 4096，避免 2×2 大云杉/丛林树只清掉一半。
        int budget = 4096;
        while (!queue.isEmpty() && budget-- > 0) {
            BlockPos p = queue.poll();
            if (!seen.add(p) || p.getX() < minX || p.getX() > maxX || p.getZ() < minZ
                    || p.getZ() > maxZ || p.getY() < minY || p.getY() > maxY) {
                continue;
            }
            BlockState s = level.getBlockState(p);
            boolean wood = s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)
                    || s.is(Blocks.VINE) || s.is(Blocks.MANGROVE_ROOTS);
            if (!wood) {
                continue;
            }
            level.setBlock(p, Blocks.AIR.defaultBlockState(), StructureWriter.WRITE_FLAGS);
            for (Direction d : Direction.values()) {
                queue.add(p.relative(d));
            }
        }
    }
}
