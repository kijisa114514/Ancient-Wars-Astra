package com.dsh.awr.worldgen;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.tags.BlockTags;

public final class Thornkeep {
    static final String ID="astra/thornkeep";
    private static int refuse(CommandSourceStack src,String msg){
        src.sendFailure(Component.literal(msg));return 0;
    }
    public static int place(CommandSourceStack src) {
        ServerLevel level=src.getLevel();
        BlockPos center=BlockPos.containing(src.getPosition()).north(54).below();
        StructureBB area=new StructureBB(center.offset(-48,-5,-48),center.offset(48,28,48));
        if (!WorldgenHandler.loaded(level,area)||level.isOutsideBuildHeight(area.min)
                ||level.isOutsideBuildHeight(area.max)||!level.getWorldBorder().isWithinBounds(area.min)
                ||!level.getWorldBorder().isWithinBounds(area.max))return refuse(src,"请先加载整块场地，检查高度和世界边界。");
        var data=WorldgenData.get(level);
        for(var existing:data.entriesNear(center.getX(),center.getZ(),5,true))
            if(area.intersects(existing.bb()))return refuse(src,"此位置已有结构。");
        for(int x=-48;x<=48;x++)for(int z=-48;z<=48;z++) {
            BlockPos pos=center.offset(x,0,z);
            var floor=level.getBlockState(pos);
            if(!floor.is(BlockTags.DIRT)&&!floor.is(Blocks.STONE)&&!floor.is(Blocks.SAND)
                    ||level.getHeight(Heightmap.Types.WORLD_SURFACE,pos.getX(),pos.getZ())>pos.getY()+2
                    || !level.getBlockState(pos.above()).canBeReplaced() || !level.getFluidState(pos.above()).isEmpty())
                return refuse(src,"需要 97×97 平整空地，受阻位置 "+pos.toShortString());
            int r=Math.max(Math.abs(x),Math.abs(z));
            if(r>=35&&r<=42)for(int i=1;i<=5;i++){
                var under=level.getBlockState(pos.below(i));
                if(!(under.is(BlockTags.DIRT)||under.is(Blocks.STONE)||under.is(Blocks.SAND)||under.is(Blocks.GRAVEL)
                        ||under.is(Blocks.DEEPSLATE)||under.is(Blocks.BEDROCK)&&i>=5))
                    return refuse(src,"壕沟下有非自然地层或空洞 "+pos.below(i).toShortString());
            }
        }
        if(WorldgenIndex.byId(ID)==null || level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse("awr:"+ID)).isEmpty())
            return refuse(src,"缺少要塞模板。");
        data.addStructure(area,ID,25);
        data.addProtectedRegion(area);
        data.builds.add(new StructureBuild(ID,area,0,"minecraft:plains"));
        data.setDirty();
        src.sendSuccess(()->Component.literal("荆冠要塞已进入施工队列，中心 "+center.toShortString()+"，请保持区块加载。"),true);
        return 1;
    }
}