package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import com.dsh.awr.combat.FactionRelations;
import com.dsh.awr.siege.SiegeAmmoPolicy;
import com.dsh.awr.siege.SiegeBlockDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * 投石机/火炮的弹丸：落地时执行 AW2X 4.0 的渐进破坏 + 面杀伤。
 *
 * <p>不用原版 TNT/火球，因为它们的爆炸会瞬间清坑并吃掉自然地形；
 * 这里把“伤害记账式破坏”和“自然地形保护”放在自己的命中回调里。</p>
 */
public class SiegeShot extends SiegeProjectile {
    public SiegeShot(net.minecraft.world.entity.EntityType<? extends SiegeShot> type, Level level) {
        super(type,level);
        shape(Shape.IRON);
    }

    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("AwrFaction",faction);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        faction=tag.getString("AwrFaction");
        shell=round()==Round.BAZOOKA?BAZOOKA:switch(shape()) {
            case STONE,PEBBLE -> SiegeAmmoPolicy.catapultShell(shape()==Shape.STONE);
            case GRAPE,CANISTER -> SiegeAmmoPolicy.cannonShell(shape()==Shape.GRAPE ? 10 : 24,false);
            default -> SiegeAmmoPolicy.cannonShell(16,true);
        };
    }

    static final SiegeAmmoPolicy.Shell BAZOOKA=new SiegeAmmoPolicy.Shell("IRON",3,24,0);
    private SiegeAmmoPolicy.Shell shell=SiegeAmmoPolicy.cannonShell(16,true);
    private String faction="";

    public SiegeShot(Level level, LivingEntity owner, String faction, SiegeAmmoPolicy.Shell shell) {
        this(AwrMod.SIEGE_SHOT.get(),level);
        setOwner(owner);
        shape(Shape.valueOf(shell.name()));
        this.faction = faction == null ? "" : faction;
        this.shell = shell;
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        impact(round()==Round.BAZOOKA?result.getLocation().add(Vec3.atLowerCornerOf(result.getDirection().getNormal()).scale(.03)):Vec3.atCenterOf(result.getBlockPos()));
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        impact(TankHull.body(result.getEntity()).position());
    }

    private void impact(Vec3 center) {
        if (!(this.level() instanceof ServerLevel server)) {
            this.discard();
            return;
        }
        if(round()!=Round.LEGACY)
            server.playSound(null,center.x,center.y,center.z,net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                    net.minecraft.sounds.SoundSource.BLOCKS,3.4f,1.32f);
        BlockPos pos = BlockPos.containing(center);
        if(round()!=Round.BAZOOKA)SiegeBlockDamage.breakSoftBlocks(server, pos, this.shell.radius(),
                this.shell.blockDamage(), SiegeBlockDamage.DEFAULT_MAX_HARDNESS, true, this.getId());

        AABB box = new AABB(center, center).inflate(this.shell.radius());
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, box, e->!SiegeEngine.insideTank(e))) {
            if (victim == this.getOwner() || isFriendly(this.faction, victim)) continue;
            double distance = victim.position().distanceTo(center);
            if(round()==Round.BAZOOKA){
                if(distance>shell.radius()||victim instanceof AwrWorkerEntity||victim instanceof AwrCourierEntity
                    ||getOwner() instanceof FactionUnit shooter&&!shooter.canHarm(victim))continue;
                if(server.clip(new net.minecraft.world.level.ClipContext(center.add(0,.1,0),victim.getBoundingBox().getCenter(),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==net.minecraft.world.phys.HitResult.Type.BLOCK)continue;
            }
            float damage = (float) (this.shell.entityDamage()*round().damage
                    * Math.max(0.35D, 1.0D - distance / (this.shell.radius() + 1.0D)));
            victim.hurt(this.damageSources().explosion(this, this.getOwner()), damage);
        }

        AwrMod.LOGGER.info("[AWR-SIEGE] impact shell={} at=({},{},{}) radius={} blockDmg={}",
                this.shell.name(), pos.getX(), pos.getY(), pos.getZ(),
                this.shell.radius(), String.format(Locale.ROOT, "%.2f", this.shell.blockDamage()));
        this.discard();
    }

    static boolean isFriendly(String faction, Entity entity) {
        return com.dsh.awr.combat.Allies.friendlySide(faction,entity);
    }
}
