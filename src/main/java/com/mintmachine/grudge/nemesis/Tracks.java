package com.mintmachine.grudge.nemesis;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Where players in a fight have just been, and what that says about them: whether they keep on or turn, and when they
 * eat.
 */
final class Tracks {
    /** Ticks after the last hit that still count as a fight. */
    private static final int FIGHT = 200;
    private static final int KEEPS = 32;
    private static final double MOVES = 0.1;
    /** Faster than this is a teleport or a ship, not feet. */
    private static final double TOO_FAST = 1.5;
    private static final double SUDDEN = 0.22;

    private static final class Track {
        final Vec3[] at = new Vec3[KEEPS];
        int count;
        int until;
        /** For each of those places, how long they had been going the same way. */
        final int[] steady = new int[KEEPS];

        Vec3 ago(int ticks) {
            return ticks < count && ticks < KEEPS ? at[(count - 1 - ticks) % KEEPS] : null;
        }

        /** Blocks a tick over some ticks, that long ago; null when it isn't known, or wasn't on foot. */
        Vec3 velocity(int ago, int over) {
            Vec3 then = ago(ago + over);
            Vec3 now = ago(ago);
            if (then == null || now == null) {
                return null;
            }
            Vec3 velocity = now.subtract(then).scale(1.0 / over);
            return velocity.lengthSqr() > TOO_FAST * TOO_FAST ? null : velocity;
        }
    }

    private static final Map<UUID, Track> TRACKS = new ConcurrentHashMap<>();

    private Tracks() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            int now = event.getServer().getTickCount();
            TRACKS.entrySet().removeIf(entry -> {
                ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
                Track track = entry.getValue();
                if (player == null || !player.isAlive() || now > track.until) {
                    return true;
                }
                follow(player, track);
                return false;
            });
        });
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Start event) -> {
            if (event.getEntity() instanceof ServerPlayer player && TRACKS.containsKey(player.getUUID())
                    && isMeal(event.getItem().getUseAnimation())) {
                StyleMemory.ate(player, player.getHealth() / player.getMaxHealth());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                TRACKS.remove(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> TRACKS.clear());
    }

    /** They hit a monster, or one hit them. */
    static void fighting(ServerPlayer player) {
        TRACKS.computeIfAbsent(player.getUUID(), id -> new Track()).until = player.server.getTickCount() + FIGHT;
    }

    private static void follow(ServerPlayer player, Track track) {
        track.at[track.count % KEEPS] = player.position();
        track.count++;
        Vec3 goes = track.velocity(0, 2);
        Vec3 went = track.velocity(2, 2);
        boolean same = goes != null && went != null && goes.horizontalDistance() > MOVES
                && goes.x * went.x + goes.z * went.z > 0.5 * goes.horizontalDistance() * went.horizontalDistance();
        track.steady[(track.count - 1) % KEEPS] =
                same && track.count > 1 ? track.steady[(track.count - 2) % KEEPS] + 1 : 0;
        if (track.count % 5 != 0) {
            return;
        }
        Vec3 before = track.velocity(Foresight.FAR, 2);
        Vec3 start = track.ago(Foresight.FAR);
        if (before == null || before.horizontalDistance() < MOVES || track.velocity(0, Foresight.FAR) == null) {
            return;
        }
        Vec3 near = track.ago(Foresight.FAR - Foresight.NEAR).subtract(start);
        Vec3 far = track.ago(0).subtract(start);
        StyleMemory.turned(
                player,
                track.steady[(track.count - 1 - Foresight.FAR) % KEEPS],
                Foresight.kept(before.x, before.z, near.x, near.z, Foresight.NEAR),
                Foresight.kept(before.x, before.z, far.x, far.z, Foresight.FAR));
    }

    /** How a player on foot moves now, in blocks a tick; zero when it can't tell. */
    static Vec3 velocity(ServerPlayer player) {
        Track track = TRACKS.get(player.getUUID());
        Vec3 velocity = track == null ? null : track.velocity(0, 2);
        return velocity == null || velocity.horizontalDistance() < 0.03
                ? Vec3.ZERO
                : new Vec3(velocity.x, 0.0, velocity.z);
    }

    /** Ticks since they last turned or stood still. */
    static int sinceTurn(ServerPlayer player) {
        Track track = TRACKS.get(player.getUUID());
        return track == null || track.count == 0 ? 0 : track.steady[(track.count - 1) % KEEPS];
    }

    /** Whether they have just changed their mind about where to go: a dodge, a turn, a jump aside. */
    static boolean jinks(ServerPlayer player) {
        Track track = TRACKS.get(player.getUUID());
        Vec3 now = track == null ? null : track.velocity(0, 2);
        Vec3 before = track == null ? null : track.velocity(3, 2);
        return now != null && before != null && now.subtract(before).horizontalDistance() > SUDDEN;
    }

    static boolean isMeal(UseAnim use) {
        return use == UseAnim.EAT || use == UseAnim.DRINK;
    }
}
