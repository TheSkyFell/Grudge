package com.mintmachine.grudge.nemesis;

import java.util.ArrayList;
import java.util.List;

import com.mintmachine.grudge.GrudgeConfig;
import com.mintmachine.grudge.arms.Arms;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a nemesis has picked up from its player by the time it's at the top: the dodge roll, as long and as safe as the
 * player's own (ParCool: 12 ticks, the first 7 can't be hurt), and climbing up walls.
 * It never rolls in the middle of a swing, in the air, with no room for it, or before the last roll is some seconds
 * past.
 */
final class Moves {
    /** Ticks of a roll in which nothing hurts it. */
    static final int UNTOUCHABLE = 7;
    private static final double ROLL_SPEED = 0.29;
    private static final double CLIMB_SPEED = 0.2;
    private static final int HANGS = 50;
    private static final ResourceLocation ROLL_SOUND = ResourceLocation.fromNamespaceAndPath("parcool", "action.dodge");

    private final Mob mob;
    /** Ticks into the roll; -1 when it isn't rolling. */
    private int rolling = -1;
    private Vec3 way = Vec3.ZERO;
    private int nextRoll = 40;
    /** Where the climb ends; only while it climbs. */
    private Double top;
    private int climbs;
    private int crests;
    private int nextClimb;
    private int looksForWall;
    /** Ticks it hangs at the edge and swings at its player. */
    private int hangs;
    /** Climbs in a row that didn't get it anywhere. */
    private int inVain;
    private double lastTop;

    Moves(Mob mob) {
        this.mob = mob;
    }

    static boolean has(Nemesis nemesis, Mob mob) {
        return nemesis.level >= GrudgeConfig.NEMESIS_MOVES_FROM.get() && Arms.hasHands(mob)
                && !mob.isBaby();
    }

    boolean busy() {
        return rolling >= 0 || top != null || crests > 0;
    }

    boolean isClimbing() {
        return top != null || crests > 0;
    }

    /** Called for damage about to hit it. @return whether it does nothing */
    boolean dodges(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (rolling >= 0 && rolling < UNTOUCHABLE) {
            return !source.is(DamageTypeTags.BYPASSES_ARMOR);
        }
        Entity hits = source.getDirectEntity();
        boolean seen = hits instanceof ServerPlayer || hits instanceof Projectile;
        return seen
                && roll(
                        hits instanceof Projectile
                                ? hits.getDeltaMovement().reverse()
                                : hits.position().subtract(mob.position()));
    }

    /** @return whether a roll has begun this tick */
    boolean tick(ServerPlayer player, boolean stuck) {
        nextRoll--;
        nextClimb--;
        if (rolling >= 0) {
            keepRolling();
            return false;
        }
        if (isClimbing()) {
            keepClimbing(player);
            return false;
        }
        if (nextRoll <= 0 && mob.tickCount % 2 == 0) {
            for (Projectile shot : mob.level().getEntitiesOfClass(Projectile.class, mob.getBoundingBox().inflate(8.0),
                    shot -> shot.getOwner() == player)) {
                if (comesAt(shot) && roll(shot.getDeltaMovement().reverse())) {
                    return true;
                }
            }
        }
        if (stuck && nextClimb <= 0) {
            startClimbing(player);
        }
        return false;
    }

    private boolean comesAt(Projectile shot) {
        Vec3 flight = shot.getDeltaMovement();
        double speed = flight.length();
        if (speed < 0.3) {
            return false;
        }
        Vec3 to = mob.getBoundingBox().getCenter().subtract(shot.position());
        double ahead = to.dot(flight) / speed;
        return ahead > 0.0 && ahead / speed < 6.0 && to.subtract(flight.scale(ahead / speed)).length() < 1.5;
    }

    // ---- rolling

    /** @param from towards what it gets away from */
    private boolean roll(Vec3 from) {
        if (nextRoll > 0 || busy() || !mob.onGround() || mob.isInWater() || mob.isPassenger() || mob.isNoAi()
                || Swings.isSwinging(mob)) {
            return false;
        }
        double away = Mth.atan2(-from.z, -from.x);
        // to either side first, then slanting back, then back
        double side = mob.getRandom().nextBoolean() ? 1.0 : -1.0;
        List<Double> turns = new ArrayList<>(List.of(side * 90.0, -side * 90.0, side * 45.0, -side * 45.0, 0.0));
        for (double turn : turns) {
            double angle = away + Math.toRadians(turn);
            Vec3 direction = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
            if (hasRoom(direction)) {
                way = direction.scale(ROLL_SPEED);
                rolling = 0;
                nextRoll = GrudgeConfig.NEMESIS_ROLL_SECONDS.get() * 20 + Motion.ROLL_TICKS;
                mob.stopUsingItem();
                mob.setSprinting(false);
                Swings.wait(mob, Motion.ROLL_TICKS + 4);
                steer(false);
                Motion.show(mob, false, Math.toDegrees(angle) - 90.0);
                mob.level().playSound(null, mob.blockPosition(), BuiltInRegistries.SOUND_EVENT.getOptional(ROLL_SOUND)
                        .orElse(SoundEvents.ARMOR_EQUIP_LEATHER.value()), mob.getSoundSource(), 1.0F, 0.9F);
                keepRolling();
                return true;
            }
        }
        return false;
    }

    private boolean hasRoom(Vec3 direction) {
        ServerLevel level = (ServerLevel) mob.level();
        for (double far = 0.7; far < 3.5; far += 0.7) {
            AABB there = mob.getBoundingBox().move(direction.scale(far));
            if (!level.noCollision(mob, there.move(0.0, 0.05, 0.0)) || level.containsAnyLiquid(there)) {
                return false;
            }
            BlockPos floor = BlockPos.containing(there.getCenter().x, there.minY - 0.5, there.getCenter().z);
            if (level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()
                    && level.getBlockState(floor.below()).getCollisionShape(level, floor.below()).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private void keepRolling() {
        if (++rolling > Motion.ROLL_TICKS) {
            rolling = -1;
            steer(true);
            return;
        }
        mob.getNavigation().stop();
        mob.setDeltaMovement(way.x, Math.min(mob.getDeltaMovement().y, 0.0), way.z);
        mob.hasImpulse = true;
    }

    // ---- climbing

    private void startClimbing(ServerPlayer player) {
        if (!mob.onGround() || player.getY() - mob.getY() < 1.2 || player.level() != mob.level()) {
            return;
        }
        Vec3 to = new Vec3(player.getX() - mob.getX(), 0.0, player.getZ() - mob.getZ());
        double distance = to.length();
        if (distance > 12.0) {
            return;
        }
        Double edge = edge(distance < 0.3 ? mob.getLookAngle().multiply(1.0, 0.0, 1.0).normalize() : to.normalize());
        if (edge == null) {
            if (mob.horizontalCollision || ++looksForWall > 60) {
                // too high, or nothing to climb: the bow, then
                looksForWall = 0;
                nextClimb = 100;
            } else {
                // to the foot of it first
                mob.getMoveControl().setWantedPosition(player.getX(), mob.getY(), player.getZ(), 1.1);
            }
            return;
        }
        looksForWall = 0;
        way = distance < 0.3 ? mob.getLookAngle().multiply(1.0, 0.0, 1.0).normalize() : to.normalize();
        // back at the foot of the same wall: twice is enough, then it's the bow's turn
        inVain = Math.abs(edge - lastTop) < 0.1 ? inVain + 1 : 0;
        lastTop = edge;
        if (inVain >= 2) {
            inVain = 0;
            lastTop = -1000.0;
            nextClimb = 400;
            return;
        }
        top = edge;
        climbs = 0;
        hangs = 0;
        mob.goalSelector.setControlFlag(Goal.Flag.MOVE, false);
        keepClimbing(player);
    }

    /** How high the wall right in front of it goes, or null if there's none it can get over. */
    private Double edge(Vec3 direction) {
        ServerLevel level = (ServerLevel) mob.level();
        AABB here = mob.getBoundingBox();
        AABB ahead = here.move(direction.scale(0.6));
        if (level.noCollision(mob, ahead.move(0.0, 0.6, 0.0).setMaxY(ahead.minY + 1.1))) {
            return null;
        }
        for (double up = 1.0; up <= GrudgeConfig.NEMESIS_CLIMBS.get(); up += 0.5) {
            if (!level.noCollision(mob, here.move(0.0, up, 0.0))) {
                return null;
            }
            if (level.noCollision(mob, ahead.move(0.0, up, 0.0))) {
                return mob.getY() + up;
            }
        }
        return null;
    }

    private void keepClimbing(ServerPlayer player) {
        mob.getNavigation().stop();
        mob.fallDistance = 0.0F;
        if (crests > 0) {
            // over the edge
            mob.setDeltaMovement(
                    way.x * 0.22, Math.max(mob.getDeltaMovement().y, crests > 6 ? 0.12 : -0.1), way.z * 0.22);
            mob.hasImpulse = true;
            if (--crests == 0) {
                letGo(20);
            }
            return;
        }
        if (hangs < HANGS && mob.getY() > top - 0.9 && mob.distanceTo(player) < 2.6 && mob.hasLineOfSight(player)) {
            // someone right at the edge: it holds on and swings at them
            if (hangs++ == 0) {
                mob.goalSelector.setControlFlag(Goal.Flag.MOVE, true);
            }
            mob.setDeltaMovement(way.x * 0.05, 0.08, way.z * 0.05);
            mob.hasImpulse = true;
            return;
        }
        if (hangs == HANGS) {
            hangs++;
            mob.goalSelector.setControlFlag(Goal.Flag.MOVE, false);
        }
        if (climbs % Motion.CLIMB_TICKS == 0) {
            Motion.show(mob, true, Math.toDegrees(Mth.atan2(way.z, way.x)) - 90.0);
        }
        if (++climbs > 80) {
            letGo(60);
            return;
        }
        if (climbs % 6 == 1) {
            BlockPos wall = BlockPos.containing(mob.position().add(way.scale(0.8)));
            var sound = mob.level().getBlockState(wall).getSoundType();
            mob.playSound(sound.getStepSound(), 0.4F, sound.getPitch());
        }
        mob.getLookControl().setLookAt(player, 30.0F, 60.0F);
        mob.setDeltaMovement(way.x * 0.08, CLIMB_SPEED, way.z * 0.08);
        mob.hasImpulse = true;
        if (mob.getY() >= top) {
            top = null;
            crests = 10;
        }
    }

    private void letGo(int rests) {
        top = null;
        crests = 0;
        nextClimb = rests;
        mob.goalSelector.setControlFlag(Goal.Flag.MOVE, true);
        mob.getNavigation().stop();
    }

    private void steer(boolean itself) {
        for (Goal.Flag flag : List.of(Goal.Flag.MOVE, Goal.Flag.JUMP, Goal.Flag.LOOK)) {
            mob.goalSelector.setControlFlag(flag, itself);
        }
    }
}
