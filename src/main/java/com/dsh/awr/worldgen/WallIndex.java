package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * AW2 城墙部件索引：每个势力一套 16×16 模块（直墙 / 角塔 / 城门 / 门侧）。
 * 数据来自 jar 内 {@code data/awr/worldgen/walls.json}。
 */
public final class WallIndex {
    public record Part(String id, int sx, int sy, int sz) {
    }

    public record Set(Part corner, Part straight, Part tower, Part gate, Part gateLeft, Part gateRight) {
        public Part straightOrTower(int index) {
            if (tower != null && Math.floorMod(index, 7) == 3) return tower;
            return straight != null ? straight : corner;
        }
    }

    private static final Map<String, Set> BY_FACTION = new HashMap<>();

    static {
        load();
    }

    private WallIndex() {
    }

    private static void load() {
        try (InputStream in = WallIndex.class.getResourceAsStream("/data/awr/worldgen/walls.json")) {
            if (in == null) {
                AwrMod.LOGGER.warn("[AWR-WALLS] walls.json not found");
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, com.google.gson.JsonElement> e : root.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                BY_FACTION.put(e.getKey().toLowerCase(Locale.ROOT), new Set(
                        part(o, "corner"), part(o, "straight"), part(o, "tower"),
                        part(o, "gate"), part(o, "gate_left"), part(o, "gate_right")));
            }
            AwrMod.LOGGER.info("[AWR-WALLS] loaded {} faction wall sets", BY_FACTION.size());
        } catch (Exception ex) {
            AwrMod.LOGGER.error("[AWR-WALLS] failed to load walls.json", ex);
        }
    }

    @Nullable
    private static Part part(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) return null;
        JsonObject p = o.getAsJsonObject(key);
        var size = p.getAsJsonArray("size");
        return new Part(p.get("id").getAsString(),
                size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt());
    }

    /** awnationempire / empiremod -> empire */
    public static String normalize(String faction) {
        String key = faction == null ? "" : faction.toLowerCase(Locale.ROOT);
        if (key.startsWith("awnation")) key = key.substring("awnation".length());
        if (key.endsWith("mod")) key = key.substring(0, key.length() - 3);
        return key;
    }

    @Nullable
    public static Set get(String faction) {
        return BY_FACTION.get(normalize(faction));
    }
}
