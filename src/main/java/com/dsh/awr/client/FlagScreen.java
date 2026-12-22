package com.dsh.awr.client;

import com.dsh.awr.entity.FieldOrder;
import com.dsh.awr.item.CommandFlag;
import com.dsh.awr.network.FlagPacket;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static com.dsh.awr.core.Outfits.NONE;

@EventBusSubscriber(modid="awr",value=Dist.CLIENT)
public final class FlagScreen extends Screen {
    static final KeyMapping GROUP=new KeyMapping("key.awr.flag_group",GLFW.GLFW_KEY_COMMA,"key.categories.gameplay");
    static final KeyMapping MODE=new KeyMapping("key.awr.flag_mode",GLFW.GLFW_KEY_PERIOD,"key.categories.gameplay");
    static CompoundTag data=new CompoundTag();
    static net.minecraft.client.multiplayer.ClientLevel world;
    static boolean holding;
    static final int GOLD=0xffe8bd74,TEXT=0xffffebc4,GREEN=0xffa4e7ca;
    int x,y;
    int[] offset={0,0,0};
    String saved="",confirm="";
    EditBox name;
    FlagScreen(){super(Component.literal("军团 · 令旗"));}
    public boolean isPauseScreen(){return false;}
    public static void receive(FlagPacket.View v){
        var mc=Minecraft.getInstance();
        if(mc.player==null)return;
        world=mc.level;
        var updated=v.tag();
        if(!v.open()&&mc.screen instanceof FlagScreen&&data.getLong("Core")==updated.getLong("Core"))
            updated.put("Library",data.getCompound("Library"));
        data=updated;
        if(v.open()&&!(mc.screen instanceof FlagScreen)){
            if(mc.player.containerMenu instanceof com.dsh.awr.core.KingdomCoreMenu)mc.player.closeContainer();
            mc.setScreen(new FlagScreen());
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if(world!=mc.level){world=mc.level;data=new CompoundTag();holding=false;}
        boolean now=mc.player!=null&&CommandFlag.held(mc.player);
        if(now&&!holding)FlagPacket.send(10,BlockPos.ZERO,NONE,"");
        holding=now;
        while(GROUP.consumeClick())if(now&&mc.screen==null)FlagPacket.send(2,BlockPos.ZERO,NONE,"");
        while(MODE.consumeClick())if(now&&mc.screen==null)FlagPacket.send(3,BlockPos.ZERO,NONE,"");
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e){
        var mc=Minecraft.getInstance();
        if(!holding||mc.screen!=null||mc.options.hideGui)return;
        String s=GROUP.getTranslatedKeyMessage().getString()+"  "+(data.isEmpty()?"军团":data.getString("Label"))+
            "    "+MODE.getTranslatedKeyMessage().getString()+"  "+(data.getBoolean("Patrol")?"巡逻":"驻守");
        int n=data.getCompound("Draft").getLongArray("Points").length;
        if(n>0)s+=data.getBoolean("Patrol")?"  "+n+" 点 · 潜行右键结束":"  选择阵线终点";
        var g=e.getGuiGraphics();
        g.fill(4,6,14+mc.font.width(s),22,0xd4122726);
        g.drawString(mc.font,s,9,10,GOLD);
    }
    @SubscribeEvent public static void draw(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES||!holding||data.isEmpty())return;
        var mc=Minecraft.getInstance();if(mc.options.hideGui||mc.level!=world)return;
        var eye=e.getCamera().getPosition();var pose=e.getPoseStack();
        var source=mc.renderBuffers().bufferSource();var lines=source.getBuffer(RenderType.lines());
        var routes=new ArrayList<CompoundTag>();
        for(var v:data.getList("Paths",10))routes.add((CompoundTag)v);
        var draft=data.getCompound("Draft");
        if(draft.getLongArray("Points").length>0)routes.add(draft);
        for(var r:routes){
            var pts=new ArrayList<>(FieldOrder.points(r));
            boolean preview=r==draft,patrol=r.getBoolean("Patrol");
            if(preview&&mc.hitResult instanceof BlockHitResult h&&h.getType()==HitResult.Type.BLOCK)pts.add(h.getBlockPos().above());
            int rgb=preview?0xffffc64d:patrol?0xff54efee:0xff8cff74;
            for(int i=0;i<pts.size();i++){
                var a=Vec3.atBottomCenterOf(pts.get(i)).subtract(eye).add(0,.08,0);
                float red=((rgb>>16)&255)/255f,green=((rgb>>8)&255)/255f,blue=(rgb&255)/255f;
                LevelRenderer.renderLineBox(pose,lines,new AABB(a,a.add(0,.12,0)).inflate(.46,.03,.46),red,green,blue,1);
                LevelRenderer.renderLineBox(pose,lines,new AABB(a,a.add(0,i==0?1.4:.8,0)).inflate(.055),red,green,blue,1);
                if(i+1==pts.size()&&(!patrol||pts.size()<3))continue;
                var b=Vec3.atBottomCenterOf(pts.get((i+1)%pts.size())).subtract(eye).add(0,.08,0);
                var d=b.subtract(a).normalize();if(d.lengthSqr()<.1)continue;
                for(var v:List.of(a,b))lines.addVertex(pose.last(),(float)v.x,(float)v.y,(float)v.z)
                    .setColor(rgb).setNormal(pose.last(),(float)d.x,(float)d.y,(float)d.z);
            }
        }
        for(long pos:data.getLongArray("Slots")){
            var a=Vec3.atBottomCenterOf(BlockPos.of(pos)).subtract(eye);
            LevelRenderer.renderLineBox(pose,lines,new AABB(a,a.add(0,.45,0)).inflate(.28,.01,.28),.5f,1f,.3f,1);
        }
        source.endBatch(RenderType.lines());
    }
    protected void init(){
        x=(width-316)/2;y=(height-202)/2;
        name=addRenderableWidget(new EditBox(font,x+8,y+144,126,15,Component.literal("命令名称")));
        name.setHint(Component.literal("为上次命令命名"));name.setMaxLength(12);
    }
    void send(int op,UUID id,String text){FlagPacket.send(op,BlockPos.of(data.getLong("Core")),id,text);}
    List<String> names(){return data.getCompound("Library").getAllKeys().stream().sorted().toList();}
    void text(GuiGraphics g,String s,int a,int b,int w,int color){
        g.drawString(font,font.plainSubstrByWidth(s,w),x+a,y+b,color,false);
    }
    void cell(GuiGraphics g,String s,int a,int b,int w,boolean on,boolean hot){
        g.fill(x+a,y+b,x+a+w,y+b+15,on?0xff8e4038:hot?0xff45756b:0xff254744);
        text(g,s,a+3,b+4,w-5,on?GOLD:TEXT);
    }
    public void render(GuiGraphics g,int mx,int my,float pt){
        renderBackground(g,mx,my,pt);
        g.fill(x,y,x+316,y+202,GOLD);
        g.fillGradient(x+1,y+1,x+315,y+201,0xff193936,0xff0f2324);
        g.fill(x+3,y+3,x+313,y+21,0xff783432);
        text(g,"军团 · 令旗     当前 "+data.getString("Label"),8,8,230,TEXT);
        text(g,data.getBoolean("Patrol")?"巡逻":"驻守",266,8,46,GOLD);
        int a=mx-x,b=my-y;
        var groups=data.getList("Squads",10);var units=data.getList("Units",10);var keys=names();
        if(!keys.contains(saved))saved="";
        var id=data.getUUID("Target");
        for(int col=0;col<3;col++){
            int start=7+col*102,total=col==0?groups.size():col==1?units.size():keys.size();
            text(g,List.of("小队","单兵","命令库").get(col)+"  "+total,start+2,26,98,GOLD);
            int skip=offset[col]=Math.clamp(offset[col],0,Math.max(0,total-6));
            for(int i=0;i<6&&i+skip<total;i++){
                int j=i+skip,top=39+i*16;String label;boolean active;
                if(col==2){
                    String key=keys.get(j);active=key.equals(saved);
                    label=FieldOrder.label(data.getCompound("Library").getCompound(key))+" "+key;
                }else{
                    var row=(col==0?groups:units).getCompound(j);
                    active=row.getUUID("Id").equals(id);
                    label=row.getString("Name");
                    if(col==1)label+=" "+row.getString("Order");
                    if(col==0){
                        int count=0;
                        for(var u:units)if(((CompoundTag)u).getUUID("Group").equals(row.getUUID("Id")))count++;
                        label+="  "+count;
                    }
                }
                cell(g,label,start,top,98,active,a>=start&&a<start+98&&b>=top&&b<top+15);
            }
        }
        String[] actions={"保存上次","下达","删除"};
        for(int i=0;i<3;i++){
            int left=139+i*58;
            cell(g,i==2&&!confirm.isEmpty()?"确认":actions[i],left,144,55,i==1,a>=left&&a<left+55&&b>=144&&b<159);
        }
        cell(g,"取消绘制",7,165,64,false,a>=7&&a<71&&b>=165&&b<180);
        cell(g,"撤销军令",75,165,64,false,a>=75&&a<139&&b>=165&&b<180);
        var last=data.getCompound("Last");
        text(g,saved.isEmpty()?last.isEmpty()?"选择对象后按 Esc 返回":"上次 "+FieldOrder.label(last)+" · "+FieldOrder.points(last).size()+" 点":"已选 "+saved,144,169,163,GREEN);
        text(g,data.getString("Msg").isEmpty()?"滚轮翻页 · 选中小队或单兵后选择命令下达":data.getString("Msg"),9,187,298,GOLD);
        name.render(g,mx,my,pt);
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float pt){g.fill(0,0,width,height,0x55000000);}
    public boolean mouseScrolled(double mx,double my,double dx,double dy){
        int c=Math.clamp(((int)mx-x-7)/102,0,2);
        offset[c]=Math.max(0,offset[c]-(int)Math.signum(dy));return true;
    }
    public boolean mouseClicked(double mx,double my,int button){
        int a=(int)mx-x,b=(int)my-y;
        boolean yes=!confirm.isEmpty()&&confirm.equals(saved);confirm="";
        if(button==0&&a>=7&&a<309&&b>=39&&b<135){
            int col=(a-7)/102,j=(b-39)/16+offset[col];
            if(col==2){if(j<names().size())saved=names().get(j);}
            else{
                var rows=data.getList(col==0?"Squads":"Units",10);
                if(j<rows.size())send(4,rows.getCompound(j).getUUID("Id"),"");
            }
            name.setFocused(false);return true;
        }
        if(button==0&&b>=144&&b<159&&a>=139&&a<310){
            if(a<194)send(5,NONE,name.getValue());
            else if(!saved.isEmpty()&&a>=197&&a<252)send(6,NONE,saved);
            else if(a>=255&&!saved.isEmpty()){if(yes)send(7,NONE,saved);else confirm=saved;}
            return true;
        }
        if(button==0&&b>=165&&b<180&&a>=7&&a<139){send(a<73?8:9,NONE,"");return true;}
        return super.mouseClicked(mx,my,button);
    }
}