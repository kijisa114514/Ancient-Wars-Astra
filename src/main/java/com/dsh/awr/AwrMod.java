package com.dsh.awr;

import com.dsh.awr.block.ChairBlock;
import com.dsh.awr.block.TownHallBlock;
import com.dsh.awr.block.TownHallBlockEntity;
import com.dsh.awr.block.UnitStationBlock;
import com.dsh.awr.block.UnitStationBlockEntity;
import com.dsh.awr.entity.FactionUnit;
import com.dsh.awr.entity.SiegeEngine;
import com.dsh.awr.entity.SiegeBolt;
import com.dsh.awr.entity.SiegeShot;
import com.dsh.awr.item.SiegeEngineItem;
import com.dsh.awr.menu.SiegeEngineMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.List;

@Mod(AwrMod.MODID)
public final class AwrMod {
    public static final String MODID = "awr";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    public static final java.util.function.Supplier<net.minecraft.sounds.SoundEvent> MACHINE_GUN =
            SOUNDS.register("machine_gun", id -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id));
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<SiegeEngineMenu>> SIEGE_ENGINE_MENU =
            MENUS.register("siege_engine", () -> IMenuTypeExtension.create(
                    (id, inv, buf) -> new SiegeEngineMenu(id, inv, buf.readInt())));

    public static final DeferredHolder<EntityType<?>, EntityType<com.dsh.awr.guard.Guard>> GUARD =
        ENTITIES.register("guard",()->EntityType.Builder.<com.dsh.awr.guard.Guard>of(com.dsh.awr.guard.Guard::new,MobCategory.CREATURE)
            .sized(.6f,1.8f).noSave().clientTrackingRange(10).build("awr:guard"));
    public static final DeferredHolder<EntityType<?>, EntityType<FactionUnit>> FACTION_UNIT =
            ENTITIES.register("faction_unit", () -> EntityType.Builder
                    .of(FactionUnit::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build("awr:faction_unit"));

    public static final DeferredHolder<EntityType<?>, EntityType<SiegeBolt>> SIEGE_BOLT =
            ENTITIES.register("siege_bolt", () -> EntityType.Builder.<SiegeBolt>of(SiegeBolt::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(1).build("awr:siege_bolt"));

    public static final DeferredHolder<EntityType<?>, EntityType<SiegeShot>> SIEGE_SHOT =
            ENTITIES.register("siege_shot", () -> EntityType.Builder.<SiegeShot>of(SiegeShot::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(1).build("awr:siege_shot"));

    public static final DeferredHolder<EntityType<?>, EntityType<SiegeEngine>> SIEGE_ENGINE =
            ENTITIES.register("siege_engine", () -> EntityType.Builder
                    .of(SiegeEngine::new, MobCategory.MISC)
                    .sized(1.2F, 1.4F)
                    .clientTrackingRange(10)
                    .build("awr:siege_engine"));

    public static final DeferredItem<Item> CATAPULT_STAND_TURRET_ITEM = ITEMS.register("catapult_stand_turret", () -> new SiegeEngineItem(SiegeEngine.Type.CATAPULT_STAND_TURRET, new Item.Properties()));
    public static final DeferredItem<Item> CATAPULT_MOBILE_ITEM = ITEMS.register("catapult_mobile", () -> new SiegeEngineItem(SiegeEngine.Type.CATAPULT_MOBILE, new Item.Properties()));
    public static final DeferredItem<Item> CATAPULT_MOBILE_TURRET_ITEM = ITEMS.register("catapult_mobile_turret", () -> new SiegeEngineItem(SiegeEngine.Type.CATAPULT_MOBILE_TURRET, new Item.Properties()));
    public static final DeferredItem<Item> BALLISTA_STAND_TURRET_ITEM = ITEMS.register("ballista_stand_turret", () -> new SiegeEngineItem(SiegeEngine.Type.BALLISTA_STAND_TURRET, new Item.Properties()));
    public static final DeferredItem<Item> BALLISTA_MOBILE_ITEM = ITEMS.register("ballista_mobile", () -> new SiegeEngineItem(SiegeEngine.Type.BALLISTA_MOBILE, new Item.Properties()));
    public static final DeferredItem<Item> BALLISTA_MOBILE_TURRET_ITEM = ITEMS.register("ballista_mobile_turret", () -> new SiegeEngineItem(SiegeEngine.Type.BALLISTA_MOBILE_TURRET, new Item.Properties()));
    public static final DeferredItem<Item> MOSIN=ITEMS.register("mosin_9130_brass",()->new com.dsh.awr.item.NpcGun(false));
    public static final java.util.List<DeferredItem<com.dsh.awr.item.Backpack>> PACKS=java.util.stream.IntStream.rangeClosed(1,4)
        .mapToObj(row->ITEMS.register("backpack_"+(row*9),()->new com.dsh.awr.item.Backpack(row))).toList();
    public static final DeferredItem<Item> BAZOOKA=ITEMS.register("bazooka_m1a1_brass",()->new com.dsh.awr.item.NpcGun(true));
    public static final DeferredHolder<EntityType<?>,EntityType<com.dsh.awr.entity.Kestrel>> KESTREL=ENTITIES.register("kestrel",()->EntityType.Builder.of(com.dsh.awr.entity.Kestrel::new,MobCategory.MISC).sized(2.2f,3.25f).clientTrackingRange(24).updateInterval(1).build("awr:kestrel"));
    public static final DeferredItem<Item> KESTREL_ITEM=ITEMS.register("kestrel",com.dsh.awr.entity.Kestrel.Kit::new);
    public static final DeferredItem<Item> AIR_ORDER=ITEMS.register("air_order",com.dsh.awr.entity.Kestrel.Order::new);
    public static final DeferredItem<Item> PONTOON_ITEM=ITEMS.register("pontoon_bridge",()->new SiegeEngineItem(SiegeEngine.Type.PONTOON_BRIDGE,new Item.Properties()));
    public static final DeferredItem<Item> HEAVY_LADDER_ITEM = ITEMS.register("heavy_ladder", () -> new SiegeEngineItem(SiegeEngine.Type.HEAVY_LADDER,new Item.Properties()));
    public static final DeferredItem<Item> BATTERING_RAM_ITEM = ITEMS.register("battering_ram", () -> new SiegeEngineItem(SiegeEngine.Type.BATTERING_RAM, new Item.Properties()));
    public static final DeferredItem<Item> CANNON_STAND_TURRET_ITEM = ITEMS.register("cannon_stand_turret", () -> new SiegeEngineItem(SiegeEngine.Type.CANNON_STAND_TURRET, new Item.Properties()));
    public static final DeferredItem<Item> CANNON_MOBILE_ITEM = ITEMS.register("cannon_mobile", () -> new SiegeEngineItem(SiegeEngine.Type.CANNON_MOBILE, new Item.Properties()));
    public static final DeferredItem<Item> HWACHA_ITEM = ITEMS.register("hwacha", () -> new SiegeEngineItem(SiegeEngine.Type.HWACHA, new Item.Properties()));
    public static final DeferredItem<Item> TREBUCHET_STAND_TURRET_ITEM = ITEMS.register("trebuchet_stand_turret", () -> new SiegeEngineItem(SiegeEngine.Type.TREBUCHET_STAND_TURRET, new Item.Properties()));
    public static final DeferredItem<Item> TREBUCHET_MOBILE_ITEM = ITEMS.register("trebuchet_mobile", () -> new SiegeEngineItem(SiegeEngine.Type.TREBUCHET_MOBILE, new Item.Properties()));
    public static final DeferredItem<Item> TREBUCHET_GIANT_ITEM = ITEMS.register("trebuchet_giant", () -> new SiegeEngineItem(SiegeEngine.Type.TREBUCHET_GIANT, new Item.Properties()));
    public static final DeferredItem<Item> CHEST_CART_ITEM = ITEMS.register("chest_cart", () -> new SiegeEngineItem(SiegeEngine.Type.CHEST_CART, new Item.Properties()));
    public static final DeferredItem<Item> BOAT_BALLISTA_ITEM = ITEMS.register("boat_ballista", () -> new SiegeEngineItem(SiegeEngine.Type.BOAT_BALLISTA, new Item.Properties()));
    public static final DeferredItem<Item> BOAT_CATAPULT_ITEM = ITEMS.register("boat_catapult", () -> new SiegeEngineItem(SiegeEngine.Type.BOAT_CATAPULT, new Item.Properties()));
    public static final DeferredItem<Item> BOAT_TRANSPORT_ITEM = ITEMS.register("boat_transport", () -> new SiegeEngineItem(SiegeEngine.Type.BOAT_TRANSPORT, new Item.Properties()));
    private static final java.util.List<DeferredItem<Item>> VEHICLE_TIERS=new java.util.ArrayList<>();
    public static final java.util.List<DeferredItem<Item>> VEHICLE_KITS=new java.util.ArrayList<>();
    static {
        for(SiegeEngine.Type type: SiegeEngine.Type.values()) for(int i=type.brass()?1:2;i<=5;i++) {
            int tier=i;
            VEHICLE_TIERS.add(ITEMS.register(tier==1?type.id:type.id+"_tier_"+tier,
                () -> new SiegeEngineItem(type,new Item.Properties(),tier)));
        }
        for(String kit: java.util.List.of("upgrade_speed","upgrade_aim","upgrade_reload","upgrade_power","upgrade_turret_pitch","upgrade_pitch_up","upgrade_pitch_down","armor_stone","armor_iron","armor_obsidian"))
            VEHICLE_KITS.add(ITEMS.register(kit,()->new Item(new Item.Properties())));
    }
    public static final DeferredItem<Item> BALLISTA_ITEM = ITEMS.register("ballista",
            () -> new SiegeEngineItem(SiegeEngine.Type.BALLISTA, new Item.Properties()));
    public static final DeferredItem<Item> CATAPULT_ITEM = ITEMS.register("catapult",
            () -> new SiegeEngineItem(SiegeEngine.Type.CATAPULT, new Item.Properties()));
    public static final DeferredItem<Item> TREBUCHET_ITEM = ITEMS.register("trebuchet",
            () -> new SiegeEngineItem(SiegeEngine.Type.TREBUCHET, new Item.Properties()));
    public static final DeferredItem<Item> CANNON_ITEM = ITEMS.register("cannon",
            () -> new SiegeEngineItem(SiegeEngine.Type.CANNON, new Item.Properties()));

    // AW2 工程器中间材料（1.12 ancientwarfarevehicle:misc）。
    public static final DeferredItem<Item> ROUGH_WOOD = ITEMS.register("rough_wood",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> ROUGH_IRON = ITEMS.register("rough_iron",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TORSION_UNIT = ITEMS.register("torsion_unit",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> EQUIPMENT_BAY = ITEMS.register("equipment_bay",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> COUNTER_WEIGHT_UNIT = ITEMS.register("counter_weight_unit",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> POWDER_CASE = ITEMS.register("powder_case",
            () -> new Item(new Item.Properties()));

    public static final DeferredBlock<Block> UNIT_STATION = BLOCKS.register("unit_station",
            () -> new UnitStationBlock(Block.Properties.of()
                    .noCollission()
                    .noOcclusion()
                    .strength(0.2F)
                    .sound(SoundType.STONE)
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)));

    public static final DeferredItem<BlockItem> UNIT_STATION_ITEM =
            ITEMS.registerSimpleBlockItem("unit_station", UNIT_STATION);

    public static final DeferredBlock<Block> TOWN_HALL = BLOCKS.register("town_hall",
            () -> new TownHallBlock(Block.Properties.of()
                    .noCollission()
                    .noOcclusion()
                    .strength(0.5F)
                    .sound(SoundType.WOOD)));

    public static final DeferredItem<BlockItem> TOWN_HALL_ITEM =
            ITEMS.registerSimpleBlockItem("town_hall", TOWN_HALL);

    public static final DeferredBlock<ChairBlock> CHAIR =
            BLOCKS.register("chair", () -> new ChairBlock(decorProps()));
    public static final DeferredItem<BlockItem> CHAIR_ITEM =
            ITEMS.registerSimpleBlockItem("chair", CHAIR);

    public static final List<DeferredBlock<Block>> DECOR = registerDecor();

    private static List<DeferredBlock<Block>> registerDecor() {
        List<DeferredBlock<Block>> list = new ArrayList<>();
        for (String id : List.of(
                "stool", "table", "bench", "urn",
                "gravestone_1", "gravestone_2", "gravestone_3", "gravestone_4",
                "gravestone_5", "gravestone_6", "gravestone_7", "gravestone_8",
                "altar_candle", "altar_long_cloth", "altar_short_cloth", "fire_pit",
                "wooden_post", "protection_flag", "brazier_flame", "brazier_ember",
                "coin_stack_gold", "coin_stack_silver", "coin_stack_copper", "coin_stack_ancient",
                "altar_lectern", "altar_sun", "drafting_station",
                "goblin_totem_1", "goblin_totem_2", "goblin_totem_2_lit",
                "orc_totem_1", "orc_totem_2", "orc_totem_2_lit",
                "scissor_seat", "structure_scanner_block", "tribal_stool",
                "wooden_coffin", "stone_coffin", "golden_idol", "wooden_throne", "tribal_chair",
                "golden_throne_bottom", "golden_throne_top",
                "gibbet_bottom", "gibbet_top",
                "iron_cage_bottom", "iron_cage_top",
                "stake_bottom", "stake_top",
                "stretching_rack_north", "stretching_rack_south",
                "totem_part_base", "totem_part_mid", "totem_part_top", "totem_part_wings",
                "totem_part_elephant_body", "totem_part_elephant_left", "totem_part_elephant_right",
                "totem_part_irminsul_base", "totem_part_irminsul_mid", "totem_part_irminsul_side",
                "totem_part_irminsul_top", "totem_part_mid_alt")) {
            DeferredBlock<Block> block = BLOCKS.register(id, () -> new Block(decorProps()));
            ITEMS.registerSimpleBlockItem(id, block);
            list.add(block);
        }
        return List.copyOf(list);
    }

    private static BlockBehaviour.Properties decorProps() {
        return BlockBehaviour.Properties.of()
                .noCollission()
                .noOcclusion()
                .strength(0.5F)
                .sound(SoundType.WOOD);
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UnitStationBlockEntity>> UNIT_STATION_BE =
            BLOCK_ENTITIES.register("unit_station",
                    () -> BlockEntityType.Builder.of(UnitStationBlockEntity::new, UNIT_STATION.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TownHallBlockEntity>> TOWN_HALL_BE =
            BLOCK_ENTITIES.register("town_hall",
                    () -> BlockEntityType.Builder.of(TownHallBlockEntity::new, TOWN_HALL.get()).build(null));

    public AwrMod(IEventBus modBus,net.neoforged.fml.ModContainer container) {
        com.dsh.awr.registry.AwrBlocks.BLOCKS.register(modBus);
        com.dsh.awr.registry.AwrItems.ITEMS.register(modBus);
        com.dsh.awr.registry.AwrItems.TABS.register(modBus);
        com.dsh.awr.registry.AwrBlockEntities.BLOCK_ENTITIES.register(modBus);
        com.dsh.awr.registry.AwrMenus.MENUS.register(modBus);
        com.dsh.awr.entity.AwrEntities.ENTITY_TYPES.register(modBus);
        modBus.addListener(com.dsh.awr.entity.AwrEntities::registerAttributes);
        modBus.addListener(com.dsh.awr.network.AwrNetwork::register);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON,AwrConfig.SPEC,"awr-common.toml");
        SOUNDS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ENTITIES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(this::addCreative);
        modBus.addListener(AwrMod::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(GUARD.get(),FactionUnit.createAttributes()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE,28.0D)
            .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,40)
            .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,1)
            .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,0).build());
        event.put(FACTION_UNIT.get(), FactionUnit.createAttributes().build());
        event.put(SIEGE_ENGINE.get(), SiegeEngine.createAttributes().build());
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(UNIT_STATION_ITEM);
            event.accept(TOWN_HALL_ITEM);
            event.accept(CHAIR_ITEM);
            event.accept(CATAPULT_STAND_TURRET_ITEM);
            event.accept(CATAPULT_MOBILE_ITEM);
            event.accept(CATAPULT_MOBILE_TURRET_ITEM);
            event.accept(BALLISTA_STAND_TURRET_ITEM);
            event.accept(BALLISTA_MOBILE_ITEM);
            event.accept(BALLISTA_MOBILE_TURRET_ITEM);
            event.accept(BATTERING_RAM_ITEM);event.accept(HEAVY_LADDER_ITEM);event.accept(PONTOON_ITEM);event.accept(KESTREL_ITEM);event.accept(AIR_ORDER);event.accept(MOSIN);event.accept(BAZOOKA);PACKS.forEach(pack->event.accept(pack.get()));
            event.accept(CANNON_STAND_TURRET_ITEM);
            event.accept(CANNON_MOBILE_ITEM);
            event.accept(HWACHA_ITEM);
            event.accept(TREBUCHET_STAND_TURRET_ITEM);
            event.accept(TREBUCHET_MOBILE_ITEM);
            event.accept(TREBUCHET_GIANT_ITEM);
            event.accept(CHEST_CART_ITEM);
            event.accept(BOAT_BALLISTA_ITEM);
            event.accept(BOAT_CATAPULT_ITEM);
            event.accept(BOAT_TRANSPORT_ITEM);
            event.accept(BALLISTA_ITEM);
            event.accept(CATAPULT_ITEM);
            event.accept(TREBUCHET_ITEM);
            event.accept(CANNON_ITEM);
            VEHICLE_TIERS.forEach(item->event.accept(item.get()));
            VEHICLE_KITS.forEach(item->event.accept(item.get()));
            event.accept(ROUGH_WOOD);
            event.accept(ROUGH_IRON);
            event.accept(TORSION_UNIT);
            event.accept(EQUIPMENT_BAY);
            event.accept(COUNTER_WEIGHT_UNIT);
            event.accept(POWDER_CASE);
            for (DeferredBlock<Block> block : DECOR) {
                event.accept(block.get());
            }
        }
    }
}

