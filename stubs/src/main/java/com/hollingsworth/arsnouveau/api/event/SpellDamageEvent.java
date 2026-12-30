package com.hollingsworth.arsnouveau.api.event;

import com.hollingsworth.arsnouveau.api.spell.SpellContext;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

public class SpellDamageEvent extends Event {
    public DamageSource damageSource;
    public SpellContext context;
    public LivingEntity caster;
    public Entity target;
    public float damage;

    SpellDamageEvent() {
        throw new AssertionError("stub");
    }

    public static class Pre extends SpellDamageEvent implements ICancellableEvent {
    }
}
