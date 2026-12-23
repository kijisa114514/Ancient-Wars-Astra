package com.dsh.awr.client;
import com.dsh.awr.worksite.*;
import com.dsh.awr.entity.SiegeEngine.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public class FoundryScreen extends AbstractContainerScreen<AwrWorksiteMenu> {
    private final AssemblyRenderer view=new AssemblyRenderer();
    private final ItemStack[] icons=Foundry.CATALOG.stream().map(t->new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(t.iconId)))).toArray(ItemStack[]::new);
    private final ItemStack[] materials={new ItemStack(Items.IRON_INGOT),new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COAL),new ItemStack(Items.OAK_LOG)};
    private final String[] names={"铁锭","铜锭","煤炭","原木"};
    private int selected,chosen=-1;
    private boolean yard;
    private Button switchView,category,prev,next;
    private final Button[] docks=new Button[3];
    private int dock=-1;
    private boolean plane(){return selected==Foundry.PLANE;}
    private boolean shipping(){return dispatch()&&chosen>=0&&plane();}
    private void click(int id){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private void submit(){
        if(shipping()){
            if(dock>=0)net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.dsh.awr.network.AirPacket(menu.destination(),10,chosen*3+dock));
        }else click(dispatch()?(marked()?80:83)+chosen:busy()?23:plane()?Foundry.BUILD_PLANE:40+selected);
    }
    private boolean marked(){return !menu.paper().isEmpty();}
    private boolean dispatch(){return yard||marked();}
    private int option(int i){return menu.bayType(i);}
    private static final String[] BAYS={"中","左","右"};
    private boolean drag;
    private Button order;
    private boolean busy(){return menu.value(13)>0;}
    private int mode(){return Math.clamp(menu.value(11),0,Foundry.PLANE);}
    private static String label(Type t){
        if(t==null)return "红隼橡木双翼机";
        return Component.translatable("item.awr."+t.id).getString().replace("黄铜工坊 · ","").replace(" Ⅰ","");
    }
    public FoundryScreen(AwrWorksiteMenu m,Inventory inv,Component title){
        super(m,inv,title);imageWidth=320;imageHeight=236;
    }
    protected void init(){
        super.init();
        category=addRenderableWidget(Button.builder(Component.literal("飞机"),b->selected=plane()?0:Foundry.PLANE)
            .bounds(leftPos+150,topPos+3,51,15).build());
        prev=addRenderableWidget(Button.builder(Component.literal("<"),b->{dock=-1;click(90);}).bounds(leftPos+151,topPos+20,18,15).build());
        next=addRenderableWidget(Button.builder(Component.literal(">"),b->{dock=-1;click(91);}).bounds(leftPos+293,topPos+20,18,15).build());
        for(int i=0;i<3;i++){
            int k=i;docks[i]=addRenderableWidget(Button.builder(Component.literal("机库"),b->dock=k)
                .bounds(leftPos+151+i*54,topPos+52,52,19).build());
        }
        switchView=addRenderableWidget(Button.builder(Component.literal("车位调度"),b->{
            yard=!yard;chosen=-1;dock=-1;
        }).bounds(leftPos+204,topPos+3,58,15).build());
        order=addRenderableWidget(Button.builder(Component.literal("确认建造"),b->submit())
            .bounds(leftPos+8,topPos+209,132,20).build());
    }
    private int hit(int x,int y){
        if(plane())return -1;
        int n=(x-150)/18+9*((y-19)/18);
        return x>=150&&x<312&&y>=19&&y<73&&n<icons.length?n:-1;
    }
    public boolean mouseClicked(double mx,double my,int button){
        int x=(int)mx-leftPos,y=(int)my-topPos;
        if(button==0){
            if(dispatch()&&x>=8&&x<140&&y>=124&&y<178){
                int i=(y-124)/18;
                if(option(i)>=0){chosen=i;selected=option(i);dock=-1;}
                return true;
            }
            int n=hit(x,y);
            if(n>=0&&!dispatch()){selected=n;return true;}
            if(x>=7&&x<141&&y>=22&&y<122){drag=true;return true;}
        }
        return super.mouseClicked(mx,my,button);
    }
    public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(drag){view.turn(dx,dy);return true;}
        return super.mouseDragged(x,y,b,dx,dy);
    }
    public boolean mouseReleased(double x,double y,int b){drag=false;return super.mouseReleased(x,y,b);}
    protected void renderBg(GuiGraphics g,float pt,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x-1,y-1,x+321,y+237,0xffc68455);
        g.fill(x,y,x+320,y+236,0xff172a29);g.fill(x+145,y+2,x+318,y+234,0xff101f20);
        if(shipping())g.fill(x+150,y+19,x+312,y+72,0xff223b38);
        g.fillGradient(x+7,y+21,x+141,y+122,0xff345253,0xff1d3536);
        for(var s:menu.slots){
            g.fill(x+s.x-1,y+s.y-1,x+s.x+17,y+s.y+17,0xff112121);
            g.fill(x+s.x,y+s.y,x+s.x+16,y+s.y+16,s.y<145?0xff675849:0xff465954);
        }
    }
    protected void renderLabels(GuiGraphics g,int mx,int my){
        int gold=0xffc38e,cream=0xe3eee7,green=0x9bd8b3;
        var t=plane()?null:Foundry.CATALOG.get(selected);
        var bill=plane()?Foundry.AIRFRAME:Foundry.bill(t);
        if(dispatch()&&chosen<0){
            g.drawCenteredString(font,"待部署工程器",74,7,gold);
            g.drawCenteredString(font,"↓ 选择下方车位",74,65,cream);
        }else{
            g.drawCenteredString(font,font.plainSubstrByWidth(label(t),132),74,7,gold);
            view.show(g,t,7,21,134,101);
        }
        if(dispatch()){
            for(int i=0;i<3;i++){
                int y=124+18*i,idx=option(i);
                g.fill(8,y,140,y+17,chosen==i?0xff79523c:0xff223b38);
                String name=idx<0?"无可用工程器":label(idx==Foundry.PLANE?null:Foundry.CATALOG.get(idx));
                g.drawString(font,BAYS[i]+"位  "+font.plainSubstrByWidth(name,104),11,y+4,idx<0?0x839896:chosen==i?gold:cream,false);
            }
            g.drawString(font,shipping()?"飞机直送":marked()?"驻扎命令":"直接出库",8,180,gold,false);
            g.drawString(font,shipping()?(menu.value(14)==8?"受阻，请检查机库净空":"无需技师和驻扎令"):chosen<0?"选择待部署车位":(t.mobile?"技师驾驶":"板车牵引")+(marked()?" · 提交耗令":" · 无需命令"),8,193,green,false);
        }else{
        g.drawString(font,"建造消耗",8,126,gold,false);
        g.drawString(font,bill.cycles()+" 工序",88,126,cream,false);
        int[] cost={bill.iron(),bill.copper(),bill.coal(),bill.timber()};
        for(int i=0;i<4;i++){
            int a=7+(i%2)*68,b=138+(i/2)*18,n=0;
            for(int s=0;s<27;s++){
                var st=menu.getSlot(s).getItem();
                if(i==3?st.is(net.minecraft.tags.ItemTags.LOGS):st.is(materials[i].getItem()))n+=st.getCount();
            }
            g.fill(a,b,a+66,b+17,0xff223b38);g.renderItem(materials[i],a,b);
            g.drawString(font,names[i]+" "+cost[i],a+18,b+4,n>=cost[i]?green:0xffad86,false);
        }
        }
        if(shipping()){
            g.drawString(font,"选机场",151,7,gold,false);
            if(menu.value(20)==0){
                g.drawCenteredString(font,"未找到可用机场",231,29,gold);
                g.drawCenteredString(font,"请加载本领地已建成的机场",231,47,cream);
            }else{
                g.drawCenteredString(font,"机场 "+(menu.value(21)+1)+" / "+menu.value(20),231,23,gold);
                g.drawCenteredString(font,menu.destination().toShortString(),231,39,cream);
            }
        }else if(dispatch()){
            g.drawString(font,marked()?"领地驻扎":"车位调度",151,7,gold,false);
            g.drawString(font,"工人 "+menu.workers(),267,7,cream,false);
            g.fill(150,19,312,72,0xff223b38);
            g.drawString(font,!marked()?"出库至车位前方 12 格起":"驻扎点  "+font.plainSubstrByWidth(com.dsh.awr.item.GarrisonOrder.label(menu.paper()),115),155,24,gold,false);
            g.drawString(font,menu.value(26)==0?"暂无技师 · 核心臣民页招募":"空闲技师 "+menu.value(26)+" · 送达后留车",155,40,cream,false);
            g.drawString(font,marked()?"确认派遣消耗一份命令":"铁镐潜行右键车辆可换岗",155,56,green,false);
        }else if(plane()){
            g.fill(150,19,312,72,0xff223b38);
            g.renderItem(new ItemStack(com.dsh.awr.AwrMod.KESTREL_ITEM.get()),154,21);
            g.drawString(font,"红隼  /  木制双翼机",176,25,gold,false);
            g.drawString(font,Math.max(menu.sizeX(),menu.sizeZ())>23?"占用一个车位，完工后留厂":"旧厂需清空三个车位",155,42,cream,false);
            g.drawString(font,"从车位调度直接送至机场",155,57,green,false);
            g.drawString(font,"在岗 "+menu.workers(),267,7,cream,false);
        }else{
        g.drawString(font,"在岗 "+menu.workers(),267,7,cream,false);
        for(int i=0;i<icons.length;i++){
            int x=150+(i%9)*18,y=19+(i/9)*18;
            g.fill(x,y,x+18,y+18,i==selected?0xfffec18b:hit(mx-leftPos,my-topPos)==i?0xff98bfaf:0xff142220);
            g.fill(x+1,y+1,x+17,y+17,i==selected?0xff79523c:0xff33504c);
            g.renderItem(icons[i],x+1,y+1);
        }
        }
        g.drawString(font,"车间原料",151,76,gold,false);
        g.drawString(font,"完工时扣料",248,76,cream,false);
        g.drawString(font,"背包",151,145,cream,false);
        if(dispatch())return;
        var actual=mode()==Foundry.PLANE?null:Foundry.CATALOG.get(mode());
        int total=actual==null?Foundry.AIRFRAME.cycles():Foundry.bill(actual).cycles();
        int bay=menu.value(15);
        String info=busy()?font.plainSubstrByWidth(label(actual),89)+" "+menu.value(12)+"/"+total:
                switch(menu.value(14)){
                    case 1->"原料不足，请先投入";
                    case 2->"无空车位或建筑受阻";
                    case 4->"整车已交付";
                    case 5->"请先派驻工人";
                    case 6->"红隼已停入车位";
                    case 7->"飞机已送至机场";
                    case 8->"请检查机场机位";
                    default->plane()?"确认后占用空车位":"点击右侧型号预览";
                };
        g.drawString(font,font.plainSubstrByWidth(info,110),8,178,cream,false);
        String phase=!busy()?"拖动模型可旋转":menu.workers()==0?"等待工人":menu.value(14)==1?"等待原料":menu.value(14)==2?"车位受阻":(bay==1?"中位":bay==2?"左侧位":"右侧位")+(actual==null?" · 机体装配中":" · 底盘装配中");
        g.drawString(font,busy()?phase:menu.value(19)>0?"车位调度 → 送机场":plane()?"拖动模型可旋转":"驻扎命令  →",8,190,green,false);
        g.fill(8,202,140,205,0xff0f1919);if(busy())g.fill(8,202,8+132*menu.value(12)/total,205,0xffdb975e);
    }
    public void render(GuiGraphics g,int x,int y,float dt){
        if(!dispatch()||chosen>=0&&option(chosen)!=selected)chosen=-1;
        if(dispatch()&&chosen<0)for(int i=0;i<3;i++)if(option(i)>=0){chosen=i;selected=option(i);break;}
        category.visible=!dispatch();category.setMessage(Component.literal(plane()?"载具":"飞机"));
        boolean show=shipping()&&menu.value(20)>0;
        prev.visible=next.visible=show;prev.active=next.active=menu.value(20)>1;
        int free=menu.value(25);
        if(!show)dock=-1;
        else if(dock<0||(free&(1<<dock))==0)dock=free==0?-1:Integer.numberOfTrailingZeros(free);
        for(int i=0;i<3;i++){
            docks[i].visible=show;docks[i].active=(free&(1<<i))!=0;
            docks[i].setMessage(Component.literal((i==dock?"✓ ":"")+(i+1)+(docks[i].active?"号库":"已占")));
        }
        switchView.visible=!marked();
        switchView.setMessage(Component.literal(yard?"返回建造":"车位调度"));
        order.active=shipping()?show&&dock>=0:!dispatch()||chosen>=0&&(!marked()||com.dsh.awr.item.GarrisonOrder.data(menu.paper()).contains("Target"));
        order.setMessage(Component.literal(shipping()?(show&&free==0?"机库已满":"传送至所选机库"):dispatch()?(marked()?"确认部署":"调出所选载具"):busy()?"取消当前订单":"确认建造"));
        super.render(g,x,y,dt);renderTooltip(g,x,y);
        int n=hit(x-leftPos,y-topPos);
        if(n>=0&&!dispatch())g.renderTooltip(font,Component.literal(label(Foundry.CATALOG.get(n))),x,y);
        if(!dispatch()&&x-leftPos>=121&&x-leftPos<139&&y-topPos>=180&&y-topPos<198)
            g.renderTooltip(font,Component.literal("放入已标记的驻扎命令，选择车位"),x,y);
        if(order.isHovered()&&busy()&&!dispatch())g.renderTooltip(font,Component.literal("取消将清空装配进度，原料保留"),x,y);
    }
}
