package com.dsh.awr.mixin;

import com.dsh.awr.combat.Allies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class AttackMixin {
    // Both vanilla sweep and domesticated mobs (including dragons) query the owner's team.
    @Inject(method="isAlliedTo(Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
    private void awr$team(Entity other,CallbackInfoReturnable<Boolean> result){
        if((Object)this instanceof Player player&&Allies.friendly(player,other))result.setReturnValue(true);
    }
}
