package com.dsh.awr.core;

import com.dsh.awr.registry.AwrMenus;
import com.dsh.awr.territory.TerritoryClaim;
import com.dsh.awr.territory.TerritoryManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/**
 * 王国核心的菜单。
 *
 * <p>现在是「零物品槽」的纯数据界面：服务端把领地半径、区块数、是否本人这三项通过
 * {@link ContainerData} 同步给客户端，客户端只负责画地图与按钮。</p>
 *
 * <p>后续「臣民 / 工坊」页签会往这里加真正的槽位与列表数据，但接口形状不变：
 * 所有改动走 {@code clickMenuButton}，由服务端校验权限与重叠。</p>
 */
public class KingdomCoreMenu extends AbstractContainerMenu {
    public final ColonySupply supply=new ColonySupply();
    public final Legion legion=new Legion();
    public final Outfits outfits=new Outfits();
    public net.minecraft.nbt.CompoundTag lastSentKits;
    public String kitMessage="";public long kitUntil;

    public static final int BUTTON_RADIUS_DOWN = 0;
    public static final int BUTTON_RADIUS_UP = 1;
    /** 直接设定半径：id = BUTTON_SET_RADIUS_BASE + 半径(1..8)。拖框、手填都用这一条。 */
    public static final int BUTTON_SET_RADIUS_BASE = 100;

    /** data[0]=半径(区块) data[1]=区块数 data[2]=是否本人(0/1) data[3]=是否已圈地(0/1) */
    public static final int DATA_SIZE = 4;

    private final BlockPos corePos;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** 客户端构造：只拿到坐标。 */
    public KingdomCoreMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), new SimpleContainerData(DATA_SIZE), null);
    }

    /** 服务端构造：拿得到方块实体。 */
    public KingdomCoreMenu(int id, Inventory inventory, KingdomCoreBlockEntity core) {
        this(id, inventory, core.getBlockPos(), dataFor(core), core);
    }

    private KingdomCoreMenu(int id, Inventory inventory, BlockPos corePos, ContainerData data,
                            KingdomCoreBlockEntity core) {
        super(AwrMenus.KINGDOM_CORE.get(), id);
        this.corePos = corePos;
        this.data = data;
        this.access = ContainerLevelAccess.create(inventory.player.level(), corePos);
        this.addDataSlots(data);
    }

    private static ContainerData dataFor(KingdomCoreBlockEntity core) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                if (core.getLevel() instanceof ServerLevel serverLevel) {
                    TerritoryClaim claim = TerritoryManager.get(serverLevel).claimAt(core.getBlockPos());
                    switch (index) {
                        case 0:
                            return claim == null ? core.radiusChunks() : claim.radiusChunks();
                        case 1:
                            return claim == null ? 0 : claim.chunkCount();
                        case 2:
                            return 0;
                        case 3:
                            return claim == null ? 0 : 1;
                        default:
                            return 0;
                    }
                }
                return 0;
            }

            @Override
            public void set(int index, int value) {
                // 客户端只读
            }

            @Override
            public int getCount() {
                return DATA_SIZE;
            }
        };
    }

    public BlockPos corePos() {
        return corePos;
    }

    public int radius() {
        return data.get(0);
    }

    public int chunkCount() {
        return data.get(1);
    }

    public boolean claimed() {
        return data.get(3) != 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!(level.getBlockEntity(corePos) instanceof KingdomCoreBlockEntity core) || !core.isOwner(player)) {
            return false;
        }
        TerritoryManager manager = TerritoryManager.get(level);
        TerritoryClaim claim = manager.claimAt(corePos);
        if (claim == null) {
            return false;
        }
        int next = switch (id) {
            case BUTTON_RADIUS_DOWN -> claim.radiusChunks() - 1;
            case BUTTON_RADIUS_UP -> claim.radiusChunks() + 1;
            default -> id >= BUTTON_SET_RADIUS_BASE ? id - BUTTON_SET_RADIUS_BASE : claim.radiusChunks();
        };
        if (next == claim.radiusChunks()) {
            return false;
        }
        boolean ok = manager.setRadius(corePos, next);
        if (ok) {
            core.setRadiusChunks(TerritoryClaim.clamp(next));
            level.sendBlockUpdated(corePos, core.getBlockState(), core.getBlockState(), 3);
            this.broadcastChanges();
        }
        return ok;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, com.dsh.awr.registry.AwrBlocks.KINGDOM_CORE.get());
    }
}
