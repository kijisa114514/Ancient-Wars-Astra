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
    // AWS records use local x + width * (z + depth * y), independent of world rotation.
    private static final class Rules {
        static final Map<String,int[]> ONCE=load();
        static Map<String,int[]> load(){
            var result=new java.util.HashMap<String,int[]>();
            try(var reader=new java.io.InputStreamReader(java.util.Objects.requireNonNull(TemplateData.class
                    .getResourceAsStream("/data/awr/worldgen/once.json")),java.nio.charset.StandardCharsets.UTF_8)){
                for(var entry:com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().entrySet()){
                    var values=entry.getValue().getAsJsonArray();
                    int[] slots=new int[values.size()];
                    for(int i=0;i<slots.length;i++)slots[i]=values.get(i).getAsInt();
                    result.put(entry.getKey(),slots);
                }
            }catch(java.io.IOException ex){throw new java.io.UncheckedIOException(ex);}
            return result;
        }
    }
    private int[] singleUse;
    static void bind(StructureTemplate template,String name){of(template).singleUse=Rules.ONCE.get(name);}
    boolean singleUse(BlockPos p){
        return singleUse!=null && java.util.Arrays.binarySearch(singleUse,p.getX()+sx*(p.getZ()+sz*p.getY()))>=0;
    }
    final List<BlockPos> connections=new java.util.ArrayList<>();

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
            if (com.dsh.awr.building.Connections.joinable(info.state())) connections.add(p);
            // The next wall segment can end in a solid post beside an existing fence.
            if (!info.state().isAir()) {
                if(p.getX()==0) connections.add(p.west());
                if(p.getX()==sx-1) connections.add(p.east());
                if(p.getZ()==0) connections.add(p.north());
                if(p.getZ()==sz-1) connections.add(p.south());
            }
        }
    }

    static void clearCache() {
        CACHE.clear();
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
