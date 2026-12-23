package com.dsh.awr.core.client;

import com.dsh.awr.core.KingdomCoreMenu;
import com.dsh.awr.client.map.TileCache;
import com.dsh.awr.client.ClientRoster;
import com.dsh.awr.core.Recruitment;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import java.util.List;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** JourneyMap terrain and AWR claim, worker and worksite overlays. */
public class KingdomCoreScreen extends AbstractContainerScreen<KingdomCoreMenu> {

    private static final int PANEL_W = 320;
    private static final int PANEL_H = 200;

    private static final int MAP_X = 58;
    private static final int MAP_Y = 28;
    private static final int MAP_W = 170;
    private static final int MAP_H = 130;
    /** 每个地图像素是 2×2 的游戏像素。 */
    private static final int CELL = 2;

    private static final int TAB_X = 6;
    private static final int TAB_Y = 28;
    private static final int TAB_W = 46;
    private static final int TAB_H = 16;
    private static final int TAB_GAP = 2;

    private static final int ROSTER_ROWS = 9;
    private static final int ROSTER_ROW_H = 12;
    private static final int HIRE_W = 74;
    private static final int HIRE_H = 14;
    private int rosterScroll;
    /** 选中了某个工作方块、正在挑工人时，这里存它的坐标。 */
    private net.minecraft.core.BlockPos pendingSite;
    /** 玩家自己点过页签后，就不再让服务端的建议页签覆盖。 */
    private boolean userPickedTab;

    private static final String[] TABS = {
            "gui.awr.core.tab.overview",
            "gui.awr.core.tab.territory",
            "gui.awr.core.tab.residents",
            "gui.awr.core.tab.worksites", "配装", "军团", "补给"
    };

    /** 当前页签：0 概览 / 1 领地 / 2 NPC 名单 / 3 工坊。 */
    private int activeTab;

    private final int[] colors = new int[(MAP_W / CELL) * (MAP_H / CELL)];
    /** 1x 时每格的 4 个子像素色（贴图 2x2 象限），放大时不用。 */
    private int[] subColors;
    /** 已探索地形的落盘缓存。 */
    private final TileCache tiles = new TileCache();
    private String tileWorldKey = "";
    private String tileDimKey = "";
    private long lastFlush = Long.MIN_VALUE;
    private static final java.util.Map<BlockState, int[]> STATE_SPRITE = new java.util.HashMap<>();
    /** 玩家自己选的缩放档（0/1/2）；实际档位还会被「领地必须装得进视野」抬高。 */
    private int userZoom=-1;
    private final com.dsh.awr.client.map.JourneySurface surface=new com.dsh.awr.client.map.JourneySurface();
    private boolean journey, panning;
    private ClientRoster.Site hoveredSite;
    private double panX,panZ;
    private int lastRadius=-1;
    @Override public void removed(){surface.close();super.removed();}
    private long lastSample = Long.MIN_VALUE;
    private BlockPos sampledCore = BlockPos.ZERO;
    /** 地图左上角对应的世界方块坐标（采样时确定，绘制领地边界要用同一套换算）。 */
    private int viewOriginX;
    private int viewOriginZ;

    /** 手填半径的输入框（1..8 区块）。 */
    private SupplyPanel supplies;
    private KitPanel kits;
    private LegionPanel legion;
    private EditBox radiusBox;
    /** 拖框状态：true 时 mouseDragged 更新 dragTo*=，松手后换算成半径提交。 */
    private boolean dragging;
    private int dragFromWorldX;
    private int dragFromWorldZ;
    private int dragToWorldX;
    private int dragToWorldZ;

    public KingdomCoreScreen(KingdomCoreMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = PANEL_W;
        this.imageHeight = PANEL_H;
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelY = 10000;
    }

    protected void init() {
        super.init();
        // 服务端可以让界面直接停在某一页（调试 / 快捷入口）
        this.activeTab = com.dsh.awr.client.ClientRoster.tab(menu.corePos());
        int bx = leftPos + 236;
        int by = topPos + MAP_Y + 70;
        this.radiusBox = new EditBox(this.font, bx, by, 44, 12, Component.translatable("gui.awr.core.radius")) {
            @Override
            public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
                if (keyCode == 257 || keyCode == 335) { // Enter / 小键盘 Enter
                    applyTypedRadius();
                    return true;
                }
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        };
        this.radiusBox.setMaxLength(1);
        this.radiusBox.setFilter(text -> text.isEmpty() || text.matches("[1-8]"));
        this.radiusBox.setValue(String.valueOf(Math.max(1, menu.radius())));
        this.addRenderableWidget(this.radiusBox);
        supplies=new SupplyPanel(menu,font,leftPos,topPos);
        legion=new LegionPanel(menu,font,leftPos,topPos);addRenderableWidget(legion.name);
        kits=new KitPanel(menu,font,leftPos,topPos);addRenderableWidget(kits.name);
    }

    /** 把输入框里的数字提交给服务端（1..8 区块）。 */
    private void applyTypedRadius() {
        if (radiusBox == null) {
            return;
        }
        int want;
        try {
            want = Integer.parseInt(radiusBox.getValue().trim());
        } catch (NumberFormatException e) {
            want = menu.radius();
        }
        want = Mth.clamp(want, 1, 8);
        radiusBox.setValue(String.valueOf(want));
        setRadius(want);
    }

    private void setRadius(int chunks) {
        sendButton(KingdomCoreMenu.BUTTON_SET_RADIUS_BASE + Mth.clamp(chunks, 1, 8));
    }

    // ------------------------------------------------------------------ 采样

    private int step() {
        return 1 << effectiveZoom(); // 1 / 2 / 4 方块每像素
    }

    /**
     * 领地半径一大，正方形就比视野还大（半径 3 = 7 区块 = 112 格，而 1x 视野只有 85 格），
     * 这时边界线会整条跑出画面、看起来像"没有领地"。所以实际缩放至少要让正方形装得下。
     */
    private int effectiveZoom() {
        return userZoom<0 ? fitZoom() : userZoom;
    }

    private int fitZoom() {
        int radius = Math.max(0, menu.radius());
        int neededBlocks = (radius * 2 + 1) * 16;      // 领地的边长（方块）
        int viewCells = Math.min(MAP_W, MAP_H) / CELL; // 1x 下的可见格数
        int step = (int) Math.ceil(neededBlocks / (double) viewCells);
        if (step <= 1) {
            return 0;
        }
        if (step <= 2) {
            return 1;
        }
        return step <= 4 ? 2 : 3;
    }

    /**
     * 领地是「按区块」划定的正方形，中心是核心所在的那个区块的中心。
     * 地图必须以这个正方形为中心，才看得出「正方形把核心框在中间」——
     * 如果以核心方块坐标为中心，核心贴着区块边时方块就会明显偏心。
     */
    private int claimCenterX() {
        BlockPos core = menu.corePos();
        return ((core.getX() >> 4) << 4) + 8;
    }

    private int claimCenterZ() {
        BlockPos core = menu.corePos();
        return ((core.getZ() >> 4) << 4) + 8;
    }

    private void sample(boolean force) {
        Level level = this.minecraft == null ? null : this.minecraft.level;
        if (level == null) {
            return;
        }
        BlockPos core = menu.corePos();
        if(lastRadius!=menu.radius()){
            lastRadius=menu.radius();
            userZoom=-1;panX=panZ=0;force=true;
        }
        int cols = MAP_W / CELL;
        int rows = MAP_H / CELL;
        int step = step();
        int centerX = menu.claimed() ? claimCenterX() : core.getX();
        int centerZ = menu.claimed() ? claimCenterZ() : core.getZ();
        int originX = centerX + (int)Math.round(panX) - (cols / 2) * step;
        int originZ = centerZ + (int)Math.round(panZ) - (rows / 2) * step;
        force |= originX!=viewOriginX || originZ!=viewOriginZ;
        viewOriginX=originX;
        viewOriginZ=originZ;
        journey=surface.update(minecraft,originX,originZ,cols*step,rows*step);
        if(journey)return;
        long now = level.getGameTime();
        boolean stale = now - lastSample > 40L;
        if (!force && !stale && core.equals(sampledCore) && colors[0] != 0) {
            return;
        }
        String worldKey = TileCache.worldKey();
        String dimKey = TileCache.dimensionKey(level.dimension().location());
        if (!worldKey.equals(tileWorldKey) || !dimKey.equals(tileDimKey)) {
            tileWorldKey = worldKey;
            tileDimKey = dimKey;
            tiles.useWorld(worldKey, dimKey);
        }

        int[] heights = new int[cols * rows];
        int[] base = new int[cols * rows];
        int[] floorY = new int[cols * rows];
        boolean[] water = new boolean[cols * rows];
        int[] relief = new int[cols * rows];
        int[] deep = new int[cols * rows];
        if (subColors == null || subColors.length != cols * rows * 4) {
            subColors = new int[cols * rows * 4];
        }
        boolean wantSub = step == 1;

        int per = Math.min(step, 4);
        int[] offX = new int[per];
        int[] offZ = new int[per];
        for (int i = 0; i < per; i++) {
            offX[i] = step == 1 ? 0 : (i * step) / per;
            offZ[i] = step == 1 ? 0 : (i * step) / per;
        }

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int idx = row * cols + col;
                int x = originX + col * step;
                int z = originZ + row * step;

                if (!level.hasChunkAt(new BlockPos(x, core.getY(), z))) {
                    int cached = tiles.getBlock(x, z);
                    if (cached == 0) {
                        base[idx] = 0x2A2A2A;
                    } else {
                        base[idx] = cached & 0xFFFFFF;
                    }
                    continue;
                }

                int sumR = 0;
                int sumG = 0;
                int sumB = 0;
                int n = 0;
                int top = Integer.MIN_VALUE;
                int bottom = Integer.MAX_VALUE;
                boolean anyWater = false;
                BlockState lastState = null;
                for (int ox : offX) {
                    for (int oz : offZ) {
                        int bx = x + ox;
                        int bz = z + oz;
                        int y;
                        try {
                            y = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
                        } catch (Exception ex) {
                            continue;
                        }
                        top = Math.max(top, y);
                        try {
                            bottom = Math.min(bottom, level.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz));
                        } catch (Exception ex) {
                            bottom = Math.min(bottom, y);
                        }
                        BlockPos pos = new BlockPos(bx, y - 1, bz);
                        int rgb;
                        try {
                            BlockState state = level.getBlockState(pos);
                            for (int skip = 0; skip < 3; skip++) {
                                if (state.getFluidState().is(FluidTags.WATER)
                                        || !state.canBeReplaced()
                                        || skip == 2) {
                                    break;
                                }
                                pos = pos.below();
                                state = level.getBlockState(pos);
                            }
                            lastState = state;
                            if (state.getFluidState().is(FluidTags.WATER)) {
                                anyWater = true;
                                rgb = waterColor(state, pos, level);
                            } else {
                                rgb = surfaceColor(level, pos, state);
                            }
                        } catch (Exception ex) {
                            rgb = 0x3B3B3B;
                        }
                        sumR += (rgb >> 16) & 0xFF;
                        sumG += (rgb >> 8) & 0xFF;
                        sumB += rgb & 0xFF;
                        n++;
                    }
                }
                if (n == 0) {
                    heights[idx] = core.getY();
                    base[idx] = 0x2A2A2A;
                    continue;
                }
                heights[idx] = top;
                water[idx] = anyWater;
                floorY[idx] = bottom;
                base[idx] = (Mth.clamp(sumR / n, 0, 255) << 16)
                        | (Mth.clamp(sumG / n, 0, 255) << 8)
                        | Mth.clamp(sumB / n, 0, 255);

                if (wantSub && lastState != null && !anyWater) {
                    // 贴图本身是灰度的（草、树叶都靠外面乘群系色），所以子像素要乘一个
                    // "染色比例" = 已染色的格子平均色 / 贴图原始平均色，否则整片地图发灰。
                    int[] sprite = spritePixels(lastState);
                    if (sprite == null) {
                        for (int q = 0; q < 4; q++) {
                            subColors[idx * 4 + q] = base[idx];
                        }
                    } else {
                        int raw = averageAll(sprite);
                        int rr = (raw >> 16) & 0xFF;
                        int rg = (raw >> 8) & 0xFF;
                        int rb = raw & 0xFF;
                        int tr = (base[idx] >> 16) & 0xFF;
                        int tg = (base[idx] >> 8) & 0xFF;
                        int tb = base[idx] & 0xFF;
                        for (int q = 0; q < 4; q++) {
                            int quad = quadrantColor(sprite, q);
                            int qr = (quad >> 16) & 0xFF;
                            int qg = (quad >> 8) & 0xFF;
                            int qb = quad & 0xFF;
                            qr = rr == 0 ? tr : Mth.clamp(qr * tr / rr, 0, 255);
                            qg = rg == 0 ? tg : Mth.clamp(qg * tg / rg, 0, 255);
                            qb = rb == 0 ? tb : Mth.clamp(qb * tb / rb, 0, 255);
                            subColors[idx * 4 + q] = (qr << 16) | (qg << 8) | qb;
                        }
                    }
                }
            }
        }

        float[] smoothH = new float[heights.length];
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                float sum = 0;
                int n = 0;
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        int nc = col + dx;
                        int nr = row + dz;
                        if (nc < 0 || nr < 0 || nc >= cols || nr >= rows) {
                            continue;
                        }
                        sum += heights[nr * cols + nc];
                        n++;
                    }
                }
                smoothH[row * cols + col] = n == 0 ? heights[row * cols + col] : sum / n;
            }
        }
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int idx = row * cols + col;
                float hHere = smoothH[idx];
                float hWestF = col > 0 ? smoothH[idx - 1] : smoothH[idx];
                float hNorthF = row > 0 ? smoothH[idx - cols] : smoothH[idx];
                float slope = (hHere - hWestF) + (hHere - hNorthF);
                float r = Math.abs(slope) < 0.35F ? 1.0F : Mth.clamp(1.0F + slope * 0.30F, 0.55F, 1.55F);
                relief[idx] = (int) (r * 1000F);
                if (water[idx]) {
                    int depth = Mth.clamp(heights[idx] - floorY[idx], 0, 24);
                    deep[idx] = (int) (Mth.clamp(1.0F - depth * 0.032F, 0.45F, 1.0F) * 1000F);
                } else {
                    deep[idx] = 1000;
                }
            }
        }

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int idx = row * cols + col;
                float factor = relief[idx] / 1000F * (deep[idx] / 1000F) * 1.06F;
                if (base[idx] == 0x2A2A2A) {
                    colors[idx] = 0xFF2C514F;
                    continue;
                }
                colors[idx] = saturate(shade(base[idx], factor), 1.18F);
                if (wantSub) {
                    for (int q = 0; q < 4; q++) {
                        subColors[idx * 4 + q] = saturate(shade(subColors[idx * 4 + q], factor), 1.18F);
                    }
                }
            }
        }

        if (step > 1) {
            int[] blurred = new int[colors.length];
            for (int row = 0; row < rows; row++) {
                for (int col = 0; col < cols; col++) {
                    int idx = row * cols + col;
                    if (water[idx]) {
                        blurred[idx] = colors[idx];
                        continue;
                    }
                    int sr = 0;
                    int sg = 0;
                    int sb = 0;
                    int weight = 0;
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int nc = col + dx;
                            int nr = row + dz;
                            if (nc < 0 || nr < 0 || nc >= cols || nr >= rows) {
                                continue;
                            }
                            int nIdx = nr * cols + nc;
                            if (water[nIdx]) {
                                continue;
                            }
                            int w = (dx == 0 ? 2 : 1) * (dz == 0 ? 2 : 1);
                            int c = colors[nIdx];
                            sr += ((c >> 16) & 0xFF) * w;
                            sg += ((c >> 8) & 0xFF) * w;
                            sb += (c & 0xFF) * w;
                            weight += w;
                        }
                    }
                    blurred[idx] = weight == 0 ? colors[idx]
                            : 0xFF000000 | ((sr / weight) << 16) | ((sg / weight) << 8) | (sb / weight);
                }
            }
            System.arraycopy(blurred, 0, colors, 0, colors.length);
        }

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int idx = row * cols + col;
                int x = originX + col * step;
                int z = originZ + row * step;
                if (!level.hasChunkAt(new BlockPos(x, core.getY(), z))) {
                    continue;
                }
                tiles.setBlock(x, z, colors[idx] & 0xFFFFFF);
            }
        }
        if (lastFlush == Long.MIN_VALUE || now - lastFlush > 40L) {
            tiles.flush();
            lastFlush = now;
        }
        sampledCore = core;
        lastSample = now;
    }

    private static int[] spritePixels(BlockState state) {
        return STATE_SPRITE.computeIfAbsent(state, st -> {
            try {
                Minecraft mc = Minecraft.getInstance();
                var model = mc.getModelManager().getBlockModelShaper().getBlockModel(st);
                if (model == null || model.isCustomRenderer()) {
                    return null;
                }
                var quads = model.getQuads(st, Direction.UP, RandomSource.create(42L));
                if (quads.isEmpty()) {
                    quads = model.getQuads(st, null, RandomSource.create(42L));
                }
                if (quads.isEmpty()) {
                    return null;
                }
                TextureAtlasSprite sprite = quads.get(0).getSprite();
                int[] px = new int[256];
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        px[y * 16 + x] = sprite.getPixelRGBA(0, x, y);
                    }
                }
                return px;
            } catch (Throwable t) {
                return null;
            }
        });
    }

    /** 整张贴图的平均色（用来算染色比例）。 */
    private static int averageAll(int[] px) {
        long r = 0;
        long g = 0;
        long b = 0;
        int n = 0;
        for (int i = 0; i < px.length; i++) {
            int argb = px[i];
            if (((argb >>> 24) & 0xFF) < 40) {
                continue;
            }
            r += argb & 0xFF;
            g += (argb >>> 8) & 0xFF;
            b += (argb >>> 16) & 0xFF;
            n++;
        }
        if (n == 0) {
            return 0x3B3B3B;
        }
        return ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
    }

    private static int quadrantColor(int[] px, int q) {
        int ox = (q & 1) * 8;
        int oy = (q >> 1) * 8;
        long r = 0;
        long g = 0;
        long b = 0;
        int n = 0;
        for (int y = oy; y < oy + 8; y++) {
            for (int x = ox; x < ox + 8; x++) {
                int argb = px[y * 16 + x];
                if (((argb >>> 24) & 0xFF) < 40) {
                    continue;
                }
                r += argb & 0xFF;
                g += (argb >>> 8) & 0xFF;
                b += (argb >>> 16) & 0xFF;
                n++;
            }
        }
        if (n == 0) {
            return 0x3B3B3B;
        }
        return ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
    }

    /** 每方块状态的平均色缓存（方块状态数量有限，第一次算完就一直用）。 */
    private static final java.util.Map<BlockState, Integer> STATE_COLOR = new java.util.HashMap<>();

    /**
     * 地表方块颜色：拿方块模型顶面的贴图做平均色，再乘生物群系染色。
     *
     * <p>这是"旅行地图"的做法 —— 直接读贴图比 {@link MapColor} 那 4 档色阶真实得多，
     * 石头/沙/泥土/木板各自的纹理质感都能在地图上区分出来。取不到贴图时退回 MapColor。</p>
     */
    private int surfaceColor(Level level, BlockPos pos, BlockState state) {
        int rgb = STATE_COLOR.computeIfAbsent(state, st -> {
            Integer c = textureAverage(st);
            if (c != null) {
                return c;
            }
            MapColor mc = st.getMapColor(level, pos);
            return mc == null ? 0x3B3B3B : mc.col;
        });
        try {
            if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.FERN) || state.is(Blocks.SHORT_GRASS)) {
                rgb = multiply(rgb, level.getBiome(pos).value().getGrassColor(pos.getX(), pos.getZ()));
            } else if (state.is(Blocks.OAK_LEAVES) || state.is(Blocks.BIRCH_LEAVES)
                    || state.is(Blocks.SPRUCE_LEAVES) || state.is(Blocks.JUNGLE_LEAVES)
                    || state.is(Blocks.ACACIA_LEAVES) || state.is(Blocks.DARK_OAK_LEAVES)
                    || state.is(Blocks.MANGROVE_LEAVES)) {
                rgb = shade(multiply(rgb, level.getBiome(pos).value().getFoliageColor()), 0.82F);
            }
        } catch (Exception ignored) {
            // 群系取不到就保留原色
        }
        return rgb;
    }

    /** 取方块模型「顶面」贴图的 16x16 平均色；拿不到返回 null。 */
    private static Integer textureAverage(BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getModelManager() == null) {
            return null;
        }
        try {
            var model = mc.getModelManager().getBlockModelShaper().getBlockModel(state);
            if (model == null || model.isCustomRenderer()) {
                return null;
            }
            var quads = model.getQuads(state, Direction.UP, RandomSource.create(42L));
            if (quads.isEmpty()) {
                quads = model.getQuads(state, null, RandomSource.create(42L));
            }
            if (quads.isEmpty()) {
                return null;
            }
            TextureAtlasSprite sprite = quads.get(0).getSprite();
            long r = 0;
            long g = 0;
            long b = 0;
            int n = 0;
            int w = sprite.contents().width();
            int h = sprite.contents().height();
            int samples = Math.min(w, 16);
            for (int py = 0; py < samples; py++) {
                for (int px = 0; px < samples; px++) {
                    int argb = sprite.getPixelRGBA(0, px, py);
                    int a = (argb >>> 24) & 0xFF;
                    if (a < 40) {
                        continue;
                    }
                    // 贴图是 ABGR：低字节是 R
                    r += argb & 0xFF;
                    g += (argb >>> 8) & 0xFF;
                    b += (argb >>> 16) & 0xFF;
                    n++;
                }
            }
            if (n == 0) {
                return null;
            }
            return ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 贴图色 × 生物群系染色（按 50% 混合，避免草地一片荧光绿）。 */
    private static int multiply(int rgb, int tint) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int tr = (tint >> 16) & 0xFF;
        int tg = (tint >> 8) & 0xFF;
        int tb = tint & 0xFF;
        // 贴图本身是灰绿底，乘染色后过饱和；这里用 60% 乘 + 40% 原色的折中
        int nr = (r * tr / 255 * 3 + r * 2) / 5;
        int ng = (g * tg / 255 * 3 + g * 2) / 5;
        int nb = (b * tb / 255 * 3 + b * 2) / 5;
        return (Mth.clamp(nr, 0, 255) << 16) | (Mth.clamp(ng, 0, 255) << 8) | Mth.clamp(nb, 0, 255);
    }

    /** 水体颜色：沼泽/红树林偏绿，其余按水色 —— 与地图看起来更像"河"而不是"蓝块"。 */
    private static int waterColor(BlockState state, BlockPos pos, Level level) {
        int rgb = MapColor.WATER.col;
        try {
            int biomeTint = level.getBiome(pos).value().getWaterColor();
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;
            int tr = (biomeTint >> 16) & 0xFF;
            int tg = (biomeTint >> 8) & 0xFF;
            int tb = biomeTint & 0xFF;
            // 水色只借 35% 生物群系色，避免整片变成荧光绿
            rgb = (((r * 65 + tr * 35) / 100) << 16)
                    | (((g * 65 + tg * 35) / 100) << 8)
                    | ((b * 65 + tb * 35) / 100);
        } catch (Exception ignored) {
            // 忽略
        }
        return rgb;
    }

    /** 提一点饱和度（柔化会把颜色拉灰，这里补回来）。 */
    private static int saturate(int rgb, float amount) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int gray = (r * 30 + g * 59 + b * 11) / 100;
        r = Mth.clamp((int) (gray + (r - gray) * amount), 0, 255);
        g = Mth.clamp((int) (gray + (g - gray) * amount), 0, 255);
        b = Mth.clamp((int) (gray + (b - gray) * amount), 0, 255);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int shade(int rgb, float factor) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        r = Mth.clamp((int) (r * factor), 0, 255);
        g = Mth.clamp((int) (g * factor), 0, 255);
        b = Mth.clamp((int) (b * factor), 0, 255);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.radiusBox != null) {
            this.radiusBox.setVisible(activeTab == 0);
            kits.name.setVisible(activeTab==4);
            legion.name.setVisible(activeTab==5);
        }
        if (!userPickedTab) {
            // 服务端建议的页签可能比界面开得晚（名单包是异步的），这里每帧跟一次
            int want = com.dsh.awr.client.ClientRoster.tab(menu.corePos());
            if (want != activeTab) {
                activeTab = want;
                rosterScroll = 0;
            }
        }
        sample(false);
        // 输入框跟随真实半径（有人在里面打字时不打断他）
        if (this.radiusBox != null && !this.radiusBox.isFocused()) {
            String want = String.valueOf(Math.max(1, menu.radius()));
            if (!this.radiusBox.getValue().equals(want)) {
                this.radiusBox.setValue(want);
            }
        }
        
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        int gold=0xFFD6AA61, cream=0xFFFFE8AD;
        graphics.fill(x-2,y-2,x+322,y+202,0xEE100F10);
        graphics.fill(x,y,x+320,y+200,gold);
        graphics.fillGradient(x+1,y+1,x+319,y+199,0xFF203E3C,0xFF102121);
        graphics.fillGradient(x+3,y+3,x+317,y+22,0xFF893E3A,0xFF55252D);
        graphics.fill(x+3,y+22,x+317,y+23,gold);
        for(int dx:new int[]{2,314}) for(int dy:new int[]{2,194})
            graphics.fill(x+dx,y+dy,x+dx+4,y+dy+4,cream);
        graphics.fill(x+11,y+12,x+24,y+16,gold);
        for(int i=0;i<3;i++)graphics.fill(x+11+5*i,y+(i==1?7:9),x+14+5*i,y+13,cream);
        graphics.fill(x+11,y+17,x+24,y+18,cream);
        graphics.drawString(font,title,x+31,y+8,cream,true);
        String loc="X "+menu.corePos().getX()+"   Z "+menu.corePos().getZ();
        graphics.drawString(font,loc,x+308-font.width(loc),y+8,cream,false);
        if(activeTab==6){drawTabs(graphics);supplies.draw(graphics,mouseX,mouseY);return;}
        if(activeTab==5){drawTabs(graphics);legion.draw(graphics,mouseX-leftPos,mouseY-topPos);return;}
        if(activeTab==4){drawTabs(graphics);kits.draw(graphics,mouseX,mouseY);return;}
        graphics.fill(x+56,y+26,x+230,y+160,gold);
        graphics.fill(x+56,y+162,x+229,y+193,0xFF112324);
        graphics.fill(x+56,y+162,x+229,y+163,0xFF906D43);
        graphics.drawString(font,Component.translatable("gui.awr.realm.count",awrWorkers().size(),
             com.dsh.awr.client.ClientRoster.sites(menu.corePos()).size()),x+61,y+168,cream,false);
        graphics.drawString(font,activeTab==2?Component.literal("左键绑定配装 · 右键查看臣民"):Component.translatable("gui.awr.realm.tip"+activeTab),x+61,y+181,0xFFAED3C4,false);
        
        hoveredSite=null;
        if(activeTab!=2 && pendingSite==null && !dragging && !panning){
            if(inBox(mouseX,mouseY,x+MAP_X,y+MAP_Y,MAP_W,MAP_H)){
                hoveredSite=nearestSite(mouseX,mouseY);
                String point="X "+worldXAt(mouseX)+"  Z "+worldZAt(mouseY);
                graphics.fill(x+57,y+164,x+228,y+179,0xFF112324);
                graphics.drawString(font,point,x+61,y+168,cream,false);
            }else if(activeTab!=0 && inBox(mouseX,mouseY,x+234,y+30,80,150)){
                int i=(mouseY-y-30)/15;
                var list=ClientRoster.sites(menu.corePos());
                if(i<list.size())hoveredSite=list.get(i);
            }
        }
        drawTabs(graphics);
        if (activeTab == 2) {
            drawNpcRoster(graphics, mouseX, mouseY);
            if(kits.binding())kits.bindDraw(graphics);else drawHireButton(graphics, mouseX, mouseY);
        } else {
            drawMap(graphics);
            if (activeTab == 0) {
                drawSidebar(graphics);
            } else {
                int row=y+30;
                for(var mark:com.dsh.awr.client.ClientRoster.sites(menu.corePos())){
                    if(row>y+172)break;
                    if(mark.equals(hoveredSite))graphics.fill(x+234,row-2,x+315,row+11,0xFF39615A);
                    graphics.fill(x+235,row+1,x+241,row+7,worksiteColor(mark.kind()));graphics.drawString(font,font.plainSubstrByWidth(Component.translatable("block.awr."+mark.kind().replace("AWR_","").toLowerCase(java.util.Locale.ROOT)).getString(),68),x+244,row,cream,false);
                    row+=15;
                }
            }
        }
        if (this.pendingSite != null) {
            drawAssignOverlay(graphics, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ 招募 / 指派

    private int hireRole;
    private void drawHireButton(GuiGraphics g, int mouseX, int mouseY) {
        int x=leftPos+235,y=topPos;
        for(int i=0;i<Recruitment.ROLES.size();i++){
            int v=y+28+i*13;
            g.fill(x,v,x+78,v+12,hireRole==i?0xFF853D36:0xFF2C514F);
            g.drawString(font,Recruitment.ROLES.get(i),x+5,v+3,0xFFFFE8AD,false);
            if(i==hireRole)g.drawString(font,"◆",x+62,v+3,0xFFE8BF74,false);
        }
        var inv=minecraft.player.getInventory();
        var gear=Recruitment.equipment(inv,hireRole);
        var costs=new ItemStack[8];
        costs[0]=new ItemStack(Items.GOLD_INGOT,Recruitment.gold(hireRole));
        costs[1]=!gear.isEmpty()?gear.copyWithCount(1):new ItemStack(hireRole==0||hireRole==3?Items.IRON_PICKAXE:hireRole==1?Items.IRON_SWORD:com.dsh.awr.AwrMod.PACKS.getFirst().get());
        for(int i=0;i<6;i++)costs[i+2]=new ItemStack(Recruitment.FOOD.get(i));
        g.drawString(font,"招募消耗",x+1,y+80,0xFFE8BF74,false);
        ItemStack hovered=ItemStack.EMPTY;
        boolean ready=true;
        for(int i=0;i<8;i++){
            int u=x+1+i%4*19,v=y+93+i/4*19;
            boolean ok=i==1?!gear.isEmpty():inv.countItem(costs[i].getItem())>=costs[i].getCount();
            ready&=ok;
            g.fill(u-1,v-1,u+17,v+17,ok?0xFF385751:0xFF702F30);
            g.renderItem(costs[i],u,v);g.renderItemDecorations(font,costs[i],u,v);
            if(inBox(mouseX,mouseY,u,v,17,17))hovered=costs[i];
        }
        String hint=hireRole==2?(gear.isEmpty()?"需要空背包":((com.dsh.awr.item.Backpack)gear.getItem()).size+" 格 · 空背包"):"六种食物各一";
        g.drawString(font,hint,x+1,y+135,0xFFB6DACA,false);
        g.drawString(font,hireRole==2?"优先手持背包":"装备随入伍交付",x+1,y+148,0xFFB6DACA,false);
        boolean hot=inBox(mouseX,mouseY,x+1,y+166,HIRE_W,HIRE_H);
        g.fill(x+1,y+166,x+1+HIRE_W,y+166+HIRE_H,hot?0xFF853D36:0xFF2C514F);
        g.drawString(font,ready?"确认招募":"材料不足",x+14,y+169,ready?0xFFFFE8AD:0xFFF9A395,false);
        if(!hovered.isEmpty())g.renderTooltip(font,hovered,mouseX,mouseY);
    }

    private void drawAssignOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
        java.util.List<com.dsh.awr.client.ClientRoster.Npc> workers = awrWorkers();
        int rows = Mth.clamp(workers.size(),1,9);
        assignScroll=Mth.clamp(assignScroll,0,Math.max(0,workers.size()-9));
        int w = 168;
        int h = 18 + rows * 12;
        int x = leftPos + MAP_X + (MAP_W - w) / 2;
        int y = topPos + MAP_Y + (MAP_H - h) / 2;
        graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        graphics.fill(x, y, x + w, y + h, 0xF214181C);
        graphics.drawString(this.font,
                Component.literal("选择工人   主手需要"+neededTool()),
                x + 6, y + 4, 0xFFE8C56A, false);
        if (workers.isEmpty()) {
            graphics.drawString(this.font,
                    net.minecraft.network.chat.Component.literal("没有持对应工具的工人"),
                    x + 6, y + 20, 0x8A8F94, false);
        }
        for (int i = 0; i < Math.min(workers.size(),9); i++) {
            com.dsh.awr.client.ClientRoster.Npc npc = workers.get(i+assignScroll);
            int ry = y + 18 + i * 12;
            boolean hover = mouseX >= x + 2 && mouseX <= x + w - 2 && mouseY >= ry && mouseY < ry + 12;
            if (hover) {
                graphics.fill(x + 2, ry, x + w - 2, ry + 11, 0xFF2F4A66);
            }
            boolean busy = npc.kind().contains("busy");
            graphics.drawString(this.font, trim(npc.name(), 10), x + 6, ry + 2,
                    hover ? 0xFFFFFF : 0xD0D0D0, false);
            graphics.drawString(this.font,
                    net.minecraft.network.chat.Component.translatable(busy
                            ? "gui.awr.core.worker_busy" : "gui.awr.core.worker_idle"),
                    x + 108, ry + 2, busy ? 0xC08A4A : 0x7BB86A, false);
        }
    }

    private String neededTool(){
        if(pendingSite!=null)for(var site:ClientRoster.sites(menu.corePos()))if(pendingSite.equals(site.pos()))return site.tool();
        return "-";
    }
    private int assignScroll;
    private int assignRowAt(double mouseX, double mouseY) {
        java.util.List<com.dsh.awr.client.ClientRoster.Npc> workers = awrWorkers();
        if (workers.isEmpty()) {
            return -1;
        }
        int w = 168;
        int h = 18 + Math.min(9,workers.size()) * 12;
        int x = leftPos + MAP_X + (MAP_W - w) / 2;
        int y = topPos + MAP_Y + (MAP_H - h) / 2;
        if (mouseX < x + 2 || mouseX > x + w - 2 || mouseY < y + 18) {
            return -1;
        }
        int row = (int) ((mouseY - (y + 18)) / 12);
        return row >= 0 && row<9 && row+assignScroll < workers.size() ? row+assignScroll : -1;
    }

    private java.util.List<com.dsh.awr.client.ClientRoster.Npc> awrWorkers() {
        java.util.List<com.dsh.awr.client.ClientRoster.Npc> out = new java.util.ArrayList<>();
        for (com.dsh.awr.client.ClientRoster.Npc npc : com.dsh.awr.client.ClientRoster.npcs(menu.corePos())) {
            if (npc.kind().startsWith("awr_worker")&&(pendingSite==null||neededTool().equals("-")||npc.kind().endsWith("_"+neededTool()))) {
                out.add(npc);
            }
        }
        return out;
    }

    /** 点地图上的 AWR 工作方块标记 → 进入「挑工人」状态。返回 true 表示这次点击被吃掉了。 */
    private ClientRoster.Site nearestSite(double mouseX,double mouseY){
        ClientRoster.Site nearest=null;
        double best=37;
        for(var site:com.dsh.awr.client.ClientRoster.sites(menu.corePos())){
            double dx=mouseX-screenX(site.pos().getX())-CELL/(2.0*step());
            double dz=mouseY-screenZ(site.pos().getZ())-CELL/(2.0*step());
            double d=dx*dx+dz*dz;
            if(d<best){best=d;nearest=site;}
        }
        return nearest;
    }

    private boolean tryPickSite(double mouseX,double mouseY){
        var hit=nearestSite(mouseX,mouseY);
        if(hit==null)return false;
        pendingSite=hit.pos();
        return true;
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {}

    private void drawTabs(GuiGraphics graphics) {
        for (int i = 0; i < TABS.length; i++) {
            int tx = leftPos + TAB_X;
            int ty = topPos + TAB_Y + i * (TAB_H + TAB_GAP);
            boolean active = i == activeTab;
            graphics.fill(tx, ty, tx + TAB_W, ty + TAB_H, active ? 0xFF853D36 : 0xFF2C514F);
            graphics.fill(tx, ty, tx + TAB_W, ty + 1, 0xFFC19A60);
            graphics.drawString(this.font, Component.translatable(TABS[i]), tx + (TAB_W-font.width(Component.translatable(TABS[i])))/2, ty + 4,
                    active ? 0xFFF6D2 : 0xBED8C8, false);
        }
    }

    private void drawMap(GuiGraphics graphics) {
        int x = leftPos + MAP_X;
        int y = topPos + MAP_Y;
        graphics.fill(x - 1, y - 1, x + MAP_W + 1, y + MAP_H + 1, 0xFF000000);
        graphics.enableScissor(x,y,x+MAP_W,y+MAP_H);
        graphics.fill(x,y,x+MAP_W,y+MAP_H,0xFF18272A);
        if(journey){
            surface.draw(graphics,x,y,viewOriginX,viewOriginZ,CELL/(float)step());
        } else {
        int cols = MAP_W / CELL;
        int rows = MAP_H / CELL;
        boolean sub = step() == 1 && subColors != null;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int idx = row * cols + col;
                int argb = colors[idx];
                if (argb == 0) {
                    argb = 0xFF202020;
                }
                int px = x + col * CELL;
                int py = y + row * CELL;
                if (sub) {
                    // 1x：一个方块铺 2x2 像素，每像素取贴图对应象限的平均色 —— 能看见草叶纹理
                    for (int q = 0; q < 4; q++) {
                        int c = subColors[idx * 4 + q];
                        if (c == 0) {
                            c = argb;
                        }
                        int qx = px + (q & 1);
                        int qy = py + (q >> 1);
                        graphics.fill(qx, qy, qx + 1, qy + 1, c);
                    }
                } else {
                    graphics.fill(px, py, px + CELL, py + CELL, argb);
                }
            }
        }
        }
        if(activeTab==1){
            int pitch=16*CELL/step();
            for(int gx=screenX(viewOriginX & ~15);gx<x+MAP_W;gx+=pitch)
                graphics.fill(gx,y,gx+1,y+MAP_H,0x4CF6E3B5);
            for(int gz=screenZ(viewOriginZ & ~15);gz<y+MAP_H;gz+=pitch)
                graphics.fill(x,gz,x+MAP_W,gz+1,0x4CF6E3B5);
        }
        drawClaimBorder(graphics, x, y);
        drawWorksiteMarks(graphics);
        if (this.dragging) {
            drawDragPreview(graphics, x, y);
        }
        drawCoreMarker(graphics, x, y);
        if(hoveredSite!=null){
            int sx=screenX(hoveredSite.pos().getX()),sy=screenZ(hoveredSite.pos().getZ());
            if(sx>=x && sx<x+MAP_W && sy>=y && sy<y+MAP_H){
                String name=Component.translatable("block.awr."+hoveredSite.kind().replace("AWR_","").toLowerCase(java.util.Locale.ROOT)).getString();
                int w=font.width(name);
                int tx=Mth.clamp(sx-w/2,x+4,x+MAP_W-w-4),ty=sy<y+25?sy+9:sy-18;
                graphics.fill(tx-3,ty-2,tx+w+3,ty+11,0xF1182629);
                graphics.drawString(font,name,tx,ty,0xFFFFE5A7,false);
                graphics.renderOutline(sx-3,sy-3,8,8,0xFFFFDF85);
            }
        }
        graphics.disableScissor();
        graphics.fill(x+3,y+3,x+16,y+16,0xCD101F26);
        graphics.drawCenteredString(font,"N",x+9,y+5,0xFFFFE8AB);
        int bar=x+MAP_W-42, by=y+MAP_H-6;
        graphics.fill(bar-3,by-12,bar+39,by+4,0xC5101F26);
        graphics.fill(bar,by,bar+33,by+1,0xFFFFEBC2);
        graphics.fill(bar,by-2,bar+1,by+1,0xFFFFEBC2);
        graphics.fill(bar+32,by-2,bar+33,by+1,0xFFFFEBC2);
        graphics.drawCenteredString(font,(16*step())+" m",bar+16,by-10,0xFFFFF3D0);
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos+29,topPos+111,0);
        graphics.pose().scale(.72f,.72f,1);
        graphics.drawCenteredString(font,journey?"JourneyMap":"AWR",0,0,0xFFE7BE7F);
        graphics.pose().popPose();
        button(graphics,leftPos+6,topPos+126,46,14,Component.translatable("gui.awr.realm.home").getString());
    }

    /** 把世界 X 换算成地图像素 X（与采样用同一套 origin/step）。 */
    private int screenX(int worldX) {
        return leftPos + MAP_X + (int) Math.floor((worldX - viewOriginX) * (double) CELL / step());
    }

    private int screenZ(int worldZ) {
        return topPos + MAP_Y + (int) Math.floor((worldZ - viewOriginZ) * (double) CELL / step());
    }

    /**
     * 领地边界：画一个闭合的正方形（半透明填充 + 2 像素亮边），而不是一堆贯穿全图的网格线。
     * 领地按区块划定，所以四条边必定落在区块边界上：X 从 (cx-r)<<4 到 ((cx+r+1)<<4)。
     */
    /** 把领地里的工作方块画成小方块标记；颜色按种类区分，同一位置的多个只画一次。 */
    private void drawWorksiteMarks(GuiGraphics graphics) {
        List<com.dsh.awr.client.ClientRoster.Site> sites =
                com.dsh.awr.client.ClientRoster.sites(menu.corePos());
        if (sites.isEmpty()) {
            return;
        }
        int x = leftPos + MAP_X;
        int y = topPos + MAP_Y;
        for (com.dsh.awr.client.ClientRoster.Site site : sites) {
            int sx = screenX(site.pos().getX());
            int sy = screenZ(site.pos().getZ());
            if (sx < x || sx > x + MAP_W - 3 || sy < y || sy > y + MAP_H - 3) {
                continue;
            }
            int color = worksiteColor(site.kind());
            graphics.fill(sx - 1, sy - 1, sx + 3, sy + 3, 0xFF101010);
            graphics.fill(sx, sy, sx + 2, sy + 2, color);
        }
    }

    private static int worksiteColor(String kind) {
        String k = kind == null ? "" : kind.toUpperCase(java.util.Locale.ROOT);
        if (k.startsWith("AWR_CROP")) {
            return 0xFFC8D24A;
        }
        if (k.startsWith("AWR_ANIMAL")) {
            return 0xFFE08A3C;
        }
        if(k.startsWith("AWR_TREE"))return 0xFF67CB79;
        if(k.startsWith("AWR_MINE"))return 0xFFB7ABDE;
        if (k.contains("FARMING")) {
            return 0xFFFFC94A;
        }
        if (k.contains("MINING")) {
            return 0xFF9AA6B2;
        }
        if (k.contains("FORESTRY")) {
            return 0xFF4FA84A;
        }
        if (k.contains("CRAFTING")) {
            return 0xFFD07A3A;
        }
        if (k.contains("RESEARCH")) {
            return 0xFF7C6BD8;
        }
        return 0xFF7FD0E0;
    }

    /** 「NPC 名单」页：每行名字 + 种类 + 距离 + 血量，点一下打开他的背包。 */
    private void drawNpcRoster(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = leftPos + MAP_X;
        int y = topPos + MAP_Y;
        graphics.fill(x - 1, y - 1, x + MAP_W + 1, y + MAP_H + 1, 0xFF000000);
        graphics.fill(x, y, x + MAP_W, y + MAP_H, 0xFF14181C);
        List<com.dsh.awr.client.ClientRoster.Npc> npcs =
                com.dsh.awr.client.ClientRoster.npcs(menu.corePos());
        if (npcs.isEmpty()) {
            graphics.drawString(this.font, Component.literal("没有持对应工具的工人"),
                    x + 6, y + 8, 0x9AA0A6, false);
            return;
        }
        int rows = Math.min(npcs.size(), ROSTER_ROWS);
        int scroll = Math.min(this.rosterScroll, Math.max(0, npcs.size() - ROSTER_ROWS));
        int hovered = rosterRowAt(mouseX, mouseY);
        for (int i = 0; i < rows; i++) {
            int index = scroll + i;
            if (index >= npcs.size()) {
                break;
            }
            com.dsh.awr.client.ClientRoster.Npc npc = npcs.get(index);
            int ry = y + 4 + i * ROSTER_ROW_H;
            boolean hot = hovered == index||kits.person.equals(npc.id());
            graphics.fill(x + 2, ry, x + MAP_W - 2, ry + ROSTER_ROW_H - 1,
                    hot ? 0xFF2F4A66 : 0xFF1C2126);
            String kind = shortKind(npc.kind());
            graphics.drawString(this.font, font.plainSubstrByWidth((menu.outfits.links.containsKey(npc.id())?"◆ ":"")+npc.name(),65), x + 5, ry + 2, 0xF0F0F0, false);
            graphics.drawString(this.font, kind, x + 72, ry + 2, 0x8FB4D8, false);
            String hpText = (int) npc.hp() + "/" + (int) npc.maxHp();
            graphics.drawString(this.font, hpText, x + 146 - this.font.width(hpText), ry + 2,
                    npc.hp() * 3 < npc.maxHp() ? 0xFFD06060 : 0xFF98D08A, false);
            int dist = (int) Math.sqrt(menu.corePos().distSqr(new BlockPos(npc.x(), npc.y(), npc.z())));
            graphics.drawString(this.font, dist + "格", x + 151, ry + 2, 0x9AA0A6, false);
        }
        graphics.drawString(this.font,
                Component.literal("臣民 "+npcs.size()+"   ◆ 已绑定配装"),
                x + 5, y + MAP_H - 11, 0x8A8F94, false);
    }

    private int rosterRowAt(double mouseX, double mouseY) {
        int x = leftPos + MAP_X;
        int y = topPos + MAP_Y;
        if (mouseX < x + 2 || mouseX > x + MAP_W - 2 || mouseY < y + 4 || mouseY > y + 4 + ROSTER_ROWS * ROSTER_ROW_H) {
            return -1;
        }
        int row = (int) ((mouseY - (y + 4)) / ROSTER_ROW_H);
        if (row < 0 || row >= ROSTER_ROWS) {
            return -1;
        }
        int index = Math.min(this.rosterScroll, Math.max(0,
                com.dsh.awr.client.ClientRoster.npcs(menu.corePos()).size() - ROSTER_ROWS)) + row;
        return index < com.dsh.awr.client.ClientRoster.npcs(menu.corePos()).size() ? index : -1;
    }

    private static String shortKind(String kind) {
        String k = kind == null ? "" : kind.toLowerCase(java.util.Locale.ROOT);
        if(k.equals("engineer"))return "工程技师";
        if(k.equals("combat_druid"))return "德鲁伊";
        if(k.equals("cavalry"))return "骑兵";
        if(k.equals("courier"))return "信使";
        if (k.contains("combat")) {
            return "战斗";
        }
        if (k.contains("mage")) {
            return "法师";
        }
        if (k.startsWith("awr_worker")) {
            return k.contains("busy") ? "在岗" : "空闲";
        }
        if (k.startsWith("awr_idler")) {
            return "忙/缺具";
        }
        if (k.contains("worker")) {
            return "工人";
        }
        return k.length() > 8 ? k.substring(0, 8) : k;
    }

    private String trim(String text, int max) {
        if (text == null) {
            return "-";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    private void drawClaimBorder(GuiGraphics graphics, int x, int y) {
        BlockPos core = menu.corePos();
        int radius = Math.max(0, menu.radius());
        int centerChunkX = core.getX() >> 4;
        int centerChunkZ = core.getZ() >> 4;

        int minBlockX = (centerChunkX - radius) << 4;
        int maxBlockX = (centerChunkX + radius + 1) << 4;
        int minBlockZ = (centerChunkZ - radius) << 4;
        int maxBlockZ = (centerChunkZ + radius + 1) << 4;

        int sx0 = screenX(minBlockX);
        int sx1 = screenX(maxBlockX);
        int sz0 = screenZ(minBlockZ);
        int sz1 = screenZ(maxBlockZ);

        // 裁剪到地图区域内
        int cx0 = Math.max(x, sx0);
        int cx1 = Math.min(x + MAP_W, sx1);
        int cz0 = Math.max(y, sz0);
        int cz1 = Math.min(y + MAP_H, sz1);
        if (cx0 >= cx1 || cz0 >= cz1) {
            return;
        }
        // 半透明填充：一眼看出「这块范围是我的」
        graphics.fill(x,y,x+MAP_W,cz0,0x48111820);
        graphics.fill(x,cz1,x+MAP_W,y+MAP_H,0x48111820);
        graphics.fill(x,cz0,cx0,cz1,0x48111820);
        graphics.fill(cx1,cz0,x+MAP_W,cz1,0x48111820);

        // 四条边各自独立裁剪，缺哪条边都不会让正方形看起来"开口"
        final int border = 0xEEFFD24A;
        drawHorizontal(graphics, x, y, sx0, sx1, sz0, border);
        drawHorizontal(graphics, x, y, sx0, sx1, sz1 - 1, border);
        drawVertical(graphics, x, y, sz0, sz1, sx0, border);
        drawVertical(graphics, x, y, sz0, sz1, sx1 - 1, border);
    }

    private void drawHorizontal(GuiGraphics graphics, int clipX, int clipY, int sx0, int sx1, int py, int argb) {
        int top = clipY;
        int bottom = clipY + MAP_H;
        if (py < top || py >= bottom) {
            return;
        }
        int a = Math.max(clipX, Math.min(sx0, sx1));
        int b = Math.min(clipX + MAP_W, Math.max(sx0, sx1));
        if (a < b) {
            graphics.fill(a, py, b, py + 2, argb);
        }
    }

    private void drawVertical(GuiGraphics graphics, int clipX, int clipY, int sz0, int sz1, int px, int argb) {
        int left = clipX;
        int right = clipX + MAP_W;
        if (px < left || px >= right) {
            return;
        }
        int a = Math.max(clipY, Math.min(sz0, sz1));
        int b = Math.min(clipY + MAP_H, Math.max(sz0, sz1));
        if (a < b) {
            graphics.fill(px, a, px + 2, b, argb);
        }
    }

    // ------------------------------------------------------------------ 拖框

    /** 屏幕坐标 → 世界方块坐标（与 screenX/screenZ 互为逆运算）。 */
    private int worldXAt(double mouseX) {
        int cell = (int) Math.floor((mouseX - (leftPos + MAP_X)) * step() / CELL);
        return viewOriginX + cell;
    }

    private int worldZAt(double mouseY) {
        int cell = (int) Math.floor((mouseY - (topPos + MAP_Y)) * step() / CELL);
        return viewOriginZ + cell;
    }

    /** 拖出来的半个边长换算成区块半径（向上取整，最少 1）。 */
    private int dragRadius() {
        int halfW = Math.abs(dragToWorldX - dragFromWorldX);
        int halfD = Math.abs(dragToWorldZ - dragFromWorldZ);
        int half = Math.max(halfW, halfD);
        return Mth.clamp((int) Math.ceil(half / 16.0), 1, 8);
    }

    /** 拖框时的青色预览正方形（与真正的领地同中心，实时跟着半径变）。 */
    private void drawDragPreview(GuiGraphics graphics, int x, int y) {
        BlockPos core = menu.corePos();
        int radius = dragRadius();
        int centerChunkX = core.getX() >> 4;
        int centerChunkZ = core.getZ() >> 4;
        int sx0 = screenX((centerChunkX - radius) << 4);
        int sx1 = screenX((centerChunkX + radius + 1) << 4);
        int sz0 = screenZ((centerChunkZ - radius) << 4);
        int sz1 = screenZ((centerChunkZ + radius + 1) << 4);
        if(sx0>=x+MAP_W || sx1<=x || sz0>=y+MAP_H || sz1<=y)return;
        graphics.fill(Math.max(x, sx0), Math.max(y, sz0), Math.min(x + MAP_W, sx1), Math.min(y + MAP_H, sz1), 0x3366DDFF);
        final int border = 0xFF66DDFF;
        drawHorizontal(graphics, x, y, sx0, sx1, sz0, border);
        drawHorizontal(graphics, x, y, sx0, sx1, sz1 - 1, border);
        drawVertical(graphics, x, y, sz0, sz1, sx0, border);
        drawVertical(graphics, x, y, sz0, sz1, sx1 - 1, border);
        String text = radius + " x " + radius;
        graphics.drawString(this.font, text, x + 3, y + 3, 0xFF66DDFF, false);
    }

    /** 核心标记画在它真实的位置上（可能在正方形里略微偏心，因为区块中心与方块位置不是一回事）。 */
    private void drawCoreMarker(GuiGraphics graphics, int x, int y) {
        BlockPos core = menu.corePos();
        int cx = screenX(core.getX()) + CELL / (2*step());
        int cy = screenZ(core.getZ()) + CELL / (2*step());
        if (cx < x || cx > x + MAP_W || cy < y || cy > y + MAP_H) {
            return;
        }
        graphics.fill(cx - 3, cy, cx + 4, cy + 1, 0xFFFF4040);
        graphics.fill(cx, cy - 3, cx + 1, cy + 4, 0xFFFF4040);
        graphics.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFD040);
    }

    private void drawSidebar(GuiGraphics graphics) {
        int x = leftPos + 236;
        int y = topPos + MAP_Y;
        graphics.drawString(this.font, Component.translatable("gui.awr.core.owner"), x, y, 0xE7BE7F, false);
        graphics.drawString(this.font, menu.claimed() ? ownerText() : "-", x, y + 10, 0xFFFFFF, false);

        graphics.drawString(this.font, Component.translatable("gui.awr.core.radius"), x, y + 28, 0xE7BE7F, false);
        graphics.drawString(this.font, menu.radius() + "  (" + menu.chunkCount() + " " + Component.translatable("gui.awr.core.unit").getString()+ ")",
                x, y + 38, 0xFFFFFF, false);

        button(graphics, x, y + 54, 32, 12, "-");
        button(graphics, x + 36, y + 54, 32, 12, "+");

        graphics.drawString(this.font, Component.translatable("gui.awr.core.zoom"), x, y + 90, 0xE7BE7F, false);
        button(graphics, x, y + 100, 32, 12, "-");
        button(graphics, x + 36, y + 100, 32, 12, "+");
        graphics.drawString(this.font, switch(step()){case 1->"200%";case 2->"100%";case 4->"50%";default->"25%";}, x, y + 116, 0xFFFFFF, false);
        graphics.drawString(this.font, Component.translatable("gui.awr.core.unit"), x + 48, y + 72, 0xE7BE7F, false);

        graphics.fill(x, y + 132, x + 8, y + 133, 0xFFFFFFFF);
        graphics.drawString(this.font, Component.translatable("gui.awr.core.legend.core"), x + 12, y + 129, 0xFFFFFF, false);
        graphics.fill(x, y + 144, x + 8, y + 145, 0xFFFFFF66);
        graphics.drawString(this.font, Component.translatable("gui.awr.core.legend.claim"), x + 12, y + 141, 0xFFFFFF, false);
    }

    private String ownerText() {
        Level level = this.minecraft == null ? null : this.minecraft.level;
        if (level == null) {
            return "-";
        }
        if (level.getBlockEntity(menu.corePos()) instanceof com.dsh.awr.core.KingdomCoreBlockEntity core) {
            String name = core.ownerName();
            return name == null || name.isEmpty() ? "-" : name;
        }
        return "-";
    }

    private void button(GuiGraphics graphics, int x, int y, int w, int h, String label) {
        graphics.fill(x, y, x + w, y + h, 0xFF3A3A3A);
        graphics.fill(x, y, x + w, y + 1, 0xFFC19A60);
        graphics.fill(x, y + h - 1, x + w, y + h, 0xFF202020);
        graphics.drawString(this.font, label, x + (w-font.width(label))/2, y + (h-8)/2, 0xFFFFFF, false);
    }

    // ------------------------------------------------------------------ 交互

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        if(activeTab==6){supplies.scroll(delta);return true;}
        if(activeTab==5){legion.scroll(mouseX-leftPos,delta);return true;}
        if(activeTab==4||activeTab==2&&kits.binding()&&mouseX>=leftPos+234){kits.scroll(activeTab==2,delta);return true;}
        if(pendingSite!=null){assignScroll=Mth.clamp(assignScroll-(int)Math.signum(delta),0,Math.max(0,awrWorkers().size()-9));return true;}
        if (activeTab == 2) {
            int total = com.dsh.awr.client.ClientRoster.npcs(menu.corePos()).size();
            int max = Math.max(0, total - ROSTER_ROWS);
            this.rosterScroll = Mth.clamp(this.rosterScroll - (int) Math.signum(delta), 0, max);
            return true;
        }
        if(pendingSite==null && !dragging && !panning && inBox(mouseX,mouseY,leftPos+MAP_X,topPos+MAP_Y,MAP_W,MAP_H)){
            int old=step();
            userZoom=Mth.clamp(effectiveZoom()-(int)Math.signum(delta),0,3);
            panX=Mth.clamp(panX+(mouseX-leftPos-MAP_X-84)*(old-step())/CELL,-320,320);
            panZ=Mth.clamp(panZ+(mouseY-topPos-MAP_Y-64)*(old-step())/CELL,-320,320);
            sample(true);return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal,delta);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean editingName=legion.name.isFocused();
        legion.name.setFocused(false);
        kits.name.setFocused(false);
        if (this.radiusBox != null && this.radiusBox.mouseClicked(mouseX, mouseY, button)) {
            this.radiusBox.setFocused(true);
            return true;
        }
        if (this.radiusBox != null) {
            this.radiusBox.setFocused(false);
        }
        if (button == 0) {
            for (int i = 0; i < TABS.length; i++) {
                int tx = leftPos + TAB_X;
                int ty = topPos + TAB_Y + i * (TAB_H + TAB_GAP);
                if (inBox(mouseX, mouseY, tx, ty, TAB_W, TAB_H)) {
                    this.activeTab = i; this.pendingSite=null;
                    this.rosterScroll = 0;
                    this.userPickedTab = true;
                    return true;
                }
            }
        }
        if(activeTab==6){supplies.click((int)mouseX-leftPos,(int)mouseY-topPos,button);return true;}
        if(activeTab==5){
            if(legion.name.mouseClicked(mouseX,mouseY,button)){
                legion.name.setFocused(true);
                if(!editingName){
                    legion.name.moveCursorToEnd(false);
                    legion.name.setHighlightPos(0);
                }
            }
            else legion.click((int)mouseX-leftPos,(int)mouseY-topPos,button);
            return true;
        }
        if(activeTab==4){
            if(kits.name.mouseClicked(mouseX,mouseY,button))kits.name.setFocused(true);
            else kits.click((int)mouseX-leftPos,(int)mouseY-topPos,button);
            return true;
        }
        if(activeTab==2&&button==0){
            if(kits.binding()&&mouseX>=leftPos+234&&mouseX<leftPos+315){kits.bindClick((int)mouseY-topPos);return true;}
            int row=rosterRowAt(mouseX,mouseY);
            if(row>=0){kits.pick(ClientRoster.npcs(menu.corePos()).get(row).id());return true;}
        }
        if(activeTab!=2 && pendingSite==null && !dragging){
            if(button==0 && inBox(mouseX,mouseY,leftPos+6,topPos+126,46,14)){
                userZoom=-1;panX=panZ=0;sample(true);return true;
            }
            if(button==1 && inBox(mouseX,mouseY,leftPos+MAP_X,topPos+MAP_Y,MAP_W,MAP_H)){
                panning=true;return true;
            }
        }
        if (button == 0 && this.pendingSite != null) {
            int row = assignRowAt(mouseX, mouseY);
            java.util.List<com.dsh.awr.client.ClientRoster.Npc> workers = awrWorkers();
            if (row >= 0 && row < workers.size()) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.dsh.awr.network.C2SAssignWorkerPacket(
                        menu.corePos(), this.pendingSite, workers.get(row).id()));
            }
            this.pendingSite = null;
            return true;
        }
        if (button == 1 && this.pendingSite != null) {
            this.pendingSite = null;
            return true;
        }
        if ((button == 0||button==1) && activeTab == 2) {
            int hx = leftPos + 236;
            int hy = topPos + 166;
            if(button==0&&!kits.binding()&&inBox(mouseX,mouseY,hx-1,topPos+28,78,52)){
                hireRole=(int)(mouseY-topPos-28)/13;return true;
            }
            if (button==0&&!kits.binding()&&inBox(mouseX, mouseY, hx, hy, HIRE_W, HIRE_H)) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.dsh.awr.network.C2SHireWorkerPacket(menu.corePos(),hireRole));
                return true;
            }
            int index = rosterRowAt(mouseX, mouseY);
            if (index >= 0) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.dsh.awr.network.C2SOpenNpcPacket(menu.corePos(), index));
                return true;
            }
            return true;
        }
        if (button == 0 && inBox(mouseX, mouseY, leftPos + MAP_X, topPos + MAP_Y, MAP_W, MAP_H)
                && tryPickSite(mouseX, mouseY)) {
            return true;
        }
        if (button == 0 && inBox(mouseX, mouseY, leftPos + MAP_X, topPos + MAP_Y, MAP_W, MAP_H)) {
            this.dragging = true;
            this.dragFromWorldX = worldXAt(mouseX);
            this.dragFromWorldZ = worldZAt(mouseY);
            this.dragToWorldX = this.dragFromWorldX;
            this.dragToWorldZ = this.dragFromWorldZ;
            return true;
        }
        int x = leftPos + 236;
        int y = topPos + MAP_Y;
        if(activeTab!=0){var sites=com.dsh.awr.client.ClientRoster.sites(menu.corePos());int idx=(int)(mouseY-topPos-30)/15;if(button==0 && inBox(mouseX,mouseY,leftPos+234,topPos+30,80,150)&&idx>=0&&idx<sites.size()){pendingSite=sites.get(idx).pos();return true;}return super.mouseClicked(mouseX,mouseY,button);}
        if (inBox(mouseX, mouseY, x, y + 54, 32, 12)) {
            return sendButton(KingdomCoreMenu.BUTTON_RADIUS_DOWN);
        }
        if (inBox(mouseX, mouseY, x + 36, y + 54, 32, 12)) {
            return sendButton(KingdomCoreMenu.BUTTON_RADIUS_UP);
        }
        if (inBox(mouseX, mouseY, x, y + 100, 32, 12)) {
            userZoom = Math.min(3, effectiveZoom()+1);
            sample(true);
            return true;
        }
        if (inBox(mouseX, mouseY, x + 36, y + 100, 32, 12)) {
            userZoom = Math.max(0, effectiveZoom()-1);
            sample(true);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if(panning && button==1){
            panX=Mth.clamp(panX-dragX*step()/CELL,-320,320);
            panZ=Mth.clamp(panZ-dragY*step()/CELL,-320,320);
            return true;
        }
        if (this.dragging) {
            this.dragToWorldX = worldXAt(mouseX);
            this.dragToWorldZ = worldZAt(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if(button==1 && panning){panning=false;return true;}
        if (this.dragging) {
            this.dragging = false;
            this.dragToWorldX = worldXAt(mouseX);
            this.dragToWorldZ = worldZAt(mouseY);
            if(dragFromWorldX==dragToWorldX && dragFromWorldZ==dragToWorldZ)return true;
            int radius = dragRadius();
            if (this.radiusBox != null) {
                this.radiusBox.setValue(String.valueOf(radius));
            }
            setRadius(radius);
            sample(true);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.radiusBox != null && this.radiusBox.isFocused()) {
            return this.radiusBox.keyPressed(keyCode, scanCode, modifiers);
        }
        if(activeTab==5&&legion.name.isFocused()){
            if(keyCode==256||keyCode==257)
        legion.name.setFocused(false);
            else legion.name.keyPressed(keyCode,scanCode,modifiers);
            return true;
        }
        if(activeTab==4&&kits.name.isFocused()){
            if(keyCode==256||keyCode==257)kits.name.setFocused(false);else kits.name.keyPressed(keyCode,scanCode,modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.radiusBox != null && this.radiusBox.isFocused()) {
            return this.radiusBox.charTyped(codePoint, modifiers);
        }
        if(activeTab==5&&legion.name.isFocused())return legion.name.charTyped(codePoint,modifiers);
        if(activeTab==4&&kits.name.isFocused())return kits.name.charTyped(codePoint,modifiers);
        return super.charTyped(codePoint, modifiers);
    }

    private boolean sendButton(int menuButtonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, menuButtonId);
        }
        return true;
    }

    private boolean inBox(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}

