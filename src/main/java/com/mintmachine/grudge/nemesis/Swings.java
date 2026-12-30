package com.mintmachine.grudge.nemesis;

import bmc_re.better_mob_combat.api.MobCombatState;

import net.minecraft.world.entity.Mob;
import net.neoforged.fml.ModList;

/** What Better Mob Combat Reimagined knows about a monster's swing, if it's there. */
final class Swings {
    private static final boolean THERE = ModList.get().isLoaded("better_mob_combat_reimagined");

    private Swings() {
    }

    /** From drawing back until the blow has landed. */
    static boolean isSwinging(Mob mob) {
        return THERE && WithMod.isSwinging(mob);
    }

    /** No new swing for this long. */
    static void wait(Mob mob, int ticks) {
        if (THERE) {
            WithMod.wait(mob, ticks);
        }
    }

    private static final class WithMod {
        static boolean isSwinging(Mob mob) {
            return mob instanceof MobCombatState state && state.bmc$getIntendedTargetId() >= 0;
        }

        static void wait(Mob mob, int ticks) {
            if (mob instanceof MobCombatState state) {
                state.bmc$setAttackCooldown(Math.max(ticks, state.bmc$getAttackCooldown()));
            }
        }
    }
}
