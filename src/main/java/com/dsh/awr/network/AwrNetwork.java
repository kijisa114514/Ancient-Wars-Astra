package com.dsh.awr.network;
public final class AwrNetwork {
    public static void register(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event){
        var r=event.registrar("1");
        KitPacket.register(r);
        FlagPacket.register(r);
        StablePacket.register(r);
        DruidPacket.register(r);AirPacket.register(r);RadioPacket.register(r);
        r.playToServer(com.dsh.awr.guard.OpenGuards.TYPE,net.minecraft.network.codec.StreamCodec.unit(new com.dsh.awr.guard.OpenGuards()),
            (msg,ctx)->ctx.enqueueWork(()->com.dsh.awr.guard.OpenGuards.open((net.minecraft.server.level.ServerPlayer)ctx.player())));
        r.playToServer(C2SAssignWorkerPacket.TYPE,net.minecraft.network.codec.StreamCodec.of((buf,msg)->C2SAssignWorkerPacket.encode(msg,buf),C2SAssignWorkerPacket::decode),C2SAssignWorkerPacket::handle);
        r.playToServer(C2SHireWorkerPacket.TYPE,net.minecraft.network.codec.StreamCodec.of((buf,msg)->C2SHireWorkerPacket.encode(msg,buf),C2SHireWorkerPacket::decode),C2SHireWorkerPacket::handle);
        r.playToServer(C2SOpenNpcPacket.TYPE,net.minecraft.network.codec.StreamCodec.of((buf,msg)->C2SOpenNpcPacket.encode(msg,buf),C2SOpenNpcPacket::decode),C2SOpenNpcPacket::handle);
        r.playToServer(StockRequest.TYPE,net.minecraft.network.codec.StreamCodec.of((b,m)->{
            b.writeVarInt(m.menuId());b.writeResourceLocation(m.key());b.writeBoolean(m.single());
        },b->new StockRequest(b.readVarInt(),b.readResourceLocation(),b.readBoolean())),StockRequest::handle);
        r.playToClient(S2CRosterPacket.TYPE,net.minecraft.network.codec.StreamCodec.of((buf,msg)->S2CRosterPacket.encode(msg,buf),S2CRosterPacket::decode),S2CRosterPacket::handle);
    }
}
