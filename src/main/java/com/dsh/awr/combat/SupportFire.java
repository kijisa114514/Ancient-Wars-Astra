package com.dsh.awr.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** In-game angular spread. Each sortie gets a new point inside the dispersion circle. */
public enum SupportFire {
    BOMBING(8,26,.075), ARTILLERY(9,30,.09);
    private final double min,max,ratio;
    SupportFire(double min,double max,double ratio){this.min=min;this.max=max;this.ratio=ratio;}
    public BlockPos scatter(BlockPos source,BlockPos mark,RandomSource rng){
        double distance=Vec3.atCenterOf(source).subtract(Vec3.atCenterOf(mark)).horizontalDistance();
        double r=Math.clamp(distance*ratio,min,max)*Math.sqrt(rng.nextDouble()),angle=2*Math.PI*rng.nextDouble();
        return mark.offset((int)Math.round(r*Math.cos(angle)),0,(int)Math.round(r*Math.sin(angle)));
    }
}