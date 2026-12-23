package com.dsh.awr.entity;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// One-block routing for wide vehicles. Nodes describe the bottom of the entire
// collision box, not the block under the centre (which can be several steps lower).
final class GroundDrive {
    private final SiegeEngine v;
    private final Deque<Vec3> path=new ArrayDeque<>();
    private Vec3 destination;
    private double lastY=Double.NaN;
    private int stalled, retries;
    private boolean order;
    private float pitch,previousPitch,roll,previousRoll,lift,previousLift;
    GroundDrive(SiegeEngine vehicle){v=vehicle;}
    float pitch(float f){return Mth.lerp(f,previousPitch,pitch);}
    float roll(float f){return Mth.lerp(f,previousRoll,roll);}
    float lift(float f){return Mth.lerp(f,previousLift,lift);}
    private double radius(){return v.getBbWidth()*.5;}
    private double top(double x,double y,double z,int depth){
        Level world=v.level();
        for(int dy=0;dy<=depth;dy++){
            BlockPos pos=BlockPos.containing(x,y-dy,z);
            var shape=world.getBlockState(pos).getCollisionShape(world,pos);
            if(shape.isEmpty())continue;
            double surface=shape.max(Direction.Axis.Y,x-pos.getX(),z-pos.getZ());
            if(Double.isFinite(surface))return pos.getY()+surface;
        }
        return Double.NaN;
    }
    // Project the belly onto the world XZ plane. The largest vertical correction
    // over a clipped rectangle occurs at a box corner or a clipped hull edge.
    private static final class Support {
        final double sin,cos,grade,bank,side,reach,shear;
        final double[] xs=new double[4],zs=new double[4];
        double minLift=Double.NEGATIVE_INFINITY;
        Support(double yaw,double pitch,double roll,double width,double length){
            sin=Math.sin(yaw);cos=Math.cos(yaw);
            grade=Math.tan(pitch);bank=Math.tan(roll)/Math.cos(pitch);
            side=width*Math.cos(roll);reach=length*Math.cos(pitch);
            shear=Math.sin(pitch)*Math.tan(roll);
            for(int i=0;i<4;i++){
                double u=i==0||i==3?-side:side;
                double f=(i<2?-reach:reach)-shear*u;
                xs[i]=cos*u-sin*f;zs[i]=sin*u+cos*f;
            }
        }
        void point(double x,double z,double h){
            double u=x*cos+z*sin,f=z*cos-x*sin;
            if(Math.abs(u)<=side+1e-6 && Math.abs(f+shear*u)<=reach+1e-6)
                minLift=Math.max(minLift,h-f*grade-u*bank);
        }
        void contact(double x0,double x1,double z0,double z1,double h){
            point(x0,z0,h);point(x0,z1,h);point(x1,z0,h);point(x1,z1,h);
            for(int i=0;i<4;i++){
                int j=(i+1)&3;
                double x=xs[i],z=zs[i],dx=xs[j]-x,dz=zs[j]-z,lo=0,hi=1;
                if(Math.abs(dx)<1e-7){if(x<x0||x>x1)continue;}
                else{
                    double a=(x0-x)/dx,b=(x1-x)/dx;
                    lo=Math.max(lo,Math.min(a,b));hi=Math.min(hi,Math.max(a,b));
                }
                if(Math.abs(dz)<1e-7){if(z<z0||z>z1)continue;}
                else{
                    double a=(z0-z)/dz,b=(z1-z)/dz;
                    lo=Math.max(lo,Math.min(a,b));hi=Math.min(hi,Math.max(a,b));
                }
                if(lo>hi)continue;
                point(x+dx*lo,z+dz*lo,h);point(x+dx*hi,z+dz*hi,h);
            }
        }
    }
    private double length(){
        return switch(v.getEngineType()){
            case T35->3.75;case M50_ONTOS->1.56;case BATTERING_RAM->1.95;case HEAVY_LADDER->1.75;
            case TREBUCHET_MOBILE->1.78;case PAK36->1.0;case ZIS3->1.2;
            case HWACHA,CHEST_CART->1.1;default->1.5;
        };
    }
    private double width(){
        return switch(v.getEngineType()){
            case T35->1.65;case M50_ONTOS->1.39;case BATTERING_RAM,HWACHA->1.56;case HEAVY_LADDER->1.875;
            case PAK36->.95;case ZIS3->1.46;case CHEST_CART->1.18;default->1.32;
        };
    }
    // Only include a high tread beyond the collision box if a lower step leads to it.
    // A vertical wall next to the vehicle must not lift the chassis onto its roof.
    private boolean connected(double cx,double cy,double cz,double x,double y,double z){
        if(y<=cy+1.001)return true;
        if(y>cy+3.001)return false;
        double dx=Math.signum(cx-x),dz=Math.signum(cz-z);
        boolean sx=Math.abs(cx-x)>=.5,sz=Math.abs(cz-z)>=.5;
        for(int i=0;i<2;i++){
            if(i==0?!sx:!sz)continue;
            double xx=x+(i==0?dx:0),zz=z+(i==1?dz:0);
            double lower=top(xx,y-.001,zz,2);
            if(lower<y-.001 && lower>=y-1.001 && connected(cx,cy,cz,xx,lower,zz))return true;
        }
        return false;
    }
    private double tread(double x,double z){
        double y=v.getY();
        double h=top(x,y+3.01,z,9);
        if(h<=y+1.001)return h;
        if(!Double.isFinite(h))return Double.NaN;
        return connected(v.getX(),y,v.getZ(),Math.floor(x)+.5,h,Math.floor(z)+.5)?h:Double.NaN;
    }
    float contactLift(double x,double y,double z,float yaw,float p,float r){
        double a=length(),b=width(),radius=Math.hypot(a,b);
        Support support=new Support(Math.toRadians(yaw),Math.toRadians(p),Math.toRadians(r),b,a);
        AABB region=new AABB(x-radius,y-4,z-radius,x+radius,y+3.0001,z+radius);
        for(var shape:v.level().getBlockCollisions(v,region)){
            shape.forAllBoxes((x0,y0,z0,x1,y1,z1)->{
                if(connected(x,y,z,(x0+x1)*.5,y1,(z0+z1)*.5))support.contact(x0-x,x1-x,z0-z,z1-z,y1-y);
            });
        }
        if(!Double.isFinite(support.minLift))return 0;
        // Track cleats extend slightly below the authored origin. During a fall
        // never pull the chassis down to a landing surface before the entity lands.
        double pad=v.getEngineType()==SiegeEngine.Type.M50_ONTOS?.065:.035;
        return (float)(Math.max(support.minLift, -radius*Math.sin(Math.toRadians(Math.abs(p)+Math.abs(r))))+pad);
    }


    void sample(){
        previousPitch=pitch;previousRoll=roll;previousLift=lift;
        double half=length(),side=width()*.85;
        double angle=Math.toRadians(v.getYRot()),sin=Math.sin(angle),cos=Math.cos(angle);
        double forward=0,across=0,weight=0,denom=0;
        // Fit a plane to left and right contact strips. Missing ground is not a wheel contact.
        for(int i=-3;i<=3;i++){
            double f=i*half/3;
            double a=tread(v.getX()-sin*f-cos*side,v.getZ()+cos*f-sin*side);
            double b=tread(v.getX()-sin*f+cos*side,v.getZ()+cos*f+sin*side);
            if(!Double.isFinite(a)||!Double.isFinite(b))continue;
            double h=(a+b)*.5-v.getY();
            forward+=f*h;across+=(b-a)/(2*side);weight++;denom+=f*f;
        }
        float p=0,r=0;
        if(weight>=5 && denom>0 && !v.isInWater()){
            p=(float)Math.toDegrees(Math.atan(forward/denom));
            r=(float)Math.toDegrees(Math.atan(across/weight));

        }
        pitch=Mth.approach(pitch,Mth.clamp(p,-45,45),3.5f);
        roll=Mth.approach(roll,Mth.clamp(r,-22,22),2.5f);
        float support=contactLift(v.getX(),v.getY(),v.getZ(),v.getYRot(),pitch,roll);
        // Smooth the world-space support height, never the offset alone: the
        // collision box steps up instantaneously even though the mesh must not.
        double oldBase=Double.isNaN(lastY)?v.getY()+support:lastY+previousLift;
        lift=Math.max(support,(float)(oldBase-v.getY()-.24));
        if(lift>support+1 || v.isInWater())lift=support;
        lastY=v.getY();
    }
    private double floor(double x,double y,double z){
        double w=radius()-.0001;
        AABB sweep=new AABB(x-w,y-1.001,z-w,x+w,y+1.0001,z+w);
        Level world=v.level();
        if(!world.getWorldBorder().isWithinBounds(sweep) ||
           !world.hasChunkAt(BlockPos.containing(x-w,y,z-w)) || !world.hasChunkAt(BlockPos.containing(x+w,y,z+w)))return Double.NaN;
        double height=Double.NEGATIVE_INFINITY;
        for(var s:world.getBlockCollisions(v,sweep))height=Math.max(height,s.max(Direction.Axis.Y));
        if(!Double.isFinite(height)||Math.abs(height-y)>1.00001)return Double.NaN;
        AABB body=new AABB(x-w,height+.0001,z-w,x+w,height+v.getBbHeight(),z+w);
        if(world.getBlockCollisions(v,body).iterator().hasNext())return Double.NaN;
        return height;
    }
    private boolean supported(double x,double y,double z,double dx,double dz){
        double k=(v.isBridge()?2.1:radius())/Math.max(Math.abs(dx),Math.abs(dz));
        if(!Double.isFinite(k))return true;
        double px=x+dx*k,pz=z+dz*k;
        var pos=BlockPos.containing(px,y+.01,pz);
        if(!v.level().getFluidState(pos).isEmpty() || !v.level().getFluidState(pos.below()).isEmpty())return false;
        double ground=top(px,y+1.0001,pz,(int)Math.ceil(v.getBbWidth())+3);
        return Double.isFinite(ground)&&(!v.engineering()||ground>=y-1.001);
    }
    private boolean infantry(Entity e){
        return (v.engineering()||v.deployment.active())&&e instanceof FactionUnit f&&!f.isPassenger()&&!f.isVehicle()
            &&f.isAlive()&&!v.getFaction().isBlank()&&v.getFaction().equals(f.getFaction());
    }
    private void clearLane(Vec3 step){
        if(!v.engineering()&&!v.deployment.active()||v.level().isClientSide||step.horizontalDistanceSqr()<.00001)return;
        Vec3 ahead=step.multiply(1,0,1).normalize();
        Vec3 side=new Vec3(ahead.z,0,-ahead.x);
        double width=v.isBridge()?4.8:3.1;
        var zone=v.getBoundingBox().expandTowards(ahead.scale(9)).inflate(1.9,0,1.9);
        for(var f:v.level().getEntitiesOfClass(FactionUnit.class,zone,this::infantry)){
            var rel=f.position().subtract(v.position());
            double x=rel.dot(side);
            if(rel.dot(ahead)<-2||Math.abs(x)>=width)continue;
            double sign=Math.abs(x)<.12?((f.getId()&1)==0?1:-1):Math.signum(x);
            f.makeWay(side.scale(sign),width-Math.abs(x));
        }
    }
    boolean pass(Vec3 step){
        double x=v.getX()+step.x,z=v.getZ()+step.z;
        double h=floor(x,v.getY(),z);
        if(!Double.isFinite(h)||!supported(x,v.getY(),z,step.x,step.z))return false;
        AABB next=v.getBoundingBox().move(step.x,h-v.getY(),step.z);
        clearLane(step);
        return v.level().getEntities(v,next,e->e instanceof LivingEntity && !infantry(e) && !(e instanceof SiegeEngine b&&b.isBridge()&&b.bridge.open()) && !(e.getVehicle() instanceof SiegeEngine b&&b.isBridge()&&b.bridge.open()) && !v.hasPassenger(e) && !e.isSpectator()).isEmpty();
    }
    private record Node(BlockPos pos,double cost,double priority,Node prev){}
    boolean plan(Vec3 goal,boolean explicit){
        boolean delivery=v.deployment.active();
        if(v.position().distanceToSqr(goal)>(delivery?400*400:64*64))return false;
        var claim=delivery?com.dsh.awr.territory.TerritoryManager.get((net.minecraft.server.level.ServerLevel)v.level()).claimContaining(v.blockPosition()).orElse(null):null;
        BlockPos start=v.blockPosition(),end=BlockPos.containing(goal);
        PriorityQueue<Node> queue=new PriorityQueue<>(Comparator.comparingDouble(Node::priority));
        Map<BlockPos,Double> seen=new HashMap<>();
        queue.add(new Node(start,0,0,null));seen.put(start,0d);
        for(int limit=0;!queue.isEmpty() && limit<(delivery?6000:1200);limit++){
            Node n=queue.remove();BlockPos p=n.pos();
            if(n.cost()>seen.get(p))continue;
            if(p.getX()==end.getX() && p.getZ()==end.getZ() && (!explicit||Math.abs(p.getY()-end.getY())<=1)){
                path.clear();destination=goal;order=explicit;stalled=0;
                for(Node back=n;back.prev()!=null;back=back.prev())path.addFirst(Vec3.atBottomCenterOf(back.pos()));
                return true;
            }
            for(var dir:Direction.Plane.HORIZONTAL){
                BlockPos q=p.relative(dir);
                if(delivery&&(claim==null||!claim.contains(q)))continue;
                double x=q.getX()+.5,z=q.getZ()+.5;
                double h=floor(x,p.getY(),z);
                if(!Double.isFinite(h)||!supported(x,p.getY(),z,dir.getStepX(),dir.getStepZ()))continue;
                if(delivery){
                    AABB b=v.getBoundingBox().move(x-v.getX(),h-v.getY(),z-v.getZ());
                    if(!v.level().getEntities(v,b,t->t instanceof SiegeEngine eng&&!(eng.isBridge()&&eng.bridge.open())&&t.isAlive()).isEmpty())continue;
                }
                q=BlockPos.containing(x,h+.00001,z);
                double cost=n.cost()+1+Math.abs(h-p.getY())*.3;
                if(n.prev()!=null && !p.subtract(n.prev().pos()).equals(q.subtract(p)))cost+=.45;
                if(cost>=seen.getOrDefault(q,Double.MAX_VALUE))continue;
                seen.put(q,cost);
                queue.add(new Node(q,cost,cost+Math.abs(q.getX()-end.getX())+Math.abs(q.getZ()-end.getZ()),n));
            }
        }
        return false;
    }
    boolean issue(Vec3 goal){retries=0;return plan(goal,true);}
    boolean running(){return !path.isEmpty();}
    void cancel(){path.clear();}
    void drive(double speed){
        if(v.ladderLocked()){cancel();return;}
        if(!running())return;
        Vec3 pos=v.position();
        // Finish the turn point before rotating. A 2.9-wide hull has only .05 clearance in a 3-wide lane.
        while(running() && path.peek().subtract(pos).horizontalDistance()<.001)path.remove();
        if(!running())return;
        Vec3 delta=path.peek().subtract(pos);
        float heading=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        v.setYRot(Mth.approachDegrees(v.getYRot(),heading,3f));
        if(Math.abs(Mth.wrapDegrees(heading-v.getYRot()))>3 || !v.onGround())return;
        Vec3 step=new Vec3(delta.x,0,delta.z).normalize().scale(Math.min(speed,delta.horizontalDistance()));
        if(pass(step))v.move(MoverType.SELF,step);
        if(v.position().subtract(pos).horizontalDistance()<.001){
            if(++stalled>=14){
                cancel();
                if(++retries<=2)plan(destination,order);
            }
        }else stalled=0;
    }
}



