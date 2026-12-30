package com.mintmachine.grudge.nemesis;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mintmachine.grudge.Grudge;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every player's nemesis, and until when (in play time) those who beat theirs are left alone. Saved with the overworld.
 */
final class NemesisData extends SavedData {
    final Map<UUID, Nemesis> nemeses = new HashMap<>();
    final Map<UUID, Long> restUntil = new HashMap<>();

    static NemesisData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(NemesisData::new, NemesisData::load),
                "grudge_nemeses");
    }

    private static NemesisData load(CompoundTag tag, HolderLookup.Provider registries) {
        NemesisData data = new NemesisData();
        for (Tag each : tag.getList("nemeses", Tag.TAG_COMPOUND)) {
            try {
                Nemesis nemesis = Nemesis.load((CompoundTag) each);
                data.nemeses.put(nemesis.player, nemesis);
            } catch (RuntimeException e) {
                Grudge.LOG.error("Left out a nemesis that can't be read: {}", e.toString());
            }
        }
        for (Tag each : tag.getList("resting", Tag.TAG_COMPOUND)) {
            data.restUntil.put(((CompoundTag) each).getUUID("player"), ((CompoundTag) each).getLong("until"));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag all = new ListTag();
        nemeses.values().forEach(nemesis -> all.add(nemesis.save()));
        tag.put("nemeses", all);
        ListTag resting = new ListTag();
        restUntil.forEach((player, until) -> {
            CompoundTag each = new CompoundTag();
            each.putUUID("player", player);
            each.putLong("until", until);
            resting.add(each);
        });
        tag.put("resting", resting);
        return tag;
    }
}
