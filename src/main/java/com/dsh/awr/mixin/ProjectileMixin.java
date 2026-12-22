package com.dsh.awr.mixin;

import com.dsh.awr.combat.Allies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Projectile.class)
abstract class ProjectileMixin {
    @Inject(method="canHitEntity",at=@At("HEAD"),cancellable=true)
    private void awr$passThrough(Entity victim,CallbackInfoReturnable<Boolean> result){
        if(Allies.skip((Projectile)(Object)this,victim))result.setReturnValue(false);
    }
}
