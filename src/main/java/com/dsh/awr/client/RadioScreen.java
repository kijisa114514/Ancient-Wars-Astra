package com.dsh.awr.client;

import com.dsh.awr.item.Radio;
import com.dsh.awr.network.RadioPacket;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="awr",value=Dist.CLIENT)
public final class RadioScreen extends Screen {
    static final KeyMapping MODE=new KeyMapping("key.awr.radio_mode",GLFW.GLFW_KEY_SEMICOLON,"key.categories.gameplay");
    static final KeyMapping MARK=new KeyMapping("key.awr.radio_mark",GLFW.GLFW_KEY_APOSTROPHE,"key.categories.gameplay");
    private final RadioPacket.View data;
    private int count,x,y;
    private boolean artillery;
    private Button gun,bomb,less,more;
    private static BlockPos sight;
    private RadioScreen(RadioPacket.View v){
        super(Component.literal("步话机"));data=v;count=v.count();artillery=v.artillery();
    }
    public static void open(RadioPacket.View v){Minecraft.getInstance().setScreen(new RadioScreen(v));}
    private static void send(int action,int value,BlockPos target){PacketDistributor.sendToServer(new RadioPacket(action,value,target));}
    private static String key(KeyMapping k){return k.getTranslatedKeyMessage().getString();}
    @SubscribeEvent public static void tick(ClientTickEvent.Post ev){
        var mc=Minecraft.getInstance();
        boolean held=mc.player!=null&&mc.screen==null&&!Radio.held(mc.player).isEmpty()&&!mc.player.isSpectator();
        sight=held?Radio.sight(mc.player,16*mc.options.getEffectiveRenderDistance()):null;
        while(MODE.consumeClick())if(held)send(0,0,BlockPos.ZERO);
        while(MARK.consumeClick())if(held){
            if(sight==null)mc.player.displayClientMessage(Component.literal("请瞄准可见方块"),true);
            else send(2,0,sight);
        }
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post ev){
        var mc=Minecraft.getInstance();if(mc.options.hideGui||mc.screen!=null||mc.player==null)return;
        var stack=Radio.held(mc.player);if(stack.isEmpty())return;
        var g=ev.getGuiGraphics();
        String title="步话机   "+Radio.label(stack)+"   ["+key(MODE)+"] 切换";
        String aim=sight==null?"无标定点":"["+key(MARK)+"] 呼叫   "+sight.toShortString();
        g.fill(5,6,19+Math.max(mc.font.width(title),mc.font.width(aim)),38,0xde132520);
        g.drawString(mc.font,title,12,11,0xffeecd8b,false);
        g.drawString(mc.font,aim,12,25,sight==null?0xffb3b6ad:0xffb6e2c9,false);
    }
    private Button button(int left,int top,int w,String text,Runnable action){
        return addRenderableWidget(Button.builder(Component.literal(text),b->action.run()).bounds(x+left,y+top,w,19).build());
    }
    protected void init(){
        x=(width-278)/2;y=(height-196)/2;
        gun=button(11,29,125,"炮击",()->{artillery=true;refresh();});
        bomb=button(142,29,125,"轰炸",()->{artillery=false;refresh();});
        less=button(136,65,30,"−",()->{count--;refresh();});
        more=button(228,65,30,"+",()->{count++;refresh();});
        button(11,166,256,"保存并返回",()->{send(1,artillery?-count:count,BlockPos.ZERO);onClose();});
        refresh();
    }
    private void refresh(){
        gun.active=!artillery;bomb.active=artillery;less.visible=more.visible=!artillery;
        less.active=count>1;more.active=count<Radio.MAX;
    }
    public boolean isPauseScreen(){return false;}
    public void renderBackground(GuiGraphics g,int mx,int my,float delta){}
    private void line(GuiGraphics g,int dx,int dy,String text,int color){g.drawString(font,text,x+dx,y+dy,color,false);}
    public void render(GuiGraphics g,int mx,int my,float dt){
        renderTransparentBackground(g);
        int gold=0xfff6ca83,white=0xffe1ece4,muted=0xffb5d5c7;
        g.fill(x,y,x+278,y+196,0xff122320);g.fill(x,y,x+278,y+2,0xffc79956);
        line(g,12,10,"步话机   /   火力支援",gold);
        line(g,177,10,"当前  "+(artillery?"炮击":"轰炸"),muted);
        int tab=x+(artillery?11:142);g.fill(tab,y+48,tab+125,y+50,gold);
        g.fill(x+11,y+56,x+267,y+123,0xff203832);
        if(artillery){
            line(g,19,68,"炮击尚未开放",gold);
            line(g,19,88,"可切换到此频道，暂时无法下达炮击任务。",white);
            line(g,19,104,"标定不会扣除弹药。",muted);
        }else{
            line(g,19,70,"本次轰炸架次",gold);g.drawCenteredString(font,count+" 架次",x+197,y+70,white);
            line(g,19,91,"空闲机组  "+data.assigned()+"       已整备  "+data.ready(),white);
            line(g,19,107,"优先调度已整备飞机，后续架次回库补给。",muted);
        }
        line(g,12,131,"区域打击有散布，友军也会受伤。",0xffffa38b);
        line(g,12,147,"["+key(MODE)+"] 切换支援     ["+key(MARK)+"] 瞄准方块并呼叫",muted);
        super.render(g,mx,my,dt);
    }
}