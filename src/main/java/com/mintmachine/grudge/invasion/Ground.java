package com.mintmachine.grudge.invasion;

/** Which ground invaders can reach a player from. */
final class Ground {
    static final int TOO_FAR_BELOW = 16;

    private Ground() {
    }

    /** Whether a player at this height can be reached from ground at {@code top}. */
    static boolean reachable(double playerY, int top, int bottomOfWorld) {
        return top > bottomOfWorld && playerY - top <= TOO_FAR_BELOW;
    }
}
