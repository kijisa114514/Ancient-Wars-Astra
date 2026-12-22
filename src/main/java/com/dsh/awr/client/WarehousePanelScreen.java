package com.dsh.awr.client;
import com.dsh.awr.warehouse.*;
import com.dsh.awr.network.StockRequest;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public class WarehousePanelScreen extends AbstractContainerScreen<WarehousePanelMenu>{
    private static final int X=16,Y=24,COLS=9,ROWS=5;
    private EditBox query;
    private int topRow;
    private List<ItemStack> shown=List.of();
    public WarehousePanelScreen(WarehousePanelMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=192;imageHeight=218;
    }
    @Override protected void init(){
        super.init();
        String prev=query==null?"":query.getValue();
        query=new EditBox(font,leftPos+83,topPos+5,101,13,Component.literal("检索库存"));
        query.setHint(Component.literal("名称 / @模组"));
        query.setMaxLength(80);query.setValue(prev);query.setResponder(text->topRow=0);
        addRenderableWidget(query);
    }
    private void filter(){
        var be=minecraft.level.getBlockEntity(menu.pos());
        var all=be instanceof WarehouseControlBlockEntity c?c.viewList():be instanceof WarehouseInterfaceBlockEntity t?t.stock():List.<ItemStack>of();
        String q=query.getValue().strip().toLowerCase(Locale.ROOT);
        shown=all.stream().filter(s->{
            var id=BuiltInRegistries.ITEM.getKey(s.getItem());
            return q.startsWith("@")?id.getNamespace().contains(q.substring(1)):
                id.toString().contains(q)||s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q);
        }).toList();
        topRow=Math.min(topRow,maximum());
    }
    private int maximum(){return Math.max(0,(shown.size()+COLS-1)/COLS-ROWS);}
    private int index(double mx,double my){
        double x=mx-leftPos-X+1,y=my-topPos-Y+1;
        if(x<0||y<0||x>=COLS*18||y>=ROWS*18)return -1;
        return (topRow+(int)y/18)*COLS+(int)x/18;
    }
    private void cell(GuiGraphics g,int x,int y,int color){
        g.fill(x-1,y-1,x+17,y+17,0xFF112320);g.fill(x,y,x+16,y+16,color);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x-1,y-1,x+193,y+219,0xFFCFAC65);
        g.fill(x,y,x+192,y+218,0xFF183531);
        for(var slot:menu.slots)cell(g,x+slot.x,y+slot.y,0xFF4C5955);
        int hover=index(mx,my);
        for(int i=0;i<COLS*ROWS;i++){
            int a=x+X+i%COLS*18,b=y+Y+i/COLS*18,j=topRow*COLS+i;
            cell(g,a,b,j==hover?0xFF94764E:0xFF47645F);
            if(j>=shown.size())continue;
            var stack=shown.get(j);
            g.renderItem(stack.copyWithCount(1),a,b);
            String count=Integer.toString(stack.getCount());
            float scale=Math.min(.78f,17f/font.width(count));
            g.pose().pushPose();g.pose().translate(a+16,b+16,220);g.pose().scale(scale,scale,1);
            g.drawString(font,count,-font.width(count),-8,0xFFFFFF,true);g.pose().popPose();
        }
        if(maximum()>0){
            int h=Math.max(6,90*ROWS/(maximum()+ROWS)),off=(90-h)*topRow/maximum();
            g.fill(x+181,y+23,x+185,y+113,0xFF112521);
            g.fill(x+181,y+23+off,x+185,y+23+off+h,0xFFE9BC73);
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,7,0xFFE4AC,false);
        String status=switch(menu.mode()){
            case CONTROL -> "仓库 "+menu.members()+"   完成 "+menu.doneCount()+" / "+menu.orderCount();
            case VIEWER -> "库存明细  ·  只读";
            case INTERFACE -> "左键取一组   右键取一个";
        };
        g.drawString(font,status,10,117,0xFFE7BC,false);
        String action=switch(menu.mode()){
            case CONTROL -> "C 招募  X 清理";
            case VIEWER -> "滚轮翻页";
            case INTERFACE -> "存入主手";
        };
        g.drawString(font,"匹配 "+shown.size()+" 种",10,129,0xBCE1CD,false);
        g.fill(88,127,183,139,0xFF315951);
        g.drawString(font,action,92,129,0xFFF2C6,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        filter();super.render(g,mx,my,dt);
        int i=index(mx,my);
        if(i>=0&&i<shown.size()){
            var s=shown.get(i);
            g.renderTooltip(font,s.getHoverName().copy().append("  × "+s.getCount()),mx,my);
        }else renderTooltip(g,mx,my);
    }
    private void send(int id){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(!query.isMouseOver(x,y))query.setFocused(false);
        int i=index(x,y);
        if(i>=0){
            if(i<shown.size()&&button<=1&&menu.mode()==WarehousePanelMenu.Mode.INTERFACE)
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new StockRequest(menu.containerId,BuiltInRegistries.ITEM.getKey(shown.get(i).getItem()),button==1));
            return true;
        }
        if(menu.mode()==WarehousePanelMenu.Mode.INTERFACE && x>=leftPos+88 && x<leftPos+183 && y>=topPos+127 && y<topPos+139){
            send(WarehousePanelMenu.BUTTON_DEPOSIT_HELD);return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        topRow=Math.clamp(topRow-(int)Math.signum(dy),0,maximum());return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(query.isFocused()){
            if(key==256||key==257){query.setFocused(false);return true;}
            query.keyPressed(key,scan,mods);return true;
        }
        if(menu.mode()==WarehousePanelMenu.Mode.CONTROL && (key==67||key==88)){
            send(key==67?WarehousePanelMenu.BUTTON_SUMMON_COURIER:WarehousePanelMenu.BUTTON_CLEAR_DONE);return true;
        }
        return super.keyPressed(key,scan,mods);
    }
}
