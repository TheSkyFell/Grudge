package com.mintmachine.grudge.invasion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StormAreasTest {
    @Test
    void thinsOutOverTheLastThird() {
        assertEquals(1.0, StormAreas.strength(0.0, 96.0));
        assertEquals(1.0, StormAreas.strength(64.0, 96.0));
        assertEquals(0.5, StormAreas.strength(80.0, 96.0), 1e-9);
        assertEquals(0.0, StormAreas.strength(96.0, 96.0));
        assertEquals(0.0, StormAreas.strength(5000.0, 96.0));
    }

    @Test
    void fadesWithoutOvershooting() {
        assertEquals(0.05F, StormAreas.fade(0.0F, 1.0, 0.05F));
        assertEquals(1.0F, StormAreas.fade(0.98F, 1.0, 0.05F));
        assertEquals(0.0F, StormAreas.fade(0.03F, 0.0, 0.05F));
        assertEquals(0.5F, StormAreas.fade(0.5F, 0.5, 0.05F));
    }
}
