package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 原版 {@code registry/structure/territory_settings.json} 的读取。
 * 默认值 (11, 1, 1, 1) 与原版 {@code TerritorySettingRegistry.defaultSettings} 一致。
 */
public final class TerritorySettings {
    public record Settings(int maxRadiusInChunks, float perChunkClusterValueMultiplier,
                           float structureGenerationChanceMultiplier, float territoryWeightMultiplier) {
    }

    private static Settings defaults = new Settings(11, 1.0F, 1.0F, 1.0F);
    private static final Map<String, Settings> BY_NAME = new HashMap<>();
    private static volatile boolean loaded;

    private TerritorySettings() {
    }

    private static float maxChanceMultiplier;
    public static float maxChanceMultiplier(){
        ensure();
        if(maxChanceMultiplier==0){
            float max=defaults.structureGenerationChanceMultiplier();
            for(Settings value:BY_NAME.values())max=Math.max(max,value.structureGenerationChanceMultiplier());
            maxChanceMultiplier=max;
        }
        return maxChanceMultiplier;
    }
    public static Settings get(String territoryName) {
        ensure();
        return BY_NAME.getOrDefault(normalize(territoryName), defaults);
    }

    public static double maxCenterDistanceSq(String territoryName) {
        double radius = get(territoryName).maxRadiusInChunks() * 16.0D;
        return radius * radius;
    }

    public static String normalize(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    private static void ensure() {
        if (loaded) {
            return;
        }
        synchronized (TerritorySettings.class) {
            if (loaded) {
                return;
            }
            load();
            loaded = true;
        }
    }

    private static void load() {
        try (InputStream in = AwrMod.class.getResourceAsStream(
                "/data/awr/worldgen/territory_settings.json")) {
            if (in == null) {
                AwrMod.LOGGER.warn("[AWR-TERRITORY] missing territory_settings.json, using defaults");
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("defaults")) {
                defaults = parse(root.getAsJsonObject("defaults"), defaults);
            }
            if (root.has("territories")) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("territories").entrySet()) {
                    BY_NAME.put(normalize(e.getKey()),
                            parse(e.getValue().getAsJsonObject(), defaults));
                }
            }
            AwrMod.LOGGER.info("[AWR-TERRITORY] loaded {} territory settings (default radius {} chunks)",
                    BY_NAME.size(), defaults.maxRadiusInChunks());
        } catch (Exception e) {
            AwrMod.LOGGER.error("[AWR-TERRITORY] failed to load territory settings", e);
        }
    }

    private static Settings parse(JsonObject o, Settings base) {
        int radius = o.has("max_radius_in_chunks")
                ? o.get("max_radius_in_chunks").getAsInt() : base.maxRadiusInChunks();
        float chunk = o.has("per_chunk_cluster_value_multiplier")
                ? o.get("per_chunk_cluster_value_multiplier").getAsFloat() : base.perChunkClusterValueMultiplier();
        float chance = o.has("structure_generation_chance_multiplier")
                ? o.get("structure_generation_chance_multiplier").getAsFloat() : base.structureGenerationChanceMultiplier();
        float weight = o.has("territory_weight_multiplier")
                ? o.get("territory_weight_multiplier").getAsFloat() : base.territoryWeightMultiplier();
        return new Settings(radius, chunk, chance, weight);
    }
}
