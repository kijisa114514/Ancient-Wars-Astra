package com.dsh.awr.combat;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * AW2 1.12 {@code FactionRegistry.isHostileTowards} 的最小移植。
 *
 * <p>数据直接来自 AW2 1.12 的
 * {@code assets/ancientwarfare/registry/npc/factions.json}
 * （本包内复制为 {@code assets/awr/registry/npc/factions.json}），
 * 不写死任何"帝国打诺格"之类的规则。</p>
 *
 * <p>结构生成器把势力写成 {@code awnationempirecoastal} / {@code awtribalorcforest}，
 * 而 AW2 表里的键是 {@code empire} / {@code orc}，所以先做前缀与别名归一化。</p>
 */
public final class FactionRelations {
    private static final Map<String, Map<String, Boolean>> HOSTILE = new HashMap<>();
    private static final Map<String, Boolean> DEFAULTS = new HashMap<>();
    private static final Set<String> KNOWN = new HashSet<>();
    private static boolean loaded;
    private static boolean loadFailed;

    private FactionRelations() {
    }

    /** 把结构里的势力 id 归一化成 AW2 factions.json 的键。 */
    public static String normalize(String faction) {
        if (faction == null) {
            return "";
        }
        String s = faction.trim().toLowerCase(Locale.ROOT);
        for (String prefix : new String[]{"awnation", "awpower", "awtribal"}) {
            if (s.startsWith(prefix)) {
                s = s.substring(prefix.length());
                break;
            }
        }
        if (s.endsWith("_walls")) {
            s = s.substring(0, s.length() - "_walls".length());
        }
        return switch (s) {
            case "empirecoastal", "empiremod" -> "empire";
            case "noggcoastal", "noggmod" -> "nogg";
            case "norskacoastal" -> "norska";
            case "bufflokaforest", "bufflokaplains" -> "buffloka";
            case "orcforest", "orcruined" -> "orc";
            case "vyncanjungle" -> "vyncan";
            case "guildmerchant" -> "guild";
            case "lizardmen" -> "lizardman";
            default -> s;
        };
    }

    /**
     * {@code observer} 是否把 {@code target} 视为敌对势力。
     * 与 AW2 一致：只看 observer 自己的表；同势力永远不是敌对。
     */
    public static boolean isHostile(String observer, String target) {
        ensureLoaded();
        String a = normalize(observer);
        String b = normalize(target);
        if (a.isEmpty() || b.isEmpty() || a.equals(b)) {
            return false;
        }
        // The AW2 table has no "player" column. Use the same standing in both directions.
        if(b.equals("player"))return isHostile("player",a);
        if(a.equals("player")&&!KNOWN.contains(b))return true;
        Map<String, Boolean> table = HOSTILE.get(a);
        Boolean value = table == null ? null : table.get(b);
        if (value == null) {
            value = DEFAULTS.get(b);
        }
        return Boolean.TRUE.equals(value);
    }

    public static boolean isKnown(String faction) {
        ensureLoaded();
        return KNOWN.contains(normalize(faction));
    }

    private static synchronized void ensureLoaded() {
        if (loaded || loadFailed) {
            return;
        }
        try (InputStream in = FactionRelations.class.getResourceAsStream(
                "/assets/awr/registry/npc/factions.json")) {
            if (in == null) {
                loadFailed = true;
                AwrMod.LOGGER.warn("[AWR-FACTION] factions.json missing; all factions neutral");
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject defaults = root.getAsJsonObject("defaults");
            if (defaults != null && defaults.has("hostile_towards_factions")) {
                readTable(defaults.getAsJsonObject("hostile_towards_factions"), DEFAULTS);
            }
            for (JsonElement element : root.getAsJsonArray("factions")) {
                JsonObject faction = element.getAsJsonObject();
                String name = faction.get("name").getAsString().toLowerCase(Locale.ROOT);
                KNOWN.add(name);
                if (faction.has("hostile_towards_factions")) {
                    Map<String, Boolean> table = new HashMap<>();
                    readTable(faction.getAsJsonObject("hostile_towards_factions"), table);
                    HOSTILE.put(name, table);
                }
            }
            loaded = true;
            AwrMod.LOGGER.info("[AWR-FACTION] loaded {} faction relations", KNOWN.size());
        } catch (Throwable t) {
            loadFailed = true;
            AwrMod.LOGGER.warn("[AWR-FACTION] failed to load factions.json: {}", t.toString());
        }
    }

    private static void readTable(JsonObject object, Map<String, Boolean> out) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            out.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue().getAsBoolean());
        }
    }
}
