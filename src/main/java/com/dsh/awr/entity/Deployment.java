package com.dsh.awr.entity;

import com.dsh.awr.item.GarrisonOrder;
import com.dsh.awr.territory.TerritoryManager;
import com.dsh.awr.worksite.AwrWorksiteBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import java.util.*;

public final class Deployment {
    private UUID technician,owner;
    private BlockPos core,target;
    private int age,missing,attempts;
    public boolean active(){return technician!=null;}
    public void save(CompoundTag t){
        if(!active())return;
        t.putUUID("Technician",technician);t.putUUID("Dispatcher",owner);
        t.putLong("Garrison",target.asLong());t.putLong("DispatchCore",core.asLong());t.putInt("DispatchAge",age);
    }
    public void load(CompoundTag t){
        if(!t.hasUUID("Technician")||!t.hasUUID("Dispatcher"))return;
        technician=t.getUUID("Technician");owner=t.getUUID("Dispatcher");
        target=BlockPos.of(t.getLong("Garrison"));core=BlockPos.of(t.getLong("DispatchCore"));age=t.getInt("DispatchAge");
    }
    public static SiegeEngine at(ServerLevel l,AwrWorksiteBlockEntity site,int bay){
        var p=site.foundry.spot(site,bay);
        var list=l.getEntitiesOfClass(SiegeEngine.class,new AABB(p).inflate(2,1,2),e->
            e.blockPosition().closerThan(p,2.5)&&e.isAlive()&&!e.isVehicle()&&!e.isPassenger()
            &&!e.ladderLocked()&&!e.deployment.active()&&"player".equals(e.getFaction())&&!e.getEngineType().boat&&!e.getEngineType().cargo);
        return list.size()==1?list.getFirst():null;
    }
    private static boolean fail(Player p,String message){
        p.displayClientMessage(Component.literal(message),false);return false;
    }
    private static boolean clear(ServerLevel l,SiegeEngine e,BlockPos pos){
        if(!GarrisonOrder.solid(l,pos))return false;
        var box=e.getBoundingBox().move(Vec3.atBottomCenterOf(pos).subtract(e.position())).deflate(.001);
        if(!l.hasChunksAt(BlockPos.containing(box.getMinPosition()),BlockPos.containing(box.getMaxPosition()))
            ||!l.noCollision(e,box)||!l.getEntities(e,box,a->a.isAlive()&&!a.isSpectator()&&!e.hasPassenger(a)
                &&a instanceof net.minecraft.world.entity.LivingEntity).isEmpty())return false;
        for(var b:BlockPos.betweenClosed(BlockPos.containing(box.minX,pos.getY(),box.minZ),BlockPos.containing(box.maxX,pos.getY(),box.maxZ)))
            if(!GarrisonOrder.solid(l,b))return false;
        return true;
    }
    public static boolean submit(ServerLevel l,Player player,AwrWorksiteBlockEntity site,ItemStack paper,int bay,UUID expected){
        var d=GarrisonOrder.data(paper);
        var claim=TerritoryManager.get(l).claimContaining(site.getBlockPos()).orElse(null);
        if(!(paper.getItem() instanceof GarrisonOrder)||!d.contains("Target")||!d.hasUUID("Issuer"))
            return fail(player,"请先用驻扎命令右键标记地面");
        var dest=BlockPos.of(d.getLong("Target"));
        if(claim==null||!claim.owner().equals(player.getUUID())||!player.getUUID().equals(d.getUUID("Issuer"))
            ||!claim.contains(dest)||claim.corePos().asLong()!=d.getLong("Core")||!l.dimension().location().toString().equals(d.getString("World")))
            return fail(player,"命令与铸造厂须属于你的同一领地");
        return dispatch(l,player,site,bay,expected,dest,claim);
    }
    public static final int EXIT_DISTANCE=12;
    public static boolean release(ServerLevel l,Player p,AwrWorksiteBlockEntity site,int bay,UUID expected){
        var claim=TerritoryManager.get(l).claimContaining(site.getBlockPos()).orElse(null);
        if(claim==null||!claim.owner().equals(p.getUUID()))return fail(p,"只能调度本领地的车位");
        var front=site.getBlockState().getValue(com.dsh.awr.worksite.AwrWorksiteBlock.FACING);
        var origin=site.foundry.spot(site,bay);
        for(int offset:new int[]{0,6,12}){
            var dest=origin.relative(front,EXIT_DISTANCE+offset);
            if(claim.contains(dest)&&GarrisonOrder.solid(l,dest)){
                var e=at(l,site,bay);
                if(e!=null&&clear(l,e,dest))return dispatch(l,p,site,bay,expected,dest,claim);
            }
        }
        return fail(p,"车位正前方无可用停靠点，可放入驻扎命令指定位置");
    }
    private static boolean dispatch(ServerLevel l,Player player,AwrWorksiteBlockEntity site,int bay,UUID expected,
                                    BlockPos dest,com.dsh.awr.territory.TerritoryClaim claim){
        var home=site.getBlockPos();
        var e=at(l,site,bay);
        if(e==null||!e.getUUID().equals(expected)||!claim.contains(e.blockPosition()))return fail(player,"车位已变化，请重新选择");
        if(!clear(l,e,dest))return fail(player,"驻扎点未加载、已占用或地面不平");
        if(!l.getEntitiesOfClass(SiegeEngine.class,new AABB(claim.corePos()).inflate(148,384,148),
            other->other.deployment.active()&&other.deployment.target.equals(dest)).isEmpty())return fail(player,"驻扎点已有在途车辆");
        var worker=l.getEntitiesOfClass(AwrWorkerEntity.class,new AABB(claim.corePos()).inflate(148,384,148),w->
            w.isAlive()&&!w.isPassenger()&&w.dispatchVehicle==null&&w.trip==null&&w.getMainHandItem().is(net.minecraft.tags.ItemTags.PICKAXES)&&w.isBoundTo(claim.corePos())&&claim.contains(w.blockPosition())
            &&w.ownerId().filter(player.getUUID()::equals).isPresent()&&(w.assignedSite()==null||home.equals(w.assignedSite())))
            .stream().min(Comparator.comparingDouble(w->w.distanceToSqr(e)+(w.assignedSite()==null?0:1000000))).orElse(null);
        if(worker==null)return fail(player,"没有可用技师，请安排闲置工人或本厂工人");
        var job=e.deployment;
        com.dsh.awr.combat.Allies.mark(e,player.getUUID());
        job.technician=worker.getUUID();job.owner=player.getUUID();job.core=claim.corePos();job.target=dest;job.age=job.missing=0;
        job.attempts=0;
        if(!e.testDispatch(dest)){job.technician=null;return fail(player,"无法规划路线，请检查道路和区块加载情况");}
        worker.dispatchVehicle=e.getUUID();
        player.displayClientMessage(Component.literal("工程技师正在取车  →  "+dest.toShortString()),false);
        return true;
    }
    private void finish(ServerLevel l,SiegeEngine e,AwrWorkerEntity w,String msg){
        technician=null;
        e.endDispatch();
        if(w!=null&&e.getUUID().equals(w.dispatchVehicle)){
            if(w.getVehicle()==e)w.stopRiding();
            w.getNavigation().stop();w.dispatchVehicle=null;
        }
        var p=l.getServer().getPlayerList().getPlayer(owner);
        if(p!=null)p.displayClientMessage(Component.literal(msg+"  "+e.blockPosition().toShortString()),false);
    }
    boolean assigned(AwrWorkerEntity w){return w.getUUID().equals(technician);}
    void tick(ServerLevel l,SiegeEngine e){
        if(!active())return;
        if(!(l.getEntity(technician) instanceof AwrWorkerEntity w)||!w.isAlive()){
            if(++missing>100)finish(l,e,null,"技师失联，工程器停在");
            return;
        }
        missing=0;
        var claim=TerritoryManager.get(l).claimAt(core);
        if(claim==null||!owner.equals(claim.owner())||!claim.contains(target)||!claim.contains(e.blockPosition())
            ||!e.getUUID().equals(w.dispatchVehicle)||!w.isBoundTo(core)||!w.ownerId().filter(owner::equals).isPresent()
            ||++age>12000||!e.isAlive()||!"player".equals(e.getFaction())){
            finish(l,e,w,"驻扎已中止，工程器位置");return;
        }
        if(w.getVehicle()!=e){
            if(w.isPassenger()||e.isVehicle()||age>1200){finish(l,e,w,"取车失败，工程器位置");return;}
            if(w.distanceToSqr(e)>Math.pow(1.65+e.getBbWidth()/2,2)){
                if(age%20==1)w.getNavigation().moveTo(e,1.15);
                return;
            }
            if(!clear(l,e,target)){finish(l,e,w,"驻扎点受阻，工程器位置");return;}
            w.getNavigation().stop();
            if(!w.startRiding(e,true)){finish(l,e,w,"技师无法登车");return;}
            e.beginDispatch();
        }
        if(e.followingRoute())return;
        if(e.position().distanceToSqr(Vec3.atBottomCenterOf(target))<.04){
            finish(l,e,w,clear(l,e,target)?"已完成驻扎":"到站时场地受阻，请检查");return;
        }
        if(++attempts>3||!e.routeDispatch(target)||!e.followingRoute())finish(l,e,w,"路线不通，工程器停在");
    }
}
