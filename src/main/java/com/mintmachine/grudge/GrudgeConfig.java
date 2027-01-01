package com.mintmachine.grudge;

import java.util.List;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** {@code grudge-server.toml}. */
public final class GrudgeConfig {
    /** Who sees an invasion's thunderstorm. */
    public enum Storm {
        DRINKER, NEARBY, DIMENSION, OFF
    }

    public static final ModConfigSpec.DoubleValue MOB_HEALTH_PER_STRENGTH;
    public static final ModConfigSpec.DoubleValue MOB_HEALTH_LIMIT;
    public static final ModConfigSpec.IntValue MOB_RANGE;
    public static final ModConfigSpec.DoubleValue HIT_PER_STRENGTH;
    public static final ModConfigSpec.DoubleValue HIT_LIMIT;
    public static final ModConfigSpec.DoubleValue BOSS_HEALTH_PER_STRENGTH;
    public static final ModConfigSpec.DoubleValue BOSS_HEALTH_LIMIT;
    public static final ModConfigSpec.IntValue BOSS_RANGE;
    public static final ModConfigSpec.DoubleValue SKILL_RANGE;
    public static final ModConfigSpec.BooleanValue LEARN_FROM_FIGHTS;
    public static final ModConfigSpec.IntValue REMEMBER_MINUTES;

    public static final ModConfigSpec.ConfigValue<String> NATURAL_INVASION;
    public static final ModConfigSpec.IntValue WAVE_MINUTES;
    public static final ModConfigSpec.EnumValue<Storm> STORM;
    public static final ModConfigSpec.IntValue STORM_RADIUS;
    public static final ModConfigSpec.BooleanValue OPEN_SKY;
    public static final ModConfigSpec.IntValue CLAIM_DISTANCE;
    public static final ModConfigSpec.IntValue GROUND_PERCENT;

    public static final ModConfigSpec.BooleanValue ARMS;
    public static final ModConfigSpec.DoubleValue ARMS_LEAST;
    public static final ModConfigSpec.DoubleValue ARMS_MOST;
    public static final ModConfigSpec.DoubleValue ARMS_ARCHERS;
    public static final ModConfigSpec.DoubleValue ARMS_DAMAGE_SHARE;
    public static final ModConfigSpec.DoubleValue ARMS_DROP;

    public static final ModConfigSpec.BooleanValue NEMESIS;
    public static final ModConfigSpec.IntValue NEMESIS_FIRST_MINUTES;
    public static final ModConfigSpec.IntValue NEMESIS_RETURN_MIN;
    public static final ModConfigSpec.IntValue NEMESIS_RETURN_MAX;
    public static final ModConfigSpec.IntValue NEMESIS_GIVES_UP;
    public static final ModConfigSpec.IntValue NEMESIS_SHUT_OUT_MINUTES;
    public static final ModConfigSpec.IntValue NEMESIS_REST_MINUTES;
    public static final ModConfigSpec.IntValue NEMESIS_MAX_LEVEL;
    public static final ModConfigSpec.DoubleValue NEMESIS_RESIST;
    public static final ModConfigSpec.DoubleValue NEMESIS_HEALTH;
    public static final ModConfigSpec.BooleanValue NEMESIS_CLAIMS_SAFE;
    public static final ModConfigSpec.DoubleValue NEMESIS_FAIR_ARMOR;
    public static final ModConfigSpec.DoubleValue NEMESIS_FAIR_DAMAGE;
    public static final ModConfigSpec.IntValue NEMESIS_MOVES_FROM;
    public static final ModConfigSpec.IntValue NEMESIS_ROLL_SECONDS;
    public static final ModConfigSpec.IntValue NEMESIS_CLIMBS;
    public static final ModConfigSpec.IntValue NEMESIS_LEADS_FROM;
    public static final ModConfigSpec.DoubleValue NEMESIS_AIM_ERROR;
    public static final ModConfigSpec.DoubleValue NEMESIS_STRAY_SHOTS;
    public static final ModConfigSpec.IntValue NEMESIS_PREDICTS_FROM;
    public static final ModConfigSpec.IntValue NEMESIS_SPELLS_FROM;
    public static final ModConfigSpec.IntValue NEMESIS_SPELL_SECONDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> NEMESIS_SPELLS;
    private static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Strength is 0 with no gear, about 75 in netherite with a netherite sword, up to about 130."
                        + " /grudge strength shows it.")
                .push("strength");
        MOB_HEALTH_PER_STRENGTH = b.comment(
                        "Monsters spawn with this many percent more health for each point of strength, on average, of"
                                + " the",
                        "players near them. Bosses (entity tag c:bosses) get theirs when a fight starts instead.")
                .defineInRange("mob_health_percent_per_strength", 0.6, 0.0, 10.0);
        MOB_HEALTH_LIMIT = b.comment("The most a monster's health is multiplied by.")
                .defineInRange("mob_health_limit", 2.0, 1.0, 10.0);
        MOB_RANGE = b.comment("Players this close to a monster when it spawns count, in blocks.")
                .defineInRange("mob_range", 128, 16, 256);
        HIT_PER_STRENGTH = b.comment(
                        "Monsters and bosses hit a player harder by this many percent for each point of that player's"
                                + " strength.")
                .defineInRange("hit_percent_per_strength", 0.3, 0.0, 10.0);
        HIT_LIMIT = b.comment("The most a hit is multiplied by.").defineInRange("hit_limit", 1.5, 1.0, 10.0);
        BOSS_HEALTH_PER_STRENGTH = b.comment(
                        "When a fight starts, a boss has this many percent more health for each point of strength, on",
                        "average, of the players near it.")
                .defineInRange("boss_health_percent_per_strength", 0.6, 0.0, 10.0);
        BOSS_HEALTH_LIMIT = b.comment("The most a boss's health is multiplied by.")
                .defineInRange("boss_health_limit", 2.0, 1.0, 10.0);
        BOSS_RANGE =
                b.comment("Players this close to the boss count, in blocks.").defineInRange("boss_range", 64, 16, 256);
        SKILL_RANGE = b.comment(
                        "How much kills and deaths can move all of this up or down: 0.2 is from 80% to 120%. A kill"
                                + " adds 2%, a death",
                        "takes off 10%, and it fades while a player isn't fighting. 0: off.")
                .defineInRange("skill_range", 0.2, 0.0, 0.9);
        LEARN_FROM_FIGHTS = b.comment(
                        "Also learn how strong a player is from their fights: the most damage they, or what they"
                                + " summon, did to one",
                        "monster in 10 seconds counts when it's more than their weapons show. For relics, bows, wands"
                                + " and the like.")
                .define("learn_from_fights", true);
        REMEMBER_MINUTES = b.comment(
                        "How long that is remembered, in minutes of play: at least this long, at most twice as long.")
                .defineInRange("remember_minutes", 60, 5, 1440);
        b.pop().push("invasions");
        NATURAL_INVASION = b.comment(
                        "An invasion (its id) that killing undead on the surface starts: 25 for a player's first, then"
                                + " every 100.",
                        "Empty: only drinks and commands start invasions.")
                .define("natural_invasion", "");
        WAVE_MINUTES = b.comment("A wave that takes longer than this is lost, in minutes.")
                .defineInRange("wave_minutes", 10, 1, 60);
        STORM = b.comment(
                        "The storm an invasion brings.",
                        "DRINKER: only the player it came for sees it, wherever they go, until it ends. The world's"
                                + " weather stays.",
                        "NEARBY: every player near the invasion sees it. The world's weather stays.",
                        "DIMENSION: a real thunderstorm for the whole dimension.",
                        "OFF: none. Undead invaders then burn in daylight.")
                .defineEnum("storm", Storm.NEARBY);
        STORM_RADIUS = b.comment(
                        "How far a NEARBY storm reaches, in blocks. It thins out over the last third. With DRINKER and"
                                + " NEARBY,",
                        "undead this close to the invasion don't burn in daylight.")
                .defineInRange("storm_radius", 96, 32, 256);
        OPEN_SKY = b.comment("The drinks only work on the surface, where the mobs can reach the player.")
                .define("drink_on_surface_only", true);
        CLAIM_DISTANCE = b.comment(
                        "The drinks don't work this close, in blocks, to a claim the player isn't let into (Open"
                                + " Parties and",
                        "Claims). The mobs appear up to 25 blocks from the player. 0: only inside such a claim. -1:"
                                + " they work anywhere.")
                .defineInRange("claim_distance", 32, -1, 128);
        GROUND_PERCENT = b.comment(
                        "The drinks only work where at least this much of the area around the player is ground: not"
                                + " water, and",
                        "not more than 16 blocks below the player. Otherwise the mobs sink, or can't reach a flying"
                                + " ship. 0: anywhere.")
                .defineInRange("ground_percent", 50, 0, 100);
        b.pop().push("arms");
        ARMS = b.comment(
                        "Zombies, skeletons, piglins and vindicators may spawn with a weapon that fits the strength of"
                                + " the players near",
                        "them. Which ones: data files, grudge/arms. Not those from monster spawners.")
                .define("enabled", true);
        ARMS_LEAST = b.comment("The share of them that gets one near players with no gear.")
                .defineInRange("share_least", 0.05, 0.0, 1.0);
        ARMS_MOST = b.comment("And near players of strength 80 and up.").defineInRange("share_most", 0.3, 0.0, 1.0);
        ARMS_ARCHERS =
                b.comment("How many of the armed zombies get a bow.").defineInRange("zombie_archers", 0.2, 0.0, 1.0);
        ARMS_DAMAGE_SHARE = b.comment(
                        "How much of a weapon's damage a monster or a nemesis gets out of it. Their hits grow with the"
                                + " player's strength",
                        "on top of that.")
                .defineInRange("weapon_damage_share", 0.5, 0.0, 1.0);
        ARMS_DROP = b.comment(
                        "The chance that a monster killed by a player drops the weapon it got, worn. Invaders never"
                                + " do.")
                .defineInRange("drop_chance", 0.02, 0.0, 1.0);
        b.pop().push("nemesis");
        NEMESIS = b.comment(
                        "A monster that kills a player becomes their nemesis: it leaves, comes back for them, and has"
                                + " learned how they",
                        "fight. Each player has at most one.")
                .define("enabled", true);
        NEMESIS_FIRST_MINUTES = b.comment("New players can't get one before this many minutes of play.")
                .defineInRange("first_after_minutes", 60, 0, 100000);
        NEMESIS_RETURN_MIN = b.comment("It comes back after at least this many minutes of the player's play.")
                .defineInRange("return_minutes_min", 30, 1, 100000);
        NEMESIS_RETURN_MAX = b.comment("And at most this many, once the player is somewhere it can reach them.")
                .defineInRange("return_minutes_max", 60, 1, 100000);
        NEMESIS_GIVES_UP = b.comment(
                        "When it can neither get to its player nor shoot at them (they've walled themselves in, say),"
                                + " it leaves after",
                        "this many seconds.")
                .defineInRange("gives_up_seconds", 30, 5, 600);
        NEMESIS_SHUT_OUT_MINUTES = b.comment(
                        "It's back this many minutes of play later, or as soon after that as there is a way to them.")
                .defineInRange("shut_out_minutes", 10, 1, 10000);
        NEMESIS_REST_MINUTES = b.comment("After beating one, minutes of play before a player can get another.")
                .defineInRange("rest_minutes", 60, 0, 100000);
        NEMESIS_MAX_LEVEL = b.comment("It gains a level each time it kills its player, up to this.")
                .defineInRange("max_level", 5, 1, 5);
        NEMESIS_RESIST = b.comment(
                        "How much less damage it takes from the style it has learned, at level 1. Each level adds"
                                + " 0.05.")
                .defineInRange("learned_resistance", 0.2, 0.0, 0.6);
        NEMESIS_HEALTH = b.comment("Its health is multiplied by this.").defineInRange("health", 1.0, 0.1, 10.0);
        NEMESIS_CLAIMS_SAFE = b.comment(
                        "It doesn't come while its player is in a claim, their own included (Open Parties and Claims).")
                .define("claims_are_safe", true);
        NEMESIS_FAIR_ARMOR = b.comment(
                        "It only taunts a player with less armor than this, and leaves again, unless they attack it."
                                + " 18 is most of",
                        "a diamond set. 0: any armor will do.")
                .defineInRange("fair_armor", 18.0, 0.0, 1024.0);
        NEMESIS_FAIR_DAMAGE = b.comment(
                        "The same for the damage a second of their best weapon, or what their fights have shown. A"
                                + " diamond sword does 11.",
                        "0: any weapon will do.")
                .defineInRange("fair_damage", 10.0, 0.0, 1024.0);
        NEMESIS_MOVES_FROM = b.comment(
                        "From this level it dodges blows and shots with a roll, and climbs up walls. Only those with"
                                + " arms and legs. 6: never.")
                .defineInRange("moves_from_level", 5, 1, 6);
        NEMESIS_ROLL_SECONDS = b.comment("Seconds between two of its rolls. It can't roll while it swings.")
                .defineInRange("roll_seconds", 5, 1, 600);
        NEMESIS_CLIMBS = b.comment("How many blocks up it can climb.").defineInRange("climbs", 5, 1, 32);
        NEMESIS_LEADS_FROM = b.comment(
                        "From this level it aims arrows and spells at where its player is going. 6: never.")
                .defineInRange("aims_ahead_from_level", 2, 1, 6);
        NEMESIS_AIM_ERROR = b.comment(
                        "How far it can misjudge its player's speed when it aims ahead, at level II: 0.9 is up to 90%"
                                + " too slow or too fast.",
                        "A third less with each level: 0.6, 0.4 and 0.27 at level V. 0: never wrong.")
                .defineInRange("aim_error", 0.9, 0.0, 3.0);
        NEMESIS_STRAY_SHOTS = b.comment(
                        "The share of its arrows and spells that it aims at where its player is, not where they are"
                                + " going, at every level:",
                        "0.15 is about one in seven. They miss someone who keeps moving. 0: none.")
                .defineInRange("stray_shots", 0.15, 0.0, 1.0);
        NEMESIS_PREDICTS_FROM = b.comment(
                        "From this level it goes by what its player usually does: how often they turn, when they jump"
                                + " aside from a spell,",
                        "how badly hurt they are when they stop to eat. 6: never.")
                .defineInRange("predicts_from_level", 3, 1, 6);
        NEMESIS_SPELLS_FROM = b.comment(
                        "With Ars Nouveau: from this level it casts one spell of its own kind and one it was hit with"
                                + " by its player, and from",
                        "the next level two of those. Only those with arms. 6: never.")
                .defineInRange("spells_from_level", 3, 1, 6);
        NEMESIS_SPELL_SECONDS = b.comment(
                        "Seconds between two of its spells. Hitting it while it casts breaks the spell.")
                .defineInRange("spell_seconds", 8, 1, 600);
        NEMESIS_SPELLS = b.comment(
                        "The effects it may use. It leaves the rest out of a player's spell. It never does anything to"
                                + " blocks.")
                .defineListAllowEmpty(
                        "spells",
                        List.of(
                                "ars_nouveau:glyph_harm",
                                "ars_nouveau:glyph_ignite",
                                "ars_nouveau:glyph_freeze",
                                "ars_nouveau:glyph_cold_snap",
                                "ars_nouveau:glyph_snare",
                                "ars_nouveau:glyph_wind_shear",
                                "ars_nouveau:glyph_launch",
                                "ars_nouveau:glyph_gust",
                                "ars_nouveau:glyph_pull",
                                "ars_nouveau:glyph_wither",
                                "ars_nouveau:glyph_hex",
                                "ars_nouveau:glyph_fangs",
                                "ars_nouveau:glyph_gravity"),
                        () -> "ars_nouveau:glyph_harm",
                        glyph -> glyph instanceof String text && ResourceLocation.tryParse(text) != null);
        SPEC = b.pop().build();
    }

    private GrudgeConfig() {
    }

    static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SPEC, "grudge-server.toml");
    }
}
