package com.dsh.awr.client;

import com.dsh.awr.network.DruidPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static com.dsh.awr.core.Outfits.NONE;

public final class DruidScreen extends Screen {
    private static final int GOLD=0xffebc47a,TEXT=0xffffebc8,MINT=0xffa5e6bc;
    private DruidPacket.Data view;
    private int x,y,ticks,until;
    private final int[] offsets=new int[3];
    private UUID selected=NONE,focus=NONE;
    private String message="";
    private DruidScreen(DruidPacket.Data d){super(Component.literal("德鲁伊小屋"));update(d);}
    protected void init(){x=(width-316)/2;y=(height-218)/2;}
    public boolean isPauseScreen(){return false;}
    public static void show(DruidPacket.Data d){
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof DruidScreen s&&s.view.pos().equals(d.pos()))s.update(d);
        else if(mc.screen==null&&d.msg().isEmpty())mc.setScreen(new DruidScreen(d));
    }
    private void update(DruidPacket.Data d){
        view=d;
        var leaders=list(0);
        if(!leaders.isEmpty()&&(leader().isEmpty()||d.msg().startsWith("德鲁伊已到岗"))){
            selected=leaders.getCompound(leaders.size()-1).getUUID("Id");offsets[0]=Math.max(0,leaders.size()-5);
        }
        if(!d.msg().equals("@")){message=d.msg();until=ticks+65;}
    }
    private CompoundTag leader(){
        for(var t:list(0))if(((CompoundTag)t).getUUID("Id").equals(selected))return (CompoundTag)t;
        return new CompoundTag();
    }
    private ListTag list(int col){
        return col==1?leader().getList("Pets",10):view.state().getList(col==0?"Leaders":"Free",10);
    }
    private void send(int action,UUID id){
        PacketDistributor.sendToServer(new DruidPacket(view.pos(),action,selected,id));
    }
    public void tick(){
        if(minecraft.player==null||!view.pos().closerToCenterThan(minecraft.player.position(),8)
            ||!minecraft.level.getBlockState(view.pos()).is(com.dsh.awr.registry.AwrBlocks.DRUID_HUT.get())){onClose();return;}
        if(++ticks%30==0)send(0,NONE);
    }
    void text(GuiGraphics g,String s,int a,int b,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(s,w),x+a,y+b,color,false);
    }
    private void preview(GuiGraphics g,CompoundTag r,int a,int mx,int my){
        if(!r.contains("Entity"))return;
        if(minecraft.level.getEntity(r.getInt("Entity")) instanceof LivingEntity m&&m.getUUID().equals(r.getUUID("Id"))){
            int size=(int)Math.min(23,42/Math.max(m.getBbWidth()*1.4,m.getBbHeight()));
            InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+a,y+25,x+a+54,y+72,Math.max(3,size),.04f,mx,my,m);
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        int a=mx-x,b=my-y;
        g.fill(0,0,width,height,0x68060808);g.fill(x,y,x+316,y+218,GOLD);
        g.fillGradient(x+1,y+1,x+315,y+217,0xff244537,0xff10221e);
        g.fill(x+3,y+3,x+313,y+21,0xff57392c);
        text(g,"德鲁伊小屋",10,8,96,GOLD);
        text(g,"每 10 秒 · 16 格内恢复 I 持续 5 秒",111,8,198,MINT);
        var druid=leader();var pet=new CompoundTag();String hint="";
        for(int col=0;col<3;col++){
            int left=6+col*102;var rows=list(col);
            int skip=offsets[col]=Math.clamp(offsets[col],0,Math.max(0,rows.size()-5));
            text(g,List.of("德鲁伊","直属宠物","附近可交接").get(col)+" "+rows.size()+(col==1?"/5":""),left+2,75,98,GOLD);
            for(int i=0;i<5;i++){
                int top=88+i*15;
                if(skip+i>=rows.size()){g.fill(x+left,y+top,x+left+99,y+top+14,0x4412231b);continue;}
                var row=rows.getCompound(skip+i);var id=row.getUUID("Id");
                boolean over=a>=left&&a<left+99&&b>=top&&b<top+14;
                boolean on=(col==0?selected:focus).equals(id);
                g.fill(x+left,y+top,x+left+99,y+top+14,on?0xff865031:over?0xff537960:0xff2e5043);
                String label=col==0?"德 "+id.toString().substring(0,4):font.plainSubstrByWidth(row.getString("Name"),42)+" "+id.toString().substring(0,3);
                String hp=!row.contains("HP")?"离线":col==0?row.getList("Pets",10).size()+"/5":""+row.getInt("HP");
                text(g,label,left+3,top+3,71,TEXT);
                text(g,hp,left+96-font.width(hp),top+3,30,row.getBoolean("Regen")?0xff6aff87:MINT);
                if(col>0&&(on||pet.isEmpty()))pet=row;
                if(over)hint=row.getString("Name")+" "+id.toString().substring(0,4)+(row.contains("HP")?"  ♥ "+row.getInt("HP")+"/"+row.getInt("Max"):"  区块未加载")+(col==0?"":col==1?"  右键解除领导":"  左键交给当前德鲁伊");
            }
        }
        preview(g,druid,6,mx,my);preview(g,pet,101,mx,my);
        if(!druid.isEmpty())text(g,druid.getBoolean("Here")?"在场":"外出",58,42,40,MINT);
        if(!pet.isEmpty()){
            text(g,pet.getString("Name"),157,33,147,TEXT);
            text(g,pet.contains("HP")?"♥ "+pet.getInt("HP")+" / "+pet.getInt("Max")+(pet.getBoolean("Regen")?"  恢复中":""):"区块未加载",157,50,149,MINT);
        }else text(g,"将驯服的战斗宠物带到附近",150,44,160,MINT);
        g.fill(x+6,y+167,x+310,y+192,0xff142b24);
        Item[] cost={Items.GOLD_INGOT,Items.EMERALD,Items.APPLE,Items.BREAD,Items.COOKED_BEEF,Items.COOKED_CHICKEN,Items.COOKED_PORKCHOP,Items.COOKED_MUTTON};
        for(int i=0;i<cost.length;i++){
            int left=10+i*26,n=i<2?4:1;var stack=new ItemStack(cost[i],n);
            g.renderItem(stack,x+left,y+171);g.renderItemDecorations(font,stack,x+left,y+171);
            if(minecraft.player.getInventory().countItem(cost[i])<n)g.fill(x+left,y+189,x+left+17,y+190,0xfff4836e);
            if(a>=left&&a<left+20&&b>=167&&b<192)hint=stack.getHoverName().getString()+" × "+n;
        }
        g.fill(x+221,y+170,x+306,y+189,a>=221&&a<306&&b>=170&&b<189?0xff91633b:0xff733c30);
        text(g,"招募德鲁伊",235,175,72,GOLD);
        text(g,ticks<until&&!message.isEmpty()?message:!hint.isEmpty()?hint:"左键选择或交接 · 右键直属宠物解除 · 滚轮翻页",8,199,302,MINT);
    }
    public boolean mouseScrolled(double mx,double my,double dx,double dy){
        int col=Math.clamp(((int)mx-x-6)/102,0,2);
        offsets[col]=Math.max(0,offsets[col]-(int)Math.signum(dy));return true;
    }
    public boolean mouseClicked(double mx,double my,int button){
        int a=(int)mx-x,b=(int)my-y;
        if(button==0&&a>=221&&a<306&&b>=170&&b<189){send(1,NONE);return true;}
        if(a<6||a>=312||b<88||b>=163)return false;
        int col=(a-6)/102,i=offsets[col]+(b-88)/15;var rows=list(col);
        if(i>=rows.size())return true;
        UUID id=rows.getCompound(i).getUUID("Id");
        if(col==0){selected=id;focus=NONE;until=0;}
        else{focus=id;if(col==2&&button==0)send(2,id);else if(col==1&&button==1)send(3,id);}
        return true;
    }
}