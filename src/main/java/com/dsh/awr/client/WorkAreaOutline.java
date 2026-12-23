package com.dsh.awr.client;
import com.dsh.awr.worksite.*;
import com.dsh.awr.warehouse.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;

@EventBusSubscriber(modid="awr",value=Dist.CLIENT)
public final class WorkAreaOutline {
    private static BlockPos last;
    private static long until;
    private static net.minecraft.client.multiplayer.ClientLevel previous;
    @SubscribeEvent public static void draw(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
        var mc=Minecraft.getInstance();
        if(previous!=mc.level){previous=mc.level;last=null;}
        if(mc.level==null||mc.player==null||mc.options.hideGui)return;
        BlockPos selected=mc.player.containerMenu instanceof AwrWorksiteMenu m ? m.pos()
            : mc.player.containerMenu instanceof WarehousePanelMenu depot ? depot.pos()
            : mc.hitResult instanceof BlockHitResult h && h.getType()==HitResult.Type.BLOCK?h.getBlockPos():null;
        if(selected!=null && (mc.level.getBlockEntity(selected) instanceof AwrWorksiteBlockEntity || mc.level.getBlockEntity(selected) instanceof WarehouseControlBlockEntity)){
            last=selected;until=mc.level.getGameTime()+140;
        }
        if(last==null || mc.level.getGameTime()>until || !last.closerToCenterThan(mc.player.position(),48))return;
        var block=mc.level.getBlockEntity(last);
        AABB area=block instanceof AwrWorksiteBlockEntity site?site.workArea():
            block instanceof WarehouseControlBlockEntity depot?depot.area():null;
        if(area==null)return;
        var eye=e.getCamera().getPosition();
        var box=area.move(-eye.x,-eye.y,-eye.z);
        var source=mc.renderBuffers().bufferSource();
        var lines=source.getBuffer(RenderType.lines());
        var pose=e.getPoseStack();
        LevelRenderer.renderLineBox(pose,lines,box.inflate(.012),1f,.8f,.19f,.96f);
        double y=Math.max(box.minY+.035,Math.min(box.maxY+.035,last.getY()-eye.y+.05));
        LevelRenderer.renderLineBox(pose,lines,new AABB(box.minX,y,box.minZ,box.maxX,y+.07,box.maxZ),.18f,1f,.88f,1f);
        source.endBatch(RenderType.lines());
    }
}
