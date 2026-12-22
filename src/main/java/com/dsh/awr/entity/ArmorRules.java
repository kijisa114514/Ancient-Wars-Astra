package com.dsh.awr.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.entity.player.Player;

final class ArmorRules {
    private ArmorRules(){}

    static boolean ricochet(Projectile p){
        if(p instanceof SiegeProjectile r)return r.sticks();
        return p instanceof AbstractArrow || p instanceof ThrowableProjectile
            || p.getType().is(net.minecraft.tags.EntityTypeTags.ARROWS)
            || spear(p);
    }
    private static boolean spear(Projectile p){
        String id=BuiltInRegistries.ENTITY_TYPE.getKey(p.getType()).getPath();
        return id.contains("javelin") || id.contains("spear") || id.contains("throwing_");
    }
    static boolean blast(DamageSource src){
        if(src.getDirectEntity() instanceof SiegeProjectile)return false;
        if(src.getDirectEntity()!=null && !BuiltInRegistries.ENTITY_TYPE.getKey(src.getDirectEntity().getType())
                .getNamespace().equals("minecraft"))return false;
        return src.is(DamageTypes.EXPLOSION) || src.is(DamageTypes.PLAYER_EXPLOSION)
            || src.is(DamageTypes.BAD_RESPAWN_POINT) || src.is(DamageTypes.FIREWORKS);
    }
    static float factor(DamageSource src){
        Entity direct=src.getDirectEntity();
        if(direct instanceof Kestrel&&src.is(DamageTypes.MOB_PROJECTILE))return .30f;
        // SiegeShot deliberately uses an explosion damage type. Resolve its ammunition first.
        if(direct instanceof SiegeProjectile r){
            return switch(r.round()){
                case MOSIN -> 0;
                case BAZOOKA -> 1;
                case MAXIM,T35_MG -> .30f;
                case PAK36,ZIS3,FLAK50,FLAK88,MORTAR,T35_MAIN,T35_GUN,ONTOS -> 1f;
                case LEGACY -> switch(r.shape()){
                    case IRON,GRAPE,CANISTER -> .20f;
                    case BULLET -> .30f;
                    case STONE,PEBBLE,BOLT,ROCKET -> 0f;
                };
            };
        }
        if(src.is(DamageTypeTags.IS_FIRE))return 0;
        if(blast(src) || src.is(DamageTypeTags.IS_EXPLOSION))return 1;
        if(src.is(DamageTypeTags.IS_PROJECTILE) || src.is(DamageTypes.THROWN) || src.is(DamageTypes.TRIDENT)
                || (direct instanceof Projectile p && ricochet(p)))return 0;
        if(src.is(DamageTypes.PLAYER_ATTACK) || src.is(DamageTypes.MOB_ATTACK)
                || src.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || src.is(DamageTypes.STING)
                || (direct instanceof LivingEntity && src.isDirect() && !src.is(DamageTypes.THORNS)
                    && !src.is(DamageTypes.SONIC_BOOM) && !src.is(DamageTypeTags.BYPASSES_ARMOR)))return .05f;
        return 1;
    }
}

