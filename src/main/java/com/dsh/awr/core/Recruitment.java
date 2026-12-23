package com.dsh.awr.core;

import com.dsh.awr.*;
import com.dsh.awr.entity.*;
import com.dsh.awr.item.Backpack;
import com.dsh.awr.territory.TerritoryManager;
import com.dsh.awr.warehouse.WarehouseControlBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import java.util.*;

public final class Recruitment {
    private Recruitment(){}
    public static final List<Item> FOOD=List.of(Items.APPLE,Items.BREAD,Items.COOKED_BEEF,Items.COOKED_CHICKEN,Items.COOKED_PORKCHOP,Items.COOKED_MUTTON);
    public static final List<String> ROLES=List.of("工人","战斗兵","信使","工程技师");
    public static int gold(int role){return role==0?AwrConfig.WORKER_HIRE_GOLD.get():4;}
    public static ItemStack equipment(Inventory inv,int role){
        for(int i=-2;i<inv.getContainerSize();i++){
            var s=i==-2?inv.getSelected():inv.getItem(i==-1?40:i);
            if(role==0||role==3?s.is(Items.IRON_PICKAXE):role==1?s.is(Items.IRON_SWORD):Backpack.available(s))return s;
        }
        return ItemStack.EMPTY;
    }
    private static UUID fail(ServerPlayer p,String reason){
        p.displayClientMessage(Component.literal(reason),true);return null;
    }
    public static boolean courier(ServerPlayer p,WarehouseControlBlockEntity depot){
        var level=p.serverLevel();
        var claim=TerritoryManager.get(level).claimContaining(depot.getBlockPos()).orElse(null);
        if(claim==null||!(level.getBlockEntity(claim.corePos()) instanceof KingdomCoreBlockEntity core)){
            fail(p,"信使需要领地内的仓库");return false;
        }
        return hire(core,p,2,depot)!=null;
    }
    public static UUID hire(KingdomCoreBlockEntity core,ServerPlayer p,int role,WarehouseControlBlockEntity depot){
        var level=p.serverLevel();
        if(role<0||role>=ROLES.size()||p.isSpectator()||!core.isOwner(p)||core.getLevel()!=level)return fail(p,"只有领主可以招募");
        var home=core.getBlockPos();
        if(role==2){
            var claim=TerritoryManager.get(level).claimAt(home);
            if(claim==null||!claim.owner().equals(p.getUUID()))return fail(p,"需要有效领地");
            if(depot==null){
                double closest=Double.MAX_VALUE;
                for(var mark:core.rosterSites()){
                    if(!mark.kind().equals("DEPOT")||!claim.contains(mark.pos())||!level.hasChunkAt(mark.pos()))continue;
                    if(level.getBlockEntity(mark.pos()) instanceof WarehouseControlBlockEntity d&&!d.build.active()&&home.distSqr(mark.pos())<closest){
                        closest=home.distSqr(mark.pos());depot=d;
                    }
                }
            }
            if(depot==null||depot.build.active()||!claim.contains(depot.getBlockPos()))return fail(p,"请先在领地建成仓库");
        }
        var inv=p.getInventory();var gear=equipment(inv,role);
        var missing=new ArrayList<String>();
        int amount=gold(role);
        if(inv.countItem(Items.GOLD_INGOT)<amount)missing.add("金锭×"+(amount-inv.countItem(Items.GOLD_INGOT)));
        if(gear.isEmpty())missing.add(role==0||role==3?"铁镐":role==1?"铁剑":"空背包");
        for(var food:FOOD)if(inv.countItem(food)==0)missing.add(new ItemStack(food).getHoverName().getString());
        if(!missing.isEmpty())return fail(p,"缺少 "+String.join("、",missing));
        BlockPos base=role==2?depot.getBlockPos():home;
        var spot=AwrWorkerEntity.findStandSpot(level,base);
        Mob mob=switch(role){
            case 0->AwrEntities.WORKER.get().create(level);
            case 1,3->AwrMod.FACTION_UNIT.get().create(level);
            default->AwrEntities.COURIER.get().create(level);
        };
        if(mob==null)return fail(p,"招募失败");
        mob.moveTo(spot.getX()+.5,spot.getY(),spot.getZ()+.5,level.random.nextFloat()*360,0);
        mob.setPersistenceRequired();
        if(mob instanceof AwrWorkerEntity worker)worker.bind(p.getUUID(),home);
        if(mob instanceof FactionUnit unit){unit.recruit(p.getUUID(),home);if(role==3)unit.makeEngineer();}
        if(mob instanceof AwrCourierEntity c){
            c.bind(base);c.equipPack(gear.copyWithCount(1));
        }else{
            mob.setItemSlot(EquipmentSlot.MAINHAND,gear.copyWithCount(1));
            mob.setDropChance(EquipmentSlot.MAINHAND,0);
        }
        if(!level.addFreshEntity(mob))return fail(p,"招募失败，材料未消耗");
        gear.shrink(1);
        consume(inv,Items.GOLD_INGOT,amount);
        for(var item:FOOD)consume(inv,item,1);
        inv.setChanged();
        // The core has no inventory slots, so refresh the samples and price indicators directly.
        for(int i=0;i<inv.getContainerSize();i++)p.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(-2,0,i,inv.getItem(i)));
        core.refreshRoster(level);
        p.displayClientMessage(Component.literal("已招募"+ROLES.get(role)+(role==2?" · "+base.toShortString():"")),true);
        return mob.getUUID();
    }
    public static void consume(Inventory inv,Item item,int n){
        for(int i=0;i<inv.getContainerSize()&&n>0;i++){
            var stack=inv.getItem(i);
            if(stack.is(item)){int used=Math.min(stack.getCount(),n);stack.shrink(used);n-=used;}
        }
    }
}
