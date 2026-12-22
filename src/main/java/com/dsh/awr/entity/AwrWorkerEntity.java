package com.dsh.awr.entity;

import com.dsh.awr.worksite.AwrWorksiteBlockEntity;
import java.util.Optional;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * AWR 自己的工作 NPC。
 *
 * <p>与 AW2 的工人最大的不同：它<b>不依赖工坊喂它「工作订单」</b>，而是由玩家在王国核心的
 * 地图上直接指派一个工作方块（{@link #assignedSite}），它自己走过去、站定、让工坊开始干活。</p>
 *
 * <p>产能节奏完全由工坊那一侧控制（{@link AwrWorksiteBlockEntity} 的固定间隔），
 * 这个实体只负责「有没有人到场」。这样就把 AW2 那个「工人站桩无限灌能量 → 吞吐失控」的
 * 结构性漏洞从根上掐掉了。</p>
 */
public class AwrWorkerEntity extends PathfinderMob {

    /** 走到离目标多近就算到岗（平方距离）。 */
    private static final double ARRIVE_DISTANCE_SQ = 3.0D * 3.0D;

    @Nullable
    private UUID owner;
    @Nullable
    private BlockPos core;
    @Nullable
    private BlockPos assignedSite;
    private static final net.minecraft.network.syncher.EntityDataAccessor<String> JOB=
        net.minecraft.network.syncher.SynchedEntityData.defineId(AwrWorkerEntity.class,net.minecraft.network.syncher.EntityDataSerializers.STRING);
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(JOB,"worker");
    }
    @Override public void aiStep(){
        int before=swingTime;
        super.aiStep();
        // PathfinderMob does not always advance the tool swing on its own.
        if(swingTime==before&&(swinging||swingTime!=0||attackAnim!=0))updateSwingTime();
    }
    public String workSkin(){return entityData.get(JOB);}
    private void syncJob(){
        String role="worker";
        if((dispatchVehicle!=null||getVehicle() instanceof SiegeEngine)&&getMainHandItem().is(net.minecraft.tags.ItemTags.PICKAXES))role="siege_engineer";
        else if(assignedSite!=null&&canWork(level().getBlockEntity(assignedSite))&&com.dsh.awr.building.BuildJob.at(level().getBlockEntity(assignedSite)).active())role="worker_craftsman";
        else if(assignedSite!=null&&level().hasChunkAt(assignedSite)&&level().getBlockEntity(assignedSite) instanceof AwrWorksiteBlockEntity site&&canWork(site))
            role=switch(site.kind()){
                case DRUID_HUT,STABLE,ANIMAL_PEN,CROP_FARM,FISH_FARM->"worker_farmer";
                case TREE_FARM->"worker_lumberjack";
                case MINE_FARM->"worker_miner";
                case AIRFIELD,FOUNDRY->"worker_craftsman";
            };
        entityData.set(JOB,role);
    }
    /** 到岗后每 tick 都会重新确认一次，避免寻路被别的东西打断后一直站着。 */
    private int repathCooldown;

    public AwrWorkerEntity(EntityType<? extends AwrWorkerEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));

        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    // ------------------------------------------------------------------ 绑定

    public Optional<UUID> ownerId() {
        return Optional.ofNullable(owner);
    }

    public void bind(UUID ownerId, BlockPos corePos) {
        this.owner = ownerId;
        this.core = corePos;
        this.setPersistenceRequired();
        this.setCustomName(net.minecraft.network.chat.Component.translatable("entity.awr.worker"));
        this.setCustomNameVisible(false);
    }

    @Nullable
    public BlockPos core() {
        return core;
    }

    public boolean isBoundTo(BlockPos pos) {
        return core != null && core.equals(pos);
    }

    @Nullable
    public BlockPos assignedSite() {
        return assignedSite;
    }

    public com.dsh.awr.core.Outfits.Trip trip;
    UUID dispatchVehicle;
    public boolean dispatched(){return dispatchVehicle!=null;}
    public static String tool(ItemStack s){
        if(s.is(net.minecraft.world.item.Items.LEAD))return "拴绳";
        if(s.is(net.minecraft.tags.ItemTags.PICKAXES))return "镐";
        if(s.is(net.minecraft.tags.ItemTags.AXES))return "斧";
        if(s.is(net.minecraft.tags.ItemTags.HOES)||s.getItem() instanceof HoeItem)return "锄";
        if(s.getItem() instanceof net.minecraft.world.item.FishingRodItem)return "钓鱼竿";
        if(s.getItem() instanceof net.minecraft.world.item.ShearsItem)return "剪刀";
        return "";
    }
    public static String required(BlockEntity be){
        var build=com.dsh.awr.building.BuildJob.at(be);
        if(build!=null&&build.active())return "镐";
        if(!(be instanceof AwrWorksiteBlockEntity w))return "-";
        return switch(w.kind()){
            case CROP_FARM->"锄";case TREE_FARM->"斧";case FISH_FARM->"钓鱼竿";
            case DRUID_HUT->"德鲁伊";case STABLE->"拴绳";case ANIMAL_PEN->"剪刀";case MINE_FARM,AIRFIELD,FOUNDRY->"镐";
        };
    }
    public boolean canWork(BlockEntity be){
        return !dispatched()&&trip==null&&tool(getMainHandItem()).equals(required(be));
    }
    private int lostVehicleTicks;
    public void assignTo(@Nullable BlockPos site) {
        if(dispatched()||site!=null&&!canWork(level().getBlockEntity(site)))return;
        this.assignedSite = site;syncJob();
        this.repathCooldown = 0;
        if (site != null && this.level() instanceof ServerLevel serverLevel) {
            // 需求：指派后直接传送到方块旁边（不再等它慢慢走过去）
            BlockPos stand = post(serverLevel,site);
            if(stand==null)return;
            this.teleportTo(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D);
            this.getNavigation().stop();
            this.lookAtSite();
        }
    }

    /**
     *
     */
    public boolean readyForWork() {
        return !dispatched()&&trip==null&&(assignedSite==null?!tool(getMainHandItem()).isEmpty():canWork(level().getBlockEntity(assignedSite)));
    }

    /** 每 tick 被工坊调用：一边干活一边看着工坊。 */
    public void lookAtSite() {
        if (assignedSite == null) {
            return;
        }
        this.getLookControl().setLookAt(assignedSite.getX() + 0.5D, assignedSite.getY() + 0.5D,
                assignedSite.getZ() + 0.5D, 30.0F, 30.0F);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (tool(held).isEmpty()) {
            return super.mobInteract(player, hand);
        }
        if (!this.level().isClientSide()) {
            if(dispatched()||trip!=null||!ownerId().filter(player.getUUID()::equals).isPresent())return InteractionResult.FAIL;
            ItemStack old=getMainHandItem();
            ItemStack give = held.copy();
            give.setCount(1);
            this.setItemInHand(InteractionHand.MAIN_HAND, give);
            if (!player.getAbilities().instabuild) {
                held.shrink(1);
            }
            if(!old.isEmpty())player.getInventory().placeItemBackInInventory(old);
            syncJob();
            this.swing(InteractionHand.MAIN_HAND, true);
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("已装备"+tool(give)), true);
        }
        return InteractionResult.SUCCESS;
    }

    /** 能站人的格子：脚下要结实、脚和头两格要空。 */
    private static boolean isStandable(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            return false;
        }
        BlockPos head = pos.above();
        if (!level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
            return false;
        }
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, net.minecraft.core.Direction.UP);
    }

    /**
     * 找站位：<b>工作方块的背面</b>（没有工作区域的那一侧），绝不站在方块上方。
     *
     * <p>工作区域永远在 {@code FACING} 指向的那一侧，所以背面就是 {@code FACING.getOpposite()}。
     * 优先背面 1 格，站不下就退到背面 2 格，再不行才考虑背面的左右两侧。</p>
     */
    public static BlockPos findStandSpot(ServerLevel level, BlockPos site) {
        BlockState state = level.getBlockState(site);
        net.minecraft.core.Direction facing = net.minecraft.core.Direction.NORTH;
        if (state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            facing = state.getValue(HorizontalDirectionalBlock.FACING);
        }
        net.minecraft.core.Direction back = facing.getOpposite();
        BlockPos behind = site.relative(back);
        BlockPos[] candidates = {
                behind,
                site.relative(back, 2),
                behind.relative(back.getClockWise()),
                behind.relative(back.getCounterClockWise()),
                site.relative(back.getClockWise()),
                site.relative(back.getCounterClockWise()),
                site.relative(facing), // 最后才退回正面（宁可站工作区里也不要卡在方块里）
        };
        for (BlockPos pos : candidates) {
            if (isStandable(level, pos)) {
                return pos;
            }
        }
        BlockPos fallback = site.relative(back);
        return level.getBlockState(fallback).getCollisionShape(level, fallback).isEmpty() ? fallback : site.above();
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        if(tickCount==1||tickCount%10==0)syncJob();
        if(trip!=null&&trip.walk(this))return;
        if(dispatchVehicle!=null){
            if(((ServerLevel)level()).getEntity(dispatchVehicle) instanceof SiegeEngine e && e.isAlive()&&e.deployment.assigned(this)){
                lostVehicleTicks=0;return;
            }
            if(++lostVehicleTicks<120)return;
            dispatchVehicle=null;lostVehicleTicks=0;getNavigation().stop();
        }
        if (this.tickCount % 40 == 0) {
            this.setPersistenceRequired();
        }
        if (assignedSite == null) {
            return;
        }
        if (--repathCooldown > 0) {
            return;
        }
        repathCooldown = 20;

        BlockEntity be = this.level().getBlockEntity(assignedSite);
        if (!canWork(be)||!(be instanceof AwrWorksiteBlockEntity) && !(be instanceof com.dsh.awr.warehouse.WarehouseControlBlockEntity depot&&depot.build.active())) {
            // 目标工坊没了：解除指派，别一直站在废墟旁边
            assignedSite = null;syncJob();
            return;
        }
        var sl=(ServerLevel)level();
        var dest=post(sl,assignedSite);
        if(dest==null)return;
        this.getNavigation().stop();
        if(distanceToSqr(Vec3.atBottomCenterOf(dest))>0.16D)
            teleportTo(dest.getX()+0.5D,dest.getY(),dest.getZ()+0.5D);
        lookAtSite();
    }

    // Derive the rear from the actual plot, including sites rotated by an older world editor.
    private BlockPos post(ServerLevel sl,BlockPos pos){
        var front=sl.getBlockState(pos).getValue(HorizontalDirectionalBlock.FACING);
        if(sl.getBlockEntity(pos) instanceof com.dsh.awr.warehouse.WarehouseControlBlockEntity)front=front.getOpposite();
        if(sl.getBlockEntity(pos) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity farm){
            var offset=farm.workArea().getCenter().subtract(Vec3.atCenterOf(pos));
            if(Math.max(Math.abs(offset.x),Math.abs(offset.z))>0.5)
                front=net.minecraft.core.Direction.getNearest(offset.x,0,offset.z);
        }
        var peers=sl.getEntitiesOfClass(AwrWorkerEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(12),
            w->w.isAlive()&&pos.equals(w.assignedSite()));
        int ordinal=0;
        for(var w:peers)if(w.getUUID().compareTo(getUUID())<0)ordinal++;
        for(int row=1;row<=5;row++)for(int side:new int[]{-1,1,-2,2,0}){
            var spot=pos.relative(front.getOpposite(),row).relative(front.getClockWise(),side);
            if(isStandable(sl,spot)&&sl.getFluidState(spot).isEmpty()&&ordinal--==0)return spot;
        }
        return null;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ------------------------------------------------------------------ 存档

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(dispatchVehicle!=null)tag.putUUID("DispatchVehicle",dispatchVehicle);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        if (core != null) {
            tag.put("Core", NbtUtils.writeBlockPos(core));
        }
        if (assignedSite != null) {
            tag.put("AssignedSite", NbtUtils.writeBlockPos(assignedSite));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        dispatchVehicle=tag.hasUUID("DispatchVehicle")?tag.getUUID("DispatchVehicle"):null;
        if (tag.hasUUID("Owner")) {
            owner = tag.getUUID("Owner");
        }
        if (tag.contains("Core")) {
            core = NbtUtils.readBlockPos(tag,"Core").orElse(BlockPos.ZERO);
        }
        if (tag.contains("AssignedSite")) {
            assignedSite = NbtUtils.readBlockPos(tag,"AssignedSite").orElse(BlockPos.ZERO);
        }
    }
}
