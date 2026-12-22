package com.dsh.awr.menu;

import com.dsh.awr.AwrMod;
import com.dsh.awr.entity.SiegeEngine;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public class SiegeEngineMenu extends AbstractContainerMenu {
    private final int engineId;

    public SiegeEngineMenu(int id, Inventory inventory, SiegeEngine engine) {
        super(AwrMod.SIEGE_ENGINE_MENU.get(), id);
        this.engineId = engine.getId();
    }

    public SiegeEngineMenu(int id, Inventory inventory, int engineId) {
        super(AwrMod.SIEGE_ENGINE_MENU.get(), id);
        this.engineId = engineId;
    }

    public SiegeEngine getEngine(Player player) {
        return player.level().getEntity(engineId) instanceof SiegeEngine engine ? engine : null;
    }

    @Override
    public boolean stillValid(Player player) {
        SiegeEngine engine = getEngine(player);
        return engine != null && player.distanceToSqr(engine) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        SiegeEngine engine = getEngine(player);
        if (engine==null || !stillValid(player) || !engine.isAlive()) return false;
        if (id>=2 && id<=5) return engine.openHold(player,id-2);
        if (id==6) return engine.selectAmmo(player);
        if(id==7&&engine.isLadder()&&!engine.ladderLocked()){
            engine.ladder.use(player);return true;
        }
        if (id==0) return engine.board(player);
        if (id == 1) {
            return engine.playerFire(player);
        }
        return false;
    }
}
