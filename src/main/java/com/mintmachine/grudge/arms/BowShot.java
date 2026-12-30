package com.mintmachine.grudge.arms;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** An arrow from a monster that has no way of shooting of its own. */
public final class BowShot {
    private static final float SPEED = 2.2F;

    private BowShot() {
    }

    /** @param damage of the hit, before difficulty, the player's strength and armor */
    public static void loose(Mob mob, LivingEntity target, double damage) {
        AbstractArrow arrow = ProjectileUtil.getMobArrow(mob, new ItemStack(Items.ARROW), 1.0F, mob.getMainHandItem());
        double x = target.getX() - mob.getX();
        double z = target.getZ() - mob.getZ();
        double flat = Math.sqrt(x * x + z * z);
        // arrows fall 0.05 more every tick
        double drop = 0.03 * flat * flat / (SPEED * SPEED);
        arrow.shoot(x, target.getY(0.5) - arrow.getY() + drop, z, SPEED, 2.0F);
        arrow.setBaseDamage(damage / SPEED);
        arrow.setCritArrow(false);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        mob.level().addFreshEntity(arrow);
        mob.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (mob.getRandom().nextFloat() * 0.4F + 0.8F));
    }
}
