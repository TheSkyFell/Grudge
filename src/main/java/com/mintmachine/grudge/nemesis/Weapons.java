package com.mintmachine.grudge.nemesis;

import com.mintmachine.grudge.arms.Arms;
import com.mintmachine.grudge.arms.BowShot;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * What a nemesis with hands fights with. One that fights up close takes out a bow for a player it can see but can't get
 * to, and puts it away once it can. One that shoots draws a blade when they stand right in front of it.
 */
final class Weapons {
    static final double RANGE = 40.0;
    /** Minecraft's own chance that a monster drops what it holds. */
    private static final float DROPS = 0.085F;
    private static final double TOO_CLOSE = 3.5;
    /** Ticks between swaps, so that it doesn't flicker. */
    private static final int SETTLES = 40;
    private static final int DRAWS = 25;
    private static final int RESTS = 20;

    private final Mob mob;
    private final int level;
    /** Its own weapon, and the one it swaps it for. */
    private final ItemStack own;
    private final ItemStack other;
    private final boolean archer;
    /** How likely it drops its own weapon: for certain when it's one it picked up from a player. */
    private final float drops;
    private boolean swapped;
    private int sinceSwap = SETTLES;
    private int crowded;
    private int drawn;
    private int rests;
    private Vec3 spot;
    private int sinceSpot;

    private Weapons(Mob mob, int level, boolean archer, ItemStack other, float drops) {
        this.mob = mob;
        this.level = level;
        this.archer = archer;
        this.other = other;
        this.drops = drops;
        own = mob.getMainHandItem().copy();
    }

    /** @return null for those without hands, and those with a crossbow, who can't fight without it */
    static Weapons of(Mob mob, Nemesis nemesis, double strength) {
        Item held = mob.getMainHandItem().getItem();
        if (!Arms.hasHands(mob) || held instanceof CrossbowItem) {
            return null;
        }
        boolean archer = held instanceof BowItem;
        if (archer && !(mob instanceof AbstractSkeleton)) {
            return null;
        }
        ItemStack other = Arms.best((ServerLevel) mob.level(), strength, !archer, taste(nemesis));
        if (other.isEmpty()) {
            other = new ItemStack(archer ? Items.IRON_SWORD : Items.BOW);
        }
        ListTag chances = nemesis.body.getList("HandDropChances", Tag.TAG_FLOAT);
        return new Weapons(mob, nemesis.level, archer, other, chances.isEmpty() ? DROPS : chances.getFloat(0));
    }

    /**
     * Better than what it had when it rose, for a player who is better armed too. A weapon that was something special
     * it keeps.
     */
    static void upgrade(Mob mob, Nemesis nemesis, double strength) {
        if (!Arms.hasHands(mob)) {
            return;
        }
        ItemStack better = Arms.wantsBetter(mob) ? Arms.best((ServerLevel) mob.level(), strength,
                mob.getMainHandItem().getItem() instanceof BowItem, taste(nemesis)) : ItemStack.EMPTY;
        if (better.isEmpty()) {
            Arms.share(mob, mob.getMainHandItem());
        } else {
            Arms.give(mob, better, DROPS);
        }
    }

    /** The same nemesis likes the same weapons, until it has won again. */
    private static RandomSource taste(Nemesis nemesis) {
        return RandomSource.create(
                nemesis.player.getLeastSignificantBits() ^ nemesis.name.hashCode() * 31L + nemesis.level);
    }

    /** Whether it's shooting, or could, at someone it can't walk to. */
    boolean shoots(ServerPlayer player) {
        return swapped != archer && mob.distanceTo(player) < RANGE && mob.hasLineOfSight(player);
    }

    /** @return whether it has just taken out a bow */
    boolean tick(ServerPlayer player, boolean cannotReach) {
        sinceSwap++;
        double distance = mob.distanceTo(player);
        if (archer) {
            crowded = distance < TOO_CLOSE ? crowded + 1 : 0;
            if (sinceSwap >= SETTLES && (swapped ? distance > 7.0 || cannotReach : crowded > 15)) {
                swap(!swapped);
            }
            return false;
        }
        boolean sees = distance < RANGE && mob.hasLineOfSight(player);
        if (sinceSwap >= SETTLES && (swapped ? !cannotReach : cannotReach && (sees || isUnder(player)))) {
            swap(!swapped);
            return swapped;
        }
        if (swapped) {
            shoot(player, sees);
        }
        return false;
    }

    /**
     * At the foot of a pillar or a wall, where it can't see its player: with the bow out it looks for a better spot.
     */
    private boolean isUnder(ServerPlayer player) {
        double x = player.getX() - mob.getX();
        double z = player.getZ() - mob.getZ();
        return player.getY() - mob.getY() > 3.0 && x * x + z * z < 64.0;
    }

    /** Back to its own weapon, so that it can be dropped. */
    void putAway() {
        if (swapped) {
            swap(false);
        }
    }

    private void swap(boolean toOther) {
        mob.stopUsingItem();
        swapped = toOther;
        sinceSwap = 0;
        drawn = 0;
        rests = RESTS;
        spot = null;
        mob.goalSelector.setControlFlag(Goal.Flag.MOVE, true);
        Arms.give(mob, (toOther ? other : own).copy(), toOther ? 0.0F : drops);
        mob.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 1.0F);
    }

    private void shoot(ServerPlayer player, boolean sees) {
        if (!sees) {
            mob.stopUsingItem();
            drawn = 0;
            stepBack(player);
            return;
        }
        spot = null;
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(player, 30.0F, 60.0F);
        if (rests > 0) {
            rests--;
        } else if (drawn == 0) {
            mob.startUsingItem(InteractionHand.MAIN_HAND);
            drawn = 1;
        } else if (++drawn > DRAWS) {
            mob.stopUsingItem();
            BowShot.loose(mob, player, 3.0 + level);
            drawn = 0;
            rests = RESTS;
        }
    }

    /** Right under a tower there's nothing to shoot at: it goes where it can look up. */
    private void stepBack(ServerPlayer player) {
        if (!(mob instanceof PathfinderMob walker)) {
            return;
        }
        // its own wish to walk up to its player would win otherwise
        mob.goalSelector.setControlFlag(Goal.Flag.MOVE, false);
        if (spot == null || mob.position().distanceToSqr(spot) < 4.0 || sinceSpot++ > 100) {
            Vec3 away = DefaultRandomPos.getPosAway(walker, 14, 6, player.position());
            spot = away == null ? DefaultRandomPos.getPos(walker, 14, 6) : away;
            sinceSpot = 0;
        }
        if (spot != null && (mob.getNavigation().isDone() || mob.tickCount % 10 == 0)) {
            mob.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.2);
        }
    }
}
