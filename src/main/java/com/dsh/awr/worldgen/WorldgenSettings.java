package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 1.12 {@code AWStructureStatics} 的可配置项。
 *
 * <p>默认值与 1.12 完全一致：0.075 / 400 / 0.125 / 1440 / 1.0。
 * 资源包或整合包可以通过 {@code data/awr/worldgen/worldgen_settings.json} 覆盖；
 * 缺文件、缺字段或解析失败时逐项回落到默认值。</p>
 */
public final class WorldgenSettings {
    public record Values(
            boolean enableWorldGen,
            boolean enableStructureGeneration,
            boolean enableTownGeneration,
            float randomGenerationChance,
            int spawnProtectionRange,
            int townClosestDistance,
            float townGenerationChance,
            float chunkClusterValue
    ) {
    }

    private static volatile Values values;

    private WorldgenSettings() {
    }

    private static Values defaults() {
        return new Values(true, true, true, 0.075F, 400, 90 * 16, 0.125F, 1.0F);
    }

    private static Values get() {
        if (values == null) {
            synchronized (WorldgenSettings.class) {
                if (values == null) {
                    values = load();
                }
            }
        }
        return values;
    }

    private static Values load() {
        Values def = defaults();
        try (InputStream in = AwrMod.class.getResourceAsStream(
                "/data/awr/worldgen/worldgen_settings.json")) {
            if (in == null) {
                return def;
            }
            JsonObject o = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            Values loaded = new Values(
                    bool(o, "enableWorldGen", def.enableWorldGen),
                    bool(o, "enableStructureGeneration", def.enableStructureGeneration),
                    bool(o, "enableTownGeneration", def.enableTownGeneration),
                    number(o, "randomGenerationChance", def.randomGenerationChance),
                    integer(o, "spawnProtectionRange", def.spawnProtectionRange),
                    integer(o, "townClosestDistance", def.townClosestDistance),
                    number(o, "townGenerationChance", def.townGenerationChance),
                    number(o, "chunkClusterValue", def.chunkClusterValue));
            AwrMod.LOGGER.info("[AWR-WORLDGEN] settings chance={} spawnProtection={} townChance={} townDistance={} cluster={}",
                    loaded.randomGenerationChance, loaded.spawnProtectionRange,
                    loaded.townGenerationChance, loaded.townClosestDistance,
                    loaded.chunkClusterValue);
            return loaded;
        } catch (Exception e) {
            AwrMod.LOGGER.warn("[AWR-WORLDGEN] failed to read worldgen_settings.json, using defaults", e);
            return def;
        }
    }

    public static boolean enableWorldGen() {
        return get().enableWorldGen;
    }

    public static boolean enableStructureGeneration() {
        return get().enableStructureGeneration;
    }

    public static boolean enableTownGeneration() {
        return get().enableTownGeneration;
    }

    public static float randomGenerationChance() {
        return get().randomGenerationChance;
    }

    public static int spawnProtectionRange() {
        return get().spawnProtectionRange;
    }

    public static int townClosestDistance() {
        return get().townClosestDistance;
    }

    public static float townGenerationChance() {
        return get().townGenerationChance;
    }

    public static float chunkClusterValue() {
        return get().chunkClusterValue;
    }

    private static boolean bool(JsonObject o, String key, boolean def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsBoolean() : def;
    }

    private static int integer(JsonObject o, String key, int def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : def;
    }

    private static float number(JsonObject o, String key, float def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsFloat() : def;
    }
}
