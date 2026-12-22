package com.dsh.awr.client;
import com.dsh.awr.building.*;
import com.dsh.awr.AwrConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class BuildScreen extends AbstractContainerScreen<BuildMenu> {
    public BuildScreen(BuildMenu m,Inventory inv,Component title){
        super(m,inv,title);imageWidth=266;imageHeight=214;
    }
    private boolean choosing;
    private boolean editable(){return menu.d.get(136)==1;}
    private int option(int x,int y){
        return x>=6&&x<258&&y>=32&&y<108?(y-32)/19*2+(x-6)/126:-1;
    }
    private boolean heading(int x,int y){return x>=6&&x<134&&y>=2&&y<18;}
    void send(int id){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    void button(int id,String label,int x,int y,int w){
        addRenderableWidget(Button.builder(Component.literal(label),b->send(id)).bounds(leftPos+x,topPos+y,w,18).build());
    }
    protected void init(){
        super.init();
        button(0,"投入所需",6,109,60);button(1,"召唤工人",68,109,60);button(2,"招募",130,109,42);
        button(3,"复勘",174,109,40);button(4,"退料",216,109,44);
        button(6,"撤一人",218,155,44);
        if(minecraft.player.isCreative())button(5,"备齐",218,132,42);
    }
    protected void renderBg(GuiGraphics g,float f,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x-1,y-1,x+267,y+215,0xff997442);g.fill(x,y,x+266,y+214,0xff182b2b);
        for(var s:menu.slots)g.fill(x+s.x-1,y+s.y-1,x+s.x+16,y+s.y+16,0xff596964);
    }
    int hit(int x,int y){return x>=6&&x<258&&y>=32&&y<108?(y-32)/19*6+(x-6)/42:-1;}
    public boolean mouseClicked(double x,double y,int b){
        int rx=(int)x-leftPos,ry=(int)y-topPos;
        if(editable()&&b==0&&heading(rx,ry)){choosing=!choosing;return true;}
        if(choosing){
            int target=option(rx,ry);choosing=false;
            if(editable()&&b==0&&target>=0)send(40+target);
            return true;
        }
        int i=hit(rx,ry);
        if(i>=0&&i<menu.d.get(7)&&b==0){send(10+i);return true;}
        return super.mouseClicked(x,y,b);
    }
    protected void renderLabels(GuiGraphics g,int mx,int my){
        int x=mx-leftPos,y=my-topPos;var d=menu.d;
        if(!editable())choosing=false;
        if(editable()){
            g.fill(6,2,134,17,heading(x,y)?0xff587868:0xff36564c);
            g.drawString(font,"田型  "+Blueprint.name(d.get(135)-1),10,5,0xffdb91);
            g.drawString(font,choosing?"▲":"▼",120,5,0xffdb91);
        }else if(d.get(135)>0)g.drawString(font,Blueprint.name(d.get(135)-1)+(d.get(135)==16?" · 古橡":d.get(135)==18?" · 加宽车位":" · 石构"),7,6,0xffdb91);
        else g.drawString(font,title,7,6,0xffdb91);
        g.drawString(font,"补土 "+menu.num(1)+"  工人 "+d.get(11)+"/"+d.get(133),143,6,0xd9e8cf);
        String status=switch(d.get(0)){
            case 1->"请清障或检查权限 "+menu.pos.offset((short)d.get(8),(short)d.get(9),(short)d.get(10)).toShortString();
            case 2->"待投料 · 数字为缺口，点击图标投入";
            case 3->"材料齐备 · 请召唤工人";
            case 4->(d.get(134)==1?"已挖开 · 待填":"建造中")+"  "+d.get(11)+"倍  已放 "+menu.num(3)+"  余 "+menu.num(5);
            default->"勘测中";
        };
        status=switch(d.get(132)){
            case 1->"需要自己的领地，且王国核心已加载";
            case 2->"没有闲工，可在右侧招募";
            case 4->"驻场工人已达上限";
            case 3->"招募失败，请检查金锭、铁镐和六种食物";
            default->status;
        };
        if(choosing)status="开工前可更换，多余材料退回背包";
        g.drawString(font,status,7,19,d.get(0)==1||d.get(132)>0?0xff9984:0xb4e4cf);
        if(choosing){
            for(int j=0;j<8;j++){
                int a=6+j%2*126,b=32+j/2*19;
                boolean selected=d.get(135)==j+1;
                g.fill(a,b,a+125,b+18,option(x,y)==j?0xff507567:selected?0xff79552c:0xff294441);
                g.drawString(font,(selected?"✓  ":"    ")+Blueprint.name(j),a+6,b+5,selected?0xffdd91:0xd9e8cf);
            }
        }else for(int i=0;i<d.get(7);i++){
            int a=6+i%6*42,b=32+i/6*19;
            int n=Math.max(0,menu.want(i)-menu.stored(i));
            g.fill(a,b,a+41,b+18,hit(x,y)==i?0xff536962:n>0?0xff423932:0xff224c40);
            g.renderItem(new ItemStack(menu.item(i)),a+1,b+1);
            g.drawString(font,n==0?"✓":n>999?"999+":""+n,a+17,b+5,n>0?0xffca92:0x92ffb4);
        }
        g.drawString(font,"背包",10,134,0xdbc797);
        g.drawString(font,"Shift",10,154,0xc0d1c6);g.drawString(font,"投入",10,166,0xc0d1c6);
    }
    public void render(GuiGraphics g,int x,int y,float f){
        super.render(g,x,y,f);renderTooltip(g,x,y);
        if(choosing)return;
        if(editable()&&heading(x-leftPos,y-topPos))
            g.renderTooltip(font,Component.literal("选择田型 · 工人开始施工后锁定"),x,y);
        int i=hit(x-leftPos,y-topPos);
        if(i>=0&&i<menu.d.get(7))g.renderTooltip(font,Component.literal(new ItemStack(menu.item(i)).getHoverName().getString()+"  已存 "+menu.stored(i)+" / 剩余用量 "+menu.want(i)),x,y);
        if(y-topPos>=109&&y-topPos<127&&x-leftPos>=130&&x-leftPos<172)
            g.renderTooltip(font,Component.literal("优先调闲工，否则消耗 "+AwrConfig.WORKER_HIRE_GOLD.get()+" 金锭、1 铁镐、苹果、面包及熟牛鸡猪羊肉各1"),x,y);
    }
}
