package com.hollingsworth.arsnouveau.api.spell;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public class SpellStats {
    public double getAmpMultiplier() {
        throw new AssertionError();
    }

    public double getDamageModifier() {
        throw new AssertionError();
    }

    public List<ItemStack> getModifierItems() {
        throw new AssertionError();
    }

    public static class Builder {
        public Builder setItems(List<ItemStack> items) {
            return this;
        }

        public SpellStats build() {
            throw new AssertionError();
        }

        public Builder setAugments(List<AbstractAugment> augments) {
            return this;
        }

        public Builder addItemsFromEntity(LivingEntity entity) {
            return this;
        }

        public SpellStats build(AbstractSpellPart part, HitResult hit, Level level, LivingEntity caster, SpellContext context) {
            throw new AssertionError();
        }
    }
}
