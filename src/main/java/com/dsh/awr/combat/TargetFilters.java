package com.dsh.awr.combat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.npc.AbstractVillager;

/**
 * AW2X 4.0 {@code firearm/TargetFilters} 的 1:1 移植。
 *
 * <p>AW2 1.12 的阵营 NPC 只按势力关系选目标（{@code NpcFaction#canTarget}），
 * 而 Remastered 的 {@code NpcTargeting} 在扩宽目标池之后需要一份共享黑名单。
 * 这里保持"一处定义、所有索敌路径共用"的原始设计。</p>
 */
public final class TargetFilters {
    private TargetFilters() {
    }

    public static boolean excluded(Entity attacker,LivingEntity target){
        // Exhibition troops never participate in a command-block exercise.
        if(attacker.getTags().contains("astra_battle")!=target.getTags().contains("astra_battle")
            ||attacker.getTags().contains("astra_field")!=target.getTags().contains("astra_field"))return true;
        if(target instanceof com.dsh.awr.entity.CrewedVehicle v)
            return v.getOperator()==null||!v.getOperator().isAlive();
        return false;
    }

    /** 永远不该被士兵选中的东西：动物、宠物、坐骑、村民、蝙蝠、幻翼、载有乘客的实体。 */
    public static boolean isBlacklisted(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if(living instanceof com.dsh.awr.entity.CrewedVehicle v)return v.getOperator()==null||!v.getOperator().isAlive();
        if (living instanceof Animal) {
            return true;
        }
        if (living instanceof Bat || living instanceof Phantom) {
            return true;
        }
        if (living instanceof TamableAnimal tame && tame.isTame()) {
            return true;
        }
        if (living instanceof AbstractHorse horse && horse.isTamed()) {
            return true;
        }
        if (living instanceof AbstractVillager) {
            return true;
        }
        // 打骑手，不打坐骑。
        return !living.getPassengers().isEmpty();
    }
}
