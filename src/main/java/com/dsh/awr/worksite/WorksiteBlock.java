package com.dsh.awr.worksite;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 工作方块的公共方块类：右键打印运行状态（真正的管理界面在王国核心的 GUI 里，后补）。
 */
public abstract class WorksiteBlock extends BaseEntityBlock {

    protected WorksiteBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WorksiteBlockEntity worksite) {
            player.displayClientMessage(Component.literal(String.format(
                    "[AWR] %s  能量 %d/%d  工人 %d  节奏 %.0f 动作/秒（间隔 %d tick）  已完成 %d",
                    worksite.describe(),
                    worksite.energy(),
                    worksite.capacity(),
                    worksite.workers(),
                    20.0D / worksite.actionIntervalTicks(),
                    worksite.actionIntervalTicks(),
                    worksite.produced())), false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
