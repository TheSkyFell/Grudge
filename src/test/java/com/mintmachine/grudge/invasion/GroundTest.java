package com.mintmachine.grudge.invasion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GroundTest {
    @Test
    void groundFarBelowOrMissingDoesntCount() {
        assertEquals(true, Ground.reachable(64.0, 64, -64));
        assertEquals(true, Ground.reachable(80.0, 64, -64));
        assertEquals(false, Ground.reachable(80.5, 64, -64));
        assertEquals(true, Ground.reachable(64.0, 120, -64));
        assertEquals(false, Ground.reachable(-60.0, -64, -64));
    }
}
