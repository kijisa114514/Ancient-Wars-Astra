package com.dsh.awr.block;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.dsh.awr.garrison.GarrisonService;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class UnitStationBlockEntity extends BlockEntity {
    private String faction = "";
    private String role = "";
    private String legacyEntity = "";
    private String mainhand = "";
    private int playerRange = 16;
    private int spawnDelay = 20;
    private boolean active = false;
    private boolean once,spent;
    public boolean once(){return once;}
    public boolean spent(){return spent;}
    public void consume(){spent=true;setChanged();}
    private int quietTicks;
    private int garrisonCooldown;
    private final List<UUID> unitIds = new ArrayList<>();

    public UnitStationBlockEntity(BlockPos pos, BlockState state) {
        super(AwrMod.UNIT_STATION_BE.get(), pos, state);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("once",once);
        tag.putBoolean("spent",spent);
        tag.putString("faction", faction);
        tag.putString("role", role);
        tag.putString("legacy_entity", legacyEntity);
        tag.putString("mainhand", mainhand);
        tag.putInt("player_range", playerRange);
        tag.putInt("spawn_delay", spawnDelay);
        tag.putInt("quiet_ticks", quietTicks);
        tag.putInt("garrison_cooldown", garrisonCooldown);
        long[] ids = new long[unitIds.size() * 2];
        for (int i = 0; i < unitIds.size(); i++) {
            UUID id = unitIds.get(i);
            ids[i * 2] = id.getMostSignificantBits();
            ids[i * 2 + 1] = id.getLeastSignificantBits();
        }
        tag.putLongArray("units", ids);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        once=tag.getBoolean("once");
        spent=tag.getBoolean("spent");
        faction = tag.getString("faction");
        role = tag.getString("role");
        legacyEntity = tag.getString("legacy_entity");
        mainhand = tag.getString("mainhand");
        playerRange = tag.contains("player_range") ? tag.getInt("player_range") : 16;
        spawnDelay = tag.contains("spawn_delay") ? tag.getInt("spawn_delay") : 20;
        quietTicks = tag.getInt("quiet_ticks");
        garrisonCooldown = tag.getInt("garrison_cooldown");
        unitIds.clear();
        long[] ids = tag.getLongArray("units");
        for (int i = 0; i + 1 < ids.length; i += 2) {
            unitIds.add(new UUID(ids[i], ids[i + 1]));
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, UnitStationBlockEntity be) {
        if (!(level instanceof ServerLevel server)) return;
        if ((level.getGameTime()+net.minecraft.util.Mth.getSeed(pos))%20L!=0L || be.spent) return;
        if(be.once){
            if(!com.dsh.awr.entity.FactionUnit.isCombatRole(be.role) || be.faction.isBlank()
                    || com.dsh.awr.worldgen.WorldgenData.get(server).buildingAt(pos))return;
            if(be.garrisonCooldown>0){be.garrisonCooldown-=20;return;}
            int radius=Math.clamp(be.playerRange,4,96);
            if(server.getNearestPlayer(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,radius,false)==null)return;
            if(be.spawnDelay>0){be.spawnDelay=Math.max(0,be.spawnDelay-20);be.setChanged();if(be.spawnDelay>0)return;}
            GarrisonService.once(server,pos,be);
            return;
        }
        Player player = level.getNearestPlayer(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, be.playerRange, false);
        boolean now = player != null;
        if (now != be.active) {
            be.active = now;
            be.setChanged();
        }
        GarrisonService.tickStation(server, pos, be, player, player);
        if (now) {
            server.sendParticles(ParticleTypes.END_ROD,
                    pos.getX() + 0.5D, pos.getY() + 0.7D, pos.getZ() + 0.5D,
                    1, 0.15D, 0.15D, 0.15D, 0.0D);
        }
    }

    public int quietTicks() { return quietTicks; }
    public void setQuietTicks(int value) { quietTicks = value; }
    public int garrisonCooldown() { return garrisonCooldown; }
    public void setGarrisonCooldown(int value) { garrisonCooldown = value; }
    public List<UUID> unitIds() { return unitIds; }

    public String faction() { return faction; }
    public String role() { return role; }
    public String legacyEntity() { return legacyEntity; }
    public String mainhand() { return mainhand; }
    public int playerRange() { return playerRange; }
    public int spawnDelay() { return spawnDelay; }
    public boolean active() { return active; }
}
