package com.dsh.awr.entity;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

/** NPC steering uses the siege engine's existing one-block ground route planner. */
final class LadderDriver {
    private final SiegeEngine e;
    private LadderSite goal;
    private int nextSearch;
    private LivingEntity enemy;
    LadderDriver(SiegeEngine vehicle){e=vehicle;}
    void cancel(){goal=null;enemy=null;}
    private boolean choose(FactionUnit driver){
        var targets=e.level().getEntitiesOfClass(LivingEntity.class,e.getBoundingBox().inflate(30,14,30),
            x->x.getY()-e.getY()>=1.75&&x.getY()-e.getY()<=12.25&&driver.canHarm(x)&&driver.hasLineOfSight(x));
        targets.sort(Comparator.comparingDouble(t->e.distanceToSqr(t)));
        for(var t:targets){
            int h=(int)Math.round(t.getY()-e.getY());
            if(h<2||h>12)continue;
            List<LadderSite> sites=new ArrayList<>();
            for(Direction dir:Direction.Plane.HORIZONTAL){
                Vec3 ahead=Vec3.atLowerCornerOf(dir.getNormal());
                if(t.position().subtract(e.position()).dot(ahead)<3.6)continue;
                for(int back=0;back<=8;back++){
                    BlockPos wall=t.blockPosition().relative(dir.getOpposite(),back);
                    if(!e.level().hasChunkAt(wall)||!e.level().getBlockState(wall.below()).isFaceSturdy(e.level(),wall.below(),Direction.UP))break;
                    if(!e.level().getBlockState(wall.relative(dir.getOpposite()).below()).getCollisionShape(e.level(),wall.relative(dir.getOpposite()).below()).isEmpty())continue;
                    for(int side:new int[]{0,1,-1,2,-2,3,-3,4,-4}){
                        var pos=wall.relative(dir.getOpposite(),5).relative(dir.getClockWise(),side).below(h);
                        var site=new LadderSite(e,Vec3.atBottomCenterOf(pos),dir);
                        if(site.supported()&&site.ledge(h))sites.add(site);
                    }
                    break;
                }
            }
            sites.sort(Comparator.comparingDouble(s->s.center().distanceToSqr(e.position())+.65*s.center().distanceToSqr(t.position())));
            int tries=0;
            for(var site:sites){
                if(++tries>5)break;
                if(site.check(h,true)!=null)continue;
                if(e.position().distanceToSqr(site.center())<.16||e.driveTo(BlockPos.containing(site.center()))){
                    goal=site;enemy=t;return true;
                }
            }
        }
        return false;
    }
    void tick(){
        if(Invasion.raider(e))return;
        var unit=e.getController();
        if(unit==null||e.deployment.active()||e.ladderLocked()||e.getFaction().isBlank()||e.getFaction().equals("player")
            ||!e.getFaction().equals(unit.getFaction())){cancel();return;}
        if(e.followingRoute())return;
        if(goal==null){
            if(e.tickCount<nextSearch||!e.onGround())return;
            nextSearch=e.tickCount+40;
            choose(unit);return;
        }
        if(!enemy.isAlive()||enemy.level()!=e.level()||!unit.canHarm(enemy)||goal.center().distanceToSqr(e.position())>.25){
            cancel();return;
        }
        float yaw=goal.forward().toYRot();
        if(Math.abs(Mth.wrapDegrees(e.getYRot()-yaw))>.01){
            e.setYRot(Mth.approachDegrees(e.getYRot(),yaw,3));return;
        }
        if(!e.ladder.stopped())return;
        if(goal.point(0,enemy.getY()-e.getY(),5).distanceToSqr(enemy.position())<144)
            e.ladder.raise((int)Math.round(enemy.getY()-e.getY()));
        cancel();nextSearch=e.tickCount+60;
    }
}

