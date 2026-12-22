package com.dsh.awr.network;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import java.util.UUID;
import com.dsh.awr.item.CommandFlag;

public record FlagPacket(int op,BlockPos core,UUID id,String name) implements CustomPacketPayload {
    static final Type<FlagPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","order"));
    public Type<FlagPacket> type(){return TYPE;}
    public static void send(int op,BlockPos core,UUID id,String name){
        PacketDistributor.sendToServer(new FlagPacket(op,core,id,name));
    }
    public record View(boolean open,CompoundTag tag) implements CustomPacketPayload {
        static final Type<View> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","order_view"));
        public Type<View> type(){return TYPE;}
    }
    static void register(PayloadRegistrar r){
        r.playToServer(TYPE,StreamCodec.of((b,m)->{b.writeByte(m.op);b.writeBlockPos(m.core);b.writeUUID(m.id);b.writeUtf(m.name,24);},
            b->new FlagPacket(b.readByte(),b.readBlockPos(),b.readUUID(),b.readUtf(24))),
            (m,c)->c.enqueueWork(()->CommandFlag.handle((ServerPlayer)c.player(),m)));
        r.playToClient(View.TYPE,StreamCodec.of((b,m)->{b.writeBoolean(m.open);b.writeNbt(m.tag);},b->new View(b.readBoolean(),b.readNbt())),
            (m,c)->c.enqueueWork(()->com.dsh.awr.client.FlagScreen.receive(m)));
    }
}