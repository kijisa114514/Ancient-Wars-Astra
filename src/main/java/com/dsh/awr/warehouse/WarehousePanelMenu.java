package com.dsh.awr.warehouse;

import com.dsh.awr.registry.AwrMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 仓库面板（控制器 / 存取终端 / 库存查看器共用）。
 *
 * <p>三种模式的区别只在于「能点什么」：</p>
 * <ul>
 *   <li>{@code CONTROL}：显示订单，按钮 = 召唤信使 / 清空已完成；</li>
 *   <li>{@code INTERFACE}：点一行取一份到背包；手里拿东西时点「存入」把它存进网络；</li>
 *   <li>{@code VIEWER}：只读。</li>
 * </ul>
 */
public class WarehousePanelMenu extends AbstractContainerMenu {

    public enum Mode {
        CONTROL, VIEWER, INTERFACE
    }

    /** 召唤信使。 */
    public static final int BUTTON_SUMMON_COURIER = 0;
    /** 清空已完成订单。 */
    public static final int BUTTON_CLEAR_DONE = 1;
    /** 把主手物品存进网络。 */
    public static final int BUTTON_DEPOSIT_HELD = 2;
    /** 取第 N 行：{@code BUTTON_TAKE_BASE + row}。 */
    public static final int BUTTON_TAKE_BASE = 100;

    public static final int DATA_MEMBERS = 0;
    public static final int DATA_ORDERS = 1;
    public static final int DATA_DONE = 2;
    public static final int DATA_STOCK = 3;
    public static final int DATA_COUNT = 4;

    private final BlockPos pos;
    private final Mode mode;
    private final ContainerData data;

    /** 服务端：从方块实体推数据。 */
    public WarehousePanelMenu(int id, Inventory playerInventory, BlockPos pos, Mode mode) {
        this(id, playerInventory, pos, mode, null);
    }

    private WarehousePanelMenu(int id, Inventory playerInventory, BlockPos pos, Mode mode, ContainerData ignored) {
        super(AwrMenus.WAREHOUSE_PANEL.get(), id);
        this.pos = pos;this.world=playerInventory.player.level();
        this.mode = mode;
        this.data = new SimpleContainerData(DATA_COUNT);
        this.addDataSlots(this.data);

        // 只放玩家背包，方便界面里拖动物品
        int invY = 142;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 16 + col * 18, invY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 16 + col * 18, invY + 58));
        }
    }

    private final net.minecraft.world.level.Level world;
    private int refresh;
    @Override public void broadcastChanges(){
        if(!world.isClientSide && refresh++%20==0){
            var be=world.getBlockEntity(pos);
            syncFrom(be);
            if(be instanceof WarehouseInterfaceBlockEntity || be instanceof WarehouseControlBlockEntity)
                world.sendBlockUpdated(pos,be.getBlockState(),be.getBlockState(),2);
        }
        super.broadcastChanges();
    }
    public BlockPos pos() {
        return pos;
    }

    public Mode mode() {
        return mode;
    }

    public int members() {
        return data.get(DATA_MEMBERS);
    }

    public int orderCount() {
        return data.get(DATA_ORDERS);
    }

    public int doneCount() {
        return data.get(DATA_DONE);
    }

    public int stockCount() {
        return data.get(DATA_STOCK);
    }

    /** 服务端定期把真实数字塞进 data（客户端读同一份）。 */
    public void syncFrom(BlockEntity be) {
        if (be instanceof WarehouseControlBlockEntity control) {
            data.set(DATA_MEMBERS, control.members().size());
            data.set(DATA_ORDERS, control.orders().size());
            data.set(DATA_DONE, control.doneOrderCount());
            data.set(DATA_STOCK, control.viewList().size());
        } else if (be instanceof WarehouseInterfaceBlockEntity terminal) {
            data.set(DATA_MEMBERS, 0);
            data.set(DATA_ORDERS, 0);
            data.set(DATA_DONE, 0);
            data.set(DATA_STOCK, terminal.stock().size());
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player) || mode==Mode.VIEWER || !(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        BlockEntity be = serverLevel.getBlockEntity(pos);
        if (be instanceof WarehouseControlBlockEntity control) {
            if (id == BUTTON_SUMMON_COURIER) {
                return com.dsh.awr.core.Recruitment.courier(serverPlayer,control);
            }
            if (id == BUTTON_CLEAR_DONE) {
                control.clearDoneOrders();
                return true;
            }
        }
        if (be instanceof WarehouseInterfaceBlockEntity terminal) {
            if (id == BUTTON_DEPOSIT_HELD) {
                return terminal.depositFromPlayer(serverPlayer);
            }

        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        var be=world.getBlockEntity(pos);
        if(!(be instanceof WarehouseControlBlockEntity && mode==Mode.CONTROL) &&
           !(be instanceof WarehouseInterfaceBlockEntity t && (t.isViewer()?mode==Mode.VIEWER:mode==Mode.INTERFACE)))return false;
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }
}
