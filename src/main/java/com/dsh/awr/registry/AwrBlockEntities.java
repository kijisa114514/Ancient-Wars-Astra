package com.dsh.awr.registry;

import com.dsh.awr.AwrMod;
import com.dsh.awr.core.KingdomCoreBlockEntity;
import com.dsh.awr.worksite.AwrWorksiteBlockEntity;
import com.dsh.awr.worksite.TestWorksiteBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import net.neoforged.neoforge.registries.DeferredHolder;

public final class AwrBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, AwrMod.MODID);

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<KingdomCoreBlockEntity>> KINGDOM_CORE =
            BLOCK_ENTITIES.register("kingdom_core", () -> BlockEntityType.Builder
                    .of(KingdomCoreBlockEntity::new, AwrBlocks.KINGDOM_CORE.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<TestWorksiteBlockEntity>> TEST_WORKSITE =
            BLOCK_ENTITIES.register("test_worksite", () -> BlockEntityType.Builder
                    .of(TestWorksiteBlockEntity::new, AwrBlocks.TEST_WORKSITE.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<AwrWorksiteBlockEntity>> WORKSITE =
            BLOCK_ENTITIES.register("worksite", () -> BlockEntityType.Builder
                    .of(AwrWorksiteBlockEntity::new,
                            AwrBlocks.ANIMAL_PEN.get(), AwrBlocks.CROP_FARM.get(),
                            AwrBlocks.TREE_FARM.get(), AwrBlocks.MINE_FARM.get(),
                            AwrBlocks.FISH_FARM.get(),AwrBlocks.FOUNDRY.get(),AwrBlocks.STABLE.get(),AwrBlocks.DRUID_HUT.get(),AwrBlocks.AIRFIELD.get())
                    .build(null));

    // ------------------------------------------------------------------ 仓库

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<com.dsh.awr.warehouse.WarehouseControlBlockEntity>>
            WAREHOUSE_CONTROL = BLOCK_ENTITIES.register("warehouse_control", () -> BlockEntityType.Builder
                    .of(com.dsh.awr.warehouse.WarehouseControlBlockEntity::new, AwrBlocks.WAREHOUSE_CONTROL.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<com.dsh.awr.warehouse.WarehouseStorageBlockEntity>>
            WAREHOUSE_STORAGE = BLOCK_ENTITIES.register("warehouse_storage", () -> BlockEntityType.Builder
                    .of(com.dsh.awr.warehouse.WarehouseStorageBlockEntity::new,
                            AwrBlocks.WAREHOUSE_STORAGE_SMALL.get(),
                            AwrBlocks.WAREHOUSE_STORAGE_MEDIUM.get(),
                            AwrBlocks.WAREHOUSE_STORAGE_LARGE.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<com.dsh.awr.warehouse.WarehouseInterfaceBlockEntity>>
            WAREHOUSE_INTERFACE = BLOCK_ENTITIES.register("warehouse_interface", () -> BlockEntityType.Builder
                    .of(com.dsh.awr.warehouse.WarehouseInterfaceBlockEntity::new,
                            AwrBlocks.WAREHOUSE_INTERFACE.get(),
                            AwrBlocks.WAREHOUSE_STOCK_VIEWER.get())
                    .build(null));

    private AwrBlockEntities() {
    }
}
