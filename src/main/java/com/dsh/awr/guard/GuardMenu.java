package com.dsh.awr.guard;

import com.dsh.awr.registry.AwrMenus;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

public final class GuardMenu extends AbstractContainerMenu {
    private final GuardBook.Squad squad;
    private final Inventory inv;
    private final SimpleContainer gear=new SimpleContainer(6),food=new SimpleContainer(1);
    private final SimpleContainerData data=new SimpleContainerData(20);
    private boolean syncing;
    public int value(int i){return data.get(i);}
    public int selected(){return value(0);}
    public ItemStack ration(){return food.getItem(0);}
    public int nutrition(ItemStack stack){
        var f=stack.getFoodProperties(inv.player);
        return f==null?0:Math.max(0,f.nutrition());
    }
    public GuardMenu(int id,Inventory inv,GuardBook.Squad squad){
        super(AwrMenus.GUARDS.get(),id);
        this.squad=squad;this.inv=inv;
        int[][] coords={{12,40},{12,61},{12,82},{12,103},{115,82},{115,103}};
        for(int i=0;i<6;i++){
            int j=i;
            addSlot(new Slot(gear,i,coords[i][0],coords[i][1]){
                @Override public boolean mayPlace(ItemStack s){
                    return j>=4||s.canEquip(GuardBook.SLOTS[j],inv.player);
                }
                @Override public int getMaxStackSize(){return 1;}
            });
        }
        addSlot(new Slot(food,0,153,92){
            @Override public boolean mayPlace(ItemStack s){return nutrition(s)>0;}
        });
        for(int i=0;i<36;i++)addSlot(new Slot(inv,i<27?i+9:i-27,148+i%9*18,i<27?151+i/9*18:209));
        addDataSlots(data);
        if(squad!=null){
            refresh();
            gear.addListener(c->{
                if(syncing)return;
                var m=squad.group[selected()];
                for(int i=0;i<6;i++)if(c.getItem(i)!=m.items[i])m.set(i,c.getItem(i));
                squad.dirty();
            });
        }
    }
    private void refresh(){
        if(squad==null)return;
        syncing=true;
        var p=(ServerPlayer)inv.player;
        long now=p.getServer().overworld().getGameTime();
        data.set(1,squad.supply);data.set(2,squad.count());
        for(var m:squad.group){
            int k=4+m.index*4;
            data.set(k,(int)Math.ceil(m.hp));data.set(k+1,m.present()?1:m.out?2:0);
            data.set(k+2,m.mode);data.set(k+3,(int)Math.clamp((m.ready-now+19)/20,0,30));
        }
        var active=squad.group[selected()];
        data.set(3,active.rest>=200?1:0);
        for(int i=0;i<6;i++)if(gear.getItem(i)!=active.items[i])gear.setItem(i,active.items[i]);
        syncing=false;
    }
    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public boolean stillValid(Player p){return inv.player==p&&p.isAlive()&&!p.isSpectator();}
    @Override public void removed(Player p){super.removed(p);if(!p.level().isClientSide)clearContainer(p,food);}

    @Override public boolean clickMenuButton(Player p,int id){
        if(!(p instanceof ServerPlayer sp)||!stillValid(p)||squad==null||squad!=GuardBook.squad(sp))return false;
        var m=squad.group[selected()];
        if(id>=0&&id<4){
            data.set(0,id);
        }else if(id>=10&&id<=13){
            m.mode=id-10;if(m.present())m.live.cease();
        }else if(id==20){
            if(m.hp<=0){
                if(sp.getServer().overworld().getGameTime()<m.ready||squad.supply<GuardBook.COST)return false;
                m.hp=40;m.rest=0;m.ready=0;squad.supply-=GuardBook.COST;m.out=true;m.retry=0;
            }else if(m.out){
                m.out=false;m.remove();
            }else{m.out=true;m.retry=0;}
        }else if(id==21){
            var s=ration();int n=nutrition(s);if(n==0)return false;
            int units=Math.min(s.getCount(),(GuardBook.CAP-squad.supply)/n);
            if(units<1)return false;
            var remainder=s.getFoodProperties(p).usingConvertsTo();
            var container=s.getCraftingRemainingItem();
            food.removeItem(0,units);squad.supply+=units*n;
            var empty=remainder.orElse(container);
            if(!empty.isEmpty())for(int j=0;j<units;j++){
                var result=empty.copy();if(!inv.add(result))p.drop(result,false);
            }
        }else if(id==22){
            for(var other:squad.group){other.mode=m.mode;if(other.present())other.live.cease();}
        }else return false;
        squad.dirty();broadcastChanges();return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(i<0||i>=slots.size())return ItemStack.EMPTY;
        var slot=getSlot(i);var s=slot.getItem();if(s.isEmpty())return ItemStack.EMPTY;
        var copy=s.copy();
        boolean ok=i<7?moveItemStackTo(s,7,43,true):nutrition(s)>0?moveItemStackTo(s,6,7,false):moveItemStackTo(s,0,6,false);
        if(!ok)return ItemStack.EMPTY;
        if(s.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(p,s);return copy;
    }
}
