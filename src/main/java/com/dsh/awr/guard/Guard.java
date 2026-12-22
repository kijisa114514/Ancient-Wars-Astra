package com.dsh.awr.guard;

import com.dsh.awr.entity.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

public final class Guard extends FactionUnit {
    private ServerPlayer owner;
    @Override public java.util.UUID lord(){return owner==null?null:owner.getUUID();}
    GuardBook.Member member;
    private int delay,draw,nextPath,side=1,stuck,expires;
    public Guard(EntityType<? extends Guard> type,Level level){super(type,level);xpReward=0;}
    @Override protected void registerGoals(){goalSelector.addGoal(0,new FloatGoal(this));}
    public void style(int index){
        setFaction("player");setRole("guard");setVariant(""+index);
        setCustomName(net.minecraft.network.chat.Component.literal(GuardBook.NAMES[index]));
    }
    void bind(ServerPlayer player,GuardBook.Squad squad,GuardBook.Member record){
        owner=player;member=record;style(member.index);
        setHealth(member.hp);setCanPickUpLoot(false);
        for(int i=0;i<6;i++){
            setItemSlot(GuardBook.SLOTS[i],member.items[i]);
            setDropChance(GuardBook.SLOTS[i],0);
        }
    }
    @Override protected boolean shouldDropLoot(){return false;}
    @Override public void die(DamageSource source){
        super.die(source);
        if(isDeadOrDying()&&member!=null)member.dead(this);
    }
    @Override public boolean canHarm(Entity e){
        if(!(e instanceof LivingEntity t)||!t.isAlive()||t==this||t==owner||t.isSpectator()||t instanceof Guard
            ||t instanceof AwrWorkerEntity||t instanceof AwrCourierEntity||t instanceof Player
            ||t instanceof TamableAnimal pet&&pet.isTame()||owner==null||owner.isAlliedTo(t)||member.mode==3)return false;
        if(t instanceof FactionUnit||t instanceof SiegeEngine)return super.canHarm(t);
        return member.mode!=0||t instanceof Enemy;
    }
    void order(LivingEntity e){
        if(canHarm(e)&&e.level()==level()&&owner.distanceToSqr(e)<=(isArcher()?spottingRange()*spottingRange():32*32)){
            setTarget(e);expires=tickCount+400;nextPath=0;
        }
    }
    void cease(){
        setTarget(null);getNavigation().stop();setShielding(false);stopUsingItem();draw=nextPath=0;
    }
    private Vec3 landing;
    private int holdUntil;
    public boolean assault(Player p,HeavyLadder b){
        if(owner!=p||!crossing.command(b))return false;
        landing=b.rally(member.index);holdUntil=tickCount+1200;
        cease();stuck=0;return true;
    }
    @Override public void tick(){
        super.tick();
        if(level().isClientSide||!isAlive())return;
        if(member==null||member.live!=this||owner==null||owner.isRemoved()||owner.level()!=level()){
            discard();return;
        }
        if(delay>0)delay--;
        double away=distanceToSqr(owner);
        if(crossing.tick(getTarget()==null?owner.position():getTarget().position())){stuck=0;return;}
        if(landing!=null&&(tickCount>holdUntil||away>32*32))landing=null;
        if(landing!=null&&Math.abs(getY()-landing.y)<1.5&&getTarget()==null){
            if(tickCount%10==0&&distanceToSqr(landing)>.49)getNavigation().moveTo(landing.x,landing.y,landing.z,1);
            if(member.mode!=0||tickCount%10!=member.index*2)return;
        }
        if(away>36*36||stuck>100){cease();member.remove();member.retry=0;return;}
        LivingEntity t=getTarget();
        if(t!=null&&(!canHarm(t)||t.level()!=level()||owner.distanceToSqr(t)>(isArcher()?spottingRange()*spottingRange():32*32)||away>25*25||
            member.mode!=0&&tickCount>expires)){cease();t=null;}
        if(t==null&&member.mode==0&&away<18*18&&tickCount%10==member.index*2){
            double radius=isArcher()?spottingRange():22;
            double closest=radius*radius;
            for(var candidate:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(radius,isArcher()?24:10,radius),this::canHarm)){
                double d=distanceToSqr(candidate);
                if(d<closest&&owner.distanceToSqr(candidate)<(isArcher()?radius*radius:28*28)&&hasLineOfSight(candidate)){closest=d;t=candidate;}
            }
            if(t!=null){setTarget(t);nextPath=0;}
        }
        if(t==null){
            if(landing!=null&&Math.abs(getY()-landing.y)<1.5)return;
            if(away>10*10&&getDeltaMovement().horizontalDistanceSqr()<.001)stuck++;else stuck=0;
            if(tickCount>=nextPath){
                nextPath=tickCount+8;
                double a=member.index*Math.PI/2+Math.PI/4;
                Vec3 dest=owner.position().add(2.6*Math.cos(a),0,2.6*Math.sin(a));
                boolean escort=owner.getVehicle() instanceof SiegeEngine v&&v.isLadder();
                if(escort){
                    var vehicle=owner.getVehicle();
                    Vec3 flank=new Vec3((member.index%2==0?-1:1)*3.8,0,member.index<2?1.35:-2.6);
                    dest=vehicle.position().add(flank.yRot((float)-Math.toRadians(vehicle.getYRot())));
                }
                if(distanceToSqr(dest)>(escort?.65:3))getNavigation().moveTo(dest.x,dest.y,dest.z,away>64?1.28:1.04);
                else getNavigation().stop();
            }
            return;
        }
        stuck=0;
        getLookControl().setLookAt(t,45,45);
        if(isArcher())ranged(t);else melee(t);
    }
    private void melee(LivingEntity t){
        draw=0;
        double reach=1.65+t.getBbWidth()*.5;
        if(distanceToSqr(t)>reach*reach||!hasLineOfSight(t)){
            if(tickCount>=nextPath){getNavigation().moveTo(t,1.15);nextPath=tickCount+6;}
            return;
        }
        getNavigation().stop();
        if(delay==0){
            setShielding(false);swing(InteractionHand.MAIN_HAND);
            doHurtTarget(t);delay=20;
        }
    }
    private boolean lane(Vec3 at,LivingEntity t){
        Vec3 hit=t.getBoundingBox().getCenter();
        if(level().clip(new ClipContext(at,hit,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)return false;
        for(var a:level().getEntities(this,new AABB(at,hit).inflate(.6),e->e instanceof LivingEntity&&e!=t&&!e.isSpectator()))
            if(a.getBoundingBox().inflate(.22).clip(at,hit).isPresent())return false;
        return true;
    }
    private void ranged(LivingEntity t){
        double d=distanceTo(t);
        boolean clear=d<=firingRange()&&lane(getEyePosition(),t);
        if(tickCount>=nextPath){
            if(!clear||d<6||d>firingRange()*.8||delay>0||getNavigation().isDone())reposition(t,d,clear);
            nextPath=tickCount+(clear?22:10);
        }
        if(isShielding()||d>firingRange()){
            if(!isShielding())stopUsingItem();
            draw=0;return;
        }
        if(delay>0)return;
        if(gun()!=null){
            if(!clear||gun().rocket&&d<6){draw=0;return;}
            if(++draw>=gun().aim()&&shootGun(t)){delay=gun().cycle()-gun().aim();draw=0;}
            return;
        }
        if(draw==0)startUsingItem(InteractionHand.MAIN_HAND);
        draw=Math.min(20,draw+1);
        if(!clear)return;
        if(draw>=20){
            performRangedAttack(t,1);stopUsingItem();delay=24;draw=0;
        }
    }
    private void reposition(LivingEntity target,double distance,boolean clear){
        Vec3 v=position().subtract(target.position()).multiply(1,0,1).normalize();
        if(v.lengthSqr()<.01)v=new Vec3(1,0,0);
        var nav=getNavigation();
        double back=distance<6?5:distance>firingRange()*.8?-5:0;
        // Prefer the same flank until we regain a safe lane. Approach obliquely
        // when a melee squad is screening the target at point-blank distance.
        for(int offset:new int[]{side*4,-side*4,side*7,-side*7,0,side*10,-side*10,side*12,-side*12}){
            double advance=Math.abs(offset)>=10?9-distance:back;
            var point=position().add(v.scale(advance)).add(-v.z*offset,0,v.x*offset);
            if(point.distanceToSqr(owner.position())>23*23||point.distanceToSqr(position())<2)continue;
            for(int y:new int[]{0,1,-1}){
                var pos=BlockPos.containing(point).above(y);
                if(!level().getBlockState(pos.below()).isFaceSturdy(level(),pos.below(),Direction.UP)
                    ||!level().getFluidState(pos).isEmpty()||!lane(Vec3.atBottomCenterOf(pos).add(0,getEyeHeight(),0),target))continue;
                var path=nav.createPath(pos,0);
                if(path!=null&&path.canReach()&&nav.moveTo(path,distance<6?1.2:.9)){if(offset!=0)side=(clear?-1:1)*Integer.signum(offset);return;}
            }
        }
        if(!clear&&distance>6){
            Vec3 flank=position().add(v.scale(-3)).add(-v.z*side*5,0,v.x*side*5);
            if(flank.distanceToSqr(owner.position())>23*23||!nav.moveTo(flank.x,flank.y,flank.z,1.05)){
                side=-side;nav.moveTo(target,1.05);
            }
        }
    }
}

