package com.dsh.awr.network;

import com.dsh.awr.entity.*;
import com.dsh.awr.combat.Allies;
import com.dsh.awr.territory.*;
import com.dsh.awr.worksite.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import java.util.*;

public record StablePacket(BlockPos pos,int action,UUID rider,UUID mount) implements CustomPacketPayload{
    static final Type<StablePacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","stable_action"));
    public Type<StablePacket> type(){return TYPE;}
    public record Data(BlockPos pos,CompoundTag state,String msg) implements CustomPacketPayload{
        static final Type<Data> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","stable_view"));
        public Type<Data> type(){return TYPE;}
    }
    static void register(PayloadRegistrar r){
        r.playToServer(TYPE,StreamCodec.of((b,m)->{b.writeBlockPos(m.pos);b.writeByte(m.action);b.writeUUID(m.rider);b.writeUUID(m.mount);},
            b->new StablePacket(b.readBlockPos(),b.readByte(),b.readUUID(),b.readUUID())),
            (m,c)->c.enqueueWork(()->m.handle((ServerPlayer)c.player())));
        r.playToClient(Data.TYPE,StreamCodec.of((b,m)->{b.writeBlockPos(m.pos);b.writeNbt(m.state);b.writeUtf(m.msg);},
            b->new Data(b.readBlockPos(),b.readNbt(),b.readUtf())),(m,c)->c.enqueueWork(()->com.dsh.awr.client.StableScreen.show(m)));
    }
    private static TerritoryClaim claim(ServerPlayer p,AwrWorksiteBlockEntity s){
        if(p.isSpectator()||s.kind()!=AwrWorksiteBlockEntity.Kind.STABLE||s.build.active()||s.getLevel()!=p.level()
            ||p.distanceToSqr(Vec3.atCenterOf(s.getBlockPos()))>64)return null;
        return TerritoryManager.get(p.serverLevel()).claimContaining(s.getBlockPos()).filter(t->t.owner().equals(p.getUUID())).orElse(null);
    }
    private static String blocked(Mob m){
        if(m.getPersistentData().hasUUID(Druids.LEADER))return "德鲁伊领队中";
        if(m.isBaby())return "未成年";
        if(m.isNoAi()||m.isVehicle()||m.isPassenger()||m.getPersistentData().hasUUID(Cavalry.RIDER))return "已占用";
        if(m instanceof AbstractHorse h&&(!h.isTamed()||!h.isSaddled()))return "需要马鞍";
        if(m.getTarget()!=null&&m.getTarget().isAlive())return "交战中";
        return "";
    }
    private static boolean owned(Mob m,AwrWorksiteBlockEntity s,TerritoryClaim t){
        return Cavalry.kind(m)!=null&&m.isAlive()&&t.owner().equals(Allies.lord(m))
            &&t.contains(m.blockPosition())&&s.inBounds(m.blockPosition());
    }
    private static boolean free(Mob m,AwrWorksiteBlockEntity s,TerritoryClaim t){
        return owned(m,s,t)&&blocked(m).isEmpty();
    }
    private static String busy(FactionUnit u){
        return u.getTarget()!=null||u.cavalry.engaged()?"交战中":u.trip!=null?"领装中":"";
    }
    private static String staff(ServerPlayer p,AwrWorksiteBlockEntity s,TerritoryClaim t,int op){
        var level=p.serverLevel();
        var workers=level.getEntitiesOfClass(AwrWorkerEntity.class,new AABB(s.getBlockPos()).inflate(300),
            w->w.isAlive()&&w.isBoundTo(t.corePos())&&t.owner().equals(Allies.lord(w))&&!w.dispatched()&&w.trip==null);
        if(op==4){
            for(var w:workers)if(s.getBlockPos().equals(w.assignedSite())){
                w.assignTo(null);return "已撤回一名马夫，工具保留";
            }
            return "没有可撤回的马夫";
        }
        if(s.workerCount(level)>0)return "已有马夫到岗";
        var idle=workers.stream().filter(w->w.assignedSite()==null&&t.contains(w.blockPosition())&&!w.isPassenger())
            .sorted(Comparator.comparingDouble(w->w.distanceToSqr(p))).toList();
        for(var w:idle)if(w.canWork(s)){w.assignTo(s.getBlockPos());return "持拴绳的马夫已派驻";}
        if(idle.isEmpty())return "需先从核心招募或释放一名空闲工人";
        if(op==6){
            var inv=p.getInventory();
            int slot=inv.findSlotMatchingItem(new net.minecraft.world.item.ItemStack(Items.LEAD));
            if(slot<0&&!p.getAbilities().instabuild)return "请在背包中准备一根拴绳";
            var w=idle.getFirst();
            var old=w.getMainHandItem();
            if(!p.getAbilities().instabuild)inv.removeItem(slot,1);
            w.setItemSlot(EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(Items.LEAD));
            w.assignTo(s.getBlockPos());
            if(!old.isEmpty())inv.placeItemBackInInventory(old);
            return "已交付拴绳并派驻，原工具已退还";
        }
        return "请给领地内的空闲工人装备拴绳";
    }
    private static boolean available(FactionUnit u,TerritoryClaim t){
        return !(u instanceof com.dsh.awr.guard.Guard)&&u.isAlive()&&u.colonyMember(t.owner(),t.corePos())&&t.contains(u.blockPosition())&&!Cavalry.bound(u)
            &&u.getTarget()==null&&!u.isPassenger()&&!u.isVehicle()&&!u.onSiegeLadder()&&u.trip==null;
    }
    private static CompoundTag row(Mob m){
        var n=new CompoundTag();n.putUUID("UUID",m.getUUID());n.putInt("Id",m.getId());
        n.putString("Name",m.getName().getString());n.putInt("Hp",(int)Math.ceil(m.getHealth()));
        n.putInt("Max",(int)m.getMaxHealth());n.putString("Hand",m.getMainHandItem().isEmpty()?"空手":m.getMainHandItem().getHoverName().getString());
        if(Cavalry.kind(m)!=null){
            n.putString("Mode",switch(Cavalry.kind(m)){case HORSE->"冲锋";case ELEPHANT->"战象";case REX->"撕咬";});
        }
        n.putString("Pos",m.blockPosition().toShortString());return n;
    }
    public static void open(ServerPlayer p,AwrWorksiteBlockEntity s,String msg){
        var t=claim(p,s);
        if(t==null){p.displayClientMessage(Component.literal("请在自己的领地内使用马厩"),true);return;}
        var l=p.serverLevel();var root=new CompoundTag();var mounts=new ListTag();var men=new ListTag();var pairs=new ListTag();
        for(var m:l.getEntitiesOfClass(Mob.class,s.workArea(),a->owned(a,s,t))){
            var r=row(m);r.putString("Block",blocked(m));mounts.add(r);
        }
        mounts.sort(Comparator.comparing(r->!((CompoundTag)r).getString("Block").isEmpty()));
        for(var entity:l.getAllEntities())if(entity instanceof FactionUnit u&&!(u instanceof com.dsh.awr.guard.Guard)&&u.colonyMember(p.getUUID(),t.corePos())&&u.isAlive()){
            var beast=Cavalry.mount(u);
            if(beast!=null){var data=row(u);data.put("Beast",row(beast));data.putString("Block",busy(u));
                data.putString("Mode",Cavalry.split(u)?"独立索敌":u.isArcher()?"骑射":Cavalry.kind(beast)==Cavalry.Kind.HORSE?"侧向冲锋":"近战协同");pairs.add(data);}
            else if(available(u,t)){var r=row(u);r.putBoolean("Ranged",u.isArcher());men.add(r);}
        }
        root.putBoolean("Ready",!l.getEntitiesOfClass(AwrWorkerEntity.class,new AABB(s.getBlockPos()).inflate(300),
            w->w.isAlive()&&w.isBoundTo(t.corePos())&&t.owner().equals(Allies.lord(w))&&w.assignedSite()==null&&w.canWork(s)
                &&t.contains(w.blockPosition())&&!w.isPassenger()).isEmpty());
        root.put("Mounts",mounts);root.put("Men",men);root.put("Pairs",pairs);root.putInt("Staff",s.workerCount(l));
        PacketDistributor.sendToPlayer(p,new Data(s.getBlockPos(),root,msg));
    }
    public void handle(ServerPlayer p){
        var l=p.serverLevel();
        if(!l.hasChunkAt(pos)||!(l.getBlockEntity(pos) instanceof AwrWorksiteBlockEntity s))return;
        var t=claim(p,s);if(t==null)return;
        if(action==3||action==4||action==6)open(p,s,staff(p,s,t,action));
        else open(p,s,action==0?"名单已刷新":action==5?"@":apply(l,s,t));
    }
    public String apply(ServerLevel l,AwrWorksiteBlockEntity s,TerritoryClaim t){
        if(!(l.getEntity(rider) instanceof FactionUnit u)||!u.colonyMember(t.owner(),t.corePos())||!u.isAlive()
            ||!(l.getEntity(mount) instanceof Mob m)||!m.isAlive()||!t.owner().equals(Allies.lord(m)))return "单位已离开，请刷新";
        var facing=s.getBlockState().getValue(AwrWorksiteBlock.FACING);
        if(action==1){
            if(s.workerCount(l)==0)return "需派驻一名持拴绳的工人";
            if(!available(u,t)||!free(m,s,t))return "单位忙碌或不在范围内";
            var out=spot(l,s,t,m,false);
            if(out==null)return "栅栏外没有安全落点";
            if(!Cavalry.bind(u,m,out,facing.toYRot()))return "无法骑乘";
            s.swingWorkers(l);
            return "已编组 · "+out.toShortString();
        }
        if(action==2&&Cavalry.paired(u,m)&&u.getVehicle()==m){
            if(!busy(u).isEmpty())return "交战或领装中，暂不能召回";
            var inside=spot(l,s,t,m,true);var out=spot(l,s,t,u,false);
            if(inside==null||out==null)return "请留出安全的回栏空间";
            Cavalry.release(u,m);s.swingWorkers(l);
            m.teleportTo(inside.getX()+.5,inside.getY(),inside.getZ()+.5);
            u.teleportTo(out.getX()+.5,out.getY(),out.getZ()+.5);
            return "已解绑，坐骑已回栏";
        }
        return "请刷新名单";
    }
    private static BlockPos spot(ServerLevel l,AwrWorksiteBlockEntity s,TerritoryClaim t,Mob m,boolean inside){
        var dir=s.getBlockState().getValue(AwrWorksiteBlock.FACING);
        int half=(int)Math.ceil(m.getBbWidth()/2);
        for(int z=0;z<(inside?9:6);z++)for(int n=0;n<=16;n++){
            int dx=(n%2==0?-1:1)*((n+1)/2);
            var at=s.getBlockPos().relative(dir,inside?6+z:19+half+z).relative(dir.getClockWise(),dx);
            if(!l.hasChunkAt(at)||!t.contains(at))continue;
            var v=Vec3.atBottomCenterOf(at);
            double w=m.getBbWidth()/2+.21;
            var box=new AABB(v.x-w,v.y,v.z-w,v.x+w,v.y+m.getBbHeight()+1.8,v.z+w);
            if(inside&&(!s.workArea().contains(box.minX,v.y,box.minZ)||!s.workArea().contains(box.maxX,v.y,box.maxZ)))continue;
            if(!l.getWorldBorder().isWithinBounds(box)||!l.noCollision(m,box)||l.containsAnyLiquid(box)
                ||!l.getEntities(m,box,e->e instanceof LivingEntity).isEmpty())continue;
            boolean floor=true;
            for(var p:BlockPos.betweenClosed(BlockPos.containing(box.minX,at.getY()-1,box.minZ),BlockPos.containing(box.maxX,at.getY()-1,box.maxZ))){
                if(!t.contains(p)||!l.getBlockState(p).isFaceSturdy(l,p,Direction.UP)){floor=false;break;}
            }
            if(floor)return at;
        }
        return null;
    }
}
