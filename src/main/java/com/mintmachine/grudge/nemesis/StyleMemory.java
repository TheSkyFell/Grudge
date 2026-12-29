package com.mintmachine.grudge.nemesis;

import com.mintmachine.grudge.Grudge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** How a player has fought lately, kept with the player: damage done by style, and how many hits they took on a shield. */
final class StyleMemory {
    private static final String TAG = Grudge.MOD_ID + ":style";
    private static final double HITS_REMEMBERED = 60.0;

    private StyleMemory() {
    }

    static double[] damage(ServerPlayer player) {
        CompoundTag memory = memory(player);
        double[] damage = new double[CombatStyle.values().length];
        for (CombatStyle style : CombatStyle.values()) {
            damage[style.ordinal()] = memory.getDouble(style.key());
        }
        return damage;
    }

    static void add(ServerPlayer player, CombatStyle style, double amount) {
        double[] damage = damage(player);
        StyleMath.add(damage, style.ordinal(), amount);
        CompoundTag memory = memory(player);
        for (CombatStyle each : CombatStyle.values()) {
            memory.putDouble(each.key(), damage[each.ordinal()]);
        }
        save(player, memory);
    }

    static void hit(ServerPlayer player, boolean blocked) {
        CompoundTag memory = memory(player);
        double shield = memory.getDouble("blocked") + (blocked ? 1.0 : 0.0);
        double hits = memory.getDouble("hits") + 1.0;
        double keep = Math.min(1.0, HITS_REMEMBERED / hits);
        memory.putDouble("blocked", shield * keep);
        memory.putDouble("hits", hits * keep);
        save(player, memory);
    }

    /** Whether they take a good part of the hits on a shield. */
    static boolean hidesBehindShield(ServerPlayer player) {
        CompoundTag memory = memory(player);
        return memory.getDouble("hits") >= 10.0 && memory.getDouble("blocked") / memory.getDouble("hits") > 0.3;
    }

    static void clear(ServerPlayer player) {
        save(player, new CompoundTag());
    }

    private static CompoundTag memory(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(TAG);
    }

    private static void save(ServerPlayer player, CompoundTag memory) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.put(TAG, memory);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }
}
