package com.dsh.awr.registry;

import com.dsh.awr.AwrMod;
import com.dsh.awr.core.KingdomCoreBlock;
import com.dsh.awr.worksite.AwrWorksiteBlock;
import com.dsh.awr.worksite.TestWorksiteBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredRegister;

import net.neoforged.neoforge.registries.DeferredHolder;

public final class AwrBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK, AwrMod.MODID);

    public static final DeferredHolder<Block,Block> DECK=BLOCKS.register("pontoon_deck",com.dsh.awr.entity.Pontoon.Deck::new);
    /** 王国核心：3×3×1，军事沙盘。 */
    public static final DeferredHolder<Block,Block> KINGDOM_CORE = BLOCKS.register("kingdom_core",
            () -> new KingdomCoreBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(6.0F, 1200.0F)
                    .noOcclusion()
                    .lightLevel(state -> 7)));

    /** 试验工坊：只为验证新的产能模型。 */
    public static final DeferredHolder<Block,Block> TEST_WORKSITE = BLOCKS.register("test_worksite",
            () -> new TestWorksiteBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(3.0F)
                    .noOcclusion()));

    /** 畜牧场：仿 AW2 animal_farm，繁殖遵守原版发情/冷却。 */
    public static final DeferredHolder<Block,Block> ANIMAL_PEN = BLOCKS.register("animal_pen",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .noOcclusion()));

    /** 农田：仿 AW2 crop_farm，收割后自动复种。 */
    public static final DeferredHolder<Block,Block> CROP_FARM = BLOCKS.register("crop_farm",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GRASS)
                    .strength(2.5F)
                    .noOcclusion()));

    /** 伐木场：仿 AW2 tree_farm，砍原木入库存，缺树时自动补种树苗。 */
    public static final DeferredHolder<Block,Block> TREE_FARM = BLOCKS.register("tree_farm",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .noOcclusion()));

    /** 矿场：仿 AW2 mine_farm，自上而下逐格挖。 */
    public static final DeferredHolder<Block,Block> MINE_FARM = BLOCKS.register("mine_farm",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(3.0F)
                    .noOcclusion()));

    public static final DeferredHolder<Block,Block> FOUNDRY_FENCE=BLOCKS.register("foundry_fence",
            ()->new net.minecraft.world.level.block.FenceBlock(BlockBehaviour.Properties.of().strength(2.5f).sound(net.minecraft.world.level.block.SoundType.COPPER).noOcclusion()));
    public static final DeferredHolder<Block,Block> AIRFIELD=BLOCKS.register("airfield",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3F)
                    .sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<Block,Block> DRUID_HUT=BLOCKS.register("druid_hut",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3F)
                    .sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<Block,Block> STABLE=BLOCKS.register("stable",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3F)
                    .sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<Block,Block> FOUNDRY=BLOCKS.register("foundry",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.5F)
                    .sound(net.minecraft.world.level.block.SoundType.COPPER).lightLevel(s->9).noOcclusion()));

    /** 渔场：仿 AW2 fish_farm，范围内水体够多才出鱼。 */
    public static final DeferredHolder<Block,Block> FISH_FARM = BLOCKS.register("fish_farm",
            () -> new AwrWorksiteBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WATER)
                    .strength(2.5F)
                    .noOcclusion()));

    // ------------------------------------------------------------------ 仓库（对应 AW2 warehouse_*）

    private static net.minecraft.world.level.block.state.BlockBehaviour.Properties whProps(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(3.5F).noOcclusion();
    }

    /** 仓库控制器：组网、订单、招信使。 */
    public static final DeferredHolder<Block,Block> WAREHOUSE_CONTROL = BLOCKS.register("warehouse_control",
            () -> new com.dsh.awr.warehouse.WarehouseBlock(whProps(MapColor.WOOD),
                    com.dsh.awr.warehouse.WarehouseBlock.Kind.CONTROL));

    /** 物资点：小/中/大 = 27/45/54 格（AW2 的三个档次）。 */
    public static final DeferredHolder<Block,Block> WAREHOUSE_STORAGE_SMALL = BLOCKS.register("warehouse_storage_small",
            () -> new com.dsh.awr.warehouse.WarehouseBlock(whProps(MapColor.WOOD),
                    com.dsh.awr.warehouse.WarehouseBlock.Kind.STORAGE, 27));

    public static final DeferredHolder<Block,Block> WAREHOUSE_STORAGE_MEDIUM = BLOCKS.register("warehouse_storage_medium",
            () -> new com.dsh.awr.warehouse.WarehouseBlock(whProps(MapColor.WOOD),
                    com.dsh.awr.warehouse.WarehouseBlock.Kind.STORAGE, 45));

    public static final DeferredHolder<Block,Block> WAREHOUSE_STORAGE_LARGE = BLOCKS.register("warehouse_storage_large",
            () -> new com.dsh.awr.warehouse.WarehouseBlock(whProps(MapColor.WOOD),
                    com.dsh.awr.warehouse.WarehouseBlock.Kind.STORAGE, 54));

    /** 存取终端：玩家自己取放。 */
    public static final DeferredHolder<Block,Block> WAREHOUSE_INTERFACE = BLOCKS.register("warehouse_interface",
            () -> new com.dsh.awr.warehouse.WarehouseBlock(whProps(MapColor.METAL),
                    com.dsh.awr.warehouse.WarehouseBlock.Kind.INTERFACE));

    /** 库存查看器：只读。 */
    public static final DeferredHolder<Block,Block> WAREHOUSE_STOCK_VIEWER = BLOCKS.register("warehouse_stock_viewer",
            () -> new com.dsh.awr.warehouse.WarehouseBlock(whProps(MapColor.METAL),
                    com.dsh.awr.warehouse.WarehouseBlock.Kind.VIEWER));

    private AwrBlocks() {
    }
}
