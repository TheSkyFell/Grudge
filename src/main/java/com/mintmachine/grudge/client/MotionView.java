package com.mintmachine.grudge.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.nemesis.Motion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import bmc_re.better_mob_combat.api.MobAnimationAccess;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

/**
 * Shows a roll or a climb. The somersault turns the whole monster, whatever its model; arms and legs are tucked in by
 * an animation, played by Better Mob Combat Reimagined if it's there.
 */
public final class MotionView {
    private static final boolean SWINGS = ModList.get().isLoaded("better_mob_combat_reimagined");
    private static final Map<LivingEntity, Seen> SEEN = new WeakHashMap<>();
    /** Points of the tucked-in body, forward and up from the hips, in shares of the height. */
    private static final double[][] BODY = {
        {0.12, 0.5}, {-0.12, 0.5}, {0.3, -0.05}, {0.25, -0.3}, {-0.15, -0.2}, {0.0, -0.45}
    };

    private static final double HIPS = 0.45;

    private record Seen(int count, int since) {
    }

    private MotionView() {
    }

    /** With the pose stack standing at its feet, turned the way its body faces. */
    public static void turn(LivingEntity mob, PoseStack pose, float bodyYaw, float partialTick) {
        Motion motion = Motion.of(mob);
        if (motion.count() == 0) {
            return;
        }
        Seen seen = SEEN.get(mob);
        if (seen == null || seen.count != motion.count()) {
            // one from before this player came near is over
            boolean old = seen == null && mob.tickCount < 20;
            seen = new Seen(motion.count(), old ? -1000 : mob.tickCount);
            SEEN.put(mob, seen);
            if (!old) {
                tuck(mob, motion);
            }
        }
        float ticks = mob.tickCount - seen.since + partialTick;
        if (motion.climbs() || ticks >= Motion.ROLL_TICKS) {
            return;
        }
        float done = ticks / Motion.ROLL_TICKS;
        float turned = Mth.wrapDegrees(motion.yaw() - bodyYaw);
        boolean backwards = Math.abs(turned) > 120.0F;
        float facing = backwards ? Mth.wrapDegrees(turned + 180.0F) : turned;
        float spin = smooth(done) * Mth.TWO_PI * (backwards ? -1.0F : 1.0F);
        double height = mob.getBbHeight() / mob.getScale();
        double tucked = Math.sin(Math.PI * Mth.clamp(done, 0.0F, 1.0F));
        double lowest = 0.0;
        for (double[] point : BODY) {
            // legs are straight again at both ends
            double up = point[1];
            lowest = Math.min(lowest, up * Math.cos(spin) - point[0] * Math.sin(spin));
        }
        double drop = (HIPS + lowest) * height * Math.min(1.0, tucked * 1.6);
        pose.translate(0.0, -drop, 0.0);
        // the first and last moments it's still turning around
        pose.mulPose(Axis.YP.rotationDegrees(-facing * Mth.clamp(Math.min(done, 1.0F - done) * 6.0F, 0.0F, 1.0F)));
        pose.translate(0.0, HIPS * height, 0.0);
        // the model looks along -z here
        pose.mulPose(Axis.XP.rotation(-spin));
        pose.translate(0.0, -HIPS * height, 0.0);
    }

    private static float smooth(float done) {
        return done * done * (3.0F - 2.0F * done);
    }

    private static void tuck(LivingEntity mob, Motion motion) {
        if (SWINGS) {
            Animated.play(mob, motion);
        }
    }

    private static final class Animated {
        static void play(LivingEntity mob, Motion motion) {
            if (mob instanceof MobAnimationAccess access) {
                access.bmc$playAttackAnimation(Grudge.id(motion.climbs() ? "climb" : "roll").toString(), false, true,
                        motion.climbs() ? Motion.CLIMB_TICKS : Motion.ROLL_TICKS, 0.5F, 0.5F);
            }
        }
    }
}
