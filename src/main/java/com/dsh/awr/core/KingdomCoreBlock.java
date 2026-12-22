package com.dsh.awr.core;

import com.dsh.awr.territory.TerritoryClaim;
import com.dsh.awr.territory.TerritoryManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

/**
 * 王国核心：3×3×1 的军事沙盘。
 *
 * <p>它接管了 AW2「领地旗帜」的两个职能：</p>
 * <ul>
 *   <li>划定领地范围（现在改到 GUI 里操作，右键不再直接圈地）；</li>
 *   <li>作为袭击的目标点（{@link #getRaidAnchor}）。</li>
 * </ul>
 *
 * <p>碰撞体积直接做成 3×3（形状可以超出方块自身格子，这是原版允许的），
 * 外观模型同样按 3 格宽做；真正的精细模型由外部建模产出后替换
 * {@code assets/awr/models/block/kingdom_core.json}。</p>
 */
public class KingdomCoreBlock extends BaseEntityBlock {
    @Override protected com.mojang.serialization.MapCodec<KingdomCoreBlock> codec(){return simpleCodec(KingdomCoreBlock::new);}



    /**
     * 3×3 里除了核心自己的那一格，其余 8 格不许放方块 —— 模型铺满了这 3×3，
     * 上面再压一块方块就会穿模。判据很轻：同一 Y 层、±1 格内有没有核心。
     */
    public static boolean isLockedCell(BlockGetter level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockState neighbour = level.getBlockState(pos.offset(dx, 0, dz));
                if (neighbour.getBlock() instanceof KingdomCoreBlock) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 这个位置是不是核心自己占的那一格。 */
    public static boolean isCoreCell(BlockGetter level, BlockPos pos) {
        return level != null && pos != null && level.getBlockState(pos).getBlock() instanceof KingdomCoreBlock;
    }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** 3×3、高 8/16 的碰撞体，以方块自身为中心。 */
    private static final VoxelShape SHAPE = Shapes.box(-1.0D, 0.0D, -1.0D, 2.0D, 0.875D, 2.0D);

    public KingdomCoreBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new KingdomCoreBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return (lvl, pos, st, be) -> {
            if (be instanceof KingdomCoreBlockEntity core) {
                KingdomCoreBlockEntity.tick(lvl, pos, st, core);
            }
        };
    }

    /** 放置时记录领主并注册领地。 */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level.getBlockEntity(pos) instanceof KingdomCoreBlockEntity core)) {
            return;
        }
        if (placer instanceof Player player) {
            core.setOwner(player.getUUID(), player.getGameProfile().getName());
        }
        if (level instanceof ServerLevel serverLevel) {
            TerritoryManager manager = TerritoryManager.get(serverLevel);
            TerritoryClaim claim = manager.create(pos, core.owner(), core.ownerName(), core.radiusChunks());
            if(claim!=null){core.invasion.start(serverLevel);core.setChanged();}
            if (claim == null) {
                // 与已有领地重叠：不阻止放置，但提示并把核心标记为「未圈地」。
                core.setOwner(core.owner(), core.ownerName());
                if (placer instanceof Player player) {
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable("gui.awr.core.claim.overlap"), true);
                }
            }
        }
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof KingdomCoreBlockEntity core)) {
            return InteractionResult.PASS;
        }
        if (!core.isOwner(player)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.awr.core.denied"), true);
            return InteractionResult.CONSUME;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(core, buffer -> buffer.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moved){
        if(!state.is(replacement.getBlock()) && level instanceof ServerLevel sl){
            if(level.getBlockEntity(pos) instanceof KingdomCoreBlockEntity c)c.invasion.stop(sl);
            TerritoryManager.get(sl).remove(pos);
        }
        super.onRemove(state,level,pos,replacement,moved);
    }
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel serverLevel && !level.isClientSide()) {
            TerritoryManager.get(serverLevel).remove(pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** 袭击方要打的目标点：王国核心本身。 */
    public static BlockPos getRaidAnchor(BlockPos corePos) {
        return corePos;
    }
}
