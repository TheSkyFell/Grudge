package com.mintmachine.grudge.invasion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Invasions, at most one for each player, and the drinks that start them.
 * <p>
 * Data files {@code grudge/invasion_drinks/*.json}: {@code "item"}, and {@code "invasions"}, a list of invasion ids
 * ({@link InvasionData}). The item's {@code minecraft:ominous_bottle_amplifier} (0 when it has none) picks the one to
 * start. A drink that can't start one isn't used up.
 */
public final class Invasions {
    private static final String KILLS = Grudge.MOD_ID + ":undead_kills";
    private static volatile Map<Item, List<ResourceLocation>> drinks = Map.of();
    private static final Map<UUID, Invasion> ACTIVE = new ConcurrentHashMap<>();

    private Invasions() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> {
            event.addListener(new InvasionData.Loader());
            event.addListener(new DrinkLoader());
        });
        NeoForge.EVENT_BUS.addListener(Invasions::onDrink);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (!ACTIVE.isEmpty()) {
                for (Map.Entry<UUID, Invasion> entry : List.copyOf(ACTIVE.entrySet())) {
                    if (entry.getValue().tick()) {
                        ACTIVE.remove(entry.getKey());
                    }
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Invasions::onDeath);
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            // gone for good, however it went; an unloaded one comes back with its chunk
            Entity.RemovalReason reason = event.getEntity().getRemovalReason();
            Invasion invasion = of(event.getEntity());
            if (invasion != null && reason != null && reason.shouldDestroy()) {
                invasion.gone((LivingEntity) event.getEntity());
            }
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            // left over from an invasion that a restart ended
            if (event.loadedFromDisk() && event.getEntity().getPersistentData().hasUUID(Invasion.TAG)) {
                Invasion invasion = of(event.getEntity());
                if (invasion == null || !invasion.has(event.getEntity().getUUID())) {
                    event.setCanceled(true);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingChangeTargetEvent event) -> {
            LivingEntity target = event.getNewAboutToBeSetTarget();
            if (target != null && !(target instanceof Player) && of(target) != null && of(event.getEntity()) != null) {
                event.setNewAboutToBeSetTarget(null);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            ACTIVE.values().forEach(Invasion::close);
            ACTIVE.clear();
        });
        InvasionStorm.register();
    }

    /** Starts an invasion here, whatever the place. @return whether it did */
    public static boolean start(ServerPlayer player, ResourceLocation id) {
        InvasionData data = InvasionData.get(id);
        if (data == null || ACTIVE.containsKey(player.getUUID())) {
            return false;
        }
        ACTIVE.put(player.getUUID(), new Invasion(data, player));
        if (GrudgeConfig.STORM.get() == GrudgeConfig.Storm.DIMENSION) {
            player.serverLevel().setWeatherParameters(0, 18000, true, true);
        }
        return true;
    }

    public static boolean stop(ServerPlayer player) {
        Invasion invasion = ACTIVE.remove(player.getUUID());
        if (invasion != null) {
            invasion.close();
        }
        return invasion != null;
    }

    public static Iterable<ResourceLocation> ids() {
        return InvasionData.ids();
    }

    public static boolean active(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** "2 of 5, 7 left", for the command and the tests; empty when there's none. */
    public static String describe(ServerPlayer player) {
        Invasion invasion = ACTIVE.get(player.getUUID());
        return invasion == null
                ? ""
                : invasion.data.id() + " " + invasion.wave() + " of "
                        + invasion.data.waves().size() + ", " + invasion.left() + " left";
    }

    static Collection<Invasion> all() {
        return ACTIVE.values();
    }

    static Invasion get(ServerPlayer player) {
        return ACTIVE.get(player.getUUID());
    }

    private static Invasion of(Entity entity) {
        CompoundTag data = entity.getPersistentData();
        return entity instanceof LivingEntity && data.hasUUID(Invasion.TAG)
                ? ACTIVE.get(data.getUUID(Invasion.TAG))
                : null;
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Invasion invasion = ACTIVE.remove(player.getUUID());
            if (invasion != null) {
                invasion.lose();
            }
            return;
        }
        Invasion invasion = of(event.getEntity());
        if (invasion != null) {
            invasion.gone(event.getEntity());
        } else if (!GrudgeConfig.NATURAL_INVASION.get().isBlank()
                && event.getSource().getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)
                && event.getEntity().getType().is(EntityTypeTags.UNDEAD)) {
            count(player);
        }
    }

    /** Counts an undead killed on the surface towards a natural invasion. */
    private static void count(ServerPlayer player) {
        if (player.getY() < player.level().getHeight(Heightmap.Types.WORLD_SURFACE, player.getBlockX(),
                player.getBlockZ()) - 5) {
            return;
        }
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag kills = kept.getCompound(KILLS);
        int count = kills.getInt("count") + 1;
        if (count >= (kills.getBoolean("had_one") ? 100 : 25) && refusal(player) == null) {
            ResourceLocation id = ResourceLocation.tryParse(GrudgeConfig.NATURAL_INVASION.get());
            if (id != null && start(player, id)) {
                count = 0;
                kills.putBoolean("had_one", true);
            }
        }
        kills.putInt("count", count);
        kept.put(KILLS, kills);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    private static void onDrink(LivingEntityUseItemEvent.Finish event) {
        List<ResourceLocation> invasions = drinks.get(event.getItem().getItem());
        if (invasions == null || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack drink = event.getItem();
        int level = Math.clamp(drink.getOrDefault(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, 0), 0, invasions.size() - 1);
        Component refusal = refusal(player);
        if (refusal == null && !start(player, invasions.get(level))) {
            refusal = Component.translatable("grudge.invasion.failed");
        }
        if (refusal != null) {
            player.displayClientMessage(refusal, true);
            event.setResultStack(drink.copy());
            return;
        }
        if (player.hasInfiniteMaterials()) {
            event.setResultStack(drink.copy());
            return;
        }
        ItemStack left = drink.copyWithCount(drink.getCount() - 1);
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (left.isEmpty()) {
            event.setResultStack(bottle);
        } else {
            event.setResultStack(left);
            if (!player.getInventory().add(bottle)) {
                player.drop(bottle, false);
            }
        }
    }

    /** Why no invasion can start now, or null. */
    private static Component refusal(ServerPlayer player) {
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) {
            return Component.translatable("grudge.invasion.peaceful");
        }
        if (active(player)) {
            return Component.translatable("grudge.invasion.already");
        }
        return InvasionPlace.refusal(player);
    }

    public static boolean isInvader(Entity entity) {
        return entity.getPersistentData().hasUUID(Invasion.TAG);
    }

    private static final class DrinkLoader extends SimpleJsonResourceReloadListener {
        DrinkLoader() {
            super(new Gson(), "grudge/invasion_drinks");
        }

        @Override
        protected void apply(
                Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
            Map<Item, List<ResourceLocation>> read = new HashMap<>();
            files.forEach((id, file) -> {
                try {
                    JsonObject json = file.getAsJsonObject();
                    Item item = BuiltInRegistries.ITEM
                            .getOptional(ResourceLocation.parse(json.get("item").getAsString()))
                            .orElseThrow(() -> new IllegalArgumentException("no item " + json.get("item")));
                    List<ResourceLocation> invasions = new ArrayList<>();
                    json.getAsJsonArray("invasions")
                            .forEach(e -> invasions.add(ResourceLocation.parse(e.getAsString())));
                    if (invasions.isEmpty()) {
                        throw new IllegalArgumentException("no invasions");
                    }
                    read.put(item, List.copyOf(invasions));
                } catch (RuntimeException e) {
                    Grudge.LOG.error("Invasion drink {}: {}", id, e.toString());
                }
            });
            drinks = Map.copyOf(read);
            Grudge.LOG.info("{} invasion drink(s)", read.size());
        }
    }
}
