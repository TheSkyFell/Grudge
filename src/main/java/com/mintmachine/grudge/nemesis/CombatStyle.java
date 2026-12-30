package com.mintmachine.grudge.nemesis;

import java.util.Locale;

import com.mintmachine.grudge.Grudge;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/** The ways to do damage that a nemesis can learn. */
public enum CombatStyle {
    MELEE, RANGED, MAGIC, EXPLOSIVES, PETS;

    private static final TagKey<DamageType> IS_MAGIC = TagKey.create(Registries.DAMAGE_TYPE, Grudge.id("style/magic"));
    private static final TagKey<DamageType> IS_RANGED =
            TagKey.create(Registries.DAMAGE_TYPE, Grudge.id("style/ranged"));

    /** How a hit was made; null when nobody made it (a fall, lava, a machine). */
    static CombatStyle of(DamageSource source) {
        if (source.getEntity() == null) {
            return null;
        }
        if (source.getEntity() instanceof OwnableEntity && !(source.getEntity() instanceof Player)) {
            return PETS;
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            return EXPLOSIVES;
        }
        String name = source.getMsgId().toLowerCase(Locale.ROOT);
        if (source.is(IS_MAGIC) || name.contains("magic") || name.contains("spell")) {
            return MAGIC;
        }
        if (source.is(IS_RANGED) || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.getDirectEntity() instanceof Projectile || source.getDirectEntity() != source.getEntity()) {
            return RANGED;
        }
        return MELEE;
    }

    String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
