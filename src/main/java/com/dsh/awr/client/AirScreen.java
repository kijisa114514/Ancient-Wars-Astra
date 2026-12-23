package com.dsh.awr.client;
import com.dsh.awr.network.AirPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public final class AirScreen extends Screen {
    private AirPacket.Data view;
    private int x,y,t,until;
    private String note="";
    private final Button[][] buttons=new Button[3][3];
    private AirScreen(AirPacket.Data d){super(Component.literal("机场"));view=d;}
    public static void show(AirPacket.Data d){
        var mc=Minecraft.getInstance();
        if(d.msg().equals("open")){mc.setScreen(new AirScreen(d));return;}
        if(mc.screen instanceof AirScreen a&&a.view.pos().equals(d.pos())){
            a.view=d;if(!d.msg().isEmpty()){a.note=d.msg();a.until=a.t+65;}a.refresh();
        }
    }
    private void send(int op,int i){PacketDistributor.sendToServer(new AirPacket(view.pos(),op,i));}
    private Button btn(int left,int top,int w,String label,int op,int i){
        return addRenderableWidget(Button.builder(Component.literal(label),b->send(op,i)).bounds(x+left,y+top,w,17).build());
    }
    protected void init(){
        x=(width-312)/2;y=(height-226)/2;
        btn(8,38,75,"存一架次",1,0);btn(85,38,69,"取回库存",2,0);
        btn(158,38,71,"派驻地勤",3,0);btn(231,38,73,"撤回地勤",4,0);
        for(int i=0;i<3;i++){
            int top=74+i*42,k=i;
            buttons[i][0]=addRenderableWidget(Button.builder(Component.literal("入库"),b->send(view.state().getBoolean("A"+k)?8:5,k)).bounds(x+9,y+top,67,17).build());
            buttons[i][1]=btn(78,top,99,"派驻驾驶员",6,i);buttons[i][2]=btn(179,top,124,"下达打击命令",7,i);
        }
        refresh();
    }
    private void refresh(){
        var s=view.state();
        for(int i=0;i<3;i++){
            var b=buttons[i];if(b[0]==null)continue;
            b[0].setMessage(Component.literal(s.getBoolean("A"+i)?"移出机库":"飞机入库"));
            b[1].setMessage(Component.literal(s.getString("P"+i).isEmpty()?"派驻驾驶员":"撤回驾驶员"));
            int n=s.getInt("N"+i);
            b[2].setMessage(Component.literal(n>1?(s.getBoolean("Busy"+i)?"取消后续 "+(n-1)+" 架次":"取消排队 · "+n+" 架次"):s.getString("G"+i).isEmpty()?"下达打击命令":"取消排队"));
            for(var button:b)button.active=!s.getBoolean("Busy"+i);
            if(n>1)b[2].active=true;
        }
    }
    public void tick(){
        if(minecraft.player==null||!minecraft.player.blockPosition().closerThan(view.pos(),9)||!minecraft.level.getBlockState(view.pos()).is(com.dsh.awr.registry.AwrBlocks.AIRFIELD.get())){onClose();return;}
        if(++t%4==0)send(0,0);
    }
    public boolean isPauseScreen(){return false;}
    public void renderBackground(GuiGraphics g,int mx,int my,float dt){}
    private void text(GuiGraphics g,int a,int b,String str,int color){g.drawString(font,str,x+a,y+b,color,false);}
    public void render(GuiGraphics g,int mx,int my,float dt){
        var s=view.state();
        renderTransparentBackground(g);
        g.fill(x,y,x+312,y+226,0xff17232a);g.fill(x,y,x+312,y+2,0xffdfb570);
        text(g,9,8,"机场   /   "+s.getString("Status"),0xfff5d397);
        text(g,233,8,"地勤 "+s.getInt("Workers")+" 人",0xffa8ded6);
        String[] material={"火药","煤炭","箭矢"};
        for(int i=0;i<3;i++)
            text(g,9+75*i,24,material[i]+" "+s.getInt("S"+i),s.getInt("S"+i)<s.getInt("Cost"+i)?0xffff9177:0xffeef0ec);
        text(g,233,24,"可装 "+s.getInt("Loads")+" 架次",0xffa8ded6);
        for(int i=0;i<3;i++){
            int top=58+i*42,w=s.getInt("W"+i);boolean a=s.getBoolean("A"+i);
            String p=s.getString("P"+i),goal=s.getString("G"+i);
            g.fill(x+6,y+top,x+306,y+top+39,0xff293b44);
            text(g,10,top+4,"0"+(i+1)+"   "+(!a?"空位":s.getBoolean("Busy"+i)?"执行中":w==600?"已就绪":w==0?"待整备":"整备 "+w/6+"%"),0xfff7cf86);
            text(g,97,top+4,p.isEmpty()?"无人":"工程技师 "+p,0xffdae7ed);
            text(g,184,top+4,goal.isEmpty()?"待命":goal,0xffa8ded6);
            g.fill(x+9,y+top+35,x+9+294*w/600,y+top+37,0xff89d6b5);
        }
        text(g,9,188,t<until?note:"持空袭令下达命令，整备完毕后按机位顺序起飞",0xfff6d499);
        text(g,9,202,"每次整备先扣火药 "+s.getInt("Cost0")+"、煤炭 "+s.getInt("Cost1")+"、箭矢 "+s.getInt("Cost2")+"，已装机物资另计。",0xffb0c8d2);
        text(g,9,214,"地勤持镐整备。持空袭令右键工程技师可指定人选。",0xffb0c8d2);
        super.render(g,mx,my,dt);
    }
}