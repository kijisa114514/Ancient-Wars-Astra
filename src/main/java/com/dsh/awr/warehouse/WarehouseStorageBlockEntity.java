package com.dsh.awr.warehouse;

import com.dsh.awr.registry.AwrBlockEntities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 物资点（对应 AW2 的 warehouse_storage_{small,medium,large}）。
 *
 * <p>纯容器：{@link #insert} 往里塞、{@link #extract} 按物品取、{@link #count} 数总量。
 * 不做过滤与优先级 —— AW2 的过滤槽先不搬，等仓库主线跑通再加。</p>
 */
public class WarehouseStorageBlockEntity extends BaseContainerBlockEntity {

    private NonNullList<ItemStack> items;
    private int slots;

    public WarehouseStorageBlockEntity(BlockPos pos, BlockState state) {
        this(pos, state, slotsFor(state));
    }

    public WarehouseStorageBlockEntity(BlockPos pos, BlockState state, int slots) {
        super(AwrBlockEntities.WAREHOUSE_STORAGE.get(), pos, state);
        this.slots = slots;
        this.items = NonNullList.withSize(slots, ItemStack.EMPTY);
    }

    /** 方块决定容量：小 27 / 中 45 / 大 54。 */
    public static int slotsFor(BlockState state) {
        if (state.getBlock() instanceof WarehouseBlock block) {
            return block.storageSlots();
        }
        return 27;
    }

    public int slots() {
        return slots;
    }

    // ------------------------------------------------------------------ 入库/出库

    /** 往容器里塞，返回塞不下的部分。 */
    public ItemStack insert(ItemStack stack) {
        ItemStack remainder = stack.copy();
        // 先叠到已有同类
        for (int i = 0; i < slots && !remainder.isEmpty(); i++) {
            ItemStack slot = items.get(i);
            if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, remainder)) {
                continue;
            }
            int space = slot.getMaxStackSize() - slot.getCount();
            if (space <= 0) {
                continue;
            }
            int move = Math.min(space, remainder.getCount());
            slot.grow(move);
            remainder.shrink(move);
        }
        // 再找空位
        for (int i = 0; i < slots && !remainder.isEmpty(); i++) {
            if (items.get(i).isEmpty()) {
                int move = Math.min(remainder.getMaxStackSize(), remainder.getCount());
                ItemStack copy = remainder.copy();
                copy.setCount(move);
                items.set(i, copy);
                remainder.shrink(move);
            }
        }
        if (remainder.getCount() != stack.getCount()) {
            setChanged();
        }
        return remainder;
    }

    /** 按物品取最多 amount 个，返回实际取出的栈。 */
    public ItemStack extract(ItemStack filter, int amount) {
        if (filter.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        int left = amount;
        ItemStack out = ItemStack.EMPTY;
        for (int i = 0; i < slots && left > 0; i++) {
            ItemStack slot = items.get(i);
            if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, filter)) {
                continue;
            }
            int move = Math.min(left, slot.getCount());
            if (out.isEmpty()) {
                out = slot.copy();
                out.setCount(move);
            } else {
                out.grow(move);
            }
            slot.shrink(move);
            if (slot.isEmpty()) {
                items.set(i, ItemStack.EMPTY);
            }
            left -= move;
        }
        if (!out.isEmpty()) {
            setChanged();
        }
        return out;
    }

    /** 某物品在这个物资点里有多少。 */
    public int count(ItemStack filter) {
        int total = 0;
        for (ItemStack slot : items) {
            if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, filter)) {
                total += slot.getCount();
            }
        }
        return total;
    }

    /** 非空槽位（给控制器聚合用）。 */
    public List<ItemStack> stacks() {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack slot : items) {
            if (!slot.isEmpty()) {
                out.add(slot.copy());
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ Container

    @Override
    public int getContainerSize() {
        return slots;
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack out = ContainerHelper.removeItem(items, slot, amount);
        if (!out.isEmpty()) {
            setChanged();
        }
        return out;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (stack.getCount() > stack.getMaxStackSize()) {
            stack.setCount(stack.getMaxStackSize());
        }
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.awr.warehouse_storage");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInventory) {
        return new WarehouseStorageMenu(id, playerInventory, this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        if (tag.contains("Slots")) {
            int newSlots = tag.getInt("Slots");
            if (newSlots > 0 && newSlots != slots) {
                slots = newSlots;
                items = NonNullList.withSize(slots, ItemStack.EMPTY);
            }
        }
        items = NonNullList.withSize(slots, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items,provider);
    }

    @Override
    protected void saveAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        tag.putInt("Slots", slots);
        ContainerHelper.saveAllItems(tag, items,provider);
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Slots", slots);
        ContainerHelper.saveAllItems(tag, items,provider);
        return tag;
    }

    @Override protected net.minecraft.core.NonNullList<ItemStack> getItems(){return items;}
    @Override protected void setItems(net.minecraft.core.NonNullList<ItemStack> value){items=value;}
}
