package com.dsh.awr.worldgen;

import com.dsh.awr.AwrMod;
import com.dsh.awr.entity.SiegeEngine;
import com.google.gson.JsonParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class VehicleSlots {
    private record Slot(SiegeEngine.Type type, int tier, double x, double y, double z, float yaw, float turret) {}
    private record Layout(int width, int depth, String faction, List<Slot> slots) {}
    private static final Map<String,Layout> layouts = load();

    private static Map<String,Layout> load() {
        Map<String,Layout> result = new HashMap<>();
        try (var in = new InputStreamReader(Objects.requireNonNull(VehicleSlots.class.getResourceAsStream(
                "/data/awr/worldgen/vehicle_slots.json")), StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                var obj = entry.getValue().getAsJsonObject();
                var size = obj.getAsJsonArray("size");
                var slots = new ArrayList<Slot>();
                for (var element : obj.getAsJsonArray("slots")) {
                    var a = element.getAsJsonArray();
                    slots.add(new Slot(Objects.requireNonNull(SiegeEngine.Type.parse(a.get(0).getAsString()),entry.getKey()),
                            1+a.get(1).getAsInt(), a.get(2).getAsDouble(), a.get(3).getAsDouble(),
                            a.get(4).getAsDouble(), a.get(5).getAsFloat(), a.get(6).getAsFloat()));
                }
                result.put(entry.getKey(), new Layout(size.get(0).getAsInt(), size.get(2).getAsInt(),
                        obj.get("faction").getAsString(), List.copyOf(slots)));
            }
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
        return Map.copyOf(result);
    }

    // Old saves only record the structure bounds. Skip ambiguous or substantially edited sites.
    public static int restore(net.minecraft.commands.CommandSourceStack source) {
        var level = source.getLevel();
        var pos = net.minecraft.core.BlockPos.containing(source.getPosition());
        var data = WorldgenData.get(level);
        for (var entry : data.entriesNear(pos.getX(),pos.getZ(),1,true)) {
            var bb = entry.bb();
            String id = entry.name();
            if (!layouts.containsKey(id) || pos.getX()<bb.min.getX() || pos.getX()>bb.max.getX()
                    || pos.getZ()<bb.min.getZ() || pos.getZ()>bb.max.getZ()
                    || pos.getY()<bb.min.getY()-1 || pos.getY()>bb.max.getY()+4
                    || data.builds.stream().anyMatch(b -> b.bb().min.equals(bb.min))
                    || data.armedLayouts.contains(id+"@"+bb.min.asLong())
                    || !WorldgenHandler.loaded(level,bb)) continue;
            var area = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(bb.min,bb.max).inflate(1);
            if (!level.getEntitiesOfClass(SiegeEngine.class,area).isEmpty()) continue;
            var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse("awr:"+id));
            if (template.isEmpty()) continue;
            int turns = match(level,bb,TemplateData.of(template.get()));
            if (turns<0) continue;
            int n = place(level,id,bb,turns);
            source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(id+" 已补位工程器 "+n+" 台"),true);
            return n;
        }
        source.sendFailure(net.minecraft.network.chat.Component.literal("请站在已加载、尚未补位的旧野外建筑内。已有载具或朝向不明确时会跳过。"));
        return 0;
    }

    private static int match(ServerLevel level, StructureBB bb, TemplateData t) {
        int[] hits = new int[4];
        int samples = 0;
        int volume = t.sx*t.sy*t.sz;
        var random = new Random(1247);
        int step = Math.max(1,volume/4096);
        for (int i=0; i<volume && samples<512; i+=step) {
            int j=i+random.nextInt(Math.min(step,volume-i));
            int x=j%t.sx, z=j/t.sx%t.sz, y=j/t.sx/t.sz;
            var b=t.at(x,y,z);
            if (b==null || b.state().isAir() || !b.state().getFluidState().isEmpty()) continue;
            samples++;
            for (int r=0;r<4;r++) {
                if (bb.getXSize()!=((r&1)==0?t.sx:t.sz) || bb.getZSize()!=((r&1)==0?t.sz:t.sx)) continue;
                var p=Rot.rotateInArea(new net.minecraft.core.BlockPos(x,y,z),t.sx,t.sz,r).offset(bb.min);
                if (level.getBlockState(p).is(b.state().getBlock())) hits[r]++;
            }
        }
        int best=0;
        for(int r=1;r<4;r++) if(hits[r]>hits[best]) best=r;
        if(samples<32 || hits[best]<samples*0.75) return -1;
        for(int r=0;r<4;r++) if(r!=best && hits[best]-hits[r]<Math.max(4,samples*0.04)) return -1;
        return best;
    }

    static int place(ServerLevel level, String id, StructureBB bb, int turns) {
        Layout layout = layouts.get(id);
        if (layout == null) return 0;
        WorldgenData data = WorldgenData.get(level);
        String key = id+"@"+bb.min.asLong();
        if (!data.armedLayouts.add(key)) return 0;
        data.setDirty();
        int count = 0;
        for (Slot s : layout.slots) {
            double x = s.x, z = s.z;
            // Continuous entity coordinates rotate around block edges, not block centers.
            for (int i=0; i<(turns&3); i++) {
                double nextX = ((i&1)==0 ? layout.depth : layout.width) - z;
                z = x;
                x = nextX;
            }
            var engine = AwrMod.SIEGE_ENGINE.get().create(level);
            if (engine == null) continue;
            engine.setEngineType(s.type);
            engine.setFaction(layout.faction);
            engine.setTier(s.tier);
            float yaw = Mth.wrapDegrees(180f - s.yaw + 90f*turns);
            engine.moveTo(bb.min.getX()+x, bb.min.getY()+s.y, bb.min.getZ()+z, yaw, 0f);
            engine.setYBodyRot(yaw);
            engine.setTemplateAim(Mth.wrapDegrees(180f - s.turret + 90f*turns));
            engine.setPersistenceRequired();
            engine.addTag("awr_world_engine");
            if (level.addFreshEntity(engine)) count++;
        }
        if (count != layout.slots.size()) AwrMod.LOGGER.warn("Placed {}/{} engines at {}",count,layout.slots.size(),key);
        return count;
    }
}