package com.dsh.awr.entity;

import net.minecraft.world.phys.Vec3;

/** Route the command-block exercise around its dry moat and parapet. */
final class ShowcaseDrill {
    private static final String LANDED="AstraDrillLanded";
    static boolean landed(FactionUnit u){return u.getPersistentData().getBoolean(LANDED);}
    static boolean active(FactionUnit unit){return unit.getTags().contains("astra_battle")&&!unit.getTags().contains("astra_field")&&!unit.getTags().contains("gunner");}
    private static boolean march(FactionUnit u,double x,double y,double z){
        if(u.getTarget()!=null)u.setTarget(null);
        if(u.tickCount%10==0||u.getNavigation().isDone()&&u.tickCount%4==0)
            u.getNavigation().moveTo(x,y,z,1.12);
        return true;
    }
    // Check actual support, including the half-block sections of the deployed bridge.
    static boolean unsupported(FactionUnit unit,Vec3 step){
        if(landed(unit)&&unit.getZ()>=104.3&&unit.getZ()+step.z<104.3&&unit.getY()>66)return true;
        if(unit.getY()<63.9||unit.getY()>67||step.horizontalDistanceSqr()<1e-8)return false;
        var next=unit.position().add(step.x,0,step.z);
        var p=net.minecraft.core.BlockPos.containing(next.x,64,next.z);
        if(p.getZ()<85||p.getZ()>132||Math.abs(p.getX())>27)return false;
        if(p.getZ()<91||p.getZ()>=127||Math.abs(p.getX())>=22){
            for(int y=-1;y<=1;y++){
                var at=p.above(y);
                if(!unit.level().getBlockState(at).getCollisionShape(unit.level(),at).isEmpty())return false;
            }
            return true;
        }
        return false;
    }
    static boolean advance(FactionUnit u){
        if(!u.getTags().contains("red")){
            if(!u.isArcher()&&u.getZ()>109&&u.getY()<65&&u.getTarget()!=null&&u.getTarget().getZ()<104)
                return march(u,u.getX()<.5?-3.5:4.5,68,106.5);
            return false;
        }
        double x=u.getX(),z=u.getZ(),y=u.getY();
        if(!u.crossing.controlsMove()&&z>=104&&y>=67.8&&!landed(u))u.getPersistentData().putBoolean(LANDED,true);
        var target=u.getTarget();
        if(!u.crossing.controlsMove()&&(target==null||!target.isAlive())&&u.tickCount%10==0){
            var opponents=u.level().getEntitiesOfClass(FactionUnit.class,u.getBoundingBox().inflate(80),
                enemy->enemy.isAlive()&&enemy.getTags().contains("astra_battle")&&enemy.getTags().contains("blue"));
            if(opponents.isEmpty()){u.getNavigation().stop();u.getPersistentData().putBoolean("AstraDrillWon",true);}
        }
        if(u.getPersistentData().getBoolean("AstraDrillWon")){u.getNavigation().stop();return true;}
        double lane=x<.5?-.65:1.65;
        if(z<93.65){
            if(u.isArcher()&&(u.tickCount<520||target!=null&&u.canHarm(target)&&u.hasLineOfSight(target)))return false;
            if(!u.level().getBlockState(new net.minecraft.core.BlockPos(0,65,85)).is(com.dsh.awr.registry.AwrBlocks.DECK.get()))
                return march(u,lane,64,75.5);
            if(z<85&&Math.abs(x-.5)>2.45){
                if(z>78)return march(u,x<.5?-4.5:5.5,64,76.5);
                return march(u,lane,64,76.5);
            }
            if(Pontoon.guide(u,new Vec3(lane,64,95.5)))return true;
            return march(u,lane,64,94.5);
        }
        if(!u.crossing.controlsMove()&&target!=null&&u.canHarm(target)&&u.hasLineOfSight(target)
            &&(u.isArcher()||u.distanceToSqr(target)<6.25))return false;

        if(u.crossing.controlsMove()||!landed(u)&&z<104&&y<67){
            if(u.crossing.tick(new Vec3(.5,68,105.5)))return true;
            if(z<104&&y<67)return march(u,lane,64,94.5);
        }
        if(!u.crossing.controlsMove()&&z>=104&&y>=67.8&&!landed(u))u.getPersistentData().putBoolean(LANDED,true);
        if(target!=null&&target.isAlive()&&target.getY()>=67.8&&target.getZ()>=103){
            if(y>=67.85&&z>=103)return false;
            if(z>=107){
                double stair=x<.5?-3.5:4.5;
                if(y<64.6&&Math.abs(x-stair)>1.6)return march(u,stair,64,111.5);
                return march(u,stair,68,106.5);
            }
        }
        if(y>64.6&&z>=104&&z<111&&u.level().getEntitiesOfClass(FactionUnit.class,u.getBoundingBox().inflate(25,6,15),
            other->other.isAlive()&&other.getTags().contains("blue")&&other.getTags().contains("astra_battle")&&other.getY()>=67.8).isEmpty()){
            double stair=x<.5?-3.5:4.5;
            if(z<107&&Math.abs(x-stair)>1.4)return march(u,stair,68,106.5);
            return march(u,stair,64,111.5);
        }
        return false;
    }
}


