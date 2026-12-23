package com.dsh.awr.core;

import com.dsh.awr.entity.FactionUnit;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import java.util.*;
import static com.dsh.awr.core.Outfits.NONE;

/** The core owns squad IDs. Soldiers carry their single membership across unloads. */
public final class Legion {
    public static final int CREATE=10, RENAME=11, DISBAND=12, ASSIGN=13;
    private static final String KEY="AwrLegionSquad";
    public final Map<UUID,String> squads=new LinkedHashMap<>();
    // Only populated in menu snapshots.
    public final Map<UUID,UUID> members=new HashMap<>();
    public final Map<UUID,String> weapons=new HashMap<>();
    public boolean synced;

    public CompoundTag save(){
        var data=new CompoundTag();
        var list=new ListTag();
        squads.forEach((id,name)->{
            var row=new CompoundTag();
            row.putUUID("Id",id);
            row.putString("Name",name);
            list.add(row);
        });
        data.put("Squads",list);
        return data;
    }
    public void load(CompoundTag data){
        squads.clear();
        members.clear();
        weapons.clear();
        for(var t:data.getList("Squads",10)){
            var row=(CompoundTag)t;
            if(row.hasUUID("Id"))squads.put(row.getUUID("Id"),row.getString("Name"));
        }
        synced=data.contains("Roster");
        for(var t:data.getList("Roster",10)){
            var row=(CompoundTag)t;
            var id=row.getUUID("Unit");
            members.put(id,row.hasUUID("Group")?row.getUUID("Group"):NONE);
            weapons.put(id,row.getString("Weapon"));
        }
    }
    public UUID squad(FactionUnit unit){
        var tag=unit.getPersistentData();
        if(!tag.hasUUID(KEY))return NONE;
        UUID id=tag.getUUID(KEY);
        return squads.containsKey(id)?id:NONE;
    }
    public CompoundTag snapshot(KingdomCoreBlockEntity core,ServerLevel level){
        var data=save();
        var list=new ListTag();
        for(var entry:core.rosterNpcs()){
            if(!(level.getEntity(entry.id()) instanceof FactionUnit unit)||unit.engineer()||!Outfits.belongs(unit,core))continue;
            var row=new CompoundTag();
            row.putUUID("Unit",entry.id());
            var id=squad(unit);
            if(!id.equals(NONE))row.putUUID("Group",id);
            row.putString("Weapon",BuiltInRegistries.ITEM.getKey(unit.getMainHandItem().getItem()).toString());
            list.add(row);
        }
        data.put("Roster",list);
        return data;
    }
    // Called after the menu, distance and ownership checks in KitPacket.
    public String change(KingdomCoreBlockEntity core,ServerLevel level,int op,UUID id,UUID npc,String text){
        String name=text.strip();
        if(op!=CREATE && !squads.containsKey(id) && !(op==ASSIGN && id.equals(NONE)))return "小队已不存在";
        if(op==CREATE||op==RENAME){
            if(name.isEmpty()||name.length()>12||name.chars().anyMatch(Character::isISOControl))return "请输入 1 至 12 字的队名";
            for(var e:squads.entrySet())
                if((op==CREATE||!id.equals(e.getKey()))&&name.equalsIgnoreCase(e.getValue()))return "队名重复";
            squads.put(op==CREATE?UUID.randomUUID():id,name);
            core.setChanged();
            return op==CREATE?"已新建小队":"已更名";
        }
        if(op==DISBAND){
            // Unloaded units with the old ID also resolve to NONE, even after reusing the name.
            squads.remove(id);
            core.setChanged();
            return "已解散，队员转为未编组";
        }
        if(op!=ASSIGN)return "无效操作";
        if(!(level.getEntity(npc) instanceof FactionUnit unit)||unit.engineer()||!Outfits.belongs(unit,core)
            ||core.rosterNpcs().stream().noneMatch(e->e.id().equals(npc))
            ||unit.chunkPosition().getChessboardDistance(new net.minecraft.world.level.ChunkPos(core.getBlockPos()))>core.radiusChunks())
            return "士兵已离开本领地";
        if(id.equals(NONE))unit.getPersistentData().remove(KEY);
        else unit.getPersistentData().putUUID(KEY,id);
        return id.equals(NONE)?"已移出小队":"已编入 "+squads.get(id);
    }
}