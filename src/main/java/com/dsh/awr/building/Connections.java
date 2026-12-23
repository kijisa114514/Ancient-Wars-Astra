package com.dsh.awr.building;

import java.util.*;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** Recompute only connection shapes. Do not run physics on an entire imported structure. */
public final class Connections {
    private Connections() {}
    public static boolean joinable(BlockState state) {
        Block b=state.getBlock();
        return b instanceof FenceBlock || b instanceof WallBlock || b instanceof FenceGateBlock || b instanceof IronBarsBlock;
    }
    public static int fix(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return 0;
        var old=level.getBlockState(pos);
        if (!joinable(old)) return 0;
        for (var dir:Direction.Plane.HORIZONTAL) if (!level.hasChunkAt(pos.relative(dir))) return 0;
        var next=Block.updateFromNeighbourShapes(old,level,pos);
        if (next==old || !next.is(old.getBlock())) return 0;
        return level.setBlock(pos,next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS)?1:0;
    }
    public static int repair(net.minecraft.commands.CommandSourceStack source) {
        var level=source.getLevel();
        var origin=BlockPos.containing(source.getPosition());
        int count=0;
        for(var p:BlockPos.betweenClosed(origin.offset(-16,-16,-16),origin.offset(16,16,16)))
            count+=fix(level,p);
        final int result=count;
        source.sendSuccess(()->net.minecraft.network.chat.Component.literal("已更新周围连接状态 "+result+" 处"),true);
        return result;
    }

    static void preview(List<Blueprint.Cell> cells) {
        var map=new HashMap<BlockPos,BlockState>();
        for(var cell:cells)map.put(cell.offset(),cell.state());
        BlockGetter view=new BlockGetter(){
            public BlockEntity getBlockEntity(BlockPos p){return null;}
            public int getHeight(){return 384;}
            public int getMinBuildHeight(){return -64;}
            public BlockState getBlockState(BlockPos p){return map.getOrDefault(p,Blocks.AIR.defaultBlockState());}
            public FluidState getFluidState(BlockPos p){return getBlockState(p).getFluidState();}
        };
        cells.replaceAll(c->{
            var state=c.state();
            if(!joinable(state)) return c;
            for(var dir:Direction.Plane.HORIZONTAL) {
                var pos=c.offset().relative(dir);
                var other=view.getBlockState(pos);
                boolean solid=other.isFaceSturdy(view,pos,dir.getOpposite());
                var side=switch(dir){case NORTH->PipeBlock.NORTH;case EAST->PipeBlock.EAST;case SOUTH->PipeBlock.SOUTH;default->PipeBlock.WEST;};
                if(state.getBlock() instanceof FenceBlock fence)
                    state=state.setValue(side,fence.connectsTo(other,solid,dir.getOpposite()));
                else if(state.getBlock() instanceof IronBarsBlock bars)
                    state=state.setValue(side,bars.attachsTo(other,solid));
                else if(state.getBlock() instanceof WallBlock) {
                    var prop=switch(dir){
                        case NORTH -> WallBlock.NORTH_WALL;
                        case SOUTH -> WallBlock.SOUTH_WALL;
                        case EAST -> WallBlock.EAST_WALL;
                        default -> WallBlock.WEST_WALL;
                    };
                    boolean connected=solid || other.getBlock() instanceof WallBlock || other.getBlock() instanceof IronBarsBlock
                        || other.getBlock() instanceof FenceGateBlock && FenceGateBlock.connectsToDirection(other,dir);
                    state=state.setValue(prop,connected?WallSide.LOW:WallSide.NONE);
                }
            }
            return new Blueprint.Cell(c.offset(),state);
        });
    }
}