package com.dsh.awr.item;

import com.dsh.awr.territory.TerritoryManager;
import com.dsh.awr.worksite.AwrWorksiteBlockEntity;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.nbt.CompoundTag;
import java.util.List;

public class GarrisonOrder extends Item {
    public GarrisonOrder(){super(new Properties().stacksTo(1));}
    public static CompoundTag data(ItemStack s){
        return s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    }
    public static String label(ItemStack s){
        var d=data(s);
        return d.contains("Target")?BlockPos.of(d.getLong("Target")).toShortString():"尚未标记地点";
    }
    @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag flag){
        lines.add(Component.literal("驻扎点  "+label(s)));
        lines.add(Component.literal("右键领地地面标记，交至本领地铸造车间"));
    }
    @Override public InteractionResult useOn(UseOnContext c){
        var l=c.getLevel();var p=c.getPlayer();var hit=c.getClickedPos();
        if(p==null||l.getBlockEntity(hit) instanceof AwrWorksiteBlockEntity)return InteractionResult.PASS;
        if(!(l instanceof ServerLevel level))return InteractionResult.SUCCESS;
        var pos=hit.above();
        var claim=TerritoryManager.get(level).claimContaining(pos).orElse(null);
        if(claim==null||!claim.owner().equals(p.getUUID())){
            p.displayClientMessage(Component.literal("只能在自己的领地标记驻扎点"),true);
            return InteractionResult.FAIL;
        }
        if(!solid(level,pos)){
            p.displayClientMessage(Component.literal("请标记干燥、坚实的空地"),true);
            return InteractionResult.FAIL;
        }
        CustomData.update(DataComponents.CUSTOM_DATA,c.getItemInHand(),d->{
            d.putLong("Target",pos.asLong());d.putLong("Core",claim.corePos().asLong());
            d.putUUID("Issuer",p.getUUID());d.putString("World",level.dimension().location().toString());
        });
        p.displayClientMessage(Component.literal("已标记驻扎点  "+pos.toShortString()),true);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,pos.getX()+.5,pos.getY()+.25,pos.getZ()+.5,14,.3,.15,.3,0);
        return InteractionResult.CONSUME;
    }
    public static boolean solid(ServerLevel level,BlockPos pos){
        return level.isInWorldBounds(pos)&&level.getWorldBorder().isWithinBounds(pos)&&level.hasChunkAt(pos)
            &&level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
            &&level.getFluidState(pos).isEmpty()&&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();
    }
}
