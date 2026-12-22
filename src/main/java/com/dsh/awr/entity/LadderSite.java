package com.dsh.awr.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local coordinates in blocks. The wall face is 4 to 4.55 blocks ahead. */
record LadderSite(SiegeEngine e,Vec3 center,Direction forward) {
    Vec3 point(double across,double up,double ahead){
        return center.add(forward.getStepZ()*across+forward.getStepX()*ahead,up,
                          -forward.getStepX()*across+forward.getStepZ()*ahead);
    }
    private boolean base(double side,double height,double distance){
        var p=point(side,height,distance);
        BlockPos b=BlockPos.containing(p.add(0,-.04,0));
        var world=e.level();
        if(!world.hasChunkAt(b)||!world.getFluidState(b).isEmpty()||!world.getFluidState(b.above()).isEmpty())return false;
        var shape=world.getBlockState(b).getCollisionShape(world,b);
        return !shape.isEmpty()&&world.getBlockState(b).isFaceSturdy(world,b,Direction.UP)
            &&Math.abs(b.getY()+shape.max(Direction.Axis.Y)-p.y)<.035;
    }
    private boolean free(double w,double y0,double y1,double a,double b){
        var box=new AABB(point(-w,y0,a),point(w,y1,b)).deflate(.001);
        var l=e.level();
        return l.getWorldBorder().isWithinBounds(box)&&l.hasChunksAt(BlockPos.containing(box.getMinPosition()),BlockPos.containing(box.getMaxPosition()))
            &&!l.getBlockCollisions(e,box).iterator().hasNext();
    }
    boolean supported(){
        if(!base(0,0,0))return false;
        for(int s:new int[]{-1,1})for(int z:new int[]{-1,1})
            if(!base(s*1.875,0,z*1.75)||!base(s*1.4375,0,z*.6875))return false;
        return true;
    }
    boolean ledge(int h){
        for(double x:new double[]{-.94,0,.94})
            if(!base(x,h,4.8)||!base(x,h,5.62))return false;
        return free(1.19,h,h+2.32,4,6.05);
    }
    int detect(){
        for(int h=12;h>=2;h--)if(ledge(h))return h;
        return 0;
    }
    String check(int h,boolean sweep){
        if(h<2||h>12||!ledge(h))return "墙顶不合适：需高 2–12 格、距车心约 4.5 格，并预留落脚空间";
        if(!supported())return "车轮和支腿需停在同一高度的坚实地面";
        if(!base(-.55,0,-4.3)||!base(.55,0,-4.3)||!free(1.22,0,3.8,-4.48,-2.0))return "后方梯脚或上梯通道受阻";
        if(!free(1.4,.02,3.65,-2,3.96))return "底盘或梯架周围有障碍";
        var pose=HeavyLadder.pose(h,1);
        double len=76+2*pose.extension();
        for(int j=0;j<=36;j++){
            double u=len*j/36;
            double y=(27+Math.sin(pose.angle())*u)/16;
            double z=(-32+Math.cos(pose.angle())*u)/16;
            if(!free(1.4,Math.max(.04,y-.78),y+2.12,z-.24,Math.min(3.985,z+.9)))return "梯身或攀登净空不足";
        }
        if(sweep){
            // Lift while folded, extend, then lower the hinged bridge.
            for(int i=0;i<=50;i++){
                var p=HeavyLadder.pose(h,i/50d);
                double a=p.angle(),u=76+2*p.extension();
                double z=(-32+u*Math.cos(a)+10*Math.sin(a))/16;
                double y=(27+u*Math.sin(a)-10*Math.cos(a))/16;
                if(!free(1.25,y-.2,y+1.36,z-.27,Math.min(3.995,z+.27)))return "展开轨迹受阻";
            }
        }
        return null;
    }
}

