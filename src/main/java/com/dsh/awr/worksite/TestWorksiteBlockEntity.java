package com.dsh.awr.worksite;

import com.dsh.awr.AwrMod;
import com.dsh.awr.registry.AwrBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 试验工坊的方块实体：每完成一个动作就在日志里留一行，用来核对「实际节奏 vs 预期节奏」。
 */
public class TestWorksiteBlockEntity extends WorksiteBlockEntity {

    private static final int LOG_EVERY = 8;

    public TestWorksiteBlockEntity(BlockPos pos, BlockState state) {
        super(AwrBlockEntities.TEST_WORKSITE.get(), pos, state);
    }

    @Override
    protected boolean performAction(ServerLevel level, BlockPos pos) {
        if (produced() % LOG_EVERY == 0) {
            AwrMod.LOGGER.info("[AWR-WORKSITE] 试验工坊 {} 完成第 {} 个动作（能量 {}/{}，工人 {}，间隔 {} tick）",
                    pos, produced() + 1, energy(), capacity(), workers(), actionIntervalTicks());
        }
        return true;
    }

    @Override
    public String describe() {
        return "试验工坊";
    }
}
