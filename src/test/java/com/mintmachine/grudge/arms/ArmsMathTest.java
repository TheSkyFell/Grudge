package com.mintmachine.grudge.arms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ArmsMathTest {
    private static final double[] SETS = {0.0, 35.0, 55.0, 70.0, 80.0};

    @Test
    void moreMonstersAreArmedNearStrongerPlayers() {
        assertEquals(0.1, ArmsMath.chance(0.0, 0.1, 0.3), 1e-9);
        assertEquals(0.2, ArmsMath.chance(40.0, 0.1, 0.3), 1e-9);
        assertEquals(0.3, ArmsMath.chance(133.0, 0.1, 0.3), 1e-9);
        assertEquals(0.3, ArmsMath.chance(0.0, 0.3, 0.1), 1e-9);
    }

    @Test
    void weaponsNeverBeatThePlayersTier() {
        assertEquals(0, ArmsMath.tier(SETS, 0.0, 0.99));
        assertEquals(1, ArmsMath.tier(SETS, 41.0, 0.0));
        assertEquals(2, ArmsMath.tier(SETS, 63.0, 0.59));
        assertEquals(1, ArmsMath.tier(SETS, 63.0, 0.6));
        assertEquals(0, ArmsMath.tier(SETS, 63.0, 0.95));
        assertEquals(4, ArmsMath.tier(SETS, 133.0, 0.0));
        assertEquals(-1, ArmsMath.tier(new double[] {10.0}, 5.0, 0.0));
        assertEquals(-1, ArmsMath.tier(new double[0], 5.0, 0.0));
    }

    @Test
    void weights() {
        double[] weights = {3.0, 1.0};
        assertEquals(0, ArmsMath.weighted(weights, 0.0));
        assertEquals(0, ArmsMath.weighted(weights, 0.74));
        assertEquals(1, ArmsMath.weighted(weights, 0.76));
        assertEquals(1, ArmsMath.weighted(weights, 1.0));
    }

    @Test
    void aWeaponAddsItsShare() {
        assertEquals(-4.0, ArmsMath.held(8.0, 0.5), 1e-9);
        assertEquals(0.0, ArmsMath.held(8.0, 1.0), 1e-9);
        assertEquals(0.0, ArmsMath.held(-1.0, 0.5), 1e-9);
    }
}
