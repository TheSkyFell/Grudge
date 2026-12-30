package com.mintmachine.grudge.strength;

import java.util.Optional;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.resource.index.CommonGunIndex;
import com.tacz.guns.resource.pojo.data.gun.BulletData;
import com.tacz.guns.resource.pojo.data.gun.ExplosionData;
import com.tacz.guns.resource.pojo.data.gun.GunData;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.fml.ModList;

/**
 * A player's gear in points: armor and health, enchantments, and the best weapon on the hotbar or in the off hand by
 * its damage a second, guns and spell books included, or what they did in their latest fights if that is more
 * ({@link FightMemory}). No gear is 0.
 */
final class PlayerPower {
    private static final boolean TACZ = ModList.get().isLoaded("tacz");
    private static final boolean ARS = ModList.get().isLoaded("ars_nouveau");

    private PlayerPower() {
    }

    static double total(ServerPlayer player) {
        double defense = PowerMath.defensePoints(player.getAttributeValue(Attributes.ARMOR), player.getMaxHealth(),
                player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        return defense + PowerMath.weaponPoints(bestDps(player)) + enchantments(player) * 2.0;
    }

    private static int enchantments(ServerPlayer player) {
        int count = player.getMainHandItem().getTagEnchantments().size()
                + player.getOffhandItem().getTagEnchantments().size();
        for (ItemStack armor : player.getArmorSlots()) {
            count += armor.getTagEnchantments().size();
        }
        return count;
    }

    /** Damage a second of the best weapon at hand, or what the player's fights have shown if that is more. */
    static double bestDps(ServerPlayer player) {
        if (ARS) {
            SpellPower.start();
        }
        double best = 0.0;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            best = Math.max(best, dps(player, player.getInventory().getItem(slot)));
        }
        return Math.max(FightMemory.dps(player), Math.max(best, dps(player, player.getOffhandItem())));
    }

    private static double dps(ServerPlayer player, ItemStack stack) {
        if (TACZ && !stack.isEmpty()) {
            double gun = Guns.dps(stack);
            if (gun > 0.0) {
                return gun;
            }
        }
        double melee = PowerMath.meleeDps(with(player, stack, Attributes.ATTACK_DAMAGE),
                with(player, stack, Attributes.ATTACK_SPEED));
        return ARS && !stack.isEmpty() ? Math.max(melee, SpellPower.dps(player, stack)) : melee;
    }

    /** The player's value of {@code attribute}, with {@code stack} in the main hand in place of what is there now. */
    private static double with(ServerPlayer player, ItemStack stack, Holder<Attribute> attribute) {
        return player.getAttributeValue(attribute)
                - added(player.getMainHandItem(), attribute)
                + added(stack, attribute);
    }

    private static double added(ItemStack stack, Holder<Attribute> attribute) {
        double sum = 0.0;
        if (!stack.isEmpty()) {
            for (ItemAttributeModifiers.Entry entry : stack.getAttributeModifiers().modifiers()) {
                if (entry.attribute().equals(attribute)
                        && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE
                        && (entry.slot() == EquipmentSlotGroup.MAINHAND || entry.slot() == EquipmentSlotGroup.HAND
                                || entry.slot() == EquipmentSlotGroup.ANY)) {
                    sum += entry.modifier().amount();
                }
            }
        }
        return sum;
    }

    /** Only loaded when TaCZ is installed. */
    private static final class Guns {
        static double dps(ItemStack stack) {
            IGun gun = IGun.getIGunOrNull(stack);
            if (gun == null) {
                return 0.0;
            }
            Optional<CommonGunIndex> index = TimelessAPI.getCommonGunIndex(gun.getGunId(stack));
            if (index.isEmpty()) {
                return 0.0;
            }
            GunData data = index.get().getGunData();
            BulletData bullet = data.getBulletData();
            ExplosionData blast = bullet.getExplosionData();
            double shot = bullet.getDamageAmount() + (blast != null && blast.isExplode() ? blast.getDamage() : 0.0);
            double reload = data.getReloadData() == null || data.getReloadData().getCooldown() == null ? 0.0
                    : data.getReloadData().getCooldown().getEmptyTime();
            return PowerMath.gunDps(shot, data.getAmmoAmount(), data.getRoundsPerMinute(), data.getBoltActionTime(),
                    reload);
        }
    }
}
