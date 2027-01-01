package com.mintmachine.grudge.nemesis;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Watches whether players stay by a monster between two blows, or hit and run. */
final class Habits {
    /** Blows further apart than this, in ticks, have nothing to do with each other. */
    private static final int TOO_LONG = 200;
    /** Two swings in a row aren't a chance to run. */
    private static final int TOO_SOON = 15;
    private static final double RAN_OFF = 5.0;

    private static final class Watch {
        final LivingEntity target;
        final int tick;
        double furthest;

        Watch(LivingEntity target, int tick) {
            this.target = target;
            this.tick = tick;
        }
    }

    private static final Map<UUID, Watch> WATCHES = new ConcurrentHashMap<>();

    private Habits() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            int now = event.getServer().getTickCount();
            if (now % 5 != 0 || WATCHES.isEmpty()) {
                return;
            }
            WATCHES.entrySet().removeIf(entry -> {
                Watch watch = entry.getValue();
                ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player == null || !watch.target.isAlive() || now - watch.tick > TOO_LONG) {
                    return true;
                }
                watch.furthest = Math.max(watch.furthest, player.distanceTo(watch.target));
                return false;
            });
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                WATCHES.remove(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> WATCHES.clear());
    }

    static void blow(ServerPlayer player, LivingEntity target) {
        int now = player.server.getTickCount();
        Watch before = WATCHES.get(player.getUUID());
        if (before != null && before.target == target && now - before.tick < TOO_SOON) {
            return;
        }
        if (before != null && before.target == target && now - before.tick <= TOO_LONG) {
            StyleMemory.again(player, before.furthest > RAN_OFF);
        }
        WATCHES.put(player.getUUID(), new Watch(target, now));
    }
}
