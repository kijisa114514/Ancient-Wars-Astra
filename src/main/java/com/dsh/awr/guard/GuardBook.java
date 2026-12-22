package com.dsh.awr.guard;

import com.dsh.awr.AwrMod;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class GuardBook extends SavedData {
    public static final int COST=80,DELAY=600,RATION=600,CAP=30000;
    public static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND};
    public static final String[] NAMES={"亲卫一","亲卫二","亲卫三","亲卫四"};
    public static final String[] MODES={"自由攻击","命令攻击","反击","停火"};
    private final Map<UUID,Squad> records=new HashMap<>();
    static GuardBook get(ServerPlayer p){
        return p.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(GuardBook::new,GuardBook::load,null),"awr_guard_book");
    }
    public static Squad squad(ServerPlayer p){
        var book=get(p);
        if(!book.records.containsKey(p.getUUID()) && p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL){
            book.records.put(p.getUUID(),book.new Squad());book.setDirty();
        }
        return book.records.get(p.getUUID());
    }
    public final class Squad {
        public int supply=48,elapsed;
        public final Member[] group={new Member(0),new Member(1),new Member(2),new Member(3)};
        public void dirty(){setDirty();}
        public int count(){int n=0;for(var m:group)if(m.present())n++;return n;}
        void tick(ServerPlayer p){
            long now=p.getServer().overworld().getGameTime();
            for(var m:group){
                if(m.live!=null&&(m.live.isRemoved()||m.live.level()!=p.level()||!p.isAlive()||p.isSpectator()))m.remove();
                if(!m.present()&&m.out&&m.hp>0&&p.isAlive()&&!p.isSpectator()&&now>=m.retry){
                    m.retry=now+20;m.spawn(p,this);
                }
            }
            int active=count();
            if(active==0)return;
            elapsed+=active;
            if(elapsed>=RATION){elapsed-=RATION;supply=Math.max(0,supply-1);}
            for(var m:group)if(m.present()){
                if(m.live.getTarget()!=null)m.rest=0;
                else if(++m.rest>=200&&supply>0&&m.rest%100==0&&m.live.getHealth()<40)m.live.heal(1);
                m.snapshot();
            }
            dirty();
        }
    }
    public final class Member {
        public final int index;
        public boolean out=true;
        public int mode,rest;
        public long ready,retry;
        public float hp=40;
        public Guard live;
        public final ItemStack[] items=new ItemStack[6];
        Member(int i){
            index=i;Arrays.fill(items,ItemStack.EMPTY);
            items[4]=new ItemStack(i<2?Items.STONE_SWORD:Items.BOW);
        }
        public boolean present(){return live!=null&&live.isAlive()&&!live.isRemoved();}
        void snapshot(){
            if(live==null)return;
            hp=live.getHealth();
            for(int i=0;i<6;i++)items[i]=live.getItemBySlot(SLOTS[i]);
        }
        void remove(){
            if(live!=null){
                if(live.isAlive())snapshot();
                live.discard();live=null;
            }
            setDirty();
        }
        void dead(Guard unit){
            if(live!=unit)return;
            snapshot();hp=0;out=false;rest=0;
            ready=unit.level().getServer().overworld().getGameTime()+DELAY;
            live=null;setDirty();
        }
        boolean spawn(ServerPlayer p,Squad squad){
            ServerLevel l=p.serverLevel();
            Guard e=AwrMod.GUARD.get().create(l);
            if(e==null)return false;
            e.bind(p,squad,this);
            for(int radius=2;radius<=6;radius++){
                for(int step=0;step<8;step++){
                    double a=(index*2+step+1)*Math.PI/4;
                    var base=p.blockPosition().offset((int)Math.round(radius*Math.cos(a)),0,(int)Math.round(radius*Math.sin(a)));
                    for(int y:new int[]{0,1,-1,2,-2}){
                        var pos=base.above(y);
                        if(!l.hasChunkAt(pos)||!l.getWorldBorder().isWithinBounds(pos)
                            ||!l.getBlockState(pos.below()).isFaceSturdy(l,pos.below(),Direction.UP)
                            ||!l.getFluidState(pos).isEmpty()||!l.getFluidState(pos.above()).isEmpty())continue;
                        e.moveTo(Vec3.atBottomCenterOf(pos),p.getYRot(),0);
                        if(!l.noCollision(e)||!l.getEntities(e,e.getBoundingBox(),obj->obj instanceof LivingEntity).isEmpty())continue;
                        if(!l.addFreshEntity(e))return false;
                        live=e;retry=0;setDirty();return true;
                    }
                }
            }
            return false;
        }
        public void set(int i,ItemStack stack){
            items[i]=stack;
            if(present()){
                live.stopUsingItem();live.setShielding(false);
                live.setItemSlot(SLOTS[i],stack);
            }
            setDirty();
        }
    }
    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider provider){
        for(var entry:records.entrySet()){
            var s=entry.getValue();var tag=new CompoundTag();
            tag.putInt("Supply",s.supply);tag.putInt("Elapsed",s.elapsed);
            for(Member m:s.group){
                if(m.present())m.snapshot();
                var t=new CompoundTag();
                t.putFloat("HP",m.hp);t.putBoolean("Out",m.out);t.putInt("Mode",m.mode);t.putLong("Ready",m.ready);
                for(int j=0;j<6;j++)t.put("Gear"+j,m.items[j].saveOptional(provider));
                tag.put("Unit"+m.index,t);
            }
            root.put(entry.getKey().toString(),tag);
        }
        return root;
    }
    static GuardBook load(CompoundTag root,HolderLookup.Provider provider){
        GuardBook book=new GuardBook();
        for(String key:root.getAllKeys()){
            var tag=root.getCompound(key);var s=book.new Squad();
            s.supply=Math.clamp(tag.getInt("Supply"),0,CAP);s.elapsed=Math.clamp(tag.getInt("Elapsed"),0,RATION-1);
            for(Member m:s.group){
                var t=tag.getCompound("Unit"+m.index);
                m.hp=Math.clamp(t.getFloat("HP"),0,40);m.out=t.getBoolean("Out")&&m.hp>0;
                m.mode=Math.clamp(t.getInt("Mode"),0,3);m.ready=t.getLong("Ready");
                for(int j=0;j<6;j++)m.items[j]=ItemStack.parseOptional(provider,t.getCompound("Gear"+j));
            }
            book.records.put(UUID.fromString(key),s);
        }
        return book;
    }
}
