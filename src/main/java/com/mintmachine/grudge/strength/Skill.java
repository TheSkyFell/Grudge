package com.mintmachine.grudge.strength;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * A factor around 1 for how a player is doing: up with kills, down with deaths, back to 1 while they aren't fighting.
 */
final class Skill {
    private static final double KILL = 0.02;
    private static final double DEATH = -0.1;

    private record State(double value, long tick) {
    }

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private Skill() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                add(player, DEATH);
            } else if (event.getEntity() instanceof Enemy
                    && event.getSource().getEntity() instanceof ServerPlayer player
                    && !(player instanceof FakePlayer)) {
                add(player, KILL);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> STATES.clear());
    }

    private static void add(ServerPlayer player, double change) {
        double range = GrudgeConfig.SKILL_RANGE.get();
        STATES.put(player.getUUID(), new State(Math.clamp(of(player) + change, 1.0 - range, 1.0 + range),
                player.server.getTickCount()));
    }

    static double of(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        double range = GrudgeConfig.SKILL_RANGE.get();
        return state == null
                ? 1.0
                : Math.clamp(
                        PowerMath.fadedSkill(state.value(), player.server.getTickCount() - state.tick()),
                        1.0 - range,
                        1.0 + range);
    }
}
