package com.mintmachine.grudge.invasion;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mintmachine.grudge.GrudgeConfig;


import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * An illusory thunderstorm for the players near an invasion (or, by setting, only for the player it came for).
 * Minecraft has one weather for a whole dimension, but each client draws the rain and thunder it was last told, so a
 * player can be told their own. The world's weather doesn't change: no wet crops, no fires put out, no lightning
 * strikes. The lightning is drawn by the clients and hits nothing. Undead in the storm don't burn in daylight ({@link
 * StormAreas#shade}).
 */
final class InvasionStorm {
    private static final int INTERVAL = 5;
    /** About 5 seconds from clear to full. */
    private static final float STEP = 0.05F;

    private record Shown(ResourceKey<Level> level, float strength) {
    }

    private static final Map<UUID, Shown> SHOWN = new ConcurrentHashMap<>();

    private InvasionStorm() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(InvasionStorm::onTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                SHOWN.remove(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            SHOWN.clear();
            StormAreas.areas = List.of();
        });
    }

    private static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % INTERVAL != 0) {
            return;
        }
        List<StormAreas.Area> areas = areas(server);
        StormAreas.areas = areas;
        if (areas.isEmpty() && SHOWN.isEmpty()) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            show(player);
        }
        for (StormAreas.Area area : areas) {
            // on average one bolt every 6 seconds
            ServerLevel level = server.getLevel(area.level());
            if (level != null && level.random.nextInt(24) == 0) {
                lightning(server, level, area);
            }
        }
    }

    private static List<StormAreas.Area> areas(MinecraftServer server) {
        GrudgeConfig.Storm storm = GrudgeConfig.STORM.get();
        if (storm != GrudgeConfig.Storm.DRINKER && storm != GrudgeConfig.Storm.NEARBY) {
            return List.of();
        }
        List<StormAreas.Area> areas = new ArrayList<>();
        for (Invasion invasion : Invasions.all()) {
            if (invasion.level.dimensionType().hasSkyLight()) {
                Vec3 center = Vec3.atCenterOf(invasion.center);
                areas.add(new StormAreas.Area(invasion.level.dimension(), center.x, center.z,
                        GrudgeConfig.STORM_RADIUS.get()));
            }
        }
        return List.copyOf(areas);
    }

    /** How strong the storm should be for {@code player}, 0 to 1. */
    private static double wanted(ServerPlayer player, ServerLevel level) {
        return switch (GrudgeConfig.STORM.get()) {
            case DRINKER -> {
                Invasion invasion = Invasions.get(player);
                yield invasion != null && invasion.level == level && level.dimensionType().hasSkyLight() ? 1.0 : 0.0;
            }
            case NEARBY -> StormAreas.strengthAt(level.dimension(), player.getX(), player.getZ());
            default -> 0.0;
        };
    }

    private static void show(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Shown before = SHOWN.get(player.getUUID());
        // a new dimension starts with its own weather
        float now = before == null || before.level() != level.dimension() ? 0.0F : before.strength();
        float next = StormAreas.fade(now, wanted(player, level), STEP);
        if (now == 0.0F && next == 0.0F) {
            SHOWN.remove(player.getUUID());
            return;
        }
        // sent every time: the server tells everyone the real weather whenever that changes
        send(player, ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, Math.max(level.getRainLevel(1.0F), next));
        send(player, ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, Math.max(level.thunderLevel, next));
        SHOWN.put(player.getUUID(), new Shown(level.dimension(), next));
    }

    private static void send(ServerPlayer player, ClientboundGameEventPacket.Type type, float value) {
        player.connection.send(new ClientboundGameEventPacket(type, value));
    }

    private static void lightning(MinecraftServer server, ServerLevel level, StormAreas.Area area) {
        RandomSource random = level.random;
        double angle = random.nextDouble() * Math.PI * 2.0;
        double distance = 16.0 + random.nextDouble() * (area.radius() / 2.0 - 8.0);
        double x = area.x() + Math.cos(angle) * distance;
        double z = area.z() + Math.sin(angle) * distance;
        if (!level.hasChunkAt(Mth.floor(x), Mth.floor(z))) {
            return;
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
        // never added to the world: only its id and type go to the clients, which draw it and let it end
        LightningBolt drawn = EntityType.LIGHTNING_BOLT.create(level);
        if (drawn == null) {
            return;
        }
        ClientboundAddEntityPacket bolt = new ClientboundAddEntityPacket(drawn.getId(), drawn.getUUID(), x, y, z, 0.0F,
                0.0F, EntityType.LIGHTNING_BOLT, 0, Vec3.ZERO, 0.0);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Shown shown = SHOWN.get(player.getUUID());
            if (shown != null && shown.level() == area.level() && shown.strength() > 0.5F) {
                player.connection.send(bolt);
            }
        }
    }
}
