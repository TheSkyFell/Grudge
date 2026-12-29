package com.tacz.guns.api;

import java.util.Optional;

import com.tacz.guns.resource.index.CommonGunIndex;

import net.minecraft.resources.ResourceLocation;

/** Stand-in, from TaCZ 1.2.0-hotfix2 (signatures only). */
public class TimelessAPI {
    public static Optional<CommonGunIndex> getCommonGunIndex(ResourceLocation id) {
        throw new AssertionError();
    }
}
