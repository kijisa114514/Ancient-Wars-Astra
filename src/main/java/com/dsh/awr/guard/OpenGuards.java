package com.dsh.awr.guard;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

public record OpenGuards() implements CustomPacketPayload {
    public static final Type<OpenGuards> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","open_guards"));
    @Override public Type<OpenGuards> type(){return TYPE;}
    public static void open(ServerPlayer p){
        if(p.containerMenu!=p.inventoryMenu||!p.isAlive()||p.isSpectator())return;
        var s=GuardBook.squad(p);
        if(s==null){p.displayClientMessage(Component.literal("首次进入生存模式后解锁亲卫"),true);return;}
        p.openMenu(new SimpleMenuProvider((id,inv,owner)->new GuardMenu(id,inv,s),Component.literal("亲卫队")));
    }
}
