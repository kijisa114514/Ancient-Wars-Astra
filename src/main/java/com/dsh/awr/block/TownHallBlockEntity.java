package com.dsh.awr.block;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class TownHallBlockEntity extends BlockEntity {
    private String townName = "";
    private String faction = "";
    private int cell = 0;
    private int wallR = 0;
    private int wallCount = 0;
    private BlockPos center = BlockPos.ZERO;

    public TownHallBlockEntity(BlockPos pos, BlockState state) {
        super(AwrMod.TOWN_HALL_BE.get(), pos, state);
    }

    public void configure(String townName, String faction, int cell, int wallR, int wallCount, BlockPos center) {
        this.townName = townName == null ? "" : townName;
        this.faction = faction == null ? "" : faction;
        this.cell = cell;
        this.wallR = wallR;
        this.wallCount = wallCount;
        this.center = center == null ? BlockPos.ZERO : center.immutable();
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("town", townName);
        tag.putString("faction", faction);
        tag.putInt("cell", cell);
        tag.putInt("wall_r", wallR);
        tag.putInt("wall_count", wallCount);
        tag.putLong("center", center.asLong());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        townName = tag.getString("town");
        faction = tag.getString("faction");
        cell = tag.getInt("cell");
        wallR = tag.getInt("wall_r");
        wallCount = tag.getInt("wall_count");
        center = tag.contains("center") ? BlockPos.of(tag.getLong("center")) : BlockPos.ZERO;
    }

    public String townName() { return townName; }
    public String faction() { return faction; }
    public int cell() { return cell; }
    public int wallR() { return wallR; }
    public int wallCount() { return wallCount; }
    public BlockPos center() { return center; }
}
