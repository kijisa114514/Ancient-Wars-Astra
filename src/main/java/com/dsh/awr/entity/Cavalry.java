package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import com.dsh.awr.combat.Allies;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.horse.*;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import java.util.*;

@EventBusSubscriber(modid="awr")
public final class Cavalry {
    public static final String MOUNT="AwrMountId", RIDER="AwrRiderId", POST="AwrCavalryPost";
    public static final double REX_LIFT=.045,REX_BACK=.24;
    private Mob measuredElephant;
    private double elephantLift;
    double elephantLift(Mob elephant){
        if(measuredElephant!=elephant){
            measuredElephant=elephant;
            // The tusked variant scales its model by 1.1 without changing its hitbox.
            elephantLift=.29;
            try{
                if(Boolean.TRUE.equals(elephant.getClass().getMethod("isTusked").invoke(elephant)))elephantLift=.63;
            }catch(ReflectiveOperationException ignored){}
        }
        return elephantLift;
    }
    private static final String SIT="AwrWasSitting";
    public enum Kind {HORSE,ELEPHANT,REX}
    public static Kind kind(Mob m){
        if(m instanceof Horse||m instanceof Donkey||m instanceof Mule)return Kind.HORSE;
        return switch(BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString()){
            case "alexsmobs:elephant"->Kind.ELEPHANT;
            case "alexscaves:tremorsaurus"->Kind.REX;
            default->null;
        };
    }
    public static boolean bound(FactionUnit u){return u.lord()!=null&&u.getPersistentData().hasUUID(MOUNT);}
    public static boolean paired(FactionUnit u,Mob m){
        return bound(u)&&u.getPersistentData().getUUID(MOUNT).equals(m.getUUID())
            &&m.getPersistentData().hasUUID(RIDER)&&m.getPersistentData().getUUID(RIDER).equals(u.getUUID());
    }
    public static Mob mount(FactionUnit u){
        return u.getVehicle() instanceof Mob m&&paired(u,m)?m:null;
    }
    public static boolean bind(FactionUnit u,Mob m,BlockPos out,float yaw){
        if(kind(m)==null||u.lord()==null||!u.lord().equals(Allies.lord(m))||bound(u)||m.getPersistentData().hasUUID(RIDER)
            ||m.getPersistentData().hasUUID(Druids.LEADER)||u.isPassenger()||m.isVehicle()||m.isPassenger()||m.isBaby()||m instanceof AbstractHorse h&&(!h.isTamed()||!h.isSaddled()))return false;
        if(!u.startRiding(m,true))return false;
        u.getPersistentData().putUUID(MOUNT,m.getUUID());
        u.getPersistentData().putLong(POST,out.asLong());
        m.getPersistentData().putUUID(RIDER,u.getUUID());
        if(m instanceof TamableAnimal t){
            m.getPersistentData().putBoolean(SIT,t.isOrderedToSit());
            t.setOrderedToSit(false);t.setInSittingPose(false);
        }
        if(m.isLeashed())m.dropLeash(true,true);
        m.getNavigation().stop();u.getNavigation().stop();
        m.moveTo(out.getX()+.5,out.getY(),out.getZ()+.5,yaw,0);
        m.setYHeadRot(yaw);m.setYBodyRot(yaw);u.setYRot(yaw);u.setYHeadRot(yaw);u.setYBodyRot(yaw);
        m.positionRider(u);
        return true;
    }
    public static void release(FactionUnit u,Mob m){
        u.getPersistentData().remove(MOUNT);u.getPersistentData().remove(POST);
        if(m!=null){
            m.getPersistentData().remove(RIDER);
            m.getNavigation().stop();m.setTarget(null);
            if(m instanceof TamableAnimal pet)pet.setOrderedToSit(m.getPersistentData().getBoolean(SIT));
            m.getPersistentData().remove(SIT);
            m.goalSelector.removeAllGoals(g->g instanceof Steer);
        }
        u.cavalry.resetSplit(u);u.cavalry.control=null;u.stopRiding();u.getNavigation().stop();u.setTarget(null);
    }
    @SubscribeEvent public static void death(LivingDeathEvent e){
        var v=e.getEntity();
        if(v instanceof FactionUnit u&&bound(u))release(u,mount(u));
        else if(v instanceof Mob m&&m.getFirstPassenger() instanceof FactionUnit u&&paired(u,m))release(u,m);
    }
    @SubscribeEvent public static void ride(EntityMountEvent e){
        if(e.getLevel().isClientSide()||!(e.getEntityBeingMounted() instanceof Mob m)||!m.getPersistentData().hasUUID(RIDER))return;
        if(e.isMounting()&&!m.getPersistentData().getUUID(RIDER).equals(e.getEntityMounting().getUUID()))e.setCanceled(true);
        if(e.isDismounting()&&e.getEntityMounting() instanceof FactionUnit u&&paired(u,m)&&u.isAlive()&&m.isAlive())e.setCanceled(true);
    }
    private static final class Steer extends Goal{
        final Mob beast;
        Steer(Mob m){beast=m;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        public boolean canUse(){return beast.getFirstPassenger() instanceof FactionUnit u&&paired(u,beast);}
        @Override public boolean isInterruptable(){return false;}
    }
    private Steer control;
    private Vec3 waypoint;
    private int nextPath,weapon,skill,charge,impact,missing;
    private LivingEntity strike;
    public static final int CONTACT=4;
    private int runUntil,detourUntil;
    private float course=Float.NaN;
    private double pace;
    private void endRun(){
        strike=null;runUntil=detourUntil=0;course=Float.NaN;pace=0;
    }
    private boolean ridingLane(Mob m,Vec3 line,double speed){
        var level=m.level();
        var floor=BlockPos.containing(m.position().add(line.scale(m.getBbWidth()/2+speed*2)).add(0,-.05,0));
        if(!level.hasChunkAt(floor)||!level.getFluidState(floor).isEmpty()||!level.getFluidState(floor.above()).isEmpty()
            ||level.getBlockState(floor).isAir()&&level.getBlockState(floor.below()).isAir())return false;
        var box=m.getBoundingBox().deflate(.04).move(line.scale(speed+.13));
        boolean step=level.getBlockCollisions(m,box).iterator().hasNext();
        if(level.getBlockCollisions(m,box.move(0,step?1:0,0).expandTowards(0,1.1,0)).iterator().hasNext())return false;
        if(step&&m.onGround())m.getJumpControl().jump();
        return true;
    }
    private void horseMelee(FactionUnit u,Mob m,LivingEntity target,float yaw,double distance,boolean clear,int now){
        // Aim along a tangent to the victim, leaving the sword side clear of the horse.
        double side=u.getMainArm()==HumanoidArm.RIGHT?1:-1;
        Vec3 delta=target.position().subtract(m.position()).multiply(1,0,1);
        double lane=(m.getBbWidth()+target.getBbWidth())*.5+.09;
        if(Float.isNaN(course))course=m.yBodyRot;
        boolean passing=now<runUntil;
        double top=Math.clamp(m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*1.7,.32,.46);
        Vec3 lead=target.getDeltaMovement().multiply(1,0,1).scale(Math.min(7,distance/top));
        Vec3 aim=delta.add(lead.lengthSqr()<6?lead:Vec3.ZERO);
        float goal=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z)-side*Math.asin(Math.min(.94,lane/Math.max(.1,aim.length()))));
        float error=net.minecraft.util.Mth.wrapDegrees(goal-course);
        if(!passing)course=net.minecraft.util.Mth.approachDegrees(course,goal,Math.abs(error)>40?14:8);
        double desired=passing?top:top*(1-.62*Math.min(1,Math.abs(error)/90));
        pace+=Math.clamp(desired-pace,-.045,.032);
        Vec3 line=Vec3.directionFromRotation(0,course);
        Vec3 right=new Vec3(-line.z,0,line.x).scale(side);
        boolean moving=(passing||clear)&&now>=detourUntil&&ridingLane(m,line,pace);
        if(moving){
            m.getNavigation().stop();nextPath=0;
            m.setYRot(course);m.setYBodyRot(course);m.setYHeadRot(course);
            m.setDeltaMovement(line.x*pace,m.getDeltaMovement().y,line.z*pace);
        }else{
            if(now>=detourUntil){detourUntil=now+8;runUntil=0;nextPath=0;}
            pace=0;course=m.yBodyRot;
            go(m,target.position(),1.3,now);
        }
        float diff=net.minecraft.util.Mth.wrapDegrees(yaw-m.yBodyRot);
        u.setYRot(m.yBodyRot);u.setYBodyRot(m.yBodyRot);
        float look=passing&&strike==null?0:Math.clamp(diff,-48f,48f);
        u.setYHeadRot(m.yBodyRot+look);
        u.setXRot(distance<3&&Math.abs(diff)<100?20:0);
        if(strike!=null){
            if(now>=impact){
                double forward=delta.dot(line);
                if(strike==target&&clear&&u.canHarm(target)&&u.hasLineOfSight(target)
                    &&Math.abs(target.getBoundingBox().getCenter().y-u.getY())<=1.8
                    &&distance<=lane+.6&&forward>=-.32&&forward<=1.28&&delta.dot(right)>.24)
                    u.doHurtTarget(target);
                strike=null;
            }
        }else if(!passing&&moving&&clear&&now>=weapon){
            Vec3 contact=delta.add(target.getDeltaMovement().multiply(1,0,1).scale(CONTACT));
            double ahead=contact.dot(line)-pace*CONTACT;
            if(ahead<=.58&&ahead>=-.15&&Math.abs(contact.dot(right)-lane)<.57){
                strike=target;impact=now+CONTACT;weapon=now+22;
                runUntil=impact+15;
                u.level().broadcastEntityEvent(u,(byte)91);
            }else if(distance<lane+.35&&delta.dot(line)<.45){
                // Already abreast when combat started. Make room for the next approach.
                runUntil=now+14;
            }
        }
    }
    private boolean warned;
    // Only heavy ranged pairs split. The rider owns the shooting target, the animal owns pursuit.
    private LivingEntity prey,aimed;
    private int rescan,draw;
    public static boolean split(FactionUnit u){
        var m=mount(u);
        return m!=null&&kind(m)!=Kind.HORSE&&u.isArcher();
    }
    public boolean engaged(){return prey!=null&&prey.isAlive();}
    private void resetSplit(FactionUnit u){
        if(draw>0&&u.isUsingItem())u.stopUsingItem();
        endRun();prey=aimed=null;measuredElephant=null;draw=rescan=0;waypoint=null;nextPath=0;
    }
    private boolean valid(FactionUnit u,LivingEntity e,Vec3 post){
        return e!=null&&e.level()==u.level()&&u.canHarm(e)&&e.distanceToSqr(post)<=u.postRange()*u.postRange();
    }
    private boolean canShoot(FactionUnit u,LivingEntity e){
        var gun=u.gun();
        double r=u.firingRange();
        double d=u.getEyePosition().distanceToSqr(e.getBoundingBox().getCenter());
        return d<=r*r&&(gun==null||!gun.rocket||d>=39)&&u.hasLineOfSight(e);
    }
    private void select(FactionUnit u,Mob m,Vec3 post,int now){
        var list=m.level().getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().inflate(u.spottingRange()),
            e->valid(u,e,post));
        LivingEntity close=null,shot=null;
        double best=Double.MAX_VALUE;
        for(var e:list){
            double d=m.distanceToSqr(e);
            if(d>28*28||Math.abs(m.getY()-e.getY())>m.getBbHeight()+1||!m.hasLineOfSight(e))continue;
            double score=Math.sqrt(d)-(e==prey?2:0);
            if(score<best){best=score;close=e;}
        }
        if(close!=prey){waypoint=null;nextPath=0;prey=close;}
        best=Double.MAX_VALUE;
        for(var e:list){
            if(!canShoot(u,e))continue;
            double d=Math.sqrt(u.distanceToSqr(e));
            double score=(e==close?100:0)+(e==aimed?-4:0)+d;
            if(score<best){best=score;shot=e;}
        }
        if(shot!=aimed){
            if(draw>0&&u.isUsingItem())u.stopUsingItem();
            draw=0;aimed=shot;
        }
        rescan=now+8;
    }
    private void marksman(FactionUnit u,Mob m,BlockPos post,int now){
        var center=Vec3.atCenterOf(post);
        if(now>=rescan||prey!=null&&!valid(u,prey,center)
            ||aimed!=null&&(!valid(u,aimed,center)||!canShoot(u,aimed)))select(u,m,center,now);
        if(u.getTarget()!=aimed)u.setTarget(aimed);
        if(aimed==null){u.setXRot(0);return;}
        var line=aimed.getBoundingBox().getCenter().subtract(u.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-line.x,line.z));
        u.setYRot(yaw);u.setYBodyRot(yaw);u.setYHeadRot(yaw);
        u.setXRot((float)-Math.toDegrees(Math.atan2(line.y,line.horizontalDistance())));
        var gun=u.gun();
        if(now<weapon||gun!=null&&now<u.gunReady)return;
        if(gun==null&&draw==0)u.startUsingItem(InteractionHand.MAIN_HAND);
        if(++draw<(gun==null?20:gun.aim()))return;
        draw=0;
        if(gun!=null){u.shootGun(aimed);return;}
        u.stopUsingItem();u.swing(InteractionHand.MAIN_HAND,true);
        u.performRangedAttack(aimed,1);weapon=now+25;
    }
    public void tick(FactionUnit u){
        var m=mount(u);
        if(m==null){
            var l=(ServerLevel)u.level();
            var obj=l.getEntity(u.getPersistentData().getUUID(MOUNT));
            if(obj instanceof Mob a&&paired(u,a)&&a.isAlive()&&!a.isVehicle()&&u.distanceToSqr(a)<36){
                u.startRiding(a,true);missing=0;
            }else if(++missing>120&&!u.isPassenger())release(u,null);
            return;
        }
        if(control==null||control.beast!=m){
            control=new Steer(m);m.goalSelector.addGoal(-10,control);
        }
        if(u.trip!=null&&u.trip.walk(u))return;
        var k=kind(m);
        int now=u.tickCount;
        var target=u.getTarget();
        BlockPos post=BlockPos.of(u.getPersistentData().getLong(POST));
        boolean ordered=u.field.active(),fixed=u.field.locked();
        boolean separate=split(u);
        if(ordered)post=u.field.advance(m,separate?prey!=null||aimed!=null:target!=null);
        if(separate){
            marksman(u,m,post,now);
            target=prey;
        }else if(aimed!=null||prey!=null){
            resetSplit(u);
        }
        if(target!=null&&(!u.canHarm(target)||target.distanceToSqr(Vec3.atCenterOf(post))>u.postRange()*u.postRange())){
            u.setTarget(null);target=null;
        }
        if(fixed){
            if(!u.field.inside(m)){go(m,Vec3.atBottomCenterOf(post),1,now);return;}
            m.getNavigation().stop();
            if(separate){
                if(target!=null&&m.distanceTo(target)<m.getBbWidth()+1.7&&m.hasLineOfSight(target))
                    attackMount(u,m,k,target,m.distanceTo(target),m.getBbWidth()+1.7,now);
                return;
            }
            if(target==null||!u.field.permits(target))return;
        }
        if(Pontoon.guide(m,target==null?Vec3.atBottomCenterOf(post):target.position())){
            endRun();u.setYRot(m.getYRot());u.setYBodyRot(m.getYRot());u.setYHeadRot(m.getYRot());return;
        }
        if(target==null){
            if(m.getTarget()!=null)m.setTarget(null);
            // A kill must not stop a galloping horse on the spot.
            if(k==Kind.HORSE&&!u.isArcher()&&now<runUntil&&pace>0){
                strike=null;
                Vec3 line=Vec3.directionFromRotation(0,course);
                pace*=.965;
                if(ridingLane(m,line,pace)){
                    m.setYRot(course);m.setYBodyRot(course);m.setYHeadRot(course);
                    u.setYRot(course);u.setYBodyRot(course);u.setYHeadRot(course);u.setXRot(0);
                    m.setDeltaMovement(line.x*pace,m.getDeltaMovement().y,line.z*pace);
                    return;
                }
            }
            endRun();
            if(k==Kind.HORSE&&!u.isArcher()){
                u.setYRot(m.yBodyRot);u.setYBodyRot(m.yBodyRot);u.setYHeadRot(m.yBodyRot);u.setXRot(0);
            }
            if(m.distanceToSqr(Vec3.atBottomCenterOf(post))>(ordered?1.35:12))go(m,Vec3.atBottomCenterOf(post),.96,now);
            else m.getNavigation().stop();
            return;
        }
        var delta=target.position().subtract(m.position());
        double d=delta.horizontalDistance(), reach=(m.getBbWidth()+target.getBbWidth())*.5+1.65;
        boolean clear=m.hasLineOfSight(target)&&Math.abs(delta.y)<m.getBbHeight()+1;
        var aim=target.getEyePosition().subtract(u.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        if(k==Kind.HORSE&&!u.isArcher()){
            horseMelee(u,m,target,yaw,d,clear,now);return;
        }
        if(!Float.isNaN(course))endRun();
        if(!separate||aimed==null){
            u.setYRot(yaw);u.setYHeadRot(yaw);u.setYBodyRot(yaw);
            u.setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));
        }
        if(k!=Kind.HORSE){
            if(m.getTarget()!=target)m.setTarget(target);
            m.getLookControl().setLookAt(target,35,30);
            if(d<reach+2){m.setYRot(yaw);m.setYHeadRot(yaw);m.setYBodyRot(yaw);}
            if(clear)attackMount(u,m,k,target,d,reach,now);
        }
        if(!separate&&u.isArcher()){
            if(u.distanceToSqr(target)>u.firingRange()*u.firingRange()||!u.hasLineOfSight(target))go(m,target.position(),1.05,now);
            else{
                Vec3 line=new Vec3(delta.x,0,delta.z).normalize();
                Vec3 side=new Vec3(-line.z,0,line.x).scale(((now/90)%2==0?1:-1)*5);
                if(!fixed)go(m,m.position().add(side).subtract(line.scale(d<9?5:0)),.87,now);
                if(now>=weapon){
                    if(u.gun()!=null){if(u.shootGun(target))weapon=now+8;}
                    else{u.swing(InteractionHand.MAIN_HAND,true);u.performRangedAttack(target,1);weapon=now+44;}
                }
            }
            return;
        }
        if(!separate&&clear&&d<=reach&&now>=weapon){
            u.swing(InteractionHand.MAIN_HAND,true);
            u.doHurtTarget(target);weapon=now+22;
        }
        if(k==Kind.ELEPHANT&&now<charge-220){m.getNavigation().stop();return;}
        if(!clear||d>reach-.4)go(m,target.position(),1.08,now);
        else m.getNavigation().stop();
    }
    private void go(Mob m,Vec3 dest,double speed,int now){
        if(kind(m)!=Kind.HORSE){
            steer(m,dest,speed,now);return;
        }
        if(now<nextPath)return;nextPath=now+9;
        var nav=m.getNavigation();
        Path path=nav.createPath(BlockPos.containing(dest),0);
        if(path==null||path.getNodeCount()<1)return;
        // Reject routes that fit the animal but put the rider inside a low ceiling.
        for(int i=0;i<path.getNodeCount();i++){
            var p=path.getEntityPosAtNode(m,i);
            var cap=new AABB(p.x-.31,p.y+m.getBbHeight()*.72,p.z-.31,p.x+.31,p.y+m.getBbHeight()+1.5,p.z+.31);
            if(!m.level().getBlockCollisions(m,cap).iterator().hasNext())continue;
            if(i<=1)return;path.truncateNodes(i);break;
        }
        nav.moveTo(path,speed);
    }
    // Both modded mounts reserve vanilla rider input for players. Steer through the
    // animal's collision box, retaining gravity, step handling and the pathfinder.
    void steer(Mob m,Vec3 dest,double speed,int now){
        Vec3 here=m.position(),line=dest.subtract(here).multiply(1,0,1);
        if(line.lengthSqr()<.2)return;
        var nav=m.getNavigation();
        var feet=m.getBoundingBox().deflate(.04);
        if(now>=nextPath||waypoint==null||here.distanceToSqr(waypoint)<.55){
            nextPath=now+7;waypoint=null;
            var path=nav.createPath(BlockPos.containing(dest),1);
            if(path!=null)for(int i=0;i<path.getNodeCount();i++){
                var p=path.getEntityPosAtNode(m,i);
                if(here.subtract(p).horizontalDistanceSqr()>.8){waypoint=p;break;}
            }
        }
        var direction=(waypoint!=null?waypoint.subtract(here):line).multiply(1,0,1).normalize();
        if(direction.dot(line.normalize())<0&&feet.getSize()>1
            &&!m.level().getBlockCollisions(m,feet.expandTowards(line.normalize().scale(2))).iterator().hasNext())direction=line.normalize();
        var probe=direction.scale(.52);
        var floor=BlockPos.containing(here.add(direction.scale(m.getBbWidth()/2+.35)).add(0,-.05,0));
        var world=m.level();
        if(!world.hasChunkAt(floor)||world.getBlockState(floor).isAir()&&world.getBlockState(floor.below()).isAir())return;
        if(!world.getFluidState(floor).isEmpty()||!world.getFluidState(floor.above()).isEmpty())return;
        double step=world.getBlockCollisions(m,feet.move(probe)).iterator().hasNext()?1:0;
        if(world.getBlockCollisions(m,feet.move(probe).move(0,step,0).expandTowards(0,1.35,0)).iterator().hasNext())return;
        if(step>0&&m.onGround())m.getJumpControl().jump();
        float yaw=(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
        float heading=net.minecraft.util.Mth.approachDegrees(m.getYRot(),yaw,11);
        m.setYRot(heading);m.setYBodyRot(heading);m.setYHeadRot(heading);
        double rate=Math.min(.37,m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*speed);
        if(Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw-heading))>55)rate*=.28;
        m.setDeltaMovement(direction.x*rate,m.getDeltaMovement().y,direction.z*rate);
    }
    private void attackMount(FactionUnit u,Mob m,Kind k,LivingEntity target,double d,double reach,int now){
        if(now<skill)return;
        try{
            if(k==Kind.ELEPHANT){
                if(d<=reach+.5){m.doHurtTarget(target);skill=now+24;}
                else if(d>6&&d<13&&now>=charge&&Boolean.TRUE.equals(m.getClass().getMethod("isTusked").invoke(m))
                       &&m.level().getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().minmax(target.getBoundingBox()),
                        e->e!=u&&e!=m&&Allies.friendly(m,e)).isEmpty()){
                    var anim=m.getClass().getField("ANIMATION_CHARGE_PREPARE");
                    m.getClass().getMethod("setAnimation",anim.getType()).invoke(m,anim.get(null));
                    charge=now+240;skill=now+30;
                }
            }else if(k==Kind.REX){
                if(now>=charge&&d<12&&m.level().getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().inflate(12),u::canHarm).size()>=2){
                    m.getClass().getMethod("onKeyPacket",Entity.class,int.class).invoke(m,u,2);
                    charge=now+240;skill=now+25;
                }else if(d<=reach+1){
                    // The native bite raycasts from the passenger, who may be shooting sideways.
                    // Supply the beast's own aim only during the synchronous skill invocation.
                    var ray=target.getBoundingBox().getCenter().subtract(u.getEyePosition());
                    float body=u.getYRot(),head=u.getYHeadRot(),pitch=u.getXRot();
                    try{
                        float yaw=(float)Math.toDegrees(Math.atan2(-ray.x,ray.z));
                        u.setYRot(yaw);u.setYHeadRot(yaw);
                        u.setXRot((float)-Math.toDegrees(Math.atan2(ray.y,ray.horizontalDistance())));
                        var type=m.getClass();
                        type.getMethod("onKeyPacket",Entity.class,int.class).invoke(m,u,3);
                        // The player ray can miss below a tall passenger. Bind only a
                        // newly started bite to the already validated melee target.
                        var anim=type.getMethod("getAnimation").invoke(m);
                        if(anim==type.getField("ANIMATION_BITE").get(null)
                            &&(int)type.getMethod("getAnimationTick").invoke(m)==0){
                            var victim=type.getDeclaredField("riderHitEntity");
                            if(victim.trySetAccessible())victim.set(m,target);
                        }
                    }finally{
                        u.setYRot(body);u.setYHeadRot(head);u.setXRot(pitch);
                    }
                    skill=now+24;
                }
            }
        }catch(ReflectiveOperationException ex){
            if(!warned)AwrMod.LOGGER.warn("Mounted ability unavailable for {}",m.getType(),ex);
            warned=true;skill=now+100;
        }
    }
}
