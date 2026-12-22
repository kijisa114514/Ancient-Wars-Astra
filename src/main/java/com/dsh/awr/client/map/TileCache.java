package com.dsh.awr.client.map;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 已探索地形的落盘缓存（仿旅行地图）。
 *
 * <p>一个区块 = 一块 16x16 的瓦片，每格存一个 ARGB。玩家走到哪采到哪，采完就写盘；
 * 之后即使区块卸载/重进游戏，地图也能把那一块画出来，而不是一片深灰。</p>
 *
 * <p>存放位置：<code>&lt;gameDir&gt;/awr_map/&lt;世界名&gt;/&lt;维度&gt;/c_&lt;chunkX&gt;_&lt;chunkZ&gt;.bin</code>，
 * 每块 1 KB（256 个 int，小端）。单机世界名取自存档目录名，服务器取地址。</p>
 */
public final class TileCache {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int TILE = 16;
    private static final int TILE_BYTES = TILE * TILE * 4;
    private static final int MAX_LOADED_TILES = 4096;

    private final Map<Long, int[]> tiles = new HashMap<>();
    private final Set<Long> dirty = new HashSet<>();
    private final Set<Long> missing = new HashSet<>();
    private Path root;

    /** 换世界/维度时调用：清掉内存缓存并切目录。 */
    public void useWorld(String worldKey, String dimension) {
        Path dir = Minecraft.getInstance().gameDirectory.toPath()
                .resolve("awr_map")
                .resolve(sanitize(worldKey))
                .resolve(sanitize(dimension));
        if (dir.equals(root)) {
            return;
        }
        flush();
        root = dir;
        tiles.clear();
        dirty.clear();
        missing.clear();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOGGER.warn("[AWR-MAP] 无法创建地图缓存目录 {}: {}", dir, e.toString());
        }
    }

    /** 当前世界的缓存键：单机用存档名，服务器用地址。 */
    public static String worldKey() {
        Minecraft mc = Minecraft.getInstance();
        try {
            MinecraftServer server = mc.getSingleplayerServer();
            if (server != null) {
                // getWorldPath(ROOT) 结尾可能带分隔符，直接 getFileName() 会拿到 null
                java.nio.file.Path root = server.getWorldPath(LevelResource.ROOT).normalize();
                java.nio.file.Path fileName = root.getFileName();
                String name = fileName == null ? "" : fileName.toString();
                if (!name.isEmpty()) {
                    return name;
                }
            }
            if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) {
                return "server_" + mc.getCurrentServer().ip;
            }
        } catch (Exception ignored) {
            // 退化成默认键
        }
        return "unknown";
    }

    public static String dimensionKey(net.minecraft.resources.ResourceLocation location) {
        return location.getNamespace() + "_" + location.getPath();
    }

    private static String sanitize(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            sb.append(Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' ? c : '_');
        }
        return sb.toString();
    }

    private static long key(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    /** 读一个方块（世界坐标）的缓存色；没有缓存返回 0。 */
    public int getBlock(int worldX, int worldZ) {
        long k = key(worldX >> 4, worldZ >> 4);
        int[] tile = tile(k);
        if (tile == null) {
            return 0;
        }
        return tile[((worldZ & 15) * TILE) + (worldX & 15)];
    }

    /** 写一个方块（世界坐标）的缓存色。 */
    public void setBlock(int worldX, int worldZ, int argb) {
        long k = key(worldX >> 4, worldZ >> 4);
        int[] tile = tiles.get(k);
        if (tile == null) {
            tile = new int[TILE * TILE];
            tiles.put(k, tile);
        }
        int idx = ((worldZ & 15) * TILE) + (worldX & 15);
        if (tile[idx] != argb) {
            tile[idx] = argb;
            dirty.add(k);
        }
    }

    private int[] tile(long k) {
        int[] tile = tiles.get(k);
        if (tile != null) {
            return tile;
        }
        if (missing.contains(k)) {
            return null;
        }
        tile = readTile(k);
        if (tile == null) {
            missing.add(k);
            return null;
        }
        if (tiles.size() >= MAX_LOADED_TILES) {
            flush();
            tiles.clear();
        }
        tiles.put(k, tile);
        return tile;
    }

    private Path fileFor(long chunkKey) {
        if (root == null) {
            return null;
        }
        int cx = (int) (chunkKey >> 32);
        int cz = (int) chunkKey;
        return root.resolve("c_" + cx + "_" + cz + ".bin");
    }

    private int[] readTile(long chunkKey) {
        Path file = fileFor(chunkKey);
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length != TILE_BYTES) {
                return null;
            }
            ByteBuffer buf = ByteBuffer.wrap(bytes);
            int[] tile = new int[TILE * TILE];
            for (int i = 0; i < tile.length; i++) {
                tile[i] = buf.getInt();
            }
            return tile;
        } catch (IOException e) {
            return null;
        }
    }

    /** 把改过的瓦片写盘（每 2 秒左右调一次即可）。 */
    public void flush() {
        if (dirty.isEmpty() || root == null) {
            return;
        }
        int written = 0;
        for (Long k : dirty) {
            int[] tile = tiles.get(k);
            Path file = fileFor(k);
            if (tile == null || file == null) {
                continue;
            }
            ByteBuffer buf = ByteBuffer.allocate(TILE_BYTES);
            for (int value : tile) {
                buf.putInt(value);
            }
            try {
                Files.write(file, buf.array());
                written++;
            } catch (IOException e) {
                LOGGER.warn("[AWR-MAP] 写缓存失败 {}: {}", file, e.toString());
            }
        }
        if (written > 0) {
            LOGGER.info("[AWR-MAP] 落盘 {} 块瓦片 -> {}", written, root);
        }
        dirty.clear();
    }

    public int cachedTileCount() {
        return tiles.size();
    }
}
