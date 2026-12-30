package com.hollingsworth.arsnouveau.api.event;

import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

public class SpellResolveEvent extends Event {
    public Level world;
    public LivingEntity shooter;
    public HitResult rayTraceResult;
    public Spell spell;
    public SpellContext context;

    SpellResolveEvent() {
        throw new AssertionError("stub");
    }

    public static class Pre extends SpellResolveEvent implements ICancellableEvent {
    }

    public static class Post extends SpellResolveEvent {
    }
}
