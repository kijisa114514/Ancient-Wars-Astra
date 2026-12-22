package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import com.dsh.awr.combat.FactionRelations;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Locale;

/**
 * 弩炮弹：AW2X 4.0 {@code BallistaUnitDamageMixin} 的移植。
 *
 * <p>AW2 的 {@code BallistaBoltEntity.onHitEntity} 把攻城伤害原样给活体，
 * 于是弩炮同时是全模组最强的反步兵武器。这里对活体（非攻城器）×0.35，
 * 城门/建筑伤害不受影响。</p>
 */
public class SiegeBolt extends SiegeProjectile {
    public SiegeBolt(net.minecraft.world.entity.EntityType<? extends SiegeBolt> type, Level level) {
        super(type,level);
    }
    public void asBullet(){shape(Shape.BULLET);}
    public void asRocket() { shape(Shape.ROCKET); }

    public SiegeBolt(Level level, LivingEntity owner, ItemStack pickup, ItemStack firedFrom) {
        this(AwrMod.SIEGE_BOLT.get(),level);
        setOwner(owner);
        setPickupItemStack(pickup.copyWithCount(1));
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity hit = result.getEntity();
        if (round()!=Round.MOSIN && hit instanceof LivingEntity living && !(living instanceof SiegeEngine)
                && !isFriendly(living)) {
            double original = this.getBaseDamage();
            this.setBaseDamage(original * 0.35D);
            AwrMod.LOGGER.info("[AWR-SIEGE] ballista-hit target={} dmg={} (base={} x0.35)",
                    living.getName().getString(),
                    String.format(Locale.ROOT, "%.1f", original * 0.35D),
                    String.format(Locale.ROOT, "%.1f", original));
        }
        if(shape()==Shape.BULLET)setSoundEvent(net.minecraft.sounds.SoundEvents.CHAIN_HIT);
        super.onHitEntity(result);
        if(shape()==Shape.BULLET&&!isRemoved())discard();
    }

    private boolean isFriendly(LivingEntity target) {
        if (this.getOwner() instanceof SiegeEngine engine) {
            return SiegeShot.isFriendly(engine.getFaction(), target);
        }
        return false;
    }
}
