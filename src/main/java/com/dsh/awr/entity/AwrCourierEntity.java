package com.dsh.awr.entity;

import com.dsh.awr.entity.AwrEntities;
import com.dsh.awr.warehouse.WarehouseControlBlockEntity;
import com.dsh.awr.item.Backpack;
import net.minecraft.network.syncher.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import com.dsh.awr.warehouse.WarehouseOrder;
import com.dsh.awr.warehouse.WarehouseStorageBlockEntity;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 信使（对应 AW2 的 {@code CourierNpcEntity}）。
 *
 * <p>在一张订单上干活：走到取货点 → 从容器里取 → 走到送货点 → 塞进去 → 交单。
 * AW2 的信使有 738 行、还带命令书与多段路线；这里先做「一单两段」的最小闭环。</p>
 */
public class AwrCourierEntity extends PathfinderMob {

    /** 到了点位之后站定多久再动手（AW2 是 10 tick）。 */
    private static final int WORK_DELAY_TICKS = 10;
    /** 背包容量：一个信使一次最多搬这么多格。 */
    private static final int CARRY_SLOTS = 36;
    private static final EntityDataAccessor<ItemStack> PACK=SynchedEntityData.defineId(AwrCourierEntity.class,EntityDataSerializers.ITEM_STACK);
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){
        super.defineSynchedData(builder);
        builder.define(PACK,ItemStack.EMPTY);
    }
    public ItemStack pack(){return entityData.get(PACK);}
    public int capacity(){return pack().getItem() instanceof Backpack b?b.size:4;}
    public void equipPack(ItemStack s){entityData.set(PACK,s);}
    @Override public InteractionResult mobInteract(Player p,InteractionHand hand){
        var held=p.getItemInHand(hand);
        if(!(held.getItem() instanceof Backpack))return super.mobInteract(p,hand);
        if(level() instanceof ServerLevel l){
            if(warehouse==null||p.isSpectator()||com.dsh.awr.territory.TerritoryManager.get(l).claimContaining(warehouse)
                .filter(claim->claim.owner().equals(p.getUUID())).isEmpty())return InteractionResult.FAIL;
            if(delivering()||trip!=null||!Backpack.available(held)){
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("请在信使空闲时交给他空背包"),true);return InteractionResult.FAIL;
            }
            var previous=pack();
            equipPack(held.copyWithCount(1));
            p.setItemInHand(hand,previous);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal("信使运力 "+capacity()+" 格"),true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Nullable
    private BlockPos warehouse;
    @Nullable
    public com.dsh.awr.core.Outfits.Trip trip;
    public boolean delivering(){return orderId!=null||current!=null;}
    @Override public void tick(){super.tick();if(!level().isClientSide&&trip!=null)trip.walk(this);}
    private UUID orderId;
    @Nullable
    private BlockPos target;
    private int workTicks;
    private boolean carrying;
    private WarehouseOrder current;
    private final ItemStack[] carry = new ItemStack[CARRY_SLOTS];

    public AwrCourierEntity(EntityType<? extends AwrCourierEntity> type, Level level) {
        super(type, level);
        for (int i = 0; i < CARRY_SLOTS; i++) {
            carry[i] = ItemStack.EMPTY;
        }
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    public void bind(BlockPos warehousePos) {
        this.warehouse = warehousePos;
    }

    @Nullable
    public BlockPos warehouse() {
        return warehouse;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new CourierGoal());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Pack",pack().saveOptional(registryAccess()));
        if (warehouse != null) {
            tag.put("Warehouse", NbtUtils.writeBlockPos(warehouse));
        }
        if (orderId != null) {
            tag.putUUID("Order", orderId);
        }
        if (target != null) {
            tag.put("Target", NbtUtils.writeBlockPos(target));
        }
        tag.putBoolean("Carrying", carrying);
        var list = new net.minecraft.nbt.ListTag();
        for (ItemStack stack : carry) {
            list.add(stack.saveOptional(registryAccess()));
        }
        tag.put("Carry", list);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        equipPack(ItemStack.parseOptional(registryAccess(),tag.getCompound("Pack")));
        warehouse = tag.contains("Warehouse") ? NbtUtils.readBlockPos(tag,"Warehouse").orElse(BlockPos.ZERO) : null;
        orderId = tag.hasUUID("Order") ? tag.getUUID("Order") : null;
        target = tag.contains("Target") ? NbtUtils.readBlockPos(tag,"Target").orElse(BlockPos.ZERO) : null;
        carrying = tag.getBoolean("Carrying");
        var list = tag.getList("Carry", 10);
        for (int i = 0; i < CARRY_SLOTS && i < list.size(); i++) {
            carry[i] = ItemStack.parseOptional(registryAccess(),list.getCompound(i));
        }
    }

    @Nullable
    private WarehouseControlBlockEntity control() {
        if (!(level() instanceof ServerLevel serverLevel) || warehouse == null) {
            return null;
        }
        return serverLevel.getBlockEntity(warehouse) instanceof WarehouseControlBlockEntity control ? control : null;
    }

    /** 走到某个方块旁边（不是站上去）。 */
    private void walkTo(BlockPos pos) {
        Vec3 target = new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        this.getNavigation().moveTo(target.x, target.y, target.z, 1.0D);
    }

    private boolean near(BlockPos pos) {
        return this.blockPosition().distSqr(pos) <= 4.0D;
    }

    /** 主循环：领单 → 取 → 送 → 交单。 */
    private class CourierGoal extends Goal {

        CourierGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return trip==null&&control() != null;
        }

        @Override
        public void tick() {
            WarehouseControlBlockEntity control = control();
            if (control == null) {
                return;
            }
            if(orderId!=null) {
                current=control.orderById(orderId);
                if(current==null || current.done){ dropCargo();orderId=null;current=null; }
            }
            if (current == null) {
                WarehouseOrder order = control.pollOrder(getUUID());
                if (order == null) {
                    // 没单子：回仓库旁边待命
                    if (warehouse != null && !near(warehouse)) {
                        walkTo(warehouse);
                    }
                    return;
                }
                current = order;
                orderId = order.id;
                return;
            }
            WarehouseOrder order = current;
            if (order == null || order.done) {
                current = null;
                orderId = null;
                carrying = false;
                clearCarry();
                return;
            }
            BlockPos goal = carrying ? order.to : order.from;
            target = goal;
            if (!near(goal)) {
                walkTo(goal);
                workTicks = 0;
                return;
            }
            // 到了点位：停 WORK_DELAY_TICKS 再动手（看起来像在搬东西）
            AwrCourierEntity.this.getNavigation().stop();
            if (++workTicks < WORK_DELAY_TICKS) {
                return;
            }
            workTicks = 0;
            if (!carrying) {
                if (loadFrom(control, order)) {
                    int loaded=java.util.Arrays.stream(carry).mapToInt(ItemStack::getCount).sum();
                    if(!order.collection&&loaded<order.amount)control.addOrder(order.filter.copy(),order.from,order.to,order.amount-loaded);
                    order.amount=loaded;control.setChanged();
                    carrying = true;
                } else {
                    // 取货点没东西：这单先退回去，别卡死
                    control.completeOrder(order);
                    orderId = null;
                    current = null;
                }
            } else if (unloadTo(control, order)) {
                control.completeOrder(order);
                orderId = null;
                current = null;
                carrying = false;
                clearCarry();
            }
        }
    }

    private void dropCargo(){
        for(ItemStack stack:carry)if(!stack.isEmpty())spawnAtLocation(stack);
        clearCarry(); carrying=false;
    }
    @Override public void die(net.minecraft.world.damagesource.DamageSource src){
        if(!level().isClientSide){
            dropCargo();
            if(!pack().isEmpty()){spawnAtLocation(pack());equipPack(ItemStack.EMPTY);}
            var c=control();
            if(c!=null && orderId!=null){var o=c.orderById(orderId);if(o!=null)c.completeOrder(o);}
        }
        super.die(src);
    }

    private void clearCarry() {
        for (int i = 0; i < CARRY_SLOTS; i++) {
            carry[i] = ItemStack.EMPTY;
        }
    }

    /** 从取货容器里按订单物品取，装进信使背包；拿不到返回 false。 */
    private boolean loadFrom(WarehouseControlBlockEntity control, WarehouseOrder order) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        if(serverLevel.getBlockEntity(order.from) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site){
            if(!(serverLevel.getBlockEntity(order.to) instanceof WarehouseStorageBlockEntity dest))return false;
            // Reserve room in a local snapshot. Never touch seeds or non-exportable ingredients.
            var room=new java.util.ArrayList<ItemStack>();
            for(int i=0;i<dest.getContainerSize();i++)room.add(dest.getItem(i).copy());
            int used=0,left=order.collection?Integer.MAX_VALUE:order.amount;
            for(int i=0;i<site.getContainerSize()&&used<capacity()&&left>0;i++){
                var src=site.getItem(i);
                if(!site.exportable(i)||src.isEmpty()||src.is(net.minecraft.tags.ItemTags.SAPLINGS))continue;
                if(!order.collection&&!ItemStack.isSameItemSameComponents(order.filter,src))continue;
                int n=Math.min(left,Math.min(src.getCount(),src.getMaxStackSize())),remaining=n;
                for(var slot:room)if(remaining>0&&ItemStack.isSameItemSameComponents(slot,src)){
                    int add=Math.min(remaining,Math.max(0,slot.getMaxStackSize()-slot.getCount()));
                    slot.grow(add);remaining-=add;
                }
                for(int j=0;j<room.size()&&remaining>0;j++)if(room.get(j).isEmpty()){
                    room.set(j,src.copyWithCount(remaining));remaining=0;
                }
                if(n==remaining)continue;
                var got=site.removeItem(i,n-remaining);
                if(!got.isEmpty()){carry[used++]=got;left-=got.getCount();}
            }
            if(used>0){site.setChanged();playSound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP,.6F,1);}
            return used>0;
        }
        if (!(serverLevel.getBlockEntity(order.from) instanceof WarehouseStorageBlockEntity storage)) {
            return false;
        }
        int left = order.amount;
        boolean any = false;
        for (int i = 0; i < capacity() && left > 0; i++) {
            if (!carry[i].isEmpty()) {
                continue;
            }
            ItemStack got = storage.extract(order.filter, Math.min(left, order.filter.getMaxStackSize()));
            if (got.isEmpty()) {
                break;
            }
            carry[i] = got;
            left -= got.getCount();
            any = true;
        }
        if (any) {
            playSound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, 0.6F, 1.0F);
        }
        return any;
    }

    /** 把背包里的东西塞进送货容器；塞完返回 true。 */
    private boolean unloadTo(WarehouseControlBlockEntity control, WarehouseOrder order) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (!(serverLevel.getBlockEntity(order.to) instanceof WarehouseStorageBlockEntity storage)) {
            if(serverLevel.hasChunkAt(order.to)){dropCargo();return true;}return false;
        }
        boolean any = false;
        for (int i = 0; i < CARRY_SLOTS; i++) {
            if (carry[i].isEmpty()) {
                continue;
            }
            ItemStack remainder = storage.insert(carry[i]);
            carry[i] = remainder;
            if(!remainder.isEmpty())return false;
            any = true;
        }
        if (any) {
            playSound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, 0.6F, 0.8F);
        }
        return true;
    }


    public String debugOrder() {
        return orderId == null ? "-" : orderId.toString().substring(0, 8);
    }

    public String debugTarget() {
        return target == null ? "-" : target.toShortString();
    }

    public boolean debugCarrying() {
        return carrying;
    }

    public boolean debugGoalRunning() {
        return this.goalSelector.getAvailableGoals().stream().anyMatch(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }
}
