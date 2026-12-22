package com.dsh.awr.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 城镇大厅：城镇的中心交互点。右键查看所属城镇信息，后续的声望/宣战/征税都挂在这里。
 */
public class TownHallBlock extends BaseEntityBlock {
    public static final MapCodec<TownHallBlock> CODEC = simpleCodec(TownHallBlock::new);

    public TownHallBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TownHallBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof TownHallBlockEntity hall) {
            player.sendSystemMessage(Component.literal("==== AWR 城镇大厅 ===="));
            player.sendSystemMessage(Component.literal("城镇: " + hall.townName() + "  势力: " + hall.faction()));
            player.sendSystemMessage(Component.literal("中心: " + hall.center() + "  地块: " + hall.cell()
                    + "  城墙半径: " + hall.wallR() + "  城墙部件: " + hall.wallCount()));
            player.sendSystemMessage(Component.literal("（声望 / 宣战 / 征税将在此接入）"));
        }
        return InteractionResult.CONSUME;
    }
}
