package com.mintmachine.grudge.nemesis;

import com.mintmachine.grudge.Grudge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** How a player has fought lately, kept with the player: damage done by style, and their habits. */
final class StyleMemory {
    private static final String TAG = Grudge.MOD_ID + ":style";
    /** Hits, blows and so on that count; older ones fade. */
    private static final double COUNTS_REMEMBERED = 60.0;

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
        count(player, "hits", "blocked", blocked);
    }

    /** A blow of theirs, and whether they jumped for it. */
    static void blow(ServerPlayer player, boolean jumped) {
        count(player, "blows", "jumped", jumped);
    }

    /** A blow after another one at the same monster, and whether they ran off in between. */
    static void again(ServerPlayer player, boolean ranOff) {
        count(player, "again", "ran", ranOff);
    }

    /** Whether they take a good part of the hits on a shield. */
    static boolean hidesBehindShield(ServerPlayer player) {
        return often(player, "hits", "blocked", 0.3);
    }

    static boolean jumpsAtThem(ServerPlayer player) {
        return often(player, "blows", "jumped", 0.4);
    }

    static boolean hitsAndRuns(ServerPlayer player) {
        return often(player, "again", "ran", 0.3);
    }

    /** How much of a straight line they kept to, 10 and 20 ticks on. */
    static void turned(ServerPlayer player, int sinceTurn, double near, double far) {
        CompoundTag memory = memory(player);
        Turns turns = new Turns(memory.getIntArray("turns"));
        turns.add(sinceTurn, false, near);
        turns.add(sinceTurn, true, far);
        memory.putIntArray("turns", turns.seen);
        save(player, memory);
    }

    static Turns turns(ServerPlayer player) {
        return new Turns(memory(player).getIntArray("turns"));
    }

    /** @param tick after a spell was begun on them, at which they jumped aside; below 0: they didn't */
    static void dodged(ServerPlayer player, int tick) {
        CompoundTag memory = memory(player);
        double count = memory.getDouble("spells");
        memory.putDouble("dodged", Foresight.average(memory.getDouble("dodged"), count, tick < 0 ? 0.0 : 1.0, 0.15));
        memory.putDouble("spells", Math.min(1000.0, count + 1.0));
        if (tick >= 0) {
            double dodges = memory.getDouble("dodges");
            memory.putDouble("dodges_at", Foresight.average(memory.getDouble("dodges_at"), dodges, tick, 0.2));
            memory.putDouble("dodges", Math.min(1000.0, dodges + 1.0));
        }
        save(player, memory);
    }

    /** When they usually jump aside, or 0 when they mostly don't, or it's too early to say. */
    static double dodgesAt(ServerPlayer player) {
        CompoundTag memory = memory(player);
        return memory.getDouble("spells") >= Foresight.ENOUGH_DODGES && memory.getDouble("dodged") > 0.5
                ? memory.getDouble("dodges_at") : 0.0;
    }

    /** They ate or drank in a fight. @param health the share they had left */
    static void ate(ServerPlayer player, double health) {
        CompoundTag memory = memory(player);
        double count = memory.getDouble("meals");
        memory.putDouble("eats_at", Foresight.average(memory.getDouble("eats_at"), count, health, 0.15));
        memory.putDouble("meals", Math.min(1000.0, count + 1.0));
        save(player, memory);
    }

    static double eatsAt(ServerPlayer player) {
        CompoundTag memory = memory(player);
        return memory.getDouble("meals") >= Foresight.ENOUGH_MEALS ? memory.getDouble("eats_at") : 0.0;
    }

    private static void count(ServerPlayer player, String all, String some, boolean one) {
        CompoundTag memory = memory(player);
        double part = memory.getDouble(some) + (one ? 1.0 : 0.0);
        double whole = memory.getDouble(all) + 1.0;
        double keep = Math.min(1.0, COUNTS_REMEMBERED / whole);
        memory.putDouble(some, part * keep);
        memory.putDouble(all, whole * keep);
        save(player, memory);
    }

    private static boolean often(ServerPlayer player, String all, String some, double share) {
        CompoundTag memory = memory(player);
        return memory.getDouble(all) >= 10.0 && memory.getDouble(some) / memory.getDouble(all) > share;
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
