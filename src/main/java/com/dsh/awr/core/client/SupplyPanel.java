package com.dsh.awr.core.client;

import com.dsh.awr.core.*;
import com.dsh.awr.network.KitPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static com.dsh.awr.core.ColonySupply.*;

final class SupplyPanel {
    private final KingdomCoreMenu menu;
    private final ColonySupply s;
    private final Minecraft mc=Minecraft.getInstance();
    private final Font font;
    private final int x,y;
    private int page,offset,slot=-1;
    private Item selected=Items.AIR;
    private static final int GOLD=0xFFE7BE79,TEXT=0xFFF8E8C3,MINT=0xFFABE0C7,RED=0xFFFF9890;
    private static final String[] PAGES={"背包","库存","白名单","黑名单"};
    SupplyPanel(KingdomCoreMenu menu,Font font,int x,int y){
        this.menu=menu;s=menu.supply;this.font=font;this.x=x;this.y=y;
    }
    private void send(int op,long value){
        PacketDistributor.sendToServer(new KitPacket(menu.corePos(),op,new UUID(0,value),Outfits.NONE,"",false,false,new byte[]{(byte)slot}));
    }
    private void text(GuiGraphics g,String label,int a,int b,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(label,w),x+a,y+b,color,false);
    }
    private void button(GuiGraphics g,String label,int a,int b,int w,boolean active){
        g.fill(x+a,y+b,x+a+w,y+b+15,active?0xff854036:0xff305652);
        g.fill(x+a,y+b,x+a+w,y+b+1,active?GOLD:0xff59857c);
        text(g,label,a+Math.max(2,(w-font.width(label))/2),b+4,w-3,active?GOLD:TEXT);
    }
    private List<Item> list(){
        return switch(page){case 1->s.stock;case 2->List.copyOf(s.white);case 3->List.copyOf(s.black);default->List.of();};
    }
    private int inv(int i){return (i+9)%36;}
    private ItemStack cell(List<Item> items,int i){
        if(page==0)return mc.player.getInventory().getItem(inv(i));
        int index=i+offset*9;
        return index<items.size()?items.get(index).getDefaultInstance():ItemStack.EMPTY;
    }
    void scroll(double delta){offset=Math.clamp(offset-(int)Math.signum(delta),0,Math.max(0,(list().size()+8)/9-4));}
    void draw(GuiGraphics g,int mx,int my){
        g.fill(x+56,y+26,x+315,y+195,0xff14292a);
        text(g,"补给 "+s.points+" / "+s.target(),60,30,125,GOLD);
        text(g,s.people+" 人 · 每分钟 "+s.people*2+" 点",189,30,123,TEXT);
        g.fill(x+60,y+42,x+311,y+45,0xff43504c);
        g.fill(x+60,y+42,x+60+(int)(251L*Math.min(s.points,s.target())/Math.max(1,s.target())),y+45,0xff86c399);
        button(g,s.depot==null?"选择仓库 ▸":"库 "+s.depot.toShortString(),59,49,141,false);
        button(g,s.automatic?"自动开":"自动关",202,49,52,s.automatic);
        button(g,s.strict?"仅白名单":"排除黑名单",256,49,57,s.strict);
        for(int i=0;i<4;i++)button(g,PAGES[i],59+i*42,68,40,page==i);
        button(g,"−",229,68,16,false);button(g,"+",296,68,17,false);
        text(g,s.minutes+" 分钟",250,72,46,TEXT);
        scroll(0);
        var items=list();ItemStack hover=ItemStack.EMPTY;
        for(int i=0;i<36;i++){
            int a=60+18*(i%9),b=87+18*(i/9);
            var stack=cell(items,i);
            boolean over=mx>=x+a&&mx<x+a+18&&my>=y+b&&my<y+b+18;
            boolean focus=!stack.isEmpty()&&stack.is(selected)&&(page!=0||slot==inv(i));
            g.fill(x+a,y+b,x+a+17,y+b+17,focus?0xffa37b43:over?0xff456567:0xff263f40);
            if(stack.isEmpty())continue;
            g.renderItem(stack,x+a,y+b);g.renderItemDecorations(font,stack,x+a,y+b);
            if(s.black.contains(stack.getItem())||s.white.contains(stack.getItem()))
                g.fill(x+a,y+b+15,x+a+6,y+b+17,s.black.contains(stack.getItem())?RED:MINT);
            if(over)hover=stack;
        }
        boolean picked=selected!=Items.AIR;
        text(g,picked?selected.getDescription().getString():"选择食物",229,90,82,TEXT);
        button(g,"投入整组",228,104,85,page==0&&picked&&!s.black.contains(selected));
        button(g,s.white.contains(selected)?"移出白名单":"加入白名单",228,123,85,s.white.contains(selected));
        button(g,s.black.contains(selected)?"移出黑名单":"加入黑名单",228,142,85,s.black.contains(selected));
        String state=s.automatic?s.status:"自动关闭";
        text(g,state+" · "+(s.points>0?"脱战恢复":"停止恢复")+(items.size()>36?" · 滚轮翻阅":""),60,164,251,MINT);
        text(g,menu.kitUntil>mc.level.getGameTime()?menu.kitMessage:"点击仓库切换 · 黑名单优先 · 手动可超上限",60,181,251,GOLD);
        if(!hover.isEmpty())g.renderTooltip(font,hover,mx,my);
    }
    void click(int a,int b,int key){
        if(key!=0||a<59||a>=313)return;
        if(b>=49&&b<64){
            if(a<200){
                var depots=s.depots;
                if(depots.isEmpty()){menu.kitMessage="领地内暂无仓库";menu.kitUntil=mc.level.getGameTime()+50;return;}
                int start=s.depot==null?-1:depots.indexOf(s.depot);
                send(DEPOT,depots.get((start+1)%depots.size()).asLong());
            }else if(a>=256)send(STRICT,0);
            else if(a>=202&&a<254)send(AUTO,0);
        }else if(b>=68&&b<83){
            if(a<227){page=(a-59)/42;offset=0;selected=Items.AIR;slot=-1;}
            else if(a>=296||a>=229&&a<245)send(MINUTES,a>=296?1:-1);
        }else if(b>=87&&b<159&&a>=60&&a<222){
            int i=(a-60)/18+9*((b-87)/18);
            var stack=cell(list(),i);
            slot=page==0?inv(i):-1;
            selected=stack.isEmpty()?Items.AIR:stack.getItem();
        }else if(a>=228&&selected!=Items.AIR){
            int id=Item.getId(selected);
            if(b>=104&&b<119&&slot>=0)send(FEED,id);
            if(b>=123&&b<138)send(WHITE,id);
            if(b>=142&&b<157)send(BLACK,id);
        }
    }
}