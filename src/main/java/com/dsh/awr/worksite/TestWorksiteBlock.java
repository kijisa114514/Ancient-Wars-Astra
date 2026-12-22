package com.dsh.awr.worksite;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** 试验工坊：不消耗任何原料，只为验证「能量 → 节奏 → 硬上限」这条链。 */
public class TestWorksiteBlock extends WorksiteBlock implements EntityBlock {
    @Override protected com.mojang.serialization.MapCodec<TestWorksiteBlock> codec(){return simpleCodec(TestWorksiteBlock::new);}


    public TestWorksiteBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TestWorksiteBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof TestWorksiteBlockEntity worksite) {
                WorksiteBlockEntity.serverTick(lvl, pos, st, worksite);
            }
        };
    }

    @SuppressWarnings("unused")
    private static boolean unusedServerLevelRef(ServerLevel level) {
        return level != null;
    }
}
