package com.mintmachine.grudge.nemesis;

import java.util.function.Supplier;

import com.mintmachine.grudge.Grudge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * A roll or a climb, as the players near it are told.
 *
 * @param count goes up with each, so that two of the same are told apart
 * @param yaw   where it goes, in degrees
 */
public record Motion(int count, boolean climbs, float yaw) {
    /** As long as a player's roll. */
    public static final int ROLL_TICKS = 12;
    public static final int CLIMB_TICKS = 20;
    public static final Motion NONE = new Motion(0, false, 0.0F);

    private static final StreamCodec<RegistryFriendlyByteBuf, Motion> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            Motion::count,
            ByteBufCodecs.BOOL,
            Motion::climbs,
            ByteBufCodecs.FLOAT,
            Motion::yaw,
            Motion::new);
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister
            .create(NeoForgeRegistries.ATTACHMENT_TYPES, Grudge.MOD_ID);
    private static final Supplier<AttachmentType<Motion>> MOTION = TYPES.register("motion",
            () -> AttachmentType.builder(() -> NONE).sync(CODEC).build());

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    public static Motion of(LivingEntity mob) {
        return mob.getExistingData(MOTION).orElse(NONE);
    }

    static void show(LivingEntity mob, boolean climbs, double yaw) {
        mob.setData(MOTION, new Motion(of(mob).count + 1, climbs, (float) yaw));
    }
}
