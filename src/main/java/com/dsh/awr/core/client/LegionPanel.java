package com.dsh.awr.core.client;

import com.dsh.awr.client.ClientRoster;
import com.dsh.awr.core.*;
import com.dsh.awr.network.KitPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static com.dsh.awr.core.Outfits.NONE;

final class LegionPanel {
    static final int GOLD=0xFFE7BE79,TEXT=0xFFF8E8C3,MINT=0xFFABE0C7,ROWS=7;
    final KingdomCoreMenu menu;
    final Legion book;
    final Font font;
    final int x,y;
    final EditBox name;
    UUID selected=NONE;
    String pending;
    boolean confirming;
    int left,right,filter;
    final String[] filters={"全部","未编组","本队"};
    final List<UUID> groups=new ArrayList<>();
    final List<ClientRoster.Npc> units=new ArrayList<>();

    LegionPanel(KingdomCoreMenu menu,Font font,int x,int y){
        this.menu=menu;this.font=font;this.x=x;this.y=y;book=menu.legion;
        name=new EditBox(font,x+57,y+27,119,15,Component.literal("小队名称"));
        name.setMaxLength(12);
        name.setHint(Component.literal("输入小队名称"));
    }
    void send(int op,UUID id,UUID npc){
        menu.kitUntil=0;
        PacketDistributor.sendToServer(new KitPacket(menu.corePos(),op,id,npc,name.getValue(),false,false,new byte[0]));
    }
    void label(GuiGraphics g,String s,int a,int b,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(s,w),x+a,y+b,color,false);
    }
    void button(GuiGraphics g,String s,int a,int b,int w,boolean active,boolean hot){
        g.fill(x+a,y+b,x+a+w,y+b+15,active?0xFF883C35:hot?0xFF45726A:0xFF305452);
        g.fill(x+a,y+b,x+a+w,y+b+1,GOLD);
        label(g,s,a+(w-font.width(s))/2,b+4,w,TEXT);
    }
    void scroll(double mx,double delta){
        int step=(int)Math.signum(delta);
        if(mx<147)left=Math.max(0,left-step);else right=Math.max(0,right-step);
    }
    void select(UUID id){
        selected=id;right=0;confirming=false;
        name.setValue(book.squads.getOrDefault(id,""));
    }
    void draw(GuiGraphics g,int mx,int my){
        if(!book.synced){label(g,"等待领主的军团数据",60,60,242,GOLD);return;}
        groups.clear();groups.addAll(book.squads.keySet());
        if(pending!=null){
            int i=groups.size()-1;
            if(i>=0&&pending.equals(book.squads.get(groups.get(i)))){
                select(groups.get(i));left=Math.max(0,i-ROWS+1);
            }
            if(menu.kitUntil>0)pending=null;
        }
        if(!groups.isEmpty()&&!groups.contains(selected)){
            if(!selected.equals(NONE))select(groups.getFirst());else selected=groups.getFirst();confirming=false;
        }else if(groups.isEmpty()&&!selected.equals(NONE))select(NONE);
        button(g,"新建",180,27,41,false,my>=27&&my<42&&mx>=180&&mx<221);
        button(g,"改名",224,27,41,false,my>=27&&my<42&&mx>=224&&mx<265);
        button(g,confirming?"确认":"解散",268,27,46,confirming,my>=27&&my<42&&mx>=268&&mx<314);
        var counts=new HashMap<UUID,Integer>();
        units.clear();
        for(var n:ClientRoster.npcs(menu.corePos())){
            UUID group=book.members.get(n.id());
            if(group==null)continue;
            counts.merge(group,1,Integer::sum);
            if(filter==0||filter==1&&group.equals(NONE)||filter==2&&!selected.equals(NONE)&&group.equals(selected))units.add(n);
        }
        left=Math.clamp(left,0,Math.max(0,groups.size()-ROWS));
        right=Math.clamp(right,0,Math.max(0,units.size()-ROWS));
        label(g,"小队 "+groups.size(),59,49,80,GOLD);
        label(g,"领内 "+book.members.size()+"  待编 "+counts.getOrDefault(NONE,0),149,49,114,GOLD);
        button(g,filters[filter]+" ›",263,45,51,false,mx>=263&&my>=45&&my<60);
        String detail=null;
        for(int i=0;i<ROWS;i++){
            int b=62+15*i;
            boolean over=my>=b&&my<b+14;
            if(i+left<groups.size()){
                var id=groups.get(i+left);
                boolean hot=over&&mx>=56&&mx<145;
                g.fill(x+56,y+b,x+145,y+b+14,id.equals(selected)?0xFF813B34:hot?0xFF376960:0xFF203D3B);
                label(g,book.squads.get(id),59,b+3,62,TEXT);
                String count=""+counts.getOrDefault(id,0);
                label(g,count,141-font.width(count),b+3,22,GOLD);
                if(hot)detail=book.squads.get(id)+" · 领内 "+count+" 人";
            }
            if(i+right>=units.size())continue;
            var n=units.get(i+right);
            var id=book.members.get(n.id());
            boolean hot=over&&mx>=148&&mx<314;
            boolean member=!id.equals(NONE)&&id.equals(selected);
            g.fill(x+148,y+b,x+314,y+b+14,hot?0xFF416C63:member?0xFF29534B:0xFF112828);
            var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(book.weapons.get(n.id()))).getDefaultInstance();
            if(!item.isEmpty()){
                g.pose().pushPose();g.pose().translate(x+149,y+b+1,0);g.pose().scale(.75f,.75f,1);
                g.renderItem(item,0,0);g.pose().popPose();
            }
            String who=(n.kind().equals("combat_druid")?"德":n.kind().equals("cavalry")?"骑":"步")+" "+n.id().toString().substring(0,4);
            label(g,who,164,b+3,46,TEXT);
            label(g,n.hp()+"/"+n.maxHp(),211,b+3,41,n.hp()*2<n.maxHp()?0xFFFF9385:MINT);
            label(g,book.squads.getOrDefault(id,"未编组"),255,b+3,58,member?GOLD:MINT);
            if(hot)detail=n.name()+"  "+n.x()+", "+n.y()+", "+n.z()+"  "+book.squads.getOrDefault(id,"未编组");
        }
        if(groups.isEmpty())label(g,"请先新建小队",59,68,84,MINT);
        if(units.isEmpty())label(g,"暂无符合条件的士兵",157,68,154,MINT);
        var level=Minecraft.getInstance().level;
        String hint=confirming?"再次点击确认解散，士兵和装备保留":level.getGameTime()<menu.kitUntil?menu.kitMessage:
            detail!=null?detail:"选小队后左键编入或调队，右键移出";
        label(g,hint,57,171,255,GOLD);
        button(g,"军令",270,180,44,false,mx>=270&&my>=180);
        label(g,"滚轮翻页   当前列表 "+(units.isEmpty()?0:right+1)+"–"+Math.min(right+ROWS,units.size())+" / "+units.size(),57,184,255,MINT);
    }
    void click(int a,int b,int button){
        boolean confirm=confirming;confirming=false;
        if(!book.synced)return;
        if(button==0&&a>=270&&a<314&&b>=180&&b<195){
            com.dsh.awr.network.FlagPacket.send(1,menu.corePos(),selected,"");return;
        }
        if(button==0&&b>=27&&b<42){
            if(a>=180&&a<221){
                String s=name.getValue().strip();
                if(!book.squads.containsValue(s))pending=s;
                send(Legion.CREATE,NONE,NONE);
            }else if(a>=224&&a<265&&!selected.equals(NONE))send(Legion.RENAME,selected,NONE);
            else if(a>=268&&a<314&&!selected.equals(NONE)){
                if(confirm)send(Legion.DISBAND,selected,NONE);else confirming=true;
            }
            return;
        }
        if(button==0&&a>=263&&a<314&&b>=45&&b<60){filter=(filter+1)%3;right=0;return;}
        if(b<62||b>=62+ROWS*15||(b-62)%15==14)return;
        int i=(b-62)/15;
        if(button==0&&a>=56&&a<145&&i+left<groups.size())select(groups.get(i+left));
        if(a>=148&&a<314&&i+right<units.size()&&!selected.equals(NONE)&&(button==0||button==1))
            send(Legion.ASSIGN,button==0?selected:NONE,units.get(i+right).id());
    }
}