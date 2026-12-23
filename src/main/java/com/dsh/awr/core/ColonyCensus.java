package com.dsh.awr.core;

import com.dsh.awr.entity.*;
import com.dsh.awr.territory.TerritoryManager;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.*;
import java.util.*;

/** Retain residents during chunk unloads and expeditions, including when their core is unloaded. */
@EventBusSubscriber(modid="awr")
public final class ColonyCensus extends SavedData {
    private record Home(BlockPos core,UUID owner){}
    private final Map<UUID,Home> homes=new HashMap<>();
    private final Map<Home,Set<UUID>> groups=new HashMap<>();
    public static ColonyCensus get(ServerLevel level){
        return level.getDataStorage().computeIfAbsent(new Factory<>(ColonyCensus::new,ColonyCensus::load,null),"awr_census");
    }
    private static Home home(ServerLevel l,Mob m){
        if(m instanceof FactionUnit u && !(u instanceof com.dsh.awr.guard.Guard) && u.lord()!=null && u.getHome()!=null)
            return new Home(u.getHome(),u.lord());
        if(m instanceof AwrWorkerEntity w && w.core()!=null && w.ownerId().isPresent())
            return new Home(w.core(),w.ownerId().get());
        if(m instanceof AwrCourierEntity c && c.warehouse()!=null){
            var claim=TerritoryManager.get(l).claimContaining(c.warehouse()).orElse(null);
            if(claim!=null)return new Home(claim.corePos(),claim.owner());
        }
        return null;
    }
    private void put(UUID id,Home h){
        Home old=homes.get(id);
        if(Objects.equals(old,h))return;
        if(old!=null){
            homes.remove(id);
            var members=groups.get(old);members.remove(id);
            if(members.isEmpty())groups.remove(old);
        }
        if(h!=null){
            homes.put(id,h);groups.computeIfAbsent(h,k->new HashSet<>()).add(id);
        }
        setDirty();
    }
    private static boolean person(Object m){
        return m instanceof FactionUnit || m instanceof AwrWorkerEntity || m instanceof AwrCourierEntity;
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent event){
        if(event.getLevel() instanceof ServerLevel l && event.getEntity() instanceof Mob m && person(m))
            get(l).put(m.getUUID(),home(l,m));
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event){
        if(event.getLevel() instanceof ServerLevel l && event.getEntity() instanceof Mob m && person(m)){
            var reason=m.getRemovalReason();
            if(reason!=null && (reason.shouldDestroy() || reason==net.minecraft.world.entity.Entity.RemovalReason.CHANGED_DIMENSION))
                get(l).put(m.getUUID(),null);
        }
    }
    Set<UUID> members(ServerLevel l,KingdomCoreBlockEntity core){
        var key=new Home(core.getBlockPos(),core.owner());
        for(var entry:core.rosterNpcs())if(!homes.containsKey(entry.id()) && l.getEntity(entry.id()) instanceof Mob m && m.isAlive())
            put(entry.id(),home(l,m));
        var group=groups.get(key);
        if(group==null)return Set.of();
        for(UUID id:List.copyOf(group))if(l.getEntity(id) instanceof Mob m && !Outfits.belongs(m,core))
            put(id,m.isAlive()?home(l,m):null);
        return group;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
        var list=new ListTag();
        homes.forEach((id,h)->{
            var row=new CompoundTag();row.putUUID("Id",id);row.putUUID("Owner",h.owner());
            row.putLong("Core",h.core().asLong());list.add(row);
        });
        tag.put("People",list);return tag;
    }
    private static ColonyCensus load(CompoundTag tag,HolderLookup.Provider provider){
        var result=new ColonyCensus();
        for(var entry:tag.getList("People",Tag.TAG_COMPOUND)){
            var t=(CompoundTag)entry;
            result.put(t.getUUID("Id"),new Home(BlockPos.of(t.getLong("Core")),t.getUUID("Owner")));
        }
        return result;
    }
}