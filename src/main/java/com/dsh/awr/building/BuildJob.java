package com.dsh.awr.building;
import com.dsh.awr.worksite.*;
import com.dsh.awr.warehouse.*;
import com.dsh.awr.core.*;
import com.dsh.awr.entity.AwrWorkerEntity;
import com.dsh.awr.territory.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.*;
import net.minecraft.server.level.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

public final class BuildJob {
    public final BlockEntity host;
    public final Map<Item,Integer> stock=new HashMap<>(), need=new HashMap<>();
    public UUID owner;
    public Blueprint plan;
    private int index=-1,rotation;
    private boolean waterPaid, legacyPlot;
    private int placed;
    // A tick contributes one unit per worker. Never bank work while idle.
    public static final int EFFORT=16;
    private int effort;
    private BlockPos excavated;
    private boolean reusedSoil;
    public int limit(){return com.dsh.awr.AwrConfig.WORKSITE_MAX_WORKERS.get();}
    public boolean digging(){return excavated!=null;}
    private record Step(BlockPos pos,BlockState state,Item item){}
    private final Deque<Step> queue=new ArrayDeque<>();
    public int fill;
    public BlockPos obstacle;
    public int status;
    public boolean active(){return index>=0;}
    public BuildJob(BlockEntity host){this.host=host;}
    public static BuildJob at(BlockEntity b){
        if(b instanceof AwrWorksiteBlockEntity w)return w.build;
        if(b instanceof WarehouseControlBlockEntity c)return c.build;
        return null;
    }
    public static void start(Level l,BlockPos p,net.minecraft.world.entity.LivingEntity placer){
        if(!(placer instanceof ServerPlayer player))return;
        var j=at(l.getBlockEntity(p));if(j==null)return;
        int i=Blueprint.index(j.host.getBlockState().getBlock());if(i<0)return;
        j.owner=player.getUUID();j.index=i;
        var dir=j.host.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        j.rotation=Blueprint.rotation(i==11?dir.getOpposite():dir).ordinal();
        j.scan(); j.bounds();j.host.setChanged();
    }
    public int type(){return index;}
    public boolean editable(){return active()&&index<8&&placed==0&&excavated==null&&!waterPaid;}
    public boolean choose(int next,ServerPlayer player){
        if(!editable()||!allowed(player)||next<0||next>7)return false;
        if(next==index)return true;
        index=next;plan=null;effort=0;
        scan();bounds();
        // Keep shared materials, refund only the excess to the owner.
        for(var item:new ArrayList<>(stock.keySet())){
            int held=stock.get(item),keep=Math.min(held,need.getOrDefault(item,0));
            if(keep>0)stock.put(item,keep);else stock.remove(item);
            for(int left=held-keep;left>0;left-=item.getDefaultMaxStackSize()){
                var stack=new ItemStack(item,Math.min(left,item.getDefaultMaxStackSize()));
                if(player.getUUID().equals(owner))player.getInventory().placeItemBackInInventory(stack);
                else Block.popResource(player.serverLevel(),host.getBlockPos().above(),stack);
            }
        }
        host.setChanged();update();return true;
    }
    private void syncPreview(){
        if(host instanceof AwrWorksiteBlockEntity)
            host.getLevel().sendBlockUpdated(host.getBlockPos(),host.getBlockState(),host.getBlockState(),3);
    }
    void bounds(){
        var a=host.getBlockPos().offset(plan.min);var b=host.getBlockPos().offset(plan.max);
        if(host instanceof AwrWorksiteBlockEntity w){
            w.setBounds(legacyPlot&&index==10?a.below(3):a,b);
            if(index<8)w.selectPlan(index+1);
            syncPreview();
        }else if(host instanceof WarehouseControlBlockEntity c)c.setBounds(a,b);
    }
    public void save(CompoundTag t){
        if(!active())return;
        var n=new CompoundTag();n.putUUID("Owner",owner);n.putInt("Plan",index);n.putInt("Rotation",rotation);
        n.putBoolean("DensePlot",!legacyPlot);
        n.putBoolean("Water",waterPaid);n.putInt("Done",placed);
        if(excavated!=null){n.putLong("Excavated",excavated.asLong());n.putBoolean("ReusedSoil",reusedSoil);}
        var s=new CompoundTag();stock.forEach((k,v)->s.putInt(BuiltInRegistries.ITEM.getKey(k).toString(),v));
        n.put("Stock",s);t.put("Construction",n);
    }
    public void load(CompoundTag t){
        index=-1;plan=null;stock.clear();need.clear();queue.clear();
        if(!t.contains("Construction"))return;
        var n=t.getCompound("Construction");
        if(!n.hasUUID("Owner"))return;
        effort=0;excavated=n.contains("Excavated")?BlockPos.of(n.getLong("Excavated")):null;
        reusedSoil=n.getBoolean("ReusedSoil");
        owner=n.getUUID("Owner");rotation=n.getInt("Rotation")&3;
        int i=n.getInt("Plan");
        if(i<0||i>17||Blueprint.index(host.getBlockState().getBlock())!=(i<8?0:i==14?15:i==12?17:i))return;
        index=i;placed=n.getInt("Done");waterPaid=n.getBoolean("Water");
        legacyPlot=(i<8||i==10) && !n.getBoolean("DensePlot") && (placed>0||waterPaid||excavated!=null);
        var s=n.getCompound("Stock");
        for(String k:s.getAllKeys()){
            var key=net.minecraft.resources.ResourceLocation.tryParse(k);
            if(key!=null&&s.getInt(k)>0)stock.put(BuiltInRegistries.ITEM.get(key),s.getInt(k));
        }
    }
    public boolean allowed(ServerPlayer p){return p.getUUID().equals(owner)||p.hasPermissions(2);}
    public void open(ServerPlayer p){
        if(!allowed(p)){p.displayClientMessage(Component.literal("仅建造者可操作"),true);return;}
        scan();
        p.openMenu(new SimpleMenuProvider((id,inv,pl)->new BuildMenu(id,inv,this),Component.literal(plan.title())),buf->buf.writeBlockPos(host.getBlockPos()));
    }
    public void drop(){
        if(host.getLevel() instanceof ServerLevel l){
            stock.forEach((k,v)->{
                for(int n=v;n>0;n-=k.getDefaultMaxStackSize()) Block.popResource(l,host.getBlockPos(),new ItemStack(k,Math.min(n,k.getDefaultMaxStackSize())));
            });
            stock.clear();host.setChanged();
        }
    }
    public static boolean soil(BlockState s){return s.is(Blocks.DIRT)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT_PATH)||s.is(Blocks.FARMLAND);}
    static boolean ground(BlockState s){return soil(s)||s.is(Blocks.STONE)||s.is(Blocks.SAND)||s.is(Blocks.GRAVEL)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.CLAY);}
    public static boolean matches(BlockState old,BlockState target){
        return (old.is(target.getBlock())||old.getBlock() instanceof WeatheringCopper && WeatheringCopper.getFirst(old.getBlock())==target.getBlock()||target.is(Blocks.DIRT)&&old.is(Blocks.GRASS_BLOCK))&&(!target.is(Blocks.WATER)||old.getFluidState().isSource());
    }
    public static boolean clear(BlockState old,int y){
        return !old.hasBlockEntity() && ((old.canBeReplaced()&&old.getFluidState().isEmpty())||old.is(Blocks.WATER)||y<0&&ground(old));
    }
    private boolean permission(ServerLevel l,BlockPos p){
        var claim=TerritoryManager.get(l).claimContaining(p);
        var player=l.getServer().getPlayerList().getPlayer(owner);
        return l.hasChunkAt(p)&&!l.isOutsideBuildHeight(p)&&l.getWorldBorder().isWithinBounds(p)
           &&(claim.isEmpty()||owner.equals(claim.get().owner()))&&(player==null||l.mayInteract(player,p));
    }
    private void block(BlockPos p){if(obstacle==null)obstacle=p;}
    private void add(BlockPos pos,BlockState target,Item cost){
        if(cost!=Items.AIR)need.merge(cost,1,Integer::sum);
        queue.add(new Step(pos,target,cost));
    }
    public void scan(){
        ServerLevel l=(ServerLevel)host.getLevel();
        if(plan==null)plan=Blueprint.get(l,index,Rotation.values()[rotation],legacyPlot);
        queue.clear();need.clear();obstacle=null;fill=0;
        var base=host.getBlockPos();
        var center=base.offset(plan.center);
        var footprint=new HashMap<BlockPos,BlockState>();
        for(var c:plan.cells)footprint.put(base.offset(c.offset()),c.state());
        // Support each column from the first firm surface below the floor.
        for(int x=-plan.radius;x<=plan.radius;x++)for(int z=-plan.radius;z<=plan.radius;z++){
            var floor=center.offset(x,-1,z);
            if((index==16||index==17)&&!footprint.containsKey(floor))continue;
            if(!permission(l,floor)){block(floor);continue;}
            var p=floor;
            // Also support a one-layer ledge and the bottom of a deep pool.
            while(footprint.containsKey(p.below()))p=p.below();
            if(!l.getBlockState(p).canBeReplaced()||footprint.containsKey(p))p=p.below();
            while(p.getY()>=l.getMinBuildHeight()){
                var old=l.getBlockState(p);
                var target=footprint.get(p);
                if(!old.canBeReplaced()&&!old.is(Blocks.WATER)) {
                    if(!old.isFaceSturdy(l,p,Direction.UP)&&!soil(old)&&target==null)block(p);
                    break;
                }
                if(!old.getFluidState().isEmpty()&&!old.is(Blocks.WATER)){block(p);break;}
                if(target==null){add(p,Blocks.DIRT.defaultBlockState(),Items.DIRT);fill++;}
                p=p.below();
            }
            if(p.getY()<l.getMinBuildHeight())block(floor);
        }
        boolean water=waterPaid;
        for(var c:plan.cells){
            if(c.offset().equals(BlockPos.ZERO))continue;
            var p=base.offset(c.offset());var target=c.state();
            if(!permission(l,p)){block(p);continue;}
            var old=l.getBlockState(p);
            if(target.is(Blocks.DIRT_PATH)){
                var above=footprint.getOrDefault(p.above(),l.getBlockState(p.above()));
                if(above.isSolid()&&!(above.getBlock() instanceof FenceGateBlock))target=Blocks.DIRT.defaultBlockState();
            }
            if(matches(old,target))continue;
            if(!clear(old,c.offset().getY()))block(p);
            Item cost=target.getBlock().asItem();
            // The grove grows its own foliage. Keep placement and support checks in the queue.
            if(index==15&&(target.is(Blocks.VINE)||target.is(net.minecraft.tags.BlockTags.LEAVES))){
                cost=Items.AIR;
            }else if(soil(target)){
                cost=soil(old)||(reusedSoil&&p.equals(excavated))?Items.AIR:Items.DIRT;
                if(cost==Items.DIRT&&old.canBeReplaced())fill++;
            }else if(target.is(Blocks.WATER)){
                cost=water?Items.AIR:Items.WATER_BUCKET;water=true;
            }else if(cost==Items.AIR)block(p);
            add(p,target,cost);
        }
        var sorted=new ArrayList<>(queue);
        // Finish all banks before releasing water. Suspend ropes from the top.
        sorted.sort(Comparator.comparingInt(s->s.state.is(Blocks.WATER)?4000+s.pos.getY():s.state.is(Blocks.FARMLAND)?5000:
            s.state.is(Blocks.VINE)?2800-s.pos.getY():s.state.is(Blocks.TORCH)?3000:s.state.getBlock()==Blocks.AIR?2000:
            BuiltInRegistries.BLOCK.getKey(s.state.getBlock()).getPath().equals("rope")?2000-s.pos.getY():s.pos.getY()));
        if(excavated!=null){
            // A reopening or reload must finish the open hole before starting a new one.
            var pending=sorted.stream().filter(s->s.pos.equals(excavated)).findFirst().orElse(null);
            if(pending!=null){sorted.remove(pending);sorted.add(0,pending);}
            else {excavated=null;reusedSoil=false;}
        }
        queue.clear();queue.addAll(sorted);
        update();
    }
    public int missing(Item i){return Math.max(0,need.getOrDefault(i,0)-stock.getOrDefault(i,0));}
    List<AwrWorkerEntity> workers(){
        return host.getLevel().getEntitiesOfClass(AwrWorkerEntity.class,new AABB(host.getBlockPos()).inflate(8),
            w->w.isAlive()&&w.canWork(host)&&host.getBlockPos().equals(w.assignedSite())&&w.ownerId().filter(owner::equals).isPresent());
    }
    public void update(){
        status=obstacle!=null?1:need.keySet().stream().anyMatch(i->missing(i)>0)?2:workers().isEmpty()?3:4;
    }
    public int progress(){return placed;}
    public int left(){return queue.size();}
    public int summon(ServerPlayer p,boolean hire){
        if(!p.getUUID().equals(owner))return 0;
        if(workers().size()>=limit())return 4;
        var l=p.serverLevel();var base=host.getBlockPos();
        var claim=TerritoryManager.get(l).claimContaining(base).orElse(null);
        if(claim==null||!claim.owner().equals(owner)||!l.hasChunkAt(claim.corePos())||!(l.getBlockEntity(claim.corePos()) instanceof KingdomCoreBlockEntity core)){
            p.displayClientMessage(Component.literal("请在自己的领地内建造，并保持王国核心加载"),true);return 1;
        }
        var idle=l.getEntitiesOfClass(AwrWorkerEntity.class,new AABB(base).inflate(300),
             w->w.isAlive()&&w.canWork(host)&&w.assignedSite()==null&&w.isBoundTo(claim.corePos())&&w.ownerId().filter(owner::equals).isPresent());
        AwrWorkerEntity w=idle.isEmpty()?null:idle.get(0);
        if(w==null&&hire){
            UUID id=core.hireWorker(p);
            if(id!=null&&l.getEntity(id) instanceof AwrWorkerEntity a)w=a;
        }
        if(w!=null){w.assignTo(base);update();return 0;}
        else if(!hire)p.displayClientMessage(Component.literal("没有空闲工人，可用招募按钮雇用一人"),true);
        return hire?3:2;
    }

    public void releaseOne(ServerPlayer p){
        if(!p.getUUID().equals(owner))return;
        var crew=workers();
        if(!crew.isEmpty())crew.get(crew.size()-1).assignTo(null);
        update();
    }

    public void tick(){
        var l=(ServerLevel)host.getLevel();

        if(plan==null)scan();
        if(status==1&&l.getGameTime()%80==0&&l.getServer().getPlayerList().getPlayer(owner)!=null)scan();
        if(obstacle!=null||status==2)return;
        var crew=workers();
        int count=Math.min(limit(),crew.size());
        if(count==0){status=3;effort=0;return;}
        status=4;
        effort+=count;
        if(effort<EFFORT)return;
        effort-=EFFORT;
        for(var w:crew)w.swing(InteractionHand.MAIN_HAND,true);
        act(l,crew);
    }

    private void act(ServerLevel l,List<AwrWorkerEntity> crew){
        var step=queue.peek();
        if(step==null){
            scan();
            if(!queue.isEmpty()||obstacle!=null)return;
            for(var cell:plan.cells) if(Connections.joinable(cell.state()))
                Connections.fix(l,host.getBlockPos().offset(cell.offset()));
            bounds();drop();index=-1;host.setChanged();
            if(host instanceof AwrWorksiteBlockEntity stable&&(stable.kind()==AwrWorksiteBlockEntity.Kind.STABLE||stable.kind()==AwrWorksiteBlockEntity.Kind.DRUID_HUT))
                crew.forEach(w->w.assignTo(null));
            if(host instanceof WarehouseControlBlockEntity c){c.refreshMembers();crew.forEach(w->w.assignTo(null));}
            l.sendBlockUpdated(host.getBlockPos(),host.getBlockState(),host.getBlockState(),3);
            return;
        }
        var p=step.pos;
        if(!permission(l,p)){block(p);update();return;}
        var old=l.getBlockState(p);
        if(matches(old,step.state)){scan();return;}
        if(!clear(old,p.getY()-host.getBlockPos().getY())||!step.state.canSurvive(l,p)){
            block(p);update();return;
        }
        if(step.item!=Items.AIR&&stock.getOrDefault(step.item,0)<1){scan();return;}
        if(step.item==Items.AIR&&soil(step.state)&&!soil(old)&&!(reusedSoil&&p.equals(excavated))){scan();return;}
        if(!old.isAir()&&!old.is(Blocks.WATER)){
            if(!WorkEffects.remove(l,p)){block(p);update();return;}
            excavated=p;if(placed==0)syncPreview();reusedSoil=soil(old)&&soil(step.state)&&step.item==Items.AIR;
            host.setChanged();
            return;
        }
        var state=Block.updateFromNeighbourShapes(step.state,l,p);
        if(!WorkEffects.put(l,p,state)){block(p);update();return;}
        excavated=null;reusedSoil=false;
        if(step.item!=Items.AIR){
            stock.merge(step.item,-1,Integer::sum);need.merge(step.item,-1,Integer::sum);
            if(step.item==Items.WATER_BUCKET){
                waterPaid=true;Block.popResource(l,host.getBlockPos().above(),new ItemStack(Items.BUCKET));
            }
        }
        queue.remove();placed++;if(placed==1)syncPreview();host.setChanged();
    }
}
