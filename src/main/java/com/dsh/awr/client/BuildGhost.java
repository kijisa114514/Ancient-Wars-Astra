package com.dsh.awr.client;
import com.dsh.awr.building.*;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;

@EventBusSubscriber(modid="awr",value=Dist.CLIENT)
public final class BuildGhost {
    private static String message="";
    static int held(Minecraft m){
        if(m.player==null||m.screen!=null)return -1;
        for(var hand:net.minecraft.world.InteractionHand.values()){
            if(m.player.getItemInHand(hand).getItem() instanceof BlockItem b){
                int i=Blueprint.index(b.getBlock());if(i>=0)return i;
            }
        }
        return -1;
    }
    record Tint(VertexConsumer out,boolean red) implements VertexConsumer{
        public VertexConsumer addVertex(float x,float y,float z){out.addVertex(x,y,z);return this;}
        public VertexConsumer setColor(int r,int g,int b,int a){out.setColor(red?255:r/2,red?45:Math.min(255,g+56),red?45:255,red?158:105);return this;}
        public VertexConsumer setUv(float x,float y){out.setUv(x,y);return this;}
        public VertexConsumer setUv1(int x,int y){out.setUv1(x,y);return this;}
        public VertexConsumer setUv2(int x,int y){out.setUv2(x,y);return this;}
        public VertexConsumer setNormal(float x,float y,float z){out.setNormal(x,y,z);return this;}
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e){
        var mc=Minecraft.getInstance();if(message.isEmpty()||mc.screen!=null||mc.options.hideGui)return;
        var g=e.getGuiGraphics();int x=g.guiWidth()/2,y=g.guiHeight()-69,w=mc.font.width(message)/2;
        g.fill(x-w-6,y-3,x+w+6,y+12,0xcc102726);g.drawCenteredString(mc.font,message,x,y,0xcefff4);
    }
    @SubscribeEvent public static void draw(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
        var mc=Minecraft.getInstance();message="";
        if(mc.level==null||mc.player==null||mc.screen!=null||mc.options.hideGui)return;
        if(!(mc.hitResult instanceof BlockHitResult h)||h.getType()!=HitResult.Type.BLOCK)return;
        var base=h.getBlockPos();
        int i=held(mc);
        var direction=mc.player.getDirection();
        boolean installed=mc.level.getBlockEntity(base) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity farm&&farm.previewPlan>=0&&farm.previewPlan<8;
        if(installed){
            var site=(com.dsh.awr.worksite.AwrWorksiteBlockEntity)mc.level.getBlockEntity(base);
            i=site.previewPlan;
            direction=site.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        }else{
            if(i<0||h.getDirection()!=Direction.UP)return;
            if(!mc.level.getBlockState(base).canBeReplaced())base=base.above();
        }
        var plan=Blueprint.get(mc.level,i,Blueprint.rotation(direction));
        message=plan.title()+(i<8?(installed?"  右键调整田型":"  放下后右键选田型"):"");
        if(i==10)message+="  水深 "+(-plan.min.getY())+" 格";
        var eye=e.getCamera().getPosition();var pose=e.getPoseStack();
        var src=mc.renderBuffers().bufferSource();var type=RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
        var out=src.getBuffer(type);var normal=new Tint(out,false);var red=new Tint(out,true);
        int blocked=0;
        for(var c:plan.cells){
            if(installed&&c.offset().equals(BlockPos.ZERO))continue;
            var p=base.offset(c.offset());var old=mc.level.getBlockState(p);
            boolean conflict=!BuildJob.matches(old,c.state())&&!BuildJob.clear(old,c.offset().getY());
            if(conflict)blocked++;
            // Still check buried cells for conflicts, but render the surface and a depth outline.
            if(i==10 && !conflict && c.offset().getY() < -1)continue;
            var state=c.state().is(Blocks.WATER)?Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState():c.state();
            var tint=conflict?red:normal;
            pose.pushPose();pose.translate(p.getX()-eye.x,p.getY()-eye.y+(c.offset().getY()<0?.035:0),p.getZ()-eye.z);
            mc.getBlockRenderer().renderSingleBlock(state,pose,t->tint,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        src.endBatch(type);
        var mid=base.offset(plan.center);var box=new AABB(mid).inflate(plan.halfX,0,plan.halfZ).move(-eye.x,-eye.y,-eye.z);
        var lines=src.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(pose,lines,new AABB(box.minX,box.minY+.02,box.minZ,box.maxX,box.minY+.10,box.maxZ),blocked>0?1f:.2f,blocked>0?.28f:1f,.8f,1f);
        LevelRenderer.renderLineBox(pose,lines,new AABB(base).move(-eye.x,-eye.y,-eye.z).inflate(.01),1f,.8f,.2f,1f);
        if(i==10){
            var pool=AABB.encapsulatingFullBlocks(base.offset(plan.min),base.offset(plan.max).below());
            LevelRenderer.renderLineBox(pose,lines,pool.move(-eye.x,-eye.y,-eye.z),.19f,.75f,1f,1f);
        }
        src.endBatch(RenderType.lines());
        if(blocked>0)message+="  §c受阻 "+blocked;
    }
}
