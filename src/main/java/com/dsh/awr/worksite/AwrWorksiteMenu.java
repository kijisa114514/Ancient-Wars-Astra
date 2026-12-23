package com.dsh.awr.worksite;

import com.dsh.awr.registry.AwrMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * 工作方块界面：27 格产物库存 + 范围调整按钮 + 状态数字。
 *
 * <p>布局抄箱子：产物 3×9 在 {@code y=18}，玩家背包在 {@code y=84}，快捷栏 {@code y=142}。</p>
 */
public class AwrWorksiteMenu extends AbstractContainerMenu {

    public static final int BUTTON_X_MINUS = 0;
    public static final int BUTTON_X_PLUS = 1;
    public static final int BUTTON_Z_MINUS = 2;
    public static final int BUTTON_Z_PLUS = 3;
    public static final int BUTTON_Y_MINUS = 4;
    public static final int BUTTON_Y_PLUS = 5;
    public static final int BUTTON_RESET = 6;

    public static final int DATA_PRODUCED = 0;
    public static final int DATA_WORKERS = 1;
    public static final int DATA_SIZE_X = 2;
    public static final int DATA_SIZE_Y = 3;
    public static final int DATA_SIZE_Z = 4;
    public static final int DATA_INTERVAL = 5;
    public static final int DATA_COUNT = 27;
    private BlockPos airport;
    private int page;
    private long refreshAt;
    private java.util.List<BlockPos> airports=java.util.List.of();
    private void refreshAirports(ServerLevel l){
        var claim=com.dsh.awr.territory.TerritoryManager.get(l).claimContaining(pos).orElse(null);
        if(claim==null||value(19)==0){
            airports=java.util.List.of();airport=null;page=0;refreshAt=0;
        }else if(l.getGameTime()>=refreshAt){
            refreshAt=l.getGameTime()+30;
            airports=com.dsh.awr.core.NpcRoster.scanWorksites(l,claim.corePos(),claim.radiusChunks()).stream()
                .filter(m->m.kind().equals("AWR_AIRFIELD")&&claim.contains(m.pos())
                    &&l.getBlockEntity(m.pos()) instanceof AwrWorksiteBlockEntity a&&!a.build.active())
                .map(com.dsh.awr.core.NpcRoster.Mark::pos)
                .sorted(java.util.Comparator.<BlockPos>comparingDouble(pos::distSqr).thenComparingLong(BlockPos::asLong)).toList();
            page=airport==null?0:Math.max(0,airports.indexOf(airport));
        }
        airport=airports.isEmpty()?null:airports.get(page);
        data.set(20,airports.size());data.set(21,page);
        data.set(22,airport==null?0:airport.getX()-pos.getX());
        data.set(23,airport==null?0:airport.getY()-pos.getY());
        data.set(24,airport==null?0:airport.getZ()-pos.getZ());
        data.set(25,airport!=null&&l.hasChunkAt(airport)&&l.getBlockEntity(airport) instanceof AwrWorksiteBlockEntity a?a.airfield.freeBays():0);
    }
    public BlockPos destination(){return pos.offset((short)value(22),(short)value(23),(short)value(24));}
    public void deliver(net.minecraft.server.level.ServerPlayer p,BlockPos target,int slot){
        int source=slot/3;slot%=3;
        if(source<0||source>=3||slot<0||p.containerMenu!=this||!forge||!stillValid(p)||!(container instanceof AwrWorksiteBlockEntity site)
            ||!target.equals(airport)||site!=p.serverLevel().getBlockEntity(pos)||bayType(source)!=Foundry.PLANE)return;
        boolean ok=site.foundry.deliver(site,p,target,slot,source,offers[source]);
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(ok?"红隼已送至 "+target.toShortString()+" · "+(slot+1)+" 号机库":"交付失败，检查机场归属、区块加载和机库净空。成品已保留"),false);
        refreshAt=0;broadcastChanges();
    }
    private final SimpleContainer orders=new SimpleContainer(1);
    public ItemStack paper(){return orders.getItem(0);}
    private long lastStaff;
    private final java.util.UUID[] offers=new java.util.UUID[3];
    public int bayType(int i){return data.get(16+i)-1;}
    @Override public void broadcastChanges(){
        if(forge && container instanceof AwrWorksiteBlockEntity site && site.getLevel() instanceof ServerLevel l){
            int planes=0;
            for(int i=0;i<3;i++){
                var engine=com.dsh.awr.entity.Deployment.at(l,site,i);
                var plane=site.foundry.parked(site,i);
                var id=plane!=null?plane.getUUID():engine==null?null:engine.getUUID();
                if(offers[i]!=null&&!offers[i].equals(id))id=null;
                offers[i]=id;
                if(plane!=null&&id!=null)planes|=1<<i;
                data.set(16+i,id==null?0:plane!=null?Foundry.PLANE+1:Foundry.CATALOG.indexOf(engine.getEngineType())+1);
            }
            data.set(19,planes);refreshAirports(l);
            if(lastStaff==0||l.getGameTime()-lastStaff>=10){
                lastStaff=l.getGameTime();
                data.set(26,com.dsh.awr.entity.Deployment.available(l,com.dsh.awr.territory.TerritoryManager.get(l).claimContaining(pos).orElse(null)).size());
            }
        }
        super.broadcastChanges();
    }
    public final boolean forge;

    private final BlockPos pos;
    private final Container container;
    private final ContainerData data;

    /** 客户端用：{@code SimpleContainer} 占位 + 同步下来的数字。 */
    public AwrWorksiteMenu(int id, Inventory playerInventory, BlockPos pos) {
        this(id, playerInventory, pos, new SimpleContainer(AwrWorksiteBlockEntity.SLOTS+(playerInventory.player.level().getBlockState(pos).is(com.dsh.awr.registry.AwrBlocks.CROP_FARM.get())?AwrWorksiteBlockEntity.SEED_SLOTS:0)),
                new SimpleContainerData(DATA_COUNT));
    }

    /** 服务端用：真正的方块库存。 */
    public AwrWorksiteMenu(int id, Inventory playerInventory, BlockPos pos,
            AwrWorksiteBlockEntity worksite) {
        this(id, playerInventory, pos, worksite, dataFor(worksite, playerInventory.player));
    }

    private AwrWorksiteMenu(int id, Inventory playerInventory, BlockPos pos, Container container,
            ContainerData data) {
        super(AwrMenus.WORKSITE.get(), id);
        this.pos = pos;
        forge=playerInventory.player.level().getBlockState(pos).is(com.dsh.awr.registry.AwrBlocks.FOUNDRY.get());
        this.container = container;
        this.data = data;

        container.startOpen(playerInventory.player);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(container, col + row * 9, (forge?151:8) + col * 18, (forge?89:18) + row * 18){
                    @Override public boolean mayPlace(ItemStack value){return container.getContainerSize()<=27;}
                });
            }
        }
        if(container.getContainerSize()>27)for(int j=0;j<18;j++)
            addSlot(new Slot(container,27+j,8+(j%9)*18,85+(j/9)*18));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, (forge?151:8) + col * 18, (forge?157:136) + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, (forge?151:8) + col * 18, (forge?214:194)));
        }
        if(forge)addSlot(new Slot(orders,0,122,181){
            public boolean mayPlace(ItemStack s){return s.getItem() instanceof com.dsh.awr.item.GarrisonOrder;}
        });
        this.addDataSlots(data);
    }

    private static ContainerData dataFor(AwrWorksiteBlockEntity worksite, Player player) {
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return new SimpleContainerData(DATA_COUNT);
        }
        return new ContainerData() {
            private final int[] vehicles=new int[DATA_COUNT-16];
            @Override
            public int get(int index) {
                return switch (index) {
                    case DATA_PRODUCED -> worksite.produced();
                    case DATA_WORKERS -> worksite.workerCount(serverLevel);
                    case DATA_SIZE_X -> worksite.sizeX();
                    case DATA_SIZE_Y -> worksite.sizeY();
                    case DATA_SIZE_Z -> worksite.sizeZ();
                    case DATA_INTERVAL -> worksite.actionInterval(Math.max(1, worksite.workerCount(serverLevel)));
                    case 10 -> worksite.planting().ordinal();
                    case 11 -> worksite.foundry.mode;
                    case 12 -> worksite.foundry.progress;
                    case 13 -> worksite.foundry.running?1:0;
                    case 14 -> worksite.foundry.status;
                    case 15 -> worksite.foundry.bay+1;
                    case 16,17,18,19,20,21,22,23,24,25,26 -> vehicles[index-16];
                    case 6 -> worksite.modes();
                    case 7 -> worksite.animalLimit();
                    case 8 -> worksite.speciesId();
                    case 9 -> worksite.kind()==AwrWorksiteBlockEntity.Kind.ANIMAL_PEN?worksite.population(serverLevel):0;
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                if(index>=16&&index<DATA_COUNT)vehicles[index-16]=value;
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
    }

    public BlockPos pos() {
        return pos;
    }

    public int value(int i){return data.get(i);}
    public boolean enabled(int mask){return (value(6)&mask)!=0;}
    public int produced() {
        return data.get(DATA_PRODUCED);
    }

    public int workers() {
        return data.get(DATA_WORKERS);
    }

    public int sizeX() {
        return data.get(DATA_SIZE_X);
    }

    public int sizeY() {
        return data.get(DATA_SIZE_Y);
    }

    public int sizeZ() {
        return data.get(DATA_SIZE_Z);
    }

    public int intervalTicks() {
        return data.get(DATA_INTERVAL);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (!(serverLevel.getBlockEntity(pos) instanceof AwrWorksiteBlockEntity worksite)) {
            return false;
        }
        if(!stillValid(player))return false;
        if(worksite.kind()==AwrWorksiteBlockEntity.Kind.FOUNDRY){
            var claim=com.dsh.awr.territory.TerritoryManager.get(serverLevel).claimContaining(pos);
            if(claim.isPresent()&&!claim.get().owner().equals(player.getUUID())&&!player.hasPermissions(2))return false;
            if(worksite!=container||worksite.build.active()||player.isSpectator())return false;
            if(id==90||id==91){
                if(airports.isEmpty())return false;
                page=Math.floorMod(page+(id==90?-1:1),airports.size());
                airport=airports.get(page);broadcastChanges();return true;
            }
            if(id==Foundry.BUILD_PLANE&&(claim.isEmpty()||!claim.get().owner().equals(player.getUUID()))){
                player.displayClientMessage(net.minecraft.network.chat.Component.literal("请在自己的领地内制造飞机"),false);return false;
            }
            if(id>=83&&id<=85){
                if(worksite!=container||worksite.build.active()||!paper().isEmpty())return false;
                lastStaff=0;
                if(!com.dsh.awr.entity.Deployment.release(serverLevel,player,worksite,id-83,offers[id-83]))return false;
                broadcastChanges();return true;
            }
            if(id>=80&&id<=82){
                if(worksite!=container||worksite.build.active())return false;
                lastStaff=0;
                if(!com.dsh.awr.entity.Deployment.submit(serverLevel,player,worksite,paper(),id-80,offers[id-80]))return false;
                orders.removeItem(0,1);
                broadcastChanges();return true;
            }
            if(!worksite.foundry.button(id,worksite,serverLevel))return false;
            worksite.setChanged();return true;
        }
        if(worksite.kind()==AwrWorksiteBlockEntity.Kind.CROP_FARM && (id==19||id==20)){
            worksite.cyclePlanting(id==19?-1:1);
            return true;
        }
        boolean fish=worksite.kind()==AwrWorksiteBlockEntity.Kind.FISH_FARM;
        boolean pen=worksite.kind()==AwrWorksiteBlockEntity.Kind.ANIMAL_PEN;
        if(id>=10 && id<=14 && (id<12?fish:pen)){worksite.toggle(1<<(id-10));return true;}
        if(pen && (id==15 || id==16)){worksite.setAnimalLimit(worksite.animalLimit()+(id==15?-1:1));return true;}
        if(pen && (id==17 || id==18)){worksite.cycle(serverLevel,id==17?-1:1);return true;}
        switch (id) {
            case BUTTON_X_MINUS -> worksite.setBounds(worksite.boundsMin().east(), worksite.boundsMax());
            case BUTTON_X_PLUS -> worksite.setBounds(worksite.boundsMin().west(), worksite.boundsMax().east());
            case BUTTON_Z_MINUS -> worksite.setBounds(worksite.boundsMin().south(), worksite.boundsMax());
            case BUTTON_Z_PLUS -> worksite.setBounds(worksite.boundsMin().north(), worksite.boundsMax().south());
            case BUTTON_Y_MINUS -> worksite.setBounds(worksite.boundsMin().above(), worksite.boundsMax());
            case BUTTON_Y_PLUS -> worksite.setBounds(worksite.boundsMin().below(), worksite.boundsMax().above());
            case BUTTON_RESET -> worksite.resetDefaultBounds(serverLevel.getBlockState(pos));
            default -> {
                return false;
            }
        }
        serverLevel.sendBlockUpdated(pos,worksite.getBlockState(),worksite.getBlockState(),2);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(
                    net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(worksite));
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if(forge&&index!=63&&stack.getItem() instanceof com.dsh.awr.item.GarrisonOrder){
            if(!moveItemStackTo(stack,63,64,false))return ItemStack.EMPTY;
        }else if(forge&&index==63){
            if(!moveItemStackTo(stack,27,63,true))return ItemStack.EMPTY;
        }else if (index < container.getContainerSize()) {
            // 库存 → 背包
            if (!this.moveItemStackTo(stack, container.getContainerSize(), this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // 背包 → 库存（只允许树苗这类可放进去的东西由 canPlaceItem 决定，这里放行让服务端判定）
            if (!this.moveItemStackTo(stack, container.getContainerSize()>27?27:0, container.getContainerSize(), false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if(forge&&!player.level().isClientSide)clearContainer(player,orders);
        container.stopOpen(player);
    }
}
