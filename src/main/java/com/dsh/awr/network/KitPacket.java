package com.dsh.awr.network;

import com.dsh.awr.core.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import java.util.*;

public record KitPacket(BlockPos pos,int op,UUID id,UUID npc,String name,boolean fuzzy,boolean down,byte[] slots) implements CustomPacketPayload {
    static final Type<KitPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","kit_edit"));
    public Type<KitPacket> type(){return TYPE;}
    record Snapshot(BlockPos pos,CompoundTag data,String msg) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","kits"));
        public Type<Snapshot> type(){return TYPE;}
    }
    public static void send(KingdomCoreBlockEntity core,ServerPlayer p,String msg){
        var state=core.outfits.save(p.registryAccess(),true);
        state.put("Supply",core.supply.snapshot(core));
        state.put("Legion",core.legion.snapshot(core,p.serverLevel()));
        if(p.containerMenu instanceof KingdomCoreMenu menu){
            if(menu.lastSentKits==null)ColonySupply.syncInventory(p);
            if(msg.isEmpty()&&state.equals(menu.lastSentKits))return;
            menu.lastSentKits=state;
        }
        PacketDistributor.sendToPlayer(p,new Snapshot(core.getBlockPos(),state,msg));
    }
    static void register(PayloadRegistrar r){
        r.playToServer(TYPE,StreamCodec.of((b,m)->{
            b.writeBlockPos(m.pos);b.writeByte(m.op);b.writeUUID(m.id);b.writeUUID(m.npc);
            b.writeUtf(m.name,24);b.writeBoolean(m.fuzzy);b.writeBoolean(m.down);b.writeByteArray(m.slots);
        },b->new KitPacket(b.readBlockPos(),b.readByte(),b.readUUID(),b.readUUID(),b.readUtf(24),b.readBoolean(),b.readBoolean(),b.readByteArray(6))),
        (m,c)->c.enqueueWork(()->m.handle((ServerPlayer)c.player())));
        r.playToClient(Snapshot.TYPE,StreamCodec.of((b,m)->{b.writeBlockPos(m.pos);b.writeNbt(m.data);b.writeUtf(m.msg);},
            b->new Snapshot(b.readBlockPos(),b.readNbt(),b.readUtf())),(m,c)->c.enqueueWork(()->{
                if(c.player().containerMenu instanceof KingdomCoreMenu menu&&menu.corePos().equals(m.pos)){
                    menu.supply.load(m.data.getCompound("Supply"));
                    menu.legion.load(m.data.getCompound("Legion"));
                    menu.outfits.load(m.data,c.player().registryAccess());
                    if(!m.msg.isEmpty()){menu.kitMessage=m.msg;menu.kitUntil=c.player().level().getGameTime()+58;}
                }
            }));
    }
    public void handle(ServerPlayer p){
        if(!(p.containerMenu instanceof KingdomCoreMenu menu)||!menu.corePos().equals(pos)||!menu.stillValid(p)
            ||!(p.level().getBlockEntity(pos) instanceof KingdomCoreBlockEntity core)||!core.isOwner(p)||p.isSpectator())return;
        send(core,p,apply(core,p));
    }
    private String apply(KingdomCoreBlockEntity core,ServerPlayer p){
        if(op>=ColonySupply.DEPOT)return core.supply.change(core,p,op,id.getLeastSignificantBits(),slots.length==1?slots[0]:-1);
        if(op>=Legion.CREATE)return core.legion.change(core,p.serverLevel(),op,id,npc,name);
        var o=core.outfits;var old=o.kits.get(id);String msg;
        if(op==1){
            if(slots.length!=6||name.isBlank())return "请输入名称";
            if(old==null&&(!id.equals(Outfits.NONE)||o.kits.size()>=24))return "无法新建，最多24套";
            for(var k:o.kits.values())if(k!=old&&k.name().equals(name.strip()))return "名称重复";
            var gear=new ItemStack[6];boolean any=false;
            for(int i=0;i<6;i++){
                int n=slots[i];if(n< -2||n>40)return "样本无效";
                gear[i]=n==-2&&old!=null?old.gear()[i]:n<0?ItemStack.EMPTY:p.getInventory().getItem(n).copyWithCount(1);
                if(gear[i].isEmpty()){if(n>=0)return "样本已移走";continue;}
                if(i<4&&!gear[i].canEquip(Outfits.slot(i),p))return "护甲位置不符";
                any=true;
            }
            if(!any)return "请先选择装备";
            var key=old==null?UUID.randomUUID():id;
            var kit=new Outfits.Kit(key,name.strip(),fuzzy,down,gear);
            if(kit.write(p.registryAccess()).sizeInBytes()>28000)return "物品数据过大";
            o.kits.put(key,kit);msg="已保存";
        }else if(op==2&&old!=null){
            o.kits.remove(id);o.links.values().removeIf(id::equals);msg="已删除";
        }else if(op==3&&(old!=null||id.equals(Outfits.NONE))){
            var entry=core.rosterNpcs().stream().filter(e->e.id().equals(npc)).findFirst().orElse(null);
            if(entry==null||!(p.serverLevel().getEntity(entry.id()) instanceof net.minecraft.world.entity.Mob m)
                ||!Outfits.belongs(m,core))return "臣民已离开";
            if(old==null)o.links.remove(npc);else o.links.put(npc,id);
            msg=old==null?"已解绑":"已绑定";
        }else return "";
        o.changed();core.setChanged();core.refreshRoster(p.serverLevel());return msg;
    }
}
