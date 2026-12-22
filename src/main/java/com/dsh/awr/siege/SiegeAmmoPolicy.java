package com.dsh.awr.siege;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * AW2X 4.0 {@code siege/SiegeAmmoPolicy} 的移植。
 *
 * <p>AW2 的炮台永远装 {@code IRON_SHOT_10}；这里按距离与掩体选择弹种。
 * 本模组没有 AW2 的弹药枚举/物品，所以把同样的规则映射为
 * “弹种参数”（半径、实体伤害、每击方块伤害），并在日志里保留原前缀名。</p>
 */
public final class SiegeAmmoPolicy {
    private SiegeAmmoPolicy() {
    }

    public record Shell(String name, int radius, double entityDamage, double blockDamage) {
    }

    public static Shell cannonShell(double distance, boolean cover) {
        if (cover) {
            return new Shell("IRON", 1, 8.0D, 1.0D);
        }
        if (distance <= 16.0D) {
            return new Shell("GRAPE", 3, 12.0D, 0.25D);
        }
        return new Shell("CANISTER", 2, 9.0D, 0.5D);
    }

    public static Shell catapultShell(boolean cover) {
        return cover
                ? new Shell("STONE", 2, 10.0D, 0.75D)
                : new Shell("PEBBLE", 4, 8.0D, 0.25D);
    }

    /**
     * 瞄脚；命中点 ≥95% 距离视为掠地；自然方块不算掩体。
     * 这是 v1.4.34 之后最终采用的判据，而不是“眼睛到目标中心一条线”。
     */
    public static boolean isCovered(Entity self, LivingEntity target) {
        try {
            Vec3 from = self.getEyePosition();
            Vec3 to = new Vec3(target.getX(), target.getY() + 0.1D, target.getZ());
            HitResult hit = self.level().clip(new ClipContext(
                    from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
            if (hit.getType() == HitResult.Type.MISS) {
                return false;
            }
            if (!(hit instanceof BlockHitResult blockHit)) {
                return false;
            }
            double total = Math.max(0.01D, from.distanceTo(to));
            if (blockHit.getLocation().distanceTo(from) / total >= 0.95D) {
                return false;
            }
            return !SiegeBlockDamage.isNatural(self.level().getBlockState(blockHit.getBlockPos()));
        } catch (Throwable ignored) {
            return false;
        }
    }
}
