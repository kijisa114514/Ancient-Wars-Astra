package com.dsh.awr.network;

import com.dsh.awr.core.KingdomCoreBlockEntity;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;


/** 客户端 → 服务端：在王国核心处招募一个工人（扣材料由服务端校验）。 */
public record C2SHireWorkerPacket(BlockPos core,int role)  implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<C2SHireWorkerPacket> TYPE=new Type<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("awr","c2shireworkerpacket"));
    @Override public Type<C2SHireWorkerPacket> type(){return TYPE;}


    public static void encode(C2SHireWorkerPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.core);buf.writeByte(msg.role);
    }

    public static C2SHireWorkerPacket decode(FriendlyByteBuf buf) {
        return new C2SHireWorkerPacket(buf.readBlockPos(),buf.readByte());
    }

    public static void handle(C2SHireWorkerPacket msg, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer)context.player();
            if (!(player.containerMenu instanceof com.dsh.awr.core.KingdomCoreMenu menu) || !menu.corePos().equals(msg.core) || !menu.stillValid(player)) {
                return;
            }
            if (player.serverLevel().getBlockEntity(msg.core) instanceof KingdomCoreBlockEntity core) {
                com.dsh.awr.core.Recruitment.hire(core,player,msg.role,null);
            }
        });
        
    }
}
