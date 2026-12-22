package com.dsh.awr.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import com.dsh.awr.entity.FactionUnit;
import com.dsh.awr.guard.Guard;

final class RetinueSkins {
    static ResourceLocation get(Entity e,String role){
        int n=switch(role){
            case "worker_farmer" -> 7;
            case "worker","worker_miner","worker_craftsman" -> 5;
            case "worker_lumberjack" -> 2;
            case "soldier" -> 4;
            case "commander" -> 3;
            default -> 1;
        };
        int key=e instanceof Guard g?g.getVariant().hashCode():e.getUUID().hashCode();
        String name=role+(n==1?"":"_"+(1+Math.floorMod(key,n)));
        return ResourceLocation.fromNamespaceAndPath("awr","textures/entity/retinue/po_"+name+".png");
    }
    static ResourceLocation soldier(FactionUnit unit){
        if(unit.isPassenger()&&unit.getVehicle() instanceof com.dsh.awr.entity.SiegeEngine)return get(unit,"siege_engineer");
        String job=unit.getRole();
        if(job.equals("druid"))return ResourceLocation.fromNamespaceAndPath("awr","textures/entity/faction/elf__elf_druid.png");
        if(job.contains("engineer"))return get(unit,"engineer");
        if(job.contains("commander"))return get(unit,"commander");
        if(unit.isArcher()&&unit.gun()==null)return get(unit,"archer");
        return get(unit,"soldier");
    }
}
