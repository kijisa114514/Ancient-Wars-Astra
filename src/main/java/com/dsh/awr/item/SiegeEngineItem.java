package com.dsh.awr.item;

import com.dsh.awr.AwrMod;
import com.dsh.awr.entity.FactionUnit;
import com.dsh.awr.entity.SiegeEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class SiegeEngineItem extends Item {
    private final SiegeEngine.Type type;

    private final int tier;
    public SiegeEngineItem(SiegeEngine.Type type, Properties properties) {
        this(type,properties,1);
    }
    public SiegeEngineItem(SiegeEngine.Type type,Properties properties,int tier) {
        super(properties);
        this.tier=tier;
        this.type = type;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            BlockPos pos = player.blockPosition().relative(player.getDirection(), 3);
            SiegeEngine engine = AwrMod.SIEGE_ENGINE.get().create(level);
            if (engine != null) {
                engine.setEngineType(type);
                engine.setTier(tier);
                engine.setFaction("player");
                com.dsh.awr.combat.Allies.mark(engine,player.getUUID());
                engine.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D,
                        player.getYRot(), 0.0F);
                if (!level.noCollision(engine) || !level.mayInteract(player,pos) || !level.addFreshEntity(engine))
                    return InteractionResultHolder.fail(stack);
                FactionUnit crew = type.cargo || type==SiegeEngine.Type.PONTOON_BRIDGE || type==SiegeEngine.Type.HEAVY_LADDER ? null : AwrMod.FACTION_UNIT.get().create(level);
                if (crew != null) {
                    crew.moveTo(engine.getX(), engine.getY(), engine.getZ(), player.getYRot(), 0.0F);
                    crew.configure("player", "engineer", "", engine.blockPosition(), null);
                    level.addFreshEntity(crew);
                    crew.startRiding(engine, true);
                }
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
