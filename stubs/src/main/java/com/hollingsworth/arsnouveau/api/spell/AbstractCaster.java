package com.hollingsworth.arsnouveau.api.spell;

public abstract class AbstractCaster<T extends AbstractCaster<T>> {
    public Spell getSpell(int slot) {
        throw new AssertionError();
    }

    public int getMaxSlots() {
        throw new AssertionError();
    }
}
