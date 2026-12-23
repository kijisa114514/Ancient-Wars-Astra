package com.dsh.awr.warehouse;

import com.dsh.awr.entity.AwrCourierEntity;
import com.dsh.awr.registry.AwrBlockEntities;
import com.dsh.awr.entity.AwrEntities;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 仓库控制器（对应 AW2 的 warehouse_control）。
 *
 * <p>它本身不存货，只做三件事：</p>
 * <ol>
 *   <li>在 {@link #boundsMin}..{@link #boundsMax} 范围里找物资点，聚合成「网络总库存」；</li>
 *   <li>提供整体存取（{@link #insertIntoStorage} / {@link #extractFromStorage}）；</li>
 *   <li>维护信使订单表（{@link #orders}），信使来领单。</li>
 * </ol>
 *
 * <p>范围默认是本体 ±2（x/z）、向上 4 格，与 AW2 的 {@code DEFAULT_RADIUS=2 / DEFAULT_DEPTH=5 / DEFAULT_HEIGHT=4}
 * 一个意思；用 {@code /awr wh bounds} 可以改。</p>
 */
public class WarehouseControlBlockEntity extends BaseContainerBlockEntity {
    public final com.dsh.awr.building.BuildJob build=new com.dsh.awr.building.BuildJob(this);


    /** 输入槽：往里丢的东西每 20 tick 自动并入网络（AW2 的 9 个输入槽）。 */
    public static final int INPUT_SLOTS = 9;

    private BlockPos boundsMin;
    private BlockPos boundsMax;
    private NonNullList<ItemStack> input = NonNullList.withSize(INPUT_SLOTS, ItemStack.EMPTY);
    private final List<WarehouseOrder> orders = new ArrayList<>();
    /** 缓存的成员物资点坐标。 */
    private final List<BlockPos> members = new ArrayList<>();
    /** 缓存的聚合总量。 */
    private final Map<Item, Integer> totals = new LinkedHashMap<>();
    private int tickCounter;

    public WarehouseControlBlockEntity(BlockPos pos, BlockState state) {
        super(AwrBlockEntities.WAREHOUSE_CONTROL.get(), pos, state);
        this.boundsMin = pos.offset(-2, 0, -2);
        this.boundsMax = pos.offset(2, 4, 2);
    }

    // ------------------------------------------------------------------ 范围与成员

    public BlockPos boundsMin() {
        return boundsMin;
    }

    public BlockPos boundsMax() {
        return boundsMax;
    }

    public void setBounds(BlockPos min, BlockPos max) {
        this.boundsMin = min;
        this.boundsMax = max;
        refreshMembers();
        setChanged();
    }

    public AABB area() {
        return AABB.encapsulatingFullBlocks(boundsMin,boundsMax);
    }

    public List<BlockPos> members() {
        return members;
    }

    public Map<Item, Integer> totals() {
        return totals;
    }

    /** 刷新成员与聚合总量（服务端）。 */
    public void refreshMembers() {
        sources.clear(); members.clear();
        totals.clear();
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int x0 = Math.min(boundsMin.getX(), boundsMax.getX());
        int x1 = Math.max(boundsMin.getX(), boundsMax.getX());
        int y0 = Math.min(boundsMin.getY(), boundsMax.getY());
        int y1 = Math.max(boundsMin.getY(), boundsMax.getY());
        int z0 = Math.min(boundsMin.getZ(), boundsMax.getZ());
        int z1 = Math.max(boundsMin.getZ(), boundsMax.getZ());
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if(!serverLevel.hasChunkAt(p))continue;
                    if(serverLevel.getBlockEntity(p) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity)sources.add(p);
                    if (!(serverLevel.getBlockEntity(p) instanceof WarehouseStorageBlockEntity storage)) {
                        continue;
                    }
                    members.add(p);
                    for (ItemStack stack : storage.stacks()) {
                        totals.merge(stack.getItem(), stack.getCount(), Integer::sum);
                    }
                }
            }
        }
    }

    /** 客户端展示用：把聚合总量摊成「每格一种物品」。 */
    public List<ItemStack> viewList() {
        List<ItemStack> out = new ArrayList<>();
        for (Map.Entry<Item, Integer> e : totals.entrySet()) {
            out.add(new ItemStack(e.getKey(), e.getValue()));
        }
        return out;
    }

    // ------------------------------------------------------------------ 存取

    /** 往网络里塞，返回塞不下的部分。 */
    public ItemStack insertIntoStorage(ItemStack stack) {
        ItemStack remainder = stack.copy();
        if (!(level instanceof ServerLevel serverLevel)) {
            return remainder;
        }
        for (BlockPos pos : new ArrayList<>(members)) {
            if (remainder.isEmpty()) {
                break;
            }
            if (serverLevel.getBlockEntity(pos) instanceof WarehouseStorageBlockEntity storage) {
                remainder = storage.insert(remainder);
            }
        }
        refreshMembers();
        return remainder;
    }

    /** 从网络里按物品取最多 amount 个。 */
    public ItemStack extractFromStorage(ItemStack filter, int amount) {
        ItemStack out = ItemStack.EMPTY;
        if (!(level instanceof ServerLevel serverLevel) || filter.isEmpty()) {
            return out;
        }
        int left = amount;
        for (BlockPos pos : new ArrayList<>(members)) {
            if (left <= 0) {
                break;
            }
            if (serverLevel.getBlockEntity(pos) instanceof WarehouseStorageBlockEntity storage) {
                ItemStack got = storage.extract(filter, left);
                if (!got.isEmpty()) {
                    if (out.isEmpty()) {
                        out = got;
                    } else {
                        out.grow(got.getCount());
                    }
                    left -= got.getCount();
                }
            }
        }
        refreshMembers();
        return out;
    }

    public int countInStorage(ItemStack filter) {
        int total = 0;
        for (BlockPos pos : members) {
            if (level != null && level.getBlockEntity(pos) instanceof WarehouseStorageBlockEntity storage) {
                total += storage.count(filter);
            }
        }
        return total;
    }

    // ------------------------------------------------------------------ 订单

    public List<WarehouseOrder> orders() {
        return orders;
    }

    public WarehouseOrder addOrder(ItemStack filter, BlockPos from, BlockPos to, int amount) {
        WarehouseOrder order = new WarehouseOrder(filter, from, to, amount);
        orders.add(order);
        setChanged();
        return order;
    }

    public boolean cancelOrder(int index) {
        if (index < 0 || index >= orders.size()) {
            return false;
        }
        orders.remove(index);
        setChanged();
        return true;
    }

    /** 给信使领一单：优先没人接的。 */
    @Nullable
    public WarehouseOrder pollOrder(UUID courierId) {
        for (WarehouseOrder order : orders) {
            if (!order.done && order.courier == null) {
                order.courier = courierId;
                setChanged();
                return order;
            }
        }
        return null;
    }

    /** 按 id 找订单（信使持有的是 id）。 */
    public WarehouseOrder orderById(UUID id) {
        for (WarehouseOrder order : orders) {
            if (order.id.equals(id)) {
                return order;
            }
        }
        return null;
    }

    public void completeOrder(WarehouseOrder order) {
        order.done = true;
        order.courier = null;
        setChanged();
    }

    public int doneOrderCount() {
        int n = 0;
        for (WarehouseOrder order : orders) {
            if (order.done) {
                n++;
            }
        }
        return n;
    }

    public void clearDoneOrders() {
        orders.removeIf(o -> o.done);
        setChanged();
    }

    // ------------------------------------------------------------------ tick


    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    private final List<BlockPos> sources = new ArrayList<>();
    private void dispatch(ServerLevel world){
        if(members.isEmpty() || sources.isEmpty() || world.getEntitiesOfClass(AwrCourierEntity.class,
                area().inflate(8), c->worldPosition.equals(c.warehouse())).isEmpty())return;
        if(doneOrderCount()>32)clearDoneOrders();
        for(BlockPos src:sources){
            if(orders.stream().anyMatch(o->!o.done && o.from.equals(src)))continue;
            if(!(world.getBlockEntity(src) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site))continue;
            next:for(int srcSlot=0;srcSlot<site.getContainerSize();srcSlot++){
                if(!site.exportable(srcSlot))continue;
                var stack=site.getItem(srcSlot);
                if(stack.isEmpty() || stack.is(net.minecraft.tags.ItemTags.SAPLINGS))continue;
                for(BlockPos dst:members){
                    if(!(world.getBlockEntity(dst) instanceof WarehouseStorageBlockEntity store))continue;
                    for(int i=0;i<store.getContainerSize();i++){
                        ItemStack slot=store.getItem(i);
                        if(slot.isEmpty() || (ItemStack.isSameItemSameComponents(slot,stack) && slot.getCount()<slot.getMaxStackSize())){
                            addOrder(stack.copyWithCount(1),src,dst,stack.getCount()).collection=true;
                            break next;
                        }
                    }
                }
            }
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, WarehouseControlBlockEntity control) {
        if(control.build.active()){control.build.tick();return;}
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        control.tickCounter++;
        if (control.tickCounter % 20 == 0) {
            // 输入槽并入网络
            for (int i = 0; i < INPUT_SLOTS; i++) {
                ItemStack stack = control.input.get(i);
                if (stack.isEmpty()) {
                    continue;
                }
                ItemStack remainder = control.insertIntoStorage(stack);
                control.input.set(i, remainder);control.setChanged();
            }
        }
        if (control.tickCounter % 40 == 0) {
            control.refreshMembers();control.dispatch(serverLevel);
            serverLevel.sendBlockUpdated(pos,state,state,2);
        }
    }

    // ------------------------------------------------------------------ Container

    @Override
    public int getContainerSize() {
        return INPUT_SLOTS;
    }

    @Override
    public boolean isEmpty() {
        return input.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return input.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack out = ContainerHelper.removeItem(input, slot, amount);
        if (!out.isEmpty()) {
            setChanged();
        }
        return out;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(input, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        input.set(slot, stack);
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        input.clear();
        setChanged();
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.awr.warehouse_control");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInventory) {
        return new WarehousePanelMenu(id, playerInventory, worldPosition, WarehousePanelMenu.Mode.CONTROL);
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void loadAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        build.load(tag);
        super.loadAdditional(tag,provider);
        if (tag.contains("BoundsMin")) {
            boundsMin = NbtUtils.readBlockPos(tag,"BoundsMin").orElse(BlockPos.ZERO);
        }
        if (tag.contains("BoundsMax")) {
            boundsMax = NbtUtils.readBlockPos(tag,"BoundsMax").orElse(BlockPos.ZERO);
        }
        // First placement of an unrotated blueprint. Subsequent saves use normal world coordinates.
        if(!tag.contains("BoundsMin") && tag.contains("PlotOffset")){
            int[] r=tag.getIntArray("PlotOffset");
            if(r.length==6 && java.util.Arrays.stream(r).allMatch(v->v>=-16 && v<=16)
                && r[3]>=r[0] && r[4]>=r[1] && r[5]>=r[2]
                && r[3]-r[0]<16 && r[4]-r[1]<16 && r[5]-r[2]<16){
                boundsMin=worldPosition.offset(r[0],r[1],r[2]);
                boundsMax=worldPosition.offset(r[3],r[4],r[5]);
            }
        }
        ContainerHelper.loadAllItems(tag, input,provider);
        orders.clear();
        ListTag list = tag.getList("Orders", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            orders.add(WarehouseOrder.load(list.getCompound(i),provider));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        build.save(tag);
        super.saveAdditional(tag,provider);
        tag.put("BoundsMin", NbtUtils.writeBlockPos(boundsMin));
        tag.put("BoundsMax", NbtUtils.writeBlockPos(boundsMax));
        ContainerHelper.saveAllItems(tag, input,provider);
        ListTag list = new ListTag();
        for (WarehouseOrder order : orders) {
            list.add(order.save(provider));
        }
        tag.put("Orders", list);
    }

    /** 客户端面板要靠这份数据画出库存与订单。 */
    /** 客户端收到同步包：把 Stock 解析成 totals，面板才有内容可画。 */
    @Override
    public void handleUpdateTag(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        boundsMin=NbtUtils.readBlockPos(tag,"BoundsMin").orElse(boundsMin);
        boundsMax=NbtUtils.readBlockPos(tag,"BoundsMax").orElse(boundsMax);
        readStock(tag);
    }

    private void readStock(CompoundTag tag) {
        totals.clear();
        sources.clear(); members.clear();
        ListTag stock = tag.getList("Stock", Tag.TAG_COMPOUND);
        for (int i = 0; i < stock.size(); i++) {
            CompoundTag one = stock.getCompound(i);
            String id = one.getString("Item");
            try {
                Item item = BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id));
                if (item != null && item != net.minecraft.world.item.Items.AIR) {
                    totals.put(item, one.getInt("Count"));
                }
            } catch (Exception ignored) {
                // 未知 id（别的模组被卸了）就跳过
            }
        }
        for (int i = 0; i < tag.getInt("Members"); i++) {
            members.add(worldPosition); // 客户端只用来数个数
        }
    }

    @Override public void onDataPacket(net.minecraft.network.Connection net,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt,net.minecraft.core.HolderLookup.Provider provider){
        handleUpdateTag(pkt.getTag(),provider);
    }
    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.put("BoundsMin", NbtUtils.writeBlockPos(boundsMin));
        tag.put("BoundsMax", NbtUtils.writeBlockPos(boundsMax));
        ListTag stock = new ListTag();
        for (Map.Entry<Item, Integer> e : totals.entrySet()) {
            CompoundTag one = new CompoundTag();
            one.putString("Item", BuiltInRegistries.ITEM.getKey(e.getKey()).toString());
            one.putInt("Count", e.getValue());
            stock.add(one);
        }
        tag.put("Stock", stock);
        ListTag orderTags = new ListTag();
        for (WarehouseOrder order : orders) {
            orderTags.add(order.save(provider));
        }
        tag.put("Orders", orderTags);
        tag.putInt("Members", members.size());
        return tag;
    }

    @Override protected net.minecraft.core.NonNullList<ItemStack> getItems(){return input;}
    @Override protected void setItems(net.minecraft.core.NonNullList<ItemStack> value){input=value;}
}
