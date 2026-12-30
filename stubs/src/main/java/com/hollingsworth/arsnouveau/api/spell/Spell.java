package com.hollingsworth.arsnouveau.api.spell;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;

public class Spell {
    public Spell(List<AbstractSpellPart> recipe) {
        throw new AssertionError();
    }

    public Spell withColor(com.hollingsworth.arsnouveau.client.particle.ParticleColor color) {
        throw new AssertionError();
    }

    public List<AbstractSpellPart> unsafeList() {
        throw new AssertionError();
    }

    public List<AbstractAugment> getAugments(int index, LivingEntity caster) {
        throw new AssertionError();
    }

    public boolean isValid() {
        throw new AssertionError();
    }
}
