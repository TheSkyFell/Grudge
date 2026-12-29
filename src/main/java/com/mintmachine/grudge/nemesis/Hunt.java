package com.mintmachine.grudge.nemesis;

import java.util.List;

import com.mintmachine.grudge.Grudge;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** A nemesis that has come for its player: it stays on them and uses what it has learned. */
final class Hunt {
    /** Longest a visit lasts. */
    private static final int LONGEST = 6000;
    private static final int GIVES_UP = 900;
    private static final int LOST_SIGHT = 200;
    /** It stands there first, so that its player can get ready. */
    private static final int STANDS = 60;

    final Nemesis nemesis;
    final Mob mob;
    private final ServerBossEvent bar;
    private int ticks;
    private int away;
    private int cannotReach;
    private int leapIn;
    /** Ticks since it jumped; -1 on the ground. */
    private int inTheAir = -1;
    private int nextLeap = 60;
    private int shoveIn;
    private int nextShove = 40;
    private int nextRoar = 60;
    /** Melee hits taken lately; one is forgotten every second. */
    private int crowded;
    int hitsLanded;

    Hunt(Nemesis nemesis, Mob mob) {
        this.nemesis = nemesis;
        this.mob = mob;
        bar = new ServerBossEvent(nemesis.fullName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    }

    ServerLevel level() {
        return (ServerLevel) mob.level();
    }

    void tookMeleeHit() {
        crowded++;
    }

    /** @return whether it leaves */
    boolean tick(ServerPlayer player) {
        ticks++;
        boolean here = player.level() == mob.level() && player.distanceToSqr(mob) < 80.0 * 80.0;
        away = here ? 0 : away + 1;
        if (ticks > LONGEST || away > LOST_SIGHT || cannotReach > GIVES_UP) {
            return true;
        }
        bar.setProgress(Mth.clamp(mob.getHealth() / mob.getMaxHealth(), 0.0F, 1.0F));
        if (ticks == STANDS) {
            mob.setNoAi(false);
        }
        if (!here || ticks < STANDS) {
            if (ticks % 10 == 1) {
                showBar();
            }
            return false;
        }
        if (ticks % 20 == 0) {
            everySecond(player);
        }
        nextLeap--;
        nextShove--;
        nextRoar--;
        double distance = mob.distanceTo(player);
        if (inTheAir >= 0 && ++inTheAir > 3 && mob.onGround()) {
            // or it would walk back to where its old path went on
            inTheAir = -1;
            mob.getNavigation().stop();
            mob.getNavigation().moveTo(player, 1.0);
        }
        if (leapIn > 0 && --leapIn == 0) {
            leap(player);
        } else if (leapIn == 0 && nextLeap <= 0 && mob.onGround() && wantsToLeap(distance)) {
            leapIn = 12;
            nextLeap = 100;
            warn(ParticleTypes.CRIT);
        }
        if (shoveIn > 0 && --shoveIn == 0) {
            shove();
        } else if (shoveIn == 0 && nextShove <= 0 && crowded >= 3 && distance < 4.0 && nemesis.knows(CombatStyle.MELEE)) {
            shoveIn = 15;
            nextShove = 120;
            crowded = 0;
            warn(ParticleTypes.ANGRY_VILLAGER);
        }
        if (nextRoar <= 0 && nemesis.knows(CombatStyle.PETS) && scatterPets()) {
            nextRoar = 100;
        }
        return false;
    }

    private void everySecond(ServerPlayer player) {
        showBar();
        crowded = Math.max(0, crowded - 1);
        // it came for one player only
        if (mob.getTarget() != player && mob.canAttack(player)) {
            mob.setTarget(player);
        }
        if (mob.distanceTo(player) < 3.5 || !mob.onGround()) {
            cannotReach = 0;
        } else {
            Path path = mob.getNavigation().createPath(player, 1);
            cannotReach = reaches(path, player) || hitsLanded > 0 ? 0 : cannotReach + 20;
        }
        hitsLanded = 0;
    }

    private void showBar() {
        for (ServerPlayer near : level().players()) {
            if (near.distanceToSqr(mob) < 48.0 * 48.0) {
                bar.addPlayer(near);
            } else {
                bar.removePlayer(near);
            }
        }
    }

    /** Whether a path ends at the player. The path's own flag is sometimes false for one that does. */
    static boolean reaches(Path path, ServerPlayer player) {
        return path != null && (path.canReach()
                || path.getEndNode() != null && path.getEndNode().asBlockPos().distManhattan(player.blockPosition()) <= 1);
    }

    /** Closes in on those who fight from afar, and jumps at anyone it can't walk to. */
    private boolean wantsToLeap(double distance) {
        boolean farFighter = nemesis.knows(CombatStyle.RANGED) || nemesis.knows(CombatStyle.MAGIC)
                || nemesis.knows(CombatStyle.EXPLOSIVES);
        return farFighter && distance > 7.0 && distance < 24.0 || cannotReach >= 100 && distance < 24.0;
    }

    private void leap(ServerPlayer player) {
        Vec3 way = player.position().subtract(mob.position());
        double flat = Math.max(0.1, way.horizontalDistance());
        double speed = Math.min(1.7, 0.35 + flat * 0.095);
        double up = Mth.clamp(0.42 + way.y * 0.08, 0.42, 1.1);
        mob.setDeltaMovement(way.x / flat * speed, up, way.z / flat * speed);
        mob.hasImpulse = true;
        mob.getNavigation().stop();
        inTheAir = 0;
        mob.hurtMarked = true;
        level().playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    /** Pushes everyone in front of it away. */
    private void shove() {
        level().sendParticles(ParticleTypes.SWEEP_ATTACK, mob.getX(), mob.getY(0.5), mob.getZ(), 8, 1.5, 0.3, 1.5, 0.0);
        level().playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.2F);
        for (ServerPlayer near : level().players()) {
            if (near.distanceToSqr(mob) < 4.5 * 4.5 && !near.isCreative() && !near.isSpectator()) {
                near.hurt(mob.damageSources().mobAttack(mob), 2.0F + nemesis.level);
                near.knockback(1.1, mob.getX() - near.getX(), mob.getZ() - near.getZ());
                near.hurtMarked = true;
            }
        }
    }

    /** Sends pets and summons near it reeling. It doesn't hurt them. */
    private boolean scatterPets() {
        List<LivingEntity> pets = level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(5.0),
                near -> near != mob && near instanceof OwnableEntity pet && pet.getOwnerUUID() != null);
        for (LivingEntity pet : pets) {
            pet.knockback(1.5, mob.getX() - pet.getX(), mob.getZ() - pet.getZ());
            pet.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            pet.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1));
        }
        if (!pets.isEmpty()) {
            level().playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        return !pets.isEmpty();
    }

    private void warn(ParticleOptions particles) {
        level().sendParticles(particles, mob.getX(), mob.getY(1.0), mob.getZ(), 12, 0.4, 0.3, 0.4, 0.1);
        level().playSound(null, mob.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 0.6F, 1.8F);
    }

    void end(boolean vanish) {
        bar.removeAllPlayers();
        if (vanish && !mob.isRemoved()) {
            vanish(mob);
        }
    }

    static void vanish(Mob mob) {
        if (mob.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY(0.5), mob.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
            level.playSound(null, mob.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.0F, 0.7F);
        }
        mob.discard();
        Grudge.LOG.debug("nemesis {} left", mob.getUUID());
    }
}
