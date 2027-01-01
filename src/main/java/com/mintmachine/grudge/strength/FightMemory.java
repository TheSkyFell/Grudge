package com.mintmachine.grudge.strength;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * What a player's gear doesn't show (relics, spells built from parts, bows, summons), learned from their fights: the
 * most damage they did to one monster in 10 seconds. A fight counts once it's over, so nothing gets harder in the
 * middle of it. What a player no longer does is forgotten after an hour or two of play.
 */
public final class FightMemory {
    private static final String TAG = Grudge.MOD_ID + ":fight_memory";
    /** Seconds without a hit after which a fight with one monster is over. */
    private static final long FIGHT_OVER = 30L;
    private static final Map<UUID, Map<UUID, DamageWindow>> FIGHTS = new ConcurrentHashMap<>();

    private FightMemory() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(FightMemory::onDamage);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                finish(player, true);
                FIGHTS.remove(player.getUUID());
            }
        });
    }

    private static void onDamage(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(target instanceof Enemy || Grudge.isBoss(target))
                || !GrudgeConfig.LEARN_FROM_FIGHTS.get()) {
            return;
        }
        ServerPlayer player = attacker(event.getSource().getEntity());
        if (player != null) {
            // a hit past what the monster has doesn't show more strength
            FIGHTS.computeIfAbsent(player.getUUID(), id -> new ConcurrentHashMap<>())
                    .computeIfAbsent(target.getUUID(), id -> new DamageWindow())
                    .add(second(player), Math.min(event.getNewDamage(), target.getMaxHealth()));
        }
    }

    /**
     * The player behind a hit: their own, or by something that belongs to them. Machines' stand-in players don't count.
     */
    public static ServerPlayer attacker(Entity entity) {
        Entity owner = entity instanceof OwnableEntity pet && !(entity instanceof Player) ? pet.getOwner() : entity;
        return owner instanceof ServerPlayer player && !(owner instanceof FakePlayer) && !player.isCreative()
                ? player
                : null;
    }

    /** Damage a second learned from the player's fights. */
    static double dps(ServerPlayer player) {
        if (!GrudgeConfig.LEARN_FROM_FIGHTS.get()) {
            return 0.0;
        }
        finish(player, false);
        CompoundTag memory = memory(player);
        return memory == null ? 0.0 : Math.max(memory.getDouble("now"), memory.getDouble("before"));
    }

    /** Takes what fights that are over have shown into the player's memory, and forgets what is too old. */
    private static void finish(ServerPlayer player, boolean all) {
        double[] learned = {0.0};
        Map<UUID, DamageWindow> fights = FIGHTS.get(player.getUUID());
        if (fights != null) {
            long now = second(player);
            fights.values().removeIf(fight -> {
                if (!all && Math.abs(now - fight.newest()) < FIGHT_OVER) {
                    return false;
                }
                learned[0] = Math.max(learned[0], fight.dps());
                return true;
            });
        }
        CompoundTag memory = memory(player);
        if (memory == null && learned[0] <= PowerMath.BARE_DPS) {
            return;
        }
        if (memory == null) {
            memory = new CompoundTag();
        }
        long period = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME))
                / (GrudgeConfig.REMEMBER_MINUTES.get() * 1200L);
        long passed = memory.contains("period") ? period - memory.getLong("period") : 0L;
        if (passed != 0L) {
            memory.putDouble("before", passed == 1L ? memory.getDouble("now") : 0.0);
            memory.putDouble("now", 0.0);
        }
        memory.putLong("period", period);
        memory.putDouble("now", Math.max(memory.getDouble("now"), learned[0]));
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.put(TAG, memory);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    /** Kept through deaths and restarts. */
    private static CompoundTag memory(ServerPlayer player) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return kept.contains(TAG) ? kept.getCompound(TAG) : null;
    }

    private static long second(ServerPlayer player) {
        return player.server.getTickCount() / 20L;
    }
}
