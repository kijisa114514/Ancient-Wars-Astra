package com.dsh.awr.client;

import com.dsh.awr.guard.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="awr",value=Dist.CLIENT)
public final class GuardScreen extends AbstractContainerScreen<GuardMenu> {
    static final KeyMapping KEY=new KeyMapping("key.awr.guards",GLFW.GLFW_KEY_K,"key.categories.gameplay");
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        while(KEY.consumeClick())if(mc.player!=null&&mc.screen==null)PacketDistributor.sendToServer(new OpenGuards());
    }
    private Guard dummy;
    private Button call,deposit;
    private static final int GOLD=0xffcc8c,TEXT=0xe9eee3,GREEN=0xa5e1bd,RED=0xff9b84,MUTED=0x9db4ad;
    private static final String[] TIPS={"主动寻找附近敌对生物","只攻击你打过或伤害你的生物","只攻击伤害你的生物","停止一切攻击，继续跟随"};
    private static final String[] GEAR={"头盔","胸甲","护腿","靴子","主手","副手"};
    public GuardScreen(GuardMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=320;imageHeight=235;
    }
    private int v(int i){return menu.value(i);}
    private int stat(int k){return v(4+4*menu.selected()+k);}
    private void send(int id){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private Button action(String label,int id,int x,int y,int w){
        return addRenderableWidget(Button.builder(Component.literal(label),b->send(id)).bounds(leftPos+x,topPos+y,w,18).build());
    }
    @Override protected void init(){
        super.init();
        dummy=com.dsh.awr.AwrMod.GUARD.get().create(minecraft.level);
        call=action("收回",20,9,139,125);
        deposit=action("转为补给",21,224,91,83);
        action("应用至全队",22,9,209,125);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(KEY.matches(key,scan)){onClose();return true;}
        return super.keyPressed(key,scan,mods);
    }
    private int hit(int x,int y){
        if(y>=7&&y<30&&x>=7&&x<311)return (x-7)/76;
        if(x>=9&&x<133&&y>=166&&y<206)return 10+(x-9)/62+2*((y-166)/20);
        return -1;
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        int id=hit((int)x-leftPos,(int)y-topPos);
        if(id>=0&&button==0){send(id);return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override protected void renderBg(GuiGraphics g,float f,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x-1,y-1,x+321,y+236,0xffbf895b);
        g.fill(x,y,x+320,y+235,0xff132527);
        g.fill(x+6,y+34,x+137,y+158,0xff203b39);
        g.fillGradient(x+34,y+36,x+109,y+123,0xff3c5c52,0xff172e30);
        g.fill(x+143,y+34,x+313,y+132,0xff203b39);
        for(var slot:menu.slots){
            int a=x+slot.x,b=y+slot.y;
            g.fill(a-1,b-1,a+17,b+17,slot.index<7?0xffb48656:0xff0f1e20);
            g.fill(a,b,a+16,b+16,slot.index<7?0xff65523f:0xff415853);
        }
        if(dummy!=null){
            dummy.style(menu.selected());
            for(int i=0;i<6;i++)dummy.setItemSlot(GuardBook.SLOTS[i],menu.getSlot(i).getItem().copy());
            InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+34,y+35,x+109,y+123,35,.055f,mx,my,dummy);
        }
    }
    private void text(GuiGraphics g,String s,int x,int y,int color){g.drawString(font,s,x,y,color,false);}
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        int hover=hit(mx-leftPos,my-topPos);
        for(int i=0;i<4;i++){
            int x=7+i*76,hp=v(4+i*4),status=v(5+i*4);
            g.fill(x,7,x+74,30,i==menu.selected()?0xff835236:hover==i?0xff47645c:0xff284540);
            text(g,GuardBook.NAMES[i],x+4,12,TEXT);
            text(g,hp==0?"阵亡":status==1?"出战":status==2?"待命":"收回",x+47,12,hp==0?RED:status==1?GREEN:MUTED);
            g.fill(x+4,25,x+70,27,0xff152321);g.fill(x+4,25,x+4+66*hp/40,27,0xff9ddabd);
        }
        for(int i=0;i<6;i++){
            var s=menu.getSlot(i);
            if(!s.hasItem())text(g,new String[]{"头","胸","腿","足","主","副"}[i],s.x+3,s.y+4,GOLD);
        }
        text(g,"生命 "+stat(0)+"/40",10,126,TEXT);
        text(g,stat(0)==0?"阵亡":stat(1)==0?"已收回":v(1)==0?"缺粮":v(3)==1?"休整":"警戒",92,126,stat(0)==0||v(1)==0?RED:GREEN);
        for(int i=0;i<4;i++){
            int x=9+i%2*62,y=166+i/2*20;
            g.fill(x,y,x+60,y+18,stat(2)==i?0xff925838:hover==i+10?0xff45665b:0xff284540);
            g.drawCenteredString(font,GuardBook.MODES[i],x+30,y+5,stat(2)==i?GOLD:TEXT);
        }
        text(g,"全队补给",150,41,GOLD);
        text(g,"出战 "+v(2)+" / 4",247,41,TEXT);
        text(g,v(1)+" 点",150,57,v(1)>0?GREEN:RED);
        text(g,"每分钟消耗 "+v(2)*2,225,57,TEXT);
        g.fill(150,70,306,73,0xff0e2323);
        g.fill(150,70,150+Math.min(v(1),80)*156/80,73,0xffdaa365);
        text(g,"投入食物",150,78,GOLD);
        int added=Math.min(menu.ration().getCount(),(GuardBook.CAP-v(1))/Math.max(1,menu.nutrition(menu.ration())))*menu.nutrition(menu.ration());
        text(g,"+"+added,175,96,GREEN);
        text(g,stat(0)==0?"复活需 80 点 · 冷却 30 秒":v(1)==0?"补给耗尽，无法恢复生命":"脱战 10 秒后缓慢恢复生命",150,116,v(1)==0?RED:MUTED);
        text(g,"随身物品",148,137,GOLD);
        text(g,"Shift 快速装填",232,137,MUTED);
    }
    @Override public void render(GuiGraphics g,int x,int y,float dt){
        boolean dead=stat(0)==0;
        call.setMessage(Component.literal(dead?(stat(3)>0?"复活冷却  "+stat(3)+" 秒":"复活  ·  80 补给"):stat(1)!=0?"收回亲卫":"召唤亲卫"));
        call.active=!dead||stat(3)==0&&v(1)>=GuardBook.COST;
        deposit.active=!menu.ration().isEmpty()&&menu.nutrition(menu.ration())<=GuardBook.CAP-v(1);
        super.render(g,x,y,dt);renderTooltip(g,x,y);
        int id=hit(x-leftPos,y-topPos);
        String tip=id>=10?TIPS[id-10]:null;
        if(hoveredSlot!=null&&!hoveredSlot.hasItem()&&hoveredSlot.index<7)tip=hoveredSlot.index==6?"放入食物，每点饱食度转为 1 点补给":GEAR[hoveredSlot.index];
        if(y-topPos>=67&&y-topPos<=75&&x-leftPos>=150&&x-leftPos<=306)tip="补给条满格为一人复活费用，补给可继续储存";
        if(tip!=null)g.renderTooltip(font,Component.literal(tip),x,y);
    }
}
