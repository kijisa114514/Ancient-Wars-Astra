package com.dsh.awr.item;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

public final class Backpack extends Item {
    public final int size;
    public Backpack(int rows){
        super(new Properties().stacksTo(1));
        size=rows*9;
    }
    public static boolean available(ItemStack s){
        return s.getItem() instanceof Backpack && s.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).nonEmptyStream().findAny().isEmpty();
    }
    @Override public boolean canFitInsideContainerItems(){return false;}
    @Override public InteractionResultHolder<ItemStack> use(Level world,Player p,InteractionHand hand){
        var stack=p.getItemInHand(hand);
        if(p instanceof ServerPlayer server){
            int index=hand==InteractionHand.MAIN_HAND?p.getInventory().selected:40;
            server.openMenu(new SimpleMenuProvider((id,inv,user)->open(id,inv,index,stack),stack.getHoverName()));
        }
        return InteractionResultHolder.sidedSuccess(stack,world.isClientSide);
    }
    public ChestMenu open(int id,Inventory inv,int index,ItemStack bag){
        var data=NonNullList.withSize(size,ItemStack.EMPTY);
        bag.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).copyInto(data);
        var storage=new SimpleContainer(size);
        for(int i=0;i<size;i++)storage.setItem(i,data.get(i));
        storage.addListener(c->{
            for(int i=0;i<size;i++)data.set(i,c.getItem(i));
            bag.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(data));
            inv.setChanged();
        });
        var type=switch(size){case 9->MenuType.GENERIC_9x1;case 18->MenuType.GENERIC_9x2;case 27->MenuType.GENERIC_9x3;default->MenuType.GENERIC_9x4;};
        return new ChestMenu(type,id,inv,storage,size/9){
            @Override public boolean stillValid(Player p){return inv.getItem(index)==bag&&!bag.isEmpty();}
            @Override public void clicked(int slot,int key,ClickType click,Player p){
                if(!stillValid(p)||click==ClickType.SWAP&&key==index)return;
                if(slot>=0&&slot<slots.size()&&getSlot(slot).getItem()==bag)return;
                super.clicked(slot,key,click,p);
                storage.setChanged();
            }
            @Override protected Slot addSlot(Slot slot){
                if(slot.container==storage){
                    return super.addSlot(new Slot(storage,slot.getContainerSlot(),slot.x,slot.y){
                        @Override public boolean mayPlace(ItemStack s){return s.getItem().canFitInsideContainerItems();}
                    });
                }
                return super.addSlot(slot);
            }
            @Override public ItemStack quickMoveStack(Player p,int slot){
                var item=getSlot(slot).getItem();
                if(item==bag||slot>=size&&!item.getItem().canFitInsideContainerItems())return ItemStack.EMPTY;
                return super.quickMoveStack(p,slot);
            }
        };
    }
}
