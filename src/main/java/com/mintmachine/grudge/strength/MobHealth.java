package com.mintmachine.grudge.strength;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;
import com.mintmachine.grudge.nemesis.NemesisSystem;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Ordinary monsters spawn with more health near stronger players. Set once; bosses are left to {@link BossStrength}.
 */
public final class MobHealth {
    public static final ResourceLocation MODIFIER = Grudge.id("player_strength");

    private MobHealth() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, MobHealth::onJoin);
    }

    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof Mob mob) || !(mob instanceof Enemy) || Grudge.isBoss(mob)
                || NemesisSystem.isNemesis(mob)) {
            return;
        }
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health == null || health.hasModifier(MODIFIER)) {
            return;
        }
        double multiplier = Strength.around(level, mob.position(), GrudgeConfig.MOB_RANGE.get())
                .multiplier(GrudgeConfig.MOB_HEALTH_PER_STRENGTH.get(), GrudgeConfig.MOB_HEALTH_LIMIT.get());
        if (multiplier <= 1.0) {
            return;
        }
        // a little up and down, so they aren't all the same
        double varied = 1.0 + (multiplier - 1.0) * (0.8 + 0.4 * mob.getRandom().nextDouble());
        boolean full = mob.getHealth() >= mob.getMaxHealth();
        health.addPermanentModifier(new AttributeModifier(MODIFIER, varied - 1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        if (full) {
            mob.setHealth(mob.getMaxHealth());
        }
    }
}
