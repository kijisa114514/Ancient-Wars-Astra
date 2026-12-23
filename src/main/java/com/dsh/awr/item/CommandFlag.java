package com.dsh.awr.item;

import com.dsh.awr.core.*;
import com.dsh.awr.entity.*;
import com.dsh.awr.network.FlagPacket;
import com.dsh.awr.territory.TerritoryManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static com.dsh.awr.core.Outfits.NONE;

@EventBusSubscriber(modid="awr")
public final class CommandFlag extends Item {
    public CommandFlag(){super(new Properties().stacksTo(1));}
    public static boolean held(Player p){return p.getMainHandItem().getItem() instanceof CommandFlag||p.getOffhandItem().getItem() instanceof CommandFlag;}
    public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
        lines.add(Component.literal("右键空处打开军团，右键士兵临时选中"));
        lines.add(Component.literal("驻守：右键定点，潜行点两端列阵"));
        lines.add(Component.literal("巡逻：右键加点，潜行右键完成"));
    }
    private static final Map<ServerPlayer,Session> sessions=new WeakHashMap<>();
    static final class Session {
        BlockPos pos;
        String dim;
        UUID target=NONE;
        boolean patrol,show;
        List<BlockPos> draft=new ArrayList<>();
        CompoundTag last=new CompoundTag();
        void select(UUID id){target=id;draft.clear();show=true;}
    }
    private static void say(ServerPlayer p,String text){p.displayClientMessage(Component.literal(text),true);}
    private static KingdomCoreBlockEntity resolve(ServerPlayer p,BlockPos requested){
        if(p.isSpectator())return null;
        var l=p.serverLevel();var s=sessions.computeIfAbsent(p,key->new Session());
        String dim=l.dimension().location().toString();
        if(requested==null){
            var claims=TerritoryManager.get(l);
            var local=claims.claimContaining(p.blockPosition()).filter(a->a.owner().equals(p.getUUID())).orElse(null);
            if(s.pos!=null&&dim.equals(s.dim)&&!s.target.equals(NONE))requested=s.pos;
            else if(local!=null)requested=local.corePos();
            else if(s.pos!=null&&dim.equals(s.dim))requested=s.pos;
            else requested=claims.all().stream().filter(a->a.owner().equals(p.getUUID()))
                .map(a->a.corePos()).min(Comparator.comparingDouble(a->a.distSqr(p.blockPosition()))).orElse(null);
        }
        if(requested==null||!l.hasChunkAt(requested)||!(l.getBlockEntity(requested) instanceof KingdomCoreBlockEntity core)||!core.isOwner(p)){
            say(p,"请靠近自己的领地核心");sessions.remove(p);return null;
        }
        if(!dim.equals(s.dim)||!requested.equals(s.pos)){
            s=new Session();sessions.put(p,s);s.pos=requested;s.dim=dim;
        }
        return core;
    }
    private static List<FactionUnit> troops(ServerPlayer p,KingdomCoreBlockEntity core){
        var list=new ArrayList<FactionUnit>();
        for(var e:p.serverLevel().getAllEntities())if(e instanceof FactionUnit u&&!u.engineer()&&Outfits.belongs(u,core))list.add(u);
        list.sort(Comparator.comparing(u->u.getUUID().toString()));
        return list;
    }
    private static boolean selected(Session s,KingdomCoreBlockEntity core,FactionUnit u){
        return !s.target.equals(NONE)&&(s.target.equals(u.getUUID())||s.target.equals(core.legion.squad(u)));
    }
    private static void sync(ServerPlayer p,KingdomCoreBlockEntity core,boolean open,String msg){
        var s=sessions.get(p);
        var tag=core.legion.save();
        tag.putLong("Core",s.pos.asLong());tag.putUUID("Target",s.target);
        tag.putBoolean("Patrol",s.patrol);tag.putString("Msg",msg);
        tag.put("Draft",FieldOrder.route(s.patrol,s.draft));
        tag.put("Last",s.last.copy());
        if(open)tag.put("Library",core.orders.copy());
        var rows=new ListTag();var seen=new HashSet<CompoundTag>();var paths=new ListTag();
        var slots=new ArrayList<Long>();
        String target=core.legion.squads.getOrDefault(s.target,"未选择");
        for(var u:troops(p,core)){
            boolean chosen=selected(s,core,u);
            if(!open&&!chosen)continue;
            var row=new CompoundTag();row.putUUID("Id",u.getUUID());
            String name=("druid".equals(u.getRole())?"德":Cavalry.bound(u)?"骑":u.isArcher()?"射":"步")+" "+u.getUUID().toString().substring(0,4);
            row.putString("Name",name);row.putUUID("Group",core.legion.squad(u));
            var task=u.getPersistentData().getCompound(FieldOrder.KEY);
            if(!task.isEmpty())row.putString("Order",FieldOrder.label(task));
            rows.add(row);
            if(u.getUUID().equals(s.target))target=name;
            if(chosen&&s.show&&s.draft.isEmpty()&&!task.isEmpty()){
                var path=FieldOrder.route(task.getBoolean("Patrol"),FieldOrder.points(task));
                if(seen.add(path))paths.add(path);
                if(task.contains("Slot"))slots.add(task.getLong("Slot"));
            }
        }
        tag.putString("Label",target);tag.put("Units",rows);tag.put("Paths",paths);tag.putLongArray("Slots",slots);
        PacketDistributor.sendToPlayer(p,new FlagPacket.View(open,tag));
        if(!msg.isEmpty())say(p,msg);
    }
    public static void handle(ServerPlayer p,FlagPacket m){
        int op=m.op();
        boolean menu=op==1&&p.containerMenu instanceof KingdomCoreMenu k&&k.corePos().equals(m.core())&&k.stillValid(p);
        var prev=sessions.get(p);
        boolean nearby=prev!=null&&m.core().equals(prev.pos)&&m.core().closerToCenterThan(p.position(),8);
        if(!menu&&!held(p)&&!(nearby&&op>=4))return;
        if(op==1&&!menu)return;
        var core=resolve(p,menu?m.core():null);if(core==null)return;
        var s=sessions.get(p);var groups=new ArrayList<>(core.legion.squads.keySet());
        if(op>=4&&!s.pos.equals(m.core()))return;
        String msg="";
        switch(op){
            case 1 -> s.select(groups.contains(m.id())?m.id():NONE);
            case 2 -> {
                if(groups.isEmpty()){say(p,"请先在核心编组");return;}
                s.select(groups.get((groups.indexOf(s.target)+1)%groups.size()));
                msg="选中 "+core.legion.squads.get(s.target);
            }
            case 3 -> {s.patrol=!s.patrol;s.draft.clear();s.show=true;msg=s.patrol?"巡逻 · 右键加点，潜行右键完成":"驻守 · 潜行右键两端列阵";}
            case 4 -> {
                if(!groups.contains(m.id())&&troops(p,core).stream().noneMatch(u->u.getUUID().equals(m.id())))return;
                s.select(m.id());msg="已选择指挥对象";
            }
            case 5 -> {
                String key=m.name().strip();
                if(key.isEmpty()||key.length()>12||key.chars().anyMatch(Character::isISOControl))msg="请填写命令名称";
                else if(s.last.isEmpty())msg="请先用令旗下达一次命令";
                else if(core.orders.contains(key))msg="名称重复";
                else if(core.orders.size()>=32)msg="命令库已满（32 条）";
                else {core.orders.put(key,s.last.copy());core.setChanged();msg="已保存 "+key;}
            }
            case 6 -> {
                if(!core.orders.contains(m.name(),10))return;
                msg=issue(p,core,s,core.orders.getCompound(m.name()));
            }
            case 7 -> {core.orders.remove(m.name());core.setChanged();msg="已删除命令";}
            case 8 -> {s.draft.clear();s.show=true;msg="已取消绘制";}
            case 9 -> msg=issue(p,core,s,new CompoundTag());
            case 10 -> {s.show=true;}
            default -> {return;}
        }
        sync(p,core,op!=2&&op!=3&&op!=10,msg);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        if(player instanceof ServerPlayer p){
            var c=resolve(p,null);
            if(c!=null){
                var s=sessions.get(p);
                if(p.isShiftKeyDown()&&s.patrol&&!s.draft.isEmpty())finish(p,c,s);
                else {s.show=true;sync(p,c,true,"");}
            }
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }
    @SubscribeEvent public static void entity(PlayerInteractEvent.EntityInteract e){
        if(!(e.getItemStack().getItem() instanceof CommandFlag)||!(e.getTarget() instanceof FactionUnit u))return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        if(u.engineer()||!p.getUUID().equals(u.lord())||u.getHome()==null){say(p,"只能选择本领地战斗兵");return;}
        var core=resolve(p,u.getHome());
        if(core!=null&&Outfits.belongs(u,core)){sessions.get(p).select(u.getUUID());sync(p,core,false,"临时选中 "+u.getUUID().toString().substring(0,4));}
    }
    @SubscribeEvent public static void block(PlayerInteractEvent.RightClickBlock e){
        if(!(e.getItemStack().getItem() instanceof CommandFlag))return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        point(p,e.getPos().above(),p.isShiftKeyDown());
    }
    static void point(ServerPlayer p,BlockPos pos,boolean shift){
        var core=resolve(p,null);if(core==null)return;
        var s=sessions.get(p);
        if(s.target.equals(NONE)){sync(p,core,true,"请先选择小队或士兵");return;}
        if(s.patrol&&shift){finish(p,core,s);return;}
        if(!safe(p.serverLevel(),pos)){say(p,"请选择能站立的地面");return;}
        if(!s.patrol&&!shift){
            s.draft.clear();sync(p,core,false,issue(p,core,s,FieldOrder.route(false,List.of(pos))));return;
        }
        if(s.draft.size()>=128){say(p,"最多 128 个路径点");return;}
        if(!s.draft.isEmpty()&&pos.equals(s.draft.getLast())){say(p,"请选不同的位置");return;}
        s.draft.add(pos);
        if(!s.patrol&&s.draft.size()==2){finish(p,core,s);return;}
        sync(p,core,false,s.patrol?"巡逻点 "+s.draft.size()+" · 潜行右键完成":"起点已定 · 潜行右键选择终点");
    }
    private static void finish(ServerPlayer p,KingdomCoreBlockEntity c,Session s){
        if(s.draft.size()<2){say(p,"至少需要两个路径点");return;}
        String msg=issue(p,c,s,FieldOrder.route(s.patrol,s.draft));
        if(!s.patrol&&!s.draft.isEmpty())s.draft.removeLast();
        sync(p,c,false,msg);
    }
    private static boolean safe(ServerLevel l,BlockPos pos){
        return GarrisonOrder.solid(l,pos)&&l.noCollision(new net.minecraft.world.phys.AABB(
            pos.getX()+.18,pos.getY(),pos.getZ()+.18,pos.getX()+.82,pos.getY()+1.85,pos.getZ()+.82));
    }
    private static BlockPos slot(ServerLevel l,BlockPos center,int radius,Set<BlockPos> used){
        for(int r=0;r<=radius;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            for(int y:new int[]{0,1,-1,2,-2}){
                var b=center.offset(x,y,z);
                if(!used.contains(b)&&safe(l,b)){used.add(b);return b;}
            }
        }
        return null;
    }
    private static String issue(ServerPlayer p,KingdomCoreBlockEntity core,Session s,CompoundTag task){
        var units=new ArrayList<>(troops(p,core).stream().filter(u->selected(s,core,u)).toList());
        if(units.isEmpty())return "未找到已加载的队员";
        var pts=FieldOrder.points(task);
        boolean patrol=task.getBoolean("Patrol");
        for(var pt:pts)if(!safe(p.serverLevel(),pt))return "路线未加载或站位受阻";
        var used=new HashSet<BlockPos>();var posts=new ArrayList<BlockPos>();
        if(!patrol&&!pts.isEmpty()){
            var a=pts.getFirst();var b=pts.getLast();
            if(pts.size()==2)units.sort(Comparator.comparingDouble(u->u.getX()*(b.getX()-a.getX())+u.getZ()*(b.getZ()-a.getZ())));
            if(pts.size()==2&&Math.max(Math.abs(b.getX()-a.getX()),Math.abs(b.getZ()-a.getZ()))+1<units.size())return "阵线太短，请拉长间距";
            for(int i=0;i<units.size();i++){
                double f=units.size()==1?.5:i/(double)(units.size()-1);
                var center=a.offset((int)Math.round((b.getX()-a.getX())*f),(int)Math.round((b.getY()-a.getY())*f),(int)Math.round((b.getZ()-a.getZ())*f));
                var post=slot(p.serverLevel(),center,pts.size()==2?0:Math.max(4,(int)Math.sqrt(units.size())+2),used);
                if(post==null)return "站位受阻，请换一处地面";
                posts.add(post);
            }
        }
        for(int i=0;i<units.size();i++)units.get(i).field.set(task,posts.isEmpty()?null:posts.get(i));
        s.draft.clear();s.show=false;
        if(!task.isEmpty())s.last=task.copy();
        return (task.isEmpty()?"已撤令":FieldOrder.label(task))+" · 已下达 "+units.size()+" 人";
    }
}