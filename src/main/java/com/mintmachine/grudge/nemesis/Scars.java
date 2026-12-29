package com.mintmachine.grudge.nemesis;

import java.util.function.Supplier;

import com.mintmachine.grudge.Grudge;
import com.mojang.serialization.Codec;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** A nemesis's scars as the players near it are told, one bit for each {@link Scar}. */
public final class Scars {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister
            .create(NeoForgeRegistries.ATTACHMENT_TYPES, Grudge.MOD_ID);
    private static final Supplier<AttachmentType<Integer>> SCARS = TYPES.register("scars",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).sync(ByteBufCodecs.VAR_INT).build());

    private Scars() {
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    public static int of(LivingEntity mob) {
        return mob.getExistingData(SCARS).orElse(0);
    }

    static void show(LivingEntity mob, int scars) {
        mob.setData(SCARS, scars);
    }
}
