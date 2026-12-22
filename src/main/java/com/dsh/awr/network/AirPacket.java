package com.dsh.awr.network;
import com.dsh.awr.worksite.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record AirPacket(BlockPos pos,int action,int slot) implements CustomPacketPayload {
    static final Type<AirPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","air_action"));
    public Type<AirPacket> type(){return TYPE;}
    public record Data(BlockPos pos,CompoundTag state,String msg) implements CustomPacketPayload {
        static final Type<Data> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","air_view"));
        public Type<Data> type(){return TYPE;}
    }
    static void register(PayloadRegistrar r){
        r.playToServer(TYPE,StreamCodec.of((b,m)->{b.writeBlockPos(m.pos);b.writeByte(m.action);b.writeByte(m.slot);},
            b->new AirPacket(b.readBlockPos(),b.readByte(),b.readByte())),
            (m,c)->c.enqueueWork(()->m.handle((ServerPlayer)c.player())));
        r.playToClient(Data.TYPE,StreamCodec.of((b,m)->{b.writeBlockPos(m.pos);b.writeNbt(m.state);b.writeUtf(m.msg);},
            b->new Data(b.readBlockPos(),b.readNbt(),b.readUtf())),(m,c)->c.enqueueWork(()->com.dsh.awr.client.AirScreen.show(m)));
    }
    public static void open(ServerPlayer p,AwrWorksiteBlockEntity site){
        if(!site.airfield.allowed(p)){p.displayClientMessage(Component.literal("请在自己领地内操作机场"),true);return;}
        PacketDistributor.sendToPlayer(p,new Data(site.getBlockPos(),site.airfield.view(),"open"));
    }
    private void handle(ServerPlayer p){
        if(action==10){
            if(p.containerMenu instanceof AwrWorksiteMenu menu)menu.deliver(p,pos,slot);
            return;
        }
        if(!p.blockPosition().closerThan(pos,10)||!(p.level().getBlockEntity(pos) instanceof AwrWorksiteBlockEntity s)||!s.airfield.allowed(p))return;
        String msg=s.airfield.action(p,action,slot);
        PacketDistributor.sendToPlayer(p,new Data(pos,s.airfield.view(),msg));
    }
}