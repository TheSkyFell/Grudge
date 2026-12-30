package com.mintmachine.grudge.nemesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.hollingsworth.arsnouveau.api.event.SpellDamageEvent;
import com.hollingsworth.arsnouveau.api.event.SpellResolveEvent;
import com.hollingsworth.arsnouveau.api.registry.GlyphRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.EntitySpellResolver;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.client.particle.ParticleColor;
import com.mintmachine.grudge.GrudgeConfig;
import com.mintmachine.grudge.arms.Arms;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Ars Nouveau's spells, if the mod is there. A spell is kept as the glyphs it's made of, with spaces between them. A
 * nemesis only casts what's on the list in the settings, always as something it throws, and only at players: nothing
 * happens to blocks.
 */
final class Spells {
    private static final boolean THERE = ModList.get().isLoaded("ars_nouveau");
    /** Ticks an effect of its spells lasts at most. */
    private static final int HOLDS = 50;
    private static final int LASTS = 120;

    private Spells() {
    }

    static void register() {
        if (THERE) {
            Ars.register();
        }
    }

    static boolean has(Nemesis nemesis, Mob mob) {
        return THERE && nemesis.level >= GrudgeConfig.NEMESIS_SPELLS_FROM.get()
                && Arms.hasHands(mob) && !mob.isBaby();
    }

    /** What it can cast now: one of its own kind, and what it has taken from its player. */
    static List<String> of(Nemesis nemesis, Mob mob) {
        List<String> spells = new ArrayList<>();
        if (!has(nemesis, mob)) {
            return spells;
        }
        int stolen = nemesis.level - GrudgeConfig.NEMESIS_SPELLS_FROM.get() + 1;
        for (String spell : nemesis.spells) {
            if (spells.size() < Math.min(stolen, Nemesis.MOST_SPELLS) && isAllowed(spell)) {
                spells.add(spell);
            }
        }
        for (String own : new String[] {own(mob), "ars_nouveau:glyph_harm"}) {
            if (isAllowed(own) && spells.stream().noneMatch(spell -> SpellText.kind(spell).equals(own))) {
                spells.add(own);
                break;
            }
        }
        return spells;
    }

    private static String own(Mob mob) {
        String first = mob instanceof Husk || mob instanceof AbstractPiglin || mob instanceof ZombifiedPiglin ? "ignite"
                : mob instanceof Stray ? "freeze"
                : mob instanceof WitherSkeleton ? "wither"
                : mob instanceof AbstractSkeleton ? "gust"
                : mob instanceof Zombie ? "snare" : null;
        String harm = "ars_nouveau:glyph_harm";
        return mob instanceof AbstractIllager
                ? "ars_nouveau:glyph_fangs"
                : first == null ? harm : "ars_nouveau:glyph_" + first + " " + harm;
    }

    private static boolean isAllowed(String spell) {
        for (String glyph : spell.split(" ")) {
            if (!glyph.equals(SpellText.AMPLIFY) && !GrudgeConfig.NEMESIS_SPELLS.get().contains(glyph)) {
                return false;
            }
        }
        return !spell.isEmpty();
    }

    static Component name(String spell) {
        MutableComponent name = Component.empty();
        String[] effects = SpellText.kind(spell).split(" ");
        for (int i = 0; i < effects.length; i++) {
            ResourceLocation id = ResourceLocation.parse(effects[i]);
            name.append(i == 0 ? "" : " + ")
                    .append(Component.translatable(id.getNamespace() + ".glyph_name." + id.getPath()));
        }
        return name;
    }

    /** Red, green and blue for what its hands glow with. */
    static int color(String spell) {
        String first = SpellText.kind(spell).split(" ")[0];
        String glyph = first.substring(first.lastIndexOf('_') + 1);
        return switch (glyph) {
            case "ignite" -> 0xFF7A1E;
            case "freeze", "snap" -> 0x7FD8FF;
            case "snare" -> 0x5FBF4A;
            case "wither", "hex" -> 0x5A3A78;
            case "fangs" -> 0xD9D3C0;
            case "gust", "shear", "launch", "pull", "gravity" -> 0xC8F0E0;
            default -> 0xD04CFF;
        };
    }

    /** Throws it where the monster looks. @return whether it worked */
    static boolean cast(Mob mob, String spell) {
        return THERE && Ars.cast(mob, spell);
    }

    /** Only loaded when Ars Nouveau is installed. */
    private static final class Ars {
        /** Effects a player had just before a spell of a nemesis reached them, with how long they still lasted. */
        private static final Map<Holder<MobEffect>, Integer> BEFORE = new HashMap<>();

        static void register() {
            NeoForge.EVENT_BUS.addListener((SpellDamageEvent.Pre event) -> {
                Hunt hunt = event.caster instanceof Mob mob ? NemesisSystem.hunt(mob) : null;
                if (hunt == null) {
                    return;
                }
                if (!(event.target instanceof ServerPlayer)) {
                    event.setCanceled(true);
                    return;
                }
                // Ars Nouveau puts a player of its own in the place of any monster that casts
                if (event.damageSource.getEntity() != hunt.mob) {
                    event.damageSource = new DamageSource(event.damageSource.typeHolder(), hunt.mob);
                }
                event.damage = (float) hunt.spellDamage(event.damage);
                if (event.damage <= 0.0F) {
                    event.setCanceled(true);
                }
            });
            NeoForge.EVENT_BUS.addListener((SpellResolveEvent.Pre event) -> {
                if (!(event.shooter instanceof Mob mob) || NemesisSystem.hunt(mob) == null) {
                    return;
                }
                if (!(event.rayTraceResult instanceof EntityHitResult hit)
                        || !(hit.getEntity() instanceof ServerPlayer player)) {
                    event.setCanceled(true);
                    return;
                }
                BEFORE.clear();
                player.getActiveEffects().forEach(effect -> BEFORE.put(effect.getEffect(), effect.getDuration()));
            });
            NeoForge.EVENT_BUS.addListener((SpellResolveEvent.Post event) -> {
                if (!(event.rayTraceResult instanceof EntityHitResult hit)) {
                    return;
                }
                if (event.shooter instanceof Mob mob && NemesisSystem.hunt(mob) instanceof Hunt hunt) {
                    if (hit.getEntity() instanceof ServerPlayer player) {
                        shorten(player);
                        hunt.spellLanded(player);
                    }
                } else if (event.shooter instanceof ServerPlayer player
                        && hit.getEntity() instanceof LivingEntity target
                        && NemesisSystem.hunt(target) instanceof Hunt hunt
                        && hunt.nemesis.player.equals(player.getUUID())) {
                    hunt.hitBySpell(version(event.spell), player);
                }
            });
        }

        /** Players' spells hold monsters for a long time: on a player that would be the end of the fight. */
        private static void shorten(ServerPlayer player) {
            for (MobEffectInstance effect : List.copyOf(player.getActiveEffects())) {
                int most = effect.getEffect().value().isBeneficial() ? LASTS
                        : effect.getEffect().getKey().location().getPath().contains("snare") ? HOLDS : LASTS;
                if (effect.getDuration() > most && effect.getDuration() > BEFORE.getOrDefault(effect.getEffect(), 0)) {
                    int left = Math.max(most, BEFORE.getOrDefault(effect.getEffect(), 0));
                    player.removeEffect(effect.getEffect());
                    player.addEffect(new MobEffectInstance(
                            effect.getEffect(),
                            left,
                            effect.getAmplifier(),
                            effect.isAmbient(),
                            effect.isVisible(),
                            effect.showIcon()));
                }
            }
            BEFORE.clear();
        }

        private static String version(Spell spell) {
            List<String> glyphs = new ArrayList<>();
            List<Boolean> augments = new ArrayList<>();
            for (AbstractSpellPart part : spell.unsafeList()) {
                glyphs.add(part.getRegistryName().toString());
                augments.add(part instanceof AbstractAugment);
            }
            return SpellText.version(glyphs, augments, GrudgeConfig.NEMESIS_SPELLS.get());
        }

        static boolean cast(Mob mob, String text) {
            List<AbstractSpellPart> parts = new ArrayList<>();
            parts.add(GlyphRegistry.getSpellPart(
                    ResourceLocation.fromNamespaceAndPath("ars_nouveau", "glyph_projectile")));
            for (String glyph : text.split(" ")) {
                parts.add(GlyphRegistry.getSpellPart(ResourceLocation.parse(glyph)));
            }
            if (parts.contains(null)) {
                // a glyph of an add-on that's gone
                return false;
            }
            int color = color(text);
            Spell spell =
                    new Spell(parts).withColor(new ParticleColor(color >> 16 & 255, color >> 8 & 255, color & 255));
            return new EntitySpellResolver(SpellContext.fromEntity(spell, mob, ItemStack.EMPTY))
                    .onCast(ItemStack.EMPTY, mob.level());
        }
    }
}
