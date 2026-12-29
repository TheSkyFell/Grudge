package com.mintmachine.grudge.nemesis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StyleMathTest {
    @Test
    void nothingToLearnFromAFewHits() {
        double[] damage = new double[5];
        StyleMath.add(damage, 1, 99.0);
        assertEquals(-1, StyleMath.main(damage));
        StyleMath.add(damage, 1, 1.0);
        assertEquals(1, StyleMath.main(damage));
        assertEquals(-1, StyleMath.second(damage));
    }

    @Test
    void theSecondStyleNeedsAFairShare() {
        assertEquals(-1, StyleMath.second(new double[] {810.0, 190.0, 0.0, 0.0, 0.0}));
        assertEquals(1, StyleMath.second(new double[] {800.0, 200.0, 0.0, 0.0, 0.0}));
        assertEquals(0, StyleMath.main(new double[] {800.0, 200.0, 0.0, 0.0, 0.0}));
    }

    @Test
    void aNewStyleTakesOverAsTheOldOneFades() {
        double[] damage = new double[5];
        for (int i = 0; i < 1000; i++) {
            StyleMath.add(damage, 0, 10.0);
        }
        assertEquals(2000.0, damage[0], 1e-6);
        int hits = 0;
        while (StyleMath.main(damage) == 0) {
            StyleMath.add(damage, 2, 10.0);
            hits++;
        }
        // about 1,400 damage: a boss or some fights with tough monsters
        assertEquals(139, hits);
    }

    @Test
    void resistanceGrowsWithTheLevel() {
        assertEquals(0.8, StyleMath.through(true, false, 1, 0.2), 1e-9);
        assertEquals(0.6, StyleMath.through(true, false, 5, 0.2), 1e-9);
        assertEquals(0.85, StyleMath.through(false, true, 3, 0.2), 1e-9);
        assertEquals(1.0, StyleMath.through(false, false, 5, 0.2), 1e-9);
        assertEquals(0.25, StyleMath.through(true, false, 5, 0.6), 1e-9);
    }

    @Test
    void healthFollowsLevelAndStrength() {
        assertEquals(60.0, StyleMath.health(1, 0.0), 1e-9);
        assertEquals(150.0, StyleMath.health(1, 75.0), 1e-9);
        assertEquals(140.0, StyleMath.health(5, 0.0), 1e-9);
    }
}
