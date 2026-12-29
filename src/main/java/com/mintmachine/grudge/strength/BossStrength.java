package com.mintmachine.grudge.strength;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * A boss's health (entity tag {@code c:bosses}) follows the players who fight it, not whoever was near when it spawned.
 * The first hit sets it, from the average strength of the players nearby, and it can grow when more players join. A new
 * fight starts when the boss is back at full health, or when nothing has hurt it for 5 minutes with players near (it
 * then keeps its share of health). Minecraft stops at 1,024 health; Pack Tweaks makes up for what goes past that.
 */
final class BossStrength {
    private static final String LAST_HIT = Grudge.MOD_ID + ":last_hit";
    private static final String LAST_LOOK = Grudge.MOD_ID + ":last_look";
    private static final String PLAYERS = Grudge.MOD_ID + ":fighters";
    /** Ticks between looks for new players during a fight. */
    private static final long LOOK_AGAIN = 40L;

    private BossStrength() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, BossStrength::onHit);
    }

    /** Whether this class sets the entity's health. */
    static boolean handles(Entity entity) {
        return Grudge.isBoss(entity);
    }


    private static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity boss = event.getEntity();
        if (!handles(boss) || !(boss.level() instanceof ServerLevel level)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        CompoundTag data = boss.getPersistentData();
        long now = level.getGameTime();
        boolean newFight = PowerMath.newFight(boss.getHealth(), boss.getMaxHealth(),
                data.contains(LAST_HIT) ? now - data.getLong(LAST_HIT) : Long.MAX_VALUE);
        if (!newFight && now - data.getLong(LAST_LOOK) < LOOK_AGAIN) {
            return;
        }
        // whatever hurts it: some bosses are only hurt by things in their arena
        Fighters fighters = fighters(level, boss);
        if (fighters.players() == 0) {
            return;
        }
        data.putLong(LAST_HIT, now);
        data.putLong(LAST_LOOK, now);
        if (newFight) {
            scale(boss, fighters.multiplier());
            data.putInt(PLAYERS, fighters.players());
        } else if (fighters.players() > data.getInt(PLAYERS)) {
            // someone joined: the boss can grow, so a weak player can't start the fight for a strong one. It never shrinks
            // during a fight, and nobody leaving or dying changes it.
            AttributeInstance max = boss.getAttribute(Attributes.MAX_HEALTH);
            AttributeModifier set = max == null ? null : max.getModifier(MobHealth.MODIFIER);
            if (fighters.multiplier() > 1.0 + (set == null ? 0.0 : set.amount())) {
                scale(boss, fighters.multiplier());
            }
            data.putInt(PLAYERS, fighters.players());
        }
    }

    private record Fighters(int players, double multiplier) {
    }

    private static Fighters fighters(ServerLevel level, LivingEntity boss) {
        Strength.Around around = Strength.around(level, boss.position(), GrudgeConfig.BOSS_RANGE.get());
        return new Fighters(around.players(), around.multiplier(GrudgeConfig.BOSS_HEALTH_PER_STRENGTH.get(),
                GrudgeConfig.BOSS_HEALTH_LIMIT.get()));
    }

    private static void scale(LivingEntity boss, double multiplier) {
        AttributeInstance max = boss.getAttribute(Attributes.MAX_HEALTH);
        if (max == null) {
            return;
        }
        float health = boss.getHealth();
        float oldMax = boss.getMaxHealth();
        max.removeModifier(MobHealth.MODIFIER);
        if (multiplier != 1.0) {
            max.addPermanentModifier(new AttributeModifier(MobHealth.MODIFIER, multiplier - 1.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        boss.setHealth(PowerMath.keepShare(health, oldMax, boss.getMaxHealth()));
    }
}
