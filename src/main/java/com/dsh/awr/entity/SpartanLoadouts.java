package com.dsh.awr.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Locale;

/**
 * AW2 武器 → Spartan Weaponry 同类武器。
 *
 * <p>用户要求不复刻 AW2 武器，所以这里不保留任何 AW2 武器 id；
 * 只根据原主手物品的名字/角色选择 Spartan 中同类武器。
 * 找不到对应物品时回退到原版铁剑/弓。</p>
 */
public final class SpartanLoadouts {
    private static final String SPARTAN = "spartan_weaponry_unofficial";

    private SpartanLoadouts() {
    }

    public static Item resolve(String legacyMainhand, String role) {
        String s = ((legacyMainhand == null ? "" : legacyMainhand) + " "
                + (role == null ? "" : role)).toLowerCase(Locale.ROOT);

        // 用户要求：NPC 武器统一换成斯巴达同类武器。
        // 弓 → 长弓（有 maxVelocity 1.25 倍率，正是 4.0 §2.6 要复现的部分）；
        // 弩 → 重弩；盾不是武器，由 FactionUnit 放到副手。
        if (s.contains("crossbow")) return spartan("heavy_crossbow_iron_strengthened");
        if (s.contains("bow")) return spartan("longbow_iron_strengthened");
        if (s.contains("shield")) return spartan("iron_longsword");

        if (s.contains("spear")) return spartan("iron_spear");
        if (s.contains("halberd")) return spartan("iron_halberd");
        if (s.contains("pike")) return spartan("iron_pike");
        if (s.contains("lance")) return spartan("iron_lance");
        if (s.contains("battleaxe") || s.contains("battle_axe")) return spartan("iron_battleaxe");
        if (s.contains("warhammer") || s.contains("war_hammer") || s.contains("hammer")) {
            return spartan("iron_warhammer");
        }
        if (s.contains("mace")) return spartan("iron_flanged_mace");
        if (s.contains("dagger")) return spartan("iron_dagger");
        if (s.contains("greatsword") || s.contains("great_sword")) return spartan("iron_greatsword");
        if (s.contains("katana")) return spartan("iron_katana");
        if (s.contains("saber")) return spartan("iron_saber");
        if (s.contains("rapier")) return spartan("iron_rapier");
        if (s.contains("glaive")) return spartan("iron_glaive");
        if (s.contains("sword")) return spartan("iron_longsword");

        if (s.contains("archer") || s.contains("ranged")) {
            return spartan("longbow_iron_strengthened");
        }
        return spartan("iron_longsword");
    }

    private static Item spartan(String path) {
        Item item = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath(SPARTAN, path));
        return item == Items.AIR ? Items.IRON_SWORD : item;
    }

    private static Item vanilla(String path) {
        Item item = BuiltInRegistries.ITEM.get(
                ResourceLocation.withDefaultNamespace(path));
        return item == Items.AIR ? Items.IRON_SWORD : item;
    }
}
