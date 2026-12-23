package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 普通结构索引。字段来自 AW2 .aws 校验块（19 个字段 + worldGen / clusterValue /
 * blockSwap / dimension 信息），缺字段时按原版默认值回落。
 */
public final class WorldgenIndex {
    public record Entry(
            String id,
            String faction,
            String territory,
            String type,
            int sx, int sy, int sz,
            int ox, int oy, int oz,
            List<String> biomes,
            boolean biomeWhiteList,
            int selectionWeight,
            int minDuplicateDistance,
            boolean unique,
            boolean preserveBlocks,
            int border,
            int leveling,
            int fill,
            int minWaterDepth,
            int maxWaterDepth,
            int minGenerationHeight,
            int maxGenerationHeight,
            int clusterValue,
            boolean blockSwap,
            boolean preventNaturalHostileSpawns,
            List<Integer> dimensions,
            boolean dimensionWhiteList,
            String biomeReplacement
    ) {
        public boolean isGround() {
            return "ground".equals(type);
        }

        public boolean isIsland() {
            return "island".equals(type);
        }

        public boolean isWater() {
            return "water".equals(type);
        }
    }

    private static volatile List<Entry> entries;
    private static volatile Map<String, List<Entry>> byTerritory;
    private static volatile Map<String, List<Entry>> biomesByTerritory;
    private static volatile Map<String, List<String>> territoriesByBiome;
    private static volatile Map<String, Entry> byId;
    private static final Map<String, List<String>> TERRITORY_BIOME_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private WorldgenIndex() {
    }

    public static List<Entry> all() {
        ensure();
        return entries;
    }

    public static Entry byId(String id) {
        ensure();
        return byId.get(id);
    }

    public static int size() {
        ensure();
        return entries.size();
    }

    public static int factionCount() {
        ensure();
        return (int) entries.stream().map(Entry::faction).distinct().count();
    }

    /** 领地模板数（不含 generic），用于原版 territoryWeight 计算。 */
    public static int templateCount(String territory) {
        ensure();
        return byTerritory.getOrDefault(TerritorySettings.normalize(territory), List.of()).size();
    }

    public static int genericTemplateCount() {
        ensure();
        return byTerritory.getOrDefault("generic", List.of()).size();
    }

    /** 原版 TerritoryManager.addTerritoryInBiome：只有白名单模板才会注册“群系→领地”。 */
    public static List<String> territoriesInBiome(String biome) {
        ensure();
        List<String> exact = territoriesByBiome.get(biome);
        if (exact != null && !exact.isEmpty()) {
            return exact;
        }
        return TERRITORY_BIOME_CACHE.computeIfAbsent(biome, b -> {
            int best = 0;
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, List<Entry>> e : biomesByTerritory.entrySet()) {
                int score = 0;
                for (Entry entry : e.getValue()) {
                    for (String templateBiome : entry.biomes()) {
                        score = Math.max(score, BiomeFamilies.overlap(templateBiome, b));
                    }
                }
                if (score > best) {
                    best = score;
                    out.clear();
                }
                if (score == best && score > 0) {
                    out.add(e.getKey());
                }
            }
            return List.copyOf(out);
        });
    }

    /** 领地 BFS 用：群系是否属于该领地的模板群系集合（精确或群系族）。 */
    private record Lookup(String territory, String biome) {}
    private static final Map<String,Set<String>> BIOMES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Lookup,Boolean> FITS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Lookup,List<Entry>> PICKS = new java.util.concurrent.ConcurrentHashMap<>();

    public static boolean biomeFitsTerritory(String territory, String biome) {
        if (biome == null || biome.isEmpty()) return false;
        return FITS.computeIfAbsent(new Lookup(TerritorySettings.normalize(territory),biome),
                k -> fits(k.territory,k.biome));
    }

    private static boolean fits(String territory, String biome) {
        ensure();
        Set<String> biomes = biomesOfTerritory(territory);
        if (biomes.contains(biome)) {
            return true;
        }
        if (territoriesByBiome.containsKey(biome)) return false;
        Set<String> families = BiomeFamilies.of(biome);
        if (families.isEmpty()) {
            return false;
        }
        for (String b : biomes) {
            if (BiomeFamilies.overlap(b, biome) > 0) {
                return true;
            }
        }
        return false;
    }

    public static Set<String> territoryNames() {
        ensure();
        return biomesByTerritory.keySet();
    }

    public static Set<String> biomesOfTerritory(String territory) {
        ensure();
        return BIOMES.computeIfAbsent(TerritorySettings.normalize(territory), name -> {
            Set<String> out = new HashSet<>();
            for (Entry e : biomesByTerritory.getOrDefault(name, List.of())) out.addAll(e.biomes());
            return Set.copyOf(out);
        });
    }

    /**
     * 原版候选集合：templatesByTerritory[territory] ∪ templatesByTerritory["generic"]，
     * 再与 templatesByBiome[biome] 取交集。
     */
    public static List<Entry> candidates(String territory, String biome) {
        ensure();
        return PICKS.computeIfAbsent(new Lookup(TerritorySettings.normalize(territory),biome),
                k -> select(k.territory,k.biome));
    }

    private static List<Entry> select(String territory, String biome) {
        List<Entry> territoryTemplates = byTerritory.getOrDefault(
                TerritorySettings.normalize(territory), List.of());
        List<Entry> genericTemplates = byTerritory.getOrDefault("generic", List.of());
        LinkedHashSet<Entry> out = new LinkedHashSet<>(territoryTemplates);
        out.addAll(genericTemplates);
        out.removeIf(e -> !biomeMatches(e, biome));
        return List.copyOf(out);
    }

    public static boolean biomeMatches(Entry e, String biome) {
        if (biome == null || biome.isEmpty()) {
            return false;
        }
        boolean listed = e.biomes().contains(biome);
        if (!e.biomeWhiteList()) {
            return !listed;
        }
        if (listed) {
            return true;
        }
        // 1.12 群系名在 1.21 不存在时按群系族回退；精确匹配永远优先。
        ensure();
        if (territoriesByBiome.containsKey(biome)) return false;
        for (String templateBiome : e.biomes()) {
            if (BiomeFamilies.overlap(templateBiome, biome) > 0) {
                return true;
            }
        }
        return false;
    }

    private static void ensure() {
        if (entries == null) {
            synchronized (WorldgenIndex.class) {
                if (entries == null) {
                    load();
                }
            }
        }
    }

    private static void load() {
        List<Entry> out = new ArrayList<>();
        Map<String, List<Entry>> terr = new HashMap<>();
        Map<String, List<Entry>> terrBiomes = new HashMap<>();
        Map<String, List<String>> biomeTerr = new HashMap<>();
        Map<String, Entry> ids = new HashMap<>();
        try (InputStream in = AwrMod.class.getResourceAsStream(
                "/data/awr/worldgen/structures.json")) {
            if (in == null) {
                AwrMod.LOGGER.warn("[AWR-WORLDGEN] missing structures.json");
                byTerritory = Map.of();
                biomesByTerritory = Map.of();
                territoriesByBiome = Map.of();
                byId = Map.of();
                entries = List.of();
                return;
            }
            JsonArray arr = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                if (o.has("worldGen") && !o.get("worldGen").getAsBoolean()) {
                    if (Thornkeep.ID.equals(str(o,"id",""))) ids.put(Thornkeep.ID,parse(o));
                    continue;
                }
                Entry e = parse(o);
                out.add(e);
                ids.put(e.id(), e);
                String t = TerritorySettings.normalize(e.territory().isEmpty() ? "generic" : e.territory());
                terr.computeIfAbsent(t, k -> new ArrayList<>()).add(e);
                if (e.biomeWhiteList()) {
                    if (!e.biomes().isEmpty()) terrBiomes.computeIfAbsent(t, k -> new ArrayList<>()).add(e);
                    for (String biome : e.biomes()) {
                        List<String> names = biomeTerr.computeIfAbsent(biome, k -> new ArrayList<>());
                        if (!names.contains(t)) {
                            names.add(t);
                        }
                    }
                }
            }
        } catch (Exception ex) {
            AwrMod.LOGGER.error("[AWR-WORLDGEN] failed to load structure index", ex);
        }
        byTerritory = Map.copyOf(terr);
        biomesByTerritory = Map.copyOf(terrBiomes);
        territoriesByBiome = Map.copyOf(biomeTerr);
        byId = Map.copyOf(ids);
        entries = List.copyOf(out);
        AwrMod.LOGGER.info("[AWR-WORLDGEN] loaded {} structures / {} territories / {} biomes",
                out.size(), terr.size(), biomeTerr.size());
    }

    private static Entry parse(JsonObject o) {
        JsonArray size = o.getAsJsonArray("size");
        JsonArray offset = o.has("offset") ? o.getAsJsonArray("offset") : new JsonArray();
        List<String> biomes = new ArrayList<>();
        if (o.has("biomes")) {
            for (JsonElement b : o.getAsJsonArray("biomes")) {
                String resolved = BiomeNames.resolve(b.getAsString());
                if (resolved != null && !biomes.contains(resolved)) biomes.add(resolved);
            }
        }
        List<Integer> dims = new ArrayList<>();
        if (o.has("dimensionList")) {
            for (JsonElement d : o.getAsJsonArray("dimensionList")) {
                dims.add(d.getAsInt());
            }
        }
        if (dims.isEmpty()) {
            dims.add(0);
        }
        return new Entry(
                str(o, "id", ""),
                str(o, "faction", ""),
                str(o, "territory", ""),
                str(o, "type", "ground"),
                size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt(),
                arr(offset, 0), arr(offset, 1), arr(offset, 2),
                List.copyOf(biomes),
                bool(o, "biomeWhiteList", true),
                integer(o, "selectionWeight", 1),
                integer(o, "minDuplicateDistance", 1),
                bool(o, "unique", false),
                bool(o, "preserveBlocks", false),
                integer(o, "border", 0),
                integer(o, "leveling", 0),
                integer(o, "fill", 0),
                integer(o, "minWaterDepth", 0),
                integer(o, "maxWaterDepth", 255),
                integer(o, "minGenerationHeight", 0),
                integer(o, "maxGenerationHeight", 255),
                integer(o, "clusterValue", 1),
                bool(o, "blockSwap", false),
                bool(o, "preventNaturalHostileSpawns", false),
                List.copyOf(dims),
                bool(o, "dimensionWhiteList", true),
                str(o, "biomeReplacement", ""));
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

    private static int arr(JsonArray a, int i) {
        return a != null && a.size() > i ? a.get(i).getAsInt() : 0;
    }
}
