package com.mintmachine.grudge.nemesis;

/**
 * The sums behind a nemesis that sees things coming: where its player will be, and when they usually get out of the
 * way.
 */
final class Foresight {
    /** Samples before it trusts what it has seen. */
    static final double ENOUGH_DODGES = 4.0;
    static final double ENOUGH_MEALS = 3.0;
    /** Times ahead, in ticks, at which it remembers how far its player still goes the same way. */
    static final int NEAR = 10;
    static final int FAR = 20;
    private static final int WAITS_LONGEST = 45;

    private Foresight() {
    }

    /**
     * An average in which the newest counts for at least {@code least}. {@code count} is how many went into it before.
     */
    static double average(double before, double count, double value, double least) {
        return before + (value - before) * Math.max(least, 1.0 / (count + 1.0));
    }

    /**
     * How much of what they'd cover in a straight line they did cover: 1 for someone who keeps on, 0 or less for one
     * who turned back.
     */
    static double kept(double velocityX, double velocityZ, double movedX, double movedZ, int ticks) {
        double speed = velocityX * velocityX + velocityZ * velocityZ;
        return speed <= 0.0 ? 0.0 : Math.clamp((movedX * velocityX + movedZ * velocityZ) / (speed * ticks), -1.0, 1.2);
    }

    /**
     * How far it can be off about its player's speed, as a part of it: this much at level II, a third less with each
     * level.
     */
    static double misjudges(double atLevelTwo, int level) {
        return atLevelTwo * Math.pow(2.0 / 3.0, level - 2);
    }

    /** Ticks until something this fast meets someone moving, in the plane. */
    static double flight(double x, double z, double velocityX, double velocityZ, double speed) {
        double ticks = Math.sqrt(x * x + z * z) / speed;
        for (int i = 0; i < 4; i++) {
            double atX = x + velocityX * ticks;
            double atZ = z + velocityZ * ticks;
            ticks = Math.sqrt(atX * atX + atZ * atZ) / speed;
        }
        return Math.min(ticks, 60.0);
    }

    /** How long it holds a spell: past the moment they usually jump aside, if that's when it would be on its way. */
    static int holds(int usual, double dodgesAt) {
        return dodgesAt < usual - 4 ? usual : Math.min(WAITS_LONGEST, (int) Math.round(dodgesAt) + 8);
    }
}
