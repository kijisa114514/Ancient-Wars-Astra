package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.dsh.awr.block.TownHallBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 城镇建造作业：按原版 {@code TownGenerator} 的顺序分帧执行：
 * 缓坡包边 → 内部整平 → 划分街区/地块 → 城墙 → 道路 → 建筑。
 */
public final class TownJob {
    private static final Direction[] HORIZONTALS = {
            Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST
    };
    private static final int LEVEL_BUDGET = 3000;

    private record WallPlacement(String id, Direction face, BlockPos pos) {
    }

    private record LampPlacement(StructureTemplate template, StructureBB bb) {
    }

    private final ServerLevel level;
    private final TownBoundingArea area;
    private final TownIndex.Town town;
    private final RandomSource rng;
    private final StructureBB maximal;
    private final StructureBB exterior;
    private final StructureBB walls;
    private final StructureBB townBB;
    private final int groundY;
    private final int y1;
    private final int y2;

    private final TownGrid.Quadrant[] quadrants = new TownGrid.Quadrant[4];
    private final TownGrid.Quadrant[] external = new TownGrid.Quadrant[8];
    private final List<TownGrid.Block> blocks = new ArrayList<>();
    private final List<String> uniqueIds = new ArrayList<>();
    private final List<String> mainIds = new ArrayList<>();
    private final List<String> houseIds = new ArrayList<>();
    private final List<String> cosmeticIds = new ArrayList<>();
    private final List<String> exteriorIds = new ArrayList<>();
    private final List<BlockState> roadStates = new ArrayList<>();

    private int stage;
    private int levelX;
    private int levelZ;
    private final List<WallPlacement> wallPlacements = new ArrayList<>();
    private int wallIndex;
    private int wallsPlaced;
    private int structurePhase;
    private List<TownGrid.Plot> phasePlots;
    private int phaseIndex;
    private int placed;
    private boolean structuresDone;
    private final List<LampPlacement> lamps = new ArrayList<>();
    private int lampIndex;
    private int lastHouseIndex = -1;
    private int lastCosmeticIndex = -1;
    private int lastExteriorIndex = -1;

    public TownJob(ServerLevel level, TownBoundingArea area, TownIndex.Town town) {
        this.level = level;
        this.area = area;
        this.town = town;
        area.wallSize = town.wallSize();
        area.exteriorSize = town.exteriorSize();

        this.y1 = area.surfaceY() + 1;
        this.y2 = y1 + 20;
        this.groundY = area.surfaceY();
        this.maximal = new StructureBB(area.blockMinX(), y1, area.blockMinZ(),
                area.blockMaxX(), y2, area.blockMaxZ());
        this.exterior = new StructureBB(area.exteriorMinX(), y1, area.exteriorMinZ(),
                area.exteriorMaxX(), y2, area.exteriorMaxZ());
        this.walls = new StructureBB(area.wallMinX(), y1, area.wallMinZ(),
                area.wallMaxX(), y2, area.wallMaxZ());
        this.townBB = new StructureBB(area.townMinX(), y1, area.townMinZ(),
                area.townMaxX(), y2, area.townMaxZ());
        this.rng = RandomSource.create((((long) area.centerX()) << 16) | (area.centerZ() & 0xFFFFL));

        uniqueIds.addAll(town.unique());
        mainIds.addAll(town.main());
        for (TownIndex.House h : town.houses()) {
            for (int i = 0; i < Math.max(1, h.weight()); i++) {
                houseIds.add(h.id());
            }
        }
        for (TownIndex.House h : town.cosmetic()) {
            for (int i = 0; i < Math.max(1, h.weight()); i++) {
                cosmeticIds.add(h.id());
            }
        }
        for (TownIndex.House h : town.exterior()) {
            for (int i = 0; i < Math.max(1, h.weight()); i++) {
                exteriorIds.add(h.id());
            }
        }
        for (String r : town.roadBlocks()) {
            ResourceLocation id = ResourceLocation.tryParse(r);
            if (id != null) {
                var block = BuiltInRegistries.BLOCK.get(id);
                if (block != null) {
                    roadStates.add(block.defaultBlockState());
                }
            }
        }
        if (roadStates.isEmpty()) {
            roadStates.add(Blocks.GRAVEL.defaultBlockState());
        }

        this.levelX = exterior.min.getX();
        this.levelZ = exterior.min.getZ();
        buildGrid();
    }

    private void buildGrid() {
        int centerX = maximal.getCenterX();
        int centerZ = maximal.getCenterZ();
        TownGrid.TownCenter center = new TownGrid.TownCenter(centerX, centerZ);
        int blockSize = Math.max(8, town.townBlockSize());
        int plotSize = Math.max(1, town.townPlotSize());

        quadrants[0] = new TownGrid.Quadrant(new StructureBB(
                new BlockPos(townBB.min.getX(), y1, townBB.min.getZ()),
                new BlockPos(centerX - 2, y2, centerZ - 2)), true, false, true, false, true);
        quadrants[1] = new TownGrid.Quadrant(new StructureBB(
                new BlockPos(centerX + 1, y1, townBB.min.getZ()),
                new BlockPos(townBB.max.getX(), y2, centerZ - 2)), false, true, true, false, true);
        quadrants[2] = new TownGrid.Quadrant(new StructureBB(
                new BlockPos(centerX + 1, y1, centerZ + 1),
                new BlockPos(townBB.max.getX(), y2, townBB.max.getZ())), false, true, false, true, true);
        quadrants[3] = new TownGrid.Quadrant(new StructureBB(
                new BlockPos(townBB.min.getX(), y1, centerZ + 1),
                new BlockPos(centerX - 2, y2, townBB.max.getZ())), true, false, false, true, true);

        for (TownGrid.Quadrant q : quadrants) {
            q.subdivide(blockSize, plotSize, center);
            blocks.addAll(q.blocks);
        }
        blocks.sort(Comparator.comparingDouble(b -> b.distanceFromCenter));

        if (town.exteriorSize() > 0) {
            int eSize = town.exteriorSize() * 16;
            int pSize = Math.max(1, town.exteriorPlotSize());
            external[0] = ext(exterior.min.getX(), exterior.min.getZ(), centerX - 3,
                    walls.min.getZ() - 1, false, false, true, false);
            external[1] = ext(centerX + 2, exterior.min.getZ(), exterior.max.getX(),
                    walls.min.getZ() - 1, false, true, true, false);
            external[2] = ext(exterior.min.getX(), walls.min.getZ(), walls.min.getX() - 1,
                    centerZ - 3, false, false, true, false);
            external[3] = ext(walls.max.getX() + 1, walls.min.getZ(), exterior.max.getX(),
                    centerZ - 3, false, true, true, false);
            external[4] = ext(exterior.min.getX(), centerZ + 2, walls.min.getX() - 1,
                    walls.max.getZ(), false, false, false, true);
            external[5] = ext(walls.max.getX() + 1, centerZ + 2, exterior.max.getX(),
                    walls.max.getZ(), false, true, false, true);
            external[6] = ext(exterior.min.getX(), walls.max.getZ() + 1, centerX - 3,
                    exterior.max.getZ(), false, false, false, true);
            external[7] = ext(centerX + 2, walls.max.getZ() + 1, exterior.max.getX(),
                    exterior.max.getZ(), false, true, false, true);
            for (TownGrid.Quadrant q : external) {
                if (q != null) {
                    q.subdivide(eSize, pSize, center);
                }
            }
        }
    }

    private TownGrid.Quadrant ext(int x1, int z1, int x2, int z2,
                                  boolean west, boolean east, boolean north, boolean south) {
        return new TownGrid.Quadrant(new StructureBB(
                new BlockPos(Math.min(x1, x2), y1, Math.min(z1, z2)),
                new BlockPos(Math.max(x1, x2), y2, Math.max(z1, z2))), west, east, north, south, false);
    }

    public boolean step() {
        switch (stage) {
            case 0 -> {
                applyBorders();
                stage = 1;
            }
            case 1 -> {
                if (levelStep()) {
                    stage = 2;
                }
            }
            case 2 -> {
                buildWalls();
                stage = 3;
            }
            case 3 -> {
                if (wallIndex >= wallPlacements.size()) {
                    stage = 4;
                } else {
                    placeWall(wallPlacements.get(wallIndex++));
                }
            }
            case 4 -> {
                buildRoads();
                stage = 5;
            }
            case 5 -> {
                if (structuresDone || structuresStep()) {
                    structuresDone = true;
                    buildLamps();
                    // 原版 TownGeneratorStructures 的回调顺序：路灯 → sprinkleSnow → 村民。
                    int snow = Snow.sprinkle(level, maximal, 0);
                    if (snow > 0) {
                        AwrMod.LOGGER.info("[AWR-TOWNS] snow {} layers at {}", snow, town.name());
                    }
                    stage = 6;
                }
            }
            case 6 -> {
                if (lampIndex >= lamps.size()) {
                    placeTownHall();
                    stage = 7;
                    return true;
                }
                placeLamp(lamps.get(lampIndex++));
            }
            default -> {
                return true;
            }
        }
        // stage 5 只负责排队路灯；stage 6 才真正逐 tick 放路灯并收尾（城镇大厅）。
        return stage >= 7;
    }

    public String describe() {
        return town.name() + " pieces=" + placed + " walls=" + wallsPlaced
                + " area=" + area.blockMinX() + "," + area.blockMinZ()
                + ".." + area.blockMaxX() + "," + area.blockMaxZ()
                + " surfaceY=" + groundY + " chunks=" + area.chunkWidth() + "x" + area.chunkLength();
    }

    private void applyBorders() {
        // 原版 TownGenerator.generate 的顺序：determineStructures → changeBiome → borders → level。
        if (!town.biomeReplacement().isBlank()) {
            BiomeReplacement.apply(level, exterior, town.biomeReplacement(), false);
        }
        int width = Math.min(Math.max(exterior.getXSize(), exterior.getZSize()) / 8, 20);
        long t0 = System.currentTimeMillis();
        BorderSmoother.apply(level, exterior, width, groundY,
                p -> HeightTool.surfaceTop(level, p.getX(), p.getZ()),
                p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), StructureWriter.WRITE_FLAGS));
        AwrMod.LOGGER.info("[AWR-TOWNS] borders {} width={} took {}ms", town.name(), width,
                System.currentTimeMillis() - t0);
    }

    private boolean levelStep() {
        int done = 0;
        while (done < LEVEL_BUDGET && levelZ <= exterior.max.getZ()) {
            levelColumn(levelX, levelZ);
            levelX++;
            if (levelX > exterior.max.getX()) {
                levelX = exterior.min.getX();
                levelZ++;
            }
            done++;
        }
        return levelZ > exterior.max.getZ();
    }

    private void levelColumn(int x, int z) {
        int desired = groundY;
        int top = HeightTool.topFilledHeight(level, x, z, false);
        int topSolid = HeightTool.topFilledHeight(level, x, z, true);
        if (top < level.getMinBuildHeight()) {
            top = topSolid;
        }
        if (topSolid < level.getMinBuildHeight()) {
            return;
        }
        BlockState topState = HeightTool.surfaceTop(level, x, z);
        BlockState filler = HeightTool.surfaceFiller(level, x, z);

        int cut = desired;
        if (top >= cut) {
            for (int y = top; y > Math.min(topSolid, cut); y--) {
                BlockPos p = new BlockPos(x, y, z);
                if (!level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), StructureWriter.WRITE_FLAGS);
                }
            }
            if (topSolid > cut) {
                level.setBlock(new BlockPos(x, cut, z), topState, StructureWriter.WRITE_FLAGS);
            }
        }
        if (topSolid <= desired) {
            for (int y = topSolid + 1; y < desired; y++) {
                level.setBlock(new BlockPos(x, y, z), filler, StructureWriter.WRITE_FLAGS);
            }
            level.setBlock(new BlockPos(x, desired, z), topState, StructureWriter.WRITE_FLAGS);
        }
        level.setBlock(new BlockPos(x, desired - 5, z), Blocks.COBBLESTONE.defaultBlockState(), StructureWriter.WRITE_FLAGS);
    }

    private void buildWalls() {
        if (town.wallStyle() <= 0 || walls.getXSize() < 16 || walls.getZSize() < 16) {
            return;
        }
        String cornerId = weightedWall("corner");
        if (cornerId == null) {
            return;
        }
        wallPlacements.add(new WallPlacement(cornerId, Direction.SOUTH,
                new BlockPos(walls.min.getX(), y1, walls.min.getZ())));
        wallPlacements.add(new WallPlacement(cornerId, Direction.WEST,
                new BlockPos(walls.max.getX(), y1, walls.min.getZ())));
        wallPlacements.add(new WallPlacement(cornerId, Direction.NORTH,
                new BlockPos(walls.max.getX(), y1, walls.max.getZ())));
        wallPlacements.add(new WallPlacement(cornerId, Direction.EAST,
                new BlockPos(walls.min.getX(), y1, walls.max.getZ())));

        if (town.wallStyle() <= 1) {
            return;
        }
        int chunkWidth = (walls.getXSize()) / 16;
        int chunkLength = (walls.getZSize()) / 16;
        for (int i = 1; i < chunkWidth - 1; i++) {
            String id = wallFor(i, chunkWidth);
            if (id == null) {
                continue;
            }
            wallPlacements.add(new WallPlacement(id, Direction.SOUTH,
                    new BlockPos(walls.min.getX() + 16 * i, y1, walls.min.getZ())));
            wallPlacements.add(new WallPlacement(id, Direction.NORTH,
                    new BlockPos(walls.max.getX() - 16 * i, y1, walls.max.getZ())));
        }
        for (int i = 1; i < chunkLength - 1; i++) {
            String id = wallFor(i, chunkLength);
            if (id == null) {
                continue;
            }
            wallPlacements.add(new WallPlacement(id, Direction.WEST,
                    new BlockPos(walls.max.getX(), y1, walls.min.getZ() + 16 * i)));
            wallPlacements.add(new WallPlacement(id, Direction.EAST,
                    new BlockPos(walls.min.getX(), y1, walls.max.getZ() - 16 * i)));
        }
    }

    private String wallFor(int index, int wallLength) {
        if (town.wallStyle() == 3) {
            int[] pattern = town.wallPatterns().get(wallLength);
            if (pattern != null && index < pattern.length) {
                TownIndex.Wall w = town.wall(pattern[index]);
                if (w != null) {
                    return w.template();
                }
            }
            return null;
        }
        if (town.wallStyle() == 2) {
            if (wallLength % 2 == 0) {
                int middle = wallLength / 2;
                if (index == middle) {
                    return weightedWall("rgate");
                }
                if (index == middle - 1) {
                    return weightedWall("lgate");
                }
            } else {
                int middle = wallLength / 2;
                if (index == middle) {
                    return weightedWall("gate");
                }
            }
            return weightedWall("wall");
        }
        return null;
    }

    private String weightedWall(String type) {
        int total = 0;
        for (TownIndex.Wall w : town.walls()) {
            if (type.equalsIgnoreCase(w.type())) {
                total += Math.max(1, w.weight());
            }
        }
        if (total <= 0) {
            return null;
        }
        int roll = rng.nextInt(total);
        for (TownIndex.Wall w : town.walls()) {
            if (!type.equalsIgnoreCase(w.type())) {
                continue;
            }
            roll -= Math.max(1, w.weight());
            if (roll < 0) {
                return w.template();
            }
        }
        return null;
    }

    private void placeWall(WallPlacement placement) {
        ResourceLocation id = ResourceLocation.tryParse("awr:" + placement.id());
        if (id == null) {
            return;
        }
        StructureTemplate template = level.getStructureManager().get(id).orElse(null);
        if (template == null) {
            AwrMod.LOGGER.warn("[AWR-TOWNS] missing wall template {}", id);
            return;
        }
        TemplateData.bind(template,placement.id());
        TownParts.Part part = TownParts.get(placement.id());
        Vec3i offset = part != null ? part.offset() : Vec3i.ZERO;
        BlockPos buildKey = placement.pos().relative(placement.face().getCounterClockWise(),
                15 - offset.getX());
        StructureBB bb = new StructureBB(buildKey, placement.face(), template.getSize(), offset);
        int written = StructureWriter.place(level, template, bb, Rot.turnsForFace(placement.face()), false,
                p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), StructureWriter.WRITE_FLAGS));
        if (written <= 0) return;
        VehicleSlots.place(level, placement.id(), bb, Rot.turnsForFace(placement.face()));
        wallsPlaced++;
    }

    private void buildRoads() {
        for (TownGrid.Quadrant q : quadrants) {
            roadsFor(q.bb, q.west, q.east, q.north, q.south);
            for (TownGrid.Block b : q.blocks) {
                roadsFor(b.bb, b.hasRoad(Direction.WEST), b.hasRoad(Direction.EAST),
                        b.hasRoad(Direction.NORTH), b.hasRoad(Direction.SOUTH));
            }
        }
        int cx = maximal.getCenterX();
        int cz = maximal.getCenterZ();
        for (int x = cx - 2; x <= cx + 1; x++) {
            for (int z = exterior.min.getZ(); z < townBB.min.getZ(); z++) {
                genRoad(x, z);
            }
            for (int z = townBB.max.getZ() + 1; z <= exterior.max.getZ(); z++) {
                genRoad(x, z);
            }
        }
        for (int z = cz - 2; z <= cz + 1; z++) {
            for (int x = exterior.min.getX(); x < townBB.min.getX(); x++) {
                genRoad(x, z);
            }
            for (int x = townBB.max.getX() + 1; x <= exterior.max.getX(); x++) {
                genRoad(x, z);
            }
        }
    }

    private void roadsFor(StructureBB bb, boolean west, boolean east, boolean north, boolean south) {
        int minX = bb.min.getX();
        int maxX = bb.max.getX();
        int minZ = bb.min.getZ();
        int maxZ = bb.max.getZ();
        int x0 = west ? minX - 1 : minX;
        int x1 = east ? maxX + 1 : maxX;
        for (int x = x0; x <= x1; x++) {
            if (north) {
                genRoad(x, minZ - 1);
            }
            if (south) {
                genRoad(x, maxZ + 1);
            }
        }
        int z0 = north ? minZ - 1 : minZ;
        int z1 = south ? maxZ + 1 : maxZ;
        for (int z = z0; z <= z1; z++) {
            if (west) {
                genRoad(minX - 1, z);
            }
            if (east) {
                genRoad(maxX + 1, z);
            }
        }
    }

    private void genRoad(int x, int z) {
        BlockState road = roadStates.get(rng.nextInt(roadStates.size()));
        level.setBlock(new BlockPos(x, groundY, z), road, StructureWriter.WRITE_FLAGS);
        level.setBlock(new BlockPos(x, groundY - 1, z), Blocks.COBBLESTONE.defaultBlockState(), StructureWriter.WRITE_FLAGS);
    }

    /** @return true 表示所有建筑阶段都跑完了 */
    private boolean structuresStep() {
        while (structurePhase <= 4) {
            if (phasePlots == null) {
                phasePlots = phasePlots(structurePhase);
                phaseIndex = 0;
            }
            if (structurePhase == 0 && uniqueIds.isEmpty()) {
                structurePhase++;
                phasePlots = null;
                continue;
            }
            if (structurePhase == 1 && mainIds.isEmpty()) {
                structurePhase++;
                phasePlots = null;
                continue;
            }
            if (structurePhase == 2 && houseIds.isEmpty()) {
                structurePhase++;
                phasePlots = null;
                continue;
            }
            if (structurePhase == 3 && cosmeticIds.isEmpty()) {
                structurePhase++;
                phasePlots = null;
                continue;
            }
            if (structurePhase == 4 && exteriorIds.isEmpty()) {
                return true;
            }
            while (phaseIndex < phasePlots.size()) {
                TownGrid.Plot plot = phasePlots.get(phaseIndex++);
                if (plot == null || plot.closed) {
                    continue;
                }
                if (structurePhase <= 2 && !plot.hasRoadBorder()) {
                    continue;
                }
                if (structurePhase == 3 && plot.skipped) {
                    continue;
                }
                if (structurePhase == 2 && town.interiorEmptyPlotChance() > 0
                        && rng.nextInt(100) < town.interiorEmptyPlotChance()) {
                    plot.skipped = true;
                    continue;
                }
                String id;
                boolean center;
                if (structurePhase == 0) {
                    id = uniqueIds.get(rng.nextInt(uniqueIds.size()));
                    center = false;
                } else if (structurePhase == 1) {
                    id = mainIds.get(0);
                    center = false;
                } else if (structurePhase == 2) {
                    int idx = pickIndex(houseIds.size(), lastHouseIndex);
                    lastHouseIndex = idx;
                    id = houseIds.get(idx);
                    center = false;
                } else if (structurePhase == 3) {
                    int idx = pickIndex(cosmeticIds.size(), lastCosmeticIndex);
                    lastCosmeticIndex = idx;
                    id = cosmeticIds.get(idx);
                    center = true;
                } else {
                    if (!exteriorChance(plot)) {
                        continue;
                    }
                    int idx = pickIndex(exteriorIds.size(), lastExteriorIndex);
                    lastExteriorIndex = idx;
                    id = exteriorIds.get(idx);
                    center = true;
                }
                if (tryPlace(plot, id, center)) {
                    if (structurePhase == 0) {
                        structurePhase = 1;
                        phasePlots = null;
                    } else if (structurePhase == 1) {
                        mainIds.remove(0);
                    }
                    return false;
                }
            }
            structurePhase++;
            phasePlots = null;
        }
        return true;
    }

    /** 原版 TownGenerator.PseudoNonRepeatingIntRandom：最多重试 10 次，避免相邻重复。 */
    private int pickIndex(int bound, int last) {
        if (bound <= 0) {
            return 0;
        }
        int ret = rng.nextInt(bound);
        for (int i = 0; i < 10 && bound > 1 && ret == last; i++) {
            ret = rng.nextInt(bound);
        }
        return ret;
    }

    private List<TownGrid.Plot> phasePlots(int phase) {
        List<TownGrid.Plot> out = new ArrayList<>();
        if (phase <= 3) {
            for (TownGrid.Block b : blocks) {
                out.addAll(b.plots());
            }
        } else {
            for (TownGrid.Quadrant q : external) {
                if (q == null) {
                    continue;
                }
                for (TownGrid.Block b : q.blocks) {
                    out.addAll(b.plots());
                }
            }
        }
        return out;
    }

    private boolean exteriorChance(TownGrid.Plot plot) {
        float l1 = exterior.getXSize() / 2.0F;
        float l2 = exterior.getZSize() / 2.0F;
        float maxDistance = (float) Math.sqrt(l1 * l1 + l2 * l2);
        l1 = walls.getXSize() / 2.0F;
        l2 = walls.getZSize() / 2.0F;
        float minDistance = Math.min(l1, l2);
        float delta = Math.max(1.0F, maxDistance - minDistance);
        float plotDistance = (float) Math.sqrt(Math.pow(plot.bb.getCenterX() - maximal.getCenterX(), 2)
                + Math.pow(plot.bb.getCenterZ() - maximal.getCenterZ(), 2)) - minDistance;
        float percent = 1.0F - plotDistance / delta;
        percent *= percent;
        return rng.nextFloat() < percent;
    }

    private boolean tryPlace(TownGrid.Plot plot, String id, boolean center) {
        ResourceLocation rl = ResourceLocation.tryParse("awr:" + id);
        if (rl == null) {
            return false;
        }
        StructureTemplate template = level.getStructureManager().get(rl).orElse(null);
        if (template == null) {
            return false;
        }
        TemplateData.bind(template,id);
        TownParts.Part part = TownParts.get(id);
        Vec3i offset = part != null ? part.offset() : Vec3i.ZERO;
        Vec3i size = template.getSize();

        Direction face = HORIZONTALS[rng.nextInt(4)];
        for (int i = 0; i < 4; i++) {
            face = face.getClockWise();
            if (plot.hasRoad(face)) {
                break;
            }
        }
        face = face.getOpposite();

        boolean zAxis = face.getAxis() == Direction.Axis.Z;
        int width = zAxis ? size.getX() : size.getZ();
        int length = zAxis ? size.getZ() : size.getX();
        int expansion = town.buildingExpansion();
        if (face == Direction.SOUTH || face == Direction.NORTH) {
            width += expansion;
        } else {
            length += expansion;
        }
        if ((plot.width() < width || plot.length() < length) && !plot.expand(width, length)) {
            return false;
        }
        plot.markClosed();
        if (face == Direction.SOUTH || face == Direction.NORTH) {
            width -= expansion;
        } else {
            length -= expansion;
        }

        int extraWidth = plot.width() - width;
        int extraLength = plot.length() - length;
        int wAdj;
        int lAdj;
        if (center) {
            wAdj = extraWidth / 2;
            lAdj = extraLength / 2;
        } else {
            wAdj = zAxis ? extraWidth / 2 : (face == Direction.WEST ? extraWidth : 0);
            lAdj = zAxis ? (face == Direction.NORTH ? extraLength : 0) : extraLength / 2;
        }

        BlockPos min = new BlockPos(plot.bb.min.getX() + wAdj, townBB.min.getY(),
                plot.bb.min.getZ() + lAdj);
        BlockPos max = new BlockPos(min.getX() + width - 1, min.getY() + size.getY(),
                min.getZ() + length - 1);
        StructureBB bb = new StructureBB(min, max);
        BlockPos rlCorner = rlCorner(bb, face);
        BlockPos buildKey = rlCorner.relative(face.getClockWise(), offset.getX())
                .relative(face.getOpposite(), offset.getZ())
                .above(townBB.min.getY() - offset.getY());
        bb.add(0, -offset.getY(), 0);

        int placedNow = StructureWriter.place(level, template, bb,
                Rot.turnsForFace(face), false,
                p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), StructureWriter.WRITE_FLAGS));
        if (placedNow > 0) {
            VehicleSlots.place(level, id, bb, Rot.turnsForFace(face));
            placed++;
            return true;
        }
        return false;
    }

    private static BlockPos rlCorner(StructureBB bb, Direction face) {
        return switch (face) {
            case SOUTH -> new BlockPos(bb.max.getX(), bb.min.getY(), bb.max.getZ());
            case WEST -> new BlockPos(bb.min.getX(), bb.min.getY(), bb.max.getZ());
            case NORTH -> bb.min;
            case EAST -> new BlockPos(bb.max.getX(), bb.min.getY(), bb.min.getZ());
            default -> bb.min;
        };
    }

    /** 原版 TownGeneratorStructures.generateLamps：沿街区道路边按间隔放路灯。 */
    private void buildLamps() {
        if (town.lamp() == null || town.lamp().isBlank()) {
            return;
        }
        ResourceLocation rl = ResourceLocation.tryParse("awr:" + town.lamp());
        StructureTemplate lamp = rl == null ? null
                : level.getStructureManager().get(rl).orElse(null);
        if (lamp == null) {
            AwrMod.LOGGER.warn("[AWR-TOWNS] missing lamp template {}", town.lamp());
            return;
        }
        TownParts.Part part = TownParts.get(town.lamp());
        Vec3i offset = part != null ? part.offset() : Vec3i.ZERO;
        Vec3i size = lamp.getSize();
        int lampSize = Math.max(size.getX(), size.getZ());
        int spacing = 5 + lampSize;
        for (TownGrid.Quadrant q : quadrants) {
            for (TownGrid.Block block : q.blocks) {
                lampsForBlock(lamp, size, offset, block, spacing, lampSize);
            }
        }
    }

    private void lampsForBlock(StructureTemplate lamp, Vec3i size, Vec3i offset,
                               TownGrid.Block block, int spacing, int lampSize) {
        int xBits = (block.bb.getXSize() - lampSize) / spacing;
        int zBits = (block.bb.getZSize() - lampSize) / spacing;
        if (block.bb.getXSize() % spacing == spacing - 1) {
            xBits--;
        }
        if (block.bb.getZSize() % spacing == spacing - 1) {
            zBits--;
        }
        int lampOffset = lampSize / 2;
        TownGrid.Quadrant q = block.quadrant;
        int xStart = q.west ? block.bb.max.getX() - lampOffset : block.bb.min.getX() + lampOffset;
        int xMove = q.west ? -spacing : spacing;
        int zStart = q.north ? block.bb.max.getZ() - lampOffset : block.bb.min.getZ() + lampOffset;
        int zMove = q.north ? -spacing : spacing;

        if (block.hasRoad(Direction.NORTH)) {
            for (int bit = 0; bit <= xBits; bit++) {
                addLamp(lamp, size, offset, bit * xMove + xStart,
                        block.bb.min.getY(), block.bb.min.getZ() + lampOffset);
            }
        }
        if (block.hasRoad(Direction.SOUTH)) {
            for (int bit = 0; bit <= xBits; bit++) {
                addLamp(lamp, size, offset, bit * xMove + xStart,
                        block.bb.min.getY(), block.bb.max.getZ() - lampOffset);
            }
        }
        if (block.hasRoad(Direction.WEST)) {
            for (int bit = 0; bit <= zBits; bit++) {
                addLamp(lamp, size, offset, block.bb.min.getX() + lampOffset,
                        block.bb.min.getY(), bit * zMove + zStart);
            }
        }
        if (block.hasRoad(Direction.EAST)) {
            for (int bit = 0; bit <= zBits; bit++) {
                addLamp(lamp, size, offset, block.bb.max.getX() - lampOffset,
                        block.bb.min.getY(), bit * zMove + zStart);
            }
        }
    }

    private void addLamp(StructureTemplate lamp, Vec3i size, Vec3i offset, int x, int y, int z) {
        x += size.getX() / 2;
        z += size.getZ() / 2;
        x -= offset.getX();
        z -= offset.getZ();
        BlockPos pos = new BlockPos(x, y, z);
        StructureBB bb = new StructureBB(pos, Direction.SOUTH, size, offset);
        for (BlockPos p : BlockPos.betweenClosed(bb.min.offset(0, offset.getY(), 0), bb.max)) {
            if (!level.getBlockState(p).isAir()) {
                return;
            }
        }
        lamps.add(new LampPlacement(lamp, bb));
    }

    private void placeLamp(LampPlacement lamp) {
        StructureWriter.place(level, lamp.template(), lamp.bb(),
                Rot.turnsForFace(Direction.SOUTH), false,
                p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), StructureWriter.WRITE_FLAGS));
    }

    private void placeTownHall() {
        int cx = maximal.getCenterX();
        int cz = maximal.getCenterZ();
        BlockPos spot = null;
        for (int r = 0; r <= 16 && spot == null; r++) {
            for (int dx = -r; dx <= r && spot == null; dx++) {
                for (int dz = -r; dz <= r && spot == null; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    for (int dy = 0; dy <= 4; dy++) {
                        BlockPos p = new BlockPos(cx + dx, groundY + 1 + dy, cz + dz);
                        if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                                && level.getBlockState(p.below()).blocksMotion()) {
                            spot = p;
                            break;
                        }
                    }
                }
            }
        }
        if (spot == null) {
            spot = new BlockPos(cx, groundY + 1, cz);
        }
        level.setBlock(spot, AwrMod.TOWN_HALL.get().defaultBlockState(), StructureWriter.WRITE_FLAGS);
        if (level.getBlockEntity(spot) instanceof TownHallBlockEntity hall) {
            hall.configure(town.name(), town.faction(), town.townBlockSize(),
                    Math.max(walls.getXSize(), walls.getZSize()) / 2, wallsPlaced,
                    new BlockPos(cx, groundY, cz));
        }
        AwrMod.LOGGER.info("[AWR-TOWNS] town hall placed at {}", spot);
    }
}
