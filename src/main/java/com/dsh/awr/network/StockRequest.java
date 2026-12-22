package com.dsh.awr.network;
import com.dsh.awr.warehouse.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Filtered rows and server inventory order can change independently. Never use a client index.
public record StockRequest(int menuId,ResourceLocation key,boolean single) implements CustomPacketPayload {
    public static final Type<StockRequest> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("awr","stock_request"));
    @Override public Type<StockRequest> type(){return TYPE;}
    public static void handle(StockRequest request,IPayloadContext context){
        context.enqueueWork(()->{
            var player=context.player();
            if(!(player.containerMenu instanceof WarehousePanelMenu menu) || menu.containerId!=request.menuId
                || menu.mode()!=WarehousePanelMenu.Mode.INTERFACE || !menu.stillValid(player)
                || !(player.level().getBlockEntity(menu.pos()) instanceof WarehouseInterfaceBlockEntity t) || t.isViewer())return;
            var control=t.control();
            if(control==null)return;
            var list=control.viewList();
            for(int i=0;i<list.size();i++)if(BuiltInRegistries.ITEM.getKey(list.get(i).getItem()).equals(request.key)){
                t.takeToPlayer(player,i,request.single);
                var state=t.getBlockState();
                player.level().sendBlockUpdated(menu.pos(),state,state,2);
                return;
            }
        });
    }
}
