package xaero.pac.common.server.api;

import net.minecraft.server.MinecraftServer;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;
import xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI;

public class OpenPACServerAPI {
    public static OpenPACServerAPI get(MinecraftServer server) {
        throw new AssertionError();
    }

    public IServerClaimsManagerAPI getServerClaimsManager() {
        throw new AssertionError();
    }

    public IChunkProtectionAPI getChunkProtection() {
        throw new AssertionError();
    }
}
