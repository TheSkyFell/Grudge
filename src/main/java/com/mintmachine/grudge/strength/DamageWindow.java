package com.mintmachine.grudge.strength;

import java.util.Arrays;

/** The most damage done to one enemy within any 10 seconds, counted in whole seconds. Hits can come from several threads. */
final class DamageWindow {
    static final int SECONDS = 10;
    private final double[] damage = new double[SECONDS];
    private long newest = Long.MIN_VALUE;
    private double best;

    synchronized void add(long second, double amount) {
        if (newest == Long.MIN_VALUE || second - newest >= SECONDS || second < newest) {
            Arrays.fill(damage, 0.0);
        } else {
            for (long empty = newest + 1; empty <= second; empty++) {
                damage[(int) Math.floorMod(empty, (long) SECONDS)] = 0.0;
            }
        }
        newest = second;
        damage[(int) Math.floorMod(second, (long) SECONDS)] += Math.max(0.0, amount);
        double sum = 0.0;
        for (double part : damage) {
            sum += part;
        }
        best = Math.max(best, sum);
    }

    synchronized long newest() {
        return newest;
    }

    /** Damage a second over the best 10 seconds. A fight that was over sooner counts as if it had taken that long. */
    synchronized double dps() {
        return best / SECONDS;
    }
}
