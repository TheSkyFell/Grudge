package com.mintmachine.grudge.strength;

import com.mintmachine.grudge.Grudge;


import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Monsters and bosses hit each player by that player's own strength, whoever else is near. Every hit counts, also
 * bosses' special attacks that have their own numbers.
 */
final class HitsByStrength {
    private HitsByStrength() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(HitsByStrength::onHit);
    }

    private static void onHit(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (!(event.getEntity() instanceof ServerPlayer player) || attacker == null) {
            return;
        }
        boolean boss = Grudge.isBoss(attacker);
        // a creeper's blast is hard enough
        if (!boss && (!(attacker instanceof Enemy) || event.getSource().is(DamageTypeTags.IS_EXPLOSION))) {
            return;
        }
        event.setAmount((float) (event.getAmount() * Strength.hits(player)));
    }
}
