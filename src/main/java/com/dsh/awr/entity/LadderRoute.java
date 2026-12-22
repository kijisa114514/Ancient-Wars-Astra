package com.dsh.awr.entity;

import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import java.util.Comparator;

/** Ground path -> two reserved, collision-checked links -> normal navigation. */
public final class LadderRoute {
    private final FactionUnit mob;
    HeavyLadder bridge;
    private HeavyLadder order;
    private int until,index,nextTry,started,stage,blocked;
    private double u;
    private int waitUntil;
    boolean pastRamp(){return stage>=3;}
    private int approachDeadline;
    private double best;
    public LadderRoute(FactionUnit m){mob=m;}
    boolean controlsMove(){return bridge!=null||waitUntil>mob.tickCount;}
    public boolean riding(){return stage>0&&bridge!=null;}
    public boolean command(HeavyLadder b){
        if(!b.ready()||mob.isPassenger()||mob.getY()>b.e.getY()+1.5)return false;
        order=b;until=mob.tickCount+1200;nextTry=0;return true;
    }
    private void end(){
        if(bridge!=null)bridge.leave(index,mob);
        mob.showClimbing(false);waitUntil=0;bridge=null;stage=blocked=0;u=0;mob.getNavigation().stop();mob.setDeltaMovement(Vec3.ZERO);
        nextTry=mob.tickCount+15;
    }
    private boolean matches(HeavyLadder b,Vec3 goal){
        return b.e.ladderState()>0&&b.e.level()==mob.level()&&b.e.getFaction().equals(mob.getFaction())
            &&Math.abs(mob.getY()-b.e.getY())<1.5&&Math.abs(goal.y-b.exit(0).y)<1.25
            &&goal.distanceToSqr(b.exit(0))<22*22;
    }
    public boolean tick(Vec3 goal){
        if(mob.isPassenger()||!mob.isAlive()){
            if(bridge!=null)end();order=null;return false;
        }
        if(order!=null&&(!order.ready()||mob.tickCount>=until||order.e.level()!=mob.level()))order=null;
        if(order!=null)goal=order.exit(0);
        if(bridge==null){
            if(goal==null||goal.y-mob.getY()<1.75)return false;
            if(mob.tickCount<nextTry)return order!=null||mob.tickCount<waitUntil;
            nextTry=mob.tickCount+12;
            final Vec3 dest=goal;
            var list=mob.level().getEntitiesOfClass(SiegeEngine.class,mob.getBoundingBox().inflate(30,5,30),
                e->e.isLadder()&&e.isAlive()&&e.getFaction().equals(mob.getFaction())&&(order==null||order==e.ladder));
            list.sort(Comparator.comparingDouble(e->mob.distanceToSqr(e.ladder.entry(0))+dest.distanceToSqr(e.ladder.exit(0))));
            for(var e:list){
                if(!e.ladderLocked()&&!e.ladder.prepare(mob,dest))continue;
                if(!matches(e.ladder,dest))continue;
                if(!e.ladder.ready()){
                    waitUntil=mob.tickCount+13;
                    mob.getNavigation().stop();
                    continue;
                }
                var b=e.ladder;
                int first=mob.distanceToSqr(b.entry(0))<=mob.distanceToSqr(b.entry(1))?0:1;
                for(int k=0;k<2;k++){
                    int i=first^k;
                    var p=b.entry(i);
                    double dist=mob.distanceToSqr(p);
                    if(!b.available(i)){
                        nextTry=mob.tickCount+2;waitUntil=nextTry+1;
                        if(dist<6.25)mob.getNavigation().stop();
                        continue;
                    }
                    // The end of a pontoon can be a half step above the ladder's entry.
                    if(dist>6.25||Math.abs(mob.getY()-p.y)>.65){
                        var path=mob.getNavigation().createPath(p.x,p.y,p.z,0);
                        if(path==null||!path.canReach()||!mob.getNavigation().moveTo(path,1.1))continue;
                    }
                    bridge=b;index=i;started=mob.tickCount;best=dist;approachDeadline=started+40;
                    b.enter(i,mob);break;
                }
                if(bridge!=null)break;
            }
            if(bridge==null)return order!=null||mob.tickCount<waitUntil;
        }
        if(!bridge.ready()||bridge.e.level()!=mob.level()||mob.tickCount-started>550){
            end();return false;
        }
        if(stage==0){
            Vec3 p=bridge.entry(index);
            double dist=mob.distanceToSqr(p);
            if(dist<best-.05){best=dist;approachDeadline=mob.tickCount+40;}
            if(mob.tickCount>approachDeadline){end();return false;}
            if(dist>6.25||Math.abs(mob.getY()-p.y)>.65){
                if(mob.tickCount%10==0||mob.getNavigation().isDone())mob.getNavigation().moveTo(p.x,p.y,p.z,1.1);
                return true;
            }
            mob.getNavigation().stop();stage=1;
        }
        mob.showClimbing(stage==3);
        mob.getNavigation().stop();mob.stopUsingItem();
        mob.setYRot(bridge.e.getYRot());mob.setYBodyRot(mob.getYRot());mob.setYHeadRot(mob.getYRot());
        mob.setDeltaMovement(Vec3.ZERO);mob.fallDistance=0;
        Vec3 next=switch(stage){
            case 1 -> bridge.point(HeavyLadder.side(index),.08,-3.84);
            case 2 -> bridge.surface(index,bridge.height(),0).add(0,.12,0);
            case 3 -> bridge.surface(index,bridge.height(),u).add(0,.12,0);
            case 4 -> bridge.point(HeavyLadder.side(index),bridge.height()+.35,5.18);
            default -> bridge.exit(index);
        };
        var d=next.subtract(mob.position());
        if(d.length()<.045){
            if(stage==3&&u<1)u=Math.min(1,u+.095/Math.hypot(5.875,bridge.height()-1.44));
            else if(++stage==6){
                Invasion.landed(mob,bridge);
                order=null;end();return false;
            }
            if(stage==3)next=bridge.surface(index,bridge.height(),u).add(0,.12,0);
            else return true;
            d=next.subtract(mob.position());
        }
        Vec3 step=d.scale(Math.min(1,.115/Math.max(d.length(),.001)));
        if(bridge.closeBehind(index,mob,step))return true;
        if(stage==1&&step.y<0&&!mob.level().noCollision(mob,mob.getBoundingBox().move(step))){
            // Walk off the lip before descending. Never disable collision or teleport.
            step=step.multiply(1,0,1);
        }
        final var testBox=mob.getBoundingBox().move(step);
        if(!mob.level().noCollision(mob,testBox)||
            stage>=4&&!mob.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                testBox.deflate(.05),x->x!=mob&&x.isAlive()&&!x.isSpectator()).isEmpty()){
            if(stage>=4&&bridge.open(mob.position().add(0,-.35,0))){order=null;end();return false;}
            if(++blocked>80){order=null;end();return false;}return true;
        }
        blocked=0;
        mob.move(MoverType.SELF,step);
        mob.walkAnimation.update(.9f,.4f);
        if(mob.tickCount%10==0)mob.playSound(net.minecraft.sounds.SoundEvents.LADDER_STEP,.6f,.9f);
        return true;
    }
}

