package com.mintmachine.grudge.nemesis;

import java.util.Locale;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;

/** The marks a fight can leave on a nemesis, by what hurt it most. */
public enum Scar {
    CUT, PIERCED, HEXED, BLASTED, MAULED, BURNED;

    /** What kind of wound this hit is; null when it leaves no mark. */
    static Scar of(DamageSource source, CombatStyle style) {
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return BURNED;
        }
        return style == null ? null : switch (style) {
            case MELEE -> CUT;
            case RANGED -> PIERCED;
            case MAGIC -> HEXED;
            case EXPLOSIVES -> BLASTED;
            case PETS -> MAULED;
        };
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public int bit() {
        return 1 << ordinal();
    }
}
