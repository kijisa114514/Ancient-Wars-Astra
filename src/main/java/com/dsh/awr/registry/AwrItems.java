package com.dsh.awr.registry;

import com.dsh.awr.AwrMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import net.neoforged.neoforge.registries.DeferredHolder;

public final class AwrItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.ITEM, AwrMod.MODID);

    /** 创造页签必须走 DeferredRegister；1.20.1 的注册表键是 {@link Registries#CREATIVE_MODE_TAB}。 */
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AwrMod.MODID);

    public static final DeferredHolder<Item,Item> RADIO=ITEMS.register("radio",com.dsh.awr.item.Radio::new);
    public static final DeferredHolder<Item,Item> FLAG=ITEMS.register("command_flag",com.dsh.awr.item.CommandFlag::new);
    public static final DeferredHolder<Item,Item> GARRISON=ITEMS.register("garrison_order",com.dsh.awr.item.GarrisonOrder::new);
    public static final DeferredHolder<Item,Item> KINGDOM_CORE = ITEMS.register("kingdom_core",
            () -> new BlockItem(AwrBlocks.KINGDOM_CORE.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> TEST_WORKSITE = ITEMS.register("test_worksite",
            () -> new BlockItem(AwrBlocks.TEST_WORKSITE.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> ANIMAL_PEN = ITEMS.register("animal_pen",
            () -> new BlockItem(AwrBlocks.ANIMAL_PEN.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> CROP_FARM = ITEMS.register("crop_farm",
            () -> new BlockItem(AwrBlocks.CROP_FARM.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> TREE_FARM = ITEMS.register("tree_farm",
            () -> new BlockItem(AwrBlocks.TREE_FARM.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> MINE_FARM = ITEMS.register("mine_farm",
            () -> new BlockItem(AwrBlocks.MINE_FARM.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> FOUNDRY_FENCE=ITEMS.register("foundry_fence",
            ()->new BlockItem(AwrBlocks.FOUNDRY_FENCE.get(),new Item.Properties()));
    public static final DeferredHolder<Item,Item> AIRFIELD=ITEMS.register("airfield",
            ()->new BlockItem(AwrBlocks.AIRFIELD.get(),new Item.Properties()));
    public static final DeferredHolder<Item,Item> DRUID_HUT=ITEMS.register("druid_hut",
            ()->new BlockItem(AwrBlocks.DRUID_HUT.get(),new Item.Properties()));
    public static final DeferredHolder<Item,Item> STABLE=ITEMS.register("stable",
            ()->new BlockItem(AwrBlocks.STABLE.get(),new Item.Properties()));
    public static final DeferredHolder<Item,Item> FOUNDRY=ITEMS.register("foundry",
            ()->new BlockItem(AwrBlocks.FOUNDRY.get(),new Item.Properties()));
    public static final DeferredHolder<Item,Item> FISH_FARM = ITEMS.register("fish_farm",
            () -> new BlockItem(AwrBlocks.FISH_FARM.get(), new Item.Properties()));

    // ------------------------------------------------------------------ 仓库

    public static final DeferredHolder<Item,Item> WAREHOUSE_CONTROL = ITEMS.register("warehouse_control",
            () -> new BlockItem(AwrBlocks.WAREHOUSE_CONTROL.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> WAREHOUSE_STORAGE_SMALL = ITEMS.register("warehouse_storage_small",
            () -> new BlockItem(AwrBlocks.WAREHOUSE_STORAGE_SMALL.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> WAREHOUSE_STORAGE_MEDIUM = ITEMS.register("warehouse_storage_medium",
            () -> new BlockItem(AwrBlocks.WAREHOUSE_STORAGE_MEDIUM.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> WAREHOUSE_STORAGE_LARGE = ITEMS.register("warehouse_storage_large",
            () -> new BlockItem(AwrBlocks.WAREHOUSE_STORAGE_LARGE.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> WAREHOUSE_INTERFACE = ITEMS.register("warehouse_interface",
            () -> new BlockItem(AwrBlocks.WAREHOUSE_INTERFACE.get(), new Item.Properties()));

    public static final DeferredHolder<Item,Item> WAREHOUSE_STOCK_VIEWER = ITEMS.register("warehouse_stock_viewer",
            () -> new BlockItem(AwrBlocks.WAREHOUSE_STOCK_VIEWER.get(), new Item.Properties()));

    public static final DeferredHolder<CreativeModeTab,CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.awr"))
                    .icon(() -> new ItemStack(KINGDOM_CORE.get()))
                    .displayItems((params, output) -> {
                        output.accept(KINGDOM_CORE.get());
                        output.accept(TEST_WORKSITE.get());
                        output.accept(ANIMAL_PEN.get());
                        output.accept(CROP_FARM.get());
                        output.accept(TREE_FARM.get());
                        output.accept(MINE_FARM.get());
                        output.accept(FISH_FARM.get());output.accept(FOUNDRY.get());output.accept(STABLE.get());output.accept(DRUID_HUT.get());output.accept(AIRFIELD.get());output.accept(GARRISON.get());output.accept(FLAG.get());output.accept(RADIO.get());output.accept(FOUNDRY_FENCE.get());
                        output.accept(WAREHOUSE_CONTROL.get());
                        output.accept(WAREHOUSE_STORAGE_SMALL.get());
                        output.accept(WAREHOUSE_STORAGE_MEDIUM.get());
                        output.accept(WAREHOUSE_STORAGE_LARGE.get());
                        output.accept(WAREHOUSE_INTERFACE.get());
                        output.accept(WAREHOUSE_STOCK_VIEWER.get());
                    })
                    .build());

    private AwrItems() {
    }
}
