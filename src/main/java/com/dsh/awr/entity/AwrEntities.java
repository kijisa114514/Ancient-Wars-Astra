package com.dsh.awr.entity;

import com.dsh.awr.AwrMod;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import net.neoforged.neoforge.registries.DeferredHolder;

public final class AwrEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, AwrMod.MODID);

    public static final DeferredHolder<EntityType<?>,EntityType<AwrWorkerEntity>> WORKER = ENTITY_TYPES.register("worker",
            () -> EntityType.Builder.of(AwrWorkerEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build(AwrMod.MODID + ":worker"));

    public static final DeferredHolder<EntityType<?>,EntityType<AwrCourierEntity>> COURIER = ENTITY_TYPES.register("courier",
            () -> EntityType.Builder.of(AwrCourierEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build(AwrMod.MODID + ":courier"));

    private AwrEntities() {
    }

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(WORKER.get(), AwrWorkerEntity.createAttributes().build());
        event.put(COURIER.get(), AwrCourierEntity.createAttributes().build());
    }
}
