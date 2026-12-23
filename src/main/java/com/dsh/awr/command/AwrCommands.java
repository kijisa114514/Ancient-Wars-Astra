package com.dsh.awr.command;

import com.dsh.awr.AwrMod;
import com.dsh.awr.block.TownHallBlockEntity;
import com.dsh.awr.block.UnitStationBlockEntity;
import com.dsh.awr.worldgen.WorldgenData;
import com.dsh.awr.worldgen.WorldgenHandler;
import com.dsh.awr.worldgen.TownHandler;
import com.dsh.awr.worldgen.TownIndex;
import com.dsh.awr.worldgen.WorldgenIndex;
import com.dsh.awr.entity.FactionUnit;
import com.dsh.awr.entity.SiegeEngine;
import com.dsh.awr.garrison.GarrisonService;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = AwrMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class AwrCommands {
    private AwrCommands() {
    }

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("awr")
                .then(Commands.literal("stations")
                        .executes(ctx -> list(ctx.getSource(), 32))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 128))
                                .executes(ctx -> list(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius")))))
                .then(Commands.literal("station")
                        .executes(ctx -> info(ctx.getSource())))
                .then(Commands.literal("gen")
                        .then(Commands.literal("thornkeep").requires(s -> s.hasPermission(2))
                                .executes(ctx -> com.dsh.awr.worldgen.Thornkeep.place(ctx.getSource())))
                        .then(Commands.literal("repairConnections").requires(s -> s.hasPermission(2))
                                .executes(ctx -> com.dsh.awr.building.Connections.repair(ctx.getSource())))
                        .then(Commands.literal("restoreVehicles").requires(s -> s.hasPermission(2))
                                .executes(ctx -> com.dsh.awr.worldgen.VehicleSlots.restore(ctx.getSource())))
                        .then(Commands.literal("here").executes(ctx -> genHere(ctx.getSource())))
                        .then(Commands.literal("stats").executes(ctx -> genStats(ctx.getSource())))
                        .then(Commands.literal("pause").executes(ctx -> genPause(ctx.getSource())))
                        .then(Commands.literal("reset").executes(ctx -> genReset(ctx.getSource()))))
                .then(Commands.literal("npc")
                        .then(Commands.literal("spawn")
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .then(Commands.argument("role", StringArgumentType.word())
                                                .executes(ctx -> npcSpawn(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "faction"),
                                                        StringArgumentType.getString(ctx, "role"))))))
                        .then(Commands.literal("clear").executes(ctx -> npcClear(ctx.getSource()))))
                .then(Commands.literal("drive").requires(source->source.hasPermission(2))
                        .then(Commands.argument("vehicle",net.minecraft.commands.arguments.EntityArgument.entity())
                        .then(Commands.argument("destination",BlockPosArgument.blockPos()).executes(ctx->{
                            var e=net.minecraft.commands.arguments.EntityArgument.getEntity(ctx,"vehicle");
                            if(e instanceof SiegeEngine v && v.driveTo(BlockPosArgument.getLoadedBlockPos(ctx,"destination")))return 1;
                            ctx.getSource().sendFailure(net.minecraft.network.chat.Component.literal("No route or no NPC operator"));
                            return 0;
                        }))))
                .then(Commands.literal("siege")
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests((ctx,b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(SiegeEngine.Type.values()).map(t->t.id),b))
                                .executes(ctx -> siegeSpawn(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "type")))))
                .then(Commands.literal("combat")
                        .then(Commands.literal("status").executes(ctx -> combatStatus(ctx.getSource())))
                        .then(Commands.literal("swing").executes(ctx -> combatSwing(ctx.getSource())))
                        .then(Commands.literal("friendly").executes(ctx -> combatFriendly(ctx.getSource())))
                        .then(Commands.literal("axe").executes(ctx -> combatAxe(ctx.getSource())))
                        .then(Commands.literal("crewdamage").executes(ctx -> combatCrewDamage(ctx.getSource())))
                        .then(Commands.literal("gui").executes(ctx -> combatGui(ctx.getSource())))
                        .then(Commands.literal("mount").executes(ctx -> combatMount(ctx.getSource())))
                        .then(Commands.literal("fire").executes(ctx -> combatFire(ctx.getSource())))
                        .then(Commands.literal("archery")
                                .then(Commands.argument("distance", IntegerArgumentType.integer(5, 40))
                                        .executes(ctx -> combatArchery(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "distance"))))))
                .then(Commands.literal("town")
                        .then(Commands.literal("here")
                                .executes(ctx -> townHere(ctx.getSource(), "", false))
                                .then(Commands.argument("name", StringArgumentType.string())
                                        .executes(ctx -> townHere(ctx.getSource(), StringArgumentType.getString(ctx, "name"), false))))
                        .then(Commands.literal("force")
                                .then(Commands.argument("name", StringArgumentType.string())
                                        .executes(ctx -> townHere(ctx.getSource(), StringArgumentType.getString(ctx, "name"), true))))
                        .then(Commands.literal("stats").executes(ctx -> townStats(ctx.getSource())))
                        .then(Commands.literal("try").executes(ctx -> townTry(ctx.getSource())))
                        .then(Commands.literal("hall").executes(ctx -> townHallInfo(ctx.getSource())))
                        .then(Commands.literal("candidate").executes(ctx -> townCandidate(ctx.getSource())))
                        .then(Commands.literal("candidates")
                                .executes(ctx -> townCandidates(ctx.getSource(), 1))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 8))
                                        .executes(ctx -> townCandidates(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"))))))
                .then(Commands.literal("probe")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(ctx -> probe(ctx.getSource(), BlockPosArgument.getLoadedBlockPos(ctx, "pos"))))));
    }

    private static int list(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());
        int found = 0;
        int active = 0;
        int nonNull = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -16, -radius), center.offset(radius, 16, radius))) {
            var be = level.getBlockEntity(pos);
            if (be != null) nonNull++;
            if (be instanceof UnitStationBlockEntity station) {
                found++;
                if (station.active()) active++;
                if (found <= 40) {
                    BlockPos immutable = pos.immutable();
                    source.sendSuccess(() -> Component.literal(
                            "[station] " + immutable.toShortString()
                                    + " faction=" + station.faction()
                                    + " role=" + station.role()
                                    + " range=" + station.playerRange()
                                    + " active=" + station.active()), false);
                }
            }
        }
        final int total = found;
        final int act = active;
        final int nn = nonNull;
        source.sendSuccess(() -> Component.literal("stations=" + total + " active=" + act + " radius=" + radius
                + " center=" + center.toShortString() + " nonNullBE=" + nn), false);
        return total;
    }

    private static int genHere(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            ChunkPos cp = new ChunkPos(player.blockPosition());
            WorldgenIndex.Entry entry = WorldgenHandler.tryPlace(source.getLevel(), cp, true);
            if (entry == null) {
                source.sendFailure(Component.literal("worldgen: no structure placed (biome/template)"));
                return 0;
            }
            source.sendSuccess(() -> Component.literal("worldgen: placed " + entry.id() + " at chunk " + cp), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("worldgen: " + e.getMessage()));
            return 0;
        }
    }

    private static int townHere(CommandSourceStack source, String name, boolean ignoreBiome) {
        try {
            TownIndex.Town forced = null;
            if (!name.isBlank()) {
                forced = TownIndex.all().stream()
                        .filter(t -> t.name().equalsIgnoreCase(name))
                        .findFirst().orElse(null);
                if (forced == null) {
                    source.sendFailure(Component.literal("town: unknown template " + name));
                    return 0;
                }
            }
            ServerPlayer player = source.getPlayerOrException();
            ChunkPos cp = new ChunkPos(player.blockPosition());
            TownIndex.Town town = TownHandler.tryTown(source.getLevel(), cp, true, forced, ignoreBiome);
            if (town == null) {
                source.sendFailure(Component.literal("town: nothing placed reason="
                        + com.dsh.awr.worldgen.TownPlacement.lastReason));
                return 0;
            }
            source.sendSuccess(() -> Component.literal("town: placed " + town.name() + " at chunk " + cp), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("town: " + e.getMessage()));
            return 0;
        }
    }

    private static int townStats(CommandSourceStack source) {
        WorldgenData data = WorldgenData.get(source.getLevel());
        source.sendSuccess(() -> Component.literal("towns: templates=" + TownIndex.all().size()
                + " sites=" + data.townCount()
                + " chance=" + com.dsh.awr.worldgen.WorldgenSettings.townGenerationChance()
                + " minDistance=" + com.dsh.awr.worldgen.WorldgenSettings.townClosestDistance()
                + " maxChunks=" + com.dsh.awr.worldgen.TownPlacement.MAX_SIZE), false);
        return data.townCount();
    }

    private static int npcSpawn(CommandSourceStack source, String faction, String role) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            FactionUnit unit = AwrMod.FACTION_UNIT.get().create(source.getLevel());
            if (unit == null) {
                source.sendFailure(Component.literal("npc: create failed"));
                return 0;
            }
            BlockPos pos = player.blockPosition().relative(player.getDirection(), 3);
            int y = source.getLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    pos.getX(), pos.getZ());
            unit.moveTo(pos.getX() + 0.5D, y, pos.getZ() + 0.5D,
                    player.getYRot(), 0.0F);
            unit.configure(faction, role, "", new BlockPos(pos.getX(), y, pos.getZ()), null);
            source.getLevel().addFreshEntity(unit);
            if (unit.isCavalryRole()) {
                unit.mountCavalry(source.getLevel());
            }
            source.sendSuccess(() -> Component.literal("npc: spawned " + faction + " / " + role), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("npc: " + e.getMessage()));
            return 0;
        }
    }

    private static int npcClear(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            int removed = GarrisonService.clearNear(source.getLevel(), player.blockPosition(), 96);
            source.sendSuccess(() -> Component.literal("npc: removed " + removed), false);
            return removed;
        } catch (Exception e) {
            source.sendFailure(Component.literal("npc: " + e.getMessage()));
            return 0;
        }
    }

    private static int siegeSpawn(CommandSourceStack source, String typeId) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            SiegeEngine engine = AwrMod.SIEGE_ENGINE.get().create(source.getLevel());
            if (engine == null) {
                source.sendFailure(Component.literal("siege: create failed"));
                return 0;
            }
            SiegeEngine.Type type = SiegeEngine.Type.parse(typeId);
            if (type==null) { source.sendFailure(Component.literal("Unknown vehicle "+typeId)); return 0; }
            BlockPos pos = player.blockPosition().relative(player.getDirection(), 4);
            int y = source.getLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    pos.getX(), pos.getZ());
            engine.setEngineType(type);
            engine.setFaction("player");
            engine.moveTo(pos.getX() + 0.5D, y, pos.getZ() + 0.5D,
                    player.getYRot(), 0.0F);
            source.getLevel().addFreshEntity(engine);
            FactionUnit crew = type.cargo ? null : AwrMod.FACTION_UNIT.get().create(source.getLevel());
            if (crew != null) {
                crew.moveTo(engine.getX(), engine.getY(), engine.getZ(), player.getYRot(), 0.0F);
                crew.configure("player", "engineer", "", engine.blockPosition(), null);
                source.getLevel().addFreshEntity(crew);
                crew.startRiding(engine, true);
            }
            int crewId = crew == null ? -1 : crew.getId();
            source.sendSuccess(() -> Component.literal(
                    "siege: spawned " + type.id + " crew=" + crewId), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("siege: " + e.getMessage()));
            return 0;
        }
    }

    private static int townTry(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            ChunkPos cp = new ChunkPos(player.blockPosition());
            TownIndex.Town town = TownHandler.tryTown(source.getLevel(), cp, false, null);
            if (town == null) {
                source.sendFailure(Component.literal("town try: rejected at " + cp
                        + " reason=" + com.dsh.awr.worldgen.TownPlacement.lastReason));
                return 0;
            }
            source.sendSuccess(() -> Component.literal("town try: queued " + town.name()), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("town try: " + e.getMessage()));
            return 0;
        }
    }

    private static int townCandidate(CommandSourceStack source) {
        ChunkPos cp = new ChunkPos(BlockPos.containing(source.getPosition()));
        ServerLevel level = source.getLevel();
        String biome = biomeAt(level, cp.getMiddleBlockX(), level.getSeaLevel() + 8, cp.getMiddleBlockZ());
        TownIndex.Town town = TownIndex.pick(RandomSource.create(0L), biome);
        AwrMod.LOGGER.info("[AWR-TOWNS] chunk {},{} blocks {},{} biome={} town={}",
                cp.x, cp.z, cp.getMiddleBlockX(), cp.getMiddleBlockZ(), biome, town == null ? "-" : town.name());
        source.sendSuccess(() -> Component.literal("town chunk: " + cp
                + " center=" + cp.getMiddleBlockX() + "," + cp.getMiddleBlockZ()
                + " biome=" + biome + " town=" + (town == null ? "-" : town.name())), false);
        return 1;
    }

    /**
     * Dev helper for verifying natural generation: prints (to chat + server log) the town candidate
     * of every region in a (2r+1)^2 square around the player, together with the biome at that spot.
     * Biome lookup goes through the noise biome source, so it does not load or generate chunks.
     */
    private static int townCandidates(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        ChunkPos here = new ChunkPos(BlockPos.containing(source.getPosition()));
        int y = level.getSeaLevel() + 8;
        int good = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos cp = new ChunkPos(here.x + dx, here.z + dz);
                int bx = cp.getMiddleBlockX();
                int bz = cp.getMiddleBlockZ();
                String biome = biomeAt(level, bx, y, bz);
                TownIndex.Town town = TownIndex.pick(RandomSource.create(0L), biome);
                if (town != null) good++;
                AwrMod.LOGGER.info("[AWR-TOWNS] chunk {},{} blocks {},{} biome={} town={}",
                        cp.x, cp.z, bx, bz, biome, town == null ? "-" : town.name());
            }
        }
        int total = (radius * 2 + 1) * (radius * 2 + 1);
        int capable = good;
        source.sendSuccess(() -> Component.literal("scanned " + total + " chunks around "
                + here.x + "," + here.z
                + ": " + capable + " with a town-capable candidate (full list in server log)"), false);
        return capable;
    }

    private static String biomeAt(ServerLevel level, int x, int y, int z) {
        var holder = level.getBiome(new BlockPos(x, y, z));
        return holder.unwrapKey().map(key -> key.location().toString()).orElse("");
    }

    private static int townHallInfo(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            BlockHitResult hit = (BlockHitResult) player.pick(8.0D, 0.0F, false);
            if (hit.getType() != HitResult.Type.BLOCK) {
                source.sendFailure(Component.literal("town: look at a town_hall block"));
                return 0;
            }
            if (source.getLevel().getBlockEntity(hit.getBlockPos()) instanceof TownHallBlockEntity hall) {
                source.sendSuccess(() -> Component.literal("hall " + hit.getBlockPos().toShortString()
                        + " town=" + hall.townName()
                        + " faction=" + hall.faction()
                        + " cell=" + hall.cell()
                        + " wallR=" + hall.wallR()
                        + " walls=" + hall.wallCount()
                        + " center=" + hall.center().toShortString()), false);
                return 1;
            }
            source.sendFailure(Component.literal("town: not a town_hall"));
            return 0;
        } catch (Exception e) {
            source.sendFailure(Component.literal("town: " + e.getMessage()));
            return 0;
        }
    }

    private static int genStats(CommandSourceStack source) {
        int n = WorldgenData.get(source.getLevel()).count();
        source.sendSuccess(() -> Component.literal("worldgen: sites=" + n
                + " entries=" + WorldgenIndex.size()
                + " factions=" + WorldgenIndex.factionCount()
                + " chance=" + com.dsh.awr.worldgen.WorldgenSettings.randomGenerationChance()
                + " spawnProtection=" + com.dsh.awr.worldgen.WorldgenSettings.spawnProtectionRange()
                + " territories=" + WorldgenData.get(source.getLevel()).territoryIds().size()), false);
        return n;
    }

    private static int genReset(CommandSourceStack source) {
        WorldgenData.get(source.getLevel()).clear();
        source.sendSuccess(() -> Component.literal("worldgen: sites cleared"), false);
        return 1;
    }

    private static int genPause(CommandSourceStack source) {
        boolean paused = WorldgenHandler.togglePaused();
        source.sendSuccess(() -> Component.literal("worldgen: natural generation "
                + (paused ? "PAUSED" : "RESUMED")), false);
        return paused ? 1 : 0;
    }

    private static int probe(CommandSourceStack source, BlockPos pos) {
        BlockEntity be = source.getLevel().getBlockEntity(pos);
        String msg = be == null ? "be=null" : ("be=" + be.getClass().getName()
                + " instanceof=" + (be instanceof UnitStationBlockEntity)
                + " typeEq=" + (be.getType() == AwrMod.UNIT_STATION_BE.get()));
        source.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private static int combatStatus(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());
        StringBuilder sb = new StringBuilder("combat@").append(center.toShortString());
        int units = 0;
        for (FactionUnit unit : level.getEntitiesOfClass(FactionUnit.class,
                new net.minecraft.world.phys.AABB(center).inflate(32.0D))) {
            LivingEntity target = unit.getTarget();
            sb.append("\n unit#").append(unit.getId())
                    .append(" f=").append(unit.getFaction())
                    .append(" r=").append(unit.getRole())
                    .append(" hp=").append(String.format(java.util.Locale.ROOT, "%.1f", unit.getHealth()))
                    .append(" shield=").append(unit.isShielding())
                    .append(" mounted=").append(unit.isCavalryMounted())
                    .append(" vehicle=").append(unit.getVehicle() == null ? "none" : unit.getVehicle().getType().toShortString())
                    .append(" target=").append(target == null ? "none" : target.getName().getString())
                    .append(" dist=").append(target == null ? "-" :
                            String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(unit.distanceToSqr(target))));
            units++;
        }
        for (SiegeEngine engine : level.getEntitiesOfClass(SiegeEngine.class,
                new net.minecraft.world.phys.AABB(center).inflate(32.0D))) {
            LivingEntity target = engine.getTarget();
            sb.append("\n siege#").append(engine.getId())
                    .append(" type=").append(engine.getEngineType().id)
                    .append(" f=").append(engine.getFaction())
                    .append(" crew=").append(engine.getController() == null ? "none" : engine.getController().getId())
                    .append(" operator=").append(engine.getOperator() == null ? "none" : engine.getOperator().getName().getString())
                    .append(" hp=").append(String.format(java.util.Locale.ROOT, "%.1f", engine.getHealth()))
                    .append(" target=").append(target == null ? "none" : target.getName().getString())
                    .append(" dist=").append(target == null ? "-" :
                            String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(engine.distanceToSqr(target))));
            units++;
        }
        sb.append("\n total=").append(units);
        String text = sb.toString();
        source.sendSuccess(() -> Component.literal(text), false);
        return units;
    }

    private static int combatSwing(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            player.swing(InteractionHand.MAIN_HAND, true);
            source.sendSuccess(() -> Component.literal("combat: swing"), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("combat: " + e.getMessage()));
            return 0;
        }
    }

    /** 合成一次“同势力互砍”，验证 AW2 canBeAttackedBy 的免伤是否生效。 */
    private static int combatFriendly(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());
        var units = level.getEntitiesOfClass(FactionUnit.class,
                new net.minecraft.world.phys.AABB(center).inflate(32.0D));
        for (int i = 0; i < units.size(); i++) {
            for (int j = 0; j < units.size(); j++) {
                if (i == j) continue;
                FactionUnit victim = units.get(i);
                FactionUnit attacker = units.get(j);
                if (!victim.getFaction().equalsIgnoreCase(attacker.getFaction())) continue;
                float before = victim.getHealth();
                boolean damaged = victim.hurt(level.damageSources().mobAttack(attacker), 5.0F);
                String msg = "friendly: victim#" + victim.getId() + " attacker#" + attacker.getId()
                        + " faction=" + victim.getFaction()
                        + " damaged=" + damaged
                        + " hp=" + before + "->" + victim.getHealth();
                source.sendSuccess(() -> Component.literal(msg), false);
                return damaged ? 0 : 1;
            }
        }
        source.sendFailure(Component.literal("friendly: need two same-faction units"));
        return 0;
    }

    /** 合成“举盾 → 剑击被挡 → 斧击破盾”，用敌对势力单位当攻击者（创造玩家打不出伤害）。 */
    private static int combatAxe(CommandSourceStack source) {
        try {
            source.getPlayerOrException();
            ServerLevel level = source.getLevel();
            BlockPos center = BlockPos.containing(source.getPosition());
            var units = level.getEntitiesOfClass(FactionUnit.class,
                    new net.minecraft.world.phys.AABB(center).inflate(16.0D));
            FactionUnit unit = units.stream()
                    .filter(u -> u.getOffhandItem().getItem() == Items.SHIELD)
                    .findFirst().orElse(null);
            if (unit == null) {
                source.sendFailure(Component.literal("axe: no shielded unit within 16"));
                return 0;
            }
            FactionUnit attacker = units.stream()
                    .filter(u -> u != unit && !u.getFaction().equalsIgnoreCase(unit.getFaction()))
                    .findFirst().orElse(null);
            if (attacker == null) {
                source.sendFailure(Component.literal("axe: need an enemy attacker within 16"));
                return 0;
            }
            ItemStack old = attacker.getMainHandItem().copy();
            unit.setShielding(true);
            float before = unit.getHealth();
            attacker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                    new ItemStack(Items.IRON_SWORD));
            unit.invulnerableTime = 0;
            boolean blocked = unit.hurt(level.damageSources().mobAttack(attacker), 5.0F);
            float afterBlock = unit.getHealth();

            attacker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                    new ItemStack(Items.IRON_AXE));
            unit.invulnerableTime = 0;
            boolean axeHit = unit.hurt(level.damageSources().mobAttack(attacker), 5.0F);
            float afterAxe = unit.getHealth();
            attacker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, old);

            unit.invulnerableTime = 0;
            boolean afterAxeBlocked = unit.hurt(level.damageSources().mobAttack(attacker), 5.0F);
            float afterSecond = unit.getHealth();

            String msg = "axe: unit#" + unit.getId()
                    + " swordBlocked=" + blocked + " hp=" + before + "->" + afterBlock
                    + " axeHit=" + axeHit + " hp=" + afterBlock + "->" + afterAxe
                    + " postAxeBlocked=" + afterAxeBlocked + " hp=" + afterAxe + "->" + afterSecond
                    + " shield=" + unit.isShielding();
            source.sendSuccess(() -> Component.literal(msg), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("axe: " + e.getMessage()));
            return 0;
        }
    }

    /** 固定距离的弓手打 NoAI 木桩，用于量射速（日志时间戳）与弹道。 */
    private static int combatArchery(CommandSourceStack source, int distance) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            ServerLevel level = source.getLevel();
            BlockPos base = player.blockPosition();

            FactionUnit dummy = AwrMod.FACTION_UNIT.get().create(level);
            FactionUnit archer = AwrMod.FACTION_UNIT.get().create(level);
            if (dummy == null || archer == null) {
                source.sendFailure(Component.literal("archery: create failed"));
                return 0;
            }
            dummy.moveTo(base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D, 0.0F, 0.0F);
            dummy.configure("sarkonid", "soldier", "", dummy.blockPosition(), null);
            dummy.setNoAi(true);
            level.addFreshEntity(dummy);

            archer.moveTo(base.getX() + distance + 0.5D, base.getY(),
                    base.getZ() + 0.5D, 270.0F, 0.0F);
            archer.configure("empire", "archer", "", archer.blockPosition(), null);
            level.addFreshEntity(archer);

            String msg = "archery: archer#" + archer.getId() + " dummy#" + dummy.getId()
                    + " dist=" + distance;
            source.sendSuccess(() -> Component.literal(msg), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("archery: " + e.getMessage()));
            return 0;
        }
    }

    /** 用一支“玩家箭”打最近的有乘员车体，验证 AW2X 的 35% 乘员承伤。 */
    private static int combatCrewDamage(CommandSourceStack source) {
        try {
            ServerLevel level = source.getLevel();
            BlockPos center = BlockPos.containing(source.getPosition());
            SiegeEngine engine = level.getEntitiesOfClass(SiegeEngine.class,
                            new net.minecraft.world.phys.AABB(center).inflate(16.0D))
                    .stream().filter(e -> e.getController() != null).findFirst().orElse(null);
            if (engine == null || engine.getController() == null) {
                source.sendFailure(Component.literal("crewdamage: no crewed vehicle within 16"));
                return 0;
            }
            FactionUnit crew = engine.getController();
            float vehicleBefore = engine.getHealth();
            float crewBefore = crew.getHealth();
            Arrow arrow = new Arrow(level, crew, new ItemStack(Items.ARROW), null);
            net.minecraft.world.entity.Entity attacker = source.getEntity();
            if (attacker instanceof ServerPlayer p && (p.isCreative() || p.isSpectator())) {
                attacker = null; // 创造玩家打不出伤害；测试用无主箭验证乘员承伤
            }
            boolean damaged = engine.hurt(level.damageSources().arrow(arrow, attacker), 20.0F);
            String msg = "crewdamage: vehicle#" + engine.getId()
                    + " hp=" + vehicleBefore + "->" + engine.getHealth()
                    + " crew#" + crew.getId()
                    + " hp=" + crewBefore + "->" + crew.getHealth()
                    + " damaged=" + damaged;
            source.sendSuccess(() -> Component.literal(msg), false);
            return damaged ? 1 : 0;
        } catch (Exception e) {
            source.sendFailure(Component.literal("crewdamage: " + e.getMessage()));
            return 0;
        }
    }

    private static SiegeEngine nearestSiege(CommandSourceStack source, double radius) {
        BlockPos center = BlockPos.containing(source.getPosition());
        return source.getLevel().getEntitiesOfClass(SiegeEngine.class,
                        new net.minecraft.world.phys.AABB(center).inflate(radius))
                .stream().findFirst().orElse(null);
    }

    private static int combatGui(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            SiegeEngine engine = nearestSiege(source, 16.0D);
            if (engine == null) {
                source.sendFailure(Component.literal("gui: no siege engine within 16"));
                return 0;
            }
            engine.interact(player, InteractionHand.MAIN_HAND);
            source.sendSuccess(() -> Component.literal("gui: opened engine#" + engine.getId()), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("gui: " + e.getMessage()));
            return 0;
        }
    }

    private static int combatMount(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            SiegeEngine engine = nearestSiege(source, 16.0D);
            if (engine == null || !engine.board(player)) {
                source.sendFailure(Component.literal("mount: no free siege engine within 16"));
                return 0;
            }

            source.sendSuccess(() -> Component.literal("mount: riding engine#" + engine.getId()), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("mount: " + e.getMessage()));
            return 0;
        }
    }

    private static int combatFire(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            SiegeEngine engine = nearestSiege(source, 16.0D);
            if (engine == null) {
                source.sendFailure(Component.literal("fire: no siege engine within 16"));
                return 0;
            }
            boolean fired = engine.playerFire(player);
            source.sendSuccess(() -> Component.literal("fire: engine#" + engine.getId() + " fired=" + fired), false);
            return fired ? 1 : 0;
        } catch (Exception e) {
            source.sendFailure(Component.literal("fire: " + e.getMessage()));
            return 0;
        }
    }

    private static int info(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.literal("player only"));
            return 0;
        }
        BlockHitResult hit = (BlockHitResult) player.pick(8.0D, 0.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendFailure(Component.literal("look at a station block"));
            return 0;
        }
        if (source.getLevel().getBlockEntity(hit.getBlockPos()) instanceof UnitStationBlockEntity station) {
            source.sendSuccess(() -> Component.literal(
                    "station " + hit.getBlockPos().toShortString()
                            + " faction=" + station.faction()
                            + " role=" + station.role()
                            + " legacy=" + station.legacyEntity()
                            + " mainhand=" + station.mainhand()
                            + " range=" + station.playerRange()
                            + " delay=" + station.spawnDelay()
                            + " active=" + station.active()), false);
            return 1;
        }
        source.sendFailure(Component.literal("not a station"));
        return 0;
    }
}
