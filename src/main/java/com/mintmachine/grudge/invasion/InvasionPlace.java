package com.mintmachine.grudge.invasion;

import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.ModList;
import xaero.pac.common.server.api.OpenPACServerAPI;

/**
 * Where a drink can start an invasion. The mobs appear on the ground up to 25 blocks from the player, and the invasion
 * stays there.
 */
public final class InvasionPlace {
    /** Spots looked at: a square of 5 by 5, this many blocks apart. */
    private static final int SPACING = 10;

    private InvasionPlace() {
    }

    /** Why no invasion can start where the player is, or null. */
    static Component refusal(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (GrudgeConfig.OPEN_SKY.get() && player.getY() < level.getHeight(Heightmap.Types.WORLD_SURFACE,
                player.getBlockX(), player.getBlockZ()) - 5) {
            return Component.translatable("grudge.invasion.underground");
        }
        if (claimsLoaded() && GrudgeConfig.CLAIM_DISTANCE.get() >= 0
                && Claims.anyClosed(player, GrudgeConfig.CLAIM_DISTANCE.get())) {
            return Component.translatable("grudge.invasion.claimed");
        }
        if (groundPercent(level, player) < GrudgeConfig.GROUND_PERCENT.get()) {
            return Component.translatable("grudge.invasion.no_ground");
        }
        return null;
    }

    private static boolean claimsLoaded() {
        return ModList.get().isLoaded("openpartiesandclaims");
    }

    /** Whether the player is in any claim, their own included. */
    public static boolean claimed(ServerPlayer player) {
        return claimsLoaded() && Claims.any(player);
    }

    /** How much of the area is dry ground the mobs can reach the player from: not water, not far below. */
    private static int groundPercent(ServerLevel level, ServerPlayer player) {
        int ground = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int x = player.getBlockX() + dx * SPACING;
                int z = player.getBlockZ() + dz * SPACING;
                if (!level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
                    continue;
                }
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (Ground.reachable(player.getY(), y, level.getMinBuildHeight())
                        && level.getFluidState(pos.set(x, y - 1, z)).isEmpty()) {
                    ground++;
                }
            }
        }
        return ground * 100 / 25;
    }

    /** Open Parties and Claims, in a class of its own so that it's only loaded with that mod. */
    private static final class Claims {
        static boolean any(ServerPlayer player) {
            return OpenPACServerAPI.get(player.server)
                            .getServerClaimsManager()
                            .get(
                                    player.level().dimension().location(),
                                    player.chunkPosition().x,
                                    player.chunkPosition().z)
                    != null;
        }

        /** Whether a claim this close is closed to the player: not their own, their party's or one they're let into. */
        static boolean anyClosed(ServerPlayer player, int distance) {
            OpenPACServerAPI claims = OpenPACServerAPI.get(player.server);
            ResourceLocation dimension = player.level().dimension().location();
            int minX = SectionPos.blockToSectionCoord(player.getBlockX() - distance);
            int maxX = SectionPos.blockToSectionCoord(player.getBlockX() + distance);
            int minZ = SectionPos.blockToSectionCoord(player.getBlockZ() - distance);
            int maxZ = SectionPos.blockToSectionCoord(player.getBlockZ() + distance);
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (claims.getServerClaimsManager().get(dimension, x, z) != null
                            && !claims.getChunkProtection().hasChunkAccess(player, dimension, x, z)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }
}
