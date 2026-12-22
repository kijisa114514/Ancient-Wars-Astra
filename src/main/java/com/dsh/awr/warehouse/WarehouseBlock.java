package com.dsh.awr.warehouse;

import com.dsh.awr.registry.AwrBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;


/**
 * 仓库四件套共用方块类（对应 AW2 的 {@code warehouse_control / warehouse_storage_* / warehouse_interface /
 * warehouse_stock_viewer}）。
 *
 * <p>一条 {@link Kind} 决定它是哪一种：容量、能开什么界面、要不要 tick。贴图按 AW2 的六面/三面模型走。</p>
 */
public class WarehouseBlock extends BaseEntityBlock {
    @Override protected com.mojang.serialization.MapCodec<WarehouseBlock> codec(){return com.mojang.serialization.MapCodec.unit(this);}


    public enum Kind {
        /** 控制器：组网 + 订单 + 招信使。 */
        CONTROL("warehouse_control", 0),
        /** 物资点：27 / 45 / 54 格。 */
        STORAGE("warehouse_storage", 27),
        /** 存取终端：玩家自己取放。 */
        INTERFACE("warehouse_interface", 0),
        /** 库存查看器：只读，挂在墙上。 */
        VIEWER("warehouse_stock_viewer", 0);

        private final String baseName;
        private final int slots;

        Kind(String baseName, int slots) {
            this.baseName = baseName;
            this.slots = slots;
        }

        public String baseName() {
            return baseName;
        }

        public int slots() {
            return slots;
        }
    }

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 16.0D, 16.0D);

    private final Kind kind;
    private final int slots;

    public WarehouseBlock(Properties properties, Kind kind) {
        this(properties, kind, kind.slots());
    }

    public WarehouseBlock(Properties properties, Kind kind, int slots) {
        super(properties);
        this.kind = kind;
        this.slots = slots;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public Kind kind() {
        return kind;
    }

    /** 物资点容量（其它种类返回 0）。 */
    public int storageSlots() {
        return kind == Kind.STORAGE ? slots : 0;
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
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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

    @Override
    public VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
                               CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return switch (kind) {
            case CONTROL -> new WarehouseControlBlockEntity(pos, state);
            case STORAGE -> new WarehouseStorageBlockEntity(pos, state, slots);
            default -> new WarehouseInterfaceBlockEntity(pos, state, kind);
        };
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide || kind != Kind.CONTROL) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof WarehouseControlBlockEntity control) {
            
                WarehouseControlBlockEntity.serverTick(lvl, pos, st, control);
            }
        };
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (be instanceof WarehouseControlBlockEntity control) {
            if(control.build.active()){control.build.open(serverPlayer);return InteractionResult.CONSUME;}
            serverPlayer.openMenu(control, buf -> {
                buf.writeBlockPos(pos);
                buf.writeVarInt(WarehousePanelMenu.Mode.CONTROL.ordinal());
            });
            return InteractionResult.CONSUME;
        }
        if (be instanceof WarehouseStorageBlockEntity storage) {
            serverPlayer.openMenu(storage, buf -> {
                buf.writeBlockPos(pos);
                buf.writeVarInt(storage.slots());
            });
            return InteractionResult.CONSUME;
        }
        if (be instanceof WarehouseInterfaceBlockEntity terminal) {
            serverPlayer.openMenu(terminal, buf -> {
                buf.writeBlockPos(pos);
                buf.writeVarInt(terminal.isViewer()
                        ? WarehousePanelMenu.Mode.VIEWER.ordinal()
                        : WarehousePanelMenu.Mode.INTERFACE.ordinal());
            });
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack,
                                net.minecraft.world.item.Item.TooltipContext context,
                                java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        switch (kind) {
            case CONTROL -> tooltip.add(Component.translatable("tooltip.awr.warehouse_control"));
            case STORAGE -> tooltip.add(Component.translatable("tooltip.awr.warehouse_storage", slots));
            case INTERFACE -> tooltip.add(Component.translatable("tooltip.awr.warehouse_interface"));
            case VIEWER -> tooltip.add(Component.translatable("tooltip.awr.warehouse_stock_viewer"));
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if(level.getBlockEntity(pos) instanceof WarehouseControlBlockEntity c)c.build.drop();
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof net.minecraft.world.Container container) {
                net.minecraft.world.Containers.dropContents(level, pos, container);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** 供 {@code AwrBlockEntities} 注册时判断是否吃某个方块的 BE。 */
    public static boolean isStorage(BlockState state) {
        return state.getBlock() instanceof WarehouseBlock block && block.kind == Kind.STORAGE;
    }
}

