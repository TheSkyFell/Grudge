package com.hollingsworth.arsnouveau.api.spell;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class SpellContext {
    public static SpellContext fromEntity(Spell spell, LivingEntity caster, ItemStack tool) {
        throw new AssertionError();
    }
}
