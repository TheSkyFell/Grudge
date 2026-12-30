package com.mintmachine.grudge.nemesis;

/**
 * How a player tends to move in a fight. For a moment 10 and 20 ticks ahead it counts how much of a straight line they
 * had covered by then, apart for those who had just turned, had gone the same way for a bit, or for longer. It bets on
 * what happened most often, not on the average: someone who turns every other time is never in the middle.
 */
final class Turns {
    /** From all the way back (-1) to straight on (1), in steps of a quarter. */
    private static final int BINS = 9;
    private static final int[] LASTS = {7, 14};
    private static final int CASES = (LASTS.length + 1) * 2;
    static final int SIZE = CASES * BINS;
    /** What one sighting adds, and how much is remembered of each case. */
    private static final int ONE = 1000;
    private static final int REMEMBERED = 150 * ONE;
    private static final int ENOUGH = 25 * ONE;

    final int[] seen;

    Turns(int[] seen) {
        this.seen = seen.length == SIZE ? seen.clone() : new int[SIZE];
    }

    private static int start(int sinceTurn, boolean far) {
        int lasted = sinceTurn < LASTS[0] ? 0 : sinceTurn < LASTS[1] ? 1 : 2;
        return (lasted * 2 + (far ? 1 : 0)) * BINS;
    }

    /** @param kept see {@link Foresight#kept} */
    void add(int sinceTurn, boolean far, double kept) {
        int start = start(sinceTurn, far);
        seen[start + Math.clamp((int) Math.round((kept + 1.0) * 4.0), 0, BINS - 1)] += ONE;
        int sum = sum(start);
        if (sum > REMEMBERED) {
            for (int i = start; i < start + BINS; i++) {
                seen[i] = (int) ((long) seen[i] * REMEMBERED / sum);
            }
        }
    }

    /**
     * What part of their speed to aim ahead by for something that takes this long: 1 as long as it doesn't know them.
     */
    double bet(int sinceTurn, double ticks) {
        int start = start(sinceTurn, ticks > (Foresight.NEAR + Foresight.FAR) / 2.0);
        if (sum(start) < ENOUGH) {
            return 1.0;
        }
        int best = BINS - 1;
        double most = 0.0;
        for (int bin = BINS - 1; bin >= 0; bin--) {
            double score = seen[start + bin] + 0.5 * (bin > 0 ? seen[start + bin - 1] : 0)
                    + 0.5 * (bin < BINS - 1 ? seen[start + bin + 1] : 0);
            if (score > most) {
                most = score;
                best = bin;
            }
        }
        return best / 4.0 - 1.0;
    }

    /** Whether there's something to know: they don't mostly just run on. */
    boolean turns() {
        for (int lasted = 0; lasted < CASES / 2; lasted++) {
            int since = lasted == 0 ? 0 : LASTS[lasted - 1];
            if (bet(since, Foresight.FAR) < 0.6) {
                return true;
            }
        }
        return false;
    }

    private int sum(int start) {
        int sum = 0;
        for (int i = start; i < start + BINS; i++) {
            sum += seen[i];
        }
        return sum;
    }
}
