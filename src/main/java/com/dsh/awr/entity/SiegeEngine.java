package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import com.dsh.awr.combat.ArrowBallistics;
import com.dsh.awr.combat.FactionRelations;
import com.dsh.awr.menu.SiegeEngineMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import com.dsh.awr.siege.SiegeAmmoPolicy;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import com.dsh.awr.entity.SiegeProjectile.Round;

public class SiegeEngine extends CrewedVehicle implements net.minecraft.world.entity.PlayerRideableJumping {
    public enum Type {
        CATAPULT("catapult", "catapult_stand", "catapult_stand_fixed", "catapult", 80, false),
        CATAPULT_STAND_TURRET("catapult_stand_turret", "catapult_stand_turret", "catapult_stand_turret", "catapult", 80, false),
        CATAPULT_MOBILE("catapult_mobile", "catapult_mobile", "catapult_mobile_fixed", "catapult", 80, true),
        CATAPULT_MOBILE_TURRET("catapult_mobile_turret", "catapult_mobile_turret", "catapult_mobile_turret", "catapult", 80, true),
        BALLISTA("ballista", "ballista_stand", "ballista_stand", "ballista", 40, false),
        BALLISTA_STAND_TURRET("ballista_stand_turret", "ballista_stand_turret", "ballista_stand", "ballista", 40, false),
        BALLISTA_MOBILE("ballista_mobile", "ballista_mobile", "ballista_mobile", "ballista", 40, true),
        BALLISTA_MOBILE_TURRET("ballista_mobile_turret", "ballista_mobile_turret", "ballista_mobile", "ballista", 40, true),
        BATTERING_RAM("battering_ram", "battering_ram", "battering_ram", "battering_ram", 32, true),
        CANNON("cannon", "cannon_stand", "cannon", "cannon", 100, false),
        CANNON_STAND_TURRET("cannon_stand_turret", "cannon_stand_turret", "cannon", "cannon", 100, false),
        CANNON_MOBILE("cannon_mobile", "cannon_mobile", "cannon", "cannon", 100, true),
        HWACHA("hwacha", "hwacha", "hwacha", "hwacha", 260, true),
        TREBUCHET("trebuchet", "trebuchet_stand", "trebuchet", "trebuchet", 120, false),
        TREBUCHET_STAND_TURRET("trebuchet_stand_turret", "trebuchet_stand_turret", "trebuchet", "trebuchet", 120, false),
        TREBUCHET_MOBILE("trebuchet_mobile", "trebuchet_mobile", "trebuchet_mobile", "trebuchet", 120, true),
        TREBUCHET_GIANT("trebuchet_giant", "trebuchet_giant", "trebuchet", "trebuchet", 165, false),
        CHEST_CART("chest_cart", "chest_cart", "chest_cart", "chest_cart", 0, true),
        BOAT_BALLISTA("boat_ballista", "boat_ballista", "boat_ballista", "ballista", 40, true),
        BOAT_CATAPULT("boat_catapult", "boat_catapult", "boat_catapult", "catapult", 80, true),
        PAK36("pak36", "pak36", "brassworks", "cannon", 50, true),
        ZIS3("zis3", "zis3", "brassworks", "cannon", 70, true),
        MAXIM_M1910("maxim_m1910", "maxim_m1910", "brassworks", "ballista", 92, false),
        FLAK_41_5CM("flak_41_5cm", "flak_41_5cm", "brassworks", "cannon", 88, false),
        FLAK_41("flak_41", "flak_41", "brassworks", "cannon", 84, false),
        M2_60MM("m2_60mm", "m2_60mm", "brassworks", "cannon", 64, false),
        T35("t35", "t35", "brassworks", "cannon", 210, true),
        M50_ONTOS("m50_ontos", "m50_ontos", "brassworks", "cannon", 360, true),
        BOAT_TRANSPORT("boat_transport", "boat_transport", "boat_transport", "boat_transport", 0, true),
        HEAVY_LADDER("heavy_ladder","heavy_ladder","guild","heavy_ladder",100,true),
        PONTOON_BRIDGE("pontoon_bridge","pontoon_bridge","guild","pontoon_bridge",100,true);

        public final String id, legacy, texture, iconId;
        private final String familyId;
        public final int cooldown;
        public final float arrowDamage;
        public final boolean mobile, boat, turret, cargo;

        Type(String id, String legacy, String texture, String family, int cooldown, boolean mobile) {
            this.id=id;
            this.legacy=legacy;
            this.texture=texture;
            this.iconId="awr:"+id;
            this.familyId=family;
            this.cooldown=cooldown;
            this.arrowDamage=family.equals("ballista") ? 14 : 4;
            this.mobile=mobile;
            this.boat=id.startsWith("boat_");
            this.turret=brass() && !id.equals("m2_60mm") || id.endsWith("_turret") || id.equals("boat_ballista");
            this.cargo=cooldown==0;
        }

        public boolean brass(){return texture.equals("brassworks");}
        public boolean tank(){return this==T35 || this==M50_ONTOS;}
        public Type family() { return valueOf(familyId.toUpperCase(Locale.ROOT)); }
        public static Type parse(String id) {
            for (Type type : values())
                if (type.id.equalsIgnoreCase(id) || type.legacy.equalsIgnoreCase(id)) return type;
            return null;
        }

        public static Type byId(String id) {
            Type type = parse(id);
            return type == null ? BALLISTA : type;
        }
    }
    private static final EntityDataAccessor<Integer> LADDER = SynchedEntityData.defineId(SiegeEngine.class,EntityDataSerializers.INT);
    public final HeavyLadder ladder=new HeavyLadder(this);
    public boolean isLadder(){return getEngineType()==Type.HEAVY_LADDER;}
    public final Pontoon bridge=new Pontoon(this);
    public boolean isBridge(){return getEngineType()==Type.PONTOON_BRIDGE;}
    public boolean engineering(){return isBridge()||isLadder();}
    @Override public void remove(RemovalReason reason){
        if(reason.shouldDestroy()&&isBridge())bridge.clear();
        super.remove(reason);
    }
    public boolean ladderLocked(){return engineering()&&ladderState()!=0;}
    public int ladderState(){return entityData.get(LADDER);}
    void ladderState(int state){entityData.set(LADDER,state);}
    private static final EntityDataAccessor<Float> PITCH = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AIM = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> RELOAD = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.INT);
    private final net.minecraft.world.SimpleContainer[] holds=new net.minecraft.world.SimpleContainer[4];
    net.minecraft.world.SimpleContainer hold(int index) {
        if (holds[index]==null) holds[index]=new net.minecraft.world.SimpleContainer(54) {
            @Override public boolean stillValid(Player p) {
                return SiegeEngine.this.isAlive() && p.distanceToSqr(SiegeEngine.this)<=64;
            }
        };
        return holds[index];
    }
    public boolean openHold(Player p,int index) {
        if (!getEngineType().cargo || index<0 || index>=4 || !(p instanceof ServerPlayer sp) || !hold(index).stillValid(p)) return false;
        return sp.openMenu(new SimpleMenuProvider((id,inv,player) ->
                net.minecraft.world.inventory.ChestMenu.sixRows(id,inv,hold(index)),
                icon().getHoverName().copy().append(" · "+(index+1)+"/4"))).isPresent();
    }
    @Override public boolean isControlledByLocalInstance() {
        return getOperator() instanceof Player p ? p.isLocalPlayer() : !level().isClientSide;
    }
    @Override public boolean isPushedByFluid() { return !getEngineType().boat; }

    public float wheel, oldWheel;
    // Client-side distance at the draw handles, including the arc during a turn.
    private float haul,oldHaul,effort,oldEffort;
    public float haulDistance(float partial){return Mth.lerp(partial,oldHaul,haul);}
    public float haulEffort(float partial){return Mth.lerp(partial,oldEffort,effort);}
    private float aimYaw;
    private boolean initialized;

    private static final double SEARCH_RANGE = 64.0D;
    private static final float BASE_STEP = 1.6f;
    private static final float AIM_TOLERANCE_DEG = 1.5F;

    private static final EntityDataAccessor<String> DATA_TYPE =
            SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_FACTION =
            SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<Integer> TIER=SynchedEntityData.defineId(SiegeEngine.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KITS=SynchedEntityData.defineId(SiegeEngine.class,EntityDataSerializers.INT);
    public int tier() { return entityData.get(TIER); }
    public void setTier(int value) {
        entityData.set(TIER,Mth.clamp(value,1,5));
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(80+20*(tier()-1));
        setHealth(getMaxHealth());
    }
    private boolean kit(int index) { return (entityData.get(KITS)&(1<<index))!=0; }
    public int reloadDuration() {
        int duration=getEngineType().cooldown;
        int burst=switch(getEngineType()){case HWACHA -> 180;case T35 -> 80;case MAXIM_M1910 -> 60;case M50_ONTOS -> 100;case FLAK_41_5CM -> 36;case M2_60MM -> 38;default -> 0;};
        return kit(2) ? burst+(duration-burst)*3/4 : duration;
    }
    private float limitElevation(float angle) {
        return Mth.clamp(angle,-25-(kit(4)?10:0)-(kit(6)?20:0),65+(kit(4)?10:0)+(kit(5)?15:0));
    }
    @Override protected net.minecraft.world.InteractionResult mobInteract(Player p,net.minecraft.world.InteractionHand hand) {
        ItemStack stack=p.getItemInHand(hand);
        if(p.isShiftKeyDown()&&stack.is(net.minecraft.world.item.Items.IRON_PICKAXE)){
            if(level() instanceof net.minecraft.server.level.ServerLevel l)Deployment.crew(l,p,this);
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(engineering()&&stack.isEmpty()&&!ladderLocked()&&p.isShiftKeyDown()){
            if(!level().isClientSide)board(p);
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(engineering()&&(stack.isEmpty()||ladderLocked())){
            if(isBridge())bridge.use(p);else if(!level().isClientSide)ladder.use(p);
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
        }
        for(int i=0;i<AwrMod.VEHICLE_KITS.size();i++) if (stack.is(AwrMod.VEHICLE_KITS.get(i).get())) {
            if (!"player".equals(getFaction()) || kit(i) || (i==0 && !getEngineType().mobile) ||
                    (i>0 && i<7 && getEngineType().cargo) || (i>=7 && (kit(7)||kit(8)||kit(9))))
                return net.minecraft.world.InteractionResult.FAIL;
            if(!level().isClientSide) {
                entityData.set(KITS,entityData.get(KITS)|(1<<i));
                if(i>=7) getAttribute(Attributes.ARMOR).setBaseValue(13+3*(i-7));
                if(!p.getAbilities().instabuild) stack.shrink(1);
                playSound(net.minecraft.sounds.SoundEvents.ANVIL_USE,0.5f,1.2f);
            }
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(p,hand);
    }

    @Override public net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        var type=getEngineType();
        switch(type){
            case PONTOON_BRIDGE: return net.minecraft.world.entity.EntityDimensions.scalable(6.5f,3.4f);
            case HEAVY_LADDER: return net.minecraft.world.entity.EntityDimensions.scalable(4.25f,3.55f);
            case PAK36: return net.minecraft.world.entity.EntityDimensions.scalable(1.7f,1.2f);
            case ZIS3: return net.minecraft.world.entity.EntityDimensions.scalable(2.1f,1.5f);
            case MAXIM_M1910: return net.minecraft.world.entity.EntityDimensions.scalable(2.4f,1.25f);
            case FLAK_41_5CM: return net.minecraft.world.entity.EntityDimensions.scalable(2.8f,2.1f);
            case FLAK_41: return net.minecraft.world.entity.EntityDimensions.scalable(3.3f,2.6f);
            case M2_60MM: return net.minecraft.world.entity.EntityDimensions.scalable(1.0f,1.1f);
            case T35: return net.minecraft.world.entity.EntityDimensions.scalable(3.38f,3.3f);
            case M50_ONTOS: return net.minecraft.world.entity.EntityDimensions.scalable(2.74f,2.81f);
            default: break;
        }
        float w=switch(type) {
            case BALLISTA,BALLISTA_STAND_TURRET,CANNON,CANNON_STAND_TURRET -> 1.2f;
            case CANNON_MOBILE -> 1.9f;
            case TREBUCHET_GIANT -> 5;
            case HWACHA,TREBUCHET,CATAPULT -> 2;
            default -> 2.7f;
        };
        float h=switch(type) {
            case TREBUCHET_GIANT -> 5;
            case TREBUCHET_STAND_TURRET,TREBUCHET_MOBILE -> 2.7f;
            case BATTERING_RAM -> 2.1f;
            case CHEST_CART -> 1.8f;
            case CATAPULT -> 1.7f;
            case CANNON_STAND_TURRET -> 1.6f;
            case CANNON_MOBILE -> 1.5f;
            case HWACHA,TREBUCHET,CATAPULT_MOBILE,CATAPULT_MOBILE_TURRET,CATAPULT_STAND_TURRET -> 2;
            default -> 1.4f;
        };
        return net.minecraft.world.entity.EntityDimensions.scalable(w,h);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> field) {
        super.onSyncedDataUpdated(field);
        if (DATA_TYPE.equals(field)||PACKED.equals(field)) {
            refreshDimensions();
            updateHull();
            var step=getAttribute(Attributes.STEP_HEIGHT);
            if(step!=null)step.setBaseValue(landMobile()?1.0:.6);
        }
    }

    private static final EntityDataAccessor<Integer> AMMO=SynchedEntityData.defineId(SiegeEngine.class,EntityDataSerializers.INT);
    public int modes() {
        return switch(getEngineType().family()) {
            case CANNON -> 4;
            case CATAPULT,TREBUCHET -> 3;
            default -> 1;
        };
    }
    public int mode() { return entityData.get(AMMO); }
    public boolean selectAmmo(Player player) {
        if (modes()==1 || (getOperator()!=player && !(getOperator() instanceof FactionUnit && "player".equals(getFaction()))
                && !(getOperator()==null && "player".equals(getFaction())))) return false;
        entityData.set(AMMO,(mode()+1)%modes());
        return true;
    }
    public String ammoLabel() {
        if (mode()==0) return "auto";
        return selectedShell(16,false).name().toLowerCase(Locale.ROOT);
    }
    private SiegeAmmoPolicy.Shell selectedShell(double distance,boolean cover) {
        if (getEngineType().family()==Type.CANNON) return switch(mode()) {
            case 1 -> SiegeAmmoPolicy.cannonShell(16,true);
            case 2 -> SiegeAmmoPolicy.cannonShell(10,false);
            case 3 -> SiegeAmmoPolicy.cannonShell(24,false);
            default -> SiegeAmmoPolicy.cannonShell(distance,cover);
        };
        return SiegeAmmoPolicy.catapultShell(mode()==1 || (mode()==0 && cover));
    }

    private int cooldown;
    private int scanCooldown;
    private int windup;
    private java.util.UUID pendingOperator;
    public int releaseTick() {
        return switch(getEngineType().family()) {
            case TREBUCHET -> getEngineType()==Type.TREBUCHET_GIANT ? 30 : 24;
            case CATAPULT -> 18;
            case BALLISTA -> 5;
            case BATTERING_RAM -> 17;
            default -> 0;
        };
    }
    private void beginAttack(LivingEntity operator) {
        attackTarget=getTarget()==null?null:getTarget().getUUID();
        if(getEngineType().brass()){
            pendingOperator=operator.getUUID();
            brassTime=0;
            brassVolley(operator);
            if(getEngineType()==Type.T35)brassTime=-1;
            return;
        }
        windup=releaseTick();
        pendingOperator=operator.getUUID();
        if (windup==0) releaseAttack();
    }
    private void releaseAttack() {
        LivingEntity operator=getOperator();
        if (!isAlive() || operator==null || !operator.getUUID().equals(pendingOperator)) return;
        if (operator instanceof Player p) fireLook(p);
        else {
            LivingEntity target=getTarget();
            if (aligned(target)) fireAt(target,operator);
        }
    }
    @Override public boolean shouldRiderSit() {return !packed()&&switch(getEngineType()){case HWACHA,PAK36,ZIS3,M2_60MM,FLAK_41,FLAK_41_5CM -> false;default -> true;};}

    private float aimError = 180.0F;
    private float visualPitch;

    // Register stable part ids before the client receives the synced engine type.
    private final TankHull[] hull={new TankHull(this,-2),new TankHull(this,-1),new TankHull(this,1),new TankHull(this,2)};
    @Override public boolean isMultipartEntity(){return true;}
    @Override public TankHull[] getParts(){return hull;}
    @Override public void setId(int id){
        super.setId(id);
        if(hull!=null)for(int i=0;i<hull.length;i++)hull[i].setId(id+1+i);
    }
    @Override public boolean canBeCollidedWith(){return isAlive()&&getEngineType().tank();}
    private void updateHull(){if(hull!=null)for(var part:hull)part.update();}

    public SiegeEngine(EntityType<? extends SiegeEngine> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        setId(ENTITY_COUNTER.getAndAdd(hull.length+1)+1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 80.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE,1.0D)
                .add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE,1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.FOLLOW_RANGE, SEARCH_RANGE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PACKED,false);builder.define(LADDER,0);
        builder.define(DATA_TYPE, Type.BALLISTA.id);
        builder.define(DATA_FACTION, "");
        builder.define(AMMO,0);
        builder.define(TIER,1);
        builder.define(KITS,0);
        builder.define(PITCH, 0f);
        builder.define(AIM, 0f);
        builder.define(RELOAD, 0);
        for(var channel:MOUNT_DATA)builder.define(channel,0);
    }

    @Override public boolean canJump() { return engineering()?getOperator() instanceof Player:!getEngineType().cargo && getCooldown()==0; }
    @Override public void onPlayerJump(int charge) {}
    @Override public void handleStartJump(int charge) {
        if (getOperator() instanceof Player p){if(isBridge())bridge.use(p);else if(isLadder())ladder.key(p);else playerFire(p);}
    }
    @Override public void handleStopJump() {}

    public boolean board(Player p) {
        if(ladderLocked()||deployment.active()||engineering()&&!"player".equals(getFaction()))return false;
        if (!isAlive() || p.distanceToSqr(this)>64 || p.isSpectator()) return false;
        if (getOperator()==p) return true;
        if (p.isPassenger() || (getController()!=null && !"player".equals(FactionRelations.normalize(getFaction())))) return false;
        if (getController()!=null) getController().stopRiding();
        if (!canAddPassenger(p) || !p.startRiding(this,true)) return false;
        if(getOperator()==p) { setTarget(null); if(!initialized){aimYaw=getYRot();initialized=true;} syncAim(); }
        return true;
    }
    @Override protected boolean canAddPassenger(net.minecraft.world.entity.Entity passenger) {
        if(ladderLocked())return false;
        if(deployment.active())return passenger instanceof FactionUnit w && deployment.assigned(w)&&getPassengers().isEmpty();
        return super.canAddPassenger(passenger) || (getEngineType()==Type.BOAT_TRANSPORT &&
                passenger instanceof Player && getPassengers().size()<4);
    }
    // Coordinates in model pixels relative to the yaw pivot. The seated hips are 10 px above the feet.
    private static final java.util.Map<Type,Vec3> STATIONS=new java.util.EnumMap<>(Type.class);
    static {
        STATIONS.put(Type.PONTOON_BRIDGE,new Vec3(2.8,1.9,-1.1));
        STATIONS.put(Type.HEAVY_LADDER,new Vec3(1.86,1.45,-1.72));
        STATIONS.put(Type.PAK36,new Vec3(10/16d,0/16d,-13/16d));
        STATIONS.put(Type.ZIS3,new Vec3(12/16d,0/16d,-18/16d));
        STATIONS.put(Type.MAXIM_M1910,new Vec3(0/16d,0/16d,-13/16d));
        STATIONS.put(Type.FLAK_41_5CM,new Vec3(13/16d,6/16d,-14/16d));
        STATIONS.put(Type.FLAK_41,new Vec3(16/16d,12/16d,-19/16d));
        STATIONS.put(Type.M2_60MM,new Vec3(9/16d,0/16d,-6/16d));
        STATIONS.put(Type.T35,new Vec3(0,0.58,0));
        STATIONS.put(Type.M50_ONTOS,new Vec3(0,0.32,0));
        STATIONS.put(Type.CATAPULT,new Vec3(13/16d,3/16d,-19/16d));
        STATIONS.put(Type.CATAPULT_STAND_TURRET,new Vec3(13/16d,5/16d,-19/16d));
        STATIONS.put(Type.CATAPULT_MOBILE,new Vec3(13/16d,7/16d,-19/16d));
        STATIONS.put(Type.CATAPULT_MOBILE_TURRET,new Vec3(13/16d,9/16d,-19/16d));
        STATIONS.put(Type.BALLISTA,new Vec3(13/16d,3/16d,-22/16d));
        STATIONS.put(Type.BALLISTA_STAND_TURRET,new Vec3(13/16d,5/16d,-22/16d));
        STATIONS.put(Type.BALLISTA_MOBILE,new Vec3(13/16d,7/16d,-22/16d));
        STATIONS.put(Type.BALLISTA_MOBILE_TURRET,new Vec3(13/16d,9/16d,-22/16d));
        STATIONS.put(Type.BATTERING_RAM,new Vec3(18/16d,7/16d,-22/16d));
        STATIONS.put(Type.CANNON,new Vec3(13/16d,3/16d,-19/16d));
        STATIONS.put(Type.CANNON_STAND_TURRET,new Vec3(13/16d,5/16d,-19/16d));
        STATIONS.put(Type.CANNON_MOBILE,new Vec3(13/16d,7/16d,-19/16d));
        STATIONS.put(Type.HWACHA,new Vec3(0/16d,0/16d,-43/16d));
        STATIONS.put(Type.TREBUCHET,new Vec3(13/16d,3/16d,-19/16d));
        STATIONS.put(Type.TREBUCHET_STAND_TURRET,new Vec3(13/16d,5/16d,-19/16d));
        STATIONS.put(Type.TREBUCHET_MOBILE,new Vec3(13/16d,7/16d,-19/16d));
        STATIONS.put(Type.TREBUCHET_GIANT,new Vec3(30/16d,3/16d,-39/16d));
        STATIONS.put(Type.BOAT_BALLISTA,new Vec3(13/16d,10/16d,-22/16d));
        STATIONS.put(Type.BOAT_CATAPULT,new Vec3(13/16d,8/16d,-19/16d));
    }
    private float shownYaw,prevYaw,shownPitch,prevPitch;
    private boolean received;
    public float interpolatedTurret(float partial){return Mth.rotLerp(partial,prevYaw,shownYaw);}
    public float interpolatedPitch(float partial){return Mth.lerp(partial,prevPitch,shownPitch);}
    public float stationYaw(){return getYRot()+relativeYaw();}
    private void animateAim(){
        if(!received){shownYaw=relativeYaw();shownPitch=getVisualPitch();received=true;}
        prevYaw=shownYaw;
        prevPitch=shownPitch;
        shownYaw=Mth.approachDegrees(shownYaw,relativeYaw(),turnRate()+4);
        shownPitch=Mth.approach(shownPitch,getVisualPitch(),4);
    }
    private Vec3 tilted(Vec3 worldOffset){
        float a=getYRot()*Mth.DEG_TO_RAD;
        return worldOffset.yRot(a).zRot(-slopeRoll(1)*Mth.DEG_TO_RAD)
                .xRot(slopePitch(1)*Mth.DEG_TO_RAD).yRot(-a).add(0,slopeLift(1),0);
    }
    @Override protected void positionRider(net.minecraft.world.entity.Entity passenger, net.minecraft.world.entity.Entity.MoveFunction move) {
        Type t=getEngineType();
        if(packed()){
            Vec3 off=tilted(new Vec3(0,0,3.55).yRot(-getYRot()*Mth.DEG_TO_RAD));
            move.accept(passenger,getX()+off.x,getY()+off.y,getZ()+off.z);
            passenger.setYRot(getYRot());passenger.setYHeadRot(getYRot());passenger.setYBodyRot(getYRot());return;
        }
        if(!t.cargo) {
            float heading=(engineering()||t.tank()||t==Type.HWACHA)?getYRot():stationYaw();
            Vec3 offset=STATIONS.get(t).yRot(-heading*Mth.DEG_TO_RAD);
            if(landMobile()&&!ladderLocked())offset=tilted(offset);
            move.accept(passenger,getX()+offset.x,getY()+offset.y,getZ()+offset.z);
            if (passenger instanceof FactionUnit unit) {
                unit.setYRot(heading);
                unit.setYBodyRot(heading);
                unit.setYHeadRot(heading);
                unit.setXRot(-Mth.clamp(getVisualPitch(),-20,28));
            }
            return;
        }
        int seat=getPassengers().indexOf(passenger);
        double back=t==Type.BOAT_TRANSPORT ? 1.45-seat*0.95 : t.boat ? 1.2 : t==Type.CHEST_CART ? -1.3 : 0.85;
        double radians=Math.toRadians(getYRot());
        Vec3 seatOffset=new Vec3(Math.sin(radians)*back,t.boat ? 1.05 : t.cargo ? .2 : .85,-Math.cos(radians)*back);
        if(landMobile())seatOffset=tilted(seatOffset);
        move.accept(passenger,getX()+seatOffset.x,getY()+seatOffset.y,getZ()+seatOffset.z);
    }
    @Override protected Vec3 getRiddenInput(Player player, Vec3 input) {
        Type t=getEngineType();
        if (ladderLocked()||!t.mobile || (t.boat && !isInWater())) return Vec3.ZERO;
        return new Vec3(0,0,player.zza<0 ? player.zza*0.55 : player.zza);
    }
    @Override protected float getRiddenSpeed(Player player) { return kit(0) ? 0.23f : 0.18f; }
    @Override protected void tickRidden(Player player, Vec3 input) {
        if(ladderLocked()){float aligned=net.minecraft.core.Direction.fromYRot(getYRot()).toYRot();setYRot(aligned);setYBodyRot(aligned);return;}
        if (!getEngineType().mobile) return;
        float heading=getYRot()-player.xxa*3;
        if (getEngineType().cargo && player.xxa==0) heading=Mth.approachDegrees(heading,player.getYRot(),6);
        setYRot(heading);
        setYBodyRot(heading);
    }
    @Override public boolean isAffectedByFluids() { return !getEngineType().boat; }
    @Override public void travel(Vec3 input) {
        if(ladderLocked()){setDeltaMovement(Vec3.ZERO);return;}
        if(engineering()&&getOperator() instanceof Player&&onGround()&&isControlledByLocalInstance()){
            Vec3 delta=getDeltaMovement().multiply(1,0,1).add(Vec3.directionFromRotation(0,getYRot()).scale(input.z*.18));
            if(delta.horizontalDistanceSqr()>.00001&&!ground.pass(delta)){
                input=Vec3.ZERO;setDeltaMovement(0,getDeltaMovement().y,0);
            }
        }
        if (getEngineType().boat && isInWater() && isControlledByLocalInstance()) {
            moveRelative(kit(0)?0.046f:0.037f,input);
            double depth=getFluidHeight(net.minecraft.tags.FluidTags.WATER);
            Vec3 v=getDeltaMovement();
            setDeltaMovement(v.x,Mth.clamp((depth-0.32)*0.4,-0.08,0.14),v.z);
            move(net.minecraft.world.entity.MoverType.SELF,getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.86));
        } else super.travel(input);
    }
    @Override public boolean fireImmune(){
        return getEngineType().tank() || super.fireImmune();
    }
    @Override public void setRemainingFireTicks(int ticks){
        super.setRemainingFireTicks(ticks>0 && getEngineType().tank()?0:ticks);
    }
    @Override public net.minecraft.world.entity.projectile.ProjectileDeflection deflection(
            net.minecraft.world.entity.projectile.Projectile projectile){
        if(getEngineType().tank() && ArmorRules.ricochet(projectile))
            return net.minecraft.world.entity.projectile.ProjectileDeflection.REVERSE;
        return super.deflection(projectile);
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount){
        if(com.dsh.awr.combat.Allies.blocked(source,this))return false;
        if(!getEngineType().tank())return super.hurt(source,amount);
        float multiplier=ArmorRules.factor(source);
        if(multiplier==0)return false;
        LivingEntity occupant=ArmorRules.blast(source)?getOperator():null;
        float before=getHealth();
        boolean accepted=super.hurt(source,amount*multiplier);
        if(accepted && occupant!=null && occupant.isAlive() && before>getHealth())
            occupant.hurt(damageSources().generic(),(before-getHealth())*.10f);
        return accepted;
    }

    private final GroundDrive ground=new GroundDrive(this);
    public final Deployment deployment=new Deployment();
    private static final EntityDataAccessor<Boolean> PACKED=SynchedEntityData.defineId(SiegeEngine.class,EntityDataSerializers.BOOLEAN);

    public boolean packed(){return entityData.get(PACKED);}
    void beginDispatch(){
        ground.cancel();
        entityData.set(PACKED,!getEngineType().mobile);
    }
    boolean testDispatch(net.minecraft.core.BlockPos goal){
        boolean ok=routeDispatch(goal);
        ground.cancel();return ok;
    }
    boolean routeDispatch(net.minecraft.core.BlockPos goal){return ground.issue(Vec3.atBottomCenterOf(goal));}
    void endDispatch(){ground.cancel();entityData.set(PACKED,false);}
    public boolean landMobile(){return packed() || (getEngineType().mobile && !getEngineType().boat);}
    public float slopePitch(float f){return ground.pitch(f);}
    public float slopeRoll(float f){return ground.roll(f);}
    public float slopeLift(float f){return ground.lift(f);}
    public float renderLift(float yaw,float partial){
        Vec3 at=getPosition(partial);
        return Math.max(ground.lift(partial),ground.contactLift(at.x,at.y,at.z,yaw,slopePitch(partial),slopeRoll(partial)));
    }
    public boolean driveTo(net.minecraft.core.BlockPos pos){
        return !level().isClientSide && !ladderLocked() && landMobile() && getController()!=null &&
            ground.issue(Vec3.atBottomCenterOf(pos));
    }
    public boolean followingRoute(){return ground.running();}
    private int nextRoute;
    @Override public void tick() {
        tickVehicle();
        if(getEngineType().tank())updateHull();
    }
    private void tickVehicle() {

        if(Invasion.stale(this))return;
        double x=getX(),z=getZ(),before=Math.toRadians(getYRot());
        super.tick();
        if(landMobile()&&!ladderLocked())ground.sample();
        if (level().isClientSide) {
            if(!getEngineType().cargo){
                animateAim();
                if(getEngineType()==Type.T35)readMounts();
                if(getOperator() instanceof Player p && p.isLocalPlayer() && !getEngineType().mobile)
                    followBase(p.getYRot());
                setYBodyRot(getYRot());
            }
            oldWheel=wheel;
            double r=Math.toRadians(getYRot());
            wheel+=(float)(((getZ()-z)*Math.cos(r)-(getX()-x)*Math.sin(r))*2.35);
            if(packed()){
                double dx=getX()-x-3.55*(Math.sin(r)-Math.sin(before));
                double dz=getZ()-z+3.55*(Math.cos(r)-Math.cos(before));
                float travel=(float)Math.min(.22,Math.hypot(dx,dz));
                oldHaul=haul;
                haul+=travel;
                oldEffort=effort;
                effort=Mth.approach(effort,Math.min(1,travel/.075f),.28f);
            }else{
                haul=oldHaul=effort=oldEffort=0;
            }
            return;
        }
        if(getOperator() instanceof AwrWorkerEntity legacy)legacy.stopRiding();
        if(getOperator() instanceof FactionUnit old&&!old.engineer()){
            if(Invasion.raider(old))old.setRole("engineer");else old.stopRiding();
        }
        if (!initialized) { aimYaw=getYRot(); initialized=true; }
        if(deployment.active()){
            deployment.tick((net.minecraft.server.level.ServerLevel)level(),this);
            if(deployment.active() && getOperator() instanceof FactionUnit w && deployment.assigned(w)){
                if(ground.running())ground.drive(packed()?.105:getEngineType().tank()?.12:.14);
                setYBodyRot(getYRot());return;
            }
        }
        if(ground.running()){
            if(!landMobile()||getController()==null||!isAlive())ground.cancel();
            else ground.drive((getEngineType()==Type.T35?.115:getEngineType()==Type.M50_ONTOS?.155:.14)*(kit(0)?1.25:1));
        }
        if(isBridge()){bridge.tick();setYBodyRot(getYRot());return;}
        if(isLadder()){ladder.tick();setYBodyRot(getYRot());return;}
        if (cooldown>0) cooldown--;
        // Track before releasing a delayed shot. Start a new cycle only after pending events.
        if(!getEngineType().cargo && isAlive())operate();
        if(getEngineType()==Type.T35)operateBattery();
        if(brassTime>=0 && brassTime<(getEngineType()==Type.M50_ONTOS?M50_TIMES[5]:72)){
            brassTime++;
            LivingEntity gunner=getOperator();
            if(gunner!=null && gunner.getUUID().equals(pendingOperator) && isAlive() && cooldown>0) brassVolley(gunner);
            else brassTime=-1;
        }
        if (windup>0 && --windup==0) releaseAttack();
        if (rockets>0 && cooldown%5==0 && isAlive()) shootRocket(getOperator());
        if(ready && cooldown==0 && getOperator() instanceof FactionUnit unit){
            beginAttack(unit);
            cooldown=reloadDuration();
        }
        if(!getEngineType().cargo)setYBodyRot(getYRot());
        syncAim();
    }
    private void syncAim() {
        entityData.set(PITCH,visualPitch);
        entityData.set(AIM,Mth.wrapDegrees(aimYaw-getYRot()));
        entityData.set(RELOAD,cooldown);
    }
    public float relativeYaw() { return entityData.get(AIM); }
    // Main gun uses the vehicle's usual controls. The other four mounts each have a
    // relative bearing, elevation, current enemy, burst state and reload clock.
    private static final java.util.List<EntityDataAccessor<Integer>> MOUNT_DATA =
        java.util.stream.IntStream.range(0,4).mapToObj(i ->
            SynchedEntityData.defineId(SiegeEngine.class,EntityDataSerializers.INT)).toList();
    private static final class Mount {
        LivingEntity enemy;
        float yaw,pitch,oldYaw,oldPitch;
        int delay,burst,sequence,flash=100;
        void lock(LivingEntity next) {
            if(enemy!=next){
                if(burst>0)delay=Math.max(delay,18);
                enemy=next;burst=0;
            }
        }
    }
    private Mount[] mounts;
    private Mount[] battery(){
        if(mounts==null)mounts=new Mount[]{new Mount(),new Mount(),new Mount(),new Mount()};
        return mounts;
    }
    // 0 = main; 1,2 = front/rear guns; 3,4 = front/rear machine guns.
    public LivingEntity turretTarget(int i){return i==0?getTarget():battery()[i-1].enemy;}
    public float mountYaw(int i,float partial){
        Mount m=battery()[i];return Mth.lerp(partial,m.oldYaw,m.yaw);
    }
    public float mountPitch(int i,float partial){
        Mount m=battery()[i];return Mth.lerp(partial,m.oldPitch,m.pitch);
    }
    public float shotTime(int i,float partial){return (battery()[i].flash+partial)/20f;}
    private void readMounts(){
        for(int i=0;i<4;i++){
            Mount m=battery()[i];
            int state=entityData.get(MOUNT_DATA.get(i));
            m.oldYaw=m.yaw;m.oldPitch=m.pitch;
            m.yaw=(short)state/100f;
            m.pitch=((state>>16)&4095)/100f-10;
            if(state==0)m.pitch=0;
            int seq=state>>>28;
            if(m.sequence!=seq){m.sequence=seq;m.flash=0;}
            else if(m.flash<100)m.flash++;
        }
    }
    private static boolean armored(LivingEntity e){return e instanceof CrewedVehicle;}
    private static float bearing(Vec3 v){return (float)Math.toDegrees(Math.atan2(-v.x,v.z));}
    private Vec3 mountPivot(int i){
        boolean mg=i>=2,rear=(i&1)!=0;
        return position().add(new Vec3((mg?-11:11)*(rear?-1:1),mg?29.565:30.665,
            rear?(mg?-17:-20):(mg?38:41)).scale(1/16d).yRot(-getYRot()*Mth.DEG_TO_RAD));
    }
    private boolean eligible(LivingEntity enemy){
        return enemy!=null && !enemy.isRemoved() && enemy.level()==level() && canHarm(enemy)
            && distanceToSqr(enemy)<=SEARCH_RANGE*SEARCH_RANGE && hasLineOfSight(enemy);
    }
    private void operateBattery(){
        LivingEntity operator=getOperator();
        boolean active=isAlive() && operator!=null;
        boolean refresh=active && (tickCount%10==1 || mounts==null);
        java.util.List<LivingEntity> pool=null;
        java.util.Set<LivingEntity> claimed=new java.util.HashSet<>();
        if(getTarget()!=null)claimed.add(getTarget());
        for(int i=0;i<4;i++){
            Mount m=battery()[i];
            if(m.delay>0)m.delay--;
            boolean mg=i>=2,rear=(i&1)!=0;
            float base=getYRot()+(rear?180:0);
            Vec3 pivot=mountPivot(i);
            if(!active)m.lock(null);
            if(m.enemy!=null && (!eligible(m.enemy) ||
                    Math.abs(Mth.wrapDegrees(bearing(m.enemy.position().subtract(pivot))-base))>75)) {
                m.lock(null);refresh=active;
            }
            if(refresh){
                if(pool==null)pool=level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(SEARCH_RANGE),this::eligible);
                LivingEntity best=null;
                double score=Double.MAX_VALUE;
                for(LivingEntity candidate:pool){
                    if(Math.abs(Mth.wrapDegrees(bearing(candidate.position().subtract(pivot))-base))>75)continue;
                    double cost=(claimed.contains(candidate)?100:0)+(armored(candidate)==mg?50:0)
                        +distanceTo(candidate)-(candidate==m.enemy?4:0);
                    if(cost<score){score=cost;best=candidate;}
                }
                m.lock(best);
            }
            float yaw=0,pitch=0;
            if(m.enemy!=null){
                claimed.add(m.enemy);
                Vec3 delta=ArrowBallistics.predictAim(pivot,m.enemy,brassSpeed(roundFor(mg,1))).subtract(pivot);
                yaw=Mth.wrapDegrees(bearing(delta)-base);
                pitch=(float)Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
            }
            float step=(mg?5f:3f)*(kit(1)?1.25f:1);
            m.yaw=Mth.approach(m.yaw,Mth.clamp(yaw,-75,75),step);
            m.pitch=Mth.approach(m.pitch,Mth.clamp(pitch,-12,25),kit(1)?3:2);
            if(m.enemy!=null && m.delay==0 && Math.abs(yaw-m.yaw)<=1.5f && Math.abs(pitch-m.pitch)<=1.5f){
                fireBrass(operator,m.enemy,pivot,base+m.yaw,m.pitch,mg?14.53:30.88,mg,1);
                m.sequence=(m.sequence+1)&15;
                if(mg && ++m.burst<3)m.delay=3;
                else{
                    m.burst=0;
                    m.delay=mg?(kit(2)?39:54):(kit(2)?120:160);
                }
            }
            entityData.set(MOUNT_DATA.get(i),(Math.round(m.yaw*100)&65535)
                |(Math.round((m.pitch+10)*100)<<16)|(m.sequence<<28));
        }
    }


    private boolean ready;
    private java.util.UUID attackTarget;
    private boolean aligned(LivingEntity target){
        return ready && target!=null && target.getUUID().equals(attackTarget);
    }
    private void operate() {
        ready=false;
        LivingEntity operator=getOperator();
        if (operator==null) {
            setTarget(null);
            aimYaw=getYRot()+relativeYaw();
            return;
        }
        if (operator instanceof Player player) {
            setTarget(null);
            aimAtYaw(player.getYRot());
            approachPitch(limitElevation(-player.getXRot()));
            return;
        }
        double range=getEngineType()==Type.BATTERING_RAM ? 3.5 : SEARCH_RANGE;
        if (--scanCooldown<=0) {
            scanCooldown=10;
            LivingEntity current=getTarget();
            if (getEngineType()==Type.T35 || current==null || !canHarm(current) || distanceToSqr(current)>range*range || !hasLineOfSight(current))
                setTarget(findTarget(range));
        }
        LivingEntity target=getTarget();
        if (target==null || !canHarm(target) || distanceToSqr(target)>range*range) return;
        if (getEngineType().tank() && !ground.running()) maneuver(target);
        aimAt(target);
        ready=aimError<=AIM_TOLERANCE_DEG && pitchError<=1.5f && hasLineOfSight(target);
    }

    @Nullable
    private LivingEntity findTarget(double range) {
        AABB box = this.getBoundingBox().inflate(range);
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (!canHarm(candidate)) continue;
            double distance = this.distanceToSqr(candidate);
            if (distance > range*range)continue;
            // Matching batteries duel on the exhibition field while the lines close.
            if(getTags().contains("astra_battle")&&candidate instanceof SiegeEngine other&&other.getController()!=null){
                distance-=other.getEngineType()==getEngineType()?16000:8000;
            }
            if (getEngineType()==Type.T35){
                // Leave targets inside the secondary arcs to the smaller mounts if possible.
                float angle=Math.abs(Mth.wrapDegrees(bearing(candidate.position().subtract(position()))-getYRot()));
                if(armored(candidate))distance-=5000;
                else if(candidate.getMaxHealth()>=40)distance-=2000;
                if(angle>75 && angle<105)distance-=500;
                if(candidate==getTarget())distance-=650;
            }
            if (distance > bestDistance) continue;
            if (!this.hasLineOfSight(candidate)) continue;
            bestDistance = distance;
            best = candidate;
        }
        return best;
    }

    private boolean canHarm(LivingEntity target) {
        if(com.dsh.awr.combat.TargetFilters.excluded(this,target)||com.dsh.awr.combat.Allies.friendly(this,target))return false;
        if (target==getOperator() || insideTank(target) || target == this || hasPassenger(target) || !target.isAlive()) return false;
        boolean playerFaction = "player".equals(FactionRelations.normalize(getFaction()));
        if (target instanceof Player player) {
            return !playerFaction && !player.isCreative() && !player.isSpectator();
        }
        if (target instanceof FactionUnit unit) {
            return playerFaction
                    ? !"player".equals(FactionRelations.normalize(unit.getFaction()))
                    : FactionRelations.isHostile(getFaction(), unit.getFaction());
        }
        if (target instanceof SiegeEngine engine) {
            return FactionRelations.isHostile(getFaction(), engine.getFaction());
        }
        return target instanceof Enemy;
    }

    public static boolean insideTank(net.minecraft.world.entity.Entity e) {
        return e.getVehicle() instanceof SiegeEngine v && v.getEngineType().tank();
    }

    // Steer the hull independently. Reverse out of close range without turning the guns away.
    private int flank=1, avoidUntil;
    private boolean retreat;
    private void maneuver(LivingEntity target) {
        if ((!onGround() && !isInWater()) || isPassenger()) return;
        Vec3 diff=target.position().subtract(position());
        double d=diff.horizontalDistance();
        boolean light=getEngineType()==Type.M50_ONTOS;
        double preferred=light?24:16;
        if(tickCount>=avoidUntil && d<preferred-2) retreat=true;
        else if(tickCount>=avoidUntil && d>preferred+2) retreat=false;
        if(tickCount%96==0 && tickCount>=avoidUntil) flank=-flank;
        float bearing=(float)Math.toDegrees(Math.atan2(-diff.x,diff.z));
        // A T-35 under attack from astern fights in reverse instead of pivoting its bow through the fire arc.
        boolean stern=!light && Math.abs(Mth.wrapDegrees(bearing-getYRot()))>105;
        if(stern)bearing=Mth.wrapDegrees(bearing+180);
        boolean avoiding=tickCount<avoidUntil;
        float offset=avoiding?64:Math.abs(d-preferred)<5?47:23;
        float goal=bearing+flank*offset;
        setYRot(Mth.approachDegrees(getYRot(),goal,light?2.5f:1.8f));
        if(Math.abs(Mth.wrapDegrees(bearing-getYRot()))>78) return;
        double pace=(light?.155:.115)*(kit(0)?1.25:1)*((retreat!=stern)?-.8:1);
        Vec3 step=Vec3.directionFromRotation(0,getYRot()).scale(pace);
        if(!ground.pass(step)){
            if(tickCount>=nextRoute && !isInWater()){
                nextRoute=tickCount+40;
                Vec3 waypoint=position().add(step.normalize().scale(Math.min(8,Math.max(4,Math.abs(d-preferred)))));
                if(ground.plan(waypoint,false))return;
            }
            if(!avoiding){flank=-flank;avoidUntil=tickCount+42;retreat=!retreat;}
            return;
        }
        move(net.minecraft.world.entity.MoverType.SELF,step);
    }

    private float pitchError;
    private void approachPitch(float pitch){
        visualPitch=Mth.approach(visualPitch,pitch,kit(1)?3.0f:2.0f);
        pitchError=Math.abs(pitch-visualPitch);
    }
    private Round roundFor(boolean mg,int phase){
        return switch(getEngineType()){
            case PAK36 -> Round.PAK36;
            case ZIS3 -> Round.ZIS3;
            case MAXIM_M1910 -> Round.MAXIM;
            case FLAK_41_5CM -> Round.FLAK50;
            case FLAK_41 -> Round.FLAK88;
            case M2_60MM -> Round.MORTAR;
            case M50_ONTOS -> Round.ONTOS;
            case T35 -> mg?Round.T35_MG:phase==0?Round.T35_MAIN:Round.T35_GUN;
            default -> Round.LEGACY;
        };
    }
    private float brassSpeed(Round r){return Math.min(3.89f,r.speed*(kit(3)?1.12f:1));}
    private void aimAt(LivingEntity target) {
        Type t=getEngineType();
        Vec3 start=launcherOrigin();
        float speed=t.brass()?brassSpeed(roundFor(false,0)):switch(t.family()){
            case CANNON -> 3.5f;
            case BALLISTA -> 3;
            case HWACHA -> 2.8f;
            default -> 0;
        };
        Vec3 aim=speed>0?ArrowBallistics.predictAim(start,target,speed):target.getBoundingBox().getCenter();
        Vec3 dist=aim.subtract(start);
        float wanted=(float)Math.toDegrees(Math.atan2(-dist.x,dist.z));
        aimAtYaw(wanted);
        // Approximate vanilla arrow drop for the aim animation. Resolve the final trajectory at release.
        double ticks=t.brass()&&t!=Type.M2_60MM?0:speed>0?dist.length()/speed:0;
        float angle=(float)Math.toDegrees(Math.atan2(dist.y+.025*ticks*Math.max(0,ticks-1),Math.max(.01,dist.horizontalDistance())));
        approachPitch(t.brass()&&t!=Type.M2_60MM?clampBrass(angle):limitElevation(angle));
    }

    private int brassTime=-1;
    private static final int[] M50_TIMES={0,20,40,60,80,100}, MG_TIMES={0,3,6,8,11,22,24,27,30};
    private static final double[] M50_X={-10,10,-16.4,16.4,-14,14};
    public float brassElevation(){
        return clampBrass(level().isClientSide?getVisualPitch():visualPitch);
    }
    private float clampBrass(float angle){
        return switch(getEngineType()){
            case M2_60MM -> Mth.clamp(60+angle*.1f,57,64);
            case FLAK_41,FLAK_41_5CM -> Mth.clamp(angle,-5,82);
            case MAXIM_M1910 -> Mth.clamp(angle,-5,10);
            case T35,M50_ONTOS -> Mth.clamp(angle,-5,15);
            default -> Mth.clamp(angle,-7,22);
        };
    }
    private void brassVolley(LivingEntity operator){
        Type type=getEngineType();
        int e=brassTime;
        if(!type.brass())return;
        boolean mg=type==Type.MAXIM_M1910;
        double x=0,y=0,z=0,length=0,offset=0;
        switch(type){
            case M50_ONTOS -> {
                int i=java.util.Arrays.binarySearch(M50_TIMES,e);
                if(i<0)return;
                x=M50_X[i];y=32;offset=i>=4?-.9:5;z=-6;length=35.7;
            }
            case T35 -> {if(e!=0)return;y=43.6;z=11;length=33.88;}
            case MAXIM_M1910 -> {if(java.util.Arrays.binarySearch(MG_TIMES,e)<0)return;y=12;length=15.03;}
            case FLAK_41_5CM -> {if(e>32||e%8!=0)return;y=21;length=66.8;}
            case M2_60MM -> {if(e!=22)return;z=-4.5;y=1.22;length=13.04;}
            case FLAK_41 -> {if(e!=0)return;y=28;length=101.6;}
            case ZIS3 -> {if(e!=0)return;y=15.25;length=56.99;}
            case PAK36 -> {if(e!=0)return;y=11.6;length=24.62;}
            default -> {return;}
        }
        LivingEntity target=operator instanceof Player?null:getTarget();
        if(!(operator instanceof Player)&&!aligned(target))return;
        float pitch=brassElevation();
        Vec3 pivot=position().add(new Vec3(type==Type.M50_ONTOS?0:x,y,z).scale(1/16d).yRot(-getYRot()*Mth.DEG_TO_RAD));
        if(type==Type.M50_ONTOS)pivot=pivot.add(new Vec3(x,offset,0).scale(1/16d).yRot(-aimYaw*Mth.DEG_TO_RAD));
        fireBrass(operator,target,pivot,aimYaw,pitch,length,mg,e);
    }
    private void fireBrass(LivingEntity operator,LivingEntity target,Vec3 pivot,float heading,float pitch,
                           double length,boolean mg,int e){
        Type type=getEngineType();
        Vec3 dir=Vec3.directionFromRotation(-pitch,heading);
        if(landMobile())pivot=position().add(tilted(pivot.subtract(position())));
        Vec3 start=pivot.add(dir.scale(length/16));
        // Do not spawn rounds on the far side of intervening blocks.
        var obstruction=level().clip(new net.minecraft.world.level.ClipContext(pivot,start,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
        if(obstruction.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)start=obstruction.getLocation().subtract(dir.scale(.08));
        Round profile=roundFor(mg,e);
        float speed=brassSpeed(profile);
        if(type==Type.M2_60MM){
            double range=target==null?Mth.clamp(22+visualPitch*.4,6,48):target.position().subtract(start).horizontalDistance();
            speed=(float)Math.sqrt(.058*range/Math.sin(2*pitch*Mth.DEG_TO_RAD));
            if(kit(3))speed*=1.06f;
        }else if(target!=null)dir=ArrowBallistics.predictAim(start,target,speed).subtract(start).normalize();
        SiegeProjectile round;
        if(mg){
            SiegeBolt bolt=new SiegeBolt(level(),operator,new ItemStack(Items.ARROW),null);
            bolt.asBullet();bolt.setBaseDamage(kit(3)?4.5:3.5);round=bolt;

        }else{
            var shell=selectedShell(target==null?20:distanceTo(target),target!=null&&SiegeAmmoPolicy.isCovered(this,target));
            round=new SiegeShot(level(),operator,getFaction(),shell);

        }
        level().playSound(null,start.x,start.y,start.z,mg?com.dsh.awr.AwrMod.MACHINE_GUN.get():
                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),net.minecraft.sounds.SoundSource.BLOCKS,
                mg?2.6f:4f,mg?.96f+random.nextFloat()*.08f:type==Type.M2_60MM?1.3f:profile==Round.ONTOS?1.05f:.72f);
        if(level() instanceof net.minecraft.server.level.ServerLevel server){
            RoundEffects.send(server,net.minecraft.core.particles.ParticleTypes.FLAME,start.x,start.y,start.z,mg?2:8,.08,.08,.08,.06);
            RoundEffects.send(server,net.minecraft.core.particles.ParticleTypes.SMOKE,start.x,start.y,start.z,mg?2:9,.12,.12,.12,.04);
        }
        round.setRound(profile);
        round.setPos(start.x,start.y,start.z);
        round.shoot(dir.x,dir.y,dir.z,speed,mg?1.3f:.45f);
        level().addFreshEntity(round);
    }
    public static boolean secondaryArc(boolean rear,float yaw){
        return Math.abs(Mth.wrapDegrees(yaw-(rear?180:0)))<=75;
    }
    // Hull heading lives in Entity.yRot. Weapon azimuth is tracked separately in world space.
    private float traverseLimit(){
        Type t=getEngineType();
        return switch(t){
            case BATTERING_RAM -> 0;
            case M2_60MM -> 6;
            case PAK36,ZIS3 -> 18;
            case MAXIM_M1910 -> 20;
            case HWACHA -> 12;
            default -> t.turret?180:22;
        };
    }
    private float turnRate(){
        float rate=switch(getEngineType()){
            case T35,TREBUCHET_GIANT -> 2;
            case MAXIM_M1910,FLAK_41_5CM -> 5;
            default -> 3;
        };
        return kit(1)?rate*1.25f:rate;
    }
    private void followBase(float wanted){
        float limit=traverseLimit();
        if(limit>=180)return;
        float remaining=Mth.wrapDegrees(wanted-getYRot());
        float excess=remaining-Mth.clamp(remaining,-limit,limit);
        setYRot(getYRot()+Mth.clamp(excess,-BASE_STEP,BASE_STEP));
    }
    private void aimAtYaw(float wanted) {
        Type t=getEngineType();
        if(!ground.running() && (!t.mobile||!(getOperator() instanceof Player)))followBase(wanted);
        float hull=getYRot(),limit=traverseLimit();
        if(limit>=180)aimYaw=Mth.approachDegrees(aimYaw,wanted,turnRate());
        else {
            float current=Mth.wrapDegrees(aimYaw-hull);
            float goal=Mth.clamp(Mth.wrapDegrees(wanted-hull),-limit,limit);
            aimYaw=hull+Mth.clamp(Mth.approach(current,goal,turnRate()),-limit,limit);
        }
        setYHeadRot(getYRot());
        aimError=Math.abs(Mth.wrapDegrees(wanted-aimYaw));
    }

    private void strike(LivingEntity operator) {
        Vec3 dir=Vec3.directionFromRotation(0,aimYaw);
        Vec3 start=position().add(0,0.95,0);
        Vec3 end=start.add(dir.scale(3.25));
        var hit=level().clip(new net.minecraft.world.level.ClipContext(start,end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
        for (LivingEntity victim: level().getEntitiesOfClass(LivingEntity.class,new AABB(start,hit.getLocation()).inflate(0.65))) {
            if (canHarm(victim) && hasLineOfSight(victim)) {
                if(victim.hurt(damageSources().mobAttack(operator),kit(3)?20:16))victim.knockback(1,-dir.x,-dir.z);
            }
        }
        if (operator instanceof ServerPlayer p && level() instanceof net.minecraft.server.level.ServerLevel sl &&
                hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK && p.mayBuild() &&
                sl.mayInteract(p,hit.getBlockPos()) && sl.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) &&
                !sl.getBlockState(hit.getBlockPos()).hasBlockEntity() &&
                !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(sl,hit.getBlockPos(),sl.getBlockState(hit.getBlockPos()),p)).isCanceled())
            com.dsh.awr.siege.SiegeBlockDamage.breakSoftBlocks(sl,hit.getBlockPos(),0,0.85,4,true,getId());
        playSound(net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,1,0.65f);
    }

    private int rockets;
    private java.util.UUID gunner;
    private Vec3 salvo;
    private void volley(LivingEntity operator,Vec3 start,Vec3 direction) {
        rockets=36;
        gunner=operator.getUUID();
        salvo=direction;
        shootRocket(operator);
    }
    private Vec3 launcherOrigin() {
        if(getEngineType().brass()){
            double height=switch(getEngineType()){
                case T35 -> 43.6; case M50_ONTOS -> 32; case FLAK_41 -> 28; case FLAK_41_5CM -> 21;
                case MAXIM_M1910 -> 12; case ZIS3 -> 15.25;case PAK36 -> 11.6;default -> 12;
            };
            return position().add(0,height/16,0);
        }
        double h=switch(getEngineType().family()) {
            case CANNON -> 13;
            case BALLISTA -> 22;
            case HWACHA -> 23;
            case TREBUCHET -> getEngineType()==Type.TREBUCHET_GIANT ? 225.03 : 91.41;
            case CATAPULT -> 53.4;
            default -> 19;
        };
        double forward=switch(getEngineType().family()) {
            case TREBUCHET -> getEngineType()==Type.TREBUCHET_GIANT ? -38.4 : -15.16;
            case CATAPULT -> -2.48;
            default -> 0;
        };
        return position().add(0,STATIONS.get(getEngineType()).y+h/16,0)
                .add(Vec3.directionFromRotation(0,stationYaw()).scale(forward/16));
    }
    private void shootRocket(LivingEntity operator) {
        if (operator==null || !operator.getUUID().equals(gunner)) { rockets=0; return; }
        int n=36-rockets--;
        if(!(operator instanceof Player)&&!aligned(getTarget()))return;
        Vec3 direction=operator instanceof Player ? Vec3.directionFromRotation(-visualPitch,aimYaw) : salvo;
        Vec3 start=launcherOrigin().add(0,((n/9)-1.5)*4.0/16,0)
            .add(Vec3.directionFromRotation(0,aimYaw-90).scale((n%9-4)*4.0/16));
        SiegeBolt bolt=new SiegeBolt(level(),operator,new ItemStack(Items.ARROW),null);
        if(!(operator instanceof Player))direction=ArrowBallistics.solveDirection(start,ArrowBallistics.predictAim(start,getTarget(),2.8),2.8);
        bolt.asRocket();
        bolt.setPos(start.x,start.y,start.z);
        bolt.setBaseDamage(kit(3)?5:4);
        bolt.shoot(direction.x,direction.y,direction.z,2.8f,3);
        level().addFreshEntity(bolt);
        if(level() instanceof net.minecraft.server.level.ServerLevel sl)
            RoundEffects.send(sl,net.minecraft.core.particles.ParticleTypes.SMOKE,start.x,start.y,start.z,4,0.1,0.1,0.1,0.04);
        playSound(net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_LAUNCH,0.45f,1.4f);
    }

    private void fireAt(LivingEntity target, LivingEntity operator) {
        Vec3 start = launcherOrigin();
        double distance = Math.sqrt(this.distanceToSqr(target));
        Type type = getEngineType();

        if (type==Type.BATTERING_RAM) { strike(operator); return; }
        if (type==Type.HWACHA) { volley(operator,start,ArrowBallistics.solveDirection(start,target.getEyePosition(),2.8f)); return; }
        if (type.family() == Type.BALLISTA) {
            float speed = 3.0F;
            Vec3 aim = ArrowBallistics.predictAim(start, target, speed);
            Vec3 direction = ArrowBallistics.solveDirection(start, aim, speed);
            SiegeBolt bolt = new SiegeBolt(this.level(), operator, new ItemStack(Items.ARROW), null);
            playSound(net.minecraft.sounds.SoundEvents.CROSSBOW_SHOOT,1.0f,0.7f);
            bolt.setPos(start.x, start.y, start.z);
            bolt.setBaseDamage(type.arrowDamage*(kit(3)?1.25:1));
            bolt.shoot(direction.x, direction.y, direction.z, speed, 1.0F);
            this.level().addFreshEntity(bolt);
            logShot(type, "BOLT", distance, false, speed, direction, operator);
            return;
        }

        boolean cover = SiegeAmmoPolicy.isCovered(this, target);
        SiegeAmmoPolicy.Shell shell = selectedShell(distance,cover);
        float speed = switch (type.family()) {
            case CANNON -> 3.5F;
            case TREBUCHET -> type==Type.TREBUCHET_GIANT ? 3.1f : 2.4F;
            default -> 2.2F;
        };
        if (kit(3)) speed*=1.18f;
        Vec3 aim = ArrowBallistics.predictAim(start, target, speed);
        Vec3 direction = ArrowBallistics.solveDirection(start, aim, speed);
        SiegeShot shot = new SiegeShot(this.level(), operator, getFaction(), shell);
        if(type.family()==Type.CANNON) {
            playSound(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),1.5f,0.7f);
            Vec3 muzzle=start.add(direction.scale(1.8));
            if(level() instanceof net.minecraft.server.level.ServerLevel sl)
                RoundEffects.send(sl,net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,muzzle.x,muzzle.y,muzzle.z,10,0.16,0.16,0.16,0.07);
        } else playSound(net.minecraft.sounds.SoundEvents.PISTON_EXTEND,1,0.65f);
        shot.setPos(start.x, start.y, start.z);
        shot.shoot(direction.x, direction.y, direction.z, speed, 0.5F);
        this.level().addFreshEntity(shot);
        logShot(type, shell.name(), distance, cover, speed, direction, operator);
    }

    private void logShot(Type type, String shell, double distance, boolean cover,
                         float speed, Vec3 direction, LivingEntity operator) {
        AwrMod.LOGGER.info("[AWR-SIEGE] type={} operator={} shell={} dist={} cover={} speed={} dir=({}, {}, {})",
                type.id, operator.getId(), shell, Math.round(distance), cover,
                String.format(Locale.ROOT, "%.2f", speed),
                String.format(Locale.ROOT, "%.4f", direction.x),
                String.format(Locale.ROOT, "%.4f", direction.y),
                String.format(Locale.ROOT, "%.4f", direction.z));
    }

    public boolean playerFire(Player player) {
        if(engineering())return false;
        if (level().isClientSide || !isAlive() || getOperator()!=player || getEngineType().cargo || cooldown>0) return false;
        if(!initialized){aimYaw=getYRot();initialized=true;}
        beginAttack(player);
        cooldown=reloadDuration();
        syncAim();
        return true;
    }

    private void fireLook(Player player) {
        Vec3 start = launcherOrigin();
        Vec3 direction = Vec3.directionFromRotation(-visualPitch,aimYaw);
        Type type = getEngineType();
        if (type==Type.BATTERING_RAM) { strike(player); return; }
        if (type==Type.HWACHA) { volley(player,start,direction); return; }
        if (type.family() == Type.BALLISTA) {
            SiegeBolt bolt = new SiegeBolt(this.level(), player, new ItemStack(Items.ARROW), null);
            playSound(net.minecraft.sounds.SoundEvents.CROSSBOW_SHOOT,1.0f,0.7f);
            bolt.setPos(start.x, start.y, start.z);
            bolt.setBaseDamage(type.arrowDamage*(kit(3)?1.25:1));
            bolt.shoot(direction.x, direction.y, direction.z, 3.0F, 1.0F);
            this.level().addFreshEntity(bolt);
            logShot(type, "BOLT", 0.0D, false, 3.0F, direction, player);
            return;
        }
        SiegeAmmoPolicy.Shell shell = selectedShell(16,false);
        float speed = switch (type.family()) {
            case CANNON -> 3.5F;
            case TREBUCHET -> type==Type.TREBUCHET_GIANT ? 3.1f : 2.4F;
            default -> 2.2F;
        };
        if (kit(3)) speed*=1.18f;
        SiegeShot shot = new SiegeShot(this.level(), player, getFaction(), shell);
        if(type.family()==Type.CANNON) {
            playSound(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),1.5f,0.7f);
            Vec3 muzzle=start.add(direction.scale(1.8));
            if(level() instanceof net.minecraft.server.level.ServerLevel sl)
                RoundEffects.send(sl,net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,muzzle.x,muzzle.y,muzzle.z,10,0.16,0.16,0.16,0.07);
        } else playSound(net.minecraft.sounds.SoundEvents.PISTON_EXTEND,1,0.65f);
        shot.setPos(start.x, start.y, start.z);
        shot.shoot(direction.x, direction.y, direction.z, speed, 0.5F);
        this.level().addFreshEntity(shot);
        logShot(type, shell.name(), 0.0D, false, speed, direction, player);
    }

    public int getCooldown() {
        return entityData.get(RELOAD);
    }

    public float getVisualPitch() {
        return entityData.get(PITCH);
    }

    @Override
    protected void openMenu(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (getEngineType().cargo && player.isSecondaryUseActive()) { board(player); return; }
            serverPlayer.openMenu(
                    new SimpleMenuProvider(
                            (id, inventory, p) -> new SiegeEngineMenu(id, inventory, this),
                            icon().getHoverName()),
                    buf -> buf.writeInt(this.getId()));
        }
    }

    public Type getEngineType() {
        return Type.byId(this.entityData.get(DATA_TYPE));
    }

    public void setTemplateAim(float yaw) {
        aimYaw = yaw;
        initialized = true;
        syncAim();
    }

    public void setEngineType(Type type) {
        this.entityData.set(DATA_TYPE, type.id);
    }

    public String getFaction() {
        return this.entityData.get(DATA_FACTION);
    }

    public void setFaction(String faction) {
        this.entityData.set(DATA_FACTION, faction == null ? "" : faction);
    }

    public ItemStack icon() {
        ResourceLocation id = ResourceLocation.tryParse(getEngineType().iconId+(tier()==1 ? "" : "_tier_"+tier()));
        var item = id == null ? null : BuiltInRegistries.ITEM.get(id);
        return new ItemStack(item == null || item == Items.AIR ? Items.CROSSBOW : item);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void checkDespawn() {
        // 攻城器是结构/玩家放置的持久实体。
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("LadderState",ladderState());deployment.save(tag);tag.putBoolean("TransportPacked",packed());
        tag.putInt("ammoMode",mode());
        tag.putInt("tier",tier());
        tag.putInt("kits",entityData.get(KITS));
        tag.putString("engine", getEngineType().id);
        tag.putString("faction", getFaction());
        tag.putInt("cooldown", cooldown);
        if(rockets>0) {
            tag.putInt("rockets",rockets);
            tag.putUUID("gunner",gunner);
            tag.putDouble("sx",salvo.x); tag.putDouble("sy",salvo.y); tag.putDouble("sz",salvo.z);
        }
        tag.putFloat("aimYaw",initialized ? aimYaw : getYRot());
        tag.putFloat("aimPitch",visualPitch);
        for (int i=0;i<4;i++) if (holds[i]!=null && !holds[i].isEmpty()) {
            CompoundTag child=new CompoundTag();
            for(int j=0;j<54;j++) if (!holds[i].getItem(j).isEmpty())
                child.put("slot"+j,holds[i].getItem(j).save(registryAccess()));
            tag.put("hold"+i,child);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // Old vehicles may have the former zero base values saved in Attributes.
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        getAttribute(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE).setBaseValue(1);
        deployment.load(tag);entityData.set(PACKED,deployment.active()&&tag.getBoolean("TransportPacked"));
        setEngineType(Type.byId(tag.getString("engine")));if(engineering())ladderState(tag.getInt("LadderState"));
        setFaction(tag.getString("faction"));
        entityData.set(AMMO,Mth.clamp(tag.getInt("ammoMode"),0,modes()-1));
        entityData.set(TIER,Mth.clamp(tag.getInt("tier"),1,5));
        entityData.set(KITS,tag.getInt("kits"));
        cooldown = tag.getInt("cooldown");
        if (getEngineType()==Type.HWACHA && tag.hasUUID("gunner")) {
            rockets=Mth.clamp(tag.getInt("rockets"),0,36);
            gunner=tag.getUUID("gunner");
            salvo=new Vec3(tag.getDouble("sx"),tag.getDouble("sy"),tag.getDouble("sz"));
        }
        if (tag.contains("aimYaw")) { aimYaw=tag.getFloat("aimYaw"); initialized=true; }
        visualPitch=tag.getFloat("aimPitch");
        for (int i=0;i<4;i++) if (tag.contains("hold"+i)) {
            CompoundTag child=tag.getCompound("hold"+i);
            for(int j=0;j<54;j++) if(child.contains("slot"+j))
                hold(i).setItem(j,ItemStack.parseOptional(registryAccess(),child.getCompound("slot"+j)));
        }
        syncAim();
    }

    @Override public void die(net.minecraft.world.damagesource.DamageSource source) {
        if (!level().isClientSide) for (var cargo:holds) if (cargo!=null && !cargo.isEmpty()) {
            net.minecraft.world.Containers.dropContents(level(),blockPosition(),cargo);
            cargo.clearContent();
        }
        super.die(source);
    }
}





