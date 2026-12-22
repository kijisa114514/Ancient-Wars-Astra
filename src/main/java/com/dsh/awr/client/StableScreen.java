package com.dsh.awr.client;
import com.dsh.awr.network.StablePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.UUID;

public final class StableScreen extends Screen{
    private StablePacket.Data view;
    private boolean active;
    private int a,b,sa,sb;
    private int left,top,ticks,wait;
    private String notice="";
    private int expires;
    private UUID selected(boolean right){
        var n=choice(right);return n.hasUUID("UUID")?n.getUUID("UUID"):null;
    }
    private int locate(boolean right,UUID id){
        var rows=list(right);
        if(id!=null)for(int i=0;i<rows.size();i++)if(rows.getCompound(i).getUUID("UUID").equals(id))return i;
        return 0;
    }
    @Override public void tick(){
        if(minecraft.player==null||minecraft.level==null||minecraft.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(view.pos()))>64
            ||!minecraft.level.getBlockState(view.pos()).is(com.dsh.awr.registry.AwrBlocks.STABLE.get())){onClose();return;}
        if(wait>0)wait--;
        if(++ticks%60==0&&wait==0)send(5);
    }
    private String reason(){
        if(!active&&view.state().getInt("Staff")==0)return "请先派驻马夫";
        if(!choice(false).hasUUID("UUID"))return active?"暂无现役骑兵":"请将驯服坐骑带入围栏";
        if(!active&&!choice(false).getString("Block").isEmpty())return choice(false).getString("Block");
        if(!choice(true).hasUUID("UUID"))return "需要本领地的待命战斗兵";
        return active?choice(true).getString("Block"):"";
    }
    private static final int GOLD=0xFFFFD489,MINT=0xFFADE0CE,CREAM=0xFFFFEAD0;
    StableScreen(StablePacket.Data d){super(Component.literal("马厩"));view=d;}
    public static void show(StablePacket.Data data){
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof StableScreen s&&s.view.pos().equals(data.pos())){
            UUID first=s.selected(s.active),second=s.selected(true);
            s.view=data;s.wait=0;
            s.a=s.locate(s.active,first);s.b=s.locate(true,second);
            s.sa=Math.min(s.sa,Math.max(0,s.list(false).size()-5));
            s.sb=Math.min(s.sb,Math.max(0,s.list(true).size()-5));
            if(!data.msg().equals("@")){s.notice=data.msg();s.expires=s.ticks+58;}
        }else if(mc.screen==null&&data.msg().isEmpty())mc.setScreen(new StableScreen(data));
    }
    @Override protected void init(){left=(width-316)/2;top=(height-220)/2;}
    @Override public boolean isPauseScreen(){return false;}
    ListTag list(boolean right){return view.state().getList(active?"Pairs":right?"Men":"Mounts",10);}
    CompoundTag choice(boolean right){
        var rows=list(right);
        if(rows.isEmpty())return new CompoundTag();
        var data=rows.getCompound(active?a:right?b:a);
        return active&&!right?data.getCompound("Beast"):data;
    }
    void text(GuiGraphics g,String s,int x,int y,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(s,w),left+x,top+y,color,false);
    }
    void fill(GuiGraphics g,int x,int y,int w,int h,int c){g.fill(left+x,top+y,left+x+w,top+y+h,c);}
    void tab(GuiGraphics g,String s,int x,int w,boolean on){
        fill(g,x,6,w,15,on?0xFF943F37:0xFF305052);
        g.drawCenteredString(font,s,left+x+w/2,top+9,CREAM);
    }
    private void rows(GuiGraphics g,boolean right){
        int x=right?215:6;var ls=list(right);
        text(g,(active?"现役骑兵":right?"待命士兵":"栏内坐骑")+"  "+ls.size(),x+4,32,90,GOLD);
        if(ls.isEmpty()){
            text(g,active?"暂无现役骑兵":right?"暂无待命战斗兵":"围栏内暂无坐骑",x+4,63,89,MINT);
            text(g,active?"在编组页创建":right?"从核心招募士兵":"带入已驯服动物",x+4,78,89,CREAM);
        }
        if(ls.size()>5){
            int yy=46+(right?sb:sa)*96/(ls.size()-5);
            fill(g,x+95,46,2,118,0xFF112326);fill(g,x+95,yy,2,22,GOLD);
        }
        for(int i=0;i<5;i++){
            int n=i+(right?sb:sa);if(n>=ls.size())return;
            var row=ls.getCompound(n);int y=46+i*24;
            fill(g,x,y,95,22,n==(right?b:a)?0xFF714037:0xFF264342);
            if(n==(right?b:a))fill(g,x,y,2,22,GOLD);
            text(g,row.getString("Name")+" #"+row.getInt("Id"),x+4,y+2,89,CREAM);
            if(!row.getString("Block").isEmpty()){text(g,row.getString("Block"),x+4,y+12,88,0xFFFFB195);continue;}
            text(g,active?row.getCompound("Beast").getString("Name"):right?row.getString("Hand"):row.getString("Pos"),x+4,y+12,88,MINT);
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float tick){
        super.render(g,mx,my,tick);
        fill(g,0,0,316,220,0xFFCD9B59);fill(g,1,1,314,218,0xFF142929);
        fill(g,3,3,310,21,0xFF48282A);text(g,"马 厩",10,9,52,GOLD);
        tab(g,"编组",62,51,!active);tab(g,"现役骑兵",115,68,active);tab(g,"刷新",259,49,false);
        text(g,"马夫 "+view.state().getInt("Staff"),198,9,55,MINT);
        rows(g,false);
        if(!active)rows(g,true);
        else{
            text(g,"驻扎信息",220,32,89,GOLD);
            text(g,choice(true).getString("Pos"),219,53,90,CREAM);
            text(g,choice(true).getString("Hand"),219,69,90,MINT);
            text(g,choice(true).getString("Mode"),219,86,90,GOLD);
            text(g,"解绑后坐骑回栏",219,113,90,CREAM);
            text(g,"士兵回到栏外",219,128,90,MINT);
        }
        fill(g,105,30,106,135,0xFF0D1F20);
        for(int i=0;i<2;i++){
            var row=choice(i==1);if(!row.hasUUID("UUID"))continue;
            int y=31+i*66;
            if(minecraft.level.getEntity(row.getInt("Id")) instanceof LivingEntity e&&e.getUUID().equals(row.getUUID("UUID"))){
                int size=(int)Math.min(23,Math.min(41/e.getBbHeight(),65/e.getBbWidth()));
                InventoryScreen.renderEntityInInventoryFollowsMouse(g,left+107,top+y,left+209,top+y+51,size,.035f,mx,my,e);
            }else text(g,row.getString("Name"),114,y+19,90,CREAM);
            g.drawCenteredString(font,"♥ "+row.getInt("Hp")+" / "+row.getInt("Max"),left+158,top+y+52,MINT);
        }
        boolean staffed=view.state().getInt("Staff")>0;
        boolean ok=reason().isEmpty()&&wait==0;
        int x=mx-left,y=my-top;
        fill(g,6,169,95,17,x>=6&&x<101&&y>=169&&y<186?0xFF496F66:0xFF305052);
        g.drawCenteredString(font,staffed?"撤回马夫":view.state().getBoolean("Ready")?"派驻马夫":"交绳并派驻",left+53,top+173,CREAM);
        var beast=choice(false);var soldier=choice(true);
        String mode=active?soldier.getString("Mode"):!beast.hasUUID("UUID")||!soldier.hasUUID("UUID")?"待选配":
            beast.getString("Mode").equals("冲锋")?(soldier.getBoolean("Ranged")?"骑射":"侧向冲锋"):
            soldier.getBoolean("Ranged")?"独立索敌":"近战协同";
        g.drawCenteredString(font,mode,left+262,top+173,MINT);
        fill(g,106,169,104,17,ok?(x>=106&&x<210&&y>=169&&y<186?0xFFB4533E:0xFF944037):0xFF354544);
        g.drawCenteredString(font,active?"召回并解绑":"确认编组",left+158,top+173,CREAM);
        fill(g,6,190,304,1,0xFF556050);
        String hint=staffed?"马匹、驴、骡需装鞍  ·  大象、撼地龙需成年":view.state().getBoolean("Ready")?"已有持绳工人待命，可直接派驻":"交付背包中的 1 根拴绳，派驻空闲工人并退回原工具";
        String message=ticks<expires?notice:!reason().isEmpty()?reason():active?"脱战后可召回并解绑":"选择坐骑与士兵，确认后从大门外出发";
        g.drawCenteredString(font,font.plainSubstrByWidth(message,301),left+158,top+194,GOLD);
        g.drawCenteredString(font,active?"仅显示已加载的部队  ·  滚轮翻阅名单":hint,left+158,top+206,MINT);
    }
    @Override public boolean mouseScrolled(double x,double y,double h,double d){
        boolean right=!active&&x-left>210;
        int n=Math.max(0,Math.min(list(right).size()-5,(right?sb:sa)-(int)Math.signum(d)));
        if(right)sb=n;else sa=n;return true;
    }
    @Override public boolean mouseClicked(double x,double y,int key){
        if(key!=0||wait>0)return false;
        int u=(int)x-left,v=(int)y-top;expires=0;
        if(v>=5&&v<=23){
            if(u>=62&&u<183){active=u>=115;a=b=sa=sb=0;}
            if(u>=259&&u<309)send(0);
        }
        if(v>=46&&v<166){
            int i=(v-46)/24;
            if(u>=6&&u<101&&sa+i<list(false).size())a=sa+i;
            if(!active&&u>=215&&u<310&&sb+i<list(true).size())b=sb+i;
        }
        if(u>=6&&u<101&&v>=169&&v<186)send(view.state().getInt("Staff")>0?4:view.state().getBoolean("Ready")?3:6);
        if(u>=106&&u<210&&v>=169&&v<186&&reason().isEmpty())send(active?2:1);
        return true;
    }
    void send(int op){
        var m=choice(false);var u=choice(true);var none=new UUID(0,0);
        boolean pair=op==1||op==2;
        if(pair&&(!m.hasUUID("UUID")||!u.hasUUID("UUID")))return;
        if(op!=5)wait=35;
        PacketDistributor.sendToServer(new StablePacket(view.pos(),op,!pair?none:u.getUUID("UUID"),!pair?none:m.getUUID("UUID")));
    }
}
