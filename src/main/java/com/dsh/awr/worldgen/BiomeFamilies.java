package com.dsh.awr.worldgen;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 1.12 → 1.21 群系名兼容层。
 *
 * <p>AW2 模板里大量群系是 1.12/旧模组名（taiga_cold、ice_flats、nt:oak_forest…），
 * 1.21 整合包里不存在。这里按群系族做回退：forest / plains / desert / snow / swamp / hills。
 * 精确匹配永远优先；只有精确为空时才用“族重叠数最大”的候选。</p>
 */
public final class BiomeFamilies {
    private BiomeFamilies() {
    }

    public static Set<String> of(String biome) {
        Set<String> out = new HashSet<>();
        if (biome == null) {
            return out;
        }
        String p = biome.toLowerCase(Locale.ROOT);
        int colon = p.indexOf(':');
        if (colon >= 0) {
            p = p.substring(colon + 1);
        }
        if (p.contains("forest") || p.contains("grove") || p.contains("jungle")
                || p.contains("woods") || p.contains("birch") || p.contains("cherry")) {
            out.add("forest");
        }
        if (p.contains("plains") || p.contains("meadow") || p.contains("savanna")
                || p.contains("prairie")) {
            out.add("plains");
        }
        if (p.contains("desert") || p.contains("badlands") || p.contains("mesa")
                || p.contains("dune")) {
            out.add("desert");
        }
        if (p.contains("snow") || p.contains("frozen") || p.contains("ice")
                || p.contains("taiga") || p.contains("tundra")) {
            out.add("snow");
        }
        if (p.contains("swamp") || p.contains("mangrove") || p.contains("bog")
                || p.contains("marsh")) {
            out.add("swamp");
        }
        if (p.contains("mountain") || p.contains("peak") || p.contains("hill")
                || p.contains("highland")) {
            out.add("hills");
        }
        return out;
    }

    public static int overlap(String a, String b) {
        Set<String> fa = of(a);
        Set<String> fb = of(b);
        if (fa.isEmpty() || fb.isEmpty()) {
            return 0;
        }
        int n = 0;
        for (String f : fa) {
            if (fb.contains(f)) {
                n++;
            }
        }
        return n;
    }
}
