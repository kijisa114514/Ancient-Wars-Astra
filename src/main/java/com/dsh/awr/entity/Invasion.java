package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import com.dsh.awr.core.KingdomCoreBlockEntity;
import com.dsh.awr.territory.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import java.util.*;

/** One calendar and one battle per kingdom core. No permanent chunk forcing. */
public final class Invasion {
    static final String KEY="AwrRaid", HOME="AwrRaidCore";
    private static final long DAY=24000;
    private static final TicketType<BlockPos> COLUMN=TicketType.create("awr_column",BlockPos::compareTo,100);
    private final ServerBossEvent bar=new ServerBossEvent(Component.empty(),BossEvent.BossBarColor.RED,BossEvent.BossBarOverlay.PROGRESS);
    private long due=-1;
    private int round,wave,delay,capture,elapsed,total,retry,missing;
    private UUID battle;
    private Direction outward=Direction.NORTH;
    private BlockPos objective,dock;
    private int height;
    private final Set<UUID> ids=new LinkedHashSet<>();
    private boolean warned;
    private int resume;
    public void start(ServerLevel l){if(due<0)due=l.getDayTime()+10*DAY;}
    public void hide(){bar.removeAllPlayers();}
    public void save(CompoundTag n){
        var t=new CompoundTag();n.put("Invasion",t);
        t.putLong("Due",due);t.putInt("Round",round);t.putBoolean("Warned",warned);
        if(battle==null)return;
        t.putUUID("Id",battle);t.putInt("Wave",wave);t.putInt("Delay",delay);t.putInt("Capture",capture);
        t.putInt("Elapsed",elapsed);t.putInt("Total",total);t.putInt("Dir",outward.get2DDataValue());
        if(dock!=null){t.putLong("Dock",dock.asLong());t.putInt("Height",height);}
        ListTag units=new ListTag();for(UUID id:ids){var tag=new CompoundTag();tag.putUUID("Id",id);units.add(tag);}t.put("Units",units);
    }
    public void load(CompoundTag n){
        if(!n.contains("Invasion"))return;
        var t=n.getCompound("Invasion");
        due=t.getLong("Due");round=t.getInt("Round");warned=t.getBoolean("Warned");
        ids.clear();dock=null;battle=null;
        if(!t.hasUUID("Id"))return;
        resume=60;battle=t.getUUID("Id");wave=t.getInt("Wave");delay=t.getInt("Delay");capture=t.getInt("Capture");
        elapsed=t.getInt("Elapsed");total=t.getInt("Total");outward=Direction.from2DDataValue(t.getInt("Dir"));
        if(t.contains("Dock")){dock=BlockPos.of(t.getLong("Dock"));height=t.getInt("Height");}
        for(var entry:t.getList("Units",10))ids.add(((CompoundTag)entry).getUUID("Id"));
    }
    private int waves(){return Math.min(6,3+(round-1)/2);}
    private void announce(ServerLevel l,String s){
        for(var p:bar.getPlayers()){
            p.displayClientMessage(Component.literal("§6[领地] §f"+s),false);
            p.playNotifySound(SoundEvents.RAID_HORN.value(),SoundSource.HOSTILE,.65f,1);
        }
    }
    public void stop(ServerLevel l){
        for(var id:ids){var e=l.getEntity(id);if(e!=null&&member(e))e.discard();}
        ids.clear();hide();battle=null;dock=null;wave=delay=capture=elapsed=missing=retry=0;
    }
    private void finish(ServerLevel l,boolean lost){
        announce(l,lost?"守城失败，敌军已占领核心。部队正在撤离。":"守城成功，敌军已撤退。");
        stop(l);warned=false;
        // Missed days do not create simultaneous raids.
        if(due<=l.getDayTime())due+=((l.getDayTime()-due)/(5*DAY)+1)*(5*DAY);
    }
    private boolean member(Entity e){
        var n=e.getPersistentData();return battle!=null&&n.hasUUID(KEY)&&battle.equals(n.getUUID(KEY))&&ids.contains(e.getUUID());
    }
    static boolean raider(Entity e){return e.getPersistentData().hasUUID(KEY);}
    static boolean stale(Entity e){
        if(!raider(e)||!(e.level() instanceof ServerLevel l)||e.tickCount%40!=0)return false;
        var p=BlockPos.of(e.getPersistentData().getLong(HOME));
        if(!l.hasChunkAt(p))return false;
        if(l.getBlockEntity(p) instanceof KingdomCoreBlockEntity c&&c.invasion.member(e))return false;
        e.discard();return true;
    }
    private void watch(ServerLevel l,TerritoryClaim t){
        double range=t.radiusChunks()*16+60;
        var audience=l.players().stream().filter(p->!p.isSpectator()&&p.distanceToSqr(Vec3.atCenterOf(objective))<=range*range).toList();
        for(var p:List.copyOf(bar.getPlayers()))if(!audience.contains(p))bar.removePlayer(p);
        for(var p:audience)if(!bar.getPlayers().contains(p))bar.addPlayer(p);
    }
    private void display(String title,float progress,BossEvent.BossBarColor color){
        bar.setColor(color);bar.setName(Component.literal(title));bar.setProgress(Math.clamp(progress,0f,1f));
    }
    private int edge(TerritoryClaim t,Direction d){
        int v=d.getAxis()==Direction.Axis.X?objective.getX():objective.getZ();
        return t.radiusChunks()*16+(d.getAxisDirection()==Direction.AxisDirection.POSITIVE?15-(v&15):v&15);
    }
    private void tickets(ServerLevel l,TerritoryClaim t,Direction side){
        int end=edge(t,side)+32;
        for(int i=0;i<=end+8;i+=16)l.getChunkSource().addRegionTicket(COLUMN,new ChunkPos(objective.relative(side,i)),2,objective);
    }
    public void tick(ServerLevel l,KingdomCoreBlockEntity core){
        objective=core.getBlockPos();
        long time=l.getDayTime();
        if(due<0){start(l);core.setChanged();}
        if(battle==null&&time<due-1200){if(!bar.getPlayers().isEmpty())hide();return;}
        var t=TerritoryManager.get(l).claimAt(objective);
        if(t==null||!t.owner().equals(core.owner())){if(battle!=null)stop(l);else hide();return;}
        if(l.getGameTime()%20==0||bar.getPlayers().isEmpty())watch(l,t);
        if(bar.getPlayers().isEmpty())return;
        if(battle==null&&time<due){
            if(!warned){announce(l,"斥候发现敌军，准备守城！");warned=true;core.setChanged();}
            display("入侵将至 · "+((due-time+19)/20)+" 秒",(due-time)/1200f,BossEvent.BossBarColor.YELLOW);return;
        }
        if(battle==null){
            battle=UUID.randomUUID();round++;wave=0;delay=0;
            outward=Direction.from2DDataValue(l.random.nextInt(4));
            core.setChanged();
        }
        if(resume>0){
            if(resume==60||resume==25)tickets(l,t,outward);
            resume--;return;
        }
        if(l.getGameTime()%40==0||elapsed==0)tickets(l,t,outward);
        if(++elapsed%20==0)core.setChanged();
        String title="第 "+round+" 次入侵 · ";
        if(ids.isEmpty()){
            if(delay>0){
                display(title+"下一波 "+((delay+19)/20)+" 秒",delay/400f,BossEvent.BossBarColor.YELLOW);delay--;return;
            }
            if(retry-->0)return;
            if(!spawn(l,t)){
                retry=60;outward=outward.getClockWise();tickets(l,t,outward);
                display(title+"敌军正在寻找集结地",1,BossEvent.BossBarColor.YELLOW);return;
            }
            core.setChanged();
        }
        var troops=new ArrayList<FactionUnit>();var engines=new ArrayList<SiegeEngine>();
        int absent=0;
        for(var id:ids){
            var e=l.getEntity(id);
            if(e==null){absent++;continue;}
            if(!e.isAlive()||!member(e))continue;
            if(e instanceof FactionUnit f)troops.add(f);
            if(e instanceof SiegeEngine v)engines.add(v);
        }
        boolean occupied=troops.stream().anyMatch(f->!f.isPassenger()&&f.distanceToSqr(Vec3.atCenterOf(objective))<=25);
        if(occupied)capture++;else capture=0;
        if(capture>=1200){finish(l,true);core.setChanged();return;}
        if(troops.isEmpty()&&absent>0&&missing++<60)return;
        if(!troops.isEmpty())missing=0;
        if(troops.isEmpty()||elapsed>=14400&&capture==0){
            for(var id:ids){var e=l.getEntity(id);if(e!=null&&member(e))e.discard();}
            ids.clear();capture=elapsed=missing=0;dock=null;
            if(wave>=waves())finish(l,false);
            else{delay=400;outward=outward.getClockWise();}
            core.setChanged();return;
        }
        if(elapsed>1200&&elapsed%100==0&&troops.size()<=2){
            for(var f:troops)f.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.GLOWING,110,0,false,false));
        }
        if(elapsed%10==0){
            String info=title+"第 "+wave+"/"+waves()+" 波 · 剩余 "+troops.size()+" 人";
            if(capture>0)display(info+" · 核心失守倒计时 "+((1200-capture+19)/20)+" 秒",capture/1200f,BossEvent.BossBarColor.PURPLE);
            else display(info,(float)troops.size()/Math.max(1,total),BossEvent.BossBarColor.RED);
            direct(l,troops,engines);
        }
    }
    private BlockPos ground(ServerLevel l,BlockPos p){
        if(!l.hasChunkAt(p)||!l.getWorldBorder().isWithinBounds(p))return null;
        var b=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p);
        return !l.isOutsideBuildHeight(b)&&l.getFluidState(b.below()).isEmpty()&&l.getBlockState(b.below()).isFaceSturdy(l,b.below(),Direction.UP)?b:null;
    }
    private boolean space(ServerLevel l,BlockPos p,double radius,double h){
        if(p==null)return false;
        var c=Vec3.atBottomCenterOf(p);
        var box=new AABB(c.x-radius,c.y,c.z-radius,c.x+radius,c.y+h,c.z+radius);
        if(!l.getWorldBorder().isWithinBounds(box)||!l.noCollision(box)||l.containsAnyLiquid(box))return false;
        var tm=TerritoryManager.get(l);
        for(var x:BlockPos.betweenClosed(BlockPos.containing(box.minX,p.getY(),box.minZ),BlockPos.containing(box.maxX,p.getY(),box.maxZ))){
            if(!l.hasChunkAt(x)||tm.claimContaining(x).isPresent()||!l.getBlockState(x.below()).isFaceSturdy(l,x.below(),Direction.UP))return false;
        }
        return true;
    }
    private void tag(Entity e){
        var n=e.getPersistentData();n.putUUID(KEY,battle);n.putLong(HOME,objective.asLong());ids.add(e.getUUID());
    }
    private FactionUnit soldier(ServerLevel l,BlockPos p,boolean bow,boolean elite){
        var f=AwrMod.FACTION_UNIT.get().create(l);
        f.configure("brigand",bow?"archer":elite?"knight":"soldier","",objective,null);
        f.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,outward.getOpposite().toYRot(),0);
        f.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(bow?Items.BOW:elite||round>1?Items.IRON_SWORD:Items.STONE_SWORD));
        f.setItemSlot(EquipmentSlot.OFFHAND,elite?new ItemStack(Items.SHIELD):ItemStack.EMPTY);
        double hp=22+2d*round+wave*2+(elite?8:0);
        f.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.min(1024,hp));f.setHealth(f.getMaxHealth());
        f.setPersistenceRequired();tag(f);
        if(!l.addFreshEntity(f)){ids.remove(f.getUUID());return null;}return f;
    }
    private SiegeEngine vehicle(ServerLevel l,BlockPos p,SiegeEngine.Type type){
        var v=AwrMod.SIEGE_ENGINE.get().create(l);v.setEngineType(type);v.setFaction("brigand");
        v.setTier(Math.min(4,(round-1)/2));v.setPersistenceRequired();
        v.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,outward.getOpposite().toYRot(),0);
        v.setYBodyRot(v.getYRot());v.setYHeadRot(v.getYRot());tag(v);
        if(!l.addFreshEntity(v)){ids.remove(v.getUUID());return null;}
        var driver=soldier(l,p,false,false);
        if(driver!=null)driver.setRole("engineer");
        if(driver==null||!driver.startRiding(v,true)){v.discard();ids.remove(v.getUUID());return null;}
        return v;
    }
    private void findWall(ServerLevel l,SiegeEngine v,int distance){
        dock=null;height=0;
        var flank=outward.getClockWise();
        for(int d=distance-6;d>=5;d--){
            var wall=ground(l,objective.relative(outward,d));
            var apron=ground(l,objective.relative(outward,d+5));
            if(wall==null||apron==null||wall.getY()-apron.getY()<2)continue;
            for(int x:new int[]{0,-2,2,-4,4,-6,6}){
                var p=ground(l,apron.relative(flank,x));if(p==null)continue;
                var site=new LadderSite(v,Vec3.atBottomCenterOf(p),outward.getOpposite());
                int h=site.detect();
                if(h>=2&&site.check(h,true)==null){dock=p;height=h;return;}
            }
        }
    }
    private boolean spawn(ServerLevel l,TerritoryClaim t){
        int edge=edge(t,outward);
        var side=outward.getClockWise();
        for(int offset:new int[]{0,6,-6,12,-12,18,-18})for(int gap:new int[]{16,20,12,24}){
            var p=ground(l,objective.relative(outward,edge+gap).relative(side,offset));
            if(!space(l,p,2.05,4))continue;
            List<BlockPos> line=new ArrayList<>();
            int count=Math.min(24,4+round+wave*2);
            for(int r=0;r<4&&line.size()<count;r++)for(int x:new int[]{-4,4,-6,6,-8,8,-10,10}){
                var q=ground(l,p.relative(side,x).relative(outward,gap>=20?-r*2:r*2));
                if(q!=null&&Math.abs(q.getY()-p.getY())<=3&&space(l,q,.38,2.1))line.add(q);
                if(line.size()==count)break;
            }
            if(line.size()<Math.min(count,6))continue;
            BlockPos crossing=null;
            Direction in=outward.getOpposite();
            for(int d=0;d<edge+gap-6;d++){
                BlockPos approach=ground(l,p.relative(in,d));
                if(approach==null)continue;
                if(Pontoon.scan(l,approach,in)>0){crossing=approach;break;}
            }
            var rear=crossing==null?p:ground(l,p.relative(outward,8));
            if(crossing!=null&&(!space(l,rear,2.1,4)||!space(l,p,3.24,4)))continue;
            var ladder=vehicle(l,rear,SiegeEngine.Type.HEAVY_LADDER);
            if(ladder==null)continue;
            if(crossing!=null){
                ladder.getPersistentData().putLong("AwrMoatApproach",crossing.asLong());
                var lead=vehicle(l,p,SiegeEngine.Type.PONTOON_BRIDGE);
                if(lead==null){
                    var driver=ladder.getController();
                    if(driver!=null){ids.remove(driver.getUUID());driver.discard();}
                    ids.remove(ladder.getUUID());ladder.discard();continue;
                }
                lead.getPersistentData().putLong("AwrBank",crossing.asLong());
            }
            findWall(l,ladder,edge+gap);
            wave++;elapsed=0;retry=0;
            for(int i=0;i<line.size();i++)soldier(l,line.get(i),i%4==3,i%4==1&&wave+round>=3);
            if(wave>1||round>1){
                for(int x:new int[]{13,-13,17,-17}){
                    var q=ground(l,p.relative(side,x));
                    if(!space(l,q,2.2,3.8))continue;
                    vehicle(l,q,wave==waves()?SiegeEngine.Type.CATAPULT_MOBILE:round>=3?SiegeEngine.Type.CANNON_MOBILE:SiegeEngine.Type.BALLISTA_MOBILE);break;
                }
            }
            total=(int)ids.stream().filter(id->l.getEntity(id) instanceof FactionUnit).count();
            String dir=switch(outward){case NORTH->"北";case SOUTH->"南";case EAST->"东";default->"西";};
            announce(l,"第 "+round+" 次入侵 · 第 "+wave+" 波从"+dir+"侧来袭，距边界 "+gap+" 格");
            return true;
        }
        return false;
    }
    private static final String BREACHED="AwrOverWall", WAIT="AwrRally";
    private void drive(ServerLevel l,SiegeEngine e,BlockPos goal){
        if(e.followingRoute()||e.getController()==null||e.ladderLocked()||!e.onGround())return;
        var delta=Vec3.atBottomCenterOf(goal).subtract(e.position());
        if(delta.horizontalDistance()<.25)return;
        if(elapsed%40!=10)return;
        if(delta.horizontalDistance()>40){
            var step=ground(l,BlockPos.containing(e.position().add(delta.normalize().scale(30))));
            if(step!=null)e.driveTo(step);
        }else e.driveTo(goal);
    }
    private void stageBridge(List<FactionUnit> troops,BlockPos b){
        int i=0,archers=0;
        for(var u:troops)if(!u.isPassenger()){
            int side=(i%2==0?5:-5);
            var q=b.relative(outward,6+i/2).relative(outward.getClockWise(),side);
            // Keep the middle clear for both rigs. Use a solid firing position on the near bank.
            if(u.isArcher()){
                int offset=(archers%2==0?-1:1)*(5+2*(archers/2));
                archers++;
                var flank=b.relative(outward.getClockWise(),offset);
                var l=(ServerLevel)u.level();
                if(Pontoon.bank(l,flank)&&l.noCollision(u,u.getBoundingBox().move(Vec3.atBottomCenterOf(flank).subtract(u.position()))))q=flank;
            }
            u.getPersistentData().putLong(WAIT,q.asLong());i++;
        }
    }
    private void direct(ServerLevel l,List<FactionUnit> troops,List<SiegeEngine> engines){
        SiegeEngine bridge=null;
        for(var vehicle:engines)if(vehicle.isBridge())bridge=vehicle;
        if(bridge==null||!bridge.ladderLocked()&&bridge.getController()==null){
            for(var rig:engines)if(rig.isLadder()&&!rig.ladderLocked()&&!rig.followingRoute()&&rig.getPersistentData().contains("AwrMoatApproach")){
                var bank=BlockPos.of(rig.getPersistentData().getLong("AwrMoatApproach"));
                if(rig.position().subtract(Vec3.atBottomCenterOf(bank)).dot(Vec3.atLowerCornerOf(outward.getNormal()))>=-2){
                    // Hold the approach if a bridge was lost before the assault crossed.
                    var normal=Vec3.atLowerCornerOf(outward.getNormal());
                    if(troops.stream().anyMatch(u->!u.isPassenger()&&u.position().subtract(Vec3.atBottomCenterOf(bank)).dot(normal)< -3))break;
                    stageBridge(troops,bank);
                    if(elapsed>=1200)elapsed=14400;
                    return;
                }
            }
        }
        if(bridge!=null&&!bridge.bridge.open()){
            var b=BlockPos.of(bridge.getPersistentData().getLong("AwrBank"));
            if(!bridge.ladderLocked()&&bridge.getController()!=null){
                if(bridge.distanceToSqr(Vec3.atBottomCenterOf(b))>.04)drive(l,bridge,b);
                else{
                    bridge.setYRot(Mth.approachDegrees(bridge.getYRot(),outward.getOpposite().toYRot(),24));
                    bridge.bridge.deploy();
                }
            }
            if(bridge.getController()!=null||bridge.ladderLocked()){
                stageBridge(troops,b);return;
            }
        }
        if(bridge!=null&&bridge.bridge.open()&&bridge.getController()!=null&&elapsed>1200
            &&troops.stream().allMatch(Entity::isPassenger)){
            bridge.getController().stopRiding();
        }
        SiegeEngine tower=null;
        for(var e:engines){
            if(e.isBridge())continue;
            if(e.isLadder())tower=e;
            else if(e.getController()!=null){
                var goal=ground(l,objective.relative(outward,dock==null?15:(int)Math.sqrt(dock.distSqr(objective))+4)
                    .relative(outward.getClockWise(),9));
                if(goal!=null&&e.getTarget()==null&&(bridge==null||elapsed>1000))drive(l,e,goal);
                if(elapsed>1200&&e.getTarget()==null&&troops.stream().allMatch(Entity::isPassenger))e.getController().stopRiding();
            }
        }
        boolean assault=tower!=null&&dock!=null;
        if(tower!=null&&tower.getController()!=null){
            if(!assault){
                var rally=ground(l,objective.relative(outward,10));
                if(rally!=null)drive(l,tower,rally);
                if(elapsed>600||tower.distanceToSqr(Vec3.atCenterOf(objective))<144)tower.getController().stopRiding();
            }else if(!tower.ladderLocked()){
                if(tower.distanceToSqr(Vec3.atBottomCenterOf(dock))>.04)drive(l,tower,dock);
                else{
                    float yaw=outward.getOpposite().toYRot();
                    tower.setYRot(Mth.approachDegrees(tower.getYRot(),yaw,24));
                    if(tower.ladder.stopped()&&Math.abs(Mth.wrapDegrees(tower.getYRot()-yaw))<1){
                        var error=tower.ladder.raise(height);
                        if(error!=null&&elapsed%100==0)com.dsh.awr.AwrMod.LOGGER.info("Ladder check {}",error);
                    }
                }
            }else if(tower.ladder.ready())tower.getController().stopRiding();
        }
        if(bridge!=null&&bridge.bridge.open()&&tower!=null&&tower.getController()!=null&&elapsed<1200){
            double along=tower.position().subtract(bridge.position()).dot(Vec3.atLowerCornerOf(outward.getOpposite().getNormal()));
            if(along<bridge.bridge.gap()+5){stageBridge(troops,bridge.blockPosition());return;}
        }
        int i=0;
        for(var u:troops){
            if(u.isPassenger())continue;
            var data=u.getPersistentData();
            if(bridge!=null&&bridge.bridge.open()&&!data.getBoolean(BREACHED)&&!u.crossing.controlsMove()){
                var f=outward.getOpposite();
                double z=u.position().subtract(bridge.position()).dot(Vec3.atLowerCornerOf(f.getNormal()));
                double side=u.position().subtract(bridge.position()).dot(Vec3.atLowerCornerOf(f.getClockWise().getNormal()));
                int lane=side<0?-1:1;
                if(z<bridge.bridge.gap()+4.0){
                    var start=bridge.blockPosition().relative(f,-6).relative(f.getClockWise(),lane);
                    var end=bridge.blockPosition().relative(f,bridge.bridge.gap()+6).relative(f.getClockWise(),lane);
                    data.putLong(WAIT,((z<0&&Math.abs(side)>1.9)||z< -7.8?start:end).asLong());
                    data.putLong("AwrBridgeUntil",l.getGameTime()+12);
                    continue;
                }
            }
            if(assault&&data.getBoolean(BREACHED)&&u.getY()<dock.getY()+1.5
                &&u.position().subtract(Vec3.atBottomCenterOf(dock)).dot(Vec3.atLowerCornerOf(outward.getNormal()))>-5)
                data.remove(BREACHED);
            if(!assault||data.getBoolean(BREACHED)||elapsed>2400&&!tower.ladder.ready()){
                data.remove(WAIT);continue;
            }
            if(u.getY()>=dock.getY()+height-.25&&!u.crossing.controlsMove()){
                data.putBoolean(BREACHED,true);data.remove(WAIT);continue;
            }
            int x=((i&1)==0?1:-1)*(3+(i/2)%5);
            BlockPos rally=dock.relative(outward,6+i/10*2).relative(outward.getClockWise(),x);
            i++;
            data.putLong(WAIT,rally.asLong());
            if(tower.ladder.ready()&&!u.crossing.controlsMove()){
                if(u.distanceToSqr(tower)<27*27)u.crossing.command(tower.ladder);
            }
        }
    }
    static void landed(FactionUnit u,HeavyLadder b){
        if(!raider(u))return;
        var n=u.getPersistentData();
        n.remove(WAIT);n.putBoolean(BREACHED,true);
        var forward=Direction.fromYRot(b.e.getYRot());
        n.putInt("AwrCrest",forward.get2DDataValue()+1);
        n.putInt("AwrSteps",23);
    }
    static boolean advance(FactionUnit u){
        var n=u.getPersistentData();
        if(u.crossing.tick(null))return true;
        if(n.getInt("AwrSteps")>0){
            int steps=n.getInt("AwrSteps");
            var dir=Direction.from2DDataValue(n.getInt("AwrCrest")-1);
            var step=Vec3.atLowerCornerOf(dir.getNormal()).scale(.175);
            var box=u.getBoundingBox().move(step).deflate(.01);
            if(u.level().noCollision(u,box)){
                u.getNavigation().stop();
                u.setYRot(dir.toYRot());u.setYBodyRot(dir.toYRot());
                u.setDeltaMovement(step.x,u.getDeltaMovement().y,step.z);
                n.putInt("AwrSteps",steps-1);return true;
            }
            n.remove("AwrSteps");
        }
        boolean staging=n.contains(WAIT);
        var goal=staging?BlockPos.of(n.getLong(WAIT)):u.getHome();
        if(goal==null)return false;
        if(staging&&n.getLong("AwrBridgeUntil")>u.level().getGameTime()){
            u.setTarget(null);
            u.getNavigation().stop();
            var delta=Vec3.atBottomCenterOf(goal).subtract(u.position()).multiply(1,0,1);
            if(delta.horizontalDistance()>.25){
                var step=delta.normalize().scale(.17);
                float angle=(float)Math.toDegrees(Math.atan2(-step.x,step.z));
                u.setYRot(angle);u.setYBodyRot(angle);u.setYHeadRot(angle);
                u.setDeltaMovement(step.x,u.getDeltaMovement().y,step.z);
            }
            return true;
        }
        var t=u.getTarget();
        boolean ranged=u.isArcher();
        double reach=ranged?u.spottingRange():8;
        if(t!=null&&(!u.canHarm(t)||u.distanceToSqr(t)>reach*reach||!u.hasLineOfSight(t))){
            u.setTarget(null);t=null;
        }
        if(t==null&&ranged){
            var attacker=u.getLastHurtByMob();
            if(attacker!=null&&u.tickCount-u.getLastHurtByMobTimestamp()<100&&u.canHarm(attacker)
                &&u.distanceToSqr(attacker)<=reach*reach&&u.hasLineOfSight(attacker)){
                t=attacker;u.setTarget(t);
            }
        }
        if(t==null&&u.tickCount%10==0){
            double range=ranged?reach:6;
            t=u.level().getEntitiesOfClass(LivingEntity.class,u.getBoundingBox().inflate(range),
                v->u.canHarm(v)&&(!ranged||u.distanceToSqr(v)<=range*range)&&u.hasLineOfSight(v)&&(ranged||Math.abs(u.getY()-v.getY())<2.5))
                .stream().min(Comparator.comparingDouble(v->u.distanceToSqr(v))).orElse(null);
            if(t!=null)u.setTarget(t);
        }
        if(t!=null)return true;
        if(u.tickCount%20!=0)return true;
        var end=Vec3.atBottomCenterOf(goal);
        var d=end.subtract(u.position());
        if(d.lengthSqr()<(staging?3:8)){u.getNavigation().stop();return true;}
        if(d.length()>19)end=u.position().add(d.normalize().scale(16));
        u.getNavigation().moveTo(end.x,end.y,end.z,1.1);
        return true;
    }
}

