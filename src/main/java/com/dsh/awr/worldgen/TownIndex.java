package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 城镇模板索引，字段来自 .awt header + 墙表/墙图案。 */
public final class TownIndex {
    public record House(String id, int weight) {
    }

    public record Wall(String name, String type, int id, int weight, String template) {
    }

    public record Town(
            String name,
            String faction,
            String territory,
            int selectionWeight,
            int minSize,
            int maxSize,
            int buildingExpansion,
            int townBlockSize,
            int townPlotSize,
            int wallStyle,
            int wallSize,
            int exteriorSize,
            int exteriorPlotSize,
            int interiorEmptyPlotChance,
            List<String> roadBlocks,
            String lamp,
            String biomeReplacement,
            boolean biomeWhiteList,
            List<String> biomes,
            List<Integer> dimensions,
            boolean dimensionWhiteList,
            List<String> unique,
            List<String> main,
            List<House> houses,
            List<House> cosmetic,
            List<House> exterior,
            List<Wall> walls,
            Map<Integer, int[]> wallPatterns,
            int clusterValue,
            boolean preventNaturalHostileSpawns,
            float randomVillagersPerChunk
    ) {
        public boolean isBiomeValid(String biome) {
            // 城镇类型必须严格跟随群系：精确名或 BiomeNames 的显式 1.12→1.21 映射。
            // 不使用 forest/plains 这种宽泛族回退，避免 Nogg 桦木镇生成在橡木林。
            boolean listed = biomes.stream().anyMatch(b -> BiomeNames.matches(b, biome));
            return biomeWhiteList == listed;
        }

        public boolean isDimensionValid(int dim) {
            return dimensionWhiteList == dimensions.contains(dim);
        }

        public boolean isTerritoryValid(String territoryName) {
            return territory.isEmpty() || territory.equalsIgnoreCase(territoryName);
        }

        public Wall wall(int index) {
            return index >= 0 && index < walls.size() ? walls.get(index) : null;
        }
    }

    private static volatile List<Town> towns;
    private static volatile Map<String, Town> byName;

    private TownIndex() {
    }

    public static List<Town> all() {
        ensure();
        return towns;
    }

    public static Town byName(String name) {
        ensure();
        return byName.get(name.toLowerCase(java.util.Locale.ROOT));
    }

    public static List<Town> validAt(ServerLevel level, String biome, int dim, int minArea) {
        ensure();
        List<Town> exact = new ArrayList<>();
        for (Town t : towns) {
            if (t.isDimensionValid(dim) && t.minSize() <= minArea && t.isBiomeValid(biome)) {
                exact.add(t);
            }
        }
        if (!exact.isEmpty()) {
            return exact;
        }
        // 不做群系族回退：没有精确/显式映射匹配时宁可不生成，也不生成错误类型。
        return List.of();
    }

    /** 兼容旧命令：按群系挑一个模板（不看领地/尺寸）。 */
    public static Town pick(RandomSource random, String biome) {
        ensure();
        List<Town> candidates = new ArrayList<>();
        for (Town t : towns) {
            if (t.isBiomeValid(biome)) {
                candidates.add(t);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        int total = 0;
        for (Town t : candidates) {
            total += Math.max(1, t.selectionWeight());
        }
        int roll = random.nextInt(total);
        for (Town t : candidates) {
            roll -= Math.max(1, t.selectionWeight());
            if (roll < 0) {
                return t;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    private static void ensure() {
        if (towns == null) {
            synchronized (TownIndex.class) {
                if (towns == null) {
                    load();
                }
            }
        }
    }

    private static void load() {
        List<Town> out = new ArrayList<>();
        Map<String, Town> names = new LinkedHashMap<>();
        try (InputStream in = AwrMod.class.getResourceAsStream("/data/awr/worldgen/towns.json")) {
            if (in == null) {
                AwrMod.LOGGER.warn("[AWR-TOWNS] missing towns.json");
                towns = List.of();
                byName = Map.of();
                return;
            }
            JsonArray arr = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                List<House> houses = houses(o, "houses");
                List<House> cosmetic = houses(o, "cosmetic");
                List<House> exterior = houses(o, "exterior");
                List<Wall> walls = new ArrayList<>();
                if (o.has("walls")) {
                    for (JsonElement w : o.getAsJsonArray("walls")) {
                        JsonObject wo = w.getAsJsonObject();
                        walls.add(new Wall(str(wo, "name", ""), str(wo, "type", "wall"),
                                integer(wo, "wallId", 0), integer(wo, "weight", 1),
                                str(wo, "template", "")));
                    }
                }
                Map<Integer, int[]> patterns = new LinkedHashMap<>();
                if (o.has("wallPatterns")) {
                    for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("wallPatterns").entrySet()) {
                        JsonArray a = e.getValue().getAsJsonArray();
                        int[] p = new int[a.size()];
                        for (int i = 0; i < a.size(); i++) {
                            p[i] = a.get(i).getAsInt();
                        }
                        patterns.put(Integer.parseInt(e.getKey()), p);
                    }
                }
                List<String> road = new ArrayList<>();
                if (o.has("roadBlocks")) {
                    for (JsonElement r : o.getAsJsonArray("roadBlocks")) {
                        road.add(r.getAsString());
                    }
                }
                Town t = new Town(
                        str(o, "name", ""),
                        str(o, "faction", ""),
                        str(o, "territory", ""),
                        integer(o, "selectionWeight", 0),
                        integer(o, "minSize", 3),
                        integer(o, "maxSize", 9),
                        integer(o, "buildingExpansion", 0),
                        integer(o, "townBlockSize", 48),
                        integer(o, "townPlotSize", 3),
                        integer(o, "wallStyle", 0),
                        integer(o, "wallSize", 0),
                        integer(o, "exteriorSize", 0),
                        integer(o, "exteriorPlotSize", 1),
                        integer(o, "interiorEmptyPlotChance", 0),
                        List.copyOf(road),
                        str(o, "lamp", ""),
                        str(o, "biomeReplacement", ""),
                        bool(o, "biomeWhiteList", true),
                        strings(o, "biomes"),
                        integers(o, "dimensionList"),
                        bool(o, "dimensionWhiteList", true),
                        strings(o, "unique"),
                        strings(o, "main"),
                        List.copyOf(houses),
                        List.copyOf(cosmetic),
                        List.copyOf(exterior),
                        List.copyOf(walls),
                        Map.copyOf(patterns),
                        integer(o, "clusterValue", 0),
                        bool(o, "preventNaturalHostileSpawns", false),
                        o.has("randomVillagersPerChunk") ? o.get("randomVillagersPerChunk").getAsFloat() : 0);
                out.add(t);
                names.put(t.name().toLowerCase(java.util.Locale.ROOT), t);
            }
        } catch (Exception e) {
            AwrMod.LOGGER.error("[AWR-TOWNS] failed to load towns", e);
        }
        towns = List.copyOf(out);
        byName = Map.copyOf(names);
        AwrMod.LOGGER.info("[AWR-TOWNS] loaded {} town templates", out.size());
    }

    private static List<House> houses(JsonObject o, String key) {
        List<House> out = new ArrayList<>();
        if (!o.has(key)) {
            return out;
        }
        for (JsonElement e : o.getAsJsonArray(key)) {
            JsonArray pair = e.getAsJsonArray();
            out.add(new House(pair.get(0).getAsString(), pair.get(1).getAsInt()));
        }
        return out;
    }

    private static List<String> strings(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        if (o.has(key)) {
            for (JsonElement e : o.getAsJsonArray(key)) {
                out.add(e.getAsString());
            }
        }
        return List.copyOf(out);
    }

    private static List<Integer> integers(JsonObject o, String key) {
        List<Integer> out = new ArrayList<>();
        if (o.has(key)) {
            for (JsonElement e : o.getAsJsonArray(key)) {
                out.add(e.getAsInt());
            }
        }
        return List.copyOf(out);
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : def;
    }

    private static int integer(JsonObject o, String key, int def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : def;
    }

    private static boolean bool(JsonObject o, String key, boolean def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsBoolean() : def;
    }
}
