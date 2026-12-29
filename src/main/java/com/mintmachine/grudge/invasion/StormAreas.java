package com.mintmachine.grudge.invasion;

import java.util.List;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Where the invasions' storms are now ({@link InvasionStorm}). */
public final class StormAreas {
    record Area(ResourceKey<Level> level, double x, double z, double radius) {
        double strength(ResourceKey<Level> in, double atX, double atZ) {
            return in == level ? StormAreas.strength(Math.hypot(atX - x, atZ - z), radius) : 0.0;
        }
    }

    static volatile List<Area> areas = List.of();

    private StormAreas() {
    }

    /** 1 over the inner two thirds of the radius, then down to 0 at its edge. */
    static double strength(double distance, double radius) {
        return Math.clamp((radius - distance) / (radius / 3.0), 0.0, 1.0);
    }

    /** One step of fading from {@code now} to {@code target}. */
    static float fade(float now, double target, float step) {
        return (float) (now < target ? Math.min(target, now + step) : Math.max(target, now - step));
    }

    static double strengthAt(ResourceKey<Level> level, double x, double z) {
        double strongest = 0.0;
        for (Area area : areas) {
            strongest = Math.max(strongest, area.strength(level, x, z));
        }
        return strongest;
    }

    /** Whether a storm keeps the sun off {@code entity}, as a real thunderstorm does. */
    public static boolean shade(Entity entity) {
        return !areas.isEmpty() && strengthAt(entity.level().dimension(), entity.getX(), entity.getZ()) > 0.3;
    }
}
