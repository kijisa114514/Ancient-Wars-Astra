package com.dsh.awr.network;

import com.dsh.awr.client.ClientRoster;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;



import java.util.function.Supplier;

/**
 * 服务端 → 客户端：某个王国核心扫到的名单。
 *
 * <p>名单用一行一条的纯文本传（`N|uuid|名字|种类|x|y|z|血|上限` 与 `W|种类|x|y|z`），
 * 比给两个 record 写整套编解码省事，而且肉眼可读、出问题好查。</p>
 */
public class S2CRosterPacket  implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<S2CRosterPacket> TYPE=new Type<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("awr","s2crosterpacket"));
    @Override public Type<S2CRosterPacket> type(){return TYPE;}


    private final BlockPos core;
    private final int tab;
    private final String data;

    public S2CRosterPacket(BlockPos core, int tab, String data) {
        this.core = core == null ? BlockPos.ZERO : core.immutable();
        this.tab = tab;
        this.data = data == null ? "" : data;
    }

    public static void encode(S2CRosterPacket packet, FriendlyByteBuf buf) {
        buf.writeBlockPos(packet.core);
        buf.writeVarInt(packet.tab);
        buf.writeUtf(packet.data, 262144);
    }

    public static S2CRosterPacket decode(FriendlyByteBuf buf) {
        BlockPos core = buf.readBlockPos();
        int tab = buf.readVarInt();
        return new S2CRosterPacket(core, tab, buf.readUtf(262144));
    }

    public static void handle(S2CRosterPacket packet, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        
        ClientRoster.update(packet.core,packet.tab,packet.data);
    }
}
