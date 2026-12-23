package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * AW2 {@code VehicleBase} / Remastered {@code ChestPushcartEntity} 的
 * “车体 + 控制乘客”结构在 1.21 上的等价实现。
 *
 * <p>AW2 的车体是 {@code Entity}（不是 {@code LivingEntity}），自带
 * {@code VEHICLE_HEALTH}、护甲、{@code getControllingPassenger()}，
 * 箭矢打中车体后由 {@code SiegeCrewDamageMixin} 把 35% 伤害转给乘员。
 * 1.21 的 {@code Entity} 没有 {@code attackEntityFrom/hurt}，箭矢也不会伤害非
 * {@code LivingEntity}，所以本模组保留 {@code LivingEntity} 外壳，但把
 * **控制乘客、血量/护甲、乘员承伤** 按 AW2 语义放在这个基类里。</p>
 *
 * <p>可乘坐对象只允许 {@link FactionUnit}；第一位乘客就是控制者。</p>
 */
public abstract class CrewedVehicle extends PathfinderMob {
    /** AW2X 4.0 §3.3 的默认比例。 */
    public static final double CREW_DAMAGE_SHARE = 0.35D;

    protected CrewedVehicle(EntityType<? extends CrewedVehicle> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setNoAi(true);
    }

    @Nullable
    public FactionUnit getController() {
        return getOperator() instanceof FactionUnit unit ? unit : null;
    }

    @Nullable
    public LivingEntity getOperator() {
        for (Entity passenger : this.getPassengers()) {
            if (passenger instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return getOperator();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return (passenger instanceof FactionUnit unit && unit.engineer() || passenger instanceof Player)
                && this.getPassengers().isEmpty();
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        // 站在车体后侧，避免和车体模型/武器重叠。
        double yaw = Math.toRadians(this.getYRot());
        double backX = -Math.sin(yaw) * 0.35D;
        double backZ = Math.cos(yaw) * 0.35D;
        move.accept(passenger, this.getX() + backX, this.getY() + 1.05D, this.getZ() + backZ);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return new Vec3(0.0D, 1.05D, 0.0D);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        LivingEntity crew = getOperator();
        boolean damaged = super.hurt(source, amount);
        // 只对弹射物转移，和 AW2X 的 onlyProjectiles=true 一致。
        if (!(this instanceof SiegeEngine engine && engine.getEngineType().tank())
                && damaged && crew != null && crew != source.getEntity()
                && source.getDirectEntity() instanceof AbstractArrow) {
            float shared = (float) (amount * CREW_DAMAGE_SHARE);
            crew.hurt(source, shared);
            AwrMod.LOGGER.info("[AWR-CREW] vehicle={} crew={} incoming={} shared={} vehicleHp={} crewHp={}",
                    this.getId(), crew.getId(),
                    String.format(Locale.ROOT, "%.1f", amount),
                    String.format(Locale.ROOT, "%.1f", shared),
                    String.format(Locale.ROOT, "%.1f", this.getHealth()),
                    String.format(Locale.ROOT, "%.1f", crew.getHealth()));
        }
        return damaged;
    }

    @Override
    public void die(DamageSource source) {
        this.ejectPassengers();
        super.die(source);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void checkDespawn() {
        // 车体是结构/玩家放置的持久实体。
    }

    // External impulses are separate from engine travel, steering and gravity.
    @Override public void knockback(double strength,double x,double z) {}
    @Override public void push(double x,double y,double z) {}
    @Override public void push(Entity other) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        openMenu(player);
        return InteractionResult.CONSUME;
    }

    /** 子类打开各自的 GUI；默认无 GUI。 */
    protected void openMenu(Player player) {
    }
}
