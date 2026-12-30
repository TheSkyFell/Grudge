package com.mintmachine.grudge.nemesis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ForesightTest {
    @Test
    void keepsOnOrTurnsBack() {
        assertEquals(1.0, Foresight.kept(0.2, 0.0, 2.0, 0.0, 10), 1e-9);
        assertEquals(0.0, Foresight.kept(0.2, 0.0, 0.0, 2.0, 10), 1e-9);
        assertEquals(-1.0, Foresight.kept(0.2, 0.0, -2.0, 0.0, 10), 1e-9);
        assertEquals(0.0, Foresight.kept(0.0, 0.0, 1.0, 1.0, 10), 1e-9);
    }

    @Test
    void betsOnWhatHappensMost() {
        Turns turns = new Turns(new int[0]);
        assertEquals(1.0, turns.bet(0, 16.0), 1e-9);
        for (int i = 0; i < 60; i++) {
            // turns back a little more often than not, and is never in between
            turns.add(20, true, i % 5 < 3 ? -0.5 : 1.0);
            // but never right after a turn
            turns.add(0, true, 1.0);
        }
        assertEquals(-0.5, turns.bet(20, 16.0), 1e-9);
        assertEquals(1.0, turns.bet(0, 16.0), 1e-9);
        assertTrue(turns.turns());
    }

    @Test
    void forgetsOldWays() {
        Turns turns = new Turns(new int[0]);
        for (int i = 0; i < 400; i++) {
            turns.add(20, true, 0.0);
        }
        for (int i = 0; i < 160; i++) {
            turns.add(20, true, 1.0);
        }
        assertEquals(1.0, new Turns(turns.seen).bet(20, 20.0), 1e-9);
    }

    @Test
    void meetsSomeoneRunningAcross() {
        double ticks = Foresight.flight(14.0, 0.0, 0.0, 0.28, 0.75);
        assertEquals(0.75 * ticks, Math.hypot(14.0, 0.28 * ticks), 0.2);
    }

    @Test
    void holdsPastTheDodge() {
        assertEquals(24, Foresight.holds(24, 0.0));
        assertEquals(24, Foresight.holds(24, 12.0));
        assertEquals(37, Foresight.holds(24, 29.0));
        assertEquals(45, Foresight.holds(24, 44.0));
    }

    @Test
    void newestCountsMost() {
        assertEquals(4.0, Foresight.average(0.0, 0.0, 4.0, 0.1), 1e-9);
        assertEquals(3.0, Foresight.average(4.0, 1.0, 2.0, 0.1), 1e-9);
        assertTrue(Foresight.average(1.0, 1000.0, 0.0, 0.1) < 0.91);
    }

    @Test
    void takesOnlyWhatItMay() {
        List<String> allowed = List.of("a:glyph_harm", "a:glyph_snare", "a:glyph_pull");
        String amplify = "ars_nouveau:glyph_amplify";
        assertEquals(
                "a:glyph_harm " + amplify + " " + amplify + " a:glyph_snare",
                SpellText.version(
                        List.of(
                                "a:glyph_projectile",
                                "a:glyph_break",
                                amplify,
                                "a:glyph_harm",
                                amplify,
                                amplify,
                                amplify,
                                "a:glyph_snare",
                                "a:glyph_aoe",
                                "a:glyph_pull"),
                        List.of(false, false, true, false, true, true, true, false, true, false),
                        allowed));
        assertEquals("", SpellText.version(List.of("a:glyph_touch", "a:glyph_break"), List.of(false, false), allowed));
        assertEquals("a:glyph_harm a:glyph_snare", SpellText.kind("a:glyph_harm " + amplify + " a:glyph_snare"));
    }

    @Test
    void aimsBetterWithEachLevel() {
        for (int level = 1; level < 5; level++) {
            assertTrue(Foresight.misjudges(0.9, level) > Foresight.misjudges(0.9, level + 1));
        }
        assertEquals(0.9, Foresight.misjudges(0.9, 2), 1.0E-9);
        assertEquals(0.4, Foresight.misjudges(0.9, 4), 1.0E-9);
        assertEquals(0.0, Foresight.misjudges(0.0, 2), 1.0E-9);
    }
}
