package com.dsh.awr.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import com.dsh.awr.item.GarrisonOrder;
import java.util.*;

public final class FieldOrder {
    public static final String KEY="AwrFieldOrder";
    public static CompoundTag route(boolean patrol,List<BlockPos> points){
        var tag=new CompoundTag();
        tag.putBoolean("Patrol",patrol);
        tag.putLongArray("Points",points.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }
    public static List<BlockPos> points(CompoundTag tag){
        return Arrays.stream(tag.getLongArray("Points")).mapToObj(BlockPos::of).toList();
    }
    public static String label(CompoundTag t){
        return t.getBoolean("Patrol")?"巡逻":t.getLongArray("Points").length>1?"列阵":"驻守";
    }
    private final FactionUnit u;
    private List<BlockPos> path=List.of();
    private BlockPos post;
    private boolean fighting,loaded;
    private int index,next;
    private Vec3 contact,previous;
    private int attempts;
    public FieldOrder(FactionUnit unit){u=unit;}
    public void set(CompoundTag route,BlockPos slot){
        var tag=route.copy();
        if(slot!=null)tag.putLong("Slot",slot.asLong());
        if(route.isEmpty())u.getPersistentData().remove(KEY);else u.getPersistentData().put(KEY,tag);
        loaded=false;fighting=false;next=0;contact=null;previous=null;attempts=0;
        u.setTarget(null);u.getNavigation().stop();
        if(u.getVehicle() instanceof Mob m)m.getNavigation().stop();
    }
    public boolean active(){
        if(!loaded){
            var t=u.getPersistentData().getCompound(KEY);
            post=t.contains("Slot")?BlockPos.of(t.getLong("Slot")):null;
            path=t.getBoolean("Patrol")?points(t):List.of();
            index=Math.clamp(t.getInt("Index"),0,Math.max(0,path.size()-1));loaded=true;
        }
        return post!=null||!path.isEmpty();
    }
    public boolean locked(){return active()&&post!=null&&u.isArcher();}
    public boolean inside(Mob m){
        return Math.abs(m.getBlockX()-post.getX())<=1&&Math.abs(m.getBlockZ()-post.getZ())<=1&&Math.abs(m.getY()-post.getY())<1.5;
    }
    public boolean permits(LivingEntity e){
        if(!active())return true;
        if(locked())return u.distanceToSqr(e)<=u.firingRange()*u.firingRange()&&u.hasLineOfSight(e);
        double r=u.isArcher()?u.spottingRange():u.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        Vec3 origin=post!=null?Vec3.atBottomCenterOf(post):contact==null?u.position():contact;
        return e.distanceToSqr(origin)<=r*r;
    }
    public BlockPos advance(Mob body,boolean combat){
        if(post!=null)return post;
        if(combat){
            if(!fighting)contact=body.position();
            fighting=true;return contact==null?body.blockPosition():BlockPos.containing(contact);
        }
        if(fighting){
            contact=null;fighting=false;
            for(int i=0;i<path.size();i++)if(dist(body,path.get(i))<dist(body,path.get(index)))index=i;
            next=0;
        }
        if(dist(body,path.get(index))<(body==u?.85:2.25)){
            index=(index+1)%path.size();next=0;
        }
        u.getPersistentData().getCompound(KEY).putInt("Index",index);
        return path.get(index);
    }
    public static double dist(Mob m,BlockPos p){return m.distanceToSqr(Vec3.atBottomCenterOf(p));}
    public void walk(){
        boolean combat=u.getTarget()!=null&&u.getTarget().isAlive();
        BlockPos dest=advance(u,combat);
        if(combat&&(!locked()||inside(u)))return;
        double remaining=dist(u,dest);
        if(remaining<.11){previous=null;u.getNavigation().stop();return;}
        if(remaining<2.6&&Math.abs(u.getY()-dest.getY())<.4&&u.level().noCollision(u,u.getBoundingBox().expandTowards(Vec3.atBottomCenterOf(dest).subtract(u.position())))){
            u.getNavigation().stop();
            u.getMoveControl().setWantedPosition(dest.getX()+.5,dest.getY(),dest.getZ()+.5,.83);
            return;
        }
        if(u.tickCount<next)return;
        next=u.tickCount+10;
        Vec3 end=Vec3.atBottomCenterOf(dest),delta=end.subtract(u.position());
        if(delta.horizontalDistance()>22){
            var step=BlockPos.containing(u.position().add(delta.scale(18/delta.horizontalDistance())));
            for(int i=0;i<=12;i++){
                var p=step.offset(0,(i%2==0?1:-1)*((i+1)/2),0);
                if(GarrisonOrder.solid((ServerLevel)u.level(),p)){end=Vec3.atBottomCenterOf(p);break;}
            }
        }
        // Multi-block collision shapes can extend beyond their pathfinding cell.
        // Try a walkable flank if navigation keeps us pressed against the same edge.
        if(previous!=null&&previous.distanceToSqr(u.position())<.12&&u.onGround()){
            Vec3 side=new Vec3(-delta.z,0,delta.x).normalize();
            if(side.dot(u.position().subtract(Vec3.atCenterOf(u.getHome())))<0)side=side.scale(-1);
            if(++attempts%2==0)side=side.scale(-1);
            for(int sign:new int[]{1,-1}){
                var step=BlockPos.containing(u.position().add(side.scale(3*sign)));
                if(!GarrisonOrder.solid((ServerLevel)u.level(),step))continue;
                var detour=u.getNavigation().createPath(step,0);
                if(detour!=null&&detour.canReach()&&u.getNavigation().moveTo(detour,1.04)){
                    next=u.tickCount+17;previous=u.position();return;
                }
            }
        }
        previous=u.position();
        var route=u.getNavigation().createPath(BlockPos.containing(end),0);
        if(route!=null)u.getNavigation().moveTo(route,1.04);
    }
}