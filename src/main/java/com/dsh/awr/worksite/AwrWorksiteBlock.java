package com.dsh.awr.worksite;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import org.jetbrains.annotations.Nullable;

/**
 * 工作方块本体（畜牧场 / 农田共用，靠注册时的不同实例区分 {@link AwrWorksiteBlockEntity.Kind}）。
 *
 * <p>右键 = 打开界面（27 格产物 + 范围按钮）；潜行右键 = 在聊天栏打一行状态。
 * 畜牧场潜行右键继续保留「循环调动物上限」的行为。</p>
 */
public class AwrWorksiteBlock extends BaseEntityBlock {
    @Override protected com.mojang.serialization.MapCodec<AwrWorksiteBlock> codec(){return simpleCodec(AwrWorksiteBlock::new);}


    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public AwrWorksiteBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public void setPlacedBy(Level level,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity who,net.minecraft.world.item.ItemStack stack){
        super.setPlacedBy(level,pos,state,who,stack);
        com.dsh.awr.building.BuildJob.start(level,pos,who);
    }
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection());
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
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AwrWorksiteBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof AwrWorksiteBlockEntity site) {
                AwrWorksiteBlockEntity.serverTick(lvl, pos, st, site);
            }
        };
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof AwrWorksiteBlockEntity site)) {
            return InteractionResult.PASS;
        }
        if(site.build.active() && player instanceof net.minecraft.server.level.ServerPlayer sp){site.build.open(sp);return InteractionResult.CONSUME;}
        ServerLevel serverLevel = (ServerLevel) level;

        if(site.kind()==AwrWorksiteBlockEntity.Kind.AIRFIELD&&player instanceof net.minecraft.server.level.ServerPlayer sp){
            com.dsh.awr.network.AirPacket.open(sp,site);return InteractionResult.CONSUME;
        }
        if(site.kind()==AwrWorksiteBlockEntity.Kind.DRUID_HUT&&player instanceof net.minecraft.server.level.ServerPlayer sp){
            com.dsh.awr.network.DruidPacket.open(sp,site);return InteractionResult.CONSUME;
        }
        if(site.kind()==AwrWorksiteBlockEntity.Kind.STABLE&&player instanceof net.minecraft.server.level.ServerPlayer sp){
            com.dsh.awr.network.StablePacket.open(sp,site,"");return InteractionResult.CONSUME;
        }
        // 潜行右键：畜牧场调动物上限，其它只打一行状态
        if (player.isShiftKeyDown()) {
            int workers = site.workerCount(serverLevel);
            player.displayClientMessage(Component.translatable("gui.awr.worksite.status2",
                    Component.translatable(site.kind().translationKey()),
                    site.produced(),
                    workers, com.dsh.awr.AwrConfig.WORKSITE_MAX_WORKERS.get(),
                    String.format(java.util.Locale.ROOT, "%.1f", site.actionInterval(workers) / 20.0F),
                    site.sizeX()), false);
            return InteractionResult.CONSUME;
        }

        // 普通右键：打开界面
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new net.minecraft.world.SimpleMenuProvider(
                            (id, inv, p) -> new AwrWorksiteMenu(id, inv, pos, site),
                            Component.translatable(site.kind().translationKey())),
                    buf -> buf.writeBlockPos(pos));
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof AwrWorksiteBlockEntity w){w.build.drop();if(w.kind()==AwrWorksiteBlockEntity.Kind.AIRFIELD)w.airfield.close();}
        if(!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof AwrWorksiteBlockEntity site)
            net.minecraft.world.Containers.dropContents(level,pos,site);
        super.onRemove(state,level,pos,next,moving);
    }
}
