package xaero.pac.common.server.claims.api;

import net.minecraft.resources.ResourceLocation;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;

public interface IServerClaimsManagerAPI {
    IPlayerChunkClaimAPI get(ResourceLocation dimension, int x, int z);
}
