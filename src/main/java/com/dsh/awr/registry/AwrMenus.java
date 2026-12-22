package com.dsh.awr.registry;

import com.dsh.awr.AwrMod;
import com.dsh.awr.core.KingdomCoreMenu;
import com.dsh.awr.worksite.AwrWorksiteMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

import net.neoforged.neoforge.registries.DeferredHolder;

public final class AwrMenus {

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.MENU, AwrMod.MODID);

    public static final DeferredHolder<MenuType<?>,MenuType<KingdomCoreMenu>> KINGDOM_CORE = MENUS.register("kingdom_core",
            () -> IMenuTypeExtension.create(KingdomCoreMenu::new));

    /** 工作方块：客户端只需要方块坐标，库存由服务端容器同步。 */
    public static final DeferredHolder<MenuType<?>,MenuType<AwrWorksiteMenu>> WORKSITE = MENUS.register("worksite",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new AwrWorksiteMenu(id, inv, buf.readBlockPos())));

    /** 物资点：客户端要拿槽位数，所以 buffer 里塞 pos + slots。 */
    public static final DeferredHolder<MenuType<?>,MenuType<com.dsh.awr.warehouse.WarehouseStorageMenu>> WAREHOUSE_STORAGE =
            MENUS.register("warehouse_storage", () -> IMenuTypeExtension.create((id, inv, buf) ->
                    new com.dsh.awr.warehouse.WarehouseStorageMenu(id, inv, buf.readBlockPos(), buf.readVarInt())));

    /** 仓库面板：pos + 模式。 */
    public static final DeferredHolder<MenuType<?>,MenuType<com.dsh.awr.warehouse.WarehousePanelMenu>> WAREHOUSE_PANEL =
            MENUS.register("warehouse_panel", () -> IMenuTypeExtension.create((id, inv, buf) ->
                    new com.dsh.awr.warehouse.WarehousePanelMenu(id, inv, buf.readBlockPos(),
                            com.dsh.awr.warehouse.WarehousePanelMenu.Mode.values()[buf.readVarInt()])));

    public static final DeferredHolder<MenuType<?>,MenuType<com.dsh.awr.building.BuildMenu>> BUILD=MENUS.register("construction",
        ()->IMenuTypeExtension.create((id,inv,buf)->new com.dsh.awr.building.BuildMenu(id,inv,buf.readBlockPos(),null)));
    public static final DeferredHolder<MenuType<?>,MenuType<com.dsh.awr.guard.GuardMenu>> GUARDS=MENUS.register("guards",
        ()->IMenuTypeExtension.create((id,inv,buf)->new com.dsh.awr.guard.GuardMenu(id,inv,null)));
    private AwrMenus() {
    }
}
