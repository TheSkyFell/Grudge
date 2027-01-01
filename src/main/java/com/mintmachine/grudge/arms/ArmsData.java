package com.mintmachine.grudge.arms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mintmachine.grudge.Grudge;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * What monsters and nemeses may carry, from {@code data/<ns>/grudge/arms/*.json}, one file for a set:
 * <pre>
 * {"min_strength": 55, "weapons": [
 *    {"item": {"id": "minecraft:iron_sword"}, "weight": 3},
 *    {"parts": [{"id": "silentgear:bow_limbs", "components": {...}}, ...], "bow": true} ]}
 * </pre>
 * {@code parts} go through the crafting recipe that takes them, for weapons that are put together. A set is for players
 * of its strength and up. A file with an empty list switches another mod's file of that name off.
 */
final class ArmsData {
    private record Weapon(List<ItemStack> parts, boolean crafted, double weight, boolean bow) {
    }

    private record Set(ResourceLocation id, double minStrength, List<Weapon> weapons) {
    }

    private static volatile List<Set> sets = List.of();
    /** What the parts make; empty when they make nothing. */
    private static final Map<Weapon, ItemStack> MADE = Collections.synchronizedMap(new IdentityHashMap<>());

    private ArmsData() {
    }

    /**
     * @param roll how far below the best set it may be, see {@link ArmsMath#tier}
     * @return a new stack, or an empty one when no set fits
     */
    static ItemStack pick(ServerLevel level, double strength, boolean bow, RandomSource random, double roll) {
        List<Set> fitting = sets.stream()
                .filter(set -> set.weapons.stream().anyMatch(weapon -> weapon.bow == bow))
                .toList();
        int tier = ArmsMath.tier(fitting.stream().mapToDouble(Set::minStrength).toArray(), strength, roll);
        if (tier < 0) {
            return ItemStack.EMPTY;
        }
        List<Weapon> weapons = fitting.get(tier).weapons.stream().filter(weapon -> weapon.bow == bow).toList();
        Weapon weapon = weapons.get(
                ArmsMath.weighted(weapons.stream().mapToDouble(Weapon::weight).toArray(), random.nextDouble()));
        return make(level, weapon).copy();
    }

    /** 1 for the lowest set and so on, 0 when none fits. */
    static int tier(double strength) {
        return ArmsMath.tier(sets.stream().mapToDouble(Set::minStrength).toArray(), strength, 0.0) + 1;
    }

    private static ItemStack make(ServerLevel level, Weapon weapon) {
        if (!weapon.crafted) {
            return weapon.parts.getFirst();
        }
        return MADE.computeIfAbsent(weapon, w -> {
            CraftingInput input = CraftingInput.of(w.parts.size(), 1, w.parts.stream().map(ItemStack::copy).toList());
            ItemStack made = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                    .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
            if (made.isEmpty()) {
                Grudge.LOG.warn("Arms: these parts make nothing: {}", w.parts);
            }
            return made;
        });
    }

    private static Set read(ResourceLocation id, JsonObject json, RegistryOps<JsonElement> ops) {
        List<Weapon> weapons = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "weapons")) {
            JsonObject weapon = element.getAsJsonObject();
            boolean crafted = weapon.has("parts");
            List<ItemStack> parts = new ArrayList<>();
            try {
                if (crafted) {
                    weapon.getAsJsonArray("parts")
                            .forEach(part ->
                                    parts.add(ItemStack.CODEC.parse(ops, part).getOrThrow()));
                } else {
                    parts.add(ItemStack.CODEC.parse(ops, weapon.get("item")).getOrThrow());
                }
            } catch (RuntimeException e) {
                Grudge.LOG.warn("Arms {}: one left out: {}", id, e.getMessage());
                continue;
            }
            weapons.add(new Weapon(
                    List.copyOf(parts),
                    crafted,
                    Math.max(0.0, GsonHelper.getAsDouble(weapon, "weight", 1.0)),
                    GsonHelper.getAsBoolean(weapon, "bow", false)));
        }
        return new Set(id, GsonHelper.getAsDouble(json, "min_strength", 0.0), List.copyOf(weapons));
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        private final HolderLookup.Provider registries;

        Loader(HolderLookup.Provider registries) {
            super(new Gson(), "grudge/arms");
            this.registries = registries;
        }

        @Override
        protected void apply(
                Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
            RegistryOps<JsonElement> ops = registries.createSerializationContext(JsonOps.INSTANCE);
            List<Set> read = new ArrayList<>();
            files.forEach((id, file) -> {
                try {
                    Set set = read(id, file.getAsJsonObject(), ops);
                    if (!set.weapons.isEmpty()) {
                        read.add(set);
                    }
                } catch (RuntimeException e) {
                    Grudge.LOG.error("Arms {}: {}", id, e.toString());
                }
            });
            read.sort(Comparator.comparingDouble(Set::minStrength).thenComparing(set -> set.id.toString()));
            MADE.clear();
            sets = List.copyOf(read);
            Grudge.LOG.info(
                    "{} set(s) of arms with {} weapons",
                    sets.size(),
                    sets.stream().mapToInt(set -> set.weapons.size()).sum());
        }
    }
}
