package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Large normal templates reserve their site first, then resume at an exact row after reload. */
record StructureBuild(String id, StructureBB bb, int turns, String biome, StructureWriter.Cursor cursor) {
    StructureBuild(String id, StructureBB bb, int turns, String biome) {
        this(id,bb,turns,biome,new StructureWriter.Cursor());
    }

    CompoundTag save() {
        var tag=new CompoundTag();
        tag.putString("id",id);
        tag.putLong("min",bb.min.asLong());
        tag.putLong("max",bb.max.asLong());
        tag.putInt("turns",turns);
        tag.putString("biome",biome);
        tag.putInt("row",cursor.row);
        tag.putInt("total",cursor.total);
        return tag;
    }

    static StructureBuild load(CompoundTag tag) {
        var bb=new StructureBB(BlockPos.of(tag.getLong("min")),BlockPos.of(tag.getLong("max")));
        var job=new StructureBuild(tag.getString("id"),bb,tag.getInt("turns"),tag.getString("biome"));
        job.cursor.row=tag.getInt("row");
        job.cursor.total=tag.getInt("total");
        return job;
    }

    static boolean advance(ServerLevel level, WorldgenData data, long deadline) {
        int remaining=data.builds.size();
        while (remaining-->0 && System.nanoTime()<deadline) {
            var job=data.builds.removeFirst();
            if (!WorldgenHandler.loaded(level,job.bb)) {
                data.builds.addLast(job);
                continue;
            }
            data.setDirty();
            try {
                if (!job.step(level,deadline)) data.builds.addFirst(job);
            } catch (RuntimeException e) {
                AwrMod.LOGGER.error("[AWR-WORLDGEN] failed to resume {} at {}",job.id,job.bb.min,e);
            }
            return true;
        }
        return false;
    }

    private boolean step(ServerLevel level, long deadline) {
        var entry=WorldgenIndex.byId(id);
        var template=level.getStructureManager().get(ResourceLocation.parse("awr:"+id)).orElseThrow();
        TemplateData.bind(template,id);
        var validator=StructureValidators.Validator.of(entry);
        StructureWriter.write(level,template,bb,turns,entry.preserveBlocks(),
                p -> validator.clear(level,p,bb,entry),
                entry.blockSwap() ? state -> BlockSwap.map(state,biome) : null,cursor,deadline);
        if (cursor.row<template.getSize().getY()*template.getSize().getZ()) return false;
        validator.postGeneration(level,bb,entry,template);
        int count=cursor.total>0 ? VehicleSlots.place(level,id,bb,turns) : 0;
        AwrMod.LOGGER.info("[AWR-WORLDGEN] completed {} {} blocks={} engines={}",id,bb.min,cursor.total,count);
        return true;
    }
}