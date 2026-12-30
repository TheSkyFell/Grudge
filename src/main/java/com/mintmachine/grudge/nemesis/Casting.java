package com.mintmachine.grudge.nemesis;

import java.util.List;

import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * A nemesis at its spells. It stands still while a ring of light closes around it, and any hit by its player in that
 * time breaks the spell. One that knows when its player jumps aside only pretends to throw it, and does once they have.
 */
final class Casting {
    private static final int HOLDS = 24;
    private static final double NEAREST = 4.5;
    private static final double FURTHEST = 24.0;
    /** It goes on watching this long after letting go. */
    private static final int WATCHES = 12;

    private final Mob mob;
    private final Nemesis nemesis;
    private final List<String> spells;
    private String spell;
    /** Ticks into the spell; -1 when it isn't casting. */
    private int ticks = -1;
    private int holds;
    private int rests = 60;
    private int last = -1;
    /** When its player first jumped aside in this one; -1: not yet. */
    private int dodged = -1;

    /** @return null for one that can't cast */
    static Casting of(Nemesis nemesis, Mob mob) {
        List<String> spells = Spells.of(nemesis, mob);
        return spells.isEmpty() ? null : new Casting(nemesis, mob, spells);
    }

    private Casting(Nemesis nemesis, Mob mob, List<String> spells) {
        this.nemesis = nemesis;
        this.mob = mob;
        this.spells = spells;
    }

    boolean busy() {
        return ticks >= 0 && ticks <= holds;
    }

    /** Whether it's one it has from its player. */
    boolean isStolen() {
        return nemesis.spells.contains(spell);
    }

    boolean pretended() {
        return holds > HOLDS;
    }

    /** @param free whether it has its hands and feet to itself. @return whether it has let go of a spell just now */
    boolean tick(ServerPlayer player, boolean free) {
        rests--;
        if (ticks < 0) {
            if (rests <= 0 && free && canSee(player)) {
                begin();
            }
            return false;
        }
        ticks++;
        if (dodged < 0 && ticks > 4 && Tracks.jinks(player)) {
            dodged = ticks;
        }
        if (ticks > holds) {
            if (ticks > holds + WATCHES) {
                StyleMemory.dodged(player, dodged);
                ticks = -1;
            }
            return false;
        }
        mob.getNavigation().stop();
        mob.setDeltaMovement(0.0, Math.min(mob.getDeltaMovement().y, 0.0), 0.0);
        mob.getLookControl().setLookAt(player, 60.0F, 60.0F);
        glow();
        if (ticks == HOLDS && ticks < holds) {
            lets();
        }
        if (ticks < holds) {
            return false;
        }
        steer(true);
        rests = GrudgeConfig.NEMESIS_SPELL_SECONDS.get() * 20;
        if (!canSee(player)) {
            // behind a wall by now
            fizzle();
            return false;
        }
        mob.lookAt(EntityAnchorArgument.Anchor.EYES, player.position().add(0.0, player.getBbHeight() * 0.55, 0.0));
        mob.setYBodyRot(mob.getYHeadRot());
        lets();
        return Spells.cast(mob, spell);
    }

    /** What its player sees and hears when it throws one. */
    private void lets() {
        mob.swing(InteractionHand.MAIN_HAND);
        level().playSound(null, mob.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 1.4F);
    }

    /** Its player got to it in time. @return whether there was a spell to break */
    boolean broken() {
        if (!busy()) {
            return false;
        }
        steer(true);
        rests = GrudgeConfig.NEMESIS_SPELL_SECONDS.get() * 10;
        fizzle();
        return true;
    }

    private boolean canSee(ServerPlayer player) {
        double distance = mob.distanceTo(player);
        return distance > (ticks < 0 ? NEAREST : 0.0)
                && distance < FURTHEST + (ticks < 0 ? 0.0 : 8.0)
                && mob.hasLineOfSight(player);
    }

    private void begin() {
        int next = mob.getRandom().nextInt(spells.size());
        if (next == last) {
            next = (next + 1) % spells.size();
        }
        last = next;
        spell = spells.get(next);
        ticks = 0;
        dodged = -1;
        holds = Foresight.holds(HOLDS, nemesis.predicts() ? nemesis.dodgesAt : 0.0);
        mob.stopUsingItem();
        mob.getNavigation().stop();
        Swings.wait(mob, holds + 10);
        steer(false);
        mob.level()
                .playSound(
                        null, mob.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.0F, 1.3F);
    }

    private void fizzle() {
        ticks = -1;
        level().sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY(0.8), mob.getZ(), 15, 0.3, 0.3, 0.3, 0.02);
        level().playSound(null, mob.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.7F, 1.4F);
    }

    /** A ring that closes as the spell gets ready. */
    private void glow() {
        int color = Spells.color(spell);
        DustParticleOptions dust = new DustParticleOptions(Vec3.fromRGB24(color).toVector3f(), 1.2F);
        double radius = 0.4 + 1.4 * (holds - ticks) / holds;
        for (int i = 0; i < 3; i++) {
            double angle = ticks * 0.35 + i * Math.PI * 2.0 / 3.0;
            level().sendParticles(dust, mob.getX() + Math.cos(angle) * radius, mob.getY(0.15 + 0.7 * ticks / holds),
                    mob.getZ() + Math.sin(angle) * radius, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private ServerLevel level() {
        return (ServerLevel) mob.level();
    }

    private void steer(boolean itself) {
        for (Goal.Flag flag : List.of(Goal.Flag.MOVE, Goal.Flag.JUMP, Goal.Flag.LOOK)) {
            mob.goalSelector.setControlFlag(flag, itself);
        }
    }
}
