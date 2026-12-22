package com.dsh.awr.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.stream.Stream;

/** Keep the original POI stream and skip only the additional empty block scan in AC 2.0.10. */
@Pseudo
@Mixin(targets="com.github.alexmodguy.alexscaves.server.entity.util.MagnetUtil",remap=false)
abstract class MagnetScanMixin {
    @Unique private static Boolean awr$compatible;
    @Unique private static boolean awr$possible(BlockState state) {
        var key=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return key.getNamespace().equals("alexscaves") && key.getPath().contains("neodymium");
    }

    @Inject(method={"getNearbyAttractingMagnets","getNearbyRepellingMagnets"},
        at=@At(value="NEW",target="java/util/ArrayList"),cancellable=true,
        locals=LocalCapture.CAPTURE_FAILSOFT,require=0,remap=false)
    private static void awr$emptyScan(BlockPos p, ServerLevel level, int r,
            CallbackInfoReturnable<Stream<BlockPos>> cir, PoiManager manager, Stream<BlockPos> pois) {
        if(awr$compatible==null)awr$compatible=ModList.get().getModContainerById("alexscaves")
            .map(m->"2.0.10".equals(m.getModInfo().getVersion().toString())).orElse(false);
        if(!awr$compatible||r!=5||!level.getServer().isSameThread())return;
        int bottom=Math.max(0,level.getSectionIndex(p.getY()-r));
        int top=Math.min(level.getSectionsCount()-1,level.getSectionIndex(p.getY()+r));
        for(int x=(p.getX()-r)>>4;x<=(p.getX()+r)>>4;x++)
            for(int z=(p.getZ()-r)>>4;z<=(p.getZ()+r)>>4;z++){
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if(chunk==null)return;
                for(int y=bottom;y<=top;y++){
                    var section=chunk.getSection(y);
                    if(!section.hasOnlyAir() && section.maybeHas(MagnetScanMixin::awr$possible))return;
                }
            }
        cir.setReturnValue(pois.distinct());
    }
}