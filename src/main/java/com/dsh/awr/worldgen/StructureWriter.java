package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * 原版 {@code StructureBuilder.instantConstruction} 的 1.21 移植。
 *
 * <p>顺序与原版一致：x 最快 → z → y，共 4 个 pass（0..3）。原版在 pass 0 对“该位置没有规则”
 * 的方块调用 {@code setBlockToAir}；NBT 转换后不含空气条目，因此这一步必须保留，否则结构内部
 * 会残留地形。</p>
 *
 * <p>转换后的 NBT 丢失了 AW2 的建造优先级（0..3），所有方块按 pass 0 处理。这是数据层损失，
 * 不是算法省略；已在 README 记录。</p>
 */
public final class StructureWriter {
    // Templates already contain the final neighbour states. Updating half-built doors
    // or displaced ground cover would break them and spawn item entities.
    static final int WRITE_FLAGS = net.minecraft.world.level.block.Block.UPDATE_CLIENTS
            | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE
            | net.minecraft.world.level.block.Block.UPDATE_SUPPRESS_DROPS;
    private StructureWriter() {
    }

    @FunctionalInterface
    public interface ClearAction {
        void clear(BlockPos pos);
    }

    @FunctionalInterface
    public interface BlockStateMapper {
        BlockState map(BlockState state);
    }

    public static int place(ServerLevel level, StructureTemplate template, StructureBB bb,
                            int turns, boolean preserveBlocks, ClearAction clearAction) {
        return place(level, template, bb, turns, preserveBlocks, clearAction, null);
    }

    public static int place(ServerLevel level, StructureTemplate template, StructureBB bb,
                            int turns, boolean preserveBlocks, ClearAction clearAction,
                            BlockStateMapper mapper) {
        return write(level,template,bb,turns,preserveBlocks,clearAction,mapper,new Cursor(),Long.MAX_VALUE);
    }

    static final class Cursor {
        int row;
        int total;
        final java.util.IdentityHashMap<BlockState,BlockState> rotated = new java.util.IdentityHashMap<>();
    }

    static int write(ServerLevel level, StructureTemplate template, StructureBB bb,
                     int turns, boolean preserveBlocks, ClearAction clearAction,
                     BlockStateMapper mapper, Cursor cursor, long deadline) {
        TemplateData data = TemplateData.of(template);
        int placed = 0;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;

        // Transform the two basis vectors once. Keep immutable positions for block entities.
        var origin = Rot.rotateInArea(BlockPos.ZERO,data.sx,data.sz,turns);
        var dx = Rot.rotateInArea(new BlockPos(1,0,0),data.sx,data.sz,turns).subtract(origin);
        var dz = Rot.rotateInArea(new BlockPos(0,0,1),data.sx,data.sz,turns).subtract(origin);
        var start = origin.offset(bb.min);
        var rotation = Rot.rotationForTurns(turns);
        var rotated = cursor.rotated;
        while (cursor.row < data.sy*data.sz) {
                int y=cursor.row/data.sz, z=cursor.row%data.sz;
                if (y+start.getY()<minY || y+start.getY()>maxY) {
                    cursor.row++;
                    continue;
                }
                int wx=start.getX()+z*dz.getX(), wz=start.getZ()+z*dz.getZ();
                for (int x = 0; x < data.sx; x++, wx+=dx.getX(), wz+=dx.getZ()) {
                    StructureTemplate.StructureBlockInfo info = data.at(x, y, z);
                    if (info==null && (preserveBlocks || clearAction==null)) continue;
                    BlockPos pos = new BlockPos(wx,start.getY()+y,wz);
                    if (info == null) {
                        if (!preserveBlocks && clearAction != null) {
                            clearAction.clear(pos);
                        }
                        continue;
                    }
                    BlockState state = rotated.get(info.state());
                    if (state == null) {
                        state = info.state().rotate(rotation);
                        if (mapper != null) state = mapper.map(state);
                        rotated.put(info.state(),state);
                    }
                    if (level.getBlockState(pos) != state && level.setBlock(pos, state, StructureWriter.WRITE_FLAGS)) {
                        placed++;
                    }
                    if(info.nbt()!=null)applyBlockEntity(level,pos,info,data.singleUse(info.pos()));
                }
                cursor.row++;
                if (deadline!=Long.MAX_VALUE && System.nanoTime()>=deadline) break;
        }
        // Run only after the last row, including after a saved job resumes.
        if(cursor.row>=data.sy*data.sz) {
            for(var local:data.connections) {
                var p=Rot.rotateInArea(local,data.sx,data.sz,turns).offset(bb.min);
                com.dsh.awr.building.Connections.fix(level,p);
            }
        }
        cursor.total+=placed;
        return placed;
    }

    private static void applyBlockEntity(ServerLevel level, BlockPos pos,
                                         StructureTemplate.StructureBlockInfo info,boolean singleUse) {
        CompoundTag nbt = info.nbt();
        if (nbt == null) {
            return;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return;
        }
        CompoundTag copy = nbt.copy();
        if(singleUse && be instanceof com.dsh.awr.block.UnitStationBlockEntity) copy.putBoolean("once",true);
        if (be instanceof net.minecraft.world.level.block.entity.BannerBlockEntity) {
            var patterns=copy.getList("patterns",net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i=0;i<patterns.size();i++) {
                var pattern=patterns.getCompound(i);
                String old=pattern.getString("pattern");
                String key=switch(old) {
                    case "minecraft:thing" -> "minecraft:mojang";
                    case "minecraft:down_left_stripe" -> "minecraft:stripe_downleft";
                    case "minecraft:down_right_stripe" -> "minecraft:stripe_downright";
                    case "minecraft:top_left","minecraft:top_right","minecraft:bottom_left","minecraft:bottom_right"
                            -> "minecraft:square_"+old.substring(10);
                    case "minecraft:top_stripe","minecraft:middle_stripe","minecraft:bottom_stripe",
                         "minecraft:left_stripe","minecraft:center_stripe","minecraft:right_stripe"
                            -> "minecraft:stripe_"+old.substring(10,old.length()-7);
                    default -> old;
                };
                if (!key.equals(old)) pattern.putString("pattern",key);
            }
        }
        if (be instanceof RandomizableContainer) {
            copy.putLong("LootTableSeed", level.random.nextLong());
        }
        try {
            be.loadWithComponents(copy, level.registryAccess());
            be.setChanged();
        } catch (Exception e) {
            AwrMod.LOGGER.warn("[AWR-WORLDGEN] failed to load block entity NBT at {}: {}",
                    pos, e.getMessage());
        }
    }
}
