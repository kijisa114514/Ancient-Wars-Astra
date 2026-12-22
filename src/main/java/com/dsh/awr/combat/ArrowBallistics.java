package com.dsh.awr.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * AW2X 4.0 {@code compat/ArrowBallistics} 的 1:1 移植（alpha209）。
 *
 * <p>按原版箭矢逐 tick 物理模拟求发射方向：</p>
 * <pre>pos += v; v *= 0.99; v.y -= 0.05;</pre>
 *
 * <p>两个关键实现细节与原版一致：</p>
 * <ol>
 *   <li>用「点到线段」算扫掠轨迹与目标的最近距离，而不是只看每 tick 末端采样点；</li>
 *   <li>多解时取最平的弹道（|俯仰角| 最小）。</li>
 * </ol>
 */
public final class ArrowBallistics {
    public static final double DRAG = 0.99D;
    public static final double GRAVITY = 0.05D;
    private static final int MAX_TICKS = 400;
    private static final double HIT_EPSILON = 0.05D;
    private static final double ACCEPT_MISS = 0.35D;
    private static final double COARSE_STEP = 0.25D;
    private static final double SCAN_LOW = -20.0D;
    private static final double SCAN_HIGH = 60.0D;

    private ArrowBallistics() {
    }

    /** 按目标当前速度做 3 轮提前量迭代。 */
    public static Vec3 predictAim(Vec3 origin, LivingEntity target, double speed) {
        Vec3 body = new Vec3(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        Vec3 aim = target.position().add(body);
        Vec3 velocity = target.getDeltaMovement();
        double safeSpeed = Math.max(0.1D, speed);
        for (int i = 0; i < 3; i++) {
            double flightTicks = origin.distanceTo(aim) / safeSpeed;
            aim = target.position().add(velocity.scale(flightTicks)).add(body);
        }
        return aim;
    }

    public static Vec3 solveDirection(Vec3 start, Vec3 aim, double speed) {
        Vec3 direct = aim.subtract(start);
        if (speed <= 0.01D || direct.lengthSqr() < 1.0E-6D) {
            return direct.normalize();
        }
        Vec3 flat = new Vec3(aim.x - start.x, 0.0D, aim.z - start.z);
        double horizontal = flat.length();
        if (horizontal < 0.01D) {
            return direct.normalize();
        }
        Vec3 axis = flat.scale(1.0D / horizontal);

        double bestDegrees = Double.NaN;
        double bestMiss = Double.MAX_VALUE;
        // Same grid in increasing absolute pitch. Negative angles still win ties.
        for (int i = 0; i <= 2 * SCAN_HIGH / COARSE_STEP; ++i) {
            double degrees = ((i + 1) / 2) * COARSE_STEP * ((i & 1) == 0 ? 1 : -1);
            if (degrees < SCAN_LOW) continue;
            double miss = missDistance(axis, degrees, speed, start, aim);
            if (miss < bestMiss || (miss == bestMiss && degrees < bestDegrees)) {
                bestMiss = miss;
                bestDegrees = degrees;
            }
            if (miss <= ACCEPT_MISS) {
                bestDegrees = degrees;
                break;
            }
        }
        if (Double.isNaN(bestDegrees)) {
            return direct.normalize();
        }
        return directionAt(axis, refine(axis, bestDegrees, speed, start, aim));
    }

    private static double refine(Vec3 axis, double seed, double speed, Vec3 start, Vec3 aim) {
        double low = seed - 0.5D;
        double high = seed + 0.5D;
        for (int i = 0; i < 40; i++) {
            double a = low + (high - low) / 3.0D;
            double b = high - (high - low) / 3.0D;
            if (missDistance(axis, a, speed, start, aim) < missDistance(axis, b, speed, start, aim)) {
                high = b;
            } else {
                low = a;
            }
        }
        return 0.5D * (low + high);
    }

    public static double missDistance(Vec3 axis, double degrees, double speed, Vec3 start, Vec3 aim) {
        Vec3 velocity = directionAt(axis, degrees).scale(speed);
        Vec3 position = start;
        double best = position.distanceTo(aim);
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            Vec3 next = position.add(velocity);
            double segment = pointToSegment(aim, position, next);
            if (segment < best) {
                best = segment;
            }
            if (best < HIT_EPSILON) {
                return best;
            }
            position = next;
            velocity = velocity.scale(DRAG);
            velocity = new Vec3(velocity.x, velocity.y - GRAVITY, velocity.z);
            // Horizontal velocity only decays. Once receding farther than the
            // best 3-D miss, even a vertical bullseye cannot improve the result.
            double dx = position.x - aim.x, dz = position.z - aim.z;
            if (dx * velocity.x + dz * velocity.z >= 0 && dx * dx + dz * dz > best * best + 1e-9) {
                break;
            }
        }
        return best;
    }

    private static double pointToSegment(Vec3 point, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lengthSqr = ab.lengthSqr();
        if (lengthSqr < 1.0E-9D) {
            return point.distanceTo(a);
        }
        double t = Math.max(0.0D, Math.min(1.0D, point.subtract(a).dot(ab) / lengthSqr));
        return point.distanceTo(a.add(ab.scale(t)));
    }

    public static Vec3 directionAt(Vec3 axis, double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        return new Vec3(axis.x * cos, Math.sin(radians), axis.z * cos).normalize();
    }
}
