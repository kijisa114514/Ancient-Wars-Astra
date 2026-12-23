package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import java.util.*;

public final class Kestrel extends Entity {
    private static final TicketType<BlockPos> AIR=TicketType.create("awr_kestrel",BlockPos::compareTo,80);
    private static final EntityDataAccessor<Float> BANK=SynchedEntityData.defineId(Kestrel.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DOOR=SynchedEntityData.defineId(Kestrel.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RPM=SynchedEntityData.defineId(Kestrel.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> WHEEL=SynchedEntityData.defineId(Kestrel.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LOADED=SynchedEntityData.defineId(Kestrel.class,EntityDataSerializers.BOOLEAN);
    public static final double CENTER=FlightPath.FLOOR*Math.cos(Math.toRadians(10.1))-29/16d*Math.sin(Math.toRadians(10.1));
    public float oldProp,prop,oldWheel,wheel,oldBank,oldDoor;
    private double tx,ty,tz;
    private int blend;
    private float ta,tb;
    private UUID owner;
    private Vec3 base;
    private float heading;
    private FlightPath path;
    private double progress,checked;
    private int warm;
    private boolean released;
    private String lastStage="";
    public Kestrel(EntityType<? extends Kestrel> type,Level level){super(type,level);setNoGravity(true);}
    protected void defineSynchedData(SynchedEntityData.Builder b){
        b.define(SHOT,0);b.define(BANK,0f);b.define(DOOR,0f);b.define(RPM,0f);b.define(WHEEL,0f);b.define(LOADED,false);
    }
    public boolean loaded(){return entityData.get(LOADED);}
    public float bank(){return entityData.get(BANK);}
    public float door(){return entityData.get(DOOR);}
    public String stage(){return path==null?"停机":checked<path.end?"航线检查":warm<24?"发动机预热":path.sample(progress).stage();}
    public boolean flying(){return path!=null;}
    public double distanceAlong(){return progress;}
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float damage){
        if(path==null&&station==null&&source.getDirectEntity() instanceof Player p&&p.isCreative()&&p.isShiftKeyDown()&&p.getUUID().equals(owner)){
            if(!level().isClientSide)discard();
            return true;
        }
        return false;
    }
    public boolean isPickable(){return true;}
    public boolean isPushable(){return false;}
    public boolean canBeCollidedWith(){return false;}
    public boolean shouldRenderAtSqrDistance(double distance){return distance<512*512;}
    protected boolean canAddPassenger(Entity e){return e instanceof FactionUnit u&&u.engineer()&&getPassengers().isEmpty();}
    protected void positionRider(Entity p,MoveFunction move){
        Vec3 seat=new Vec3(0,-.44,-.04).zRot(-bank()*Mth.DEG_TO_RAD).xRot(-getXRot()*Mth.DEG_TO_RAD).yRot(-getYRot()*Mth.DEG_TO_RAD);
        move.accept(p,getX()+seat.x,getY()+CENTER+seat.y,getZ()+seat.z);
        p.setYRot(getYRot());p.setYHeadRot(getYRot());p.setYBodyRot(getYRot());p.setXRot(0);p.fallDistance=0;
    }
    public Vec3 getDismountLocationForPassenger(LivingEntity p){
        return position().add(new Vec3(2.4,0,-1.7).yRot(-getYRot()*Mth.DEG_TO_RAD));
    }
    private void message(String text){
        if(level() instanceof ServerLevel l&&owner!=null&&l.getServer().getPlayerList().getPlayer(owner)!=null)
            l.getServer().getPlayerList().getPlayer(owner).displayClientMessage(Component.literal("红隼 · "+text),true);
    }
    private static void msg(Player p,String text){p.displayClientMessage(Component.literal(text),true);}
    public static final class Kit extends Item {
        public Kit(){super(new Properties().stacksTo(1));}
        public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
            lines.add(Component.literal("在平直跑道中点放置，沿玩家面向起飞"));
            lines.add(Component.literal("前后各留 38 格 · 两侧各留 8 格"));
            lines.add(Component.literal("在机场入库，地勤整备后出击"));
        }
        public InteractionResult useOn(UseOnContext c){
            if(c.getPlayer()==null||c.getClickedFace()!=Direction.UP)return InteractionResult.PASS;
            if(!(c.getLevel() instanceof ServerLevel l))return InteractionResult.SUCCESS;
            Player p=c.getPlayer();BlockPos pos=c.getClickedPos().above();
            if(!l.mayInteract(p,c.getClickedPos())||!com.dsh.awr.item.GarrisonOrder.solid(l,pos))return InteractionResult.FAIL;
            var e=AwrMod.KESTREL.get().create(l);if(e==null)return InteractionResult.FAIL;
            e.owner=p.getUUID();e.base=Vec3.atBottomCenterOf(pos);e.heading=p.getDirection().toYRot();
            e.moveTo(e.base.x,e.base.y,e.base.z,e.heading,-10.1f);
            if(e.obstacle(l,e.base.add(0,CENTER,0),e.heading,0,10.1f)!=null||!l.getEntitiesOfClass(Kestrel.class,new AABB(pos).inflate(7)).isEmpty()){
                msg(p,"机身或机翼受阻，请清空放置区");return InteractionResult.FAIL;
            }
            if(!l.addFreshEntity(e))return InteractionResult.FAIL;
            if(!p.isCreative())c.getItemInHand().shrink(1);
            msg(p,"红隼已就位，请在机场办理入库");return InteractionResult.CONSUME;
        }
    }
    public static final class Order extends Item {
        public Order(){super(new Properties().stacksTo(1));}
        public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
            var tag=com.dsh.awr.item.GarrisonOrder.data(s);
            lines.add(Component.literal(tag.contains("Target")?"目标 "+BlockPos.of(tag.getLong("Target")).toShortString():"右键地面标记空袭目标"));
            lines.add(Component.literal(tag.hasUUID("Pilot")?"驾驶员 "+tag.getUUID("Pilot").toString().substring(0,4):"默认选择领地内空闲工程技师"));
            lines.add(Component.literal("右键士兵指定或取消驾驶员，机场下达任务"));
        }
        public InteractionResult useOn(UseOnContext c){
            if(c.getPlayer()==null)return InteractionResult.PASS;
            if(c.getLevel() instanceof ServerLevel l){
                Player p=c.getPlayer();var at=c.getClickedPos();
                if(!l.mayInteract(p,at)||!l.getWorldBorder().isWithinBounds(at))return InteractionResult.FAIL;
                CustomData.update(DataComponents.CUSTOM_DATA,c.getItemInHand(),t->{
                    t.putLong("Target",at.above().asLong());t.putString("World",l.dimension().location().toString());t.putUUID("Issuer",p.getUUID());
                });
                msg(p,"空袭目标 "+at.toShortString()+" · 持令打开机场下达任务");
            }
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
        public InteractionResult interactLivingEntity(ItemStack stack,Player p,LivingEntity other,InteractionHand hand){
            if(!(other instanceof FactionUnit f)||f instanceof com.dsh.awr.guard.Guard)return InteractionResult.PASS;
            if(!p.level().isClientSide){
                if(!f.engineer()||!p.getUUID().equals(f.lord())){msg(p,"只能指定自己的工程技师");return InteractionResult.FAIL;}
                CustomData.update(DataComponents.CUSTOM_DATA,stack,t->{
                    if(t.hasUUID("Pilot")&&f.getUUID().equals(t.getUUID("Pilot"))){t.remove("Pilot");msg(p,"已恢复自动选人");}
                    else{t.putUUID("Pilot",f.getUUID());msg(p,"驾驶员 "+f.getUUID().toString().substring(0,4));}
                });
            }
            return InteractionResult.sidedSuccess(p.level().isClientSide);
        }
    }
    BlockPos station;
    boolean spent;
    int bursts;
    private static final EntityDataAccessor<Integer> SHOT=SynchedEntityData.defineId(Kestrel.class,EntityDataSerializers.INT);
    public int shot(){return entityData.get(SHOT);}
    public int lastShot,flash;
    boolean owned(UUID id){return id.equals(owner);}
    void arm(boolean ready){entityData.set(LOADED,ready);}
    public static boolean assemble(ServerLevel level,UUID owner,BlockPos factory,BlockPos spot,float yaw){
        var e=AwrMod.KESTREL.get().create(level);
        if(e==null)return false;
        e.register(owner,factory);e.park(spot,yaw);
        return level.addFreshEntity(e);
    }
    public boolean atFoundry(BlockPos factory){return factory.equals(station)&&!flying()&&!isVehicle();}
    void register(UUID id,BlockPos site){owner=id;station=site;}
    void park(BlockPos pos,float yaw){
        base=Vec3.atBottomCenterOf(pos);heading=yaw;
        moveTo(base.x,base.y,base.z,yaw,-10.1f);setDeltaMovement(Vec3.ZERO);
    }
    boolean blocked(ServerLevel l,BlockPos pos,float yaw){
        return obstacle(l,Vec3.atBottomCenterOf(pos).add(0,CENTER,0),yaw,0,10.1f)!=null;
    }
    String launch(ServerLevel l,FactionUnit pilot,BlockPos goal){
        if(!pilot.engineer()||pilot.lord()==null||pilot.dispatched()||!loaded()||path!=null||pilot.isPassenger()||!owned(pilot.lord())||pilot.distanceToSqr(this)>9)return "未就绪";
        var bad=runway(l);
        if(bad!=null)return "跑道受阻 "+bad.toShortString();
        pilot.getNavigation().stop();pilot.stopUsingItem();
        if(!pilot.startRiding(this,true))return "无法登机";
        path=new FlightPath(base,heading,Vec3.atBottomCenterOf(goal));
        progress=checked=0;warm=bursts=0;spent=released=false;lastStage="";
        message("驾驶员已登机 · 正在检查航线");return "";
    }
    public InteractionResult interact(Player p,InteractionHand hand){
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(p.isSpectator()||!p.getUUID().equals(owner))return InteractionResult.FAIL;
        if(station==null&&loaded()&&path==null&&p.isShiftKeyDown()&&p.getItemInHand(hand).isEmpty()){
            arm(false);p.getInventory().placeItemBackInInventory(new ItemStack(Items.TNT));
        }else message(path!=null?stage():station==null?"请在附近机场入库":level().getBlockState(station).is(com.dsh.awr.registry.AwrBlocks.FOUNDRY.get())?"请在铸造厂的车位调度中传送到机场":"已编入机场，持空袭令到机场下达任务");
        return InteractionResult.CONSUME;
    }
    private void strafe(ServerLevel l,FactionUnit pilot,FlightPath.Sample s){
        if(progress<path.over-54||progress>path.over-9||bursts>=24||tickCount%2!=0)return;
        int side=(bursts++%2==0?1:-1);
        entityData.set(SHOT,side*bursts);
        Vec3 muzzle=s.point().add(new Vec3(side*31/16d,.125,2.85).xRot(-getXRot()*Mth.DEG_TO_RAD).yRot(-getYRot()*Mth.DEG_TO_RAD));
        Vec3 aim=path.goal.add(0,1,0);
        Vec3 axis=aim.subtract(muzzle).normalize();
        double best=Double.MAX_VALUE;
        for(var v:l.getEntitiesOfClass(LivingEntity.class,new AABB(BlockPos.containing(path.goal)).inflate(11,6,11),pilot::canHarm)){
            Vec3 center=v.getBoundingBox().getCenter();
            if(!v.isAlive()||center.subtract(muzzle).normalize().dot(axis)<.91)continue;
            double d=center.distanceToSqr(path.goal);
            if(d<best&&l.clip(new ClipContext(muzzle,center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS){
                best=d;aim=center;
            }
        }
        if(best==Double.MAX_VALUE)aim=path.goal.add(path.velocity(progress).normalize().multiply(1,0,1).scale(5-bursts*.45));
        Vec3 end=muzzle.add(aim.subtract(muzzle).normalize().add(random.nextGaussian()*.045,random.nextGaussian()*.045,random.nextGaussian()*.045).normalize().scale(72));
        end=l.clip(new ClipContext(muzzle,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getLocation();
        LivingEntity hit=null;double near=muzzle.distanceToSqr(end);
        for(var v:l.getEntitiesOfClass(LivingEntity.class,new AABB(muzzle,end).inflate(1),v->v!=pilot&&v.isAlive()&&!v.isSpectator()&&v.isPickable())){
            var cut=v.getBoundingBox().inflate(.09).clip(muzzle,end);
            if(cut.isPresent()&&muzzle.distanceToSqr(cut.get())<near){near=muzzle.distanceToSqr(cut.get());end=cut.get();hit=v;}
        }
        if(hit!=null)hit.hurt(damageSources().mobProjectile(this,null),4f);
        var delta=end.subtract(muzzle);
        for(var viewer:l.players()){
            if(viewer.distanceToSqr(this)>256*256)continue;
            for(double i=0;i<delta.length();i+=2.2){
                var v=muzzle.add(delta.normalize().scale(i));
                l.sendParticles(viewer,net.minecraft.core.particles.ParticleTypes.CRIT,true,v.x,v.y,v.z,1,0,0,0,0);
            }
            l.sendParticles(viewer,net.minecraft.core.particles.ParticleTypes.FLAME,true,muzzle.x,muzzle.y,muzzle.z,4,.08,.08,.08,.02);
            l.sendParticles(viewer,net.minecraft.core.particles.ParticleTypes.POOF,true,end.x,end.y,end.z,4,.12,.12,.12,.04);
        }
        l.playSound(null,muzzle.x,muzzle.y,muzzle.z,SoundEvents.FIREWORK_ROCKET_BLAST,SoundSource.HOSTILE,3f,1.65f+random.nextFloat()*.2f);
    }
    boolean runwayClear(){
        return path!=null&&progress>48&&path.finals-progress>155;
    }
    private BlockPos runway(ServerLevel l){
        Direction d=Direction.fromYRot(heading);
        for(int i=-38;i<=38;i++){
            BlockPos b=BlockPos.containing(base).relative(d,i);
            for(int j=-2;j<=2;j++){
                var p=b.relative(d.getClockWise(),j);
                if(!l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP)||!l.getFluidState(p).isEmpty())return p;
            }
            for(int j=-7;j<=7;j++)for(int y=0;y<5;y++){
                var p=b.relative(d.getClockWise(),j).above(y);
                if(!l.getBlockState(p).getCollisionShape(l,p).isEmpty())return p;
            }
        }
        return null;
    }
    private BlockPos obstacle(ServerLevel l,Vec3 center,float yaw,float bank,float pitch){
        if(center.y+3>=l.getMaxBuildHeight()||!l.getWorldBorder().isWithinBounds(BlockPos.containing(center)))return BlockPos.containing(center);
        // Sample the hull and both wings in aircraft coordinates.
        for(int i=-3;i<=3;i++){
            Vec3 offset=new Vec3(i*1.95,0,i==0?0:1.45).zRot(-bank*Mth.DEG_TO_RAD).xRot(-pitch*Mth.DEG_TO_RAD).yRot(-yaw*Mth.DEG_TO_RAD);
            Vec3 a=center.add(offset);
            var box=new AABB(a.x-1,a.y-(i==0?1.85:.7),a.z-1,a.x+1,a.y+2,a.z+1);
            if(l.getBlockCollisions(this,box).iterator().hasNext())return BlockPos.containing(a);
        }
        return null;
    }
    private void ticket(ServerLevel l,Vec3 at){
        var p=BlockPos.containing(at);
        l.getChunkSource().addRegionTicket(AIR,new ChunkPos(p),4,BlockPos.containing(base));
    }
    private void stopFlight(){
        path=null;warm=0;checked=progress=0;entityData.set(RPM,0f);entityData.set(WHEEL,0f);entityData.set(BANK,0f);entityData.set(DOOR,0f);
        setDeltaMovement(Vec3.ZERO);setPos(base);setYRot(heading);setXRot(-10.1f);ejectPassengers();
    }
    private void abort(BlockPos at){message("航线受阻 "+at.toShortString()+" · 已取消，保留弹药");stopFlight();}
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int count){
        tx=x;ty=y;tz=z;ta=yaw;tb=pitch;blend=2;
    }
    @Override public void tick(){
        super.tick();
        if(level().isClientSide){
            if(lastShot!=shot()){lastShot=shot();flash=2;}else if(flash>0)flash--;
            oldProp=prop;prop+=entityData.get(RPM)*.82f;oldWheel=wheel;wheel+=entityData.get(WHEEL);
            if(blend>0){
                setPos(getX()+(tx-getX())/blend,getY()+(ty-getY())/blend,getZ()+(tz-getZ())/blend);
                setYRot(getYRot()+Mth.wrapDegrees(ta-getYRot())/blend);setXRot(getXRot()+(tb-getXRot())/blend);blend--;
            }
            oldDoor+=(door()-oldDoor)*.55f;oldBank+=(bank()-oldBank)*.55f;return;
        }
        if(path==null){
            if(station!=null&&tickCount%40==0&&level().hasChunkAt(station)
                &&(!(level().getBlockEntity(station) instanceof com.dsh.awr.worksite.AwrWorksiteBlockEntity site)||site.kind()!=com.dsh.awr.worksite.AwrWorksiteBlockEntity.Kind.FOUNDRY&&!site.airfield.hasCraft(getUUID()))){
                station=null;arm(false);
            }
            return;
        }
        var l=(ServerLevel)level();
        if(!(getFirstPassenger() instanceof FactionUnit pilot)||!pilot.isAlive()){
            if(progress==0){stopFlight();return;}
            message("驾驶员失去驾驶能力 · 任务中止");discard();return;
        }
        if(checked<path.end){
            for(int i=0;i<32&&checked<path.end;i++,checked+=1.25){
                var s=path.sample(checked);
                l.getChunkAt(BlockPos.containing(s.point()));
                var bad=obstacle(l,s.point(),s.yaw(),s.bank(),s.pitch());
                if(bad!=null){
                    if(progress==0 && Integer.bitCount(path.excluded)<15){
                        try{
                            path=new FlightPath(base,heading,path.goal,path.excluded|path.bearingBit);
                            checked=0;
                            if(Integer.bitCount(path.excluded)==1)message("原航线有障碍，正在改选进场方向");
                            return;
                        }catch(IllegalArgumentException noRoute){ /* No other valid approach. */ }
                    }
                    abort(bad);return;
                }
            }
            return;
        }
        if(warm<24){warm++;entityData.set(RPM,warm/24f);return;}
        if(progress==0||tickCount%8==0){ticket(l,position());ticket(l,path.sample(Math.min(path.end,progress+33)).point());}
        spent=true;
        var prev=position();
        double next=path.next(progress);
        
        progress=next;
        var s=path.sample(progress);
        setPos(s.point().add(0,-CENTER,0));setYRot(s.yaw());setXRot((float)-s.pitch());
        entityData.set(BANK,s.bank());entityData.set(WHEEL,progress<=32||progress>=path.touch?(float)(s.speed()*16/9):0);
        entityData.set(RPM,(float)Math.min(1,Math.max(0,(path.end-progress)/20)));
        setDeltaMovement(position().subtract(prev));fallDistance=0;
        if(!lastStage.equals(s.stage())){
            lastStage=s.stage();message(lastStage);
            if(progress>=path.touch)playSound(SoundEvents.WOOD_FALL,1.4f,.7f);
        }
        if(tickCount%6==0)playSound(SoundEvents.ELYTRA_FLYING,.4f,1.25f+(float)s.speed()*.27f);
        strafe(l,pilot,s);
        double offset=progress-path.release;
        entityData.set(DOOR,(float)(FlightPath.ease((offset+12)/10)-FlightPath.ease((offset-13)/10)));
        if(!released&&progress>=path.release&&loaded()){
            released=true;entityData.set(LOADED,false);
            Vec3 pos=path.sample(path.release).point().add(0,-1.35,0);
            var tnt=new PrimedTnt(l,pos.x,pos.y,pos.z,null);tnt.setDeltaMovement(path.velocity(path.release));AirBomb.arm(tnt);
            if(l.addFreshEntity(tnt)){message("已投弹");playSound(SoundEvents.IRON_TRAPDOOR_OPEN,1.2f,.8f);}
            else{entityData.set(LOADED,true);message("投放被取消");}
        }
        if(progress>=path.end){stopFlight();message("已着陆 · 驾驶员离机");}
    }
    protected void addAdditionalSaveData(CompoundTag t){
        if(station!=null)t.putLong("Station",station.asLong());t.putBoolean("Spent",spent);t.putInt("Bursts",bursts);
        if(owner!=null)t.putUUID("Owner",owner);
        if(base!=null)t.putLong("Base",BlockPos.containing(base).asLong());
        t.putFloat("Heading",heading);t.putBoolean("Loaded",loaded());
        if(path!=null){
            t.putBoolean("AdaptiveFlight",!path.legacy);t.putInt("ExcludedApproaches",path.excluded);t.putLong("Goal",BlockPos.containing(path.goal).asLong());t.putDouble("Progress",progress);
            t.putDouble("Checked",checked);t.putInt("Warm",warm);t.putBoolean("Released",released);
        }
    }
    protected void readAdditionalSaveData(CompoundTag t){
        station=t.contains("Station")?BlockPos.of(t.getLong("Station")):null;spent=t.getBoolean("Spent");bursts=t.getInt("Bursts");
        if(t.hasUUID("Owner"))owner=t.getUUID("Owner");
        base=t.contains("Base")?Vec3.atBottomCenterOf(BlockPos.of(t.getLong("Base"))):position();
        heading=t.getFloat("Heading");entityData.set(LOADED,t.getBoolean("Loaded"));
        if(t.contains("Goal")){
            path=new FlightPath(base,heading,Vec3.atBottomCenterOf(BlockPos.of(t.getLong("Goal"))),t.getInt("ExcludedApproaches"),!t.getBoolean("AdaptiveFlight")&&t.getDouble("Progress")>0);
            progress=t.getDouble("Progress");checked=t.getDouble("Checked");warm=t.getInt("Warm");released=t.getBoolean("Released");
        }
    }
}