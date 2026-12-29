package com.mintmachine.grudge.strength;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DamageWindowTest {
    @Test
    void steadyDamageIsItsOwnRate() {
        DamageWindow fight = new DamageWindow();
        for (int second = 100; second < 160; second++) {
            fight.add(second, 8.0);
            fight.add(second, 8.0);
        }
        assertEquals(16.0, fight.dps(), 1e-9);
    }

    @Test
    void aSingleHitCountsOverTheWholeTenSeconds() {
        DamageWindow fight = new DamageWindow();
        fight.add(5, 20.0);
        assertEquals(2.0, fight.dps(), 1e-9);
    }

    @Test
    void hitsFurtherApartThanTheWindowDontAddUp() {
        DamageWindow fight = new DamageWindow();
        fight.add(0, 30.0);
        fight.add(9, 30.0);
        assertEquals(6.0, fight.dps(), 1e-9);
        fight.add(10, 10.0);
        assertEquals(6.0, fight.dps(), 1e-9);
        fight.add(40, 50.0);
        assertEquals(6.0, fight.dps(), 1e-9);
        fight.add(41, 20.0);
        assertEquals(7.0, fight.dps(), 1e-9);
    }
}
