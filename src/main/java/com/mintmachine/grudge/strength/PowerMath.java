package com.mintmachine.grudge.strength;

/** The sums behind {@link PlayerPower}. */
final class PowerMath {
    /** What a player with no gear has: 20 health. */
    static final double BARE_DEFENSE = 20.0;
    /** Damage a second of a bare hand: 1 damage, 4 times a second. */
    static final double BARE_DPS = 4.0;
    /** Points per damage a second: a netherite sword (8 at 1.6) is about 18 above a bare hand. */
    static final double POINTS_PER_DPS = 2.0;

    private PowerMath() {
    }

    static double meleeDps(double damage, double speed) {
        return Math.max(0.0, damage) * Math.max(0.0, speed);
    }

    /**
     * A gun's damage a second over a whole magazine and the reload after it.
     *
     * @param shot        damage of one shot, blast included (a shotgun's is the whole shot)
     * @param magazine    shots before a reload
     * @param roundsAMinute fire rate
     * @param boltSeconds  extra seconds between shots, for bolt and pump guns
     * @param reloadSeconds seconds to reload an empty gun
     */
    static double gunDps(double shot, int magazine, int roundsAMinute, double boltSeconds, double reloadSeconds) {
        if (shot <= 0.0 || magazine <= 0) {
            return 0.0;
        }
        double between = Math.max(roundsAMinute <= 0 ? 0.0 : 60.0 / roundsAMinute, Math.max(0.0, boltSeconds));
        double seconds = magazine * between + Math.max(0.0, reloadSeconds);
        return seconds <= 0.0 ? 0.0 : shot * magazine / seconds;
    }

    /** Points for the best weapon, with a bare hand at 0. */
    static double weaponPoints(double dps) {
        return Math.max(0.0, dps - BARE_DPS) * POINTS_PER_DPS;
    }

    /** Points for armor and health, with no gear at 0. */
    static double defensePoints(double armor, double health, double toughness) {
        return Math.max(0.0, armor * 2.0 + health + toughness * 1.5 - BARE_DEFENSE);
    }

    /**
     * How much harder mobs hit a player, or how much more health a boss has.
     *
     * @param strength   0 with no gear
     * @param skill      the factor for kills and deaths, around 1 ({@link Skill})
     * @param perPoint   percent more for each point of strength
     * @param limit      the most this returns
     */
    static double multiplier(double strength, double skill, double perPoint, double limit) {
        return Math.clamp((1.0 + Math.max(0.0, strength) * perPoint / 100.0) * skill, 1.0, Math.max(1.0, limit));
    }

    /** Game ticks without a hit after which the next one starts a new fight. */
    static final long FIGHT_ENDS = 6000L;

    /** Whether a hit starts a new fight with a boss. */
    static boolean newFight(float health, float maxHealth, long ticksSinceLastHit) {
        return health >= maxHealth * 0.999F || ticksSinceLastHit > FIGHT_ENDS || ticksSinceLastHit < 0L;
    }

    /** A mob can only be hurt twice a second by equal hits. */
    static final double HITS_A_SECOND = 2.0;
    /** Seconds of fighting a mage's mana is spread over. */
    static final double SPELL_FIGHT = 30.0;

    /**
     * A spell's damage a second over a fight that starts with full mana.
     *
     * @param strongest its strongest hit
     * @param cast      everything one cast does to one target
     * @param cost      mana for one cast
     * @param mana      the player's most mana
     * @param regen     mana they get back a second
     */
    static double spellDps(double strongest, double cast, double cost, double mana, double regen) {
        double most = Math.max(0.0, strongest) * HITS_A_SECOND;
        if (cost <= 0.0) {
            return most;
        }
        double casts = cost > mana ? 0.0 : (Math.max(0.0, mana) + Math.max(0.0, regen) * SPELL_FIGHT) / cost;
        return Math.min(most, Math.max(0.0, cast) * casts / SPELL_FIGHT);
    }

    /** Ticks a player's skill factor stays before it starts to fade. */
    private static final long SKILL_STAYS = 1200L;

    /** The skill factor after this long without a kill or death: from then on 0.02 a minute back towards 1. */
    static double fadedSkill(double value, long ticks) {
        double fade = Math.max(0L, ticks - SKILL_STAYS) / 1200.0 * 0.02;
        return value > 1.0 ? Math.max(1.0, value - fade) : Math.min(1.0, value + fade);
    }

    /** Health after the maximum changed: full stays full, hurt keeps its share. */
    static float keepShare(float health, float oldMax, float newMax) {
        return oldMax <= 0.0F || health >= oldMax ? newMax : Math.min(newMax, health * newMax / oldMax);
    }
}
