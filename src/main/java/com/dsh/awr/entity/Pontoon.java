package com.dsh.awr.entity;

import com.dsh.awr.registry.AwrBlocks;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import java.util.*;

public final class Pontoon {
    private final SiegeEngine e;
    Pontoon(SiegeEngine e){this.e=e;}
    int gap(){return Math.abs(e.ladderState())/128;}
    boolean open(){return e.ladderState()>0 && e.ladderState()%128==100;}
    Direction dir(){return Direction.fromYRot(e.getYRot());}
    static boolean bank(Level l,BlockPos b){
        return l.hasChunkAt(b)&&l.getBlockState(b.below()).isFaceSturdy(l,b.below(),Direction.UP)
            &&l.getFluidState(b.below()).isEmpty()&&!l.getBlockState(b.below()).is(AwrBlocks.DECK.get());
    }
    static int scan(Level l,BlockPos b,Direction f){
        int n=0;
        while(n<=8&&!bank(l,b.relative(f,3+n)))n++;
        if(n<3||n>8)return 0;
        for(int z=-5;z<=n+5;z++)for(int x=-3;x<=3;x++){
            var p=b.relative(f,z).relative(f.getClockWise(),x);
            boolean land=z<3||z>=3+n;
            if(!l.hasChunkAt(p)||!l.getWorldBorder().isWithinBounds(p)||land!=bank(l,p))return 0;
            if(!land&&!l.getBlockState(p.below()).getCollisionShape(l,p.below()).isEmpty())return 0;
            for(int y=0;y<4;y++)if(!l.getBlockState(p.above(y)).isAir())return 0;
        }
        return n;
    }
    private Map<BlockPos,BlockState> deck(){
        Map<BlockPos,BlockState> cells=new HashMap<>();
        int n=gap();
        for(int z=-5;z<=n+5;z++){
            int h=z==-5||z==n+5?1:z==-4||z>=3+n/2?2:z==-3||z>=3?3:4;
            for(int x=-3;x<=3;x++){
                var p=e.blockPosition().relative(dir(),z).relative(dir().getClockWise(),x).above((h-1)/2);
                cells.put(p,AwrBlocks.DECK.get().defaultBlockState().setValue(BlockStateProperties.BOTTOM,h%2==1));
            }
        }
        return cells;
    }
    private boolean contains(BlockPos p){
        var d=p.subtract(e.blockPosition());
        var f=dir();
        int z=d.getX()*f.getStepX()+d.getZ()*f.getStepZ();
        int x=d.getX()*f.getStepZ()-d.getZ()*f.getStepX();
        return Math.abs(x)<=3&&z>=-5&&z<=gap()+5&&d.getY()==(z>=-3&&z<3+gap()/2?1:0);
    }
    // Once aligned, steer the mount through the ramp transitions without a path reset at each slab.
    static boolean guide(Mob m,Vec3 goal){
        if(m.getBbWidth()>5||!m.onGround()||m.level().isClientSide)return false;
        for(var v:m.level().getEntitiesOfClass(SiegeEngine.class,m.getBoundingBox().inflate(17,4,17),
              a->a.isBridge()&&a.isAlive()&&a.bridge.open())){
            var b=v.bridge;
            var forward=Vec3.atLowerCornerOf(b.dir().getNormal());
            var right=Vec3.atLowerCornerOf(b.dir().getClockWise().getNormal());
            var local=m.position().subtract(v.position());
            var dest=goal.subtract(v.position());
            double x=local.dot(right),z=local.dot(forward),end=dest.dot(forward);
            int exit=b.gap()+6;
            if(Math.abs(x)>3.15-m.getBbWidth()/2||z< -7||z>exit+1||Math.abs(local.y)>3||Math.abs(dest.dot(right))>8)continue;
            int sign=end>=exit-1&&z<exit?1:end<=-5&&z> -6?-1:0;
            if(sign==0||Math.abs(end-z)<1)continue;
            double lane=m.getBbWidth()<=1.8?(x<0?-1:1):0;
            var step=forward.scale(.20*sign).add(right.scale(Math.clamp((lane-x)*.12,-.06,.06)));
            var box=m.getBoundingBox().move(step).deflate(.02);
            if(!m.level().noCollision(m,box)&&!m.level().noCollision(m,box.move(0,.55,0)))continue;
            m.getNavigation().stop();
            float yaw=(float)Math.toDegrees(Math.atan2(-step.x,step.z));
            m.setYRot(yaw);m.setYBodyRot(yaw);m.setYHeadRot(yaw);
            m.setDeltaMovement(step.x,m.getDeltaMovement().y,step.z);
            return true;
        }
        return false;
    }
    private boolean busy(Player user){
        var box=new AABB(Vec3.atCenterOf(e.blockPosition().relative(dir(),-5)),Vec3.atCenterOf(e.blockPosition().relative(dir(),gap()+5))).inflate(3.6,.55,3.6).expandTowards(0,5,0);
        return !e.level().getEntities(e,box,a->a instanceof LivingEntity&&(a!=user||Math.abs(a.position().subtract(e.position()).dot(Vec3.atLowerCornerOf(dir().getClockWise().getNormal())))<3.5)&&a.isAlive()&&!e.hasPassenger(a)&&!a.isSpectator()).isEmpty();
    }
    void clear(){
        if(!open()||e.level().isClientSide)return;
        for(var p:deck().keySet())if(e.level().hasChunkAt(p)&&e.level().getBlockState(p).is(AwrBlocks.DECK.get()))e.level().removeBlock(p,false);
    }
    boolean deploy(){
        if(e.ladderLocked()||e.followingRoute()||!e.onGround()||e.packed()||e.deployment.active()||e.getDeltaMovement().horizontalDistanceSqr()>.002)return false;
        var p=e.blockPosition();int n=scan(e.level(),p,dir());
        if(n==0||Math.abs(net.minecraft.util.Mth.wrapDegrees(e.getYRot()-dir().toYRot()))>12||Math.abs(e.getY()-p.getY())>.04)return false;
        e.setPos(Vec3.atBottomCenterOf(p));e.setYRot(dir().toYRot());e.setYBodyRot(e.getYRot());
        e.setDeltaMovement(Vec3.ZERO);e.ladderState(n*128+1);e.playSound(SoundEvents.ANVIL_USE,.6f,.75f);return true;
    }

    public void use(Player p){
        if(e.level().isClientSide||!e.getFaction().equals("player")||e.isVehicle()&&e.getOperator()!=p)return;
        String msg;
        if(!e.ladderLocked())msg=deploy()?"正在架桥 · "+gap()+" 格":"正对同高两岸，车心前第 3 格为壕沟起点，需留 7 格宽净空";
        else if(!open())msg="舟桥正在动作";
        else if(busy(p))msg="通道尚有单位，请清空桥面和坡口";
        else{clear();e.ladderState(-e.ladderState());msg="正在收桥";}
        p.displayClientMessage(Component.literal(msg),true);
    }
    void tick(){
        int state=e.ladderState();if(state==0)return;
        e.setYRot(dir().toYRot());e.setDeltaMovement(Vec3.ZERO);
        if(state<0){e.ladderState((-state)%128<=1?0:state+1);return;}
        if(open()){
            if(e.tickCount%40==0){
                for(var p:deck().keySet())if(e.level().hasChunkAt(p)&&!e.level().getBlockState(p).is(AwrBlocks.DECK.get())){
                    clear();e.ladderState(-state);break;
                }
            }
            return;
        }
        if(state%128==99){
            if(scan(e.level(),e.blockPosition(),dir())!=gap()){e.ladderState(-state);return;}
            deck().forEach((p,s)->e.level().setBlock(p,s,3));
            e.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,1,.7f);
        }
        e.ladderState(state+1);
    }
    public static final class Deck extends Block {
        public Deck(){super(Properties.of().noOcclusion().noLootTable().strength(-1,3600000).isSuffocating((s,l,p)->false).isViewBlocking((s,l,p)->false).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));}
        protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(BlockStateProperties.BOTTOM);}
        protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
        protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return Shapes.empty();}
        protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
            if(c instanceof EntityCollisionContext ctx&&ctx.getEntity() instanceof SiegeEngine v&&v.isBridge()&&v.ladderLocked())return Shapes.empty();
            return s.getValue(BlockStateProperties.BOTTOM)?Block.box(0,0,0,16,8,16):Shapes.block();
        }
        protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){l.scheduleTick(p,this,120);}
        protected void tick(BlockState s,ServerLevel l,BlockPos p,net.minecraft.util.RandomSource r){
            if(l.hasChunksAt(p.offset(-15,0,-15),p.offset(15,0,15))&&l.getEntitiesOfClass(SiegeEngine.class,new AABB(p).inflate(15),
                v->v.isBridge()&&v.bridge.open()&&v.bridge.contains(p)).isEmpty())l.removeBlock(p,false);
            else l.scheduleTick(p,this,120);
        }
    }
}
