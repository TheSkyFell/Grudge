package com.mintmachine.grudge.invasion;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * One invasion: it stays where it started, wave after wave, until it's beaten, its player dies or a wave takes too
 * long.
 */
final class Invasion {
    static final String TAG = Grudge.MOD_ID + ":invader";
    private static final ResourceLocation WAVE_HEALTH = Grudge.id("wave");
    private static final int APPROACH = 128;
    private static final int BETWEEN_WAVES = 200;
    private static final int OFFLINE = 6000;
    /** Invaders further than this from the middle are brought back, so none has to be searched for. */
    private static final double STRAY = 48.0;

    private enum State {
        APPROACHING, FIGHTING, BETWEEN
    }

    final InvasionData data;
    final ServerLevel level;
    final BlockPos center;
    final UUID player;
    private final ServerBossEvent bar;
    private final Set<UUID> alive = new HashSet<>();
    private final Deque<InvasionData.Group> waiting = new ArrayDeque<>();
    private State state = State.APPROACHING;
    private int wave = -1;
    private int ticks;
    private int offline;
    private double angle;

    Invasion(InvasionData data, ServerPlayer player) {
        this.data = data;
        this.level = player.serverLevel();
        this.center = player.blockPosition();
        this.player = player.getUUID();
        this.bar = new ServerBossEvent(
                Component.translatable("grudge.invasion.approaching"),
                BossEvent.BossBarColor.RED,
                BossEvent.BossBarOverlay.NOTCHED_10);
        bar.setProgress(1.0F);
        tell(Component.translatable("grudge.invasion.approaching").withStyle(ChatFormatting.RED));
        level.playSound(null, center, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 64.0F, 1.0F);
    }

    /** Which wave this is, from 1; 0 before the first. */
    int wave() {
        return wave + 1;
    }

    int left() {
        return alive.size() + waiting.size();
    }

    /** @return whether it's over */
    boolean tick() {
        ticks++;
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(player);
        offline = target == null ? offline + 1 : 0;
        if (offline > OFFLINE) {
            return lose();
        }
        if (ticks % 20 == 0) {
            showBar();
        }
        switch (state) {
            case APPROACHING -> {
                if (ticks >= APPROACH) {
                    startWave();
                }
            }
            case BETWEEN -> {
                if (ticks >= BETWEEN_WAVES) {
                    startWave();
                }
            }
            case FIGHTING -> {
                if (ticks > GrudgeConfig.WAVE_MINUTES.get() * 1200) {
                    return lose();
                }
                if (ticks % 20 == 0 && !waiting.isEmpty()) {
                    spawn(waiting.poll());
                }
                if (ticks % 40 == 0) {
                    herd(target);
                }
                bar.setProgress(Mth.clamp((float) left() / data.waves().get(wave).count(), 0.0F, 1.0F));
                if (left() == 0) {
                    if (wave + 1 >= data.waves().size()) {
                        return win(target);
                    }
                    state = State.BETWEEN;
                    ticks = 0;
                    bar.setName(Component.translatable("grudge.invasion.next", wave + 2, data.waves().size()));
                    bar.setProgress(1.0F);
                }
            }
        }
        return false;
    }

    private void startWave() {
        wave++;
        ticks = 0;
        state = State.FIGHTING;
        angle = level.random.nextDouble() * Math.PI * 2.0;
        List<InvasionData.Group> order = new ArrayList<>();
        for (InvasionData.Group group : data.waves().get(wave).groups()) {
            for (int i = 0; i < group.count(); i++) {
                order.add(new InvasionData.Group(group.type(), 1, group.glowing(), group.boss()));
            }
        }
        Collections.shuffle(order);
        // a wave's leader comes last
        order.sort((a, b) -> Boolean.compare(a.boss(), b.boss()));
        waiting.addAll(order);
        bar.setName(Component.translatable("grudge.invasion.wave", wave + 1, data.waves().size()));
    }

    private void spawn(InvasionData.Group group) {
        BlockPos pos = spot();
        if (pos == null || !(group.type().create(level) instanceof Mob mob)) {
            return;
        }
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        if (mob instanceof Zombie zombie) {
            zombie.setBaby(false);
        }
        Entity mount = mob.getVehicle();
        if (mount != null) {
            mob.stopRiding();
            mount.discard();
        }
        mob.getPersistentData().putUUID(TAG, player);
        mob.setPersistenceRequired();
        mob.setCanPickUpLoot(false);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            mob.setDropChance(slot, 0.0F);
        }
        if (group.glowing()) {
            mob.setGlowingTag(true);
        }
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        double multiplier = data.waves().get(wave).multiplier();
        if (health != null && multiplier != 1.0) {
            health.addPermanentModifier(new AttributeModifier(WAVE_HEALTH, multiplier - 1.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        mob.setHealth(mob.getMaxHealth());
        if (level.addFreshEntity(mob)) {
            alive.add(mob.getUUID());
        }
    }

    /** A spot on the ground 14 to 25 blocks away, on the side this wave comes from. */
    private BlockPos spot() {
        for (int attempt = 0; attempt < 12; attempt++) {
            double at = angle + (level.random.nextDouble() - 0.5) * (attempt < 6 ? 1.6 : Math.PI * 2.0);
            double distance = 14.0 + level.random.nextDouble() * 11.0;
            int x = center.getX() + (int) Math.round(Math.cos(at) * distance);
            int z = center.getZ() + (int) Math.round(Math.sin(at) * distance);
            if (!level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
                continue;
            }
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (pos.getY() > level.getMinBuildHeight()
                    && (attempt >= 9 || level.getFluidState(pos.below()).isEmpty())) {
                return pos;
            }
        }
        return null;
    }

    /** Sends idle invaders at the player and brings back those that strayed. */
    private void herd(ServerPlayer target) {
        for (UUID id : List.copyOf(alive)) {
            if (!(level.getEntity(id) instanceof Mob mob)) {
                continue;
            }
            if (mob.distanceToSqr(Vec3.atCenterOf(center)) > STRAY * STRAY) {
                BlockPos pos = spot();
                if (pos != null) {
                    mob.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                }
            }
            if (mob.getTarget() == null || !mob.getTarget().isAlive()) {
                if (target != null && target.level() == level && mob.canAttack(target)
                        && target.distanceToSqr(Vec3.atCenterOf(center)) < 96.0 * 96.0) {
                    mob.setTarget(target);
                } else {
                    mob.getNavigation().moveTo(center.getX(), center.getY(), center.getZ(), 1.0);
                }
            }
        }
    }

    void gone(LivingEntity mob) {
        alive.remove(mob.getUUID());
    }

    boolean has(UUID mob) {
        return alive.contains(mob);
    }

    private boolean win(ServerPlayer target) {
        tell(Component.translatable("grudge.invasion.won").withStyle(ChatFormatting.GREEN));
        if (target != null) {
            for (ResourceLocation id : data.lootTables()) {
                LootTable table = level.getServer().reloadableRegistries()
                        .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
                if (table == LootTable.EMPTY) {
                    Grudge.LOG.warn("Invasion {}: no loot table {}", data.id(), id);
                }
                LootParams params = new LootParams.Builder(target.serverLevel())
                        .withParameter(LootContextParams.ORIGIN, target.position())
                        .withParameter(LootContextParams.THIS_ENTITY, target).create(LootContextParamSets.GIFT);
                for (ItemStack stack : table.getRandomItems(params)) {
                    if (!target.getInventory().add(stack)) {
                        target.drop(stack, false);
                    }
                }
            }
            target.giveExperiencePoints(data.experience());
        }
        close();
        return true;
    }

    boolean lose() {
        tell(Component.translatable("grudge.invasion.lost").withStyle(ChatFormatting.DARK_RED));
        close();
        return true;
    }

    /** Ends it without a word: takes away the bar and whoever is left. */
    void close() {
        bar.removeAllPlayers();
        for (UUID id : List.copyOf(alive)) {
            Entity mob = level.getEntity(id);
            if (mob != null) {
                mob.discard();
            }
        }
        alive.clear();
        waiting.clear();
    }

    private void showBar() {
        for (ServerPlayer near : level.getServer().getPlayerList().getPlayers()) {
            if (near.level() == level && near.distanceToSqr(Vec3.atCenterOf(center)) < 64.0 * 64.0) {
                bar.addPlayer(near);
            } else {
                bar.removePlayer(near);
            }
        }
    }

    private void tell(Component message) {
        for (ServerPlayer near : level.players()) {
            if (near.distanceToSqr(Vec3.atCenterOf(center)) < 64.0 * 64.0 || near.getUUID().equals(player)) {
                near.sendSystemMessage(message);
            }
        }
    }
}
