package com.dsh.awr.client;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 客户端侧的名单缓存：服务端每 2 秒推一次，这里只负责存与解析。
 *
 * <p>格式：`N|uuid|名字|种类|x|y|z|血|上限` 与 `W|种类|x|y|z`。</p>
 */
public final class ClientRoster {

    public record Npc(UUID id, String name, String kind, int x, int y, int z, int hp, int maxHp) {
    }

    public record Site(String kind, BlockPos pos, String tool) {
    }

    private static final Map<BlockPos, List<Npc>> NPCS = new HashMap<>();
    private static final Map<BlockPos, List<Site>> SITES = new HashMap<>();
    private static final Map<BlockPos, Integer> TABS = new HashMap<>();

    private ClientRoster() {
    }

    public static void update(BlockPos core, int tab, String data) {
        List<Npc> npcs = new ArrayList<>();
        List<Site> sites = new ArrayList<>();
        for (String line : data.split("\n")) {
            if (line.isEmpty()) {
                continue;
            }
            String[] f = line.split("\\|", -1);
            try {
                if ("N".equals(f[0]) && f.length >= 9) {
                    npcs.add(new Npc(UUID.fromString(f[1]), f[2], f[3],
                            Integer.parseInt(f[4]), Integer.parseInt(f[5]), Integer.parseInt(f[6]),
                            Integer.parseInt(f[7]), Integer.parseInt(f[8])));
                } else if ("W".equals(f[0]) && f.length >= 5) {
                    sites.add(new Site(f[1], new BlockPos(Integer.parseInt(f[2]),
                            Integer.parseInt(f[3]), Integer.parseInt(f[4])),f.length>5?f[5]:"-"));
                }
            } catch (RuntimeException ignored) {
                // 单行坏了就跳过，不影响整张名单
            }
        }
        TABS.put(core.immutable(), tab);
        NPCS.put(core.immutable(), npcs);
        SITES.put(core.immutable(), sites);
    }

    public static List<Npc> npcs(BlockPos core) {
        return NPCS.getOrDefault(core, List.of());
    }

    public static int tab(BlockPos core) {
        return TABS.getOrDefault(core, 0);
    }

    public static List<Site> sites(BlockPos core) {
        return SITES.getOrDefault(core, List.of());
    }

    public static void clear(BlockPos core) {
        TABS.remove(core);
        NPCS.remove(core);
        SITES.remove(core);
    }
}
