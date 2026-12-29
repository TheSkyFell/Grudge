package com.mintmachine.grudge.strength;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PowerMathTest {
    @Test
    void noGearIsZero() {
        assertEquals(0.0, PowerMath.defensePoints(0.0, 20.0, 0.0));
        assertEquals(0.0, PowerMath.weaponPoints(PowerMath.meleeDps(1.0, 4.0)));
        assertEquals(0.0, PowerMath.weaponPoints(0.0));
        assertEquals(58.0, PowerMath.defensePoints(20.0, 20.0, 12.0));
    }

    @Test
    void swordAndGunWithTheSameDamageASecondCountTheSame() {
        double sword = PowerMath.meleeDps(8.0, 1.6);
        assertEquals(12.8, sword, 1e-9);
        // 32 shots of 1 at 600 a minute take 3.2 s; no reload leaves 10 a second
        assertEquals(10.0, PowerMath.gunDps(1.0, 32, 600, 0.0, 0.0), 1e-9);
        assertEquals(5.0, PowerMath.gunDps(1.0, 32, 600, 0.0, 3.2), 1e-9);
        assertEquals(2.0, PowerMath.gunDps(4.0, 5, 600, 1.0, 5.0), 1e-9);
    }

    @Test
    void oddGunDataIsNoWeapon() {
        assertEquals(0.0, PowerMath.gunDps(5.0, 0, 600, 0.0, 2.0));
        assertEquals(0.0, PowerMath.gunDps(0.0, 30, 600, 0.0, 2.0));
        assertEquals(0.0, PowerMath.gunDps(5.0, 30, 0, 0.0, 0.0));
    }

    @Test
    void skillFadesTowardsOneAfterAMinute() {
        assertEquals(1.2, PowerMath.fadedSkill(1.2, 1200L), 1e-9);
        assertEquals(1.18, PowerMath.fadedSkill(1.2, 2400L), 1e-9);
        assertEquals(1.0, PowerMath.fadedSkill(1.2, 100000L), 1e-9);
        assertEquals(0.82, PowerMath.fadedSkill(0.8, 2400L), 1e-9);
        assertEquals(1.0, PowerMath.fadedSkill(0.8, 100000L), 1e-9);
    }

    @Test
    void hitsFollowStrengthUpToTheLimit() {
        assertEquals(1.0, PowerMath.multiplier(0.0, 1.0, 0.6, 1.8));
        assertEquals(1.0, PowerMath.multiplier(0.0, 0.8, 0.6, 1.8));
        assertEquals(1.45, PowerMath.multiplier(75.0, 1.0, 0.6, 1.8), 1e-9);
        assertEquals(1.8, PowerMath.multiplier(200.0, 1.2, 0.6, 1.8));
    }

    @Test
    void aFightStartsAtFullHealthOrAfterFiveMinutes() {
        assertEquals(true, PowerMath.newFight(450.0F, 450.0F, 10L));
        assertEquals(true, PowerMath.newFight(200.0F, 450.0F, Long.MAX_VALUE));
        assertEquals(true, PowerMath.newFight(200.0F, 450.0F, 6001L));
        assertEquals(false, PowerMath.newFight(200.0F, 450.0F, 6000L));
        assertEquals(false, PowerMath.newFight(449.0F, 450.0F, 1L));
    }

    @Test
    void spellsAreHeldBackByManaAndByTheTimeBetweenHits() {
        assertEquals(20.0, PowerMath.spellDps(10.0, 10.0, 50.0, 1000.0, 100.0), 1e-9);
        assertEquals(2.0 / 3.0, PowerMath.spellDps(10.0, 10.0, 50.0, 100.0, 0.0), 1e-9);
        assertEquals(0.0, PowerMath.spellDps(10.0, 10.0, 200.0, 100.0, 50.0), 1e-9);
        assertEquals(20.0, PowerMath.spellDps(10.0, 10.0, 0.0, 0.0, 0.0), 1e-9);
    }
}
