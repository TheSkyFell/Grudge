package com.mintmachine.grudge.nemesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mintmachine.grudge.arms.Arms;
import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;
import com.mintmachine.grudge.invasion.InvasionPlace;
import com.mintmachine.grudge.invasion.Invasions;
import com.mintmachine.grudge.strength.FightMemory;
import com.mintmachine.grudge.strength.Strength;

import net.minecraft.Util;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.Holder;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A monster that kills a player becomes their nemesis. It leaves, and comes back for them later, stronger each time it
 * wins, with an answer to the way they fought when it last saw them ({@link CombatStyle}): it takes less damage from
 * that style, and closes in on archers and mages, shoves off those who crowd it, scatters pets and breaks shields. It
 * only knows what it saw, so a player who changes their style has the better of it, until the next time.
 */
public final class NemesisSystem {
    private static final String TAG = Grudge.MOD_ID + ":nemesis";
    private static final ResourceLocation MODIFIER = Grudge.id("nemesis");
    private static final TagKey<EntityType<?>> NEVER =
            TagKey.create(Registries.ENTITY_TYPE, Grudge.id("never_nemesis"));
    /** Hunts now, by player. */
    private static final Map<UUID, Hunt> HUNTS = new ConcurrentHashMap<>();
    /** Monsters that just made their kill and are about to leave, with the tick they do. */
    private static final Map<Mob, Integer> LEAVING = new ConcurrentHashMap<>();

    private NemesisSystem() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, NemesisSystem::onDeath);
        NeoForge.EVENT_BUS.addListener(NemesisSystem::onTick);
        NeoForge.EVENT_BUS.addListener(NemesisSystem::onIncoming);
        // its fangs bite a moment after the spell, straight through armor: the spell's limit holds for them too
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingIncomingDamageEvent event) -> {
            if (event.getSource().getDirectEntity() instanceof EvokerFangs fangs
                    && fangs.getOwner() != null && hunt(fangs.getOwner()) instanceof Hunt hunt) {
                double bite = event.getEntity() instanceof ServerPlayer ? hunt.spellDamage(event.getAmount()) : 0.0;
                if (bite > 0.0) {
                    event.setAmount((float) bite);
                } else {
                    event.setCanceled(true);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(NemesisSystem::onDamage);
        NeoForge.EVENT_BUS.addListener(NemesisSystem::onBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (CriticalHitEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)
                    && event.getTarget() instanceof Enemy) {
                StyleMemory.blow(player, event.isCriticalHit());
                Hunt hunt = hunt(event.getTarget());
                if (hunt != null && hunt.nemesis.bracesForJumps()) {
                    event.setCriticalHit(false);
                }
            }
        });
        Habits.register();
        Tracks.register();
        Spells.register();
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            // a copy, or one left behind by a restart: the real one is kept with the world, not as a mob
            if (!event.getLevel().isClientSide() && isNemesis(event.getEntity()) && !isHunting(event.getEntity())) {
                event.setCanceled(true);
            }
            if (!event.getLevel().isClientSide() && !event.loadedFromDisk()
                    && event.getEntity() instanceof Projectile shot
                    && shot.getOwner() instanceof Mob mob && hunt(mob) instanceof Hunt hunt
                    && mob.level().getPlayerByUUID(hunt.nemesis.player) instanceof ServerPlayer player) {
                hunt.aim(shot, player);
            }
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getEntity() instanceof Mob mob && isHunting(mob) && !mob.isDeadOrDying()) {
                Hunt hunt = HUNTS.get(player(mob));
                ServerPlayer player = hunt.level().getServer().getPlayerList().getPlayer(hunt.nemesis.player);
                leave(hunt, player, false);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingConversionEvent.Pre event) -> {
            if (isNemesis(event.getEntity())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Hunt hunt = HUNTS.get(event.getEntity().getUUID());
            if (hunt != null) {
                leave(hunt, (ServerPlayer) event.getEntity(), true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            for (Hunt hunt : List.copyOf(HUNTS.values())) {
                leave(hunt, event.getServer().getPlayerList().getPlayer(hunt.nemesis.player), true);
            }
            LEAVING.keySet().forEach(Entity::discard);
            LEAVING.clear();
        });
    }

    public static boolean isNemesis(Entity entity) {
        return entity.getPersistentData().hasUUID(TAG);
    }

    private static UUID player(Entity nemesis) {
        return nemesis.getPersistentData().getUUID(TAG);
    }

    private static boolean isHunting(Entity entity) {
        Hunt hunt = isNemesis(entity) ? HUNTS.get(player(entity)) : null;
        return hunt != null && hunt.mob == entity;
    }

    static Hunt hunt(Entity entity) {
        return isHunting(entity) ? HUNTS.get(player(entity)) : null;
    }

    private static long played(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
    }

    // ---- how a player fights

    private static void onDamage(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || event.getNewDamage() <= 0.0F) {
            return;
        }
        if (target instanceof ServerPlayer player) {
            if (event.getSource().getEntity() instanceof Enemy) {
                StyleMemory.hit(player, false);
                Tracks.fighting(player);
                Hunt hunt = hunt(event.getSource().getEntity());
                if (hunt != null) {
                    hunt.hitsLanded++;
                }
            }
            return;
        }
        if (!(target instanceof Enemy) && !Grudge.isBoss(target)) {
            return;
        }
        CombatStyle style = CombatStyle.of(event.getSource());
        ServerPlayer player = style == null ? null : FightMemory.attacker(event.getSource().getEntity());
        if (player != null) {
            StyleMemory.add(player, style, Math.min(event.getNewDamage(), target.getMaxHealth()));
            Tracks.fighting(player);
            Hunt hunt = hunt(target);
            if (hunt != null && player.getUUID().equals(hunt.nemesis.player)) {
                hunt.hurt(event.getSource(), style, event.getNewDamage(), player);
            }
            if (style == CombatStyle.MELEE) {
                Habits.blow(player, target);
            }
        } else if (style == null && hunt(target) instanceof Hunt hunt
                && target.level().getPlayerByUUID(hunt.nemesis.player) instanceof ServerPlayer hunted) {
            hunt.hurt(event.getSource(), null, event.getNewDamage(), hunted);
        }
    }

    private static void onBlock(LivingShieldBlockEvent event) {
        if (!event.getBlocked() || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getDamageSource().getEntity() instanceof Enemy)) {
            return;
        }
        StyleMemory.hit(player, true);
        Hunt hunt = hunt(event.getDamageSource().getEntity());
        if (hunt != null) {
            hunt.hitsLanded++;
            if (hunt.nemesis.breaksShields()) {
                player.disableShield();
            }
        }
    }

    private static void onIncoming(LivingIncomingDamageEvent event) {
        Hunt from = event.getSource().getEntity() == null ? null : hunt(event.getSource().getEntity());
        if (from != null && from.spares()) {
            event.setCanceled(true);
            return;
        }
        Hunt hunt = hunt(event.getEntity());
        if (hunt == null) {
            if (LEAVING.containsKey(event.getEntity())) {
                event.setCanceled(true);
            }
            return;
        }
        if (hunt.spares()) {
            // only its player can start this fight: not their pets or machines, and not a friend
            if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                    || !player.getUUID().equals(hunt.nemesis.player)
                    || event.getAmount() <= 0.0F) {
                event.setCanceled(true);
                return;
            }
            hunt.provoke(player);
        } else if (event.getAmount() > 0.0F
                && hunt.dodges(
                        event.getSource(),
                        event.getEntity().level().getPlayerByUUID(hunt.nemesis.player) instanceof ServerPlayer player
                                ? player
                                : null)) {
            event.setCanceled(true);
            return;
        }
        CombatStyle style = CombatStyle.of(event.getSource());
        // it has learned to watch its step: falls do nothing, traps and machines half
        double through = style != null ? hunt.nemesis.through(style)
                : event.getSource().is(DamageTypeTags.IS_FALL) ? 0.0
                : event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? 1.0 : 0.5;
        if (through <= 0.0) {
            event.setCanceled(true);
        } else {
            event.setAmount((float) (event.getAmount() * through));
        }
    }

    // ---- kills

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        Hunt beaten = hunt(event.getEntity());
        if (beaten != null) {
            beaten.beaten();
            beaten(beaten, event);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        Hunt hunt = HUNTS.get(player.getUUID());
        if (hunt != null) {
            // the fire or the fall it brought them counts too
            if (event.getSource().getEntity() == hunt.mob
                    || event.getSource().getEntity() == null && player.getKillCredit() == hunt.mob) {
                won(hunt, player);
            } else {
                leave(hunt, player, true);
            }
            return;
        }
        if (GrudgeConfig.NEMESIS.get() && event.getSource().getEntity() instanceof Mob killer && suits(killer)) {
            NemesisData data = NemesisData.get(player.server);
            long played = played(player);
            if (!data.nemeses.containsKey(player.getUUID())
                    && played >= GrudgeConfig.NEMESIS_FIRST_MINUTES.get() * 1200L
                    && played >= data.restUntil.getOrDefault(player.getUUID(), 0L)) {
                rise(data, player, killer);
            }
        }
    }

    /** Whether this kind of monster can become one: it walks, it fights, and it isn't a boss. */
    private static boolean suits(Mob mob) {
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        return mob instanceof Enemy
                && mob instanceof PathfinderMob
                && mob.isAlive()
                && !Grudge.isBoss(mob)
                && !mob.getType().is(NEVER)
                && !isNemesis(mob)
                && mob.getAttributeBaseValue(Attributes.MAX_HEALTH) <= 200.0
                && (mob instanceof RangedAttackMob || attack != null && attack.getBaseValue() > 0.0);
    }

    private static void rise(NemesisData data, ServerPlayer player, Mob killer) {
        Nemesis nemesis = new Nemesis(player.getUUID(), BuiltInRegistries.ENTITY_TYPE.getKey(killer.getType()),
                body(killer), Nemesis.pickName(killer.getRandom()), 1);
        nemesis.learn(player);
        nemesis.returns = nextVisit(player, 1.0);
        data.nemeses.put(player.getUUID(), nemesis);
        data.setDirty();
        killer.setCustomName(nemesis.fullName());
        killer.setCustomNameVisible(true);
        killer.setTarget(null);
        killer.setNoAi(true);
        LEAVING.put(killer, player.server.getTickCount() + 60);
        player.sendSystemMessage(Component.translatable("grudge.nemesis.rises", nemesis.fullName()));
    }

    /** What the monster is, without where it is, how it's doing and what this mod did to it. */
    private static CompoundTag body(Mob mob) {
        if (Arms.tier(mob) > 0) {
            // it gets a new one that fits its player each time it comes
            boolean archer = mob instanceof AbstractSkeleton && mob.getMainHandItem().getItem() instanceof BowItem;
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(archer ? Items.BOW : Items.IRON_SWORD));
            Arms.share(mob, ItemStack.EMPTY);
        }
        CompoundTag body = mob.saveWithoutId(new CompoundTag());
        for (String key : new String[] {"UUID", "Pos", "Motion", "Rotation", "Passengers", "leash", "Leash", "HurtTime",
                "DeathTime", "HurtByTimestamp", "Fire", "FallDistance", "active_effects", "Brain", "Health", "Glowing",
                "NoAI", "CustomName", "CustomNameVisible", "AngryAt", "AngerTime"}) {
            body.remove(key);
        }
        if (body.contains("NeoForgeData")) {
            CompoundTag extra = body.getCompound("NeoForgeData");
            List.copyOf(extra.getAllKeys()).stream()
                    .filter(key -> key.startsWith(Grudge.MOD_ID + ":"))
                    .forEach(extra::remove);
        }
        return body;
    }

    private static long nextVisit(ServerPlayer player, double share) {
        int min = GrudgeConfig.NEMESIS_RETURN_MIN.get();
        int max = Math.max(min, GrudgeConfig.NEMESIS_RETURN_MAX.get());
        return played(player) + (long) ((min + player.getRandom().nextInt(max - min + 1)) * 1200L * share);
    }

    private static void won(Hunt hunt, ServerPlayer player) {
        Nemesis nemesis = hunt.nemesis;
        nemesis.level = Math.min(GrudgeConfig.NEMESIS_MAX_LEVEL.get(), nemesis.level + 1);
        nemesis.kills++;
        nemesis.ending = Nemesis.Ending.WON;
        nemesis.mark(hunt.scar());
        nemesis.learn(player);
        nemesis.take(hunt.seenSpells());
        nemesis.returns = nextVisit(player, 1.0);
        HUNTS.remove(player.getUUID());
        hunt.end(true);
        NemesisData.get(player.server).setDirty();
        player.sendSystemMessage(
                Component.translatable("grudge.nemesis.wins", nemesis.fullName(), roman(nemesis.level)));
        Talk.say(nemesis, player, Talk.WINS);
    }

    private static void leave(Hunt hunt, ServerPlayer player, boolean vanish) {
        HUNTS.remove(hunt.nemesis.player);
        hunt.end(vanish);
        if (player != null) {
            Nemesis nemesis = hunt.nemesis;
            nemesis.learn(player);
            nemesis.take(hunt.seenSpells());
            nemesis.ending = hunt.ending();
            nemesis.returns = nemesis.ending == Nemesis.Ending.COULD_NOT_REACH
                    ? played(player) + GrudgeConfig.NEMESIS_SHUT_OUT_MINUTES.get() * 1200L
                    : nextVisit(player, nemesis.ending == Nemesis.Ending.TAUNTED ? 1.0 : 0.5);
            nemesis.mark(hunt.scar());
            if (nemesis.ending == Nemesis.Ending.PLAYER_FLED) {
                nemesis.escapes++;
            }
            boolean taunted = nemesis.ending == Nemesis.Ending.TAUNTED;
            if (!taunted) {
                Talk.say(nemesis, player, nemesis.ending == Nemesis.Ending.PLAYER_FLED ? Talk.LOST_YOU
                        : nemesis.ending == Nemesis.Ending.COULD_NOT_REACH ? Talk.CANNOT_REACH : Talk.HAD_ENOUGH);
            }
            player.sendSystemMessage(Component.translatable(
                            taunted ? "grudge.nemesis.leaves_bored" : "grudge.nemesis.leaves", hunt.nemesis.fullName())
                    .withStyle(ChatFormatting.GRAY));
        }
        NemesisData.get(hunt.level().getServer()).setDirty();
    }

    private static void beaten(Hunt hunt, LivingDeathEvent event) {
        Nemesis nemesis = hunt.nemesis;
        MinecraftServer server = hunt.level().getServer();
        HUNTS.remove(nemesis.player);
        hunt.end(false);
        NemesisData data = NemesisData.get(server);
        data.nemeses.remove(nemesis.player);
        ServerPlayer player = server.getPlayerList().getPlayer(nemesis.player);
        if (player != null) {
            Talk.say(nemesis, player, Talk.DIES);
            data.restUntil.put(nemesis.player, played(player) + GrudgeConfig.NEMESIS_REST_MINUTES.get() * 1200L);
            server.getPlayerList()
                    .broadcastSystemMessage(
                            Component.translatable(
                                            "grudge.nemesis.beaten",
                                            player.getDisplayName(),
                                            nemesis.fullName(),
                                            roman(nemesis.level))
                                    .withStyle(ChatFormatting.GOLD),
                            false);
        }
        data.setDirty();
        ResourceKey<LootTable> table =
                ResourceKey.create(Registries.LOOT_TABLE, Grudge.id("nemesis/level_" + nemesis.level));
        LootParams params = new LootParams.Builder(hunt.level()).withParameter(LootContextParams.THIS_ENTITY, hunt.mob)
                .withParameter(LootContextParams.ORIGIN, hunt.mob.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, event.getSource()).create(LootContextParamSets.ENTITY);
        server.reloadableRegistries().getLootTable(table).getRandomItems(params).forEach(hunt.mob::spawnAtLocation);
        ExperienceOrb.award(hunt.level(), hunt.mob.position(), 40 * nemesis.level);
    }

    private static String roman(int level) {
        return new String[] {"I", "II", "III", "IV", "V"}[Math.clamp(level, 1, 5) - 1];
    }

    // ---- visits

    private static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        LEAVING.entrySet().removeIf(entry -> {
            if (server.getTickCount() >= entry.getValue()) {
                Hunt.vanish(entry.getKey());
                return true;
            }
            return false;
        });
        for (Hunt hunt : List.copyOf(HUNTS.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(hunt.nemesis.player);
            if (player == null || hunt.tick(player)) {
                leave(hunt, player, true);
            }
        }
        if (server.getTickCount() % 20 == 0 && GrudgeConfig.NEMESIS.get()) {
            NemesisData data = NemesisData.get(server);
            if (!data.nemeses.isEmpty()) {
                for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
                    Nemesis nemesis = data.nemeses.get(player.getUUID());
                    if (nemesis != null && !HUNTS.containsKey(player.getUUID()) && played(player) >= nemesis.returns
                            && notNow(player) == null) {
                        come(nemesis, player);
                    }
                }
            }
        }
    }

    /** Why it doesn't come to this player now, or null. */
    private static String notNow(ServerPlayer player) {
        if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
            return "not playing in survival";
        }
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) {
            return "peaceful";
        }
        if (player.getHealth() < player.getMaxHealth() * 0.7F) {
            return "hurt";
        }
        if (!player.onGround() || player.isPassenger() || player.isInWater()) {
            return "not on the ground";
        }
        if (Util.getMillis() - player.getLastActionTime() > 60_000L) {
            return "away from the keyboard";
        }
        if (GrudgeConfig.NEMESIS_CLAIMS_SAFE.get() && InvasionPlace.claimed(player)) {
            return "in a claim";
        }
        if (Invasions.active(player)) {
            return "in an invasion";
        }
        if (!player.level()
                .getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(48.0), Grudge::isBoss)
                .isEmpty()) {
            return "near a boss";
        }
        return null;
    }

    private static boolean come(Nemesis nemesis, ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!(BuiltInRegistries.ENTITY_TYPE.get(nemesis.type).create(level) instanceof Mob mob)
                || !BuiltInRegistries.ENTITY_TYPE.containsKey(nemesis.type)) {
            return false;
        }
        mob.load(nemesis.body.copy());
        mob.setUUID(UUID.randomUUID());
        double strength = Strength.refresh(player);
        boolean spares = !Strength.readyToFight(player);
        arm(nemesis, mob, strength);
        Weapons.upgrade(mob, nemesis, strength);
        if (!place(mob, player, spares ? 10.0 : 18.0, spares ? 6.0 : 14.0)) {
            Grudge.LOG.debug(
                    "No way to {} for their nemesis {} ({})", player.getScoreboardName(), nemesis.name, nemesis.type);
            mob.discard();
            return false;
        }
        mob.getPersistentData().putUUID(TAG, nemesis.player);
        mob.setCustomName(nemesis.fullName());
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
        mob.setCanPickUpLoot(false);
        Scars.show(mob, nemesis.scars);
        Hunt hunt = new Hunt(nemesis, mob, strength, spares);
        HUNTS.put(nemesis.player, hunt);
        if (!level.addFreshEntity(mob)) {
            Grudge.LOG.debug("{}'s nemesis {} ({}) wasn't let into the world", player.getScoreboardName(), nemesis.name,
                    nemesis.type);
            HUNTS.remove(nemesis.player);
            return false;
        }
        mob.setNoAi(true);
        mob.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 32.0F, 0.7F);
        player.sendSystemMessage(
                Component.translatable("grudge.nemesis.returns", nemesis.fullName(), roman(nemesis.level)));
        if (spares) {
            player.sendSystemMessage(Component.translatable("grudge.nemesis.spares").withStyle(ChatFormatting.GRAY));
            return true;
        }
        List<Component> knows = knows(nemesis);
        if (!knows.isEmpty()) {
            player.sendSystemMessage(Component.translatable("grudge.page.knows",
                    ComponentUtils.formatList(knows, Component.literal(", "))).withStyle(ChatFormatting.GRAY));
        }
        List<Component> casts = Spells.of(nemesis, mob).stream().map(Spells::name).toList();
        if (!casts.isEmpty()) {
            player.sendSystemMessage(Component.translatable("grudge.page.casts",
                    ComponentUtils.formatList(casts, Component.literal(", "))).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    private static void arm(Nemesis nemesis, Mob mob, double strength) {
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            for (AttributeModifier modifier : List.copyOf(health.getModifiers())) {
                health.removeModifier(modifier.id());
            }
            double wanted =
                    Math.min(1024.0, StyleMath.health(nemesis.level, strength) * GrudgeConfig.NEMESIS_HEALTH.get());
            health.addPermanentModifier(new AttributeModifier(MODIFIER, Math.max(0.0, wanted - health.getBaseValue()),
                    AttributeModifier.Operation.ADD_VALUE));
        }
        boolean chases = nemesis.knows(CombatStyle.RANGED) || nemesis.knows(CombatStyle.MAGIC);
        modify(mob, Attributes.ATTACK_DAMAGE, 0.1 * nemesis.level, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modify(mob, Attributes.MOVEMENT_SPEED, chases ? 0.35 : 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modify(mob, Attributes.KNOCKBACK_RESISTANCE, 0.2 + 0.1 * nemesis.level, AttributeModifier.Operation.ADD_VALUE);
        AttributeInstance sight = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (sight != null) {
            sight.setBaseValue(Math.max(64.0, sight.getBaseValue()));
        }
        mob.setHealth(mob.getMaxHealth());
    }

    private static void modify(Mob mob, Holder<Attribute> attribute, double amount,
            AttributeModifier.Operation how) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.addOrReplacePermanentModifier(new AttributeModifier(MODIFIER, amount, how));
        }
    }

    /**
     * Puts it at least so far away, and at most {@code spread} more, on ground from which it can walk to the player.
     */
    private static boolean place(Mob mob, ServerPlayer player, double least, double spread) {
        ServerLevel level = player.serverLevel();
        int paths = 0;
        for (int attempt = 0; attempt < 24 && paths < 3; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0;
            double distance = least + level.random.nextDouble() * spread;
            int x = player.getBlockX() + (int) Math.round(Math.cos(angle) * distance);
            int z = player.getBlockZ() + (int) Math.round(Math.sin(angle) * distance);
            if (!level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
                continue;
            }
            BlockPos pos = floor(level, mob, x, player.getBlockY(), z);
            if (pos == null) {
                continue;
            }
            mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
            mob.setOnGround(true);
            paths++;
            Path path = mob.getNavigation().createPath(player, 1);
            if (Hunt.reaches(path, player)) {
                mob.getNavigation().stop();
                return true;
            }
        }
        return false;
    }

    private static BlockPos floor(ServerLevel level, Mob mob, int x, int y, int z) {
        for (int step = 0; step <= 20; step++) {
            BlockPos pos = new BlockPos(x, y + (step % 2 == 0 ? step / 2 : -(step + 1) / 2), z);
            BlockPos below = pos.below();
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                    && level.getFluidState(pos).isEmpty()
                    && level.noCollision(mob.getType().getSpawnAABB(x + 0.5, pos.getY(), z + 0.5))) {
                return pos;
            }
        }
        return null;
    }

    // ---- for the command and the tests

    /** What a player may know about their own nemesis. */
    public static Component page(ServerPlayer player) {
        Nemesis nemesis = NemesisData.get(player.server).nemeses.get(player.getUUID());
        MutableComponent page = Component.empty();
        if (nemesis == null) {
            page.append(Component.translatable("grudge.page.none"));
        } else {
            page.append(Component.translatable("grudge.page.name", nemesis.fullName(), roman(nemesis.level),
                    BuiltInRegistries.ENTITY_TYPE.get(nemesis.type).getDescription()));
            line(page, Component.translatable(nemesis.kills == 1 ? "grudge.page.killed_once" : "grudge.page.killed",
                    nemesis.kills));
            if (nemesis.escapes > 0) {
                line(
                        page,
                        Component.translatable(
                                nemesis.escapes == 1 ? "grudge.page.escaped_once" : "grudge.page.escaped",
                                nemesis.escapes));
            }
            List<Component> knows = knows(nemesis);
            line(
                    page,
                    knows.isEmpty()
                            ? Component.translatable("grudge.page.knows_nothing")
                            : Component.translatable(
                                    "grudge.page.knows", ComponentUtils.formatList(knows, Component.literal(", "))));
            if (!nemesis.spells.isEmpty()) {
                line(page, Component.translatable("grudge.page.stole", ComponentUtils.formatList(
                        nemesis.spells.stream().map(Spells::name).toList(), Component.literal(", "))));
            }
            if (nemesis.level >= GrudgeConfig.NEMESIS_MOVES_FROM.get()) {
                line(page, Component.translatable("grudge.page.moves"));
            }
            List<Component> scars = new ArrayList<>();
            for (Scar scar : Scar.values()) {
                if ((nemesis.scars & scar.bit()) != 0) {
                    scars.add(Component.translatable("grudge.page.scar." + scar.key()));
                }
            }
            if (!scars.isEmpty()) {
                line(page, Component.translatable("grudge.page.scars",
                        ComponentUtils.formatList(scars, Component.literal(", "))));
            }
            if (!Strength.readyToFight(player)) {
                line(page, Component.translatable("grudge.page.spares"));
            }
            long minutes = (nemesis.returns - played(player)) / 1200L;
            line(page, Component.translatable("grudge.page.when." + (HUNTS.containsKey(player.getUUID()) ? "here"
                    : minutes > 20 ? "later" : minutes > 5 ? "soon" : "now")));
        }
        double[] damage = StyleMemory.damage(player);
        double sum = 0.0;
        for (double part : damage) {
            sum += part;
        }
        if (sum >= StyleMath.ENOUGH) {
            List<Component> styles = new ArrayList<>();
            for (CombatStyle style : CombatStyle.values()) {
                long percent = Math.round(damage[style.ordinal()] / sum * 100.0);
                if (percent > 0) {
                    styles.add(Component.translatable("grudge.page.style." + style.key(), percent));
                }
            }
            line(page, Component.translatable("grudge.page.you",
                    ComponentUtils.formatList(styles, Component.literal(", "))));
        }
        return page;
    }

    private static List<Component> knows(Nemesis nemesis) {
        List<Component> knows = new ArrayList<>();
        for (CombatStyle style : CombatStyle.values()) {
            if (nemesis.knows(style)) {
                knows.add(Component.translatable("grudge.page.knows." + style.key()));
            }
        }
        if (nemesis.breaksShields()) {
            knows.add(Component.translatable("grudge.page.knows.shield"));
        }
        if (nemesis.bracesForJumps()) {
            knows.add(Component.translatable("grudge.page.knows.jumps"));
        }
        if (nemesis.chasesRunners()) {
            knows.add(Component.translatable("grudge.page.knows.runs"));
        }
        if (nemesis.knowsTurns()) {
            knows.add(Component.translatable("grudge.page.knows.turns"));
        }
        if (nemesis.predicts() && nemesis.dodgesAt > 0.0) {
            knows.add(Component.translatable("grudge.page.knows.dodges"));
        }
        if (nemesis.predicts() && nemesis.eatsAt > 0.0) {
            knows.add(Component.translatable("grudge.page.knows.meals"));
        }
        return knows;
    }

    private static void line(MutableComponent page, MutableComponent text) {
        page.append("\n").append(text.withStyle(ChatFormatting.GRAY));
    }

    public static Component describe(ServerPlayer player) {
        Nemesis nemesis = NemesisData.get(player.server).nemeses.get(player.getUUID());
        double[] damage = StyleMemory.damage(player);
        StringBuilder style = new StringBuilder();
        for (CombatStyle each : CombatStyle.values()) {
            style.append(style.isEmpty() ? "" : ", ")
                    .append(each.key())
                    .append(' ')
                    .append(Math.round(damage[each.ordinal()]));
        }
        MutableComponent text =
                Component.translatable("grudge.command.style", player.getDisplayName(), style.toString());
        if (nemesis == null) {
            return text.append("\n").append(Component.translatable("grudge.command.no_nemesis"));
        }
        text.append(String.format(
                Locale.ROOT,
                "\nturns %s (it: %s), jumps aside at %.0f (it: %.0f), eats at %.0f%% (it: %.0f%%), spells %s",
                StyleMemory.turns(player).turns(),
                nemesis.turns.turns(),
                StyleMemory.dodgesAt(player),
                nemesis.dodgesAt,
                StyleMemory.eatsAt(player) * 100.0,
                nemesis.eatsAt * 100.0,
                nemesis.spells));
        long minutes = Math.max(0L, (nemesis.returns - played(player)) / 1200L);
        String reason = notNow(player);
        return text.append("\n").append(Component.translatable("grudge.command.nemesis", nemesis.fullName(),
                nemesis.type.toString(), roman(nemesis.level), HUNTS.containsKey(player.getUUID()) ? "here"
                        : "back in " + minutes + " min" + (reason == null ? "" : " (now: " + reason + ")")));
    }

    /** Sends the player's nemesis now if it can reach them. */
    public static boolean send(ServerPlayer player) {
        Nemesis nemesis = NemesisData.get(player.server).nemeses.get(player.getUUID());
        return nemesis != null && !HUNTS.containsKey(player.getUUID()) && come(nemesis, player);
    }

    public static boolean forget(ServerPlayer player) {
        Hunt hunt = HUNTS.remove(player.getUUID());
        if (hunt != null) {
            hunt.end(true);
        }
        NemesisData data = NemesisData.get(player.server);
        boolean had = data.nemeses.remove(player.getUUID()) != null;
        data.restUntil.remove(player.getUUID());
        StyleMemory.clear(player);
        data.setDirty();
        return had;
    }
}
