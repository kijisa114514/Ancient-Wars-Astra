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
        TemplateData data = TemplateData.of(template);
        int placed = 0;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;

        for (int pass = 0; pass < 4; pass++) {
            if (pass > 0) {
                // 数据中没有 AW2 的 pass 优先级；所有方块已在 pass 0 写完。
                break;
            }
            for (int y = 0; y < data.sy; y++) {
                for (int z = 0; z < data.sz; z++) {
                    for (int x = 0; x < data.sx; x++) {
                        BlockPos pos = Rot.rotateInArea(new BlockPos(x, y, z), data.sx, data.sz, turns)
                                .offset(bb.min);
                        if (pos.getY() < minY || pos.getY() > maxY) {
                            continue;
                        }
                        StructureTemplate.StructureBlockInfo info = data.at(x, y, z);
                        if (info == null) {
                            if (!preserveBlocks && clearAction != null) {
                                clearAction.clear(pos);
                            }
                            continue;
                        }
                        BlockState state = info.state().rotate(Rot.rotationForTurns(turns));
                        if (mapper != null) {
                            state = mapper.map(state);
                        }
                        if (level.setBlock(pos, state, 2)) {
                            placed++;
                            applyBlockEntity(level, pos, info);
                        }
                    }
                }
            }
        }
        return placed;
    }

    private static void applyBlockEntity(ServerLevel level, BlockPos pos,
                                         StructureTemplate.StructureBlockInfo info) {
        CompoundTag nbt = info.nbt();
        if (nbt == null) {
            return;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return;
        }
        CompoundTag copy = nbt.copy();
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
