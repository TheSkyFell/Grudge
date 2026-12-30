package com.mintmachine.grudge.nemesis;

/** What a nemesis makes of how its player fights. */
final class StyleMath {
    /** Damage remembered: older damage fades as new comes in, so a change of style shows after a few fights. */
    static final double REMEMBERED = 2000.0;
    /** Less than this and there's nothing to learn from. */
    static final double ENOUGH = 100.0;
    /** A second style counts from this share. */
    static final double SECOND_SHARE = 0.2;

    private StyleMath() {
    }

    /** Adds damage of one style and fades everything so that the sum stays within {@link #REMEMBERED}. */
    static void add(double[] damage, int style, double amount) {
        damage[style] += Math.max(0.0, amount);
        double sum = sum(damage);
        if (sum > REMEMBERED) {
            for (int i = 0; i < damage.length; i++) {
                damage[i] *= REMEMBERED / sum;
            }
        }
    }

    /** The style most damage was done with, or -1 when there's too little to go by. */
    static int main(double[] damage) {
        if (sum(damage) < ENOUGH) {
            return -1;
        }
        int best = 0;
        for (int i = 1; i < damage.length; i++) {
            if (damage[i] > damage[best]) {
                best = i;
            }
        }
        return best;
    }

    /** The next one, if it makes up a fair share, or -1. */
    static int second(double[] damage) {
        int main = main(damage);
        int best = -1;
        for (int i = 0; main >= 0 && i < damage.length; i++) {
            if (i != main && damage[i] >= sum(damage) * SECOND_SHARE && (best < 0 || damage[i] > damage[best])) {
                best = i;
            }
        }
        return best;
    }

    /** The share of damage a nemesis lets through. */
    static double through(boolean main, boolean second, int level, double resistance) {
        double learned = Math.min(0.75, resistance + 0.05 * (level - 1));
        return main ? 1.0 - learned : second ? 1.0 - learned / 2.0 : 1.0;
    }

    /**
     * Health: more for its level and much more for its player's strength, as it stands alone against their best weapon.
     */
    static double health(int level, double strength) {
        return (40.0 + 20.0 * level) * (1.0 + 0.02 * Math.max(0.0, strength));
    }

    private static double sum(double[] damage) {
        double sum = 0.0;
        for (double part : damage) {
            sum += part;
        }
        return sum;
    }
}
