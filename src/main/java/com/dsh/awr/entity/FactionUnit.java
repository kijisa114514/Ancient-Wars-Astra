package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import com.dsh.awr.block.UnitStationBlockEntity;
import com.dsh.awr.combat.ArrowBallistics;
import com.dsh.awr.combat.FactionEquipment;
import com.dsh.awr.combat.FactionRelations;
import com.dsh.awr.combat.SpartanArchery;
import com.dsh.awr.combat.TargetFilters;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

/**
 * 势力驻守单位。
 *
 * <p>战斗层按 AW2 1.12 的阵营 AI 重建，并叠加 AW2X 4.0 的索敌/射箭/举盾改动：</p>
 * <ul>
 *   <li>AW2 1.12：{@code NpcAIFactionHurt} + {@code NpcAIAttackNearest}、
 *       {@code canBeAttackedBy} 同势力免伤、{@code NpcAIBlockWithShield} 近战/拉弓触发、</li>
 *   <li>4.0：16 格近敌改锁、48 格攻城器优先、40 tick 路径刷新、共享动物黑名单、
 *       弓 20+24 tick、逐 tick 弹道解、斧破盾 100 tick。</li>
 * </ul>
 */
public class FactionUnit extends PathfinderMob implements RangedAttackMob {
    private static final EntityDataAccessor<String> DATA_FACTION =
            SynchedEntityData.defineId(FactionUnit.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_ROLE =
            SynchedEntityData.defineId(FactionUnit.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_VARIANT =
            SynchedEntityData.defineId(FactionUnit.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> CLIMBING=SynchedEntityData.defineId(FactionUnit.class, EntityDataSerializers.BOOLEAN);
    public boolean onSiegeLadder(){return entityData.get(CLIMBING);}
    void showClimbing(boolean v){entityData.set(CLIMBING,v);}
    private static final EntityDataAccessor<Boolean> DATA_SHIELDING =
            SynchedEntityData.defineId(FactionUnit.class, EntityDataSerializers.BOOLEAN);

    /** 4.0 §1.1：近敌搜索半径。 */
    private static final double NEAR = 16.0D;
    /** 4.0 §1.1：敌方攻城器搜索半径。 */
    private static final double ENGINE_SEARCH = 48.0D;
    /** 4.0 §1.1：判定“正在操作弩炮”的距离。 */
    private static final double OWN_WEAPON = 4.5D;
    /** 4.0 §1.6：骑兵贴身判定（本模组暂无骑乘单位，保留常量供后续使用）。 */
    private static final double CAVALRY_MELEE_SQR = 12.0D;
    private static final int SHIELD_LINGER_TICKS = 20;
    private static final int SHIELD_DISABLE_TICKS = 100;
    private static final double SHIELD_MELEE_RANGE_SQR = 16.0D;
    private static final double SHIELD_RANGED_MAX_RANGE = 24.0D;
    public double firingRange(){
        var weapon=gun();
        return weapon==null?48:weapon.rocket?44:56;
    }
    public double spottingRange(){return firingRange()+8;}
    double postRange(){return isArcher()?spottingRange()+6:42;}
    private float spread(float base,LivingEntity target){
        // Bound lateral dispersion at long range, retaining the old short-range spread.
        return base*Math.min(1f,28f/Math.max(1f,distanceTo(target)));
    }

    private String loadout = "";
    @Nullable
    private BlockPos home;
    public final Cavalry cavalry=new Cavalry();

    @Override public Vec3 getVehicleAttachmentPoint(Entity vehicle){
        var base=super.getVehicleAttachmentPoint(vehicle);
        // The default mob attachment is at the feet; align the pelvis with the saddle.
        return vehicle instanceof Mob m&&Cavalry.kind(m)==Cavalry.Kind.HORSE?base.add(0,.57,0):base;
    }

    @Override public void rideTick(){
        super.rideTick();
        // Both large animals bypass vanilla passenger attachment points. Keep the
        // native gait and attack motion, then move the rider in body-local space.
        if(getVehicle() instanceof Mob m){
            var kind=Cavalry.kind(m);
            if(kind==Cavalry.Kind.ELEPHANT||kind==Cavalry.Kind.REX){
                boolean rex=kind==Cavalry.Kind.REX;
                Vec3 offset=new Vec3(0,rex?Cavalry.REX_LIFT:cavalry.elephantLift(m),rex?-Cavalry.REX_BACK:-.19)
                    .yRot((float)-Math.toRadians(m.yBodyRot));
                setPos(position().add(offset));
            }
        }
    }
    private UUID colonyOwner;
    public boolean engineer(){
        return ("engineer".equals(getRole()) || siteEngineer()) && !(this instanceof com.dsh.awr.guard.Guard);
    }

    private boolean siteEngineer(){
        return ownerStation != null && "siege_engineer".equals(getRole()) && lord() == null;
    }

    private int boardingUntil;
    private boolean seekArtillery(){
        if ((tickCount + getId()) % 20 != 0) return tickCount < boardingUntil && !getNavigation().isDone();
        var engines = level().getEntitiesOfClass(SiegeEngine.class, getBoundingBox().inflate(30),
                e -> e.isAlive() && e.getOperator()==null && e.getTags().contains("awr_world_engine")
                        && e.getEngineType()!=SiegeEngine.Type.CHEST_CART && getFaction().equalsIgnoreCase(e.getFaction())
                        && distanceToSqr(e)<=900);
        engines.sort(java.util.Comparator.comparingDouble(e -> distanceToSqr(e)));
        int attempts=0;
        for (SiegeEngine e : engines) {
            if (distanceToSqr(e)<=12.25 && Math.abs(getY()-e.getY())<=2.5 && hasLineOfSight(e)) {
                if (startRiding(e,false)) {
                    setTarget(null);
                    getNavigation().stop();
                    return true;
                }
            } else if (++attempts<=2) {
                var path=getNavigation().createPath(e,2);
                if (path!=null && path.canReach() && getNavigation().moveTo(path,1.1)) {
                    boardingUntil=tickCount+20;
                    return true;
                }
            }
        }
        return false;
    }
    public void makeEngineer(){
        setRole("engineer");
        setCustomName(net.minecraft.network.chat.Component.literal("工程技师"));
        setTarget(null);
        getPersistentData().remove(FieldOrder.KEY);
    }
    public boolean dispatched(){return getPersistentData().hasUUID("AwrDispatch");}
    private int missingRig;
    @Override public boolean startRiding(net.minecraft.world.entity.Entity mount,boolean force){
        if(!level().isClientSide && (mount instanceof SiegeEngine || mount instanceof Kestrel) && !engineer())return false;
        return super.startRiding(mount,force);
    }
    public UUID lord(){return colonyOwner;}
    public com.dsh.awr.core.Outfits.Trip trip;
    public boolean colonyMember(UUID id,BlockPos pos){return colonyOwner!=null&&colonyOwner.equals(id)&&pos.equals(home);}
    public void recruit(UUID id,BlockPos core){
        colonyOwner=id;home=core.immutable();setFaction("player");setRole("soldier");
        setVariant(variantFor("player","soldier",getUUID()));
        setCustomName(net.minecraft.network.chat.Component.literal("战斗兵"));
        setCanPickUpLoot(false);
    }
    private int lifeTicks;
    private UUID ownerStation;

    private int targetScanCooldown;
    private int pathRefreshCooldown;
    private boolean firstScan=true;

    // A failed or partial route is often retried by both the combat goal and
    // fallback navigation. Never share paths between mobs or delay a new cell.
    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(this, level) {
            private int failedTarget, retryAt;
            private BlockPos from, to;

            @Override public boolean moveTo(net.minecraft.world.entity.Entity target, double speed) {
                int now = FactionUnit.this.tickCount;
                BlockPos origin = FactionUnit.this.blockPosition();
                if (now < retryAt && failedTarget == target.getId() && origin.equals(from)
                        && target.blockPosition().equals(to) && isDone()) return false;
                boolean ok = super.moveTo(target, speed);
                if (!ok || getPath() == null || !getPath().canReach()) {
                    from = origin;
                    to = target.blockPosition();
                    failedTarget = target.getId();
                    retryAt = now + 12 + (FactionUnit.this.getId() & 3);
                } else retryAt = 0;
                return ok;
            }
        };
    }
    private int shieldLinger;
    private int shieldDisabledUntil;
    private int rangedDraw;
    private int rangedCooldown;
    private int shotsFired;
    private int chargeCooldown;
    private int cavalryHits;
    private boolean hasAttackedThisCharge;
    private int passTicks;
    @Nullable
    private Vec3 passDestination;

    public FactionUnit(EntityType<? extends FactionUnit> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.29D)
                .add(Attributes.ATTACK_DAMAGE, 4.0D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.FOLLOW_RANGE, 56.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FACTION, "");
        builder.define(DATA_ROLE, "");
        builder.define(DATA_VARIANT, "");
        builder.define(DATA_SHIELDING, false);builder.define(CLIMBING,false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new FactionRangedGoal(this));
        // followingTargetEvenIfNotSeen=true：原版 MeleeAttackGoal 在“导航已结束”时会 stop()，
        // 而 stop() 会把 target 清空；4.0 的索敌是我们自己维护的，不能被这个副作用每 4 秒清一次。
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1D, true) {
            @Override
            public boolean canUse() {
                return !crossing.controlsMove() && !isCavalryMounted() && !isVehicleController() && !isArcher() && super.canUse();
            }
            @Override protected void checkAndPerformAttack(LivingEntity target){
                if(canPerformAttack(target)&&canHarm(target)){
                    resetAttackCooldown();
                    windUp(target,0);
                }
            }
            @Override public boolean canContinueToUse(){
                return !crossing.controlsMove()&&!isCavalryMounted()&&super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(4, new ReturnHomeGoal(this, 0.85D));
        this.goalSelector.addGoal(5, new HomeStrollGoal(this, 0.6D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        // 目标不再交给 HurtByTargetGoal / NearestAttackableTargetGoal：
        // 4.0 的两条规则和共享黑名单都在 updateTarget() 里。
    }

    public com.dsh.awr.item.NpcGun gun(){
        return getMainHandItem().getItem() instanceof com.dsh.awr.item.NpcGun gun?gun:null;
    }
    int gunReady;
    public static final int CONTACT_TICKS=4;
    public int meleeSwing=-100;
    private LivingEntity strikeTarget;
    private int strikeTick;
    private double strikeReach;
    public void windUp(LivingEntity victim,double reach){
        if(strikeTarget!=null||!canHarm(victim)||!hasLineOfSight(victim))return;
        strikeTarget=victim;strikeTick=tickCount+CONTACT_TICKS;strikeReach=reach;
        setShielding(false);
        swing(InteractionHand.MAIN_HAND,true);
        level().broadcastEntityEvent(this,(byte)92);
    }
    private void contact(){
        var victim=strikeTarget;
        if(victim==null||tickCount<strikeTick)return;
        strikeTarget=null;
        if(!isAlive()||getTarget()!=victim||victim.level()!=level()||isVehicleController()||crossing.controlsMove()
            ||isArcher()||!canHarm(victim)||!hasLineOfSight(victim))return;
        if(strikeReach==0?isWithinMeleeAttackRange(victim):distanceToSqr(victim)<=strikeReach*strikeReach)
            doHurtTarget(victim);
    }
    public int shotTick=-100, mountedSwing=-100;
    @Override public void handleEntityEvent(byte event){
        if(event==92){meleeSwing=tickCount;return;}
        if(event==91){mountedSwing=tickCount;return;}
        if(event==90){shotTick=tickCount;return;}
        super.handleEntityEvent(event);
    }
    public boolean shootGun(LivingEntity target){
        var weapon=gun();
        return weapon!=null&&InfantryFire.fire(this,target,weapon);
    }
    public boolean isArcher() {
        if(gun()!=null)return true;
        ItemStack main = this.getMainHandItem();
        return main.getItem() instanceof BowItem || main.getItem() instanceof CrossbowItem;
    }

    /** cavalry / mounted_archer 都走骑乘分支。 */
    public boolean isCavalryRole() {
        String role = getRole().toLowerCase(Locale.ROOT);
        return role.contains("cavalry") || role.contains("mounted");
    }

    public boolean isCavalryMounted() {
        return Cavalry.bound(this)||isCavalryRole() && this.getVehicle() instanceof Horse;
    }

    public boolean isVehicleController() {
        return dispatched()||getPersistentData().contains("AirPost")||this.getVehicle() instanceof CrewedVehicle||getVehicle() instanceof Kestrel;
    }

    /** 生成一匹已驯服、无 AI 的马并骑上去；由 GarrisonService / 命令 / tick 调用。 */
    public void mountCavalry(net.minecraft.server.level.ServerLevel level) {
        if (!isCavalryRole() || this.getVehicle() != null) {
            return;
        }
        Horse horse = EntityType.HORSE.create(level);
        if (horse == null) {
            return;
        }
        horse.moveTo(this.getX(), this.getY(), this.getZ(), this.getYRot(), 0.0F);
        if(getTags().contains("astra_field")){horse.addTag("astra_battle");horse.addTag("astra_field");}
        horse.setTamed(true);
        horse.setAge(0);
        horse.setNoAi(true);
        horse.setPersistenceRequired();
        horse.getInventory().setItem(0, new ItemStack(Items.SADDLE));
        level.addFreshEntity(horse);
        if (!this.startRiding(horse, true)) {
            horse.discard();
            return;
        }
        AwrMod.LOGGER.info("[AWR-CAVALRY] mount unit={} horse={} role={}",
                this.getId(), horse.getId(), getRole());
    }

    /**
     * AW2 1.12 的骑乘 AI + Remastered 的冲锋状态机：
     * 冲锋 → 命中后冲到目标身后 7 格 → 24 tick / 到达后复位；
     * 贴身且坐骑几乎静止时立即复位（4.0 补丁 D 的原地连击兜底）。
     */
    private void tickCavalry() {
        if (!(this.getVehicle() instanceof Horse horse)) {
            if (this.tickCount % 20 == 0 && this.level() instanceof net.minecraft.server.level.ServerLevel server) {
                AwrMod.LOGGER.info("[AWR-CAVALRY] remount unit={} currentVehicle={}",
                        this.getId(),
                        this.getVehicle() == null ? "none" : this.getVehicle().getType().toShortString());
                mountCavalry(server);
            }
            return;
        }
        if (horse.isDeadOrDying()) {
            this.stopRiding();
            AwrMod.LOGGER.info("[AWR-CAVALRY] horse-dead unit={}", this.getId());
            return;
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            horse.setDeltaMovement(0.0D, horse.getDeltaMovement().y, 0.0D);
            return;
        }

        double dx = target.getX() - horse.getX();
        double dz = target.getZ() - horse.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.01D) {
            return;
        }

        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        horse.setYRot(yaw);
        horse.setYHeadRot(yaw);
        horse.setYBodyRot(yaw);
        horse.yRotO = yaw;

        if (isArcher()) {
            tickMountedArcher(horse, target, dx, dz, distance);
            return;
        }

        // 4.0 补丁 D：贴身 + 坐骑几乎静止 → 清掉冲锋标记，退化为原地连击。
        if (this.hasAttackedThisCharge
                && horse.distanceToSqr(target) <= 12.0D
                && horizontalSpeedSqr(horse) < 0.0025D) {
            this.hasAttackedThisCharge = false;
            this.passDestination = null;
            this.passTicks = 0;
        }

        Vec3 drive = Vec3.ZERO;
        if (this.hasAttackedThisCharge && this.passTicks > 0 && this.passDestination != null) {
            Vec3 toPass = this.passDestination.subtract(horse.position());
            double passDistance = new Vec3(toPass.x, 0.0D, toPass.z).length();
            if (passDistance < 3.0D || --this.passTicks <= 0) {
                this.hasAttackedThisCharge = false;
                this.passDestination = null;
            } else {
                drive = new Vec3(toPass.x, 0.0D, toPass.z).scale(1.0D / passDistance);
            }
        }

        if (drive.lengthSqr() < 1.0E-4D && !this.hasAttackedThisCharge) {
            if (distance > 3.0D) {
                drive = new Vec3(dx, 0.0D, dz).scale(1.0D / distance);
            } else if (this.chargeCooldown > 0) {
                this.chargeCooldown--;
            } else {
                windUp(target,4.5);
                this.chargeCooldown = 20;
                this.hasAttackedThisCharge = true;
                this.passDestination = target.position().add(
                        new Vec3(dx / distance * 7.0D, 0.0D, dz / distance * 7.0D));
                this.passTicks = 24;
                if (++this.cavalryHits <= 12) {
                    AwrMod.LOGGER.info("[AWR-CAVALRY] hit unit={} target={} dist={}",
                            this.getId(), target.getName().getString(),
                            String.format(Locale.ROOT, "%.1f", distance));
                }
            }
        }

        if (drive.lengthSqr() > 1.0E-4D) {
            moveHorse(horse, drive.scale(0.45D));
        }
    }

    /** 骑射：保持约 14 格环绕，射程内且可见时按 20+24 tick 节奏射击。 */
    private void tickMountedArcher(Horse horse, LivingEntity target, double dx, double dz, double distance) {
        Vec3 radial = new Vec3(dx, 0.0D, dz).scale(1.0D / distance);
        Vec3 tangent = new Vec3(-radial.z, 0.0D, radial.x);
        double approach = Mth.clamp((distance - 14.0D) * 0.08D, -0.30D, 0.30D);
        Vec3 motion = tangent.scale(0.28D).add(radial.scale(approach));
        if (distance > firingRange() || !this.hasLineOfSight(target)) {
            motion = radial.scale(0.35D);
        }
        moveHorse(horse, motion);

        if (distance > firingRange() || !this.hasLineOfSight(target)) {
            return;
        }
        if (this.rangedCooldown > 0) {
            this.rangedCooldown--;
            return;
        }
        if (this.rangedDraw > 0) {
            this.rangedDraw--;
            if (this.rangedDraw == 0) {
                this.performRangedAttack(target, 1.0F);
                this.rangedCooldown = 24;
                this.stopUsingItem();
            }
            return;
        }
        this.rangedDraw = 20;
        this.startUsingItem(InteractionHand.MAIN_HAND);
    }

    private static void moveHorse(Horse horse, Vec3 motion) {
        if (motion.lengthSqr() < 1.0E-6D) {
            return;
        }
        horse.setDeltaMovement(motion.x, horse.getDeltaMovement().y, motion.z);
        horse.move(MoverType.SELF, new Vec3(motion.x, 0.0D, motion.z));
    }

    private static double horizontalSpeedSqr(Entity entity) {
        Vec3 velocity = entity.getDeltaMovement();
        return velocity.x * velocity.x + velocity.z * velocity.z;
    }

    private boolean withinHome(Entity entity, double radius) {
        if (home == null) return true;
        Vec3 center = Vec3.atCenterOf(home);
        return entity.position().distanceToSqr(center) <= radius * radius;
    }

    public final FieldOrder field=new FieldOrder(this);
    public final LadderRoute crossing=new LadderRoute(this);
    private Vec3 sidestep=Vec3.ZERO;
    private int yieldUntil;
    void makeWay(Vec3 direction,double distance){
        if(crossing.controlsMove()||isPassenger()||!onGround()||isNoAi())return;
        sidestep=direction.scale(Math.min(.20,distance));
        yieldUntil=tickCount+Math.min(7,(int)Math.ceil(distance/.20));
    }
    private boolean steppingAside(){
        if(tickCount>yieldUntil||sidestep==Vec3.ZERO||isPassenger()||crossing.controlsMove()||!onGround())return false;
        var next=getBoundingBox().move(sidestep).deflate(.01);
        var foot=BlockPos.containing(position().add(sidestep.normalize().scale(.55)).add(0,-.1,0));
        if(!level().noCollision(this,next)||!level().getBlockState(foot).isFaceSturdy(level(),foot,net.minecraft.core.Direction.UP)
            ||!level().getFluidState(foot).isEmpty())return false;
        getNavigation().stop();
        setDeltaMovement(sidestep.x,getDeltaMovement().y,sidestep.z);
        return true;
    }
    @Override public void move(net.minecraft.world.entity.MoverType type,Vec3 step){
        if(!level().isClientSide&&ShowcaseDrill.active(this)&&ShowcaseDrill.unsupported(this,step)){
            step=new Vec3(0,step.y,0);
            setDeltaMovement(0,getDeltaMovement().y,0);
        }
        super.move(type,step);
    }
    @Override public void travel(Vec3 input){
        if(crossing!=null&&crossing.riding()){setDeltaMovement(Vec3.ZERO);return;}
        super.travel(input);
    }
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) return;
        if(Invasion.stale(this))return;
        contact();
        if(dispatched()){
            var rig=((net.minecraft.server.level.ServerLevel)level()).getEntity(getPersistentData().getUUID("AwrDispatch"));
            if(rig instanceof SiegeEngine e && e.isAlive() && e.deployment.assigned(this)){
                missingRig=0;if(getTarget()!=null)setTarget(null);return;
            }
            if(++missingRig<120)return;
            getPersistentData().remove("AwrDispatch");missingRig=0;getNavigation().stop();
        }
        if(Airfield.onDuty(this))return;
        lifeTicks++;
        if(Cavalry.bound(this)){
            if(!Cavalry.split(this)&&--targetScanCooldown<=0){targetScanCooldown=10;updateTarget();}
            cavalry.tick(this);return;
        }
        if(trip!=null&&trip.walk(this))return;
        if(!isPassenger() && siteEngineer() && seekArtillery())return;
        if(engineer()&&lord()!=null&&!isPassenger()){if(getTarget()!=null)setTarget(null);return;}
        if (isVehicleController()) {
            if (getTarget()!=null) setTarget(null);
            if (isUsingItem()) stopUsingItem();
            return;
        }

        if(steppingAside())return;
        if(Invasion.raider(this)&&Invasion.advance(this))return;
        if(ShowcaseDrill.active(this)&&ShowcaseDrill.advance(this))return;
        if(!ShowcaseDrill.active(this)&&!(this instanceof com.dsh.awr.guard.Guard)&&(crossing.controlsMove()||!isArcher())
           &&crossing.tick(getTarget()==null||!getTarget().isAlive()?null:getTarget().position()))return;
        if(strikeTarget==null)updateShield();

        if(this instanceof com.dsh.awr.guard.Guard)return;
        if (--targetScanCooldown <= 0) {
            targetScanCooldown = firstScan ? 1 + Math.floorMod(getId(),10) : 10;
            if (firstScan) pathRefreshCooldown = 1 + Math.floorMod(getId(),40);
            firstScan=false;
            updateTarget();
        }
        if(!isArcher()&&!isCavalryMounted()&&!isVehicleController()&&getTarget()!=null
                &&getNavigation().isDone()&&!isWithinMeleeAttackRange(getTarget())&&(tickCount+getId())%12==0)
            refreshPath();
        if(field.active()){field.walk();return;}
        if (isCavalryRole()) {
            tickCavalry();
            if (isCavalryMounted()) {
                return;
            }
        }
        if (--pathRefreshCooldown <= 0) {
            pathRefreshCooldown = 40;
            refreshPath();
        }

        if (lifeTicks % 40 != 0) return;
        if (home == null) {
            if (lifeTicks > 80) this.discard();
            return;
        }
        if (this.level() instanceof net.minecraft.server.level.ServerLevel server) {
            if (!server.isLoaded(home)) return;
            // 命令生成的独立单位没有 ownerStation，保留到被清理/杀死。
            if (ownerStation != null && !getTags().contains("awr_once_guard")) {
                BlockEntity be = server.getBlockEntity(home);
                if (!(be instanceof UnitStationBlockEntity station)) {
                    this.discard();
                    return;
                }
                if (!station.faction().equalsIgnoreCase(getFaction())) {
                    this.discard();
                }
            }
        }
    }

    // ------------------------------------------------------------------ 目标选择

    /**
     * AW2 1.12 {@code NpcFaction#canTarget / isHostileTowards} 与 4.0 黑名单的合并入口。
     */
    public boolean canHarm(@Nullable Entity target) {
        if (!(target instanceof LivingEntity living) || living == this || !living.isAlive()) {
            return false;
        }
        if (TargetFilters.excluded(this,living)||com.dsh.awr.combat.Allies.friendly(this,living)||TargetFilters.isBlacklisted(living)) {
            return false;
        }
        if (living instanceof Player player) {
            if (player.isCreative() || player.isSpectator()) {
                return false;
            }
            // 玩家阵营的 NPC 不把玩家当敌人。
            return !"player".equals(FactionRelations.normalize(getFaction()));
        }
        if (living instanceof FactionUnit other) {
            return FactionRelations.isHostile(getFaction(), other.getFaction());
        }
        if (living instanceof SiegeEngine engine) {
            return FactionRelations.isHostile(getFaction(), engine.getFaction());
        }
        // AW2 的 hostile 目标表包含怪物；这里用 Enemy 作为等价判定。
        return living instanceof Enemy;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return canHarm(target) && super.canAttack(target);
    }

     private void updateTarget() {
        LivingEntity current = this.getTarget();
        if (current != null && (!canHarm(current)||!field.permits(current)||isArcher()&&distanceToSqr(current)>spottingRange()*spottingRange())) {
            setTarget(null);
            current = null;
        }

        // 4.0 规则 2：弩炮组优先打 48 格内最近的敌方攻城器。
        if (isOperatingBallista()) {
            SiegeEngine engine = findNearestSiege(ENGINE_SEARCH, null);
            if (engine != null && engine != current) {
                setTarget(engine);
                logTarget(engine, "engine-priority");
                return;
            }
        }

        if (current != null) {
            // 4.0 规则 1：目标超过 16 格时改锁 16 格内最近的敌人；找不到就保留原目标。
            if (this.distanceToSqr(current) > NEAR * NEAR) {
                LivingEntity near = findNearest(NEAR, current);
                if (near != null) {
                    setTarget(near);
                    logTarget(near, "nearby-override");
                }
            }
            return;
        }

        LivingEntity nearest = findNearest(isArcher()?spottingRange():getAttributeValue(Attributes.FOLLOW_RANGE), null);
        if(nearest==null&&ShowcaseDrill.active(this)&&!isArcher()){
            // The parapet hides the courtyard. Walk to the opposing formation;
            // contact still requires a clear sight line.
            nearest=level().getEntitiesOfClass(FactionUnit.class,getBoundingBox().inflate(56,12,56),
                enemy->canHarm(enemy)&&(getTags().contains("red")||enemy.getZ()>=103))
                .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        }
        if (nearest != null) {
            setTarget(nearest);
            logTarget(nearest, "acquire");
        }
    }

    @Nullable
    private LivingEntity findNearest(double radius, @Nullable LivingEntity exclude) {
        AABB box = this.getBoundingBox().inflate(radius);
        LivingEntity best = null;
        double bestDistance = radius * radius;
        for (LivingEntity candidate : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (candidate == exclude || !canHarm(candidate)) continue;
            if (field.active()?!field.permits(candidate):Cavalry.bound(this)?candidate.distanceToSqr(Vec3.atCenterOf(BlockPos.of(getPersistentData().getLong(Cavalry.POST))))>postRange()*postRange():!withinHome(candidate, isArcher()?spottingRange()+8:64.0D)) continue;
            double distance = this.distanceToSqr(candidate);
            if (distance > bestDistance) continue;
            if (!this.hasLineOfSight(candidate)) continue;
            bestDistance = distance;
            best = candidate;
        }
        return best;
    }

    @Nullable
    private SiegeEngine findNearestSiege(double radius, @Nullable LivingEntity exclude) {
        AABB box = this.getBoundingBox().inflate(radius);
        SiegeEngine best = null;
        double bestDistance = radius * radius;
        for (SiegeEngine engine : this.level().getEntitiesOfClass(SiegeEngine.class, box)) {
            if (engine == exclude || !canHarm(engine)) continue;
            double distance = this.distanceToSqr(engine);
            if (distance > bestDistance) continue;
            if (!this.hasLineOfSight(engine)) continue;
            bestDistance = distance;
            best = engine;
        }
        return best;
    }

    private boolean isOperatingBallista() {
        // 本模组的攻城器是固定炮位、无人操作；保留 4.5 格判据用于将来接乘员系统。
        return this.level().getEntitiesOfClass(SiegeEngine.class,
                        this.getBoundingBox().inflate(OWN_WEAPON),
                        engine -> engine.getEngineType().family() == SiegeEngine.Type.BALLISTA)
                .size() > 0;
    }

    /** 4.0 规则 3：导航已放弃且目标仍 >3 格时，每 40 tick 重新要一条路。 */
    private void refreshPath() {
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) return;
        if (isArcher()?distanceToSqr(target)<9:isWithinMeleeAttackRange(target)) return;
        if (!this.getNavigation().isDone()) return;
        if (isArcher() && distanceToSqr(target) <= firingRange() * firingRange() && hasLineOfSight(target)) return;
        this.getNavigation().moveTo(target, 1.0D);
    }

    private void logTarget(LivingEntity target, String reason) {
        if (!AwrMod.LOGGER.isDebugEnabled() || this.shotsFired > 12) return;
        AwrMod.LOGGER.debug("[AWR-NPC] unit={} faction={} target={} dist={} reason={}",
                this.getId(), getFaction(), target.getName().getString(),
                String.format(Locale.ROOT, "%.1f", Math.sqrt(this.distanceToSqr(target))), reason);
    }

    // ------------------------------------------------------------------ 举盾

    public boolean isShielding() {
        return this.entityData.get(DATA_SHIELDING);
    }

    public void setShielding(boolean value) {
        if (isShielding() == value) return;
        if (value && this.tickCount < shieldDisabledUntil) return;
        this.entityData.set(DATA_SHIELDING, value);
        if (value) {
            this.startUsingItem(InteractionHand.OFF_HAND);
        } else {
            this.stopUsingItem();
        }
    }

    private boolean hasShield() {
        return this.getOffhandItem().getItem() instanceof ShieldItem;
    }

    private void updateShield() {
        if (gun()!=null||!hasShield()) {
            if (isShielding()) setShielding(false);
            return;
        }
        if (this.tickCount < shieldDisabledUntil) {
            if (isShielding()) setShielding(false);
            return;
        }

        LivingEntity threat = null;
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) {
            double distanceSqr = this.distanceToSqr(target);
            // AW2 1.12：距离 <4 且对方正在挥击；或对方正在拉弓/弩/三叉戟。
            if (distanceSqr <= SHIELD_MELEE_RANGE_SQR && isSwinging(target)) {
                threat = target;
            } else if (distanceSqr <= SHIELD_RANGED_MAX_RANGE * SHIELD_RANGED_MAX_RANGE
                    && isAimingRanged(target)) {
                threat = target;
            }
        }

        boolean incoming = hasIncomingProjectile();
        if (threat != null || incoming) {
            shieldLinger = SHIELD_LINGER_TICKS;
            setShielding(true);
            if (threat != null) {
                this.getLookControl().setLookAt(threat, 30.0F, 30.0F);
            }
        } else if (shieldLinger > 0) {
            shieldLinger--;
        } else {
            setShielding(false);
        }
    }

    private static boolean isSwinging(LivingEntity entity) {
        return entity.swinging || entity.swingTime > 0;
    }

    private static boolean isAimingRanged(LivingEntity entity) {
        if (!entity.isUsingItem()) return false;
        ItemStack stack = entity.getUseItem();
        return stack.getItem() instanceof BowItem
                || stack.getItem() instanceof CrossbowItem
                || stack.getItem() instanceof TridentItem;
    }

    private boolean hasIncomingProjectile() {
        Vec3 center = this.position().add(0.0D, this.getBbHeight() * 0.5D, 0.0D);
        for (AbstractArrow arrow : this.level().getEntitiesOfClass(
                AbstractArrow.class, this.getBoundingBox().inflate(10.0D))) {
            if (arrow.getOwner() == this) continue;
            Vec3 velocity = arrow.getDeltaMovement();
            if (velocity.lengthSqr() < 1.0E-4D) continue;
            Vec3 toUs = center.subtract(arrow.position());
            if (toUs.lengthSqr() <= 100.0D && velocity.dot(toUs) > 0.0D) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if(com.dsh.awr.combat.Allies.blocked(source,this))return false;
        Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        if(!level().isClientSide&&attacker instanceof LivingEntity shooter&&source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile
            &&!(this instanceof com.dsh.awr.guard.Guard)&&!isArcher()&&!engineer()&&!isPassenger()
            &&!crossing.controlsMove()&&canHarm(shooter)&&field.permits(shooter)&&distanceToSqr(shooter)<=64*64
            &&(getTarget()==null||!canHarm(getTarget())||distanceToSqr(getTarget())>16*16&&!hasLineOfSight(getTarget()))){
            setTarget(shooter);
            pathRefreshCooldown=1;
        }
        // 近战 mobAttack 只有 entity、没有 directEntity；用 attacker 兜底，
        // 否则自定义正面格挡会被原版盾牌先吃掉，4.0 的 block 日志与反弹就不会触发。
        Entity direct = source.getDirectEntity() != null ? source.getDirectEntity() : attacker;

        if (attacker instanceof Player player && (player.isCreative() && ownerStation==null && !(player.isShiftKeyDown()&&player.getUUID().equals(lord())) || player.isSpectator())) {
            return false;
        }

        // 4.0 §4.4：斧破盾。命中即开 100 tick 封锁窗口，并立刻放下盾。
        if (attacker instanceof LivingEntity livingAttacker && hasShield()
                && isAxe(livingAttacker.getMainHandItem())) {
            shieldDisabledUntil = this.tickCount + SHIELD_DISABLE_TICKS;
            if (isShielding()) {
                setShielding(false);
            }
            AwrMod.LOGGER.info("[AWR-SHIELD] axe-break unit={} attacker={} disabled={}",
                    this.getId(), livingAttacker.getName().getString(), SHIELD_DISABLE_TICKS);
        } else if (isShielding() && direct != null
                && !bypassesShield(source) && isFrontal(direct)) {
            // AW2 Remastered 的格挡：正面弧内伤害完全取消，攻击者被反弹。
            shieldLinger = SHIELD_LINGER_TICKS;
            if (attacker instanceof LivingEntity livingAttacker) {
                livingAttacker.knockback(0.35D,
                        this.getX() - livingAttacker.getX(),
                        this.getZ() - livingAttacker.getZ());
            }
            AwrMod.LOGGER.info("[AWR-SHIELD] block unit={} attacker={} amount={}",
                    this.getId(), attacker == null ? "unknown" : attacker.getName().getString(),
                    String.format(Locale.ROOT, "%.2f", amount));
            return false;
        }

        return super.hurt(source, amount);
    }

    private static boolean isAxe(ItemStack stack) {
        if (stack.getItem() instanceof AxeItem) return true;
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.contains("axe");
    }

    private static boolean bypassesShield(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof SiegeShot || direct instanceof SiegeBolt) {
            return true;
        }
        return direct instanceof AbstractArrow arrow && arrow.getPierceLevel() > 0;
    }

    private boolean isFrontal(Entity direct) {
        Vec3 toAttacker = direct.position().subtract(this.position());
        if (toAttacker.lengthSqr() < 1.0E-6D) return true;
        return toAttacker.normalize().dot(this.getLookAngle()) > 0.25D;
    }

    // ------------------------------------------------------------------ 远程

    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        if (this.level().isClientSide || target == null || !target.isAlive()) return;
        if(gun()!=null){shootGun(target);return;}
        ItemStack weapon = this.getMainHandItem();
        if (weapon.getItem() instanceof CrossbowItem) {
            fireCrossbow(target);
        } else {
            fireBow(target);
        }
    }

    private Vec3 rangedAim(Vec3 start,LivingEntity target,float speed){
        var aim=ArrowBallistics.predictAim(start,target,speed);
        // Standing entities carry downward velocity between physics ticks.
        return target.onGround()&&target.getDeltaMovement().y<=0
            ?new Vec3(aim.x,target.getBoundingBox().getCenter().y,aim.z):aim;
    }
    private void fireBow(LivingEntity target) {
        float bowMultiplier = SpartanArchery.bowSpeedMultiplier(this.getMainHandItem());
        float speed = 3.0F * bowMultiplier;
        Vec3 start = new Vec3(this.getX(), this.getEyeY() - 0.1D, this.getZ());
        Vec3 aim = rangedAim(start,target,speed);
        Vec3 direction = ArrowBallistics.solveDirection(start, aim, speed);

        Arrow arrow = new Arrow(this.level(), this, new ItemStack(Items.ARROW), null);
        arrow.setPos(start.x, start.y, start.z);
        // AbstractArrow multiplies this coefficient by impact speed once.
        double damage = this instanceof com.dsh.awr.guard.Guard
                ? 2.05D + getRandom().nextDouble() * .30D
                : 2.0D + getRandom().nextDouble() * .25D;
        arrow.setBaseDamage(damage);
        arrow.shoot(direction.x, direction.y, direction.z, speed, spread(4.0F,target));
        this.level().addFreshEntity(arrow);
        this.playSound(SoundEvents.ARROW_SHOOT, 1.0F,
                1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
        logShot("BOW", "minecraft:arrow", 1.0F, bowMultiplier, speed, damage, direction);
    }

    private void fireCrossbow(LivingEntity target) {
        ItemStack ammo = new ItemStack(Items.ARROW);
        float ammoMultiplier = SpartanArchery.launchMultiplier(this.level(), this, ammo);
        float speed = 3.15F * ammoMultiplier;
        Vec3 start = new Vec3(this.getX(), this.getEyeY() - 0.1D, this.getZ());
        Vec3 aim = rangedAim(start,target,speed);
        Vec3 direction = ArrowBallistics.solveDirection(start, aim, speed);

        AbstractArrow projectile = SpartanArchery.createBolt(this.level(), this, ammo);
        if (projectile == null) {
            projectile = new Arrow(this.level(), this, ammo, null);
        }
        projectile.setPos(start.x, start.y, start.z);
        projectile.shoot(direction.x, direction.y, direction.z,
                speed / Math.max(0.01F, ammoMultiplier), spread(8.0F,target));
        this.level().addFreshEntity(projectile);
        this.playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F,
                1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
        logShot("CROSSBOW", "minecraft:arrow", ammoMultiplier, 1.0F, speed, 2.0D, direction);
    }

    private void logShot(String kind, String ammo, float ammoMultiplier, float bowMultiplier,
                         float speed, double damage, Vec3 direction) {
        shotsFired++;
        if (shotsFired > 12 && shotsFired % 20 != 0) return;
        AwrMod.LOGGER.info("[AWR-{}] unit={} ammo={} ammoMult={} bowMult={} speed={} dmg={} dir=({}, {}, {})",
                kind, this.getId(), ammo, ammoMultiplier, bowMultiplier,
                String.format(Locale.ROOT, "%.3f", speed),
                String.format(Locale.ROOT, "%.2f", damage),
                String.format(Locale.ROOT, "%.4f", direction.x),
                String.format(Locale.ROOT, "%.4f", direction.y),
                String.format(Locale.ROOT, "%.4f", direction.z));
    }

    // ------------------------------------------------------------------ 装备/数据

    @Override
    public int getMaxFallDistance(){return Invasion.raider(this)?13:super.getMaxFallDistance();}
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void die(DamageSource source) {
        if (Cavalry.bound(this))Cavalry.release(this,Cavalry.mount(this));
        else if (this.getVehicle() instanceof Horse horse&&isCavalryRole()&&lord()==null) {
            horse.discard();
        } else if (this.getVehicle() instanceof CrewedVehicle) {
            this.stopRiding();
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (isCavalryRole()) {
            AwrMod.LOGGER.info("[AWR-CAVALRY] remove unit={} reason={} vehicle={}",
                    this.getId(), reason,
                    this.getVehicle() == null ? "none" : this.getVehicle().getType().toShortString());
            if (this.getVehicle() instanceof Horse horse) {
                horse.discard();
            }
        }
        super.remove(reason);
    }

    @Override
    public void checkDespawn() {
        // 驻守单位只在站点判定“玩家离开太久”时清除，不走原版自然消失。
    }

    @Nullable
    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(
            net.minecraft.world.level.ServerLevelAccessor level,
            DifficultyInstance difficulty,
            MobSpawnType reason,
            @Nullable net.minecraft.world.entity.SpawnGroupData spawnData) {
        this.setPersistenceRequired();
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    public void configure(String faction, String role, String loadout,
                          @Nullable BlockPos home, @Nullable UUID stationId) {
        setFaction(faction);
        setRole(role);
        this.loadout = loadout == null ? "" : loadout;
        this.home = home == null ? null : home.immutable();
        this.ownerStation = stationId;
        setVariant(variantFor(faction, role, stationId));
        applyLoadout();
    }

    /** 让同一站点出来的单位皮肤一致，不同站点/势力有差异。 */
    private static String variantFor(String faction, String role, @Nullable UUID stationId) {
        String key = faction + "|" + role + "|" + (stationId == null ? "" : stationId);
        return Integer.toString(Math.abs(key.hashCode()) % 12);
    }

    public void applyLoadout() {
        // 按用户要求：不复刻 AW2 武器，统一映射到 Spartan Weaponry 的同类武器。
        FactionEquipment.Gear gear = FactionEquipment.get(getFaction(), getRole());
        String source = loadout.isBlank() ? gear.mainhand() : loadout;
        ItemStack main = switch(source){
            case "awr:mosin_9130_brass" -> new ItemStack(com.dsh.awr.AwrMod.MOSIN.get());
            case "awr:bazooka_m1a1_brass" -> new ItemStack(com.dsh.awr.AwrMod.BAZOOKA.get());
            default -> new ItemStack(SpartanLoadouts.resolve(source, getRole()));
        };
        this.setItemSlot(EquipmentSlot.MAINHAND, main);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);

        boolean shield = gun()==null && !(main.getItem() instanceof BowItem)
                && !(main.getItem() instanceof CrossbowItem)
                && (loadout.toLowerCase(Locale.ROOT).contains("shield") || gear.shield());
        if (shield) {
            this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        } else {
            this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }

        if (isArmoredRole(getRole())) {
            this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            this.setDropChance(EquipmentSlot.CHEST, 0.0F);
            this.setDropChance(EquipmentSlot.HEAD, 0.0F);
        }
    }

    private static boolean isArmoredRole(String role) {
        return role.contains("knight") || role.contains("elite") || role.contains("leader");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(colonyOwner!=null)tag.putUUID("ColonyOwner",colonyOwner);
        tag.putString("faction", getFaction());
        tag.putString("role", getRole());
        tag.putString("variant", getVariant());
        tag.putString("loadout", loadout);
        if (home != null) tag.putLong("home", home.asLong());
        if (ownerStation != null) tag.putUUID("station", ownerStation);
        tag.putInt("life_ticks", lifeTicks);
        tag.putInt("shield_disabled_until", shieldDisabledUntil);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var follow=getAttribute(Attributes.FOLLOW_RANGE);
        if(follow!=null&&follow.getBaseValue()==28.0D&&!(this instanceof com.dsh.awr.guard.Guard))follow.setBaseValue(56);
        setFaction(tag.getString("faction"));
        setRole(tag.getString("role"));
        setVariant(tag.getString("variant"));
        loadout = tag.getString("loadout");
        home = tag.contains("home") ? BlockPos.of(tag.getLong("home")) : null;
        ownerStation = tag.hasUUID("station") ? tag.getUUID("station") : null;
        lifeTicks = tag.getInt("life_ticks");
        shieldDisabledUntil = tag.getInt("shield_disabled_until");
        colonyOwner=tag.hasUUID("ColonyOwner")?tag.getUUID("ColonyOwner"):null;
        if(colonyOwner==null)applyLoadout();
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PILLAGER_DEATH;
    }

    public String getFaction() {
        return this.entityData.get(DATA_FACTION);
    }

    public void setFaction(String value) {
        this.entityData.set(DATA_FACTION, value == null ? "" : value);
    }

    public String getRole() {
        return this.entityData.get(DATA_ROLE);
    }

    public void setRole(String value) {
        this.entityData.set(DATA_ROLE, value == null ? "" : value);
    }

    public String getVariant() {
        return this.entityData.get(DATA_VARIANT);
    }

    public void setVariant(String value) {
        this.entityData.set(DATA_VARIANT, value == null ? "" : value);
    }

    @Nullable
    public BlockPos getHome() {
        return home;
    }

    public int getShieldDisabledUntil() {
        return shieldDisabledUntil;
    }

    /** 只允许战斗类角色出单位，平民/动物站点保持安静。 */
    public static boolean isCombatRole(String role) {
        if (role == null || role.isBlank()) return false;
        if (role.startsWith("civilian") || role.equals("chicken") || role.equals("rabbit")
                || role.equals("cat") || role.equals("dog")) {
            return false;
        }
        return role.contains("soldier") || role.contains("archer") || role.contains("knight")
                || role.contains("cavalry") || role.contains("leader") || role.contains("guard")
                || role.contains("witch") || role.contains("priest") || role.contains("engineer");
    }

    // ------------------------------------------------------------------ 远程 goal

    /**
     * 1.12 {@code NpcAIFactionRangedAttack} 的 45 tick 节奏，按 4.0 的两段常量拆成
     * 20 tick 拉弓 + 24 tick 冷却 = 44 tick/发（≈2.2 秒）。
     */
    private static final class FactionRangedGoal extends Goal {
        private final FactionUnit unit;

        private FactionRangedGoal(FactionUnit unit) {
            this.unit = unit;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public boolean canUse() {
            if (!unit.isArcher()||unit.field.locked()&&!unit.field.inside(unit)) return false;
            if (unit.isCavalryMounted() || unit.isVehicleController()) return false;
            LivingEntity target = unit.getTarget();
            return target != null && target.isAlive() && unit.canHarm(target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            unit.rangedDraw = 0;
            unit.rangedCooldown = 0;
        }

        @Override
        public void stop() {
            unit.stopUsingItem();
            unit.rangedDraw = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = unit.getTarget();
            if (target == null || !target.isAlive()) return;
            unit.getLookControl().setLookAt(target, 30.0F, 30.0F);

            double distanceSqr = unit.distanceToSqr(target);
            var gun=unit.gun();
            if(unit.field.locked()&&(!unit.field.permits(target)||gun!=null&&gun.rocket&&distanceSqr<36)){
                unit.stopUsingItem();unit.rangedDraw=0;return;
            }
            if(gun!=null){
                if(distanceSqr>unit.firingRange()*unit.firingRange()||!unit.hasLineOfSight(target)){
                    if(unit.tickCount%10==0)unit.getNavigation().moveTo(target,1.05);
                    unit.rangedDraw=0;return;
                }
                if(gun.rocket&&distanceSqr<36){
                    Vec3 retreat=unit.position().subtract(target.position()).multiply(1,0,1).normalize().scale(5).add(unit.position());
                    if(unit.tickCount%8==0)unit.getNavigation().moveTo(retreat.x,retreat.y,retreat.z,1.15);
                    unit.rangedDraw=0;return;
                }
                unit.getNavigation().stop();
                if(++unit.rangedDraw>=gun.aim()&&unit.shootGun(target))unit.rangedDraw=0;
                return;
            }
            if (distanceSqr > unit.firingRange() * unit.firingRange()
                    || !unit.hasLineOfSight(target)) {
                if (unit.getNavigation().isDone()) {
                    unit.getNavigation().moveTo(target, 1.0D);
                }
                unit.stopUsingItem();
                unit.rangedDraw = 0;
                return;
            }
            unit.getNavigation().stop();

            if (unit.rangedCooldown > 0) {
                unit.rangedCooldown--;
                return;
            }
            if (unit.rangedDraw > 0) {
                unit.rangedDraw--;
                if (unit.rangedDraw == 0) {
                    unit.performRangedAttack(target, 1.0F);
                    unit.rangedCooldown = 24;
                    unit.stopUsingItem();
                }
                return;
            }
            unit.rangedDraw = 20;
            unit.startUsingItem(InteractionHand.MAIN_HAND);
        }
    }

    // ------------------------------------------------------------------ 闲逛/回家

    private static final class ReturnHomeGoal extends Goal {
        private final FactionUnit unit;
        private final double speed;
        private int recalc;

        private ReturnHomeGoal(FactionUnit unit, double speed) {
            this.unit = unit;
            this.speed = speed;
        }

        @Override
        public boolean canUse() {
            BlockPos home = unit.getHome();
            if (unit.field.active() || home == null || unit.trip!=null||Invasion.raider(unit)||ShowcaseDrill.active(unit)) return false;
            if (unit.isCavalryMounted() || unit.isVehicleController()) return false;
            if (unit.getTarget() != null) return false;
            return unit.position().distanceToSqr(Vec3.atCenterOf(home)) > (unit.ownerStation!=null?12.0D*12.0D:18.0D*18.0D);
        }

        @Override
        public void start() {
            recalc = 0;
        }

        @Override
        public void tick() {
            BlockPos home = unit.getHome();
            if (home == null) return;
            if (--recalc > 0) return;
            recalc = 20;
            unit.getNavigation().moveTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D, speed);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }
    }

    /** 只在站点附近闲逛，不会走失。 */
    private static final class HomeStrollGoal extends RandomStrollGoal {
        private final FactionUnit unit;

        private HomeStrollGoal(FactionUnit unit, double speed) {
            super(unit, speed);
            this.unit = unit;
        }

        @Override
        public boolean canUse() {
            BlockPos home = unit.getHome();
            if (unit.field.active() || home == null || unit.trip!=null||Invasion.raider(unit)||ShowcaseDrill.active(unit)) return false;
            if (unit.isCavalryMounted() || unit.isVehicleController()) return false;
            if (unit.getTarget() != null) return false;
            if (unit.position().distanceToSqr(Vec3.atCenterOf(home)) > 16.0D * 16.0D) return false;
            if(unit.ownerStation!=null)setInterval(25);
            return super.canUse();
        }
    }
}

