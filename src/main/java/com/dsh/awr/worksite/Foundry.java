package com.dsh.awr.worksite;

import com.dsh.awr.AwrMod;
import com.dsh.awr.entity.SiegeEngine;
import com.dsh.awr.entity.Kestrel;
import com.dsh.awr.entity.SiegeEngine.Type;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.sounds.*;
import net.minecraft.core.particles.ParticleTypes;
import java.util.*;

public final class Foundry {
    public static final List<Type> CATALOG=java.util.stream.Stream.concat(
        java.util.stream.Stream.of(Type.T35,Type.M50_ONTOS,Type.TREBUCHET_GIANT),
        Arrays.stream(Type.values()).filter(t->!t.cargo&&!t.boat)).distinct().toList();
    public record Bill(int iron,int copper,int coal,int timber,int cycles){}
    public static Bill bill(Type t){
        if(t==Type.T35)return new Bill(64,32,24,0,24);
        if(t.tank())return new Bill(48,24,16,0,18);
        if(t==Type.PONTOON_BRIDGE)return new Bill(18,8,6,56,14);
        if(t==Type.TREBUCHET_GIANT)return new Bill(16,8,8,48,16);
        if(t.brass())return new Bill(24,12,8,0,10);
        return new Bill(10,4,4,20,8);
    }
    public static final int PLANE=CATALOG.size();
    public static final int BUILD_PLANE=89;
    public static final Bill AIRFRAME=new Bill(24,12,8,32,16);
    public boolean aircraft(){return mode==PLANE;}
    private Bill cost(){return aircraft()?AIRFRAME:bill(type());}
    public static boolean wide(AwrWorksiteBlockEntity site){
        return Math.max(site.sizeX(),site.sizeZ())>23;
    }
    public Kestrel parked(AwrWorksiteBlockEntity site,int i){
        var pos=spot(site,i);
        var list=site.getLevel().getEntitiesOfClass(Kestrel.class,new AABB(pos).inflate(1),e->e.atFoundry(site.getBlockPos())&&e.isAlive()&&e.blockPosition().equals(pos));
        return list.size()==1?list.getFirst():null;
    }
    public boolean deliver(AwrWorksiteBlockEntity site,net.minecraft.server.level.ServerPlayer p,BlockPos target,int slot,int source,UUID expected){
        if(!p.serverLevel().hasChunkAt(target)||!(p.serverLevel().getBlockEntity(target) instanceof AwrWorksiteBlockEntity airport))return false;
        var plane=parked(site,source);
        if(plane==null||!plane.getUUID().equals(expected)||!airport.airfield.acceptDelivery(p,site,plane,slot)){if(!running)status=8;return false;}
        if(!running)status=7;
        sync(site);return true;
    }
    public int mode,progress,status,bay=-1;
    public static final int[] BAYS={0,-8,8};
    public BlockPos spot(AwrWorksiteBlockEntity site,int i){
        Direction d=site.getBlockState().getValue(AwrWorksiteBlock.FACING);
        return site.getBlockPos().relative(d,9).relative(d.getClockWise(),BAYS[i]*(wide(site)?2:1));
    }
    private void sync(AwrWorksiteBlockEntity site){
        site.setChanged();
        site.getLevel().sendBlockUpdated(site.getBlockPos(),site.getBlockState(),site.getBlockState(),3);
    }
    public boolean running;
    public Type type(){return CATALOG.get(mode);}
    public void save(CompoundTag t){
        t.putInt("BaySlot",bay+1);t.putString("Casting",aircraft()?"kestrel":type().id);t.putInt("CastProgress",progress);t.putBoolean("CastingActive",running);
    }
    public void load(CompoundTag t){
        mode=0;
        for(int i=0;i<CATALOG.size();i++)if(CATALOG.get(i).id.equals(t.getString("Casting")))mode=i;

        if("kestrel".equals(t.getString("Casting")))mode=PLANE;
        progress=Math.clamp(t.getInt("CastProgress"),0,cost().cycles);
        running=t.getBoolean("CastingActive");bay=running?Math.clamp(t.getInt("BaySlot")-1,-1,2):-1;
    }
    public boolean button(int id,AwrWorksiteBlockEntity site,ServerLevel level){
        if(id==23&&running){
            running=false;bay=-1;status=0;progress=0;sync(site);return true;
        }
        if(running||id!=BUILD_PLANE&&(id<40||id>=40+CATALOG.size()))return false;

        mode=id==BUILD_PLANE?PLANE:id-40;progress=0;bay=-1;
        if(site.workerCount(level)==0)status=5;
        else if(!pay(site.items().stream().map(ItemStack::copy).toList()))status=1;
        else if(vacant(site,level)==null)status=2;
        else{
            running=true;status=3;
            level.playSound(null,spot(site,bay),SoundEvents.ANVIL_LAND,SoundSource.BLOCKS,.65f,1f);
        }
        sync(site);return true;
    }
    private boolean take(List<ItemStack> slots,Item kind,int n){
        for(var s:slots){
            if(n<=0)return true;
            if(kind!=null?s.is(kind):s.is(net.minecraft.tags.ItemTags.LOGS)){
                int use=Math.min(s.getCount(),n);s.shrink(use);n-=use;
            }
        }
        return n==0;
    }
    private boolean pay(List<ItemStack> slots){
        var b=cost();
        return take(slots,Items.IRON_INGOT,b.iron)&&take(slots,Items.COPPER_INGOT,b.copper)&&take(slots,Items.COAL,b.coal)&&take(slots,null,b.timber);
    }
    public BlockPos vacant(AwrWorksiteBlockEntity site,ServerLevel l){
        Direction d=site.getBlockState().getValue(AwrWorksiteBlock.FACING);
        bays:for(int k=0;k<3;k++){
            if(bay>=0&&k!=bay)continue;
            boolean legacy=!wide(site);
            if(aircraft()&&legacy&&k!=0)continue;
            var pos=spot(site,k);
            int half=aircraft()?7:3;
            int w=d.getAxis()==Direction.Axis.X?6:half,h=d.getAxis()==Direction.Axis.X?half:6;
            var box=new AABB(pos).inflate(w,0,h).expandTowards(0,12,0);
            if(!l.hasChunksAt(pos.offset(-w,-1,-h),pos.offset(w,12,h))
                ||!l.getEntitiesOfClass(SiegeEngine.class,legacy&&aircraft()?site.workArea():box,SiegeEngine::isAlive).isEmpty()
                ||!l.getEntitiesOfClass(Kestrel.class,legacy?site.workArea():box,Kestrel::isAlive).isEmpty())continue;
            for(var p:BlockPos.betweenClosed(pos.offset(-w,0,-h),pos.offset(w,0,h))){
                var f=p.below();
                if(legacy&&aircraft()&&l.getBlockState(p).is(com.dsh.awr.registry.AwrBlocks.FOUNDRY_FENCE.get())){
                    if(!l.canSeeSky(p.above())||!l.getBlockState(f).isFaceSturdy(l,f,Direction.UP))continue bays;
                    continue;
                }
                if(!l.getBlockState(f).isFaceSturdy(l,f,Direction.UP)||!l.canSeeSky(p)||!l.getFluidState(p).isEmpty())continue bays;
            }
            if(legacy&&aircraft()){
                for(var p:BlockPos.betweenClosed(pos.offset(-w,0,-h),pos.offset(w,5,h))){
                    var state=l.getBlockState(p);
                    if(!state.getCollisionShape(l,p).isEmpty()&&!(p.getY()==pos.getY()&&state.is(com.dsh.awr.registry.AwrBlocks.FOUNDRY_FENCE.get())))continue bays;
                }
                if(l.getWorldBorder().isWithinBounds(box)){bay=k;return pos;}
            }else if(l.getWorldBorder().isWithinBounds(box)&&!l.getBlockCollisions(null,box).iterator().hasNext()){bay=k;return pos;}
        }
        return null;
    }
    boolean operate(AwrWorksiteBlockEntity site,ServerLevel l){
        if(!running)return false;
        var next=site.items().stream().map(ItemStack::copy).toList();
        if(!pay(next)){status=1;return false;}
        int prior=bay;var spot=vacant(site,l);
        if(spot==null){status=2;return false;}
        if(prior!=bay)sync(site);
        status=3;
        var base=site.getBlockPos();
        if(progress<cost().cycles){
            progress++;site.setChanged();if(aircraft()&&progress%4==0)sync(site);
            double angle=progress*2.39996;
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK,spot.getX()+.5+1.1*Math.cos(angle),spot.getY()+.85,spot.getZ()+.5+1.2*Math.sin(angle),18,.18,.16,.18,.09);
            l.playSound(null,base,SoundEvents.ANVIL_USE,SoundSource.BLOCKS,.32f,1.15f);
            for(var viewer:l.players())if(viewer.distanceToSqr(base.getX(),base.getY(),base.getZ())<96*96)
                l.sendParticles(viewer,ParticleTypes.LAVA,true,base.getX()+.5,base.getY()+1.05,base.getZ()+.5,5,.19,.05,.19,.04);
            if(progress<cost().cycles)return false;
        }
        if(aircraft()){
            var claim=com.dsh.awr.territory.TerritoryManager.get(l).claimContaining(base).orElse(null);
            if(claim==null||!Kestrel.assemble(l,claim.owner(),base,spot,site.getBlockState().getValue(AwrWorksiteBlock.FACING).toYRot())){status=2;return false;}
        }else{
        var engine=AwrMod.SIEGE_ENGINE.get().create(l);
        if(engine==null)return false;
        engine.setEngineType(type());engine.setTier(1);engine.setFaction("player");
        com.dsh.awr.territory.TerritoryManager.get(l).claimContaining(base).ifPresent(claim->com.dsh.awr.combat.Allies.mark(engine,claim.owner()));
        engine.moveTo(spot.getX()+.5,spot.getY(),spot.getZ()+.5,site.getBlockState().getValue(AwrWorksiteBlock.FACING).toYRot(),0);
        if(l.getBlockCollisions(engine,engine.getBoundingBox()).iterator().hasNext()||!l.addFreshEntity(engine)){status=2;return false;}
        }
        for(int i=0;i<next.size();i++)site.setItem(i,next.get(i));
        progress=0;running=false;status=aircraft()?6:4;bay=-1;sync(site);
        l.playSound(null,spot,SoundEvents.ANVIL_LAND,SoundSource.BLOCKS,.65f,1.1f);
        l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,spot.getX()+.5,spot.getY()+1.3,spot.getZ()+.5,24,1.2,.6,1.2,.04);
        return true;
    }
}

