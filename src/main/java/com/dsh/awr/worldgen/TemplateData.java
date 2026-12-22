package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 模板方块数据缓存。使用 {@code StructureTemplate#filterBlocks} 公开入口读取调色板，
 * 避免 AT / 反射。转换后的 NBT 不包含空气，所以“空气位置清理”必须由写入器补做。
 */
public final class TemplateData {
    private static final Map<StructureTemplate, TemplateData> CACHE = new ConcurrentHashMap<>();
    private static Field palettesField;
    private static Method paletteBlocksMethod;

    public final StructureTemplate template;
    public final int sx;
    public final int sy;
    public final int sz;
    private final StructureTemplate.StructureBlockInfo[] grid;

    private TemplateData(StructureTemplate template) {
        this.template = template;
        this.sx = template.getSize().getX();
        this.sy = template.getSize().getY();
        this.sz = template.getSize().getZ();
        this.grid = new StructureTemplate.StructureBlockInfo[Math.max(1, sx * sy * sz)];
        List<StructureTemplate.StructureBlockInfo> blocks = allBlocks(template);
        for (StructureTemplate.StructureBlockInfo info : blocks) {
            BlockPos p = info.pos();
            if (p.getX() < 0 || p.getY() < 0 || p.getZ() < 0
                    || p.getX() >= sx || p.getY() >= sy || p.getZ() >= sz) {
                continue;
            }
            grid[index(p.getX(), p.getY(), p.getZ())] = info;
        }
    }

    public static TemplateData of(StructureTemplate template) {
        return CACHE.computeIfAbsent(template, TemplateData::new);
    }

    /**
     * 1.21 的 {@code filterBlocks(pos, settings, block, ...)} 只保留“该方块”，不能用来取全集。
     * 这里反射读取私有的 {@code palettes} 字段，再调用公开的 {@code Palette#blocks()}。
     */
    @SuppressWarnings("unchecked")
    private static List<StructureTemplate.StructureBlockInfo> allBlocks(StructureTemplate template) {
        try {
            if (palettesField == null) {
                palettesField = StructureTemplate.class.getDeclaredField("palettes");
                palettesField.setAccessible(true);
                paletteBlocksMethod = Class.forName(
                        "net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate$Palette")
                        .getMethod("blocks");
            }
            List<Object> palettes = (List<Object>) palettesField.get(template);
            if (palettes == null || palettes.isEmpty()) {
                return List.of();
            }
            return (List<StructureTemplate.StructureBlockInfo>) paletteBlocksMethod.invoke(palettes.get(0));
        } catch (Exception e) {
            com.dsh.awr.AwrMod.LOGGER.error("[AWR-WORLDGEN] cannot read template palette", e);
            return List.of();
        }
    }

    private int index(int x, int y, int z) {
        return x + z * sx + y * sx * sz;
    }

    public StructureTemplate.StructureBlockInfo at(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) {
            return null;
        }
        return grid[index(x, y, z)];
    }

    /** 原版 {@code StructureValidatorGround#getStateFromTemplate} 的反向旋转查表。 */
    public BlockState stateAtWorld(StructureBB bb, int turns, BlockPos worldPos) {
        int xSize = turns % 2 == 0 ? sx : sz;
        int zSize = turns % 2 == 0 ? sz : sx;
        BlockPos rel = worldPos.subtract(bb.min);
        BlockPos local = Rot.rotateInArea(rel, xSize, zSize, -turns);
        StructureTemplate.StructureBlockInfo info = at(local.getX(), local.getY(), local.getZ());
        if (info == null) {
            return Blocks.DIRT.defaultBlockState();
        }
        return info.state().rotate(Rot.rotationForTurns(turns));
    }
}
