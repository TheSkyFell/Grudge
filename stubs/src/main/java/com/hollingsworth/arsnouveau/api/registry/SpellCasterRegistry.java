package com.hollingsworth.arsnouveau.api.registry;

import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import net.minecraft.world.item.ItemStack;

public class SpellCasterRegistry {
    public static AbstractCaster<?> from(ItemStack stack) {
        throw new AssertionError();
    }
}
