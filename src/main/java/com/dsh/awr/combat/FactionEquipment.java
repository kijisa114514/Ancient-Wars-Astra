package com.dsh.awr.combat;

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
 * AW2 1.12 {@code faction_npc_defaults.json} 的装备子集。
 *
 * <p>只取每势力/每兵种的 {@code equipment.mainhand} 与 {@code equipment.offhand}：
 * 这决定“这个士兵到底有没有盾”，避免给所有 soldier 一刀切发盾。
 * 主手仍交给 {@link com.dsh.awr.entity.SpartanLoadouts} 换成斯巴达同类武器。</p>
 */
public final class FactionEquipment {
    public record Gear(String mainhand, boolean shield) {
    }

    private static final Gear EMPTY = new Gear("", false);
    private static final Map<String, Map<String, Gear>> GEAR = new HashMap<>();
    private static final Map<String, Gear> DEFAULT_GEAR = new HashMap<>();
    private static boolean loaded;
    private static boolean loadFailed;

    private FactionEquipment() {
    }

    public static Gear get(String faction, String role) {
        ensureLoaded();
        String f = FactionRelations.normalize(faction);
        String r = normalizeRole(role);
        Map<String, Gear> table = GEAR.get(f);
        if (table == null) {
            return EMPTY;
        }
        Gear gear = find(table, r);
        if (gear != null) {
            return gear;
        }
        // knight/guard 等本模组角色在 AW2 里没有同名 subtype，退回 soldier。
        gear = find(table, r.contains(".") ? r.substring(0, r.indexOf('.')) : r);
        if (gear != null) {
            return gear;
        }
        // 势力没有显式配置该兵种时，AW2 会继承 defaults.npc_subtypes。
        gear = find(DEFAULT_GEAR, r);
        if (gear == null) {
            gear = find(DEFAULT_GEAR, r.contains(".") ? r.substring(0, r.indexOf('.')) : r);
        }
        if (gear != null) {
            return gear;
        }
        return table.getOrDefault("soldier", EMPTY);
    }

    private static String normalizeRole(String role) {
        String r = role == null ? "" : role.toLowerCase(Locale.ROOT).trim();
        if (r.equals("engineer")) {
            return "siege_engineer";
        }
        return r;
    }

    /** 同时兼容 `mounted_archer`、`soldier.elite`、`soldier_elite` 三种写法。 */
    private static Gear find(Map<String, Gear> table, String role) {
        String raw = role == null ? "" : role.toLowerCase(Locale.ROOT).trim();
        String dotted = raw.replace('_', '.');
        String underscored = raw.replace('.', '_');
        for (String key : new String[]{raw, dotted, underscored}) {
            Gear gear = table.get(key);
            if (gear != null) {
                return gear;
            }
        }
        return null;
    }

    private static synchronized void ensureLoaded() {
        if (loaded || loadFailed) {
            return;
        }
        try (InputStream in = FactionEquipment.class.getResourceAsStream(
                "/assets/awr/registry/npc/faction_npc_defaults.json")) {
            if (in == null) {
                loadFailed = true;
                AwrMod.LOGGER.warn("[AWR-EQUIP] faction_npc_defaults.json missing");
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject defaults = root.getAsJsonObject("defaults");
            if (defaults != null) {
                readSubtypes(defaults, DEFAULT_GEAR);
            }
            JsonObject factions = root.getAsJsonObject("factions");
            if (factions != null) {
                for (Map.Entry<String, JsonElement> entry : factions.entrySet()) {
                    readFaction(entry.getValue().getAsJsonObject(), GEAR.computeIfAbsent(
                            entry.getKey().toLowerCase(Locale.ROOT), k -> new HashMap<>()));
                }
            }
            loaded = true;
            AwrMod.LOGGER.info("[AWR-EQUIP] loaded {} faction equipment tables, {} default subtypes",
                    GEAR.size(), DEFAULT_GEAR.size());
        } catch (Throwable t) {
            loadFailed = true;
            AwrMod.LOGGER.warn("[AWR-EQUIP] failed to load faction_npc_defaults.json: {}", t.toString());
        }
    }

    private static void readFaction(JsonObject faction, Map<String, Gear> out) {
        readSubtypes(faction, out);
    }

    private static void readSubtypes(JsonObject faction, Map<String, Gear> out) {
        JsonObject subtypes = faction.getAsJsonObject("npc_subtypes");
        if (subtypes == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> entry : subtypes.entrySet()) {
            JsonObject subtype = entry.getValue().getAsJsonObject();
            JsonObject equipment = subtype.getAsJsonObject("equipment");
            if (equipment == null) {
                continue;
            }
            String mainhand = equipment.has("mainhand")
                    ? equipment.get("mainhand").getAsString() : "";
            String offhand = equipment.has("offhand")
                    ? equipment.get("offhand").getAsString() : "";
            boolean shield = offhand.toLowerCase(Locale.ROOT).contains("shield");
            out.put(entry.getKey().toLowerCase(Locale.ROOT), new Gear(mainhand, shield));
        }
    }
}
