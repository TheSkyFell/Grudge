package com.mintmachine.grudge;

import org.slf4j.Logger;

import com.mintmachine.grudge.arms.Arms;
import com.mintmachine.grudge.invasion.Invasions;
import com.mintmachine.grudge.nemesis.NemesisSystem;
import com.mintmachine.grudge.nemesis.Motion;
import com.mintmachine.grudge.nemesis.Scars;
import com.mintmachine.grudge.strength.Strength;
import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Monsters that keep up with each player: health, hits and weapons by the player's strength, invasions called with a
 * drink, and a nemesis that remembers how its player fights. Based on Adaptive Nemesis by U_Love (MIT, see LICENSE).
 */
@Mod(Grudge.MOD_ID)
public final class Grudge {
    public static final String MOD_ID = "grudge";
    public static final Logger LOG = LogUtils.getLogger();
    private static final TagKey<EntityType<?>> BOSSES = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath("c", "bosses"));

    public Grudge(IEventBus modBus, ModContainer container) {
        GrudgeConfig.register(container);
        Scars.register(modBus);
        Motion.register(modBus);
        Strength.register();
        Arms.register();
        Invasions.register();
        NemesisSystem.register();
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> GrudgeCommands.register(event.getDispatcher()));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static boolean isBoss(Entity entity) {
        return entity.getType().is(BOSSES);
    }
}
