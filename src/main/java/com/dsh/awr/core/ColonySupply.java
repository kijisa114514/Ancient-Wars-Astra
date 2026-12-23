package com.dsh.awr.core;

import com.dsh.awr.guard.GuardBook;
import com.dsh.awr.territory.TerritoryManager;
import com.dsh.awr.warehouse.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.*;
import java.util.*;

public final class ColonySupply {
    public static final int DEPOT=60,AUTO=61,STRICT=62,MINUTES=63,WHITE=64,BLACK=65,FEED=66;
    public int points,people,minutes=2;
    private int elapsed;
    public boolean automatic,strict=true;
    public BlockPos depot;
    public final Set<Item> white=new LinkedHashSet<>(List.of(Items.BREAD,Items.BAKED_POTATO,Items.CARROT));
    public final Set<Item> black=new LinkedHashSet<>(List.of(Items.GOLDEN_APPLE,Items.ENCHANTED_GOLDEN_APPLE,Items.GOLDEN_CARROT,Items.SUSPICIOUS_STEW));
    public final List<BlockPos> depots=new ArrayList<>();
    public final List<Item> stock=new ArrayList<>();
    public String status="";
    public int target(){return people*minutes*1200/GuardBook.RATION;}
    public boolean allowed(Item item){return !black.contains(item)&&(!strict||white.contains(item));}
    private static int nutrition(ItemStack stack){
        var f=stack.getFoodProperties(null);
        return f==null?0:Math.max(0,f.nutrition());
    }
    private static ItemStack remainder(ItemStack s){
        return s.getFoodProperties(null).usingConvertsTo().orElseGet(s::getCraftingRemainingItem);
    }
    private static WarehouseControlBlockEntity find(KingdomCoreBlockEntity core,BlockPos pos){
        if(pos==null||!(core.getLevel() instanceof ServerLevel l)||!l.hasChunkAt(pos))return null;
        var claim=TerritoryManager.get(l).claimAt(core.getBlockPos());
        if(claim==null||!claim.owner().equals(core.owner())||!claim.contains(pos))return null;
        return l.getBlockEntity(pos) instanceof WarehouseControlBlockEntity d&&!d.build.active()?d:null;
    }
    public void tick(ServerLevel l,KingdomCoreBlockEntity core){
        var members=ColonyCensus.get(l).members(l,core);
        people=members.size();
        if(people==0){status="暂无人员";return;}
        elapsed+=20*people;
        points=Math.max(0,points-elapsed/GuardBook.RATION);
        elapsed%=GuardBook.RATION;
        core.setChanged();
        if(!automatic)status="自动关闭";
        else if(points>=target())status="储备充足";
        else if(l.getGameTime()%40==0)refill(l,core);
        if(points>0 && l.getGameTime()%100==0){
            for(var id:members)if(l.getEntity(id) instanceof Mob m && m.isAlive() && m.getHealth()<m.getMaxHealth()
                && m.getTarget()==null && m.tickCount>=200 && m.tickCount-m.getLastHurtByMobTimestamp()>=200
                && m.tickCount-m.getLastHurtMobTimestamp()>=200 && m.hurtTime==0)m.heal(1);
        }
    }
    private void refill(ServerLevel l,KingdomCoreBlockEntity core){
        var d=find(core,depot);
        if(d==null){status="仓库不可用";return;}
        var claim=TerritoryManager.get(l).claimAt(core.getBlockPos());
        status="无合适食物";
        for(var pos:d.members()){
            if(!claim.contains(pos)||!l.hasChunkAt(pos)||!(l.getBlockEntity(pos) instanceof WarehouseStorageBlockEntity store))continue;
            for(int i=0;i<store.getContainerSize();i++){
                var s=store.getItem(i);
                if(s.isEmpty()||!allowed(s.getItem())||s.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME))continue;
                int n=nutrition(s);
                if(n==0)continue;
                int take=Math.min(s.getCount(),(target()-points)/n);
                if(take==0){status="余量不足一份";continue;}
                var empty=remainder(s);
                int used=store.removeItem(i,take).getCount();
                points+=used*n;
                if(!empty.isEmpty())for(int j=0;j<used;j++){
                    var left=store.insert(empty.copy());
                    if(!left.isEmpty())Containers.dropItemStack(l,depot.getX()+.5,depot.getY()+1,depot.getZ()+.5,left);
                }
                status="已补给";
                if(points>=target())return;
            }
        }
    }
    public String change(KingdomCoreBlockEntity core,ServerPlayer p,int op,long value,int slot){
        String msg="已更新";
        switch(op){
            case DEPOT -> {
                var pos=BlockPos.of(value);
                if(find(core,pos)==null)return "请选择领地内已建成的仓库";
                depot=pos;automatic=false;msg="已选仓库，确认名单后开启自动";
            }
            case AUTO -> {
                if(!automatic&&find(core,depot)==null)return "请先选择有效仓库";
                automatic=!automatic;
            }
            case STRICT -> {strict=!strict;automatic=false;msg="筛选已切换，自动补给已暂停";}
            case MINUTES -> minutes=Math.clamp(minutes+Long.signum(value),1,60);
            case WHITE,BLACK -> {
                var item=Item.byId((int)value);
                var list=op==WHITE?white:black;
                if(!list.remove(item)){
                    if(list.size()>=64||nutrition(item.getDefaultInstance())==0)return "只能登记食物，每类最多64种";
                    list.add(item);
                }
            }
            case FEED -> {
                if(slot<0||slot>=36)return "背包位置无效";
                var inv=p.getInventory();var s=inv.getItem(slot);
                if(s.isEmpty()||Item.getId(s.getItem())!=value)return "食物已移动";
                if(black.contains(s.getItem()))return "黑名单已保护该食物";
                int n=nutrition(s);
                if(n<=0)return "请选择食物";
                int count=Math.min(s.getCount(),Math.max(0,(Math.max(GuardBook.CAP,target())-points)/n));
                if(count==0)return "手动储备空间不足";
                var empty=remainder(s);s.shrink(count);points+=count*n;
                if(!empty.isEmpty())for(int j=0;j<count;j++)inv.placeItemBackInInventory(empty.copy());
                inv.setChanged();
                syncInventory(p);
                msg="已投入 "+count+" 份，补给 +"+count*n;
            }
            default -> {return "";}
        }
        core.setChanged();return msg;
    }
    public static void syncInventory(ServerPlayer p){
        // Core screens display inventory samples without container slots.
        for(int i=0;i<36;i++)p.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(-2,0,i,p.getInventory().getItem(i)));
    }
    private static ListTag items(Collection<Item> items){
        var list=new ListTag();
        for(var item:items)list.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString()));
        return list;
    }
    private static void read(CompoundTag t,String key,Collection<Item> list){
        list.clear();
        for(var id:t.getList(key,Tag.TAG_STRING)){
            var name=ResourceLocation.tryParse(id.getAsString());
            if(name!=null)BuiltInRegistries.ITEM.getOptional(name).ifPresent(list::add);
        }
    }
    public CompoundTag save(){
        var t=new CompoundTag();t.putInt("Points",points);t.putInt("Elapsed",elapsed);t.putInt("Minutes",minutes);
        if(depot!=null)t.putLong("Depot",depot.asLong());
        t.putBoolean("Automatic",automatic);t.putBoolean("Strict",strict);
        t.put("White",items(white));t.put("Black",items(black));return t;
    }
    public CompoundTag snapshot(KingdomCoreBlockEntity core){
        var t=save();t.putInt("People",people);t.putString("Status",status);
        t.putLongArray("Depots",core.rosterSites().stream().filter(m->m.kind().equals("DEPOT")&&find(core,m.pos())!=null)
            .map(NpcRoster.Mark::pos).sorted().mapToLong(BlockPos::asLong).toArray());
        var d=find(core,depot);
        if(d!=null)t.put("Stock",items(d.totals().keySet().stream().filter(i->nutrition(i.getDefaultInstance())>0)
            .sorted(Comparator.comparingInt(Item::getId)).limit(256).toList()));
        return t;
    }
    public void load(CompoundTag t){
        if(!t.contains("Minutes"))return;
        points=Math.max(0,t.getInt("Points"));elapsed=Math.clamp(t.getInt("Elapsed"),0,GuardBook.RATION-1);
        minutes=Math.clamp(t.getInt("Minutes"),1,60);depot=t.contains("Depot")?BlockPos.of(t.getLong("Depot")):null;
        automatic=t.getBoolean("Automatic");strict=t.getBoolean("Strict");
        read(t,"White",white);read(t,"Black",black);read(t,"Stock",stock);
        depots.clear();for(long value:t.getLongArray("Depots"))depots.add(BlockPos.of(value));
        people=t.getInt("People");status=t.getString("Status");
    }
}