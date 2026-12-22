package com.dsh.awr.network;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record RadioPacket(int action,int value,BlockPos target) implements CustomPacketPayload {
    static final Type<RadioPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","radio"));
    public Type<RadioPacket> type(){return TYPE;}
    public record View(boolean artillery,int count,int assigned,int ready) implements CustomPacketPayload{
        static final Type<View> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","radio_view"));
        public Type<View> type(){return TYPE;}
    }
    static void register(PayloadRegistrar r){
        r.playToServer(TYPE,StreamCodec.of((b,m)->{b.writeByte(m.action);b.writeByte(m.value);b.writeBlockPos(m.target);},
            b->new RadioPacket(b.readByte(),b.readByte(),b.readBlockPos())),(m,c)->c.enqueueWork(()->com.dsh.awr.item.Radio.command((ServerPlayer)c.player(),m.action,m.value,m.target)));
        r.playToClient(View.TYPE,StreamCodec.of((b,m)->{b.writeBoolean(m.artillery);b.writeByte(m.count);b.writeVarInt(m.assigned);b.writeVarInt(m.ready);},
            b->new View(b.readBoolean(),b.readByte(),b.readVarInt(),b.readVarInt())),(m,c)->c.enqueueWork(()->com.dsh.awr.client.RadioScreen.open(m)));
    }
    public static void open(ServerPlayer p,boolean guns,int n,int assigned,int ready){PacketDistributor.sendToPlayer(p,new View(guns,n,assigned,ready));}
}