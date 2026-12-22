package com.dsh.awr.network;

import com.dsh.awr.core.KingdomCoreBlockEntity;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;


/**
 * 客户端 → 服务端：把某个工人指派到某个工作方块。
 *
 * <p>用 UUID 而不是下标：名单是异步下发的，用下标一旦服务端重扫顺序变了就会指错人。</p>
 */
public record C2SAssignWorkerPacket(BlockPos core, BlockPos site, UUID worker)  implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<C2SAssignWorkerPacket> TYPE=new Type<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("awr","c2sassignworkerpacket"));
    @Override public Type<C2SAssignWorkerPacket> type(){return TYPE;}


    public static void encode(C2SAssignWorkerPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.core);
        buf.writeBlockPos(msg.site);
        buf.writeUUID(msg.worker);
    }

    public static C2SAssignWorkerPacket decode(FriendlyByteBuf buf) {
        return new C2SAssignWorkerPacket(buf.readBlockPos(), buf.readBlockPos(), buf.readUUID());
    }

    public static void handle(C2SAssignWorkerPacket msg, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer)context.player();
            if (!(player.containerMenu instanceof com.dsh.awr.core.KingdomCoreMenu menu) || !menu.corePos().equals(msg.core) || !menu.stillValid(player)) {
                return;
            }
            if (player.serverLevel().getBlockEntity(msg.core) instanceof KingdomCoreBlockEntity core) {
                core.assignWorker(player, msg.site, msg.worker);
            }
        });
        
    }
}
