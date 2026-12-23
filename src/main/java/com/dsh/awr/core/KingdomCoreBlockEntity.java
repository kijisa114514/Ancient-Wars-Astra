package com.dsh.awr.core;

import com.dsh.awr.AwrConfig;
import com.dsh.awr.entity.AwrEntities;
import com.dsh.awr.entity.AwrWorkerEntity;
import com.dsh.awr.registry.AwrBlockEntities;
import com.dsh.awr.territory.TerritoryClaim;
import com.dsh.awr.territory.TerritoryManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 王国核心的数据：领主、领地半径。
 *
 * <p>领地本身存在 {@link TerritoryManager}（服务端权威），这里只保留显示与操作所需的镜像，
 * 每隔 2 秒从管理器刷新一次，避免两份数据打架。</p>
 */
public class KingdomCoreBlockEntity extends BlockEntity implements MenuProvider {

    private UUID owner = new UUID(0L, 0L);
    private String ownerName = "";
    private int radiusChunks = 1;
    /** 客户端地图缩放档位：0 = 1 格/像素，1 = 2 格/像素，2 = 4 格/像素。 */
    public final com.dsh.awr.entity.Invasion invasion=new com.dsh.awr.entity.Invasion();
    @Override public void setRemoved(){invasion.hide();super.setRemoved();}
    public net.minecraft.nbt.CompoundTag orders=new net.minecraft.nbt.CompoundTag();
    public final ColonySupply supply=new ColonySupply();
    public final Legion legion=new Legion();
    public final Outfits outfits=new Outfits();
    private int mapZoom;

    /** 最近一次扫描结果（服务端权威，客户端那份靠包同步）。 */
    private List<NpcRoster.Entry> rosterNpcs = List.of();
    private List<NpcRoster.Mark> rosterSites = List.of();
    private long rosterScannedAt = Long.MIN_VALUE;
    /** 打开界面时要停在哪一页（调试/快捷入口用，正常是 0）。 */
    private int openTab;

    public KingdomCoreBlockEntity(BlockPos pos, BlockState state) {
        super(AwrBlockEntities.KINGDOM_CORE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, KingdomCoreBlockEntity core) {
        if(level instanceof ServerLevel sl){
            core.invasion.tick(sl,core);
            if(sl.getGameTime()%20==0)core.supply.tick(sl,core);
        }
        if (level.isClientSide() || level.getGameTime() % 40L != 0L) {
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            TerritoryClaim claim = TerritoryManager.get(serverLevel).claimAt(pos);
            if (claim != null && claim.radiusChunks() != core.radiusChunks) {
                core.radiusChunks = claim.radiusChunks();
                core.setChanged();
                level.sendBlockUpdated(pos, state, state, 3);
            }
            core.refreshRoster(serverLevel);
        }
    }

    /** 重新扫一遍领地里的我方 NPC 与工作方块，并把结果推给正开着这个界面的人。 */
    public void refreshRoster(ServerLevel level) {
        if (owner.equals(new UUID(0L, 0L))) {
            return;
        }
        rosterNpcs = NpcRoster.scanNpcs(level, worldPosition, radiusChunks, owner);
        rosterSites = NpcRoster.scanWorksites(level, worldPosition, radiusChunks);
        outfits.schedule(level,this);
        rosterScannedAt = level.getGameTime();
        String payload = NpcRoster.encode(rosterNpcs, rosterSites);
        for (ServerPlayer player : level.players()) {
            if (player.containerMenu instanceof KingdomCoreMenu menu && menu.corePos().equals(worldPosition)) {
                if(isOwner(player))com.dsh.awr.network.KitPacket.send(this,player,"");
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
                        player,
                        new com.dsh.awr.network.S2CRosterPacket(worldPosition, openTab, payload));
            }
        }
    }

    public void setOpenTab(int tab) {
        this.openTab = Math.max(0, Math.min(3, tab));
    }

    public int openTab() {
        return openTab;
    }

    public List<NpcRoster.Entry> rosterNpcs() {
        return rosterNpcs;
    }

    public List<NpcRoster.Mark> rosterSites() {
        return rosterSites;
    }

    public long rosterScannedAt() {
        return rosterScannedAt;
    }

    /**
     * 打开名单里第 {@code index} 个 NPC 的背包。
     *
     * <p>先按当前快照取 UUID，再让桥接层去开 —— 下标越界就忽略（防刷包）。</p>
     */
    public void openNpcInventory(ServerPlayer player, int index) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!isOwner(player)) {
            player.displayClientMessage(Component.translatable("gui.awr.core.denied"), true);
            return;
        }
        if (index < 0 || index >= rosterNpcs.size()) {
            if (rosterNpcs.isEmpty() || rosterScannedAt == Long.MIN_VALUE) {
                refreshRoster(serverLevel);
            }
            if (index < 0 || index >= rosterNpcs.size()) {
                return;
            }
        }
        UUID npcId = rosterNpcs.get(index).id();
        var entity=serverLevel.getEntity(npcId);
        boolean opened=entity instanceof net.minecraft.world.entity.Mob m&&Outfits.belongs(m,this);
        if(opened)player.displayClientMessage(entity.getDisplayName().copy().append(" · "+entity.blockPosition().toShortString()),true);
        if (!opened) {
            player.displayClientMessage(Component.translatable("gui.awr.core.npc_gone"), true);
        }
    }


    // ------------------------------------------------------------------ 工人

    public java.util.UUID hireWorker(ServerPlayer player) {
        return Recruitment.hire(this,player,0,null);
    }

    public void assignWorker(ServerPlayer player, BlockPos site, java.util.UUID workerId) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!isOwner(player)) {
            player.displayClientMessage(Component.translatable("gui.awr.core.denied"), true);
            return;
        }
        if (Math.abs((site.getX()>>4)-(worldPosition.getX()>>4))>radiusChunks()
            || Math.abs((site.getZ()>>4)-(worldPosition.getZ()>>4))>radiusChunks() || !serverLevel.hasChunkAt(site)) return;
        if (!(serverLevel.getBlockEntity(site) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity worksite)) {
            player.displayClientMessage(Component.translatable("gui.awr.core.assign.not_site"), true);
            return;
        }
        // 先按 UUID 直查：addFreshEntity 之后的同一 tick 里，AABB 空间索引可能还看不到它
        AwrWorkerEntity worker = null;
        net.minecraft.world.entity.Entity byId = serverLevel.getEntities().get(workerId);
        if (byId instanceof AwrWorkerEntity found && found.isAlive()) {
            worker = found;
        }
        if (worker == null) {
            java.util.List<AwrWorkerEntity> candidates = serverLevel.getEntitiesOfClass(AwrWorkerEntity.class,
                    new net.minecraft.world.phys.AABB(worldPosition).inflate(256.0D));
            com.dsh.awr.AwrMod.LOGGER.info("[AWR-CORE] assign lookup fallback candidates={} want={}",
                    candidates.size(), workerId);
            for (AwrWorkerEntity candidate : candidates) {
                if (candidate.isAlive() && candidate.getUUID().equals(workerId)) {
                    worker = candidate;
                    break;
                }
            }
        }
        if (worker == null) {
            com.dsh.awr.AwrMod.LOGGER.info("[AWR-CORE] assign failed: worker not found {}", workerId);
            player.displayClientMessage(Component.translatable("gui.awr.core.npc_gone"), true);
            return;
        }
        if (!worker.ownerId().filter(player.getUUID()::equals).isPresent()) return;
        if (!worker.isBoundTo(worldPosition)||!worker.canWork(worksite)) {
            com.dsh.awr.AwrMod.LOGGER.info("[AWR-CORE] worker unavailable or tool mismatch {}", workerId);
            player.displayClientMessage(Component.literal("请确认工人空闲，主手需要"+AwrWorkerEntity.required(worksite)), true);
            return;
        }
        // 一个方块最多站 maxWorkersPerSite 个工人（换人的情况放行）
        int atSite = worksite.workerCount(serverLevel);
        boolean alreadyHere = site.equals(worker.assignedSite());
        int limit = com.dsh.awr.AwrConfig.WORKSITE_MAX_WORKERS.get();
        if (!alreadyHere && atSite >= limit) {
            com.dsh.awr.AwrMod.LOGGER.info("[AWR-CORE] assign rejected: site full {}/{}", atSite, limit);
            player.displayClientMessage(Component.translatable("gui.awr.core.assign.full", limit), true);
            return;
        }
        com.dsh.awr.AwrMod.LOGGER.info("[AWR-CORE] assign ok worker={} -> site={} atSite={}/{}",
                worker.getUUID(), site, atSite, limit);
        // 由生产建筑统一执行工作间隔，避免反复指派跳过冷却。
        worker.assignTo(site);
        player.displayClientMessage(Component.translatable("gui.awr.core.assign.done",
                Component.translatable(worksite.kind().translationKey())), false);
        refreshRoster(serverLevel);
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public int radiusChunks() {
        return radiusChunks;
    }

    public int mapZoom() {
        return mapZoom;
    }

    public void setMapZoom(int zoom) {
        this.mapZoom = Math.max(0, Math.min(2, zoom));
    }

    public void setOwner(@Nullable UUID uuid, @Nullable String name) {
        this.owner = uuid == null ? new UUID(0L, 0L) : uuid;
        this.ownerName = name == null ? "" : name;
        this.setChanged();
    }

    public void setRadiusChunks(int radius) {
        this.radiusChunks = TerritoryClaim.clamp(radius);
        this.setChanged();
    }

    public boolean isOwner(@Nullable Player player) {
        return player != null && owner.equals(player.getUUID());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.awr.kingdom_core");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new KingdomCoreMenu(id, inventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);invasion.save(tag);
        tag.put("FieldLibrary",orders.copy());
        tag.put("Supply",supply.save());
        tag.put("Legion",legion.save());
        tag.put("Outfits",outfits.save(provider,false));
        tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putInt("Radius", radiusChunks);
    }

    @Override
    protected void loadAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);invasion.load(tag);
        orders=tag.getCompound("FieldLibrary").copy();
        supply.load(tag.getCompound("Supply"));
        legion.load(tag.getCompound("Legion"));
        outfits.load(tag.getCompound("Outfits"),provider);
        if (tag.hasUUID("Owner")) {
            owner = tag.getUUID("Owner");
            outfits.removeLegacyLinks(owner);
        }
        ownerName = tag.getString("OwnerName");
        radiusChunks = TerritoryClaim.clamp(tag.getInt("Radius"));
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putInt("Radius", radiusChunks);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
