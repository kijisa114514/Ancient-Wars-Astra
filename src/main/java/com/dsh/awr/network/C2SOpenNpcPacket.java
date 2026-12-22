package com.dsh.awr.network;

import com.dsh.awr.core.KingdomCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;


import java.util.function.Supplier;

/**
 * 客户端 → 服务端：在「NPC 名单」里点了第 {@code index} 个人，请求打开他的背包界面。
 *
 * <p>用「序号」而不是 UUID：名单是服务端刚扫出来发下去的，同一时刻两边顺序一致；
 * 服务端收到后会重新扫一遍再按下标取，越界就忽略（防刷）。</p>
 */
public class C2SOpenNpcPacket  implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<C2SOpenNpcPacket> TYPE=new Type<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("awr","c2sopennpcpacket"));
    @Override public Type<C2SOpenNpcPacket> type(){return TYPE;}


    private final BlockPos core;
    private final int index;

    public C2SOpenNpcPacket(BlockPos core, int index) {
        this.core = core == null ? BlockPos.ZERO : core.immutable();
        this.index = index;
    }

    public static void encode(C2SOpenNpcPacket packet, FriendlyByteBuf buf) {
        buf.writeBlockPos(packet.core);
        buf.writeVarInt(packet.index);
    }

    public static C2SOpenNpcPacket decode(FriendlyByteBuf buf) {
        return new C2SOpenNpcPacket(buf.readBlockPos(), buf.readVarInt());
    }

    public static void handle(C2SOpenNpcPacket packet, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer)context.player();
            if (!(player.containerMenu instanceof com.dsh.awr.core.KingdomCoreMenu menu) || !menu.corePos().equals(packet.core) || !menu.stillValid(player)) {
                return;
            }
            if (!(player.level().getBlockEntity(packet.core) instanceof KingdomCoreBlockEntity core)) {
                return;
            }
            core.openNpcInventory(player, packet.index);
        });
        
    }
}
