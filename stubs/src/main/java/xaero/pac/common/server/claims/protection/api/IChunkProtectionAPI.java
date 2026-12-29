package xaero.pac.common.server.claims.protection.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

public interface IChunkProtectionAPI {
    boolean hasChunkAccess(Entity entity, ResourceLocation dimension, int x, int z);
}
