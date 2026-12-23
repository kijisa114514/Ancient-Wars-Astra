package com.dsh.awr.building;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import com.dsh.awr.worksite.AwrWorksiteBlockEntity;
import com.dsh.awr.registry.AwrBlocks;

public final class Blueprint {
    static final String[] IDS="field paddy trellis melons berries fungi stalks special forestry pasture fishery depot foundry stable druid_hut druid_grove airfield foundry_wide".split(" ");
    static final String[] NAMES="通用耕地 浅水稻田 攀藤绳架田 瓜垄田 浆果园 菌菇棚 高秆作物圃 特种试种圃 轮伐林场 混养牧场 池塘渔场 周转仓库 铸造车间 马厩 德鲁伊小屋 德鲁伊小屋 机场 铸造车间".split(" ");
    public static int index(Block b){
        if(b==AwrBlocks.WAREHOUSE_CONTROL.get())return 11;
        if(!(b instanceof com.dsh.awr.worksite.AwrWorksiteBlock))return -1;
        return switch(AwrWorksiteBlockEntity.kindOf(b)){
            case CROP_FARM->0; case TREE_FARM->8; case ANIMAL_PEN->9; case FISH_FARM->10; case FOUNDRY->17;case STABLE->13;case DRUID_HUT->15;case AIRFIELD->16; default->-1;
        };
    }
    public static String name(int index){return NAMES[index];}
    public record Cell(BlockPos offset,BlockState state){}
    public final List<Cell> cells=new ArrayList<>();
    public final int index,radius,halfX,halfZ;
    public final Rotation rot;
    public final BlockPos min,max,center;
    public String title(){return NAMES[index]+(index==15?" · 古橡":index==12||index==17?" · 铜石":" · 石构");}
    private static final Map<Integer,Blueprint> cache=new HashMap<>();
    public static synchronized Blueprint get(Level level,int i,Rotation rot){
        return get(level,i,rot,false);
    }
    static synchronized Blueprint get(Level level,int i,Rotation rot,boolean legacy){
        return cache.computeIfAbsent((legacy?1024:0)+i*4+rot.ordinal(),k->new Blueprint(level,i,rot,legacy));
    }
    public static Rotation rotation(Direction dir){
        return switch(dir){case EAST->Rotation.CLOCKWISE_90;case SOUTH->Rotation.CLOCKWISE_180;case WEST->Rotation.COUNTERCLOCKWISE_90;default->Rotation.NONE;};
    }
    private Blueprint(Level l,int i,Rotation r,boolean legacy){
        index=i;rot=r;
        try(var in=Blueprint.class.getResourceAsStream("/assets/awr/build5"+(legacy?"_legacy":"")+"/"+IDS[i]+".nbt")){
            var tag=NbtIo.readCompressed(Objects.requireNonNull(in),NbtAccounter.create(2_000_000));
            int x=tag.getList("size",3).getInt(0)/2,z=tag.getList("size",3).getInt(2)/2;
            radius=Math.max(x,z);
            boolean sideways=r==Rotation.CLOCKWISE_90||r==Rotation.COUNTERCLOCKWISE_90;
            halfX=sideways?z:x;halfZ=sideways?x:z;
            var states=new ArrayList<BlockState>();
            var lookup=l.registryAccess().lookupOrThrow(Registries.BLOCK);
            for(var t:tag.getList("palette",10)) states.add(NbtUtils.readBlockState(lookup,(CompoundTag)t).rotate(r));
            var blocks=tag.getList("blocks",10);
            BlockPos anchor=null; int[] bounds=null;
            for(var t:blocks){
                var b=(CompoundTag)t;
                if(b.getCompound("nbt").contains("PlotOffset")){
                    anchor=pos(b);bounds=b.getCompound("nbt").getIntArray("PlotOffset");break;
                }
            }
            center=new BlockPos(x-anchor.getX(),0,tag.getList("size",3).getInt(2)/2-anchor.getZ()).rotate(r);
            var a=new BlockPos(bounds[0],bounds[1],bounds[2]).rotate(r);
            var b=new BlockPos(bounds[3],bounds[4],bounds[5]).rotate(r);
            min=BlockPos.min(a,b);max=BlockPos.max(a,b);
            for(var t:blocks){
                var v=(CompoundTag)t;
                var d=pos(v).subtract(anchor).rotate(r);
                cells.add(new Cell(d,states.get(v.getInt("state"))));
            }
            Connections.preview(cells);
        }catch(Exception ex){throw new IllegalStateException("Invalid template "+IDS[i],ex);}
    }
    static BlockPos pos(CompoundTag b){var t=b.getList("pos",3);return new BlockPos(t.getInt(0),t.getInt(1),t.getInt(2));}
}

