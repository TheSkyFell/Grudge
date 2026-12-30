package com.mintmachine.grudge.nemesis;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/** One player's nemesis: who it is, how often it has won and what it knew about its player when it last saw them. */
final class Nemesis {
    private static final String[] NAMES = {
        "Morg", "Vask", "Grith", "Ozzak", "Nerul", "Thessik", "Brakka", "Skarn", "Ulmog", "Yrsa", "Dreth", "Kolvar",
        "Rotgar", "Ishka", "Hesk", "Varn", "Odrun", "Zhul", "Maggath", "Terrek", "Sulva", "Bruun", "Kethra", "Gorlin",
        "Wrex", "Ashkal", "Dorrik", "Fenn", "Ragna", "Ivok"
    };

    static final int MOST_SPELLS = 2;

    enum Ending {
        WON, PLAYER_FLED, COULD_NOT_REACH, TAUNTED, OTHER
    }

    final UUID player;
    final ResourceLocation type;
    /** The monster as it was when it made its first kill: gear, variant and all. */
    final CompoundTag body;
    final String name;
    int level;
    CombatStyle main;
    CombatStyle second;
    boolean shield;
    boolean jumps;
    boolean runs;
    Turns turns = new Turns(new int[0]);
    /**
     * Ticks after it starts on a spell at which its player usually jumps aside, and the share of health at which they
     * eat. 0: it can't tell.
     */
    double dodgesAt;

    double eatsAt;
    /** Spells it has taken from its player, the best first. See {@link Spells}. */
    final List<String> spells = new ArrayList<>();
    /** How often it has killed its player, and how often they got away from it. */
    int kills = 1;
    int escapes;
    /** How its last visit ended. */
    Ending ending = Ending.WON;
    /** One bit for each {@link Scar}, and the newest, which it hasn't spoken of yet. */
    int scars;
    Scar freshScar;
    final List<String> said = new ArrayList<>();
    /** When it may come back, in ticks of its player's play time. */
    long returns;

    Nemesis(UUID player, ResourceLocation type, CompoundTag body, String name, int level) {
        this.player = player;
        this.type = type;
        this.body = body;
        this.name = name;
        this.level = level;
    }

    static String pickName(RandomSource random) {
        return NAMES[random.nextInt(NAMES.length)];
    }

    /** Takes in how its player fights now. */
    void learn(ServerPlayer player) {
        double[] damage = StyleMemory.damage(player);
        int first = StyleMath.main(damage);
        int next = StyleMath.second(damage);
        main = first < 0 ? null : CombatStyle.values()[first];
        second = next < 0 ? null : CombatStyle.values()[next];
        shield = StyleMemory.hidesBehindShield(player);
        jumps = StyleMemory.jumpsAtThem(player);
        runs = StyleMemory.hitsAndRuns(player);
        turns = StyleMemory.turns(player);
        dodgesAt = StyleMemory.dodgesAt(player);
        eatsAt = StyleMemory.eatsAt(player);
    }

    boolean knows(CombatStyle style) {
        return style != null && (style == main || knowsSecond() && style == second);
    }

    /** It only takes in a second style, and tricks against shields, once it has won more often. */
    private boolean knowsSecond() {
        return level >= 3;
    }

    /** Tricks against habits come with the second level. */
    boolean breaksShields() {
        return shield && level >= 2;
    }

    boolean bracesForJumps() {
        return jumps && level >= 2;
    }

    boolean chasesRunners() {
        return runs && level >= 2;
    }

    /** Seeing what comes takes some experience. */
    boolean predicts() {
        return level >= GrudgeConfig.NEMESIS_PREDICTS_FROM.get();
    }

    boolean knowsTurns() {
        return predicts() && turns.turns();
    }

    /**
     * What part of its player's speed it aims ahead by, for a shot that takes this long.
     *
     * @param luck from -1 to 1: how far it's off this time, too short or too far
     */
    double leads(double ticks, int sinceTurn, double luck) {
        if (level < GrudgeConfig.NEMESIS_LEADS_FROM.get()) {
            return 0.0;
        }
        double off = Foresight.misjudges(GrudgeConfig.NEMESIS_AIM_ERROR.get(), level) * luck;
        return (predicts() ? turns.bet(sinceTurn, ticks) : 1.0) + off;
    }

    /** Takes over the spells it was hit with, most often first; what it had before comes after them. */
    void take(List<String> newest) {
        List<String> all = new ArrayList<>(newest);
        all.addAll(spells);
        spells.clear();
        List<String> kinds = new ArrayList<>();
        for (String spell : all) {
            if (spells.size() < MOST_SPELLS && !kinds.contains(SpellText.kind(spell))) {
                kinds.add(SpellText.kind(spell));
                spells.add(spell);
            }
        }
    }

    void mark(Scar scar) {
        if (scar != null && (scars & scar.bit()) == 0) {
            scars |= scar.bit();
            freshScar = scar;
        }
    }

    double through(CombatStyle style) {
        return StyleMath.through(
                style != null && style == main,
                knowsSecond() && style != null && style == second,
                level,
                GrudgeConfig.NEMESIS_RESIST.get());
    }

    MutableComponent fullName() {
        return Component.translatable(
                        main == null ? "grudge.nemesis.title.none" : "grudge.nemesis.title." + main.key(), name)
                .withStyle(ChatFormatting.RED);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("player", player);
        tag.putString("type", type.toString());
        tag.put("body", body);
        tag.putString("name", name);
        tag.putInt("level", level);
        tag.putString("main", main == null ? "" : main.name());
        tag.putString("second", second == null ? "" : second.name());
        tag.putBoolean("shield", shield);
        tag.putBoolean("jumps", jumps);
        tag.putBoolean("runs", runs);
        tag.putIntArray("turns", turns.seen);
        tag.putDouble("dodges_at", dodgesAt);
        tag.putDouble("eats_at", eatsAt);
        ListTag taken = new ListTag();
        spells.forEach(spell -> taken.add(StringTag.valueOf(spell)));
        tag.put("spells", taken);
        tag.putInt("kills", kills);
        tag.putInt("escapes", escapes);
        tag.putString("ending", ending.name());
        tag.putInt("scars", scars);
        tag.putInt("fresh_scar", freshScar == null ? -1 : freshScar.ordinal());
        ListTag lines = new ListTag();
        said.forEach(line -> lines.add(StringTag.valueOf(line)));
        tag.put("said", lines);
        tag.putLong("returns", returns);
        return tag;
    }

    static Nemesis load(CompoundTag tag) {
        Nemesis nemesis = new Nemesis(tag.getUUID("player"), ResourceLocation.parse(tag.getString("type")),
                tag.getCompound("body"), tag.getString("name"), Math.clamp(tag.getInt("level"), 1, 5));
        nemesis.main = style(tag.getString("main"));
        nemesis.second = style(tag.getString("second"));
        nemesis.shield = tag.getBoolean("shield");
        nemesis.jumps = tag.getBoolean("jumps");
        nemesis.runs = tag.getBoolean("runs");
        nemesis.turns = new Turns(tag.getIntArray("turns"));
        nemesis.dodgesAt = tag.getDouble("dodges_at");
        nemesis.eatsAt = tag.getDouble("eats_at");
        tag.getList("spells", Tag.TAG_STRING).forEach(spell -> nemesis.spells.add(spell.getAsString()));
        nemesis.kills = Math.max(1, tag.getInt("kills"));
        nemesis.escapes = tag.getInt("escapes");
        for (Ending ending : Ending.values()) {
            if (ending.name().equals(tag.getString("ending"))) {
                nemesis.ending = ending;
            }
        }
        nemesis.scars = tag.getInt("scars");
        int fresh = tag.contains("fresh_scar") ? tag.getInt("fresh_scar") : -1;
        nemesis.freshScar = fresh >= 0 && fresh < Scar.values().length ? Scar.values()[fresh] : null;
        tag.getList("said", Tag.TAG_STRING).forEach(line -> nemesis.said.add(line.getAsString()));
        nemesis.returns = tag.getLong("returns");
        return nemesis;
    }

    private static CombatStyle style(String name) {
        for (CombatStyle style : CombatStyle.values()) {
            if (style.name().equals(name)) {
                return style;
            }
        }
        return null;
    }
}
