package com.dsh.awr.entity;

import com.dsh.awr.guard.Guard;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import net.minecraft.util.Mth;

public final class HeavyLadder {
    final SiegeEngine e;
    private final java.util.List<java.util.List<FactionUnit>> lanes=java.util.List.of(
        new java.util.ArrayList<>(),new java.util.ArrayList<>());
    HeavyLadder(SiegeEngine engine){e=engine;driver=new LadderDriver(engine);}
    public record Pose(double angle,double extension){}
    private static double ease(double a,double b,double t){
        double v=Math.clamp((t-a)/(b-a),0,1);return v*v*(3-2*v);
    }
    public static Pose pose(int h,double t){
        double d=16*h-23,end=Math.sqrt(94*94+d*d-100);
        return new Pose((Math.atan2(d,94)+Math.atan2(10,end))*ease(.15,.59,t),(end-76)*.5*ease(.59,.87,t));
    }
    public int height(){return Math.abs(e.ladderState())/128;}
    public boolean ready(){return e.isAlive()&&e.ladderState()>0&&e.ladderState()%128==100;}
    Vec3 point(double x,double y,double z){
        return e.position().add(new Vec3(x,y,z).yRot(-e.getYRot()*Mth.DEG_TO_RAD));
    }
    static double side(int i){return i==0?-.55:.55;}
    Vec3 entry(int i){return point(side(i),0,-4.35);}
    public Vec3 rally(int i){var p=point((i-1.5)*1.8,height(),7.9);return open(p)?p:point((i<2?-1:1)*(1.7+1.15*(i%2)),height(),5.15);}
    Vec3 exit(int i){return point(side(i),height(),5.65);}
    private boolean floor(Vec3 p){
        var b=BlockPos.containing(p.add(0,-.08,0));
        return e.level().hasChunkAt(b)&&e.level().getBlockState(b).isFaceSturdy(e.level(),b,net.minecraft.core.Direction.UP);
    }
    boolean open(Vec3 p){
        return floor(p)&&e.level().noCollision(e,new AABB(p.x-.31,p.y+.01,p.z-.31,p.x+.31,p.y+1.96,p.z+.31));
    }
    private final LadderDriver driver;
    private int still;
    private Vec3 last;
    private float yaw;
    private LadderSite site(){return new LadderSite(e,e.position(),net.minecraft.core.Direction.fromYRot(e.getYRot()));}
    boolean stopped(){
        return still>=8&&e.onGround()&&!e.isInWater()&&!e.isInLava()&&!e.followingRoute()&&!e.deployment.active()
            &&e.getDeltaMovement().horizontalDistanceSqr()<.0001;
    }
    String raise(int requested){
        if(e.ladderLocked()||!e.isAlive()||e.packed()||!stopped())return "请在干燥平地停车至少 0.4 秒";
        var site=site();
        float heading=site.forward().toYRot();
        if(Math.abs(Mth.wrapDegrees(e.getYRot()-heading))>10)return "请正对墙面，方向偏差需在 10° 以内";
        int h=requested==0?site.detect():requested;
        String reason=site.check(h,true);
        if(reason!=null)return reason;
        e.setYRot(heading);e.setYBodyRot(heading);e.setDeltaMovement(Vec3.ZERO);
        e.ladderState(h*128+1);
        e.playSound(SoundEvents.ANVIL_USE,.6f,.8f);
        return null;
    }
    public void key(Player p){
        if(e.getOperator()!=p||!e.getFaction().equals("player")||e.level().isClientSide)return;
        clear();
        String msg;
        if(!e.ladderLocked()){
            String reason=raise(0);msg=reason==null?"正在架设 · "+height()+" 格":reason;
        }else if(!ready())msg="等待云梯完成动作";
        else if(occupied())msg="有人正在登梯，无法收梯";
        else{e.ladderState(-e.ladderState());msg="正在收梯";}
        p.displayClientMessage(Component.literal(msg),true);
    }
    boolean valid(int h){return site().check(h,false)==null;}
    Vec3 surface(int i,int h,double t){
        Pose p=pose(h,1);
        double u=t*(76+2*p.extension),s=Math.sin(p.angle),c=Math.cos(p.angle);
        double r=-5*ease(71,81,u)-5*ease(71+p.extension,81+p.extension,u);
        return point(side(i),(27+s*u+c*r)/16,(-32+c*u-s*r)/16);
    }
    void clear(){
        for(var lane:lanes)lane.removeIf(v->!v.isAlive()||v.isPassenger()||v.level()!=e.level()||v.crossing.bridge!=this);
    }
    private boolean occupied(){return !lanes.get(0).isEmpty()||!lanes.get(1).isEmpty();}
    boolean available(int i){
        clear();
        var lane=lanes.get(i);
        return lane.isEmpty()||lane.getLast().crossing.pastRamp();
    }
    void enter(int i,FactionUnit unit){lanes.get(i).add(unit);}
    void leave(int i,FactionUnit unit){lanes.get(i).remove(unit);}
    // A blocked landing must propagate back down the file, even on a steep ladder.
    boolean closeBehind(int i,FactionUnit unit,Vec3 step){
        var lane=lanes.get(i);
        int at=lane.indexOf(unit);
        if(at<=0)return false;
        var ahead=lane.get(at-1);
        return ahead.getBoundingBox().intersects(unit.getBoundingBox().move(step).inflate(.24,.18,.24));
    }
    private int retry;
    boolean prepare(FactionUnit soldier,Vec3 target){
        // Only the ladder's own crew may open a parked AI rig. No target assignment here.
        if(e.ladderLocked()||e.tickCount<retry||!e.isAlive()||e.isVehicle()||!e.onGround()
           ||e.deployment.active()||e.packed()||e.getFaction().isBlank()||"player".equals(e.getFaction())
           ||!e.getFaction().equals(soldier.getFaction())||soldier.isArcher()
           ||soldier.distanceToSqr(e)>18*18||Math.abs(soldier.getY()-e.getY())>1.25)return false;
        int h=(int)Math.round(target.y-e.getY());
        if(h<2||h>12||Math.abs(target.y-e.getY()-h)>.6)return false;
        Vec3 delta=target.subtract(site().point(0,h,4.5));
        if(delta.lengthSqr()>14*14||delta.dot(site().point(0,0,1).subtract(e.position()))<-.5)return false;
        retry=e.tickCount+25;
        return raise(h)==null;
    }
    public void use(Player player){
        if(!e.isLadder()||!e.getFaction().equals("player")||e.deployment.active()||e.isVehicle()&&!ready()||player.isSpectator())return;
        String msg;
        clear();
        if(e.ladderState()==0){
            String reason=raise(0);
            msg=reason==null?"正在展开云梯 · "+height()+" 格":reason;
        }else if(player.isShiftKeyDown()){
            if(occupied())msg="有人正在登梯，请稍候";
            else{e.ladderState(-Math.abs(e.ladderState()));msg="正在收梯";}
        }else if(ready()){
            int n=0;
            for(Guard g:e.level().getEntitiesOfClass(Guard.class,e.getBoundingBox().inflate(28)))
                if(g.assault(player,this))n++;
            msg="已命令 "+n+" 名亲卫登城 · 潜行空手右键收梯";
        }else msg="云梯动作中";
        player.displayClientMessage(Component.literal(msg),true);
    }
    void tick(){
        int state=e.ladderState();
        if(state==0){
            boolean quiet=last!=null&&last.distanceToSqr(e.position())<.0001&&Math.abs(Mth.wrapDegrees(e.getYRot()-yaw))<.1;
            still=quiet&&e.onGround()&&!e.followingRoute()?Math.min(20,still+1):0;
            last=e.position();yaw=e.getYRot();driver.tick();return;
        }
        still=0;last=null;
        clear();
        int frame=Math.abs(state)%128;
        if(state>0&&e.tickCount%10==0&&!valid(height())){state=-state;e.ladderState(state);}
        if(state>0&&frame==100)return;
        if(frame%16==1)e.playSound(SoundEvents.PISTON_EXTEND,.45f,.68f);
        e.ladderState(state<0&&frame<=1?0:state+1);
        if(ready())e.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,1,.8f);
    }
}


