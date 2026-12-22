package com.dsh.awr.warehouse;

import com.dsh.awr.registry.AwrBlockEntities;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 存取终端 / 库存查看器共用的方块实体（对应 AW2 的 {@code warehouse_interface} 与
 * {@code warehouse_stock_viewer}）。
 *
 * <p>自己**不存货**：存取终端把玩家点的那一行直接翻译成「对最近控制器做一次取/存」，
 * 查看器只把控制器的库存列表抄出来给界面看。</p>
 */
public class WarehouseInterfaceBlockEntity extends BaseContainerBlockEntity {

    private final WarehouseBlock.Kind kind;
    /** 客户端收到的库存快照。 */
    private final List<ItemStack> clientStock = new ArrayList<>();
    /** 绑定的控制器（可以没绑，用到时再按范围找）。 */
    @Nullable
    private BlockPos linked;

    public WarehouseInterfaceBlockEntity(BlockPos pos, BlockState state) {
        this(pos,state,state.is(com.dsh.awr.registry.AwrBlocks.WAREHOUSE_STOCK_VIEWER.get()) ? WarehouseBlock.Kind.VIEWER : WarehouseBlock.Kind.INTERFACE);
    }

    public WarehouseInterfaceBlockEntity(BlockPos pos, BlockState state, WarehouseBlock.Kind kind) {
        super(AwrBlockEntities.WAREHOUSE_INTERFACE.get(), pos, state);
        this.kind = kind;
    }

    public WarehouseBlock.Kind kind() {
        return kind;
    }

    public boolean isViewer() {
        return kind == WarehouseBlock.Kind.VIEWER;
    }

    @Nullable
    public BlockPos linked() {
        return linked;
    }

    public void setLinked(@Nullable BlockPos pos) {
        this.linked = pos;
        setChanged();
    }

    /** 找控制器：优先显式绑定的，其次 48 格内最近的。 */
    @Nullable
    public WarehouseControlBlockEntity control() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        if (linked != null && serverLevel.getBlockEntity(linked) instanceof WarehouseControlBlockEntity bound) {
            return bound;
        }
        WarehouseControlBlockEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -16; dx <= 16; dx++) {
            for (int dy = -6; dy <= 6; dy++) {
                for (int dz = -16; dz <= 16; dz++) {
                    BlockPos p = worldPosition.offset(dx, dy, dz);
                    if(serverLevel.hasChunkAt(p) && serverLevel.getBlockEntity(p) instanceof WarehouseControlBlockEntity control) {
                        double dist = p.distSqr(worldPosition);
                        if (dist < bestDist) {
                            bestDist = dist;
                            best = control;
                        }
                    }
                }
            }
        }
        if (best != null) {
            linked = best.getBlockPos();
        }
        return best;
    }

    public List<ItemStack> stock() {
        if (level != null && level.isClientSide) {
            return clientStock;
        }
        WarehouseControlBlockEntity control = control();
        return control == null ? new ArrayList<>() : control.viewList();
    }

    // ------------------------------------------------------------------ Container（只读占位，避免 GUI 槽位）

    @Override
    public int getContainerSize() {
        return 0;
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable(isViewer() ? "container.awr.warehouse_stock_viewer" : "container.awr.warehouse_interface");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInventory) {
        return new WarehousePanelMenu(id, playerInventory, worldPosition,
                isViewer() ? WarehousePanelMenu.Mode.VIEWER : WarehousePanelMenu.Mode.INTERFACE);
    }

    // ------------------------------------------------------------------ 存档 / 同步

    @Override
    protected void loadAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        linked = tag.contains("Linked") ? NbtUtils.readBlockPos(tag,"Linked").orElse(BlockPos.ZERO) : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        if (linked != null) {
            tag.put("Linked", NbtUtils.writeBlockPos(linked));
        }
    }

    /** 客户端：把 Stock 解析成可画的列表。 */
    @Override
    public void handleUpdateTag(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        clientStock.clear();
        ListTag stock = tag.getList("Stock", Tag.TAG_COMPOUND);
        for (int i = 0; i < stock.size(); i++) {
            CompoundTag one = stock.getCompound(i);
            try {
                Item item = BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(one.getString("Item")));
                if (item != null && item != net.minecraft.world.item.Items.AIR) {
                    clientStock.add(new ItemStack(item, Math.max(1, one.getInt("Count"))));
                }
            } catch (Exception ignored) {
            }
        }
    }

    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    @Override public void onDataPacket(net.minecraft.network.Connection net,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt,net.minecraft.core.HolderLookup.Provider provider){
        handleUpdateTag(pkt.getTag(),provider);
    }
    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        WarehouseControlBlockEntity control = control();
        ListTag stock = new ListTag();
        int members = 0;
        if (control != null) {
            for (ItemStack stack : control.viewList()) {
                CompoundTag one = new CompoundTag();
                one.putString("Item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                one.putInt("Count", stack.getCount());
                stock.add(one);
            }
            members = control.members().size();
        }
        tag.put("Stock", stock);
        tag.putInt("Members", members);
        return tag;
    }

    /** 给命令/调试用：把 stock 汇总成「物品=数量」字符串。 */
    public String describeStock() {
        StringBuilder sb = new StringBuilder();
        for (ItemStack stack : stock()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            Item item = stack.getItem();
            sb.append(BuiltInRegistries.ITEM.getKey(item)).append('x').append(stack.getCount());
        }
        return sb.isEmpty() ? "(empty)" : sb.toString();
    }

    /** 面板点击时真正干活：从控制器取一份放进玩家背包。 */
    public boolean takeToPlayer(Player player, int index) {
        return takeToPlayer(player,index,false);
    }
    public boolean takeToPlayer(Player player,int index,boolean single){
        WarehouseControlBlockEntity control=control();
        if(control==null)return false;
        List<ItemStack> list = control.viewList();
        if (index < 0 || index >= list.size()) {
            return false;
        }
        if(isViewer())return false;
        ItemStack filter = list.get(index);
        // 面板按物品类型汇总，实际取货沿用第一件物品的数据组件。
        outer:for(BlockPos pos:control.members()){
            if(level.getBlockEntity(pos) instanceof WarehouseStorageBlockEntity storage){
                for(var stack:storage.stacks())if(stack.is(filter.getItem())){
                    filter=stack.copyWithCount(1);break outer;
                }
            }
        }
        ItemStack got = control.extractFromStorage(filter, single?1:filter.getMaxStackSize());
        if (got.isEmpty()) {
            return false;
        }
        // Creative inventory.add may silently discard a stack when full.
        for(int slot=0;slot<36&&!got.isEmpty();slot++){
            var existing=player.getInventory().getItem(slot);
            if(existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing,got))continue;
            int add=Math.min(got.getCount(),existing.getMaxStackSize()-existing.getCount());
            if(add>0){existing.grow(add);got.shrink(add);}
        }
        for(int slot=0;slot<36&&!got.isEmpty();slot++){
            if(player.getInventory().getItem(slot).isEmpty())
                player.getInventory().setItem(slot,got.split(got.getMaxStackSize()));
        }
        player.getInventory().setChanged();
        if(!got.isEmpty()){
            var rest=control.insertIntoStorage(got);
            if(!rest.isEmpty())player.drop(rest,false);
        }
        return true;
    }

    /** 面板点击时真正干活：把玩家手上的东西存进网络。 */
    public boolean depositFromPlayer(Player player) {
        if(isViewer())return false;
        WarehouseControlBlockEntity control = control();
        if (control == null) {
            return false;
        }
        ItemStack held = player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (held.isEmpty()) {
            return false;
        }
        ItemStack remainder = control.insertIntoStorage(held.copy());
        int moved = held.getCount() - remainder.getCount();
        if (moved <= 0) {
            return false;
        }
        held.shrink(moved);
        return true;
    }

    /** NBT 里 Stock 的读取（客户端侧由 update tag 触发）。 */
    public static ListTag stockTag(CompoundTag tag) {
        return tag.getList("Stock", Tag.TAG_COMPOUND);
    }

    @Override protected net.minecraft.core.NonNullList<ItemStack> getItems(){return net.minecraft.core.NonNullList.create();}
    @Override protected void setItems(net.minecraft.core.NonNullList<ItemStack> value){}
}
