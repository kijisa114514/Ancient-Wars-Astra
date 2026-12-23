package com.dsh.awr.worksite;

import com.dsh.awr.building.WorkEffects;
import com.dsh.awr.AwrConfig;
import com.dsh.awr.entity.AwrWorkerEntity;
import com.dsh.awr.registry.AwrBlockEntities;
import com.dsh.awr.registry.AwrBlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;

/**
 * AWR 的工作方块：<b>仿 AW2</b> 的范围 + 库存 + 产出，<b>换掉</b>它那套「工人站桩灌能量」的模型。
 *
 * <h2>和 AW2 一致的地方（用户要求「大大方方搬过来」）</h2>
 * <ul>
 *   <li><b>范围是 corner-to-corner，不是以方块为圆心</b>：{@code boundsMin/boundsMax} 是绝对坐标，
 *       默认按朝向摆在方块<b>正前方</b>（AW2 的公式：{@code pos.offset(facing)} 起、往前 5 格、左右 ±2），
 *       所以工作方块站在范围的<b>后沿</b>而不是中央。GUI 里可以改。</li>
 *   <li><b>产物进方块自己的库存</b>（27 格），不撒在地上；漏斗可以从任意面抽走。</li>
 *   <li><b>右键开 GUI</b>：看库存、改范围、看进度。</li>
 * </ul>
 *
 * <h2>和 AW2 不一样的地方（两个 bug）</h2>
 * <ol>
 *   <li><b>节奏</b>：AW2 是「工人灌能量 → 能量池永远吃不满 → 0.8 动作/tick」。
 *       AWR 改成固定基准间隔 + 按在岗人数缩放：
 *       {@code 间隔 = max(minActionIntervalTicks, actionIntervalTicks / 工人数)}，
 *       默认 60 tick / 下限 10 tick，每方块最多 4 人。</li>
 *   <li><b>繁殖</b>：只调 {@code setInLove(null)} 让动物自己配，绝不 {@code spawnChildFromBreeding}，
 *       并且只挑 {@code getAge()==0} 的成年体 —— 原版繁殖后 5 分钟冷却期内选不中。</li>
 * </ol>
 */
public class AwrWorksiteBlockEntity extends BlockEntity implements WorldlyContainer {
    public final com.dsh.awr.building.BuildJob build=new com.dsh.awr.building.BuildJob(this);


    public enum Kind {
        ANIMAL_PEN,
        CROP_FARM,
        TREE_FARM,
        MINE_FARM,
        FISH_FARM, FOUNDRY, STABLE, DRUID_HUT, AIRFIELD;

        public String translationKey() {
            return "gui.awr.worksite." + name().toLowerCase(Locale.ROOT);
        }

        /** 容忍简写：animal/crop/tree/mine/fish 都能认。 */
        public static Kind byName(String name) {
            String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
            return switch (n) {
                case "airfield","机场" -> AIRFIELD;
                case "druid_hut","德鲁伊小屋" -> DRUID_HUT;
                case "animal", "animal_pen", "pen", "畜牧场" -> ANIMAL_PEN;
                case "crop", "crop_farm", "farm", "农田" -> CROP_FARM;
                case "tree", "tree_farm", "wood", "伐木场" -> TREE_FARM;
                case "mine", "mine_farm", "quarry", "矿场" -> MINE_FARM;
                case "fish", "fish_farm", "fishery", "渔场" -> FISH_FARM;
                default -> {
                    Kind found = null;
                    for (Kind k : values()) {
                        if (k.name().equalsIgnoreCase(n)) {
                            found = k;
                            break;
                        }
                    }
                    yield found;
                }
            };
        }
    }

    public static final int SLOTS = 27;
    /** 范围单边最大跨度，防止一键拉满把服务器挖穿。 */
    private static final int MAX_SPAN = 16;

    private Kind kind = Kind.ANIMAL_PEN;
    private BlockPos boundsMin = BlockPos.ZERO;
    private BlockPos boundsMax = BlockPos.ZERO;
    public static final int SEED_SLOTS=18;
    private final NonNullList<ItemStack> items;
    // Planning preference only. Do not change the current production strategy here.
    public enum Planting {
        AUTO, FIELD, PADDY, TRELLIS, MELONS, BERRIES, FUNGI, STALKS, SPECIAL, FORESTRY;
        public String label(){return "gui.awr.planting."+name().toLowerCase(java.util.Locale.ROOT);}
    }
    private Planting planting=Planting.AUTO;
    public void selectPlan(int n){planting=Planting.values()[n];setChanged();}
    public Planting planting(){return planting;}
    public void cyclePlanting(int step){
        if(kind!=Kind.CROP_FARM)return;
        var choices=Planting.values();
        planting=choices[Math.floorMod(planting.ordinal()+step,choices.length)];
        setChanged();
    }
    private int modes=31;
    private String species="";
    private boolean legacySeeds;
    public boolean enabled(int mask){return (modes&mask)!=0;}
    public int modes(){return modes;}
    public void toggle(int mask){modes^=mask;setChanged();}
    public int speciesId(){
        if(species.isEmpty())return -1;
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getId(EntityType.byString(species).orElse(EntityType.PIG));
    }
    private boolean livestock(Animal a){
        return a.isAlive() && !(a instanceof net.minecraft.world.entity.TamableAnimal tame && tame.isTame())
            && !(a instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerUUID()!=null)
            && !(a instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse && horse.isTamed());
    }
    private boolean selected(Animal a){
        return livestock(a) && (species.isEmpty() || species.equals(EntityType.getKey(a.getType()).toString()));
    }
    public int population(ServerLevel world){return world.getEntitiesOfClass(Animal.class,workArea(),this::selected).size();}
    public void cycle(ServerLevel world,int delta){
        var choices=new java.util.TreeSet<String>();
        choices.add("");
        for(var a:world.getEntitiesOfClass(Animal.class,workArea(),this::livestock))choices.add(EntityType.getKey(a.getType()).toString());
        var list=new java.util.ArrayList<>(choices);
        int i=list.indexOf(species);
        species=i<0?"":list.get(Math.floorMod(i+delta,list.size()));
        setChanged();
    }
    public boolean exportable(int slot){
        return kind!=Kind.AIRFIELD&&kind!=Kind.DRUID_HUT&&kind!=Kind.STABLE&&kind!=Kind.FOUNDRY && slot>=0 && slot<SLOTS && !(kind==Kind.CROP_FARM && (legacySeeds || dedicated(items.get(slot))));
    }
    private boolean dedicated(ItemStack stack){
        if(stack.isEmpty())return false;
        String id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return id.endsWith("_seeds") || id.endsWith("_seed") || stack.is(Items.PITCHER_POD);
    }


    private long lastActionTick = -1L;
    private int produced;
    private int animalLimit = 6;
    private final Map<String,Integer> limits=new HashMap<>();
    private int limitFor(Animal a){
        return limits.getOrDefault(EntityType.getKey(a.getType()).toString(),animalLimit);
    }
    /** 矿场的挖掘游标（从高往低），避免每个动作都从头扫。 */
    private int mineCursorY = Integer.MIN_VALUE;

    public AwrWorksiteBlockEntity(BlockPos pos, BlockState state) {
        super(AwrBlockEntities.WORKSITE.get(), pos, state);
        Kind fromBlock = kindOf(state.getBlock());
        if (fromBlock != null) {
            kind = fromBlock;
        }
        items=NonNullList.withSize(SLOTS+(kind==Kind.CROP_FARM?SEED_SLOTS:0),ItemStack.EMPTY);
        resetDefaultBounds(state);
    }

    public final com.dsh.awr.entity.Airfield airfield=new com.dsh.awr.entity.Airfield(this);
    public final Foundry foundry=new Foundry();
    public static Kind kindOf(Block block) {
        if(block==AwrBlocks.AIRFIELD.get())return Kind.AIRFIELD;
        if(block==AwrBlocks.DRUID_HUT.get())return Kind.DRUID_HUT;
        if(block==AwrBlocks.STABLE.get())return Kind.STABLE;
        if(block==AwrBlocks.FOUNDRY.get())return Kind.FOUNDRY;
        if (block == AwrBlocks.CROP_FARM.get()) {
            return Kind.CROP_FARM;
        }
        if (block == AwrBlocks.TREE_FARM.get()) {
            return Kind.TREE_FARM;
        }
        if (block == AwrBlocks.MINE_FARM.get()) {
            return Kind.MINE_FARM;
        }
        if (block == AwrBlocks.FISH_FARM.get()) {
            return Kind.FISH_FARM;
        }
        if (block == AwrBlocks.ANIMAL_PEN.get()) {
            return Kind.ANIMAL_PEN;
        }
        return null;
    }

    // ------------------------------------------------------------------ 基本状态

    public Kind kind() {
        return kind;
    }

    public int produced() {
        return produced;
    }

    public int animalLimit() {
        return limits.getOrDefault(species,animalLimit);
    }

    public void setAnimalLimit(int value) {
        int limit=Math.max(1,Math.min(32,value));
        if(species.isEmpty())animalLimit=limit;
        else limits.put(species,limit);
        setChanged();
    }

    // ------------------------------------------------------------------ 范围（AW2 式）

    public BlockPos boundsMin() {
        return boundsMin;
    }

    public BlockPos boundsMax() {
        return boundsMax;
    }

    /** 默认范围：方块正前方 1~5 格，左右 ±2 —— 和 AW2 {@code resetDefaultBounds} 完全一致。 */
    public void resetDefaultBounds(BlockState state) {
        Direction facing = state.hasProperty(AwrWorksiteBlock.FACING)
                ? state.getValue(AwrWorksiteBlock.FACING)
                : Direction.SOUTH;
        if(kind==Kind.FISH_FARM){
            var side=facing.getClockWise();
            setBounds(worldPosition.relative(facing).relative(side,-7).below(5),
                    worldPosition.relative(facing,11).relative(side,7));return;
        }
        if(kind==Kind.AIRFIELD){setBounds(worldPosition.offset(-6,0,-6),worldPosition.offset(6,6,6));return;}
        if(kind==Kind.DRUID_HUT){setBounds(worldPosition.offset(-7,-2,-7),worldPosition.offset(7,8,7));return;}
        if(kind==Kind.STABLE){
            var side=facing.getClockWise();
            setBounds(worldPosition.relative(facing,2).relative(side,-9),worldPosition.relative(facing,16).relative(side,9).above(8));return;
        }
        if(kind==Kind.FOUNDRY){
            var side=facing.getClockWise();
            setBounds(worldPosition.relative(facing,3).relative(side,-11),worldPosition.relative(facing,15).relative(side,11).above(12));return;
        }
        BlockPos near = worldPosition.relative(facing);
        BlockPos far = worldPosition.relative(facing, 5);
        if (facing.getAxis() == Direction.Axis.Z) {
            boundsMin = new BlockPos(worldPosition.getX() - 2, worldPosition.getY(),
                    Math.min(near.getZ(), far.getZ()));
            boundsMax = new BlockPos(worldPosition.getX() + 2, worldPosition.getY() + 3,
                    Math.max(near.getZ(), far.getZ()));
        } else {
            boundsMin = new BlockPos(Math.min(near.getX(), far.getX()), worldPosition.getY(),
                    worldPosition.getZ() - 2);
            boundsMax = new BlockPos(Math.max(near.getX(), far.getX()), worldPosition.getY() + 3,
                    worldPosition.getZ() + 2);
        }
        mineCursorY = Integer.MIN_VALUE;
        setChanged();
    }

    public void expandBounds(int dx, int dy, int dz) {
        BlockPos min = boundsMin.offset(-Math.max(0, dx), -Math.max(0, dy), -Math.max(0, dz));
        BlockPos max = boundsMax.offset(Math.max(0, dx), Math.max(0, dy), Math.max(0, dz));
        setBounds(min, max);
    }

    public void setBounds(BlockPos min, BlockPos max) {
        BlockPos lower = new BlockPos(Math.min(min.getX(), max.getX()), Math.min(min.getY(), max.getY()),
                Math.min(min.getZ(), max.getZ()));
        BlockPos upper = new BlockPos(Math.max(min.getX(), max.getX()), Math.max(min.getY(), max.getY()),
                Math.max(min.getZ(), max.getZ()));
        int span=kind==Kind.FOUNDRY?47:kind==Kind.STABLE?23:MAX_SPAN;
        if (upper.getX() - lower.getX() >= span || upper.getZ() - lower.getZ() >= span
                || upper.getY() - lower.getY() >= span) {
            return;
        }
        boundsMin = lower;
        boundsMax = upper;
        mineCursorY = Integer.MIN_VALUE;
        setChanged();
    }

    public int sizeX() {
        return boundsMax.getX() - boundsMin.getX() + 1;
    }

    public int sizeY() {
        return boundsMax.getY() - boundsMin.getY() + 1;
    }

    public int sizeZ() {
        return boundsMax.getZ() - boundsMin.getZ() + 1;
    }

    public AABB workArea() {
        return new AABB(boundsMin.getX(), boundsMin.getY(), boundsMin.getZ(),
                boundsMax.getX() + 1.0D, boundsMax.getY() + 1.0D, boundsMax.getZ() + 1.0D);
    }

    public boolean inBounds(BlockPos p) {
        return p.getX() >= boundsMin.getX() && p.getX() <= boundsMax.getX()
                && p.getY() >= boundsMin.getY() && p.getY() <= boundsMax.getY()
                && p.getZ() >= boundsMin.getZ() && p.getZ() <= boundsMax.getZ();
    }

    // ------------------------------------------------------------------ 工人

    /** 被指派到本方块、且仍在附近的工人数量。 */
    /** 在场并且<b>手里有锄头</b>的工人才算数 —— 没工具的闲人不能开动机器。 */
    public int workerCount(ServerLevel level) {
        List<AwrWorkerEntity> workers = level.getEntitiesOfClass(AwrWorkerEntity.class,
                workArea().inflate(6.0D),
                w -> w.isAlive() && w.canWork(this) && worldPosition.equals(w.assignedSite()));
        return workers.size();
    }

    /** 让在场的工人一起挥工具（视觉上正在干活）。 */
    public void swingWorkers(ServerLevel level) {
        for (AwrWorkerEntity w : level.getEntitiesOfClass(AwrWorkerEntity.class, workArea().inflate(6.0D),
                w -> w.isAlive() && w.canWork(this) && worldPosition.equals(w.assignedSite()))) {
            w.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            w.lookAtSite();
        }
    }

    public boolean hasWorker(ServerLevel level) {
        return workerCount(level) > 0;
    }

    /** 节奏：1 人 = 基准间隔，每多一人快一档，不快过下限。 */
    public int actionInterval(int workers) {
        int base = AwrConfig.WORKSITE_ACTION_INTERVAL_TICKS.get();
        int floor = AwrConfig.WORKSITE_MIN_ACTION_INTERVAL_TICKS.get();
        if (workers <= 0) {
            return base;
        }
        return Math.max(floor, base / workers);
    }

    // ------------------------------------------------------------------ tick

    public static void serverTick(Level level, BlockPos pos, BlockState state, AwrWorksiteBlockEntity site) {
        if(site.build.active()){site.build.tick();return;}
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if(site.kind==Kind.AIRFIELD){site.airfield.tick(serverLevel);return;}
        if(site.kind==Kind.FISH_FARM && (site.modes&3)==0)return;
        if(site.legacySeeds && serverLevel.getGameTime()%20==0)site.migrateSeeds(serverLevel);
        long now = serverLevel.getGameTime();
        if (now % 5L != 0L) {
            return;
        }
        int workers = site.workerCount(serverLevel);
        if (workers <= 0) {
            return;
        }
        // 干活期间一直挥工具（每次动作 + 每半秒补一次，动作间隔可能长到 3 秒）
        if (now % 10L == 0L) {
            site.swingWorkers(serverLevel);
        }
        int interval = site.actionInterval(workers);
        if (site.lastActionTick >= 0 && now - site.lastActionTick < interval) {
            return;
        }
        if(site.kind==Kind.FOUNDRY)site.lastActionTick=now;
        boolean done = switch (site.kind) {
            case ANIMAL_PEN -> site.workAnimalPen(serverLevel);
            case CROP_FARM -> site.workCropFarm(serverLevel);
            case TREE_FARM -> site.workTreeFarm(serverLevel);
            case MINE_FARM -> site.workMineFarm(serverLevel);
            case FISH_FARM -> site.workFishFarm(serverLevel);
            case AIRFIELD,DRUID_HUT,STABLE -> false;
            case FOUNDRY -> site.foundry.operate(site,serverLevel);
        };
        if (done) {
            site.lastActionTick = now;
            site.produced++;
            site.setChanged();
            site.swingWorkers(serverLevel);
            com.dsh.awr.AwrMod.LOGGER.info("[AWR-SITE] action kind={} workers={} interval={} tick={} produced={}",
                    site.kind, workers, interval, now, site.produced);
        }
    }

    /** 无视间隔立刻做一次（指派到岗时用，也方便自检）。 */
    public boolean forceAction(ServerLevel level) {
        if(build.active())return false;
        boolean done = switch (kind) {
            case ANIMAL_PEN -> workAnimalPen(level);
            case CROP_FARM -> workCropFarm(level);
            case TREE_FARM -> workTreeFarm(level);
            case MINE_FARM -> workMineFarm(level);
            case FISH_FARM -> workFishFarm(level);
            case AIRFIELD,DRUID_HUT,STABLE -> false;
            case FOUNDRY -> foundry.operate(this,level);
        };
        if (done) {
            produced++;
            lastActionTick = level.getGameTime();
            setChanged();
            swingWorkers(level);
            com.dsh.awr.AwrMod.LOGGER.info("[AWR-SITE] action(forced) kind={} produced={}", kind, produced);
        } else {
            com.dsh.awr.AwrMod.LOGGER.info("[AWR-SITE] action(forced) kind={} did nothing", kind);
        }
        return done;
    }

    // ------------------------------------------------------------------ 畜牧场（剪毛 / 捡蛋 / 繁殖 / 超编宰杀）

    private boolean workAnimalPen(ServerLevel level) {
        boolean did = false;

        // 1) 范围内掉落物直接进库存（AW2 的 findPickup）
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, workArea(), e -> e.isAlive() && !e.getItem().isEmpty())) {
            ItemStack stack = drop.getItem().copy();
            if (insertOutput(stack)) {
                drop.discard();
                did = true;
            }
        }

        // 2) 给能剪毛的羊剪毛（AW2 的 findShearTarget）
        if(enabled(4) && hasOutputSpace()){
            var shears=new ItemStack(Items.SHEARS);
            for(var a:level.getEntitiesOfClass(Animal.class,workArea(),this::selected)){
                if(a instanceof net.neoforged.neoforge.common.IShearable sh && sh.isShearable(null,shears,level,a.blockPosition())){
                    var wool=sh.onSheared(null,shears,level,a.blockPosition());
                    if(!insertOutput(wool))for(var drop:wool)sh.spawnShearedDrop(level,a.blockPosition(),drop);
                    did=true;break;
                }else if(a instanceof net.minecraft.world.entity.Shearable sh && sh.readyForShearing()){
                    sh.shear(SoundSource.NEUTRAL);did=true;break;
                }
            }
        }

        // 3) 超编：按物种分组，超过 animalLimit 就宰一头成年
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, workArea(), this::selected);
        Map<EntityType<?>, List<Animal>> byType = new HashMap<>();
        for (Animal animal : animals) {
            byType.computeIfAbsent(animal.getType(), k -> new ArrayList<>()).add(animal);
        }
        for (List<Animal> group : byType.values()) {
            if (enabled(16) && group.size() > limitFor(group.getFirst())) {
                for (Animal victim : group) {
                    if (victim.isBaby() || victim.hasCustomName() || victim.isLeashed() || victim.isVehicle()) {
                        continue;
                    }
                    victim.hurt(level.damageSources().generic(), victim.getMaxHealth() + 1.0F);
                    did = true;
                    break;
                }
            }
        }

        // 4) 繁殖：只 setInLove，让原版去配（绝不 spawnChildFromBreeding）
        List<Animal> pairs = new ArrayList<>();
        for (List<Animal> group : byType.values()) {
            if (enabled(8) && group.size() >= 2 && group.size()<limitFor(group.getFirst()) && group.stream().noneMatch(Animal::isInLove)) {
                pairs.addAll(group);
            }
        }
        if (!pairs.isEmpty()) {
            Animal first = null;
            for (Animal candidate : pairs) {
                if (candidate.getAge() == 0 && !candidate.isInLove() && candidate.canFallInLove()) {
                    first = candidate;
                    break;
                }
            }
            if (first != null) {
                for (Animal other : pairs) {
                    if (other != first && other.getType() == first.getType() && other.getAge() == 0
                            && !other.isInLove() && other.canFallInLove()) {
                        first.setInLove(null);
                        other.setInLove(null);
                        did = true;
                        break;
                    }
                }
            }
        }
        return did;
    }

    // ------------------------------------------------------------------ 农田（收获 → 入库 → 复种）

    private static String cropId(BlockState state){
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
    private static net.minecraft.world.item.Item planting(ServerLevel world,BlockPos pos,BlockState s){
        return switch(cropId(s)){
            case "farmersdelight:rice_panicles" -> net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:rice"));
            case "farmersdelight:onions" -> net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("farmersdelight:onion"));
            default -> s.getBlock().getCloneItemStack(world,pos,s).getItem();
        };
    }
    private Map<net.minecraft.world.item.Item,Integer> required(ServerLevel world){
        var needs=new HashMap<net.minecraft.world.item.Item,Integer>();
        for(var pos:BlockPos.betweenClosed(boundsMin,boundsMax)){
            var state=world.getBlockState(pos);
            if(state.getBlock() instanceof CropBlock){
                var item=planting(world,pos,state);
                if(item!=Items.AIR)needs.merge(item,1,Integer::sum);
            }
        }
        return needs;
    }
    private int reserved(net.minecraft.world.item.Item item){
        int n=0;
        for(int i=SLOTS;i<items.size();i++)if(items.get(i).is(item))n+=items.get(i).getCount();
        return n;
    }
    private void migrateSeeds(ServerLevel world){
        var needs=required(world);
        boolean retry=false;
        for(int i=0;i<SLOTS;i++){
            var stack=items.get(i);
            if(stack.isEmpty())continue;
            int n=dedicated(stack)?stack.getCount():Math.min(stack.getCount(),needs.getOrDefault(stack.getItem(),0)-reserved(stack.getItem()));
            if(n>0){if(put(items,stack.copyWithCount(n),SLOTS,items.size()))stack.shrink(n);else retry=true;}
        }
        legacySeeds=retry;setChanged();
    }
    private boolean workCropFarm(ServerLevel level) {
        if(legacySeeds)migrateSeeds(level);
        for(BlockPos pos:BlockPos.betweenClosed(boundsMin,boundsMax)){
            BlockState state=level.getBlockState(pos);
            if(!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state))continue;
            var drops=Block.getDrops(state,level,pos.immutable(),null);
            var seed=planting(level,pos,state);
            String id=cropId(state);
            boolean perennial=id.equals("farmersdelight:tomatoes") || id.equals("farmersdelight:tomatoes_on_rope") || id.equals("farmersdelight:rice_panicles");
            var next=copyItems();
            int need=Math.max(0,required(level).getOrDefault(seed,0)-reserved(seed));
            boolean replanted=perennial;
            for(var drop:drops){
                if(!replanted && drop.is(seed)){drop.shrink(1);replanted=true;}
                if(drop.isEmpty())continue;
                if(dedicated(drop)){
                    if(!put(next,drop,SLOTS,items.size()))return false;
                    continue;
                }
                if(drop.is(seed)&&need>0){
                    int save=Math.min(drop.getCount(),need);
                    if(!put(next,drop.split(save),SLOTS,items.size()))return false;
                    need-=save;
                }
                if(!put(next,drop,0,SLOTS))return false;
            }
            // 保留品种、含水和攀附状态，只将成熟度复位。
            var reset=state;
            for(var prop:state.getProperties())if(prop instanceof net.minecraft.world.level.block.state.properties.IntegerProperty age && age.getName().equals("age")){
                reset=state.setValue(age,age.getPossibleValues().stream().min(Integer::compare).orElse(0));break;
            }
            if(reset==state)reset=crop.getStateForAge(0);
            if(!WorkEffects.put(level,pos.immutable(),reset))return false;
            commit(next);return true;
        }
        return false;
    }

    private boolean workTreeFarm(ServerLevel level) {
        BlockPos target = null;
        for (BlockPos pos : BlockPos.betweenClosed(boundsMin, boundsMax)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LOGS)) {
                target = pos.immutable();
                break;
            }
        }
        if (target == null) {
            // 没有树可砍 → 找空地补种（需要库存里有树苗）
            for (BlockPos pos : BlockPos.betweenClosed(boundsMin, boundsMax)) {
                BlockState below = level.getBlockState(pos.below());
                if (!level.getBlockState(pos).isAir() || !below.is(BlockTags.DIRT)) {
                    continue;
                }
                for(var stack:items){
                    if(stack.isEmpty()||!(stack.getItem() instanceof net.minecraft.world.item.BlockItem bi)
                            ||!(bi.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock sapling))continue;
                    var state=sapling.defaultBlockState();
                    if(!state.canSurvive(level,pos)||!WorkEffects.put(level,pos.immutable(),state))continue;
                    stack.shrink(1);setChanged();return true;
                }
                return false;
            }
            return false;
        }
        List<ItemStack> drops = Block.getDrops(level.getBlockState(target), level, target, null);
        return extractBlock(level,target,drops);
    }

    private boolean extractBlock(ServerLevel level,BlockPos pos,List<ItemStack> drops){
        var next=copyItems();
        for(var stack:drops)if(!put(next,stack,0,SLOTS))return false;
        if(!WorkEffects.remove(level,pos))return false;
        commit(next);
        return true;
    }

    // ------------------------------------------------------------------ 矿场（自上而下挖）

    private boolean workMineFarm(ServerLevel level) {
        if (mineCursorY == Integer.MIN_VALUE) {
            mineCursorY = boundsMax.getY();
        }
        while (mineCursorY >= boundsMin.getY()) {
            for (int x = boundsMin.getX(); x <= boundsMax.getX(); x++) {
                for (int z = boundsMin.getZ(); z <= boundsMax.getZ(); z++) {
                    BlockPos pos = new BlockPos(x, mineCursorY, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || state.liquid() || state.is(Blocks.BEDROCK)
                            || state.hasBlockEntity() || state.getDestroySpeed(level,pos)<0 || state.getBlock() == AwrBlocks.MINE_FARM.get()) {
                        continue;
                    }
                    List<ItemStack> drops = Block.getDrops(state, level, pos, null,null,new ItemStack(Items.IRON_PICKAXE));
                    return extractBlock(level,pos,drops);
                }
            }
            mineCursorY--;
        }
        // 挖到底了，回到顶上重新开始（玩家可能填了新东西）
        mineCursorY = boundsMax.getY();
        return false;
    }

    // ------------------------------------------------------------------ 渔场（水里捞鱼）

    private boolean workFishFarm(ServerLevel level) {
        int water = 0;
        for (BlockPos pos : BlockPos.betweenClosed(boundsMin, boundsMax)) {
            FluidState fluid = level.getFluidState(pos);
            if (fluid.is(Fluids.WATER)) {
                water++;
                if (water >= 4) {
                    break;
                }
            }
        }
        if (water < 4) {
            return false; // AW2 要求范围内有水体
        }
        if (!hasOutputSpace()) {
            return false;
        }

        net.minecraft.world.entity.Entity fisher = findFisher(level);
        if (fisher == null) {
            return false;
        }
        if(!enabled(1) && !enabled(2))return false;
        if(enabled(2) && (!enabled(1) || level.random.nextInt(5)==0))return insertOutput(new ItemStack(Items.INK_SAC));
        List<ItemStack> catches = rollFishing(level, fisher);
        if(!enabled(2))catches=catches.stream().filter(s->!s.is(Items.INK_SAC)).toList();
        return catches.stream().anyMatch(s->!s.isEmpty()) && insertOutput(catches);
    }

    /**
     * 抽一次钓鱼战利品：85% 鱼 / 10% 垃圾 / 5% 宝藏。
     *
     * <p>为什么不直接滚 {@code minecraft:gameplay/fishing}：那张父表的条目带
     * {@code entity_properties -> fishing_hook -> in_open_water} 条件，上下文里的 THIS_ENTITY
     * 必须是真正的钓钩实体；我们传玩家 → 条件永不满足 → 宝藏永远抽不到（实测 500 次 0 个）。
     * 直接滚三个子表就没有这层条件，宝藏、附魔书、命名牌都能出。</p>
     */
    private List<ItemStack> rollFishing(ServerLevel level, net.minecraft.world.entity.Entity fisher) {
        var server = level.getServer();
        if (server == null) {
            return List.of();
        }
        var lootData = server.reloadableRegistries();
        // 5% 直接滚宝藏子表（父表的宝藏条目被 fishing_hook 条件挡着，永远抽不到）；
        // 其余 95% 滚父表 —— 这样其它 mod 往钓鱼表里塞的东西（比如巫术学的魔法水晶）也都还在。
        int roll = level.random.nextInt(100);
        net.minecraft.world.level.storage.loot.LootTable table = lootData.getLootTable(roll < 5
                ? net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.ResourceLocation.withDefaultNamespace("gameplay/fishing/treasure"))
                : net.minecraft.world.level.storage.loot.BuiltInLootTables.FISHING);
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        net.minecraft.world.phys.Vec3.atCenterOf(worldPosition))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL,
                        new ItemStack(Items.FISHING_ROD))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY,
                        fisher)
                .withLuck(fisher instanceof net.minecraft.world.entity.player.Player pl ? pl.getLuck() : 0.0F)
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.FISHING);
        return table.getRandomItems(params);
    }

    /** 谁在钓：优先本方块的在岗工人，其次最近玩家（只用来提供运气与战利品上下文）。 */
    private net.minecraft.world.entity.Entity findFisher(ServerLevel level) {
        net.minecraft.world.entity.Entity best = null;
        double bestDist = Double.MAX_VALUE;
        for (AwrWorkerEntity worker : level.getEntitiesOfClass(AwrWorkerEntity.class, workArea().inflate(1.0D))) {
            if (getBlockPos().equals(worker.assignedSite())) {
                double d = worker.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(getBlockPos()));
                if (d < bestDist) {
                    bestDist = d;
                    best = worker;
                }
            }
        }
        if (best != null) {
            return best;
        }
        var player = level.getNearestPlayer(
                net.minecraft.world.phys.Vec3.atCenterOf(getBlockPos()).x,
                net.minecraft.world.phys.Vec3.atCenterOf(getBlockPos()).y,
                net.minecraft.world.phys.Vec3.atCenterOf(getBlockPos()).z,
                64.0D, false);
        return player;
    }

    // ------------------------------------------------------------------ 产出库存

    /** 数一下范围里有多少成熟作物（调试 / cropprobe 用）。 */
    public int countMatureCrops(ServerLevel level) {
        int mature = 0;
        for (BlockPos p : BlockPos.betweenClosed(boundsMin, boundsMax)) {
            net.minecraft.world.level.block.state.BlockState st = level.getBlockState(p);
            if (st.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop && crop.isMaxAge(st)) {
                mature++;
            }
        }
        return mature;
    }

    public boolean hasOutputSpace() {
        for (ItemStack stack : items) {
            if (stack.isEmpty() || stack.getCount() < stack.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    /** 全部塞进库存才返回 true；塞不下就原样丢在方块附近，绝不蒸发。 */
    private NonNullList<ItemStack> copyItems(){
        var next=NonNullList.withSize(items.size(),ItemStack.EMPTY);
        for(int i=0;i<items.size();i++)next.set(i,items.get(i).copy());
        return next;
    }
    private void commit(NonNullList<ItemStack> next){
        for(int i=0;i<items.size();i++)items.set(i,next.get(i));
        setChanged();
    }
    private static boolean put(NonNullList<ItemStack> dest,ItemStack stack,int from,int end){
        if(stack.isEmpty())return true;
        int space=0;
        for(int i=from;i<end;i++){
            var slot=dest.get(i);
            if(slot.isEmpty())space+=stack.getMaxStackSize();
            else if(ItemStack.isSameItemSameComponents(slot,stack))space+=slot.getMaxStackSize()-slot.getCount();
        }
        if(space<stack.getCount())return false;
        var left=stack.copy();
        for(int i=from;i<end&&!left.isEmpty();i++){
            var slot=dest.get(i);
            if(ItemStack.isSameItemSameComponents(slot,left)){
                int n=Math.min(left.getCount(),slot.getMaxStackSize()-slot.getCount());
                slot.grow(n);left.shrink(n);
            }
        }
        for(int i=from;i<end&&!left.isEmpty();i++)if(dest.get(i).isEmpty())dest.set(i,left.split(left.getMaxStackSize()));
        return left.isEmpty();
    }
    public boolean insertOutput(List<ItemStack> stacks){
        var next=copyItems();
        for(var s:stacks)if(!put(next,s,0,SLOTS))return false;
        commit(next);return true;
    }

    public boolean insertOutput(ItemStack stack) {
        return insertOutput(List.of(stack));
    }

    public NonNullList<ItemStack> items() {
        return items;
    }

    // ------------------------------------------------------------------ WorldlyContainer

    @Override
    public int[] getSlotsForFace(Direction side) {
        int[] slots = new int[SLOTS];
        for (int i = 0; i < SLOTS; i++) {
            slots[i] = i;
        }
        return slots;
    }

    @Override
    public boolean canPlaceItemThroughFace(int index, ItemStack stack, Direction side) {
        return false; // 只出不进（树苗例外，靠 GUI 塞）
    }

    @Override
    public boolean canTakeItemThroughFace(int index, ItemStack stack, Direction side) {
        return exportable(index);
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack result = ContainerHelper.removeItem(items, slot, amount);
        if (!result.isEmpty()) {
            setChanged();
        }
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public boolean stillValid(net.minecraft.world.entity.player.Player player) {
        return level != null && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getX() + 0.5D, worldPosition.getY() + 0.5D,
                        worldPosition.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    // ------------------------------------------------------------------ NBT

    @Override
    protected void saveAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        build.save(tag);if(kind==Kind.AIRFIELD)airfield.save(tag);if(kind==Kind.FOUNDRY)foundry.save(tag);
        super.saveAdditional(tag,provider);
        tag.putString("Kind", kind.name());
        tag.putString("Planting",planting.name());
        tag.putInt("Modes",modes);tag.putString("Species",species);
        if(!legacySeeds)tag.putBoolean("SeedSections",true);
        if(kind==Kind.FISH_FARM)tag.putBoolean("PondDepthV2",true);
        tag.putLong("BoundsMin", boundsMin.asLong());
        tag.putLong("BoundsMax", boundsMax.asLong());
        tag.putLong("LastActionTick", lastActionTick);
        tag.putInt("Produced", produced);
        tag.putInt("AnimalLimit", animalLimit);
        var caps=new CompoundTag();
        limits.forEach(caps::putInt);
        tag.put("SpeciesLimits",caps);
        tag.putInt("MineCursorY", mineCursorY);
        ContainerHelper.saveAllItems(tag, items,provider);
    }

    @Override
    protected void loadAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        build.load(tag);if(kind==Kind.AIRFIELD)airfield.load(tag);if(kind==Kind.FOUNDRY)foundry.load(tag);
        super.loadAdditional(tag,provider);
        try{planting="ROOTS".equals(tag.getString("Planting")) ? Planting.FIELD : Planting.valueOf(tag.getString("Planting"));}catch(IllegalArgumentException ignored){planting=Planting.AUTO;}
        modes=tag.contains("Modes")?tag.getInt("Modes"):31;species=tag.getString("Species");
        legacySeeds=kind==Kind.CROP_FARM&&!tag.getBoolean("SeedSections");
        if (tag.contains("Kind")) {
            Kind parsed = Kind.byName(tag.getString("Kind"));
            if (parsed != null) {
                kind = parsed;
            }
        }
        if (tag.contains("BoundsMin") && tag.contains("BoundsMax")) {
            boundsMin = BlockPos.of(tag.getLong("BoundsMin"));
            boundsMax = BlockPos.of(tag.getLong("BoundsMax"));
        }
        lastActionTick = tag.contains("LastActionTick") ? tag.getLong("LastActionTick") : -1L;
        produced = tag.getInt("Produced");
        animalLimit = tag.contains("AnimalLimit") ? tag.getInt("AnimalLimit") : 6;
        limits.clear();
        var caps=tag.getCompound("SpeciesLimits");
        for(var id:caps.getAllKeys())limits.put(id,Math.clamp(caps.getInt(id),1,32));
        mineCursorY = tag.contains("MineCursorY") ? tag.getInt("MineCursorY") : Integer.MIN_VALUE;
        items.clear();
        // First placement of an unrotated blueprint. Subsequent saves use normal world coordinates.
        if(!tag.contains("BoundsMin") && tag.contains("PlotOffset")){
            int[] r=tag.getIntArray("PlotOffset");
            if(r.length==6 && java.util.Arrays.stream(r).allMatch(v->v>=(kind==Kind.FOUNDRY?-23:-16) && v<=(kind==Kind.FOUNDRY?23:16))
                && r[3]>=r[0] && r[4]>=r[1] && r[5]>=r[2]
                && r[3]-r[0]<(kind==Kind.FOUNDRY?47:kind==Kind.STABLE?23:16) && r[4]-r[1]<16 && r[5]-r[2]<(kind==Kind.FOUNDRY?47:kind==Kind.STABLE?23:16)){
                boundsMin=worldPosition.offset(r[0],r[1],r[2]);
                boundsMax=worldPosition.offset(r[3],r[4],r[5]);
            }
        }
        // Only expand the old, unedited 15 x 11 pond. Do not excavate existing worlds.
        if(kind==Kind.FISH_FARM && !tag.contains("PondDepthV2") && boundsMin.getY()==worldPosition.getY()-2 && boundsMax.getY()==worldPosition.getY()
                && ((sizeX()==15 && sizeZ()==11)||(sizeX()==11 && sizeZ()==15)))boundsMin=boundsMin.below(3);
        ContainerHelper.loadAllItems(tag, items,provider);
    }

    public int previewPlan=-1;
    @Override public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider p){
        var tag=new CompoundTag();if(kind==Kind.FOUNDRY)foundry.save(tag);tag.putInt("Preview",build.editable()?build.type()+1:0);tag.putLong("BoundsMin",boundsMin.asLong());tag.putLong("BoundsMax",boundsMax.asLong());return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,net.minecraft.core.HolderLookup.Provider p){
        if(kind==Kind.FOUNDRY)foundry.load(tag);previewPlan=tag.getInt("Preview")-1;
        if(tag.contains("BoundsMin")){boundsMin=BlockPos.of(tag.getLong("BoundsMin"));boundsMax=BlockPos.of(tag.getLong("BoundsMax"));}
    }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    @Override public void onDataPacket(net.minecraft.network.Connection c,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,net.minecraft.core.HolderLookup.Provider p){
        handleUpdateTag(packet.getTag(),p);
    }
}
