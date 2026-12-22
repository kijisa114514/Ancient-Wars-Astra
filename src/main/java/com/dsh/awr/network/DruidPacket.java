package com.dsh.awr.network;

import com.dsh.awr.entity.*;
import com.dsh.awr.core.*;
import net.minecraft.world.item.ItemStack;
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

public record DruidPacket(BlockPos pos,int action,UUID leader,UUID pet) implements CustomPacketPayload{
    static final Type<DruidPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","druid_action"));
    public Type<DruidPacket> type(){return TYPE;}
    public record Data(BlockPos pos,CompoundTag state,String msg) implements CustomPacketPayload{
        static final Type<Data> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","druid_view"));
        public Type<Data> type(){return TYPE;}
    }
    static void register(PayloadRegistrar r){
        r.playToServer(TYPE,StreamCodec.of((b,m)->{b.writeBlockPos(m.pos);b.writeByte(m.action);b.writeUUID(m.leader);b.writeUUID(m.pet);},
            b->new DruidPacket(b.readBlockPos(),b.readByte(),b.readUUID(),b.readUUID())),
            (m,c)->c.enqueueWork(()->m.handle((ServerPlayer)c.player())));
        r.playToClient(Data.TYPE,StreamCodec.of((b,m)->{b.writeBlockPos(m.pos);b.writeNbt(m.state);b.writeUtf(m.msg);},
            b->new Data(b.readBlockPos(),b.readNbt(),b.readUtf())),(m,c)->c.enqueueWork(()->com.dsh.awr.client.DruidScreen.show(m)));
    }
    private static TerritoryClaim claim(ServerPlayer p,AwrWorksiteBlockEntity s){
        if(p.isSpectator()||s.kind()!=AwrWorksiteBlockEntity.Kind.DRUID_HUT||s.build.active()||s.getLevel()!=p.level()
            ||p.distanceToSqr(Vec3.atCenterOf(s.getBlockPos()))>64)return null;
        return TerritoryManager.get(p.serverLevel()).claimContaining(s.getBlockPos()).filter(t->t.owner().equals(p.getUUID())).orElse(null);
    }
    private static boolean local(Druids.Leader key,TerritoryClaim t,ServerLevel l){
        return key!=null&&key.owner().equals(t.owner())&&key.home().equals(t.corePos())&&key.world().equals(Druids.dimension(l));
    }
    private static boolean candidate(Mob m,AwrWorksiteBlockEntity s,TerritoryClaim t){
        return s.inBounds(m.blockPosition())&&t.contains(m.blockPosition())&&Druids.eligible(m,t.owner())&&!Druids.busy(m);
    }
    private static String hire(ServerPlayer p,AwrWorksiteBlockEntity site,TerritoryClaim t){
        var l=p.serverLevel();var inv=p.getInventory();
        var missing=new ArrayList<String>();
        if(inv.countItem(Items.GOLD_INGOT)<4)missing.add("金锭");
        if(inv.countItem(Items.EMERALD)<4)missing.add("绿宝石");
        for(var food:Recruitment.FOOD)if(inv.countItem(food)<1)missing.add(new ItemStack(food).getHoverName().getString());
        if(!missing.isEmpty())return "缺少 "+String.join("、",missing);
        var u=com.dsh.awr.AwrMod.FACTION_UNIT.get().create(l);if(u==null)return "招募失败";
        var base=site.getBlockPos();BlockPos spawn=null;
        for(var pos:BlockPos.spiralAround(base,5,Direction.NORTH,Direction.EAST)){
            if(!t.contains(pos)||!com.dsh.awr.item.GarrisonOrder.solid(l,pos))continue;
            u.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            if(l.noCollision(u)&&l.getEntities(u,u.getBoundingBox()).isEmpty()){spawn=pos.immutable();break;}
        }
        if(spawn==null)return "小屋周围没有空位";
        u.recruit(p.getUUID(),t.corePos());u.setRole("druid");
        u.setCustomName(Component.literal("德鲁伊"));u.setPersistenceRequired();
        u.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.STICK));u.setDropChance(EquipmentSlot.MAINHAND,0);
        u.field.set(FieldOrder.route(false,List.of(spawn)),spawn);
        if(!l.addFreshEntity(u))return "招募失败，材料未消耗";
        var d=Druids.get(l);d.leaders.put(u.getUUID(),new Druids.Leader(t.owner(),t.corePos(),Druids.dimension(l)));d.setDirty();
        Recruitment.consume(inv,Items.GOLD_INGOT,4);Recruitment.consume(inv,Items.EMERALD,4);
        for(var item:Recruitment.FOOD)Recruitment.consume(inv,item,1);
        inv.setChanged();p.inventoryMenu.broadcastChanges();
        if(l.hasChunkAt(t.corePos())&&l.getBlockEntity(t.corePos()) instanceof KingdomCoreBlockEntity core)core.refreshRoster(l);
        return "德鲁伊已到岗，可在军团编组";
    }
    private String act(ServerPlayer p,AwrWorksiteBlockEntity site,TerritoryClaim t){
        var l=p.serverLevel();var d=Druids.get(l);
        if(action==1)return hire(p,site,t);
        if(action==0)return "@";
        if(!local(d.leaders.get(leader),t,l))return "请先选择本领地德鲁伊";
        if(action==3){
            var link=d.pets.get(pet);
            if(link==null||!link.leader().equals(leader))return "未找到对应宠物";
            d.release(l,pet);return "已解除领导，保留驯服关系";
        }
        if(action!=2)return "无效操作";
        if(d.count(leader)>=5)return "每位德鲁伊最多领导 5 只宠物";
        if(!(l.getEntity(leader) instanceof FactionUnit u)||!site.inBounds(u.blockPosition()))return "请先让德鲁伊回到小屋范围";
        if(!(l.getEntity(pet) instanceof Mob m)||!candidate(m,site,t))return "请带自己的战斗宠物进入小屋范围";
        return d.bind(u,m)?"已交给德鲁伊":"该宠物暂时无法加入";
    }
    private static CompoundTag row(UUID id,String name,Entity e){
        var r=new CompoundTag();r.putUUID("Id",id);r.putString("Name",name);
        if(e instanceof LivingEntity m){
            r.putInt("Entity",m.getId());r.putInt("HP",Math.round(m.getHealth()));r.putInt("Max",Math.round(m.getMaxHealth()));
            r.putBoolean("Regen",m.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION));
        }
        return r;
    }
    public static void open(ServerPlayer p,AwrWorksiteBlockEntity site){
        var t=claim(p,site);
        if(t==null){p.displayClientMessage(Component.literal("仅领主可管理已建成的德鲁伊小屋"),true);return;}
        send(p,site,t,"");
    }
    private static void send(ServerPlayer p,AwrWorksiteBlockEntity site,TerritoryClaim t,String msg){
        var l=p.serverLevel();var d=Druids.get(l);
        var state=new CompoundTag();var leaders=new ListTag();var free=new ListTag();
        d.leaders.forEach((id,key)->{
            if(!local(key,t,l))return;
            var u=l.getEntity(id);
            var r=row(id,u==null?"德鲁伊":u.getName().getString(),u);
            r.putBoolean("Here",u!=null&&site.inBounds(u.blockPosition()));
            var pets=new ListTag();
            d.pets.forEach((pid,link)->{
                if(link.leader().equals(id)){
                    var pet=l.getEntity(pid);
                    pets.add(row(pid,pet==null?link.name():pet.getName().getString(),pet));
                }
            });
            r.put("Pets",pets);leaders.add(r);
        });
        for(var m:l.getEntitiesOfClass(Mob.class,site.workArea(),mob->candidate(mob,site,t)))
            free.add(row(m.getUUID(),m.getName().getString(),m));
        state.put("Leaders",leaders);state.put("Free",free);
        PacketDistributor.sendToPlayer(p,new Data(site.getBlockPos(),state,msg));
    }
    public void handle(ServerPlayer p){
        if(!pos.closerToCenterThan(p.position(),8)||!(p.serverLevel().getBlockEntity(pos) instanceof AwrWorksiteBlockEntity site))return;
        var t=claim(p,site);if(t!=null)send(p,site,t,act(p,site,t));
    }
}