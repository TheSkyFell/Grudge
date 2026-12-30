package com.mintmachine.grudge.invasion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mintmachine.grudge.Grudge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;

/**
 * An invasion's waves and rewards, from {@code data/<ns>/grudge/invasions/*.json}. The format is Adaptive Nemesis's,
 * the fields this mod uses: {@code waves} (each with {@code difficulty_multiplier} and {@code enemies}: {@code
 * entity_type}, {@code count}, {@code glowing}, {@code is_boss}) and {@code rewards} ({@code loot_tables}, {@code
 * experience}).
 */
record InvasionData(ResourceLocation id, List<Wave> waves, List<ResourceLocation> lootTables, int experience) {
    record Wave(double multiplier, List<Group> groups) {
        int count() {
            return groups.stream().mapToInt(Group::count).sum();
        }
    }

    record Group(EntityType<?> type, int count, boolean glowing, boolean boss) {
    }

    private static volatile Map<ResourceLocation, InvasionData> all = Map.of();

    static InvasionData get(ResourceLocation id) {
        return all.get(id);
    }

    static Iterable<ResourceLocation> ids() {
        return all.keySet();
    }

    private static InvasionData read(ResourceLocation id, JsonObject json) {
        List<Wave> waves = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "waves")) {
            JsonObject wave = element.getAsJsonObject();
            List<Group> groups = new ArrayList<>();
            for (JsonElement entry : GsonHelper.getAsJsonArray(wave, "enemies")) {
                JsonObject enemy = entry.getAsJsonObject();
                ResourceLocation type = ResourceLocation.parse(GsonHelper.getAsString(enemy, "entity_type"));
                int count = GsonHelper.getAsInt(enemy, "count", 1);
                if (!BuiltInRegistries.ENTITY_TYPE.containsKey(type)) {
                    Grudge.LOG.warn("Invasion {}: no entity {}, left out", id, type);
                } else if (count > 0) {
                    groups.add(new Group(
                            BuiltInRegistries.ENTITY_TYPE.get(type),
                            count,
                            GsonHelper.getAsBoolean(enemy, "glowing", false),
                            GsonHelper.getAsBoolean(enemy, "is_boss", false)));
                }
            }
            if (!groups.isEmpty()) {
                waves.add(new Wave(GsonHelper.getAsDouble(wave, "difficulty_multiplier", 1.0), List.copyOf(groups)));
            }
        }
        if (waves.isEmpty()) {
            throw new IllegalArgumentException("no waves");
        }
        List<ResourceLocation> tables = new ArrayList<>();
        JsonObject rewards = GsonHelper.getAsJsonObject(json, "rewards", new JsonObject());
        if (rewards.has("loot_tables")) {
            rewards.getAsJsonArray("loot_tables").forEach(e -> tables.add(ResourceLocation.parse(e.getAsString())));
        }
        return new InvasionData(
                id, List.copyOf(waves), List.copyOf(tables), GsonHelper.getAsInt(rewards, "experience", 0));
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new Gson(), "grudge/invasions");
        }

        @Override
        protected void apply(
                Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
            Map<ResourceLocation, InvasionData> read = new HashMap<>();
            files.forEach((id, file) -> {
                try {
                    read.put(id, InvasionData.read(id, file.getAsJsonObject()));
                } catch (RuntimeException e) {
                    Grudge.LOG.error("Invasion {}: {}", id, e.toString());
                }
            });
            all = Map.copyOf(read);
            Grudge.LOG.info("{} invasion(s)", read.size());
        }
    }
}
