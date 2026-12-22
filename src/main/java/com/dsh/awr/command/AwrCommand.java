package com.dsh.awr.command;

import com.dsh.awr.AwrConfig;
import com.dsh.awr.AwrMod;
import com.dsh.awr.core.KingdomCoreBlock;
import com.dsh.awr.core.KingdomCoreBlockEntity;
import com.dsh.awr.registry.AwrBlockEntities;
import com.dsh.awr.registry.AwrBlocks;
import com.dsh.awr.registry.AwrItems;
import com.dsh.awr.registry.AwrMenus;
import com.dsh.awr.structure.OutpostBuilder;
import com.dsh.awr.territory.TerritoryClaim;
import com.dsh.awr.territory.TerritoryManager;
import com.dsh.awr.worksite.WorksiteBlockEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;
import com.mojang.brigadier.arguments.StringArgumentType;

/**
 * {@code /awr} —— 骨架阶段的自检命令。全部走服务端日志前缀 {@code [AWR-CMD]}，方便无人值守脚本抓。
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AwrMod.MODID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.GAME)
public final class AwrCommand {

    private static final double FIND_RADIUS = 16.0D;

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("awrtest").requires(source->source.hasPermission(2))
                .then(Commands.literal("status").executes(AwrCommand::status))
                .then(Commands.literal("core").executes(AwrCommand::placeCore))
                .then(Commands.literal("outpost")
                        .executes(ctx -> outpost(ctx))
                        .then(Commands.argument("half", IntegerArgumentType.integer(2, 8))
                                .executes(ctx -> outpost(ctx))))
                .then(Commands.literal("roster").executes(AwrCommand::roster))
                .then(Commands.literal("opennpc")
                        .then(Commands.argument("index", IntegerArgumentType.integer(0, 63))
                                .executes(AwrCommand::openNpc)))
                .then(Commands.literal("tab")
                        .then(Commands.argument("index", IntegerArgumentType.integer(0, 3))
                                .executes(AwrCommand::tab)))

                .then(Commands.literal("locktest")
                        .then(Commands.argument("dx", IntegerArgumentType.integer(-2, 2))
                                .then(Commands.argument("dz", IntegerArgumentType.integer(-2, 2))
                                        .executes(AwrCommand::locktest))))
                .then(Commands.literal("worksite").executes(AwrCommand::placeWorksite))
                .then(Commands.literal("site")
                        .executes(ctx -> placeAwrSite(ctx, "animal"))
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .executes(ctx -> placeAwrSite(ctx, StringArgumentType.getString(ctx, "kind")))))
                .then(Commands.literal("hire").executes(AwrCommand::hireWorker))
                .then(Commands.literal("assign")
                        .executes(AwrCommand::assignNearest)
                        .then(Commands.argument("index", IntegerArgumentType.integer(0, 64))
                                .executes(ctx -> assignIndex(ctx, IntegerArgumentType.getInteger(ctx, "index")))))
                .then(Commands.literal("cropprobe").executes(AwrCommand::cropProbe))
                .then(Commands.literal("wh")
                        .then(Commands.literal("setup").executes(AwrCommand::whSetup))
                        .then(Commands.literal("link").executes(AwrCommand::whLink))
                        .then(Commands.literal("list").executes(AwrCommand::whList))
                        .then(Commands.literal("order")
                                .then(Commands.argument("item", StringArgumentType.string())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 4096))
                                                .executes(c -> whOrder(c,
                                                        StringArgumentType.getString(c, "item"),
                                                        IntegerArgumentType.getInteger(c, "amount"))))))
                        .then(Commands.literal("orders").executes(AwrCommand::whOrders))
                        .then(Commands.literal("cancel")
                                .then(Commands.argument("index", IntegerArgumentType.integer(0, 64))
                                        .executes(c -> whCancel(c, IntegerArgumentType.getInteger(c, "index")))))
                        .then(Commands.literal("courier").executes(AwrCommand::whCourier))
                        .then(Commands.literal("fill").executes(AwrCommand::whFill))
                .then(Commands.literal("courierinfo").executes(AwrCommand::whCourierInfo))
                .then(Commands.literal("gui")
                        .executes(ctx -> whGui(ctx, "control"))
                        .then(Commands.literal("control").executes(ctx -> whGui(ctx, "control")))
                        .then(Commands.literal("store").executes(ctx -> whGui(ctx, "store")))
                        .then(Commands.literal("terminal").executes(ctx -> whGui(ctx, "terminal")))
                        .then(Commands.literal("viewer").executes(ctx -> whGui(ctx, "viewer")))))
                .then(Commands.literal("sites").executes(AwrCommand::sites))
                .then(Commands.literal("sitegui").executes(AwrCommand::openSiteGui))
                .then(Commands.literal("fishdebug")
                        .then(Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 2000))
                                .executes(AwrCommand::fishDebug)))
                .then(Commands.literal("prep")
                        .then(Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .executes(AwrCommand::prepSite)))
                .then(Commands.literal("plantcrop").executes(AwrCommand::plantCrop))
                .then(Commands.literal("workerinfo").executes(AwrCommand::workerInfo))
                .then(Commands.literal("autotest").executes(AwrCommand::autoTest))
                .then(Commands.literal("info").executes(AwrCommand::info))
                .then(Commands.literal("gui").executes(AwrCommand::openGui))
                .then(Commands.literal("radius")
                        .then(Commands.argument("chunks", IntegerArgumentType.integer(1, 8))
                                .executes(ctx -> radius(ctx, IntegerArgumentType.getInteger(ctx, "chunks")))))
                .then(Commands.literal("charge")
                        .executes(ctx -> charge(ctx, 1000))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, 100000))
                                .executes(ctx -> charge(ctx, IntegerArgumentType.getInteger(ctx, "amount")))))
                .then(Commands.literal("workers")
                        .then(Commands.argument("count", IntegerArgumentType.integer(0, 4))
                                .executes(ctx -> workers(ctx, IntegerArgumentType.getInteger(ctx, "count"))))));
        AwrMod.LOGGER.info("[AWR-CMD] /awr 已注册（status/core/outpost/worksite/charge/workers）");
    }

    // ------------------------------------------------------------------ 子命令


    // ------------------------------------------------------------------ 工作 NPC / 工作方块

    private static int placeAwrSite(CommandContext<CommandSourceStack> ctx, String kind) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        ServerPlayer player = src.getPlayer();
        BlockPos target = BlockPos.containing(src.getPosition());
        if (player != null) {
            target = target.relative(player.getDirection(), 2);
        }
        var block = switch (kind.toLowerCase(java.util.Locale.ROOT)) {
            case "crop" -> AwrBlocks.CROP_FARM.get();
            case "tree" -> AwrBlocks.TREE_FARM.get();
            case "mine" -> AwrBlocks.MINE_FARM.get();
            case "fish" -> AwrBlocks.FISH_FARM.get();
            default -> AwrBlocks.ANIMAL_PEN.get();
        };
        level.setBlockAndUpdate(target, block.defaultBlockState());
        AwrMod.LOGGER.info("[AWR-CMD] site kind={} at={} block={}", kind, target, block);
        if (level.getBlockEntity(target) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site) {
            AwrMod.LOGGER.info("[AWR-CMD] site be kind={} bounds={}..{} size={}x{}x{} limit={}",
                    site.kind(), site.boundsMin(), site.boundsMax(),
                    site.sizeX(), site.sizeY(), site.sizeZ(), site.animalLimit());
        }
        return 1;
    }

    /** 找最近的核心：按方块实体遍历，多路兜底（命令源位置可能不在玩家身上）。 */
    private static KingdomCoreBlockEntity nearestCore(ServerLevel level, BlockPos from) {
        KingdomCoreBlockEntity direct = coreAt(level, from);
        if (direct != null) {
            AwrMod.LOGGER.info("[AWR-CMD] nearestCore via self at {}", from);
            return direct;
        }
        KingdomCoreBlockEntity near = scanCore(level, from, 12);
        if (near != null) {
            AwrMod.LOGGER.info("[AWR-CMD] nearestCore via scan12 from {}", from);
            return near;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayers().isEmpty()
                ? null : level.getServer().getPlayerList().getPlayers().get(0);
        if (player != null) {
            BlockPos pp = player.blockPosition();
            KingdomCoreBlockEntity atPlayer = scanCore(level, pp, 12);
            AwrMod.LOGGER.info("[AWR-CMD] nearestCore via player {} -> {} (from={})", pp,
                    atPlayer == null ? "null" : atPlayer.getBlockPos(), from);
            if (atPlayer != null) {
                return atPlayer;
            }
        }
        return null;
    }

    private static KingdomCoreBlockEntity coreAt(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof KingdomCoreBlockEntity core) {
            return core;
        }
        if (level.getBlockEntity(pos.below()) instanceof KingdomCoreBlockEntity core) {
            return core;
        }
        if (level.getBlockEntity(pos.above()) instanceof KingdomCoreBlockEntity core) {
            return core;
        }
        return null;
    }

    private static KingdomCoreBlockEntity scanCore(ServerLevel level, BlockPos from, int r) {
        KingdomCoreBlockEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -6; dy <= 6; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos pos = from.offset(dx, dy, dz);
                    if (level.getBlockEntity(pos) instanceof KingdomCoreBlockEntity core) {
                        double d = pos.distSqr(from);
                        if (d < bestDist) {
                            bestDist = d;
                            best = core;
                        }
                    }
                }
            }
        }
        return best;
    }

    private static com.dsh.awr.worksite.AwrWorksiteBlockEntity nearestNativeSite(ServerLevel level, BlockPos from) {
        int cx = from.getX() >> 4;
        int cz = from.getZ() >> 4;
        for (int d = 0; d <= 3; d++) {
            for (int dx = -d; dx <= d; dx++) {
                for (int dz = -d; dz <= d; dz++) {
                    if (!level.hasChunk(cx + dx, cz + dz)) {
                        continue;
                    }
                    for (BlockEntity be : level.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                        if (be instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site) {
                            return site;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static int hireWorker(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            AwrMod.LOGGER.info("[AWR-CMD] hire failed: no player source");
            return 0;
        }
        KingdomCoreBlockEntity core = nearestCore(src.getLevel(), BlockPos.containing(src.getPosition()));
        if (core == null) {
            AwrMod.LOGGER.info("[AWR-CMD] hire failed: no kingdom core");
            return 0;
        }
        core.hireWorker(player);
        core.refreshRoster(src.getLevel());
        int workers = src.getLevel().getEntitiesOfClass(com.dsh.awr.entity.AwrWorkerEntity.class,
                new net.minecraft.world.phys.AABB(core.getBlockPos()).inflate(64.0D)).size();
        AwrMod.LOGGER.info("[AWR-CMD] hire core={} workersNearCore={}", core.getBlockPos(), workers);
        return 1;
    }

    /** 挑一个工人：优先没被指派的，其次最近的。 */
    private static com.dsh.awr.entity.AwrWorkerEntity pickFreeWorker(ServerLevel level, BlockPos center) {
        java.util.List<com.dsh.awr.entity.AwrWorkerEntity> all = level.getEntitiesOfClass(
                com.dsh.awr.entity.AwrWorkerEntity.class,
                new net.minecraft.world.phys.AABB(center).inflate(256.0D),
                com.dsh.awr.entity.AwrWorkerEntity::isAlive);
        all.sort(java.util.Comparator
                .comparing((com.dsh.awr.entity.AwrWorkerEntity w) -> w.assignedSite() == null ? 0 : 1)
                .thenComparingDouble(w -> w.distanceToSqr(center.getX(), center.getY(), center.getZ())));
        return all.isEmpty() ? null : all.get(0);
    }

    /** /awr assign <index> —— 按 UUID 排序取第 index 个工人（自检用）。 */
    private static int assignIndex(CommandContext<CommandSourceStack> ctx, int index) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            return 0;
        }
        BlockPos from = BlockPos.containing(src.getPosition());
        KingdomCoreBlockEntity core = nearestCore(level, from);
        if (core == null) {
            AwrMod.LOGGER.info("[AWR-CMD] assign failed: no kingdom core");
            return 0;
        }
        com.dsh.awr.worksite.AwrWorksiteBlockEntity site = nearestNativeSite(level, from);
        if (site == null) {
            AwrMod.LOGGER.info("[AWR-CMD] assign failed: no awr worksite");
            return 0;
        }
        java.util.List<com.dsh.awr.entity.AwrWorkerEntity> all = level.getEntitiesOfClass(
                com.dsh.awr.entity.AwrWorkerEntity.class,
                new net.minecraft.world.phys.AABB(core.getBlockPos()).inflate(256.0D),
                com.dsh.awr.entity.AwrWorkerEntity::isAlive);
        all.sort(java.util.Comparator.comparing(w -> w.getUUID().toString()));
        if (index < 0 || index >= all.size()) {
            AwrMod.LOGGER.info("[AWR-CMD] assign index {} out of range ({} workers)", index, all.size());
            return 0;
        }
        com.dsh.awr.entity.AwrWorkerEntity worker = all.get(index);
        core.assignWorker(player, site.getBlockPos(), worker.getUUID());
        AwrMod.LOGGER.info("[AWR-CMD] assign index={} worker={} site={} siteWorkers={}",
                index, worker.getUUID(), site.getBlockPos(), site.workerCount(level));
        return 1;
    }

    private static int assignNearest(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            return 0;
        }
        KingdomCoreBlockEntity core = nearestCore(level, BlockPos.containing(src.getPosition()));
        if (core == null) {
            AwrMod.LOGGER.info("[AWR-CMD] assign failed: no kingdom core");
            return 0;
        }
        com.dsh.awr.worksite.AwrWorksiteBlockEntity site = nearestNativeSite(level,
                BlockPos.containing(src.getPosition()));
        if (site == null) {
            AwrMod.LOGGER.info("[AWR-CMD] assign failed: no awr worksite");
            return 0;
        }
        // 注意：不能只用 getEntitiesOfClass —— 实体刚 addFreshEntity 时还没进空间索引，
        // 同一 tick 里查不到（会误报「没有工人」）。这里把全部实体过一遍。
        java.util.List<com.dsh.awr.entity.AwrWorkerEntity> candidates = new java.util.ArrayList<>();
        for (net.minecraft.world.entity.Entity entity : level.getAllEntities()) {
            if (entity instanceof com.dsh.awr.entity.AwrWorkerEntity w && w.isAlive()
                    && w.isBoundTo(core.getBlockPos())) {
                candidates.add(w);
            }
        }
        AwrMod.LOGGER.info("[AWR-CMD] assign candidates={} core={}", candidates.size(), core.getBlockPos());
        com.dsh.awr.entity.AwrWorkerEntity worker = null;
        for (com.dsh.awr.entity.AwrWorkerEntity candidate : candidates) {
            AwrMod.LOGGER.info("[AWR-CMD]   candidate {} alive={} bound={} assigned={}",
                    candidate.getUUID(), candidate.isAlive(), candidate.isBoundTo(core.getBlockPos()),
                    candidate.assignedSite());
            if (candidate.isAlive() && worker == null) {
                worker = candidate;
            }
        }
        if (worker == null) {
            AwrMod.LOGGER.info("[AWR-CMD] assign failed: no awr worker");
            return 0;
        }
        core.assignWorker(player, site.getBlockPos(), worker.getUUID());
        AwrMod.LOGGER.info("[AWR-CMD] assign worker={} site={} workerPosAfter={}",
                worker.getUUID(), site.getBlockPos(), worker.blockPosition());
        return 1;
    }

    private static int workerInfo(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        BlockPos from = BlockPos.containing(src.getPosition());
        List<com.dsh.awr.entity.AwrWorkerEntity> workers = level.getEntitiesOfClass(
                com.dsh.awr.entity.AwrWorkerEntity.class,
                new net.minecraft.world.phys.AABB(from).inflate(128.0D));
        AwrMod.LOGGER.info("[AWR-CMD] workerinfo count={}", workers.size());
        for (com.dsh.awr.entity.AwrWorkerEntity w : workers) {
            AwrMod.LOGGER.info("[AWR-CMD]   worker id={} pos={} core={} assigned={} hp={}",
                    w.getUUID(), w.blockPosition(), w.core(), w.assignedSite(), w.getHealth());
        }
        java.util.List<net.minecraft.world.entity.animal.Animal> animals = level.getEntitiesOfClass(
                net.minecraft.world.entity.animal.Animal.class,
                new net.minecraft.world.phys.AABB(from).inflate(16.0D));
        int babies = 0;
        int loving = 0;
        for (net.minecraft.world.entity.animal.Animal animal : animals) {
            if (animal.isBaby()) {
                babies++;
            }
            if (animal.isInLove()) {
                loving++;
            }
        }
        AwrMod.LOGGER.info("[AWR-CMD]   animals={} babies={} inLove={}", animals.size(), babies, loving);
        com.dsh.awr.worksite.AwrWorksiteBlockEntity site = nearestNativeSite(level, from);
        if (site != null) {
            AwrMod.LOGGER.info("[AWR-CMD]   site {} kind={} produced={} hasWorker={}",
                    site.getBlockPos(), site.kind(), site.produced(), site.hasWorker(level));
        }
        return 1;
    }


    /**
     * 招募 + 指派一条龙（自检用）。
     *
     * <p>注意：{@code MinecraftServer.tell(TickTask)} 并不按 tick 延时（它忽略 tick 值、下一 tick 就跑），
     * 所以这里不做内部延时；延时复查交给 harness 的 {@code --command2/--delay2}。</p>
     */
    /** 测试辅助：在最近工坊周围铺 2 圈成熟小麦，用来验证农田产出节奏。 */
    public static int plantCrop(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        BlockPos from = BlockPos.containing(src.getPosition());
        com.dsh.awr.worksite.AwrWorksiteBlockEntity site = nearestNativeSite(level, from);
        if (site == null) {
            AwrMod.LOGGER.info("[AWR-CMD] plantcrop: no native worksite nearby");
            return 0;
        }
        BlockPos origin = site.getBlockPos();
        net.minecraft.world.level.block.state.BlockState ripe =
                net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.CropBlock.AGE, 7);
        int placed = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockPos soil = origin.offset(dx, -1, dz);
                BlockPos cropPos = origin.offset(dx, 0, dz);
                // 不要覆盖任何已有方块（上一轮的教训：把王国核心盖成小麦，后面就找不到核心了）
                if (!level.getBlockState(cropPos).canBeReplaced()) {
                    continue;
                }
                level.setBlock(soil, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(), 2);
                level.setBlock(cropPos, ripe, 2);
                placed++;
            }
        }
        AwrMod.LOGGER.info("[AWR-CMD] plantcrop site={} placed={}", origin, placed);
        return placed;
    }

    public static int cropProbe(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        BlockPos from = BlockPos.containing(src.getPosition());
        com.dsh.awr.worksite.AwrWorksiteBlockEntity site = nearestNativeSite(level, from);
        if (site == null) {
            AwrMod.LOGGER.info("[AWR-CMD] cropprobe: no native worksite nearby");
            return 0;
        }
        int mature = site.countMatureCrops(level);
        AwrMod.LOGGER.info("[AWR-CMD] cropprobe site={} kind={} mature={} bounds={}..{}",
                site.getBlockPos(), site.kind(), mature, site.boundsMin(), site.boundsMax());
        return mature;
    }

    /** 直接滚 n 次原版钓鱼战利品表，按物品 id 统计（验证宝藏能不能出）。 */
    private static int fishDebug(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "n");
        ServerPlayer player = ctx.getSource().getPlayer() != null ? ctx.getSource().getPlayer()
                : firstPlayer(ctx.getSource());
        var lootData = level.getServer().reloadableRegistries();
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        net.minecraft.world.phys.Vec3.atCenterOf(player.blockPosition()))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FISHING_ROD))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, player)
                .withLuck(0.0F)
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.FISHING);
        java.util.Map<String, Integer> counts = new java.util.TreeMap<>();
        for (int i = 0; i < n; i++) {
            int roll = level.random.nextInt(100);
            var table = lootData.getLootTable(roll < 5
                    ? net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.ResourceLocation.withDefaultNamespace("gameplay/fishing/treasure"))
                    : net.minecraft.world.level.storage.loot.BuiltInLootTables.FISHING);
            for (var st : table.getRandomItems(params)) {
                if (!st.isEmpty()) {
                    counts.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString(),
                            st.getCount(), Integer::sum);
                }
            }
        }
        AwrMod.LOGGER.info("[AWR-CMD] fishdebug n={} distinct={} {}", n, counts.size(), counts);
        return counts.size();
    }

    /** 打开最近工作方块的界面（等价于右键，用于无头验证 GUI 链路）。 */
    private static int openSiteGui(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        ServerPlayer player = ctx.getSource().getPlayer() != null ? ctx.getSource().getPlayer()
                : firstPlayer(ctx.getSource());
        if (player == null) {
            return 0;
        }
        BlockPos center = player.blockPosition();
        com.dsh.awr.worksite.AwrWorksiteBlockEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -32; dx <= 32; dx += 16) {
            for (int dz = -32; dz <= 32; dz += 16) {
                for (var be : level.getChunkAt(center.offset(dx, 0, dz)).getBlockEntities().values()) {
                    if (be instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site) {
                        double d = site.getBlockPos().distSqr(center);
                        if (d < bestDist) {
                            bestDist = d;
                            best = site;
                        }
                    }
                }
            }
        }
        if (best == null) {
            AwrMod.LOGGER.info("[AWR-CMD] sitegui: none nearby");
            return 0;
        }
        final com.dsh.awr.worksite.AwrWorksiteBlockEntity site = best;
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                        (id, inv, p) -> new com.dsh.awr.worksite.AwrWorksiteMenu(id, inv, site.getBlockPos(), site),
                        Component.translatable(site.kind().translationKey())),
                buf -> buf.writeBlockPos(site.getBlockPos()));
        AwrMod.LOGGER.info("[AWR-CMD] sitegui kind={} at={} produced={} inv0={}",
                site.kind(), site.getBlockPos(), site.produced(), site.items().get(0));
        return 1;
    }

    /** 给最近的某类工作方块铺测试场地，并强制做一次动作。 */
    private static int prepSite(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        String kind = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind");
        // 命令源可能不是玩家（/schedule 触发时是服务器自己），用最近玩家位置兜底
        ServerPlayer p0 = ctx.getSource().getPlayer() != null ? ctx.getSource().getPlayer()
                : firstPlayer(ctx.getSource());
        BlockPos center = p0 != null ? p0.blockPosition() : BlockPos.containing(ctx.getSource().getPosition());
        com.dsh.awr.worksite.AwrWorksiteBlockEntity.Kind want =
                com.dsh.awr.worksite.AwrWorksiteBlockEntity.Kind.byName(kind);
        com.dsh.awr.worksite.AwrWorksiteBlockEntity best = null;
        double bestDist = Double.MAX_VALUE;
        int scanned = 0;
        for (int dx = -48; dx <= 48; dx += 16) {
            for (int dz = -48; dz <= 48; dz += 16) {
                for (var be : level.getChunkAt(center.offset(dx, 0, dz)).getBlockEntities().values()) {
                    scanned++;
                    if (be instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site && site.kind() == want) {
                        double d = site.getBlockPos().distSqr(center);
                        if (d < bestDist) {
                            bestDist = d;
                            best = site;
                        }
                    }
                }
            }
        }
        if (best == null) {
            AwrMod.LOGGER.info("[AWR-CMD] prep: no {} nearby (want={} center={} scanned={})", kind, want, center, scanned);
            return 0;
        }
        BlockPos min = best.boundsMin();
        BlockPos max = best.boundsMax();
        int n = 0;
        switch (want) {
            case CROP_FARM -> {
                for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                    if (pos.getY() != min.getY()) {
                        continue;
                    }
                    if (!level.getBlockState(pos).canBeReplaced()) {
                        // 王国核心 / 工作方块本体不能盖掉（否则会把核心埋成农田）
                        continue;
                    }
                    level.setBlockAndUpdate(pos.below(), net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState());
                    level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.CropBlock.AGE, 7));
                    n++;
                }
            }
            case TREE_FARM -> {
                for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                    if (pos.getY() != min.getY()) {
                        continue;
                    }
                    if (Math.floorMod(pos.getX() + pos.getZ(), 4) == 0) {
                        for (int i = 0; i < 4; i++) {
                            level.setBlockAndUpdate(pos.above(i),
                                    net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
                        }
                        n++;
                    }
                }
            }
            case MINE_FARM -> {
                for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                    if (!level.getBlockState(pos).canBeReplaced()) {
                        continue;
                    }
                    level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    n++;
                }
            }
            case FISH_FARM -> {
                for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                    if (!level.getBlockState(pos).canBeReplaced()) {
                        continue;
                    }
                    level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
                    n++;
                }
            }
            case ANIMAL_PEN -> {
                for (int i = 0; i < 2; i++) {
                    var cow = net.minecraft.world.entity.EntityType.COW.create(level);
                    if (cow != null) {
                        cow.moveTo(min.getX() + 1.5 + i, min.getY(), min.getZ() + 1.5, 0.0F, 0.0F);
                        level.addFreshEntity(cow);
                        n++;
                    }
                }
            }
        }
        best.forceAction(level);
        AwrMod.LOGGER.info("[AWR-CMD] prep kind={} site={} filled={} produced={} inv={}",
                want, best.getBlockPos(), n, best.produced(), best.items().get(0));
        return n;
    }

    /** 列出玩家周围 48 格内所有工作方块：种类、范围、产出、库存摘要。 */
    private static int sites(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        // 命令源可能不是玩家（/schedule 触发时是服务器自己），用最近玩家位置兜底
        ServerPlayer p0 = ctx.getSource().getPlayer() != null ? ctx.getSource().getPlayer()
                : firstPlayer(ctx.getSource());
        BlockPos center = p0 != null ? p0.blockPosition() : BlockPos.containing(ctx.getSource().getPosition());
        int n = 0;
        for (int dx = -48; dx <= 48; dx += 16) {
            for (int dz = -48; dz <= 48; dz += 16) {
                var chunk = level.getChunkAt(center.offset(dx, 0, dz));
                for (var be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site)) {
                        continue;
                    }
                    if (site.getBlockPos().distSqr(center) > 48 * 48) {
                        continue;
                    }
                    n++;
                    StringBuilder inv = new StringBuilder();
                    var items = site.items();
                    for (int i = 0; i < items.size(); i++) {
                        var st = items.get(i);
                        if (!st.isEmpty()) {
                            inv.append(st.getCount()).append("x")
                               .append(st.getItem().toString()).append(' ');
                        }
                    }
                    AwrMod.LOGGER.info("[AWR-CMD] site#{} kind={} pos={} bounds={}..{} size={}x{}x{} produced={} workers={} inv=[{}]",
                            n - 1, site.kind(), site.getBlockPos(), site.boundsMin(), site.boundsMax(),
                            site.sizeX(), site.sizeY(), site.sizeZ(), site.produced(),
                            site.workerCount(level), inv.toString().trim());
                }
            }
        }
        AwrMod.LOGGER.info("[AWR-CMD] sites total={}", n);
        return n;
    }

    private static int autoTest(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            AwrMod.LOGGER.info("[AWR-CMD] autotest failed: no player source");
            return 0;
        }
        BlockPos from = BlockPos.containing(src.getPosition());
        KingdomCoreBlockEntity core = nearestCore(level, from);
        if (core == null) {
            AwrMod.LOGGER.info("[AWR-CMD] autotest failed: no kingdom core");
            return 0;
        }
        java.util.UUID hired = core.hireWorker(player);
        com.dsh.awr.worksite.AwrWorksiteBlockEntity site = nearestNativeSite(level, from);
        if (site == null) {
            AwrMod.LOGGER.info("[AWR-CMD] autotest stage=hire only, no worksite");
            return 1;
        }
        if (hired == null) {
            AwrMod.LOGGER.info("[AWR-CMD] autotest stage=hire failed (materials?)");
            return 0;
        }
        // 直接用 UUID 指派：addFreshEntity 之后同一 tick 里空间索引还看不到它
        core.assignWorker(player, site.getBlockPos(), hired);
        AwrMod.LOGGER.info("[AWR-CMD] autotest stage=assign worker={} site={} siteWorkers={}",
                hired, site.getBlockPos(), site.workerCount(level));
        return 1;
    }


    // ================================================================== 仓库

    /** 在玩家前方摆一套：控制器 + 两个物资点 + 存取终端 + 查看器。 */
    private static int whSetup(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("no player"));
            return 0;
        }
        BlockPos base = player.blockPosition().relative(player.getDirection(), 3);
        BlockPos control = base;
        level.setBlockAndUpdate(control, com.dsh.awr.registry.AwrBlocks.WAREHOUSE_CONTROL.get()
                .defaultBlockState().setValue(com.dsh.awr.warehouse.WarehouseBlock.FACING,
                        player.getDirection().getOpposite()));
        BlockPos storeA = control.offset(2, 0, 0);
        BlockPos storeB = control.offset(2, 0, 2);
        level.setBlockAndUpdate(storeA, com.dsh.awr.registry.AwrBlocks.WAREHOUSE_STORAGE_SMALL.get()
                .defaultBlockState());
        level.setBlockAndUpdate(storeB, com.dsh.awr.registry.AwrBlocks.WAREHOUSE_STORAGE_SMALL.get()
                .defaultBlockState());
        BlockPos terminal = control.offset(-2, 0, 0);
        level.setBlockAndUpdate(terminal, com.dsh.awr.registry.AwrBlocks.WAREHOUSE_INTERFACE.get()
                .defaultBlockState());
        BlockPos viewer = control.offset(-2, 0, 2);
        level.setBlockAndUpdate(viewer, com.dsh.awr.registry.AwrBlocks.WAREHOUSE_STOCK_VIEWER.get()
                .defaultBlockState());

        if (level.getBlockEntity(control) instanceof com.dsh.awr.warehouse.WarehouseControlBlockEntity be) {
            // 把范围扩到能盖住两个物资点
            be.setBounds(control.offset(-3, 0, -1), control.offset(4, 3, 3));
            be.refreshMembers();
            AwrMod.LOGGER.info("[AWR-WH] setup control={} storeA={} storeB={} terminal={} viewer={} members={}",
                    control, storeA, storeB, terminal, viewer, be.members().size());
        }
        ctx.getSource().sendSuccess(() -> Component.literal("warehouse setup at " + control.toShortString()), false);
        return 1;
    }

    /** 把最近的终端/查看器绑到最近的控制器。 */
    private static int whLink(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        com.dsh.awr.warehouse.WarehouseControlBlockEntity control = findNear(level, origin,
                com.dsh.awr.warehouse.WarehouseControlBlockEntity.class, 24);
        if (control == null) {
            ctx.getSource().sendFailure(Component.literal("no warehouse control nearby"));
            return 0;
        }
        int linked = 0;
        for (int dx = -24; dx <= 24; dx++) {
            for (int dy = -8; dy <= 8; dy++) {
                for (int dz = -24; dz <= 24; dz++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (level.getBlockEntity(p) instanceof com.dsh.awr.warehouse.WarehouseInterfaceBlockEntity t) {
                        t.setLinked(control.getBlockPos());
                        linked++;
                    }
                }
            }
        }
        AwrMod.LOGGER.info("[AWR-WH] linked {} terminal(s) to {}", linked, control.getBlockPos());
        int total = linked;
        ctx.getSource().sendSuccess(() -> Component.literal("linked " + total), false);
        return linked;
    }

    /** 打印网络库存。 */
    private static int whList(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        com.dsh.awr.warehouse.WarehouseControlBlockEntity control = findNear(level, origin,
                com.dsh.awr.warehouse.WarehouseControlBlockEntity.class, 24);
        if (control == null) {
            ctx.getSource().sendFailure(Component.literal("no warehouse control nearby"));
            return 0;
        }
        control.refreshMembers();
        AwrMod.LOGGER.info("[AWR-WH] control={} members={} kinds={}", control.getBlockPos(),
                control.members().size(), control.viewList().size());
        // per-store dump
        for (BlockPos memberPos : control.members()) {
            if (level.getBlockEntity(memberPos) instanceof com.dsh.awr.warehouse.WarehouseStorageBlockEntity storage) {
                StringBuilder sb = new StringBuilder();
                for (net.minecraft.world.item.ItemStack stack : storage.stacks()) {
                    if (!stack.isEmpty()) {
                        sb.append(stack.getCount()).append('x')
                          .append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))
                          .append(' ');
                    }
                }
                AwrMod.LOGGER.info("[AWR-WH]   store {} : {}", memberPos, sb.length() == 0 ? "(empty)" : sb.toString().trim());
            }
        }
        for (var stack : control.viewList()) {
            AwrMod.LOGGER.info("[AWR-WH]   stock {} x{}", stack.getItem(), stack.getCount());
        }
        ctx.getSource().sendSuccess(() -> Component.literal("members=" + control.members().size()), false);
        return 1;
    }

    /** 下单：把 item 从第一个物资点搬到第二个。 */
    private static int whOrder(CommandContext<CommandSourceStack> ctx, String itemId, int amount) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        com.dsh.awr.warehouse.WarehouseControlBlockEntity control = findNear(level, origin,
                com.dsh.awr.warehouse.WarehouseControlBlockEntity.class, 24);
        if (control == null) {
            ctx.getSource().sendFailure(Component.literal("no warehouse control nearby"));
            return 0;
        }
        control.refreshMembers();
        if (control.members().size() < 2) {
            ctx.getSource().sendFailure(Component.literal("need 2 storages, have " + control.members().size()));
            return 0;
        }
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(itemId));
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            ctx.getSource().sendFailure(Component.literal("unknown item " + itemId));
            return 0;
        }
        BlockPos from = control.members().get(0);
        BlockPos to = control.members().get(1);
        var order = control.addOrder(new ItemStack(item), from, to, amount);
        AwrMod.LOGGER.info("[AWR-WH] order {} -> {} : {} x{}", from.toShortString(), to.toShortString(), itemId, amount);
        ctx.getSource().sendSuccess(() -> Component.literal("order " + ("done=" + order.done + " courier=" + (order.courier == null ? "-" : order.courier.toString().substring(0, 8)))), false);
        return 1;
    }

    private static int whOrders(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        var control = findNear(level, origin, com.dsh.awr.warehouse.WarehouseControlBlockEntity.class, 24);
        if (control == null) {
            ctx.getSource().sendFailure(Component.literal("no warehouse control nearby"));
            return 0;
        }
        AwrMod.LOGGER.info("[AWR-WH] orders={}", control.orders().size());
        for (int i = 0; i < control.orders().size(); i++) {
            AwrMod.LOGGER.info("[AWR-WH]   #{} {}", i, control.orders().get(i).describe());
        }
        ctx.getSource().sendSuccess(() -> Component.literal("orders=" + control.orders().size()), false);
        return control.orders().size();
    }

    private static int whCancel(CommandContext<CommandSourceStack> ctx, int index) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        var control = findNear(level, origin, com.dsh.awr.warehouse.WarehouseControlBlockEntity.class, 24);
        if (control == null) {
            ctx.getSource().sendFailure(Component.literal("no warehouse control nearby"));
            return 0;
        }
        boolean ok = control.cancelOrder(index);
        AwrMod.LOGGER.info("[AWR-WH] cancel {} -> {}", index, ok);
        ctx.getSource().sendSuccess(() -> Component.literal("cancel " + ok), false);
        return ok ? 1 : 0;
    }

    /** 在控制器旁边招一个信使。 */
    private static int whCourier(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        var control = findNear(level, origin, com.dsh.awr.warehouse.WarehouseControlBlockEntity.class, 24);
        if (control == null) {
            ctx.getSource().sendFailure(Component.literal("no warehouse control nearby"));
            return 0;
        }
        boolean ok = ctx.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer buyer&&com.dsh.awr.core.Recruitment.courier(buyer,control);
        AwrMod.LOGGER.info("[AWR-WH] courier spawned={}", ok);
        ctx.getSource().sendSuccess(() -> Component.literal("courier " + ok), false);
        return ok ? 1 : 0;
    }

    /** 往第一个物资点塞一点测试货。 */
    private static int whFill(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        var control = findNear(level, origin, com.dsh.awr.warehouse.WarehouseControlBlockEntity.class, 24);
        if (control == null) {
            ctx.getSource().sendFailure(Component.literal("no warehouse control nearby"));
            return 0;
        }
        control.refreshMembers();
        if (control.members().isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("no member storages"));
            return 0;
        }
        BlockPos first = control.members().get(0);
        if (level.getBlockEntity(first) instanceof com.dsh.awr.warehouse.WarehouseStorageBlockEntity storage) {
            var rest = storage.insert(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 32));
            AwrMod.LOGGER.info("[AWR-WH] fill {} with 32 iron_ingot, remainder={}", first.toShortString(), rest.getCount());
        }
        ctx.getSource().sendSuccess(() -> Component.literal("filled"), false);
        return 1;
    }

    private static int whCourierInfo(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
        java.util.List<com.dsh.awr.entity.AwrCourierEntity> list =
                level.getEntitiesOfClass(com.dsh.awr.entity.AwrCourierEntity.class,
                        new net.minecraft.world.phys.AABB(origin).inflate(96.0D));
        AwrMod.LOGGER.info("[AWR-WH] couriers={}", list.size());
        for (com.dsh.awr.entity.AwrCourierEntity courier : list) {
            AwrMod.LOGGER.info("[AWR-WH]   courier {} pos={} wh={} order={} target={} carrying={} goal={}",
                    courier.getUUID().toString().substring(0, 8),
                    courier.blockPosition(), courier.warehouse(),
                    courier.debugOrder(), courier.debugTarget(), courier.debugCarrying(),
                    courier.debugGoalRunning());
        }
        return list.size();
    }

    private static int whGui(CommandContext<CommandSourceStack> ctx, String which) {
        ServerLevel level = ctx.getSource().getLevel();
        ServerPlayer player = ctx.getSource().getPlayer() != null ? ctx.getSource().getPlayer() : firstPlayer(ctx.getSource());
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("[AWR] no player"));
            return 0;
        }
        BlockPos origin = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-24, -8, -24), origin.offset(24, 8, 24))) {
            BlockEntity be = level.getBlockEntity(pos);
            boolean hit = switch (which) {
                case "control" -> be instanceof com.dsh.awr.warehouse.WarehouseControlBlockEntity;
                case "store" -> be instanceof com.dsh.awr.warehouse.WarehouseStorageBlockEntity;
                case "terminal", "viewer" -> be instanceof com.dsh.awr.warehouse.WarehouseInterfaceBlockEntity terminal
                        && terminal.isViewer() == "viewer".equals(which);
                default -> false;
            };
            if (hit) {
                if (be instanceof com.dsh.awr.warehouse.WarehouseControlBlockEntity control) {
                    player.openMenu(control,
                            buf -> { buf.writeBlockPos(control.getBlockPos()); buf.writeVarInt(control.members().size()); });
                } else if (be instanceof com.dsh.awr.warehouse.WarehouseStorageBlockEntity storage) {
                    player.openMenu(storage,
                            buf -> { buf.writeBlockPos(storage.getBlockPos()); buf.writeVarInt(storage.getContainerSize()); });
                } else if (be instanceof com.dsh.awr.warehouse.WarehouseInterfaceBlockEntity terminal) {
                    player.openMenu(terminal,
                            buf -> { buf.writeBlockPos(terminal.getBlockPos());
                                     buf.writeVarInt((terminal.isViewer()
                                             ? com.dsh.awr.warehouse.WarehousePanelMenu.Mode.VIEWER
                                             : com.dsh.awr.warehouse.WarehousePanelMenu.Mode.INTERFACE).ordinal()); });
                }
                AwrMod.LOGGER.info("[AWR-WH] gui {} at {} menu={} slots={}",
                        which, pos, player.containerMenu.getClass().getSimpleName(), player.containerMenu.slots.size());
                return 1;
            }
        }
        ctx.getSource().sendFailure(Component.literal("[AWR] no " + which + " nearby"));
        return 0;
    }

    /** 在半径内找最近的某类方块实体（逐格扫，范围小够用）。 */
    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T findNear(
            ServerLevel level, BlockPos origin, Class<T> type, int radius) {
        T best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -8; dy <= 8; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    var be = level.getBlockEntity(p);
                    if (type.isInstance(be)) {
                        double d = p.distSqr(origin);
                        if (d < bestDist) {
                            bestDist = d;
                            best = type.cast(be);
                        }
                    }
                }
            }
        }
        return best;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());

        AwrMod.LOGGER.info("[AWR-CMD] blocks: kingdom_core={} test_worksite={}",
                AwrBlocks.KINGDOM_CORE.getId(), AwrBlocks.TEST_WORKSITE.getId());
        AwrMod.LOGGER.info("[AWR-CMD] items: kingdom_core={} test_worksite={} tab={}",
                AwrItems.KINGDOM_CORE.getId(), AwrItems.TEST_WORKSITE.getId(), AwrItems.TAB.getId());
        AwrMod.LOGGER.info("[AWR-CMD] block entities: {} / {}",
                AwrBlockEntities.KINGDOM_CORE.getId(), AwrBlockEntities.TEST_WORKSITE.getId());
        AwrMod.LOGGER.info("[AWR-CMD] menu: {}  maxActionsPerSecond={} ambientEnergyPerSecond={} actionCost={}",
                AwrMenus.KINGDOM_CORE.getId(),
                AwrConfig.WORKSITE_MAX_ACTIONS_PER_SECOND.get(),
                AwrConfig.WORKSITE_AMBIENT_ENERGY.get(),
                AwrConfig.WORKSITE_ACTION_COST.get());

        TerritoryManager manager = TerritoryManager.get(level);
        java.util.Collection<TerritoryClaim> claims = manager.all();
        AwrMod.LOGGER.info("[AWR-CMD] territory claims={}", claims.size());
        for (TerritoryClaim claim : claims) {
            AwrMod.LOGGER.info("[AWR-CMD]   claim core={} owner={} radius={} chunks={}",
                    claim.corePos(), claim.ownerName(), claim.radiusChunks(), claim.chunkCount());
        }

        BlockEntity be = level.getBlockEntity(pos.below());
        if (be instanceof WorksiteBlockEntity worksite) {
            AwrMod.LOGGER.info("[AWR-CMD] worksite under player: {}", worksite.describe());
        }

        src.sendSuccess(() -> Component.literal(String.format(
                "[AWR] 注册正常：2 方块 / 2 物品 / 1 菜单 / 1 页签；领土 %d 块", claims.size())), false);
        return 1;
    }

    private static int placeCore(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());
        BlockState state = AwrBlocks.KINGDOM_CORE.get().defaultBlockState();
        level.setBlock(pos, state, 3);
        // 用命令放置不会走 setPlacedBy，领地要手动补上（否则 claims 永远是 0）。
        ServerPlayer placer = src.getPlayer() != null ? src.getPlayer() : firstPlayer(src);
        if (AwrBlocks.KINGDOM_CORE.get() instanceof KingdomCoreBlock coreBlock) {
            coreBlock.setPlacedBy(level, pos, state, placer, new ItemStack(AwrItems.KINGDOM_CORE.get()));
        }
        AwrMod.LOGGER.info("[AWR-CMD] core placed at {} placer={} collideHeight=0.875", pos, placer == null ? "none" : placer.getName().getString());
        src.sendSuccess(() -> Component.literal("[AWR] 王国核心已放置于 " + pos.toShortString()), false);
        return 1;
    }

    /** 按名单下标打开某个 NPC 的背包（等价于在「NPC 名单」里点那一行）。 */
    private static int openNpc(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer() != null ? src.getPlayer() : firstPlayer(src);
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return 0;
        }
        BlockPos core = findNearestCore(player);
        if (core == null) {
            return 0;
        }
        if (!(level.getBlockEntity(core) instanceof com.dsh.awr.core.KingdomCoreBlockEntity be)) {
            return 0;
        }
        int index = IntegerArgumentType.getInteger(ctx, "index");
        be.refreshRoster(level);
        AwrMod.LOGGER.info("[AWR-CMD] opennpc index={} roster={}", index, be.rosterNpcs().size());
        be.openNpcInventory(player, index);
        AwrMod.LOGGER.info("[AWR-CMD] opennpc after: menu={}",
                player.containerMenu == null ? "null" : player.containerMenu.getClass().getSimpleName());
        return 1;
    }

    /** 让界面下次打开时停在某一页：0 概览 / 1 领地 / 2 NPC名单 / 3 工坊。 */
    private static int tab(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer() != null ? src.getPlayer() : firstPlayer(src);
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return 0;
        }
        BlockPos core = findNearestCore(player);
        if (core == null) {
            return 0;
        }
        if (!(level.getBlockEntity(core) instanceof com.dsh.awr.core.KingdomCoreBlockEntity be)) {
            return 0;
        }
        int index = IntegerArgumentType.getInteger(ctx, "index");
        be.setOpenTab(index);
        be.refreshRoster(level);
        AwrMod.LOGGER.info("[AWR-CMD] tab={} core={} roster={}/{}",
                index, core, be.rosterNpcs().size(), be.rosterSites().size());
        return 1;
    }

    /** 立刻扫一遍最近核心的领地，把名单打进日志（无头验证用）。 */
    private static int roster(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer() != null ? src.getPlayer() : firstPlayer(src);
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return 0;
        }
        BlockPos core = findNearestCore(player);
        if (core == null) {
            AwrMod.LOGGER.info("[AWR-CMD] roster 附近没有核心");
            return 0;
        }
        if (!(level.getBlockEntity(core) instanceof com.dsh.awr.core.KingdomCoreBlockEntity be)) {
            AwrMod.LOGGER.info("[AWR-CMD] roster 核心没有方块实体");
            return 0;
        }
        be.refreshRoster(level);
        AwrMod.LOGGER.info("[AWR-CMD] roster core={} radius={} npcs={} worksites={}",
                core, be.radiusChunks(), be.rosterNpcs().size(), be.rosterSites().size());
        int limit = 0;
        for (com.dsh.awr.core.NpcRoster.Entry e : be.rosterNpcs()) {
            if (limit++ >= 8) {
                break;
            }
            AwrMod.LOGGER.info("[AWR-CMD]   npc#{} {} kind={} hp={}/{} pos=({}, {}, {})",
                    limit - 1, e.name(), e.kind(), Math.round(e.hp()), Math.round(e.maxHp()),
                    (int) e.x(), (int) e.y(), (int) e.z());
        }
        limit = 0;
        for (com.dsh.awr.core.NpcRoster.Mark m : be.rosterSites()) {
            if (limit++ >= 8) {
                break;
            }
            AwrMod.LOGGER.info("[AWR-CMD]   site#{} kind={} pos={}", limit - 1, m.kind(), m.pos());
        }
        return 1;
    }

    /** 验证 3×3 保护的判据：把 (dx,dz) 偏移格当成"要放方块的位置"，看会不会被拦。 */
    private static int locktest(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer() != null ? src.getPlayer() : firstPlayer(src);
        if (player == null) {
            return 0;
        }
        int dx = IntegerArgumentType.getInteger(ctx, "dx");
        int dz = IntegerArgumentType.getInteger(ctx, "dz");
        BlockPos core = findNearestCore(player);
        if (core == null) {
            AwrMod.LOGGER.info("[AWR-CMD] locktest 附近没有核心");
            return 0;
        }
        BlockPos target = core.offset(dx, 0, dz);
        boolean isCore = com.dsh.awr.core.KingdomCoreBlock.isCoreCell(player.level(), target);
        boolean locked = !isCore && com.dsh.awr.core.KingdomCoreBlock.isLockedCell(player.level(), target);
        AwrMod.LOGGER.info("[AWR-CMD] locktest core={} target=({}, {}) isCore={} blocked={}",
                core, dx, dz, isCore, locked);
        return 1;
    }

    @Nullable
    private static BlockPos findNearestCore(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return null;
        }
        BlockPos origin = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-16, -8, -16), origin.offset(16, 8, 16))) {
            if (level.getBlockState(p).getBlock() instanceof com.dsh.awr.core.KingdomCoreBlock) {
                return p.immutable();
            }
        }
        return null;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        WorksiteBlockEntity worksite = nearestWorksite(src);
        if (worksite == null) {
            src.sendFailure(Component.literal("[AWR] 16 格内没有工作方块"));
            return 0;
        }
        AwrMod.LOGGER.info("[AWR-CMD] info {} energy={}/{} workers={} interval={} tick produced={}",
                worksite.describe(), worksite.energy(), worksite.capacity(), worksite.workers(),
                worksite.actionIntervalTicks(), worksite.produced());
        src.sendSuccess(() -> Component.literal(String.format("[AWR] %s 能量 %d/%d 工人 %d 已完成 %d",
                worksite.describe(), worksite.energy(), worksite.capacity(), worksite.workers(),
                worksite.produced())), false);
        return 1;
    }

    /** 打开最近一块王国核心的界面，并回读容器类型 —— 无人值守测试用来确认菜单真的能开。 */
    private static int openGui(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        ServerPlayer player = src.getPlayer() != null ? src.getPlayer() : firstPlayer(src);
        if (player == null) {
            src.sendFailure(Component.literal("[AWR] 没有玩家"));
            return 0;
        }
        BlockPos origin = player.blockPosition();
        int r = 32;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -8, -r), origin.offset(r, 8, r))) {
            if (level.getBlockEntity(pos) instanceof com.dsh.awr.core.KingdomCoreBlockEntity core) {
                player.openMenu(core, buf -> buf.writeBlockPos(core.getBlockPos()));
                AwrMod.LOGGER.info("[AWR-CMD] gui opened at {} menu={} slots={}",
                        core.getBlockPos(),
                        player.containerMenu.getClass().getSimpleName(),
                        player.containerMenu.slots.size());
                return 1;
            }
        }
        src.sendFailure(Component.literal("[AWR] 32 格内没有王国核心"));
        return 0;
    }

    /** 设置最近一块王国核心的领地半径（GUI 里 ± 按钮的服务端等价物，方便无头验证）。 */
    private static int radius(CommandContext<CommandSourceStack> ctx, int chunks) {
        CommandSourceStack src = ctx.getSource();
        // 如果 GUI 正开着，走「菜单按钮」那条真实链路（与玩家拖框/手填完全一致），
        // 免得命令自己绕开 clickMenuButton 导致拖框路径没被测到。
        if (src.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp
                && sp.containerMenu instanceof com.dsh.awr.core.KingdomCoreMenu menu
                && menu.clickMenuButton(sp, com.dsh.awr.core.KingdomCoreMenu.BUTTON_SET_RADIUS_BASE + chunks)) {
            AwrMod.LOGGER.info("[AWR-CMD] radius via menu button {} ok", chunks);
            src.sendSuccess(() -> Component.literal("[AWR] 领地半径（GUI 按钮链路）= " + chunks), false);
            return 1;
        }
        ServerLevel level = src.getLevel();
        BlockPos origin = BlockPos.containing(src.getPosition());
        int r = 32;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -8, -r), origin.offset(r, 8, r))) {
            if (level.getBlockEntity(pos) instanceof com.dsh.awr.core.KingdomCoreBlockEntity core) {
                boolean ok = TerritoryManager.get(level).setRadius(pos, chunks);
                com.dsh.awr.territory.TerritoryClaim claim = TerritoryManager.get(level).claimAt(pos);
                AwrMod.LOGGER.info("[AWR-CMD] radius set {} ok={} actual={} chunks={}",
                        chunks, ok, claim == null ? -1 : claim.radiusChunks(),
                        claim == null ? -1 : claim.chunkCount());
                core.setRadiusChunks(claim == null ? chunks : claim.radiusChunks());
                level.sendBlockUpdated(pos, core.getBlockState(), core.getBlockState(), 3);
                int finalR = claim == null ? chunks : claim.radiusChunks();
                src.sendSuccess(() -> Component.literal("[AWR] 领地半径 = " + finalR + " 区块"), false);
                return ok ? 1 : 0;
            }
        }
        src.sendFailure(Component.literal("[AWR] 32 格内没有王国核心"));
        return 0;
    }

    private static ServerPlayer firstPlayer(CommandSourceStack src) {
        var players = src.getServer().getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    private static int outpost(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());
        int half = tryHalf(ctx);
        long start = System.nanoTime();
        int placed = OutpostBuilder.build(level, pos, half);
        long ms = (System.nanoTime() - start) / 1_000_000L;
        AwrMod.LOGGER.info("[AWR-CMD] outpost built at {} half={} placed={} in {}ms", pos, half, placed, ms);
        src.sendSuccess(() -> Component.literal(String.format(
                "[AWR] 哨所已生成：中心 %s，半宽 %d，放置 %d 方块，耗时 %d ms",
                pos.toShortString(), half, placed, ms)), false);
        return 1;
    }

    private static int tryHalf(CommandContext<CommandSourceStack> ctx) {
        try {
            return IntegerArgumentType.getInteger(ctx, "half");
        } catch (IllegalArgumentException ex) {
            return OutpostBuilder.HALF;
        }
    }

    private static int placeWorksite(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());
        level.setBlock(pos, AwrBlocks.TEST_WORKSITE.get().defaultBlockState(), 3);
        BlockEntity be = level.getBlockEntity(pos);
        AwrMod.LOGGER.info("[AWR-CMD] worksite placed at {} be={}", pos, be == null ? "null" : be.getClass().getSimpleName());
        src.sendSuccess(() -> Component.literal("[AWR] 试验工坊已放置于 " + pos.toShortString()), false);
        return be instanceof WorksiteBlockEntity ? 1 : 0;
    }

    private static int charge(CommandContext<CommandSourceStack> ctx, int amount) {
        CommandSourceStack src = ctx.getSource();
        WorksiteBlockEntity worksite = nearestWorksite(src);
        if (worksite == null) {
            src.sendFailure(Component.literal("[AWR] 16 格内没有工作方块"));
            return 0;
        }
        worksite.addEnergy(amount);
        AwrMod.LOGGER.info("[AWR-CMD] charge {} -> energy={}/{}", amount, worksite.energy(), worksite.capacity());
        src.sendSuccess(() -> Component.literal(String.format("[AWR] 已注入 %d 能量，当前 %d/%d",
                amount, worksite.energy(), worksite.capacity())), false);
        return 1;
    }

    private static int workers(CommandContext<CommandSourceStack> ctx, int count) {
        CommandSourceStack src = ctx.getSource();
        WorksiteBlockEntity worksite = nearestWorksite(src);
        if (worksite == null) {
            src.sendFailure(Component.literal("[AWR] 16 格内没有工作方块"));
            return 0;
        }
        worksite.setWorkers(count);
        AwrMod.LOGGER.info("[AWR-CMD] workers={} -> interval={} tick ({}/s) multiplier={}",
                count, worksite.actionIntervalTicks(), 20.0D / worksite.actionIntervalTicks(),
                worksite.laborMultiplier());
        src.sendSuccess(() -> Component.literal(String.format(
                "[AWR] 工人 %d（倍率 %.2f），动作间隔 %d tick = %.1f 动作/秒",
                count, worksite.laborMultiplier(), worksite.actionIntervalTicks(),
                20.0D / worksite.actionIntervalTicks())), false);
        return 1;
    }

    private static WorksiteBlockEntity nearestWorksite(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        BlockPos origin = BlockPos.containing(src.getPosition());
        WorksiteBlockEntity best = null;
        double bestDist = Double.MAX_VALUE;
        int r = (int) Math.ceil(FIND_RADIUS);
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -4, -r), origin.offset(r, 4, r))) {
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof WorksiteBlockEntity worksite)) {
                continue;
            }
            double dist = origin.distSqr(pos);
            if (dist < bestDist) {
                bestDist = dist;
                best = worksite;
            }
        }
        return best;
    }

    @SuppressWarnings("unused")
    private static boolean isOp(ServerPlayer player) {
        return player.hasPermissions(2);
    }

    private AwrCommand() {
    }
}
