package com.dsh.awr.warehouse;

import com.dsh.awr.registry.AwrMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 物资点界面（对应 AW2 的 {@code WarehouseStorageMenu}）：上面 27/45/54 格，下面玩家背包。
 */
public class WarehouseStorageMenu extends AbstractContainerMenu {

    private final Container container;
    private final BlockPos pos;
    private final int storageSlots;

    /** 服务端：直接挂方块实体。 */
    public WarehouseStorageMenu(int id, Inventory playerInventory, WarehouseStorageBlockEntity storage) {
        this(id, playerInventory, storage, storage.getBlockPos(), storage.slots());
    }

    private WarehouseStorageMenu(int id, Inventory playerInventory, Container container, BlockPos pos, int slots) {
        super(AwrMenus.WAREHOUSE_STORAGE.get(), id);
        this.container = container;
        this.pos = pos;
        this.storageSlots = slots;

        container.startOpen(playerInventory.player);
        int rows = (slots + 8) / 9;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                if (index >= slots) {
                    break;
                }
                this.addSlot(new Slot(container, index, 8 + col * 18, 18 + row * 18));
            }
        }
        int invY = 18 + rows * 18 + 14;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, invY + 58));
        }
    }

    /** 客户端：靠 openScreen 传来的槽位数搭一个空壳。 */
    public WarehouseStorageMenu(int id, Inventory playerInventory, BlockPos pos, int slots) {
        this(id, playerInventory, new SimpleContainer(slots), pos, slots);
    }

    public BlockPos pos() {
        return pos;
    }

    public int storageSlots() {
        return storageSlots;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return result;
        }
        ItemStack stack = slot.getItem();
        result = stack.copy();
        if (index < storageSlots) {
            // 物资点 -> 玩家背包
            if (!this.moveItemStackTo(stack, storageSlots, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // 玩家背包 -> 物资点
            if (!this.moveItemStackTo(stack, 0, storageSlots, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }
}
