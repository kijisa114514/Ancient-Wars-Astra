package com.dsh.awr.worldgen;

import java.util.Locale;
import java.util.Map;

/**
 * 1.12 / 旧模组群系名 → 1.21 群系名的**精确**映射。
 *
 * <p>城镇类型必须严格跟随群系：Nogg 只允许桦木林，Empire 只允许橡木林/草甸，
 * Norska 只允许雪原/冷针叶林，Sarkonid 只允许沙漠/恶地，Undead 只允许沼泽/荒芜。
 * 因此城镇选择不使用“forest/plains”这种宽泛族回退，而是先把模板群系映射到 1.21，
 * 再与当前群系做相等比较。</p>
 *
 * <p>普通结构仍保留 {@link BiomeFamilies} 的族回退，因为普通结构数量多、模板群系更杂；
 * 城镇是地标，错误类型比“少生成”更明显。</p>
 */
public final class BiomeNames {
    private BiomeNames() {
    }

    private static final Map<String, String> RENAMES = Map.ofEntries(
            // 1.12 原版名
            Map.entry("minecraft:beaches", "minecraft:beach"),
            Map.entry("minecraft:stone_beach", "minecraft:stony_shore"),
            Map.entry("minecraft:cold_beach", "minecraft:snowy_beach"),
            Map.entry("minecraft:extreme_hills", "minecraft:windswept_hills"),
            Map.entry("minecraft:smaller_extreme_hills", "minecraft:windswept_hills"),
            Map.entry("minecraft:extreme_hills_with_trees", "minecraft:windswept_forest"),
            Map.entry("minecraft:swampland", "minecraft:swamp"),
            Map.entry("minecraft:mutated_swampland", "minecraft:swamp"),
            Map.entry("minecraft:hell", "minecraft:nether_wastes"),
            Map.entry("minecraft:mesa", "minecraft:badlands"),
            Map.entry("minecraft:mutated_mesa", "minecraft:eroded_badlands"),
            Map.entry("minecraft:savanna_rock", "minecraft:savanna_plateau"),
            Map.entry("minecraft:forest_hills", "minecraft:wooded_hills"),
            Map.entry("minecraft:birch_forest_hills", "minecraft:birch_forest"),
            Map.entry("minecraft:jungle_hills", "minecraft:jungle"),
            Map.entry("minecraft:mutated_forest", "minecraft:flower_forest"),
            Map.entry("minecraft:mutated_plains", "minecraft:sunflower_plains"),
            Map.entry("minecraft:mutated_desert", "minecraft:desert"),
            Map.entry("minecraft:desert_hills", "minecraft:desert"),
            Map.entry("minecraft:mutated_savanna", "minecraft:savanna"),
            Map.entry("minecraft:mutated_jungle", "minecraft:jungle"),
            Map.entry("minecraft:mutated_birch_forest", "minecraft:birch_forest"),
            Map.entry("minecraft:mutated_taiga", "minecraft:taiga"),
            Map.entry("minecraft:mutated_extreme_hills", "minecraft:windswept_hills"),
            Map.entry("minecraft:mutated_ice_flats", "minecraft:snowy_plains"),
            Map.entry("minecraft:mutated_mesa_clear_rock", "minecraft:eroded_badlands"),
            Map.entry("minecraft:mutated_mesa_rock", "minecraft:wooded_badlands"),
            Map.entry("minecraft:redwood_taiga", "minecraft:old_growth_spruce_taiga"),
            Map.entry("minecraft:redwood_taiga_hills", "minecraft:old_growth_spruce_taiga"),
            Map.entry("minecraft:mutated_redwood_taiga", "minecraft:old_growth_pine_taiga"),
            Map.entry("minecraft:taiga_cold", "minecraft:snowy_taiga"),
            Map.entry("minecraft:taiga_cold_hills", "minecraft:snowy_taiga"),
            Map.entry("minecraft:ice_flats", "minecraft:snowy_plains"),
            Map.entry("minecraft:ice_mountains", "minecraft:snowy_plains"),
            Map.entry("minecraft:roofed_forest", "minecraft:dark_forest"),
            Map.entry("minecraft:mutated_roofed_forest", "minecraft:dark_forest"),

            // Netherlicious / Traverse / Environs / BYG / Spooky / Aux 旧模组
            Map.entry("nt:oak_forest", "minecraft:forest"),
            Map.entry("nt:oak_forest_hills", "minecraft:wooded_hills"),
            Map.entry("nt:tall_oak_forest", "minecraft:dark_forest"),
            Map.entry("nt:tall_oak_forest_hills", "minecraft:dark_forest"),
            Map.entry("nt:cold_forest_hill", "minecraft:windswept_forest"),
            Map.entry("traverse:meadow", "minecraft:meadow"),
            Map.entry("traverse:forested_hills", "minecraft:wooded_hills"),
            Map.entry("environs:tall_oak_forest", "minecraft:dark_forest"),
            Map.entry("environs:tall_oak_forest_hills", "minecraft:dark_forest"),

            Map.entry("nt:cold_birch_forest", "minecraft:old_growth_birch_forest"),
            Map.entry("nt:cold_birch_forest_hills", "minecraft:old_growth_birch_forest"),
            Map.entry("nt:birch_hills", "minecraft:birch_forest"),
            Map.entry("traverse:birch_forested_hills", "minecraft:birch_forest"),

            Map.entry("biomesoplenty:cold_desert", "minecraft:snowy_plains"),
            Map.entry("traverse:snowy_coniferous_forest", "minecraft:snowy_taiga"),

            Map.entry("environs:sandstone_ranges", "minecraft:badlands"),
            Map.entry("nt:sahel", "minecraft:desert"),
            Map.entry("traverse:desert_shrubland", "minecraft:desert"),
            Map.entry("nt:tropical_desert", "minecraft:desert"),
            Map.entry("byg:bsonorandesert", "minecraft:desert"),

            Map.entry("spookybiomes:ghostly_forest", "minecraft:dark_forest"),
            Map.entry("spookybiomes:seeping_forest", "minecraft:dark_forest"),
            Map.entry("biomesoplenty:dead_forest", "minecraft:dark_forest"),
            Map.entry("environs:wasteland_spikes", "minecraft:badlands"),
            Map.entry("biomesoplenty:dead_swamp", "minecraft:swamp"),
            Map.entry("environs:wasteland_eroded", "minecraft:badlands"),
            Map.entry("environs:dry_oak_forest", "minecraft:savanna"),
            Map.entry("auxbiomes:wasteland", "minecraft:badlands")
    );

    /** @return 1.21 群系名；空/无效名返回 null。 */
    public static String resolve(String name) {
        if (name == null) {
            return null;
        }
        String n = name.trim().toLowerCase(Locale.ROOT);
        if (n.isEmpty() || "minecraft:".equals(n) || "minecraft:minecraft:".equals(n)) {
            return null;
        }
        return RENAMES.getOrDefault(n, n);
    }

    /** 模板群系是否就是当前 1.21 群系（精确或显式映射）。 */
    public static boolean matches(String templateBiome, String actualBiome) {
        if (templateBiome == null || actualBiome == null) {
            return false;
        }
        if (templateBiome.equalsIgnoreCase(actualBiome)) {
            return true;
        }
        String mapped = resolve(templateBiome);
        return mapped != null && mapped.equalsIgnoreCase(actualBiome);
    }
}
