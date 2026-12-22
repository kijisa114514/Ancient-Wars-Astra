package com.dsh.awr.mixin;

import com.dsh.awr.combat.Allies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class FireMixin {
    @Inject(method="igniteForTicks",at=@At("HEAD"),cancellable=true)
    private void awr$preventIgnition(int duration,CallbackInfo info){
        if(duration>0&&Allies.incidental((Entity)(Object)this))info.cancel();
    }
}
