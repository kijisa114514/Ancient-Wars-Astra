package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import com.dsh.awr.worksite.*;
import com.dsh.awr.territory.*;
import com.dsh.awr.item.GarrisonOrder;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.*;
import net.minecraft.world.InteractionHand;
import java.util.*;

public final class Airfield {
    private final AwrWorksiteBlockEntity site;
    private final UUID[] craft=new UUID[3],crew=new UUID[3];
    private final int[] remaining=new int[3];
    private final BlockPos[] goal=new BlockPos[3];
    private final int[] work=new int[3],missing=new int[3];
    private static final Item[] supplies={Items.GUNPOWDER,Items.COAL,Items.ARROW};
    private static final int[] cost={4,4,24};
    private static final TicketType<BlockPos> DUTY=TicketType.create("awr_airfield",BlockPos::compareTo,80);
    private UUID owner;
    private int active=-1,phase,wait;
    private String status="待命";
    public Airfield(AwrWorksiteBlockEntity s){site=s;}
    private ServerLevel level(){return (ServerLevel)site.getLevel();}
    private BlockPos pos(){return site.getBlockPos();}
    private Direction front(){return site.getBlockState().getValue(AwrWorksiteBlock.FACING);}
    public BlockPos at(int x,int z){return pos().relative(front().getClockWise(),x).relative(front(),-z);}
    public BlockPos bay(int i){return at(-7,(i-1)*16);}
    public BlockPos strip(){return at(12,0);}
    private BlockPos post(int i){return at(2,(i-1)*3);}
    private void change(){site.setChanged();}
    private void ticket(BlockPos p){level().getChunkSource().addRegionTicket(DUTY,new ChunkPos(p),3,pos());}
    private Kestrel plane(int i){return craft[i]!=null&&level().getEntity(craft[i]) instanceof Kestrel e&&e.isAlive()?e:null;}
    private FactionUnit pilot(int i){return crew[i]!=null&&level().getEntity(crew[i]) instanceof FactionUnit f&&f.isAlive()?f:null;}
    boolean hasCraft(UUID id){return java.util.Arrays.asList(craft).contains(id);}
    private int slot(UUID id){for(int i=0;i<3;i++)if(id.equals(crew[i]))return i;return -1;}
    public static boolean onDuty(FactionUnit f){
        var t=f.getPersistentData();
        if(!t.contains("AirPost"))return false;
        if(f.getVehicle() instanceof Kestrel)return true;
        var p=BlockPos.of(t.getLong("AirPost"));
        if(!(f.level() instanceof ServerLevel l)||!l.hasChunkAt(p))return false;
        if(!(l.getBlockEntity(p) instanceof AwrWorksiteBlockEntity site)||site.airfield.slot(f.getUUID())<0){
            t.remove("AirPost");return false;
        }
        var a=site.airfield;int i=a.slot(f.getUUID());
        if(f.isPassenger())return true;
        if(f.getTarget()!=null)f.setTarget(null);
        var dest=Vec3.atBottomCenterOf(a.active==i&&a.phase==1?a.strip():a.post(i));
        if(f.distanceToSqr(dest)<1.6)f.getNavigation().stop();
        else if(f.tickCount%10==0||f.getNavigation().isDone()&&f.tickCount%4==0)
            f.getNavigation().moveTo(dest.x,dest.y,dest.z,1.12);
        return true;
    }
    private int stock(int k){
        int total=0;
        for(int n=k;n<6;n+=3)if(site.getItem(n).is(supplies[k]))total+=site.getItem(n).getCount();
        return total;
    }
    private void adjust(int k,int delta){
        int count=stock(k)+delta;
        for(int n=k;n<6;n+=3){
            site.setItem(n,count>0?new ItemStack(supplies[k],Math.min(64,count)):ItemStack.EMPTY);
            count-=64;
        }
    }
    private boolean stocked(){for(int k=0;k<3;k++)if(stock(k)<cost[k])return false;return true;}
    private boolean take(ServerPlayer p,Item item,int count){
        if(!p.isCreative()&&p.getInventory().countItem(item)<count)return false;
        if(!p.isCreative())p.getInventory().clearOrCountMatchingItems(s->s.is(item),count,p.inventoryMenu.getCraftSlots());
        return true;
    }
    private void release(int i){
        var f=pilot(i);
        if(f!=null){f.getPersistentData().remove("AirPost");f.getNavigation().stop();}
        crew[i]=null;goal[i]=null;remaining[i]=0;
    }
    public void close(){
        if(!(site.getLevel() instanceof ServerLevel))return;
        for(int i=0;i<3;i++){
            var e=plane(i);
            if(e!=null){e.station=null;if(!e.flying())e.arm(false);}
            release(i);
        }
    }
    public boolean canReceive(ServerPlayer p,AwrWorksiteBlockEntity origin){
        if(site.build.active()||site.kind()!=AwrWorksiteBlockEntity.Kind.AIRFIELD||site.getLevel()!=p.serverLevel()
            ||origin.getLevel()!=site.getLevel()||origin.kind()!=AwrWorksiteBlockEntity.Kind.FOUNDRY||origin.build.active()
            ||p.isSpectator()||owner!=null&&!owner.equals(p.getUUID()))return false;
        var tm=TerritoryManager.get(level());
        var claim=tm.claimContaining(origin.getBlockPos()).orElse(null);
        return claim!=null&&claim.owner().equals(p.getUUID())&&claim.contains(pos())
            &&tm.claimContaining(pos()).filter(c->c.corePos().equals(claim.corePos())).isPresent();
    }
    public int freeBays(){
        int mask=0;
        for(int i=0;i<3;i++)if(craft[i]==null&&active!=i)mask|=1<<i;
        return mask;
    }
    public boolean acceptDelivery(ServerPlayer p,AwrWorksiteBlockEntity origin,Kestrel e,int i){
        if(!e.atFoundry(origin.getBlockPos())||!e.owned(p.getUUID())||i<0||i>=3||!canReceive(p,origin)||(freeBays()&(1<<i))==0)return false;
        var l=level();var b=bay(i);
        if(!l.getWorldBorder().isWithinBounds(b)||!l.mayInteract(p,b)||!l.hasChunksAt(b.offset(-7,-1,-7),b.offset(7,5,7))
            ||!l.getBlockState(b.below()).isFaceSturdy(l,b.below(),Direction.UP)
            ||!l.getEntitiesOfClass(Kestrel.class,new AABB(b).inflate(6)).isEmpty())return false;
        float yaw=front().getClockWise().toYRot();
        if(e.blocked(l,b,yaw))return false;
        e.register(p.getUUID(),pos());e.park(b,yaw);
        owner=p.getUUID();craft[i]=e.getUUID();work[i]=missing[i]=0;change();
        e.playSound(net.minecraft.sounds.SoundEvents.ANVIL_LAND,.65f,1.1f);
        return true;
    }
    public boolean allowed(ServerPlayer p){
        return !p.isSpectator()&&p.level()==site.getLevel()&&!site.build.active()&&site.kind()==AwrWorksiteBlockEntity.Kind.AIRFIELD
            &&p.distanceToSqr(Vec3.atCenterOf(pos()))<=64&&TerritoryManager.get(level()).claimContaining(pos()).filter(t->t.owner().equals(p.getUUID())).isPresent()
            &&(owner==null||p.getUUID().equals(owner));
    }
    public String action(ServerPlayer p,int op,int i){
        if(!allowed(p)||i<0||i>=3)return "请在自己的机场操作";
        if(op==0)return "";
        owner=p.getUUID();change();
        var l=level();var claim=TerritoryManager.get(l).claimContaining(pos()).orElseThrow();
        var order=p.getMainHandItem().is(AwrMod.AIR_ORDER.get())?GarrisonOrder.data(p.getMainHandItem()):new CompoundTag();
        if(op==1){
            for(int k=0;k<3;k++)if(stock(k)+cost[k]>128||!p.isCreative()&&p.getInventory().countItem(supplies[k])<cost[k])return "库存已满或背包缺少一份物资";
            for(int k=0;k<3;k++){take(p,supplies[k],cost[k]);adjust(k,cost[k]);}
            return "已存入一架次物资";
        }
        if(op==2){
            for(int k=0;k<6;k++)p.getInventory().placeItemBackInInventory(site.removeItem(k,64));
            return "已取回未使用物资";
        }
        if(op==3||op==4){
            for(var w:l.getEntitiesOfClass(AwrWorkerEntity.class,new AABB(pos()).inflate(180),w->w.isAlive()&&w.isBoundTo(claim.corePos())&&w.ownerId().filter(owner::equals).isPresent())){
                if(op==4&&pos().equals(w.assignedSite())){w.assignTo(null);return "已撤回地勤";}
                if(op==3&&w.assignedSite()==null&&w.canWork(site)&&site.workerCount(l)<site.build.limit()){w.assignTo(pos());return "地勤已到岗";}
            }
            return "请检查空闲工人、手持镐和岗位上限";
        }
        if(i==active){
            if(op==7&&remaining[i]>1){remaining[i]=1;return "已取消后续架次，当前飞机继续任务";}
            return "任务执行中";
        }
        if(op==5){
            if(craft[i]!=null)return "机位已占用";
            var nearby=l.getEntitiesOfClass(Kestrel.class,new AABB(pos()).inflate(28,6,28),a->a.owned(owner)&&a.station==null&&!a.flying()&&!a.loaded());
            var e=nearby.stream().min(Comparator.comparingDouble(a->a.distanceToSqr(Vec3.atCenterOf(pos())))).orElse(null);
            boolean fresh=e==null;
            if(fresh)e=AwrMod.KESTREL.get().create(l);
            var incoming=e;
            if(e==null||e.blocked(l,bay(i),front().getClockWise().toYRot())||!l.getEntitiesOfClass(Kestrel.class,new AABB(bay(i)).inflate(6),a->a!=incoming).isEmpty())return "机库受阻";
            if(fresh&&!take(p,AwrMod.KESTREL_ITEM.get(),1))return "请携带双翼机或将空机放在附近";
            e.park(bay(i),front().getClockWise().toYRot());e.register(owner,pos());e.spent=false;
            if(fresh&&!l.addFreshEntity(e)){if(!p.isCreative())p.getInventory().placeItemBackInInventory(new ItemStack(AwrMod.KESTREL_ITEM.get()));return "入库失败";}
            craft[i]=e.getUUID();work[i]=0;return "已入库";
        }
        if(op==6){
            if(crew[i]!=null){release(i);return "驾驶员已离岗";}
            var f=l.getEntitiesOfClass(FactionUnit.class,new AABB(pos()).inflate(40),u->owner.equals(u.lord())&&claim.corePos().equals(u.getHome())
                &&u.isAlive()&&!u.isPassenger()&&!(u instanceof com.dsh.awr.guard.Guard)&&!u.getRole().equals("druid")&&!Cavalry.bound(u)&&u.trip==null
                &&!u.getPersistentData().contains("AirPost")&&u.getTarget()==null&&(!order.hasUUID("Pilot")||u.getUUID().equals(order.getUUID("Pilot"))))
                .stream().min(Comparator.comparingDouble(u->u.distanceToSqr(Vec3.atCenterOf(pos())))).orElse(null);
            if(f==null)return "40 格内没有符合条件的本领地空闲战斗兵";
            crew[i]=f.getUUID();f.getPersistentData().putLong("AirPost",pos().asLong());f.getNavigation().stop();
            return "驾驶员前往待命区";
        }
        if(op==7){
            if(goal[i]!=null){goal[i]=null;remaining[i]=0;return "已取消排队";}
            if(craft[i]==null||crew[i]==null)return "先入库并指派驾驶员";
            if(!order.contains("Target")||!order.hasUUID("Issuer")||!owner.equals(order.getUUID("Issuer"))||!order.getString("World").equals(l.dimension().location().toString()))return "请手持已标记目标的空袭令";
            var g=BlockPos.of(order.getLong("Target"));
            if(!valid(p,g))return "目标超出范围、受保护或太靠近机场";
            remaining[i]=1;goal[i]=g;return "任务排队，整备完毕后起飞";
        }
        if(op==8&&plane(i)!=null){
            var e=plane(i);
            if(!l.getEntitiesOfClass(Kestrel.class,new AABB(at(12,22)).inflate(7)).isEmpty()||e.blocked(l,at(12,22),front().toYRot()))return "出库位置受阻";
            if(active>=0)return "跑道使用中";
            e.park(at(12,22),front().toYRot());e.arm(false);e.station=null;craft[i]=null;goal[i]=null;remaining[i]=0;work[i]=0;return "已移出机库，重新入库须整备";
        }
        return "";
    }
    private boolean valid(ServerPlayer p,BlockPos g){
        var l=level();return l.isInWorldBounds(g)&&l.getWorldBorder().isWithinBounds(g)&&l.mayInteract(p,g.below())
            &&g.closerToCenterThan(Vec3.atBottomCenterOf(strip()),384)&&Math.abs(g.getY()-strip().getY())<=12
            &&!g.closerToCenterThan(Vec3.atBottomCenterOf(strip()),48);
    }
    public record Flight(Airfield field,int bay,boolean ready,double distance){
        public void assign(BlockPos target,int count){
            field.goal[bay]=target;field.remaining[bay]=count;field.ticket(field.pos());field.change();
        }
    }
    public void available(ServerPlayer p,BlockPos target,List<Flight> out){
        if(!p.getUUID().equals(owner)||p.serverLevel()!=level()||target!=null&&!valid(p,target))return;
        for(int i=0;i<3;i++){
            if(active==i||goal[i]!=null)continue;
            var e=plane(i);var f=pilot(i);
            if(e==null||e.flying()||!e.owned(owner)||f==null||f.isPassenger()||!owner.equals(f.lord()))continue;
            out.add(new Flight(this,i,work[i]>=600&&e.loaded(),target==null?0:strip().distSqr(target)));
        }
    }
    private BlockPos scattered(ServerPlayer p,int i){
        for(int k=0;k<32;k++){
            var point=com.dsh.awr.combat.SupportFire.BOMBING.scatter(strip(),goal[i],level().random);
            if(valid(p,point))return point;
        }
        return null;
    }
    private void service(ServerLevel l){
        int i=3,priority=-1;
        for(int k=0;k<3;k++){
            if(k==active||work[k]>=600||craft[k]==null||plane(k)==null)continue;
            int rank=work[k]>0?3:goal[k]!=null?2:crew[k]!=null?1:0;
            if(rank>priority){priority=rank;i=k;}
        }
        if(i==3||work[i]==0&&!stocked())return;
        var staff=l.getEntitiesOfClass(AwrWorkerEntity.class,new AABB(pos()).inflate(5),w->w.isAlive()&&w.canWork(site)&&pos().equals(w.assignedSite())&&w.ownerId().filter(owner::equals).isPresent());
        if(staff.isEmpty())return;
        if(work[i]==0)for(int k=0;k<3;k++)adjust(k,-cost[k]);
        if(l.getGameTime()%10==0)for(var w:staff)w.swing(InteractionHand.MAIN_HAND,true);
        work[i]=Math.min(600,work[i]+staff.size());change();
        if(work[i]==600){plane(i).arm(true);plane(i).playSound(net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE,1,1);}
    }
    private void finish(int i,String reason){
        var e=plane(i);
        boolean repeat=e!=null&&e.spent&&remaining[i]>1;
        if(e!=null){
            if(e.spent){work[i]=0;e.arm(false);e.spent=false;}
            e.park(bay(i),front().getClockWise().toYRot());
        }
        if(repeat)remaining[i]--;
        else{goal[i]=null;remaining[i]=0;}
        active=-1;phase=wait=0;status=repeat?"已回库，等待再整备":reason;change();
    }
    public void tick(ServerLevel l){
        if(owner==null)return;
        long now=l.getGameTime();
        if(now%20==0){
            if(active<0&&Arrays.stream(goal).anyMatch(Objects::nonNull)&&l.getServer().getPlayerList().getPlayer(owner)!=null)ticket(pos());
            for(int i=0;i<3;i++)if(craft[i]!=null){
                l.getChunkAt(bay(i));
                if(i!=active&&plane(i)==null){if(++missing[i]>10){craft[i]=null;goal[i]=null;remaining[i]=0;work[i]=0;change();}}
                else missing[i]=0;
            }
        }
        service(l);
        if(active<0){
            if(now%10!=0)return;
            for(int i=0;i<3;i++){
                if(goal[i]==null||work[i]!=600||plane(i)==null)continue;
                var f=pilot(i);var e=plane(i);var p=l.getServer().getPlayerList().getPlayer(owner);
                if(f==null||f.isPassenger()||f.distanceToSqr(Vec3.atBottomCenterOf(post(i)))>4){status="等待驾驶员到岗";continue;}
                if(p==null||p.level()!=l||!valid(p,goal[i])){status="等待领主或目标无效";continue;}
                if(e.blocked(l,strip(),front().toYRot())||!l.getEntitiesOfClass(Kestrel.class,new AABB(Vec3.atCenterOf(at(5,-38)),Vec3.atCenterOf(at(19,38))).inflate(1,4,1)).isEmpty()){status="跑道占用";continue;}
                active=i;phase=1;wait=0;status="驾驶员前往跑道";e.park(strip(),front().toYRot());ticket(pos());change();break;
            }
            return;
        }
        if(now%20==0)ticket(pos());
        var e=plane(active);var f=pilot(active);
        if(e==null){if(++wait>2400){craft[active]=null;finish(active,"飞机失联");}return;}
        if(phase==1){
            if(f==null||f.isPassenger()||++wait>500){finish(active,"驾驶员未能到达跑道");return;}
            if(f.distanceToSqr(e)<=6.25){
                var caller=l.getServer().getPlayerList().getPlayer(owner);
                var aim=caller!=null&&caller.level()==l?scattered(caller,active):null;
                if(aim==null){finish(active,"目标失效，任务中止");return;}
                var error=e.launch(l,f,aim);
                if(!error.isEmpty()){finish(active,error);return;}
                phase=2;wait=0;change();
            }
        }else if(phase==2){
            if(e.flying()){status=e.stage();return;}
            phase=3;wait=0;status="驾驶员下机";change();
        }else if(++wait>=20&&!e.isVehicle()){
            if(e.blocked(l,bay(active),front().getClockWise().toYRot())){status="回库位置受阻";return;}
            finish(active,e.spent?"已回库":"航线受阻，已回库");
        }
    }
    public CompoundTag view(){
        var n=new CompoundTag();n.putString("Status",status);n.putInt("Workers",site.workerCount(level()));n.putInt("Active",active);
        for(int i=0;i<3;i++){
            n.putInt("S"+i,stock(i));n.putInt("W"+i,work[i]);n.putBoolean("A"+i,craft[i]!=null);
            n.putString("P"+i,crew[i]==null?"":crew[i].toString().substring(0,5));
            n.putString("G"+i,goal[i]==null?"":goal[i].below().toShortString());
            n.putInt("N"+i,remaining[i]);
        }
        return n;
    }
    public void save(CompoundTag out){
        if(owner==null)return;
        var n=new CompoundTag();n.putUUID("Owner",owner);n.putInt("Active",active);n.putInt("Phase",phase);
        for(int i=0;i<3;i++){
            if(craft[i]!=null)n.putUUID("A"+i,craft[i]);
            if(crew[i]!=null)n.putUUID("P"+i,crew[i]);
            if(goal[i]!=null){n.putLong("G"+i,goal[i].asLong());n.putInt("N"+i,remaining[i]);}
            n.putInt("W"+i,work[i]);
        }
        out.put("Airfield",n);
    }
    public void load(CompoundTag out){
        if(!out.contains("Airfield"))return;
        var n=out.getCompound("Airfield");owner=n.getUUID("Owner");active=n.getInt("Active");phase=n.getInt("Phase");
        for(int i=0;i<3;i++){
            craft[i]=n.hasUUID("A"+i)?n.getUUID("A"+i):null;
            crew[i]=n.hasUUID("P"+i)?n.getUUID("P"+i):null;
            goal[i]=n.contains("G"+i)?BlockPos.of(n.getLong("G"+i)):null;
            remaining[i]=goal[i]==null?0:Math.clamp(n.getInt("N"+i),1,com.dsh.awr.item.Radio.MAX);
            work[i]=n.getInt("W"+i);
        }
    }
}