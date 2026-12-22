package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** 城镇建筑/城墙模板的 AW2 size+offset（NBT 本身不保存 offset）。 */
public final class TownParts {
    public record Part(int sx, int sy, int sz, int ox, int oy, int oz) {
        public Vec3i size() {
            return new Vec3i(sx, sy, sz);
        }

        public Vec3i offset() {
            return new Vec3i(ox, oy, oz);
        }
    }

    private static volatile Map<String, Part> parts;

    private TownParts() {
    }

    public static Part get(String id) {
        ensure();
        return parts.get(id);
    }

    public static Part get(ResourceLocation id) {
        return get(id.getNamespace() + "/" + id.getPath());
    }

    private static void ensure() {
        if (parts == null) {
            synchronized (TownParts.class) {
                if (parts == null) {
                    load();
                }
            }
        }
    }

    private static void load() {
        Map<String, Part> out = new HashMap<>();
        read("/data/awr/worldgen/town_parts.json", out);
        read("/data/awr/worldgen/wall_parts.json", out);
        parts = Map.copyOf(out);
        AwrMod.LOGGER.info("[AWR-TOWNS] loaded {} town/wall part dimensions", out.size());
    }

    private static void read(String path, Map<String, Part> out) {
        try (InputStream in = AwrMod.class.getResourceAsStream(path)) {
            if (in == null) {
                AwrMod.LOGGER.warn("[AWR-TOWNS] missing {}", path);
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                JsonArray s = o.getAsJsonArray("size");
                JsonArray f = o.getAsJsonArray("offset");
                out.put(e.getKey(), new Part(
                        s.get(0).getAsInt(), s.get(1).getAsInt(), s.get(2).getAsInt(),
                        f.get(0).getAsInt(), f.get(1).getAsInt(), f.get(2).getAsInt()));
            }
        } catch (Exception ex) {
            AwrMod.LOGGER.error("[AWR-TOWNS] failed to read {}", path, ex);
        }
    }
}
