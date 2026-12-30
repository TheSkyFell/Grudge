package com.mintmachine.grudge.arms;

import java.util.EnumSet;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.BowItem;

/**
 * How a zombie with a bow fights: it shoots from where it can see its target, and uses its fists on those who come
 * close.
 */
final class BowGoal extends Goal {
    private static final double RANGE = 20.0;
    private static final double TOO_CLOSE = 4.0;
    private static final int DRAWS = 25;
    private static final int RESTS = 25;

    private final Mob mob;
    private int drawn;
    private int rests = RESTS;

    private BowGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** Goals aren't saved, so this runs each time the monster is loaded. */
    static void teach(Mob mob) {
        if (shootsWithIt(mob)) {
            mob.goalSelector.addGoal(1, new BowGoal(mob));
        }
    }

    static boolean shootsWithIt(Mob mob) {
        return mob instanceof Zombie && !(mob instanceof RangedAttackMob) && Arms.tier(mob) > 0
                && mob.getMainHandItem().getItem() instanceof BowItem;
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && mob.getMainHandItem().getItem() instanceof BowItem
                && mob.distanceToSqr(target) > TOO_CLOSE * TOO_CLOSE;
    }

    @Override
    public void stop() {
        mob.stopUsingItem();
        mob.setAggressive(false);
        drawn = 0;
        rests = RESTS;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        boolean sees = mob.getSensing().hasLineOfSight(target);
        mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (!sees || mob.distanceToSqr(target) > RANGE * RANGE) {
            mob.stopUsingItem();
            drawn = 0;
            if (mob.getNavigation().isDone() || mob.tickCount % 10 == 0) {
                mob.getNavigation().moveTo(target, 1.0);
            }
            return;
        }
        mob.getNavigation().stop();
        mob.setAggressive(true);
        if (rests > 0) {
            rests--;
        } else if (drawn == 0) {
            mob.startUsingItem(InteractionHand.MAIN_HAND);
            drawn = 1;
        } else if (++drawn > DRAWS) {
            mob.stopUsingItem();
            BowShot.loose(mob, target, 2.0 + 0.75 * Arms.tier(mob));
            drawn = 0;
            rests = RESTS;
        }
    }
}
