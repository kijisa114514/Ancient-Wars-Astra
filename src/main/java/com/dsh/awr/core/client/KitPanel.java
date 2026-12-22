package com.dsh.awr.core.client;

import com.dsh.awr.core.*;
import com.dsh.awr.entity.*;
import com.dsh.awr.network.KitPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static com.dsh.awr.core.Outfits.NONE;

final class KitPanel {
    final KingdomCoreMenu menu;
    final Outfits book;
    final Font font;
    final int x,y;
    final EditBox name;
    final Minecraft mc=Minecraft.getInstance();
    final AwrWorkerEntity dummy;
    final byte[] slots=new byte[6];
    final String[] labels={"头","胸","腿","足","主","副"};
    UUID selected=NONE,person=NONE;
    boolean fuzzy,down,confirm;
    int offset,bindOffset,target=4;
    String pending;
    static final int GOLD=0xFFE7BE79,TEXT=0xFFF8E8C3,MINT=0xFFABE0C7;
    KitPanel(KingdomCoreMenu menu,Font font,int x,int y){
        this.menu=menu;book=menu.outfits;this.font=font;this.x=x;this.y=y;
        name=new EditBox(font,x+59,y+27,148,15,Component.literal("配装名"));
        name.setMaxLength(24);name.setHint(Component.literal("输入配装名称"));
        dummy=AwrEntities.WORKER.get().create(mc.level);
        edit(null);send(0,NONE);
    }
    void edit(Outfits.Kit k){
        confirm=false;pending=null;target=4;selected=k==null?NONE:k.id();
        fuzzy=k!=null&&k.fuzzy();down=k!=null&&k.down();
        name.setValue(k==null?"":k.name());Arrays.fill(slots,k==null?(byte)-1:(byte)-2);
    }
    void send(int op,UUID id){
        PacketDistributor.sendToServer(new KitPacket(menu.corePos(),op,id,person,name.getValue(),fuzzy,down,slots.clone()));
    }
    ItemStack item(int i){
        var k=book.kits.get(selected);
        return slots[i]>=0?mc.player.getInventory().getItem(slots[i]):slots[i]==-2&&k!=null?k.gear()[i]:ItemStack.EMPTY;
    }
    int inv(int n){return n<27?n+9:n-27;}
    void label(GuiGraphics g,String s,int a,int b,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(s,w),x+a,y+b,color,false);
    }
    void button(GuiGraphics g,String s,int a,int b,int w,boolean on){
        int c=on?0xFF833D37:0xFF305452;
        g.fill(x+a,y+b,x+a+w,y+b+14,c);g.fill(x+a,y+b,x+a+w,y+b+1,on?GOLD:0xFF62847A);
        label(g,s,a+4,b+3,w-6,on?TEXT:MINT);
    }
    void draw(GuiGraphics g,int mx,int my){
        if(pending!=null&&menu.kitMessage.equals("已保存")){
            for(var k:book.kits.values())if(k.name().equals(pending)){edit(k);break;}
        }
        int a=mx-x,b=my-y;
        g.fill(x+57,y+44,x+209,y+109,0xFF122426);
        for(int i=0;i<6;i++)dummy.setItemSlot(Outfits.slot(i),item(i).copy());
        InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+82,y+44,x+183,y+109,28,.04f,mx,my,dummy);
        ItemStack hover=ItemStack.EMPTY;
        for(int i=0;i<6;i++){
            int u=61+i/3*125,v=46+i%3*21;
            g.fill(x+u-1,y+v-1,x+u+19,y+v+19,target==i?GOLD:0xFF51716D);
            g.fill(x+u,y+v,x+u+18,y+v+18,0xFF182729);
            var s=item(i);
            if(s.isEmpty())label(g,labels[i],u+5,v+5,14,TEXT);else g.renderItem(s,x+u+1,y+v+1);
            if(a>=u&&a<u+18&&b>=v&&b<v+18)hover=s;
        }
        button(g,(fuzzy?"✓ ":"  ")+"模糊查找",58,111,74,fuzzy);
        button(g,(down?"✓ ":"  ")+"向下兼容",134,111,74,down);
        for(int i=0;i<36;i++){
            int u=61+i%9*16,v=128+i/9*16;
            boolean hot=a>=u&&a<u+16&&b>=v&&b<v+16;
            g.fill(x+u,y+v,x+u+15,y+v+15,hot?0xFF93714A:0xFF354947);
            var s=mc.player.getInventory().getItem(inv(i));g.renderItem(s,x+u,y+v);
            if(hot)hover=s;
        }
        label(g,"配装  "+book.kits.size()+"/24",216,30,98,GOLD);
        int n=0;
        for(var k:book.kits.values()){
            int i=n++-offset;if(i>=0&&i<7)button(g,k.name(),214,44+i*15,99,k.id().equals(selected));
        }
        button(g,"新建",214,151,47,false);button(g,"保存",264,151,49,true);
        button(g,confirm?"再次点击确认":"删除",214,167,99,confirm);
        label(g,message("右键清空装备位"),215,185,101,GOLD);
        if(!hover.isEmpty())g.renderTooltip(font,hover,mx,my);
        if(b>=111&&b<125&&a>=58&&a<208)g.renderTooltip(font,Component.literal(a<133?"忽略附魔及耐久差异":"缺货时优先选最近的低阶同类装备"),mx,my);
    }
    String message(String fallback){return menu.kitUntil>mc.level.getGameTime()?menu.kitMessage:fallback;}
    void click(int a,int b,int key){
        boolean del=a>=214&&a<313&&b>=167&&b<181;
        if(!del)confirm=false;
        if(b>=46&&b<108&&(a>=61&&a<79||a>=186&&a<204)){
            target=(a<100?0:3)+(b-46)/21;
            if(key==1)slots[target]=-1;
        }else if(a>=61&&a<205&&b>=128&&b<192){
            int n=inv((a-61)/16+9*((b-128)/16));var stack=mc.player.getInventory().getItem(n);
            if(stack.isEmpty())return;
            int dest=target<4?4:target;
            if(target!=5)for(int i=0;i<4;i++)if(stack.canEquip(Outfits.slot(i),mc.player)){dest=i;break;}
            slots[dest]=(byte)n;target=4;
        }else if(b>=111&&b<125&&a>=58&&a<208){
            if(a<133)fuzzy=!fuzzy;else down=!down;
        }else if(a>=214&&a<313){
            if(b>=44&&b<149)book.kits.values().stream().skip(offset+(b-44)/15).findFirst().ifPresent(this::edit);
            if(b>=151&&b<165){
                if(a<262)edit(null);
                else{menu.kitMessage="";pending=name.getValue().strip();send(1,selected);}
            }
            if(del&&!selected.equals(NONE)){
                if(confirm){send(2,selected);edit(null);}else confirm=true;
            }
        }
    }
    void pick(UUID id){person=person.equals(id)?NONE:id;bindOffset=0;}
    boolean binding(){return !person.equals(NONE);}
    void bindDraw(GuiGraphics g){
        var k=book.kits.get(book.links.get(person));
        label(g,"配装     ×",235,30,76,GOLD);
        label(g,k==null?"未绑定":k.name(),235,45,78,TEXT);
        label(g,message(book.status.getOrDefault(person,"选择方案")),235,59,80,MINT);
        int n=0;
        for(var row:book.kits.values()){
            int i=n++-bindOffset;if(i>=0&&i<6)button(g,row.name(),234,74+i*16,80,row==k);
        }
        button(g,"解除绑定",234,176,80,false);
    }
    void bindClick(int b){
        if(b<44)person=NONE;
        else if(b>=74&&b<170)book.kits.keySet().stream().skip(bindOffset+(b-74)/16).findFirst().ifPresent(id->send(3,id));
        else if(b>=176&&b<190)send(3,NONE);
    }
    void scroll(boolean binding,double delta){
        int d=(int)Math.signum(delta);
        if(binding)bindOffset=Math.max(0,Math.min(book.kits.size()-6,bindOffset-d));
        else offset=Math.max(0,Math.min(book.kits.size()-7,offset-d));
    }
}
