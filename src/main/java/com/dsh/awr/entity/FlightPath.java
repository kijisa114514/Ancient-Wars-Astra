package com.dsh.awr.entity;

import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import java.util.*;
import static java.lang.Math.*;

/** A distance-parametrised runway circuit in Minecraft blocks and ticks. */
public final class FlightPath {
    public static final double FLOOR=37/16d, RUN=32, R=34;
    public record Sample(Vec3 point,float yaw,float pitch,float bank,double speed,String stage){}
    private record Leg(Vec3 start,double angle,double curvature,double length){
        Vec3 at(double s){
            if(curvature==0)return start.add(dir(angle).scale(s));
            return start.add((sin(angle+curvature*s)-sin(angle))/curvature,0,
                (cos(angle)-cos(angle+curvature*s))/curvature);
        }
    }
    private record Route(List<Leg> legs,double length){
        Vec3 at(double s){
            for(var leg:legs){if(s<=leg.length)return leg.at(s);s-=leg.length;}
            var last=legs.getLast();return last.at(last.length);
        }
    }
    private static Vec3 dir(double a){return new Vec3(cos(a),0,sin(a));}
    private static double turn(double a,int sign){
        double t=(a*sign)%(2*PI);
        if(abs(t)<1e-7)return 0;
        return t<0?t+2*PI:t;
    }
    // Common tangents of the left/right turn circles. No pivot turns.
    private static Route route(Vec3 a,double h,Vec3 b,double k,double minLen){
        Route best=null;
        for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}){
            Vec3 ca=a.add(dir(h+i*PI/2).scale(R)),cb=b.add(dir(k+j*PI/2).scale(R));
            Vec3 d=cb.subtract(ca);double span=d.horizontalDistance(),off=(j-i)*R;
            if(span<=abs(off)+1e-5)continue;
            double q=atan2(d.z,d.x)-asin(off/span);
            double l=turn(q-h,i)*R,r=turn(k-q,j)*R,line=sqrt(span*span-off*off);
            if(l+line+r<minLen)continue;
            var first=new Leg(a,h,i/R,l);
            var middle=new Leg(first.at(l),q,0,line);
            var last=new Leg(middle.at(line),q,j/R,r);
            if(best==null||best.length>l+line+r)best=new Route(List.of(first,middle,last),l+line+r);
        }
        return best;
    }
    public final Vec3 home,goal;
    private final Vec3 forward,approach;
    private final Route outbound,inbound;
    public final double dive,over,pull,finals,touch,end;
    public final double release;

    private final double cruise,liftMargin;
    final int excluded, bearingBit;
    final boolean legacy;
    public FlightPath(Vec3 origin,float heading,Vec3 target){this(origin,heading,target,0);}
    FlightPath(Vec3 origin,float heading,Vec3 target,int excluded){this(origin,heading,target,excluded,false);}
    FlightPath(Vec3 origin,float heading,Vec3 target,int excluded,boolean legacy){
        this.excluded=excluded;this.legacy=legacy;
        int bestBit=0;
        home=origin;goal=target;
        double axis=toRadians(heading+90);forward=dir(axis);
        // Progressively raise the entire attack run, including the ballistic release solution.
        int attempt=legacy?0:Integer.bitCount(excluded);
        liftMargin=attempt<2?0:attempt<5?9:attempt<10?17:26;
        cruise=max(origin.y+35,target.y+36)+liftMargin;
        double score=Double.MAX_VALUE;Route out=null,back=null;
        Vec3 chosen=null;
        for(int n=0;n<24;n++){
            if((excluded&(1<<n))!=0)continue;
            double q=axis+n*PI/12;
            Vec3 v=dir(q);
            Route depart=route(home.add(forward.scale(54)),axis,goal.subtract(v.scale(68)),q,112);
            Route arrive=route(goal.add(v.scale(85)),q,home.subtract(forward.scale(132)),axis,45);
            if(depart==null||arrive==null)continue;
            double cost=depart.length+arrive.length;
            if(cost<score){bestBit=1<<n;score=cost;out=depart;back=arrive;chosen=v;}
        }
        if(chosen==null)throw new IllegalArgumentException("No circuit");
        bearingBit=bestBit;outbound=out;inbound=back;approach=chosen;
        dive=54+outbound.length;over=dive+68;pull=over+85;finals=pull+inbound.length;touch=finals+100;end=touch+RUN;
        // Match the primed TNT entity's discrete movement to the marked block.
        double best=Double.MAX_VALUE,at=over-14;
        for(double s=over-39;s<over-3;s+=.125){
            var point=position(s).add(0,-1.35,0);
            var velocity=velocity(s);
            for(int t=1;t<=50;t++){
                velocity=velocity.add(0,-.04,0);
                point=point.add(velocity);
                if(point.y<=target.y){
                    double miss=point.subtract(target).horizontalDistance();
                    if(miss<best){best=miss;at=s;}
                    break;
                }
                velocity=velocity.scale(.98);
            }
        }
        release=at;
    }
    public static double ease(double t){t=Mth.clamp(t,0,1);return t*t*(3-2*t);}
    private static double mix(double a,double b,double t){return a+(b-a)*ease(t);}
    private static double hermite(double a,double b,double da,double db,double t){
        return mix(a,b,t)+t*(1-t)*(da*(1-t)-db*t);
    }
    private Vec3 horizontal(double s){
        if(s<=54)return home.add(forward.scale(s));
        if(s<dive)return outbound.at(s-54);
        if(s<pull)return goal.add(approach.scale(s-over));
        if(s<finals)return inbound.at(s-pull);
        return home.add(forward.scale(s-end));
    }
    private double height(double s){
        double runway=home.y+FLOOR;
        if(s<=RUN)return runway;
        if(s<dive)return mix(runway,cruise,(s-RUN)/120);
        double low=goal.y+liftMargin,back=home.y+29+liftMargin;
        double p=s-over;
        if(p< -16)return hermite(cruise,low+16,0,-.59*52,(p+68)/52);
        if(p<10)return hermite(low+16,low+8.33,-.59*26,0,(p+16)/26);
        if(s<pull)return mix(low+8.33,back,(p-10)/75);
        if(s<finals)return back;
        if(s<touch)return mix(back,runway,(s-finals)/100);
        return runway;
    }
    private Vec3 position(double s){
        var p=horizontal(s);return new Vec3(p.x,height(s),p.z);
    }
    private double speed(double s){
        if(s<RUN)return sqrt(.0004+.46*max(0,s)/RUN);
        if(s<dive)return mix(.6785,.86,(s-RUN)/102);
        if(s<over)return mix(.86,1.10,(s-dive)/68);
        if(s<pull)return mix(1.1,.81,(s-over)/85);
        if(s<finals)return .81;
        if(s<touch)return mix(.81,.61,(s-finals)/100);
        return .61*sqrt(max(0,(end-s)/RUN));
    }
    public Vec3 velocity(double s){return position(s+.25).subtract(position(s-.25)).normalize().scale(speed(s));}
    private double heading(double s){
        var v=horizontal(s+.6).subtract(horizontal(s-.6));
        return toDegrees(atan2(-v.x,v.z));
    }
    public Sample sample(double s){
        double v=speed(s);
        double pitch=toDegrees(atan((height(s+1)-height(s-1))/2));
        double rate=Mth.wrapDegrees(heading(s+8)-heading(s-8))/16;
        double bank=toDegrees(atan(toRadians(rate)*v*v/.04));
        double trim=2;
        if(s<RUN+20)trim=10.1-9*ease(s/21)+6*ease((s-21)/11)-5*ease((s-32)/20);
        if(s>touch-20)trim=2+3*ease((s-touch+20)/20)+5.1*ease((s-touch)/26);
        pitch+=trim;
        double lift=FLOOR*(cos(toRadians(pitch))-1)-29/16d*sin(toRadians(pitch));
        Vec3 point=position(s).add(0,lift*(1-ease((s-RUN)/16))* (s<55?1:0)+lift*ease((s-touch+12)/12),0);
        String phase=s<RUN?"滑跑":s<152?"爬升":s<dive?"进入航线":s<over+10?"俯冲":s<pull?"拉起":s<finals?"返航":s<touch-18?"进近":s<touch?"拉平":"减速";
        return new Sample(point,(float)heading(s),(float)pitch,(float)bank,v,phase);
    }
    public double next(double s){
        double v=speed(s);double grade=(height(s+1)-height(s-1))*.5;
        return min(end,s+max(.015,v)/sqrt(1+grade*grade));
    }
}