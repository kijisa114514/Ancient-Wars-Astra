package com.dsh.awr.item;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class NpcGun extends Item {
    public final boolean rocket;
    public NpcGun(boolean rocket){super(new Item.Properties().stacksTo(1));this.rocket=rocket;}
    public int cycle(){return rocket?100:48;}
    public int aim(){return rocket?22:12;}
    @Override public void appendHoverText(ItemStack s,TooltipContext ctx,List<Component> lines,TooltipFlag flag){
        lines.add(Component.literal("亲卫装备 · 放入主手槽").withStyle(net.minecraft.ChatFormatting.GOLD));
        lines.add(Component.literal(rocket?"爆炸半径 3 格 · 最短射距 6 格 · 不破坏地形":"单发步枪 · 每 2.4 秒一发").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
