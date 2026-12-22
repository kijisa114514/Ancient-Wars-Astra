package com.dsh.awr.client;

import com.dsh.awr.worksite.AwrWorksiteMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 工作方块界面：上面是产物库存，下面是范围按钮。 */
public class AwrWorksiteScreen extends AbstractContainerScreen<AwrWorksiteMenu> {

    private static final int SIDE=181;
    public AwrWorksiteScreen(AwrWorksiteMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);imageWidth=300;imageHeight=218;
    }
    private String kind(){
        var site=minecraft.level.getBlockEntity(menu.pos());
        return site instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity s?s.kind().name():"";
    }
    private void btn(int id,String label,int x,int y,int w){
        addRenderableWidget(Button.builder(Component.literal(label),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
            .bounds(leftPos+x,topPos+y,w,15).build());
    }
    private final java.util.Map<Integer,Button> actions=new java.util.HashMap<>();
    private void toggle(int id,int y){
        actions.put(id,addRenderableWidget(Button.builder(Component.empty(),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
            .bounds(leftPos+SIDE,topPos+y,110,16).build()));
    }
    @Override protected void init(){
        super.init();actions.clear();
        if(kind().equals("CROP_FARM")){btn(19,"<",181,118,17);btn(20,">",274,118,17);}
        if(kind().equals("FISH_FARM")){toggle(10,110);toggle(11,130);}
        if(kind().equals("ANIMAL_PEN")){
            btn(17,"<",181,105,17);btn(18,">",274,105,17);
            btn(15,"-",181,124,17);btn(16,"+",274,124,17);
            for(int i=0;i<3;i++)toggle(12+i,145+18*i);
        }
        for(int i=0;i<6;i++)btn(i,"XYZ".substring(i/2,i/2+1)+(i%2==0?"-":"+"),181+37*(i/2),49+16*(i%2),35);
        btn(6,"重置范围",181,82,110);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        String[] labels={"钓鱼与渔获","采集墨囊","剪毛","繁殖","超额屠宰"};
        actions.forEach((id,b)->b.setMessage(Component.literal((menu.enabled(1<<(id-10))?"§a● §f":"§7○ ")+labels[id-10])));
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
    }
    @Override protected void renderBg(GuiGraphics g,float t,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x-1,y-1,x+301,y+219,0xFFD0AA65);
        g.fill(x,y,x+300,y+218,0xFF193432);
        g.fill(x+174,y+3,x+297,y+215,0xFF122825);
        for(var slot:menu.slots){
            int a=x+slot.x,b=y+slot.y;
            g.fill(a-1,b-1,a+17,b+17,0xFF091A19);
            g.fill(a,b,a+16,b+16,slot.y<120?(slot.y>=85?0xFF566B42:0xFF526962):0xFF455454);
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        int cream=0xFFF2C6,gold=0xE7B765;
        g.drawString(font,title,8,6,gold,false);
        g.drawString(font,"产品",138,6,cream,false);
        g.drawString(font,playerInventoryTitle,8,123,cream,false);
        g.drawString(font,"在岗 "+menu.workers()+" / "+com.dsh.awr.AwrConfig.WORKSITE_MAX_WORKERS.get()+"   产出 "+menu.produced(),SIDE,9,cream,false);
        g.drawString(font,"工作范围  X · Z · Y",SIDE,23,gold,false);
        g.drawString(font,menu.sizeX()+" × "+menu.sizeZ()+" × "+menu.sizeY(),SIDE,36,cream,false);
        switch(kind()){
            case "CROP_FARM" -> {
                g.drawString(font,"留种区  ·  信使不取",8,73,gold,false);
                var modes=com.dsh.awr.worksite.AwrWorksiteBlockEntity.Planting.values();
                int n=Math.clamp(menu.value(10),0,modes.length-1);
                g.drawString(font,Component.translatable("gui.awr.planting.title"),SIDE,104,gold,false);
                g.drawCenteredString(font,Component.translatable(modes[n].label()),236,122,cream);
                g.drawString(font,Component.translatable("gui.awr.planting.note"),SIDE,141,0xB3D2B8,false);
                g.drawString(font,"按种植格数留种",SIDE,169,cream,false);
                g.drawString(font,"余量转入产品区",SIDE,183,cream,false);
            }
            case "ANIMAL_PEN" -> {
                var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.byId(menu.value(8));
                String name=menu.value(8)<0||type==null?"全部物种":type.getDescription().getString();
                g.drawCenteredString(font,font.plainSubstrByWidth(name,72),236,109,cream);
                g.drawCenteredString(font,(menu.value(8)<0?"默认 ":"上限 ")+menu.value(7)+" 只",236,128,cream);
                g.drawString(font,"范围内 "+menu.value(9)+" 只",8,85,cream,false);
                g.drawString(font,"按物种记忆上限",8,100,gold,false);
            }
            case "FISH_FARM" -> g.drawString(font,"两项均关闭时暂停生产",8,85,cream,false);
        }
    }
}
