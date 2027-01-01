package com.mintmachine.grudge.strength;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Each player's strength: 0 with no gear, about 75 in netherite. Worked out again when it's older than 5 seconds. */
public final class Strength {
    private static final int FRESH = 100;

    private record Known(double strength, long tick) {
    }

    private static final Map<UUID, Known> KNOWN = new ConcurrentHashMap<>();

    private Strength() {
    }

    public static void register() {
        FightMemory.register();
        Skill.register();
        HitsByStrength.register();
        BossStrength.register();
        MobHealth.register();
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                KNOWN.remove(event.getEntity().getUUID()));
    }

    public static double of(ServerPlayer player) {
        Known known = KNOWN.get(player.getUUID());
        long now = player.server.getTickCount();
        return known != null && now - known.tick() >= 0 && now - known.tick() < FRESH
                ? known.strength()
                : refresh(player);
    }

    public static double refresh(ServerPlayer player) {
        double strength = PlayerPower.total(player);
        KNOWN.put(player.getUUID(), new Known(strength, player.server.getTickCount()));
        return strength;
    }

    static double skill(ServerPlayer player) {
        return Skill.of(player);
    }

    /** The players that count around a spot. */
    record Around(int players, double strength, double skill) {
        double multiplier(double perPoint, double limit) {
            return players == 0 ? 1.0 : PowerMath.multiplier(strength, skill, perPoint, limit);
        }
    }

    static Around around(ServerLevel level, Vec3 center, double range) {
        double strength = 0.0;
        double skill = 0.0;
        int players = 0;
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isCreative() && !player.isSpectator()
                    && player.distanceToSqr(center) <= range * range) {
                strength += of(player);
                skill += Skill.of(player);
                players++;
            }
        }
        return players == 0 ? new Around(0, 0.0, 1.0) : new Around(players, strength / players, skill / players);
    }

    /** The average strength of the players near a spot, or -1 with nobody there. */
    public static double near(ServerLevel level, Vec3 center) {
        Around around = around(level, center, GrudgeConfig.MOB_RANGE.get());
        return around.players() == 0 ? -1.0 : around.strength();
    }

    /**
     * Whether a player has the gear for a real fight: armor and a weapon, or fights that have shown as much. Armor
     * alone or a weapon alone isn't enough.
     */
    public static boolean readyToFight(ServerPlayer player) {
        return player.getAttributeValue(Attributes.ARMOR) >= GrudgeConfig.NEMESIS_FAIR_ARMOR.get()
                && PlayerPower.bestDps(player) >= GrudgeConfig.NEMESIS_FAIR_DAMAGE.get();
    }

    /** How much harder monsters hit this player. */
    public static double hits(ServerPlayer player) {
        return PowerMath.multiplier(of(player), Skill.of(player), GrudgeConfig.HIT_PER_STRENGTH.get(),
                GrudgeConfig.HIT_LIMIT.get());
    }
}
