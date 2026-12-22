package com.dsh.awr.warehouse;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;

/**
 * 一条「信使订单」：把某种物品从 A 物资点搬到 B 物资点。
 *
 * <p>对应 AW2 的 {@code RoutingOrderData.RouteEntry}：AW2 把它存在一个「命令书」物品里，
 * AWR 先简化成直接存在仓库控制器的订单表里（少一个物品、少一层 GUI），语义一致：
 * 一条订单 = 一种物品 + 起点 + 终点 + 数量。</p>
 */
public final class WarehouseOrder {

    /** 订单自己的 id（信使记的是这个，不是下标）。 */
    public UUID id = UUID.randomUUID();
    public final ItemStack filter;
    public BlockPos from;
    public BlockPos to;
    public int amount;
    public boolean collection;
    /** 已经被哪个信使领走（null 表示还没人接）。 */
    @Nullable
    public UUID courier;
    public boolean done;

    public WarehouseOrder(ItemStack filter, BlockPos from, BlockPos to, int amount) {
        this.filter = filter.copy();
        this.filter.setCount(1);
        this.from = from;
        this.to = to;
        this.amount = amount;
    }

    public String describe() {
        return filter.getHoverName().getString() + " x" + amount + " : "
                + from.getX() + "," + from.getY() + "," + from.getZ() + " -> "
                + to.getX() + "," + to.getY() + "," + to.getZ()
                + (done ? " [完成]" : courier == null ? " [待接单]" : " [配送中]");
    }

    public CompoundTag save(net.minecraft.core.HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.put("Filter", filter.saveOptional(provider));
        tag.put("From", NbtUtils.writeBlockPos(from));
        tag.put("To", NbtUtils.writeBlockPos(to));
        tag.putInt("Amount", amount);tag.putBoolean("Collection",collection);
        tag.putBoolean("Done", done);
        if (courier != null) {
            tag.putUUID("Courier", courier);
        }
        return tag;
    }

    public static WarehouseOrder load(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        ItemStack filter = ItemStack.parseOptional(provider,tag.getCompound("Filter"));
        BlockPos from = NbtUtils.readBlockPos(tag,"From").orElse(BlockPos.ZERO);
        BlockPos to = NbtUtils.readBlockPos(tag,"To").orElse(BlockPos.ZERO);
        WarehouseOrder order = new WarehouseOrder(filter, from, to, tag.getInt("Amount"));
        if(tag.hasUUID("Id"))order.id=tag.getUUID("Id");
        order.done = tag.getBoolean("Done");order.collection=tag.getBoolean("Collection");
        if (tag.hasUUID("Courier")) {
            order.courier = tag.getUUID("Courier");
        }
        return order;
    }
}
