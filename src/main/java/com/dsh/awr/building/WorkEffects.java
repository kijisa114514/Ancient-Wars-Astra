package com.dsh.awr.building;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Server-side only. Capture the old surface before changing it and emit only on success. */
public final class WorkEffects {
    private WorkEffects() {}

    public static boolean remove(ServerLevel level,BlockPos p) {
        var old=level.getBlockState(p);
        if(old.isAir())return false;
        var sound=old.getSoundType(level,p,null);
        // Removing a water block must actually leave air, not restore its own fluid.
        if(!(old.is(Blocks.WATER)?level.setBlock(p,Blocks.AIR.defaultBlockState(),3):level.removeBlock(p,false)))return false;
        emit(level,p,old,sound,true);
        return true;
    }

    public static boolean put(ServerLevel level,BlockPos p,BlockState next) {
        var old=level.getBlockState(p);
        if(next.isAir()||next==old)return false;
        var before=old.getSoundType(level,p,null);
        if(!level.setBlock(p,next,Block.UPDATE_ALL))return false;
        var actual=level.getBlockState(p);
        if(!actual.is(next.getBlock()))return false;
        // Harvest/reset in place preserves waterlogging and the supporting stem.
        if(!old.isAir())emit(level,p,old,before,true);
        emit(level,p,actual,actual.getSoundType(level,p,null),false);
        return true;
    }

    private static void emit(ServerLevel level,BlockPos p,BlockState state,SoundType sound,boolean breaking) {
        boolean water=state.is(Blocks.WATER);
        var event=water?(breaking?SoundEvents.BUCKET_FILL:SoundEvents.BUCKET_EMPTY)
                :(breaking?sound.getBreakSound():sound.getPlaceSound());
        level.playSound(null,p,event,SoundSource.BLOCKS,Math.max(.65f,sound.getVolume()),
                sound.getPitch()*(breaking?.85f:1f)*(.96f+level.random.nextFloat()*.08f));
        ParticleOptions dust=water?ParticleTypes.SPLASH:new BlockParticleOption(ParticleTypes.BLOCK,state).setPos(p);
        double x=p.getX()+.5,z=p.getZ()+.5;
        var shape=state.getShape(level,p);
        double height=shape.isEmpty()?1:Math.min(1,shape.max(net.minecraft.core.Direction.Axis.Y));
        double y=p.getY()+(breaking&& !water?height*.68:height+.06);
        for(var viewer:level.players()){
            if(viewer.distanceToSqr(x,y,z)>96*96)continue;
            level.sendParticles(viewer,dust,true,x,y,z,breaking?28:12,.29,breaking?.24:.08,.29,breaking?.12:.055);
        }
    }
}
