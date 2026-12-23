package com.dsh.awr.core;

import com.dsh.awr.entity.*;
import com.dsh.awr.warehouse.*;
import com.dsh.awr.territory.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import java.util.*;

public final class Outfits {
    public record Kit(UUID id,String name,boolean fuzzy,boolean down,ItemStack[] gear){
        public CompoundTag write(HolderLookup.Provider p){
            var t=new CompoundTag();t.putUUID("Id",id);t.putString("Name",name);t.putBoolean("Fuzzy",fuzzy);t.putBoolean("Down",down);
            for(int i=0;i<6;i++)t.put("Slot"+i,gear[i].saveOptional(p));return t;
        }
        static Kit read(CompoundTag t,HolderLookup.Provider p){
            var gear=new ItemStack[6];
            for(int i=0;i<6;i++)gear[i]=ItemStack.parseOptional(p,t.getCompound("Slot"+i));
            return new Kit(t.getUUID("Id"),t.getString("Name"),t.getBoolean("Fuzzy"),t.getBoolean("Down"),gear);
        }
    }
    public static final UUID NONE=new UUID(0,0);
    public final Map<UUID,Kit> kits=new LinkedHashMap<>();
    public final Map<UUID,UUID> links=new HashMap<>();
    public final Map<UUID,String> status=new HashMap<>();
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND};
    public static EquipmentSlot slot(int i){return SLOTS[i];}

    // Earlier builds saved four synthetic squad IDs. Remove only those links, preserving all items and templates.
    public void removeLegacyLinks(UUID owner){
        if(links.isEmpty())return;
        for(int i=0;i<4;i++){
            UUID id=UUID.nameUUIDFromBytes((owner+"/guard/"+i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            links.remove(id);status.remove(id);
        }
    }
    public CompoundTag save(HolderLookup.Provider p,boolean sync){
        var root=new CompoundTag();var list=new ListTag();
        for(var k:kits.values())list.add(k.write(p));root.put("Kits",list);
        var ids=new ListTag();
        links.forEach((id,k)->{var t=new CompoundTag();t.putUUID("Who",id);t.putUUID("Kit",k);if(sync)t.putString("State",status.getOrDefault(id,"等待领装"));ids.add(t);});
        root.put("Links",ids);return root;
    }
    public void load(CompoundTag root,HolderLookup.Provider p){
        kits.clear();links.clear();status.clear();
        for(var tag:root.getList("Kits",10)){var k=Kit.read((CompoundTag)tag,p);kits.put(k.id,k);}
        for(var tag:root.getList("Links",10)){var t=(CompoundTag)tag;UUID id=t.getUUID("Who");links.put(id,t.getUUID("Kit"));status.put(id,t.getString("State"));}
    }
    private static final List<String> TOOLS=List.of("wooden","golden","stone","iron","diamond","netherite");
    private static final List<String> ARMOR=List.of("leather","golden","chainmail","iron","diamond","netherite");
    private static String[] parts(ItemStack s){
        var id=BuiltInRegistries.ITEM.getKey(s.getItem());
        return id.getPath().split("_",2);
    }
    private static ItemStack normalized(ItemStack s,boolean fuzzy){
        var copy=s.copyWithCount(1);
        if(fuzzy){copy.remove(DataComponents.ENCHANTMENTS);copy.remove(DataComponents.DAMAGE);}
        return copy;
    }
    // Smaller is better. Unrelated components such as custom names must still match.
    public static int score(ItemStack want,ItemStack candidate,Kit kit){
        if(candidate.isEmpty()||want.isEmpty())return 999;
        if(ItemStack.isSameItemSameComponents(want,candidate))return 0;
        boolean same=want.is(candidate.getItem());
        if(same&&!kit.fuzzy||!same&&!kit.down)return 999;
        int delta=0;
        if(!same){
            var ns=BuiltInRegistries.ITEM.getKey(want.getItem()).getNamespace();
            if(!ns.equals(BuiltInRegistries.ITEM.getKey(candidate.getItem()).getNamespace()))return 999;
            var a=parts(want);var b=parts(candidate);
            if(a.length!=2||b.length!=2||!a[1].equals(b[1]))return 999;
            var tiers=switch(a[1]){
                case "axe","hoe","sword","shovel","pickaxe" -> TOOLS;
                case "boots","leggings","chestplate","helmet" -> ARMOR;
                default -> ns.equals("spartan_weaponry_unofficial")&&want.isDamageableItem()&&candidate.isDamageableItem()?TOOLS:List.<String>of();
            };
            delta=tiers.indexOf(a[0])-tiers.indexOf(b[0]);
            if(tiers.indexOf(b[0])<0||delta<=0)return 999;
        }
        
        if(!same){
            // Compare changes relative to material defaults, retaining custom components.
            var ax=want.getComponentsPatch().forget(t->kit.fuzzy&&(t==DataComponents.DAMAGE||t==DataComponents.ENCHANTMENTS));
            var by=candidate.getComponentsPatch().forget(t->kit.fuzzy&&(t==DataComponents.DAMAGE||t==DataComponents.ENCHANTMENTS));
            return ax.equals(by)?delta*2:999;
        }
        return ItemStack.isSameItemSameComponents(normalized(want,true),normalized(candidate,true))?1:999;
    }
    public static boolean belongs(Mob m,KingdomCoreBlockEntity core){
        if(!m.isAlive()||m.level()!=core.getLevel())return false;
        var l=(ServerLevel)m.level();
        if(m instanceof FactionUnit u)return !(u instanceof com.dsh.awr.guard.Guard)&&u.colonyMember(core.owner(),core.getBlockPos());
        if(m instanceof AwrWorkerEntity w)return w.isBoundTo(core.getBlockPos())&&w.ownerId().filter(core.owner()::equals).isPresent();
        if(m instanceof AwrCourierEntity c&&c.warehouse()!=null){
            var claim=TerritoryManager.get(l).claimContaining(c.warehouse()).orElse(null);
            return claim!=null&&claim.corePos().equals(core.getBlockPos())&&claim.owner().equals(core.owner());
        }
        return false;
    }
    private record Choice(WarehouseStorageBlockEntity store,int slot,int score){}
    private Choice best(ServerLevel l,WarehouseControlBlockEntity depot,Kit kit,int index,int current){
        Choice choice=null;
        for(var pos:depot.members()){
            if(!l.hasChunkAt(pos)||!(l.getBlockEntity(pos) instanceof WarehouseStorageBlockEntity store))continue;
            for(int i=0;i<store.getContainerSize();i++){
                var s=store.getItem(i);if(s.isEmpty())continue;
                int value=score(kit.gear[index],s,kit);
                if(value<current){
                    choice=new Choice(store,i,value);current=value;
                    if(value==0)return choice;
                }
            }
        }
        return choice;
    }
    private final Map<UUID,Long> next=new HashMap<>();
    private final Map<UUID,BlockPos> avoid=new HashMap<>();
    public void schedule(ServerLevel l,KingdomCoreBlockEntity core){
        if(links.isEmpty())return;
        var claim=TerritoryManager.get(l).claimContaining(core.getBlockPos()).orElse(null);
        if(claim==null||!claim.owner().equals(core.owner())||!claim.corePos().equals(core.getBlockPos()))return;
        var depots=new ArrayList<WarehouseControlBlockEntity>();
        for(var mark:core.rosterSites())if(mark.kind().equals("DEPOT")&&claim.contains(mark.pos())&&l.hasChunkAt(mark.pos())&&l.getBlockEntity(mark.pos()) instanceof WarehouseControlBlockEntity d&&!d.build.active())depots.add(d);
        int budget=12;
        var order=new ArrayList<>(core.rosterNpcs());
        order.sort(Comparator.comparingLong(e->next.getOrDefault(e.id(),0L)));
        for(var entry:order){
            UUID id=entry.id();var k=kits.get(links.get(id));if(k==null||l.getGameTime()<next.getOrDefault(id,0L))continue;
            if(!(l.getEntity(entry.id()) instanceof Mob mob)||!belongs(mob,core)||!claim.contains(mob.blockPosition()))continue;
            if(mob instanceof FactionUnit tech&&tech.isVehicleController()||mob.isPassenger()&&!(mob instanceof FactionUnit rider&&Cavalry.bound(rider))||mob.getTarget()!=null||mob instanceof AwrCourierEntity c&&c.delivering()||Trip.busy(mob))continue;
            if(--budget<0)break;
            next.put(id,l.getGameTime()+100);
            depots.sort(Comparator.comparingDouble(d->d.getBlockPos().distSqr(mob.blockPosition())+(d.getBlockPos().equals(avoid.get(id))?1e8:0)));
            int missing=0;boolean lower=false;WarehouseControlBlockEntity dest=null;
            for(int i=0;i<6;i++){
                if(k.gear[i].isEmpty())continue;
                int value=score(k.gear[i],mob.getItemBySlot(SLOTS[i]),k);
                if(value==0)continue;
                if(value==999)missing++;else if(value>1)lower=true;
                for(var d:depots){
                    var match=best(l,d,k,i,value);
                    if(match!=null){value=match.score;dest=d;if(value==0)break;}
                }
                if(dest!=null)break;
            }
            if(dest==null){status.put(id,missing>0?(depots.isEmpty()?"无可用仓库":"缺 "+missing+" 件"):(lower?"已用低阶":"已配齐"));continue;}
            status.put(id,"前往仓库");
            Trip.start(mob,new Trip(core,dest.getBlockPos(),k,l.getGameTime()));
        }
    }
    public void changed(){next.clear();avoid.clear();status.clear();}
    void equip(ServerLevel l,Mob m,WarehouseControlBlockEntity depot,Kit k){
        UUID id=m.getUUID();boolean full=false;
        for(int i=0;i<6;i++){
            var want=k.gear[i];if(want.isEmpty())continue;
            var slot=SLOTS[i];var old=m.getItemBySlot(slot);
            if(old.getCount()>1&&score(want,old,k)==999){full=true;continue;}
            var c=best(l,depot,k,i,score(want,old,k));if(c==null)continue;
            var stack=c.store.getItem(c.slot);
            if(old.getCount()>1){full=true;continue;}
            if(stack.getCount()>1&&!old.isEmpty()){
                boolean space=false;
                for(var pos:depot.members())if(l.hasChunkAt(pos)&&l.getBlockEntity(pos) instanceof WarehouseStorageBlockEntity store)
                    for(int n=0;n<store.getContainerSize();n++)if(store.getItem(n).isEmpty()){space=true;break;}
                if(!space){full=true;continue;}
            }
            var got=c.store.removeItem(c.slot,1);if(got.isEmpty())continue;
            if(!old.isEmpty()){
                if(c.store.getItem(c.slot).isEmpty())c.store.setItem(c.slot,old);
                else if(!depot.insertIntoStorage(old).isEmpty()){c.store.getItem(c.slot).grow(1);c.store.setChanged();full=true;continue;}
            }
            m.setItemSlot(slot,got);m.setDropChance(slot,0);
        }
        depot.refreshMembers();
        status.put(id,full?"回存空间不足":"已领装");next.remove(id);
        m.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
    }
    public static final class Trip {
        final KingdomCoreBlockEntity core;final BlockPos depot;final Kit kit;final long since;
        Trip(KingdomCoreBlockEntity c,BlockPos d,Kit k,long t){core=c;depot=d;kit=k;since=t;}
        public static boolean busy(Mob m){return m instanceof FactionUnit f&&f.trip!=null||m instanceof AwrWorkerEntity w&&w.trip!=null||m instanceof AwrCourierEntity c&&c.trip!=null;}
        static void start(Mob m,Trip trip){
            if(trip!=null)m.getNavigation().stop();
            if(m instanceof FactionUnit f)f.trip=trip;else if(m instanceof AwrWorkerEntity w)w.trip=trip;else if(m instanceof AwrCourierEntity c)c.trip=trip;
        }
        public boolean walk(Mob m){
            var l=(ServerLevel)m.level();var book=core.outfits;UUID id=m.getUUID();
            Mob body=m instanceof FactionUnit rider&&Cavalry.mount(rider)!=null?Cavalry.mount(rider):m;
            if(core.isRemoved()||!belongs(m,core)||book.kits.get(book.links.get(id))!=kit||m.getTarget()!=null||m.isPassenger()&&body==m||!l.hasChunkAt(depot)
               ||!(l.getBlockEntity(depot) instanceof WarehouseControlBlockEntity d)||d.build.active()){stop(m);return false;}
            if(body.distanceToSqr(Vec3.atCenterOf(depot))<Math.pow(2.5+body.getBbWidth()/2,2)){
                var claim=TerritoryManager.get(l).claimAt(core.getBlockPos());
                if(claim==null||!claim.owner().equals(core.owner())||!claim.contains(depot)||!claim.contains(m.blockPosition())){stop(m);return false;}
                d.refreshMembers();book.equip(l,m,d,kit);stop(m);return false;
            }
            if(l.getGameTime()-since>1200){fail(m);return false;}
            if(!body.onGround()&&!body.isInWater()&&l.getGameTime()-since<30)return true;
            if(body.getNavigation().isDone()||m.tickCount%60==0){
                var nav=body.getNavigation();
                var direct=nav.createPath(depot,1,200);
                if(direct!=null&&direct.canReach()&&nav.moveTo(direct,1.08))return true;
                for(var dir:Direction.Plane.HORIZONTAL){
                    var pos=depot.relative(dir);
                    for(int offset:new int[]{0,1}){
                        var path=nav.createPath(pos.above(offset),0,200);
                        if(path!=null&&path.canReach()&&nav.moveTo(path,1.08))return true;
                    }
                }
                fail(m);return false;
            }
            return true;
        }
        void fail(Mob m){
            UUID id=m.getUUID();core.outfits.avoid.put(id,depot);core.outfits.status.put(id,"路线不通");stop(m);
        }
        void stop(Mob m){if(m.getVehicle() instanceof Mob body)body.getNavigation().stop();m.getNavigation().stop();start(m,null);}
    }
}
