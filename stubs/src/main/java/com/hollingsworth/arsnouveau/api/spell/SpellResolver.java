package com.hollingsworth.arsnouveau.api.spell;

public class SpellResolver {
    public SpellResolver(SpellContext context) {
    }

    public boolean onCast(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.Level level) {
        throw new AssertionError();
    }

    public int getResolveCost() {
        throw new AssertionError();
    }
}
