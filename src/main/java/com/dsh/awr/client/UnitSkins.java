package com.dsh.awr.client;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 势力皮肤池：由 build_skin_pools.py 从 AW2 skin_pack 生成
 * assets/awr/textures/entity/faction/pools.json，运行期读取。
 */
public final class UnitSkins {
    private static final Map<String, String[]> POOLS = load();
    private static final String[] DEFAULT = {"default.png"};

    private UnitSkins() {
    }

    private static Map<String, String[]> load() {
        Map<String, String[]> out = new LinkedHashMap<>();
        try (var in = AwrMod.class.getResourceAsStream(
                "/assets/awr/textures/entity/faction/pools.json")) {
            if (in == null) {
                return out;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                var arr = e.getValue().getAsJsonArray();
                String[] names = new String[arr.size()];
                for (int i = 0; i < arr.size(); i++) {
                    names[i] = arr.get(i).getAsString();
                }
                if (names.length > 0) {
                    out.put(e.getKey().toLowerCase(Locale.ROOT), names);
                }
            }
        } catch (Exception e) {
            AwrMod.LOGGER.warn("[AWR] failed to load faction skin pools", e);
        }
        return out;
    }

    public static ResourceLocation texture(String faction, String role, String variant) {
        String key = normalize(faction);
        String[] pool = POOLS.get(key);
        if (pool == null) {
            for (String alias : new String[]{key.replace("coastal", ""),
                    key.replace("ruined", ""), key.replace("goblins", "goblin")}) {
                pool = POOLS.get(alias);
                if (pool != null) break;
            }
        }
        if (pool == null || pool.length == 0) {
            pool = DEFAULT;
        }
        int index;
        try {
            index = Math.floorMod(Integer.parseInt(variant), pool.length);
        } catch (NumberFormatException ignored) {
            index = Math.floorMod((faction + "|" + role).hashCode(), pool.length);
        }
        return ResourceLocation.fromNamespaceAndPath("awr",
                "textures/entity/faction/" + pool[index]);
    }

    /** awnationempire / awnationempiremod / awnationempirecoastal -> empire */
    public static String normalize(String faction) {
        String key = faction == null ? "" : faction.toLowerCase(Locale.ROOT);
        if (key.startsWith("awnation")) key = key.substring("awnation".length());
        if (key.endsWith("mod")) key = key.substring(0, key.length() - 3);
        if (key.endsWith("coastal")) key = key.substring(0, key.length() - "coastal".length());
        return key;
    }
}
