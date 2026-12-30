package com.mintmachine.grudge.arms;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;
import com.mintmachine.grudge.invasion.Invasions;
import com.mintmachine.grudge.nemesis.NemesisSystem;
import com.mintmachine.grudge.strength.Strength;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Weapons for monsters with hands: a share of them spawns with one that fits the strength of the players near, a few
 * with a bow. {@link ArmsData} says what there is. A weapon adds only part of its damage in a monster's hands, since
 * their hits already grow with the player.
 */
public final class Arms {
    /** What a monster may be holding and still get something better: nothing, or one of these. */
    private static final TagKey<Item> PLAIN = TagKey.create(Registries.ITEM, Grudge.id("plain_weapons"));
    private static final TagKey<EntityType<?>> NEVER = TagKey.create(Registries.ENTITY_TYPE, Grudge.id("never_armed"));
    private static final ResourceLocation SHARE = Grudge.id("weapon_share");
    /** On monsters that this armed: the tier of what they carry. */
    private static final String TIER = Grudge.MOD_ID + ":arms_tier";
    /** How many of the skeletons that get something put their bow away for a blade. */
    private static final double SKELETONS_WITH_BLADES = 0.25;
    private static final double ARROW_PER_TIER = 0.1;

    private Arms() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) ->
                event.addListener(new ArmsData.Loader(event.getRegistryAccess())));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Arms::onJoin);
    }

    /** Whether it can hold and use a weapon. */
    public static boolean hasHands(Mob mob) {
        return mob instanceof Zombie || mob instanceof AbstractSkeleton || mob instanceof AbstractIllager
                || mob instanceof AbstractPiglin;
    }

    /** Whether it holds nothing of its own that it should keep. */
    public static boolean wantsBetter(Mob mob) {
        ItemStack held = mob.getMainHandItem();
        // illagers without a weapon cast spells
        return held.isEmpty() && !(mob instanceof AbstractIllager) || held.is(PLAIN) && !held.isEnchanted();
    }

    /** The best that fits this strength, or empty when the data has nothing. */
    public static ItemStack best(ServerLevel level, double strength, boolean bow, RandomSource random) {
        return ArmsData.pick(level, strength, bow, random, 0.0);
    }

    /** Puts it in the monster's hand and holds its damage to a weapon's share. */
    public static void give(Mob mob, ItemStack weapon, float dropChance) {
        mob.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        mob.setDropChance(EquipmentSlot.MAINHAND, dropChance);
        share(mob, weapon);
    }

    /** Only the share: for a weapon that is already in its hand. An empty stack takes the share away. */
    public static void share(Mob mob, ItemStack weapon) {
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack == null) {
            return;
        }
        attack.removeModifier(SHARE);
        double held = ArmsMath.held(damage(weapon), GrudgeConfig.ARMS_DAMAGE_SHARE.get());
        if (held < 0.0) {
            attack.addPermanentModifier(new AttributeModifier(SHARE, held, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static double damage(ItemStack weapon) {
        double sum = 0.0;
        for (ItemAttributeModifiers.Entry entry : weapon.getAttributeModifiers().modifiers()) {
            if (entry.attribute().equals(Attributes.ATTACK_DAMAGE)
                    && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE
                    && (entry.slot() == EquipmentSlotGroup.MAINHAND || entry.slot() == EquipmentSlotGroup.HAND
                            || entry.slot() == EquipmentSlotGroup.ANY)) {
                sum += entry.modifier().amount();
            }
        }
        return sum;
    }

    private static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event.getEntity() instanceof AbstractArrow arrow) {
            if (!event.loadedFromDisk() && arrow.getOwner() instanceof Mob archer && !NemesisSystem.isNemesis(archer)
                    && !BowGoal.shootsWithIt(archer)) {
                // a skeleton's own way of shooting doesn't know its bow
                arrow.setBaseDamage(arrow.getBaseDamage() * (1.0 + ARROW_PER_TIER * tier(archer)));
            }
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || !hasHands(mob) || NemesisSystem.isNemesis(mob)) {
            return;
        }
        if (!event.loadedFromDisk()) {
            arm(level, mob);
        }
        BowGoal.teach(mob);
    }

    private static void arm(ServerLevel level, Mob mob) {
        MobSpawnType how = mob.getSpawnType();
        if (!GrudgeConfig.ARMS.get()
                || mob.getType().is(NEVER)
                || Grudge.isBoss(mob)
                || mob.getPersistentData().contains(TIER)
                || how == null
                || how == MobSpawnType.SPAWNER
                || how == MobSpawnType.CONVERSION
                || !wantsBetter(mob)) {
            return;
        }
        double strength = Strength.near(level, mob.position());
        RandomSource random = mob.getRandom();
        if (strength < 0.0
                || random.nextDouble()
                        >= ArmsMath.chance(strength, GrudgeConfig.ARMS_LEAST.get(), GrudgeConfig.ARMS_MOST.get())) {
            return;
        }
        ItemStack weapon = ArmsData.pick(level, strength, wantsBow(mob, random), random, random.nextDouble());
        if (weapon.isEmpty()) {
            return;
        }
        give(mob, weapon, Invasions.isInvader(mob) ? 0.0F : GrudgeConfig.ARMS_DROP.get().floatValue());
        mob.getPersistentData().putInt(TIER, Math.max(1, ArmsData.tier(strength)));
        if (mob instanceof AbstractSkeleton skeleton) {
            skeleton.reassessWeaponGoal();
        }
    }

    private static boolean wantsBow(Mob mob, RandomSource random) {
        if (mob instanceof AbstractSkeleton) {
            // wither skeletons and the like come with a blade and keep to it
            return mob.getMainHandItem().getItem() instanceof BowItem && random.nextDouble() >= SKELETONS_WITH_BLADES;
        }
        return mob instanceof Zombie && !(mob instanceof Drowned) && !(mob instanceof ZombifiedPiglin) && !mob.isBaby()
                && random.nextDouble() < GrudgeConfig.ARMS_ARCHERS.get();
    }

    /** The tier of what this armed it with, 0 for a monster it left alone. */
    public static int tier(Mob mob) {
        return mob.getPersistentData().getInt(TIER);
    }
}
