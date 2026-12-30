package com.mintmachine.grudge.arms;

/** The sums behind {@link Arms}, free of game classes so they can be tested. */
final class ArmsMath {
    /** From this strength on, the share of armed monsters no longer grows. About tier V gear. */
    static final double FULL_STRENGTH = 80.0;

    private ArmsMath() {
    }

    /** The chance that a monster is armed, for the strength of the players near it. */
    static double chance(double strength, double least, double most) {
        double share = Math.clamp(strength / FULL_STRENGTH, 0.0, 1.0);
        return least + (Math.max(least, most) - least) * share;
    }

    /**
     * Which set of weapons fits.
     *
     * @param from     each set's lowest strength, ascending
     * @param strength of the players near
     * @param roll     0 to 1: mostly the best that fits, sometimes one or two below. 0 is always the best.
     * @return the set's index, or -1 when none fits
     */
    static int tier(double[] from, double strength, double roll) {
        int best = -1;
        for (int i = 0; i < from.length; i++) {
            if (from[i] <= strength) {
                best = i;
            }
        }
        return best < 0 ? -1 : Math.max(0, best - (roll < 0.6 ? 0 : roll < 0.9 ? 1 : 2));
    }

    /** Picks by weight. @param roll 0 to 1 */
    static int weighted(double[] weights, double roll) {
        double sum = 0.0;
        for (double weight : weights) {
            sum += weight;
        }
        double left = roll * sum;
        for (int i = 0; i < weights.length; i++) {
            left -= weights[i];
            if (left < 0.0) {
                return i;
            }
        }
        return weights.length - 1;
    }

    /** What to take off a monster's damage so that its weapon only adds its share. */
    static double held(double weaponDamage, double share) {
        return -Math.max(0.0, weaponDamage) * (1.0 - Math.clamp(share, 0.0, 1.0));
    }
}
