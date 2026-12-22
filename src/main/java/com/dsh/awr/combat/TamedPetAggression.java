package com.dsh.awr.combat;

import com.dsh.awr.AwrMod;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Locale;
import java.util.UUID;

/**
 * AW2X 4.0 {@code combat/TamedPetAggression} 的移植（alpha214）。
 *
 * <p>原版宠物只有“主人打谁它打谁”，没有主动索敌。这里每 20 tick 错峰扫描：
 * 已驯服/有主人、主人是玩家、没坐下、当前无目标 → 在 12 格内找最近的
 * {@link Enemy}（排除苦力怕、黑名单、同主宠物、无视线）。</p>
 */
@EventBusSubscriber(modid = AwrMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class TamedPetAggression {
    private static final double HUNT_RADIUS = 12.0D;

    private TamedPetAggression() {
    }

    @SubscribeEvent
    public static void onLivingTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (entity.level().isClientSide) return;
        if (!(entity instanceof Mob mob)) return;
        if ((entity.tickCount + entity.getId()) % 20 != 0) return;
        if (!isPlayerOwnedPet(mob)) return;
        if (mob instanceof TamableAnimal tame && tame.isOrderedToSit()) return;

        LivingEntity current = mob.getTarget();
        if (current != null && current.isAlive()) return;

        LivingEntity hostile = findNearestHostile(mob);
        if (hostile != null) {
            mob.setTarget(hostile);
            AwrMod.LOGGER.info("[AWR-PET] {} locked {} (dist={})",
                    mob.getName().getString(), hostile.getName().getString(),
                    String.format(Locale.ROOT, "%.1f", Math.sqrt(mob.distanceToSqr(hostile))));
        }
    }

    private static boolean isPlayerOwnedPet(Mob mob) {
        UUID owner = ownerId(mob);
        if (owner == null) return false;
        if (!(mob instanceof TamableAnimal) && !(mob instanceof OwnableEntity)) return false;
        if (mob instanceof TamableAnimal tame && !tame.isTame()) return false;
        return mob.level().getServer() != null
                && mob.level().getServer().getPlayerList().getPlayer(owner) != null;
    }

    private static UUID ownerId(LivingEntity entity) {
        if (entity instanceof TamableAnimal tame) {
            return tame.isTame() ? tame.getOwnerUUID() : null;
        }
        if (entity instanceof OwnableEntity ownable) {
            return ownable.getOwnerUUID();
        }
        if (entity instanceof Player player) {
            return player.getUUID();
        }
        return null;
    }

    private static LivingEntity findNearestHostile(Mob mob) {
        AABB box = mob.getBoundingBox().inflate(HUNT_RADIUS);
        UUID ownOwner = ownerId(mob);
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : mob.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (!(candidate instanceof Enemy)) continue;
            if (candidate instanceof Creeper) continue;
            if (!candidate.isAlive() || !mob.canAttack(candidate)) continue;
            if (TargetFilters.isBlacklisted(candidate)) continue;
            UUID candidateOwner = ownerId(candidate);
            if (candidateOwner != null && candidateOwner.equals(ownOwner)) continue;
            if (!mob.hasLineOfSight(candidate)) continue;
            double distance = mob.distanceToSqr(candidate);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }
}
