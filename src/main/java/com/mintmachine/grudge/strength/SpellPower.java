package com.mintmachine.grudge.strength;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.hollingsworth.arsnouveau.api.perk.PerkAttributes;
import com.hollingsworth.arsnouveau.api.registry.SpellCasterRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.api.spell.AbstractEffect;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.api.util.ManaUtil;
import com.hollingsworth.arsnouveau.common.items.SpellParchment;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectDelay;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Damage a second of Ars Nouveau spells, add-on glyphs included: every damaging glyph keeps its damage and its bonus
 * per Amplify in the same two settings. The best spell in the book (or other casting item) counts, with the player's
 * own bonuses, and only as often as their mana allows. Only loaded when Ars Nouveau is installed.
 */
final class SpellPower {
    /** What all of a player's spells share, looked up once each time the player is scored. */
    private record Mage(List<ItemStack> worn, double mana, double regen, double bonus) {
        static Mage of(ServerPlayer player) {
            return new Mage(List.copyOf(new SpellStats.Builder().addItemsFromEntity(player).build().getModifierItems()),
                    ManaUtil.getMaxMana(player), ManaUtil.getManaRegen(player),
                    player.getAttributes().hasAttribute(PerkAttributes.SPELL_DAMAGE_BONUS)
                            ? player.getAttributeValue(PerkAttributes.SPELL_DAMAGE_BONUS) : 0.0);
        }
    }

    private static Mage mage;

    private SpellPower() {
    }

    /** Call before scoring a player. */
    static void start() {
        mage = null;
    }

    static double dps(ServerPlayer player, ItemStack stack) {
        AbstractCaster<?> caster = SpellCasterRegistry.from(stack);
        if (caster == null || stack.getItem() instanceof SpellParchment) {
            return 0.0;
        }
        double best = 0.0;
        Set<List<AbstractSpellPart>> seen = new HashSet<>();
        for (int slot = 0; slot < caster.getMaxSlots(); slot++) {
            Spell spell = caster.getSpell(slot);
            if (spell != null && spell.isValid() && seen.add(spell.unsafeList())) {
                best = Math.max(best, dps(player, stack, spell));
            }
        }
        return best;
    }

    private static double dps(ServerPlayer player, ItemStack stack, Spell spell) {
        List<AbstractSpellPart> parts = spell.unsafeList();
        SpellContext context = null;
        double strongest = 0.0;
        double all = 0.0;
        double hit = 0.0;
        for (int i = 0; i < parts.size(); i++) {
            AbstractSpellPart part = parts.get(i);
            if (part instanceof EffectDelay) {
                // what comes after a delay lands as a hit of its own; without one only the strongest counts
                all += hit;
                hit = 0.0;
            } else if (part instanceof AbstractEffect effect && effect.DAMAGE != null) {
                if (context == null) {
                    context = SpellContext.fromEntity(spell, player, stack);
                    if (mage == null) {
                        mage = Mage.of(player);
                    }
                }
                hit = Math.max(hit, damage(player, spell, i, effect, context));
                strongest = Math.max(strongest, hit);
            }
        }
        all += hit;
        if (strongest <= 0.0) {
            return 0.0;
        }
        return PowerMath.spellDps(strongest, all, new SpellResolver(context).getResolveCost(), mage.mana(),
                mage.regen());
    }

    private static double damage(
            ServerPlayer player, Spell spell, int index, AbstractEffect effect, SpellContext context) {
        SpellStats stats = new SpellStats.Builder().setAugments(spell.getAugments(index, player)).setItems(mage.worn())
                .build(effect, null, player.level(), player, context);
        double amplify = effect.AMP_VALUE == null ? 0.0 : effect.AMP_VALUE.get() * stats.getAmpMultiplier();
        return Math.max(0.0, effect.DAMAGE.get() + amplify + stats.getDamageModifier() + mage.bonus());
    }
}
