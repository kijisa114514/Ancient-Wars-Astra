package com.dsh.awr.worksite;

import com.dsh.awr.AwrConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 工作方块的公共基类 —— 这里是 AWR 与 AW2 重制版最重要的分道扬镳处。
 *
 * <h2>新的产能模型</h2>
 * <pre>
 *   吞吐（动作/秒） = min(基础设施供能 / 单动作成本, 全局硬上限, 劳动倍率)
 *   劳动倍率       = 1.0 + 0.25 × 工人数   （0 人 = 1.0/s，4 人 = 2.0/s）
 * </pre>
 *
 * <p><b>工人不产能量</b>，只决定「同一个能量池能榨出多快的节奏」；能量必须由基础设施
 * （风车/水车/畜力，后续实现）持续注入。AW2 重制版的做法是「工人站一次 +1600 能量、
 * 每动作 -100」，池子永远填得比漏得快，于是吞吐只受硬编码的 {@code processed < 8} 限制，
 * 最终表现为 0.8 动作/tick —— 一个农夫顶掉半个工厂。</p>
 *
 * <p>本类把三层限制都显式化，任何一个都不能被绕过：</p>
 * <ol>
 *   <li>{@link #energy} —— 只有 {@link #addEnergy(int)} 能加，供能方是基础设施；</li>
 *   <li>{@link AwrConfig#WORKSITE_MAX_ACTIONS_PER_SECOND} —— 全局硬上限；</li>
 *   <li>{@link #actionIntervalTicks()} —— 由工人数换算的动作间隔，永远不会快过硬上限。</li>
 * </ol>
 */
public abstract class WorksiteBlockEntity extends BlockEntity {

    private int energy;
    private int workers;
    private int produced;
    private long lastActionTick = -1L;
    /** 环境供能的零头累积，避免每秒 2 点能量时因取整永远不增加。 */
    private int ambientRemainder;

    protected WorksiteBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------ 子类实现

    /**
     * 执行一次动作。返回 false 表示「条件不满足，这一轮不算数」（例如原料不足），
     * 此时不扣能量、不进冷却。
     */
    protected abstract boolean performAction(ServerLevel level, BlockPos pos);

    /** 供 {@link com.dsh.awr.worksite.TestWorksiteBlockEntity} 之类做自我诊断。 */
    public abstract String describe();

    // ------------------------------------------------------------------ 数值

    public int energy() {
        return energy;
    }

    public int capacity() {
        return AwrConfig.WORKSITE_CAPACITY.get();
    }

    public int actionCost() {
        return AwrConfig.WORKSITE_ACTION_COST.get();
    }

    public int workers() {
        return workers;
    }

    public void setWorkers(int count) {
        int clamped = Math.max(0, Math.min(4, count));
        if (clamped != workers) {
            workers = clamped;
            setChanged();
        }
    }

    public int produced() {
        return produced;
    }

    /** 0 工人 = 1.0，4 工人 = 2.0。 */
    public double laborMultiplier() {
        return 1.0D + 0.25D * workers;
    }

    /** 当前节奏下两个动作之间的最小间隔（tick），永远不会快过全局硬上限。 */
    public int actionIntervalTicks() {
        int ceiling = AwrConfig.WORKSITE_MAX_ACTIONS_PER_SECOND.get();
        double perSecond = Math.min(ceiling, laborMultiplier());
        return (int) Math.max(1L, Math.round(20.0D / perSecond));
    }

    /** 供基础设施（后续）调用。 */
    public void addEnergy(int amount) {
        if (amount <= 0) {
            return;
        }
        int cap = capacity();
        if (energy >= cap) {
            return;
        }
        energy = Math.min(cap, energy + amount);
        setChanged();
    }

    // ------------------------------------------------------------------ tick

    public static void serverTick(Level level, BlockPos pos, BlockState state, WorksiteBlockEntity worksite) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        worksite.tickAmbientEnergy();
        worksite.tryWork(serverLevel);
    }

    private void tickAmbientEnergy() {
        int perSecond = AwrConfig.WORKSITE_AMBIENT_ENERGY.get();
        if (perSecond <= 0) {
            return;
        }
        ambientRemainder += perSecond;
        if (ambientRemainder >= 20) {
            int gain = ambientRemainder / 20;
            ambientRemainder -= gain * 20;
            addEnergy(gain);
        }
    }

    private void tryWork(ServerLevel level) {
        long now = level.getGameTime();
        if (lastActionTick >= 0 && now - lastActionTick < actionIntervalTicks()) {
            return;
        }
        if (energy < actionCost()) {
            return;
        }
        if (!performAction(level, worldPosition)) {
            return;
        }
        energy -= actionCost();
        produced++;
        lastActionTick = now;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        tag.putInt("Energy", energy);
        tag.putInt("Workers", workers);
        tag.putInt("Produced", produced);
        tag.putLong("LastActionTick", lastActionTick);
    }

    @Override
    protected void loadAdditional(CompoundTag tag,net.minecraft.core.HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        energy = tag.getInt("Energy");
        workers = tag.getInt("Workers");
        produced = tag.getInt("Produced");
        lastActionTick = tag.contains("LastActionTick") ? tag.getLong("LastActionTick") : -1L;
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag,provider);
        return tag;
    }
}
