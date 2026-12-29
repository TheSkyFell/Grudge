package com.tacz.guns.api.item;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Stand-in, from TaCZ 1.2.0-hotfix2 (signatures only). */
public interface IGun {
    static IGun getIGunOrNull(ItemStack stack) {
        throw new AssertionError();
    }

    ResourceLocation getGunId(ItemStack stack);
}
