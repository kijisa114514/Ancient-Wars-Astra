package com.dsh.awr.item;

import com.dsh.awr.entity.Airfield;
import com.dsh.awr.network.RadioPacket;
import com.dsh.awr.core.NpcRoster;
import com.dsh.awr.territory.TerritoryManager;
import com.dsh.awr.worksite.AwrWorksiteBlockEntity;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import java.util.*;

public final class Radio extends Item {
    public static final int MAX=9;
    public Radio(){super(new Properties().stacksTo(1));}
    public static ItemStack held(Player p){
        for(var h:InteractionHand.values())if(p.getItemInHand(h).getItem() instanceof Radio)return p.getItemInHand(h);
        return ItemStack.EMPTY;
    }
    public static boolean guns(ItemStack s){return GarrisonOrder.data(s).getBoolean("Artillery");}
    public static int count(ItemStack s){return Mth.clamp(GarrisonOrder.data(s).getInt("Sorties"),1,MAX);}
    public static String label(ItemStack s){return guns(s)?"炮击 · 未开放":"轰炸 · "+count(s)+" 架次";}
    public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
        lines.add(Component.literal(label(s)));
        lines.add(Component.literal("右键空气设置支援，手持时按提示键呼叫"));
        lines.add(Component.literal("§c区域打击有散布，友军也会受伤"));
    }
    public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand h){
        var s=p.getItemInHand(h);
        if(p instanceof ServerPlayer sp&&!p.isSpectator()){
            var list=flights(sp,null);
            RadioPacket.open(sp,guns(s),count(s),list.size(),(int)list.stream().filter(Airfield.Flight::ready).count());
        }
        return InteractionResultHolder.sidedSuccess(s,l.isClientSide);
    }
    private static List<Airfield.Flight> flights(ServerPlayer p,BlockPos goal){
        var l=p.serverLevel();var result=new ArrayList<Airfield.Flight>();
        var seen=new HashSet<BlockPos>();
        for(var c:TerritoryManager.get(l).all()){
            if(!c.owner().equals(p.getUUID()))continue;
            for(var mark:NpcRoster.scanWorksites(l,c.corePos(),c.radiusChunks())){
                if(!mark.kind().equals("AWR_AIRFIELD")||!c.contains(mark.pos())||!seen.add(mark.pos()))continue;
                if(l.getBlockEntity(mark.pos()) instanceof AwrWorksiteBlockEntity site&&!site.build.active())
                    site.airfield.available(p,goal,result);
            }
        }
        result.sort(Comparator.comparing(Airfield.Flight::ready).reversed().thenComparingDouble(Airfield.Flight::distance));
        return result;
    }
    public static BlockPos sight(Player p,int reach){
        Vec3 eye=p.getEyePosition(),dir=p.getViewVector(1),start=eye;
        var l=p.level();
        for(int i=0;i<reach;i+=8){
            Vec3 end=eye.add(dir.scale(Math.min(i+8,reach)));
            var a=BlockPos.containing(start);var b=BlockPos.containing(end);
            if(!l.hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b)))return null;
            var hit=l.clip(new ClipContext(start,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
            if(hit.getType()==HitResult.Type.BLOCK)return hit.getBlockPos();
            start=end;
        }
        return null;
    }
    private static void say(ServerPlayer p,String s){p.displayClientMessage(Component.literal(s),true);}
    public static void command(ServerPlayer p,int op,int value,BlockPos target){
        var s=held(p);if(s.isEmpty()||p.isSpectator())return;
        if(op==0||op==1){
            boolean artillery=op==0?!guns(s):value<0;
            int n=op==0?count(s):Mth.clamp(Math.abs(value),1,MAX);
            CustomData.update(DataComponents.CUSTOM_DATA,s,t->{t.putBoolean("Artillery",artillery);t.putInt("Sorties",n);});
            if(op==0)say(p,label(s));
            return;
        }
        if(op!=2||p.getCooldowns().isOnCooldown(s.getItem()))return;
        if(guns(s)){say(p,"炮击尚未开放，未消耗物资");return;}
        int reach=Math.min(512,16*Math.min(p.requestedViewDistance(),p.getServer().getPlayerList().getViewDistance()));
        if(!target.equals(sight(p,reach))){say(p,"请瞄准视野内无遮挡的方块");return;}
        var l=p.serverLevel();
        if(!l.getWorldBorder().isWithinBounds(target)||!l.mayInteract(p,target)){say(p,"标定位置受保护");return;}
        p.getCooldowns().addCooldown(s.getItem(),20);
        var point=target.above();var list=flights(p,point);int n=count(s);
        if(list.isEmpty()){say(p,"无可用飞机，请检查机场加载、驾驶员、任务占用和航程");return;}
        int used=Math.min(n,list.size()),ready=0;
        for(int i=0;i<used;i++){
            var flight=list.get(i);
            flight.assign(point,1+(n-i-1)/used);
            if(flight.ready())ready++;
        }
        say(p,"已标定 "+target.toShortString()+" · "+n+" 架次 · 就绪 "+ready+" 架 · 注意友伤");
        p.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value(),net.minecraft.sounds.SoundSource.PLAYERS,.75f,1.2f);
        for(double y=.5;y<5;y+=.45)l.sendParticles(p,net.minecraft.core.particles.ParticleTypes.END_ROD,true,target.getX()+.5,target.getY()+y,target.getZ()+.5,1,0,0,0,0);
    }
}