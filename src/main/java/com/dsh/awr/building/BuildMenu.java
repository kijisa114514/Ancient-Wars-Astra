package com.dsh.awr.building;
import com.dsh.awr.registry.AwrMenus;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.server.level.ServerPlayer;

public final class BuildMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    public final BuildJob job;
    public final ContainerData d=new SimpleContainerData(17+24*5);
    public BuildMenu(int id,Inventory inv,BuildJob j){this(id,inv,j.host.getBlockPos(),j);}
    public BuildMenu(int id,Inventory inv,BlockPos p,BuildJob j){
        super(AwrMenus.BUILD.get(),id);pos=p;job=j;
        for(int y=0;y<3;y++)for(int x=0;x<9;x++)addSlot(new Slot(inv,x+9*y+9,52+x*18,132+y*18));
        for(int x=0;x<9;x++)addSlot(new Slot(inv,x,52+x*18,190));
        sync();addDataSlots(d);
    }
    void put(int at,int n){d.set(at,n&65535);d.set(at+1,n>>>16);}
    public int num(int at){return (d.get(at)&65535)|((d.get(at+1)&65535)<<16);}
    public Item item(int i){return Item.byId(d.get(12+5*i)&65535);}
    public int want(int i){return num(13+5*i);}
    public int stored(int i){return num(15+5*i);}
    private long noticeUntil;
    private void sync(){
        if(job==null)return;
        if(job.host.getLevel().getGameTime()>noticeUntil)d.set(132,0);
        var types=new LinkedHashSet<>(job.need.keySet());
        types.addAll(job.stock.keySet());
        var keys=types.stream().sorted(Comparator.comparingInt(Item::getId)).toList();
        d.set(0,job.status);put(1,job.fill);put(3,job.progress());put(5,job.left());d.set(7,keys.size());
        var b=job.obstacle==null?BlockPos.ZERO:job.obstacle.subtract(pos);
        d.set(8,b.getX());d.set(9,b.getY());d.set(10,b.getZ());
        d.set(135,job.type()+1);d.set(136,job.editable()?1:0);
        d.set(11,job.workers().size());d.set(133,job.limit());d.set(134,job.digging()?1:0);
        for(int i=0;i<Math.min(24,keys.size());i++){
            var k=keys.get(i);d.set(12+5*i,Item.getId(k));
            put(13+5*i,job.need.getOrDefault(k,0));put(15+5*i,job.stock.getOrDefault(k,0));
        }
    }
    @Override public void broadcastChanges(){sync();super.broadcastChanges();}
    @Override public boolean stillValid(Player p){
        return p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64
            &&(job==null||job.active()&&job.host==p.level().getBlockEntity(pos)&&p instanceof ServerPlayer sp&&job.allowed(sp));
    }
    private void deposit(ItemStack stack){
        var k=stack.getItem();
        if(!ItemStack.isSameItemSameComponents(stack,new ItemStack(k)))return;
        int n=Math.min(stack.getCount(),job.missing(k));
        if(n>0){job.stock.merge(k,n,Integer::sum);stack.shrink(n);job.host.setChanged();}
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(job!=null&&stillValid(p)&&i>=0&&i<slots.size()){
            deposit(slots.get(i).getItem());slots.get(i).setChanged();job.update();broadcastChanges();
        }
        return ItemStack.EMPTY;
    }
    @Override public boolean clickMenuButton(Player p,int action){
        if(!(p instanceof ServerPlayer sp)||job==null||!stillValid(p))return false;
        if(action>=40&&action<48){
            if(!job.choose(action-40,sp))return false;
            d.set(132,0);
        }else if(action==0||action>=10&&action<10+d.get(7)){
            for(var s:slots)if(action==0||s.getItem().is(item(action-10)))deposit(s.getItem());
            p.getInventory().setChanged();
        }else if(action==1||action==2){d.set(132,job.summon(sp,action==2));noticeUntil=p.level().getGameTime()+80;}
        else if(action==6)job.releaseOne(sp);
        else if(action==3)job.scan();
        else if(action==4)job.drop();
        else if(action==5&&sp.isCreative()){
            job.need.forEach((k,v)->{if(v>0)job.stock.merge(k,job.missing(k),Integer::sum);});
            job.host.setChanged();
        }else return false;
        job.update();broadcastChanges();return true;
    }
}
