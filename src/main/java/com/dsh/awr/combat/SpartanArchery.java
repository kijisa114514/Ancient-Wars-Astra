package com.dsh.awr.combat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AW2X 4.0 {@code compat/SpartanArchery} 的移植，适配 1.21.1 的
 * {@code spartan_weaponry_unofficial}（包名 {@code org.xiyu.spartanweaponryunofficial}）。
 *
 * <p>不把斯巴达写进编译期依赖：所有类型都按类名 + 反射访问，
 * 没装斯巴达时每个方法都返回安全默认值。</p>
 */
public final class SpartanArchery {
    public static final String MOD_ID = "spartan_weaponry_unofficial";
    private static final String ITEM_PKG = "org.xiyu.spartanweaponryunofficial.item.";
    private static final boolean LOADED = ModList.get().isLoaded(MOD_ID);
    private static final Map<Item, Float> MULTIPLIER_CACHE = new ConcurrentHashMap<>();

    private SpartanArchery() {
    }

    public static boolean loaded() {
        return LOADED;
    }

    /** 弩矢：类名优先，注册名兜底。 */
    public static boolean isBolt(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !LOADED) {
            return false;
        }
        if (stack.getItem().getClass().getName().equals(ITEM_PKG + "BoltItem")) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !MOD_ID.equals(id.getNamespace())) {
            return false;
        }
        String path = id.getPath();
        return "bolt".equals(path) || path.endsWith("_bolt");
    }

    /** 实测弹药把请求初速放大多少倍（同一物品只探一次）。 */
    public static float launchMultiplier(Level level, LivingEntity shooter, ItemStack ammo) {
        if (!LOADED || level == null || ammo == null || ammo.isEmpty()) {
            return 1.0F;
        }
        Float cached = MULTIPLIER_CACHE.get(ammo.getItem());
        if (cached != null) {
            return cached;
        }
        float computed = 1.0F;
        try {
            AbstractArrow probe = createProjectile(level, shooter, ammo.copyWithCount(1));
            if (probe != null) {
                probe.shoot(0.0D, 0.0D, 1.0D, 1.0F, 0.0F);
                double length = probe.getDeltaMovement().length();
                if (length > 1.0E-4D && !Double.isNaN(length)) {
                    computed = (float) length;
                }
                probe.discard();
            }
        } catch (Throwable ignored) {
            // 探针失败按 1.0 处理
        }
        MULTIPLIER_CACHE.put(ammo.getItem(), computed);
        return computed;
    }

    /**
     * 斯巴达长弓的满蓄力倍率。{@code getArrowSpeed(20)} 会得到 1.0（公式恰好等于 1），
     * 必须传一个超过拉弓时长的值让 maxVelocity 截断生效；这里用 40。
     */
    public static float bowSpeedMultiplier(ItemStack weapon) {
        if (!LOADED || weapon == null || weapon.isEmpty()) {
            return 1.0F;
        }
        if (!weapon.getItem().getClass().getName().equals(ITEM_PKG + "LongbowItem")) {
            return 1.0F;
        }
        try {
            Method method = weapon.getItem().getClass().getMethod("getArrowSpeed", int.class);
            Object value = method.invoke(weapon.getItem(), 40);
            float speed = value instanceof Number n ? n.floatValue() : 1.0F;
            return speed > 0.01F && speed < 100.0F ? speed : 1.0F;
        } catch (Throwable ignored) {
            return 1.0F;
        }
    }

    /** 弩矢 → 斯巴达 BoltEntity；其它返回 null，由调用方走原版箭。 */
    public static AbstractArrow createBolt(Level level, LivingEntity shooter, ItemStack ammo) {
        if (!LOADED || level == null || ammo == null || ammo.isEmpty()) {
            return null;
        }
        if (!ammo.getItem().getClass().getName().equals(ITEM_PKG + "BoltItem")) {
            return null;
        }
        try {
            Method method = ammo.getItem().getClass().getMethod("createBolt",
                    Level.class, ItemStack.class, LivingEntity.class, ItemStack.class);
            Object value = method.invoke(ammo.getItem(), level, ammo, shooter, ItemStack.EMPTY);
            return value instanceof AbstractArrow arrow ? arrow : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static AbstractArrow createProjectile(Level level, LivingEntity shooter, ItemStack ammo) throws Exception {
        AbstractArrow bolt = createBolt(level, shooter, ammo);
        if (bolt != null) {
            return bolt;
        }
        if (ammo.getItem() instanceof ArrowItem arrowItem) {
            return arrowItem.createArrow(level, ammo, shooter, ItemStack.EMPTY);
        }
        return null;
    }
}
