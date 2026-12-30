package com.mintmachine.grudge.nemesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/**
 * What a nemesis says, from what has happened between it and its player. The lines are in the language file as
 * {@code grudge.say.<topic>.<number>}; {@code %1$s} is the player, {@code %2$s} how often it has killed them. It
 * doesn't repeat one until it has run out of others.
 */
enum Talk {
    AFTER_FIRST(5),
    AFTER_MORE(6),
    YOU_FLED(4),
    HURT_BEFORE(3),
    LOST_YOU(3),
    CANNOT_REACH(3),
    HAD_ENOUGH(3),
    NEARLY_DEAD(5),
    TAUNT(9),
    PROVOKED(5),
    WORTHY(5),
    WINS(6),
    DIES(6),
    NEW_MELEE(3),
    NEW_RANGED(3),
    NEW_MAGIC(3),
    NEW_EXPLOSIVES(3),
    NEW_PETS(3),
    SHIELD(3),
    JUMPS(3),
    RUNS(3),
    BOW(4),
    MOVES(4),
    THEFT(4), SPELL(4), DODGE(3), MEAL(4),
    SCAR_CUT(2), SCAR_PIERCED(2), SCAR_HEXED(2), SCAR_BLASTED(2), SCAR_MAULED(2), SCAR_BURNED(2);

    /** How many it remembers having said. */
    private static final int REMEMBERS = 24;
    final int lines;

    Talk(int lines) {
        this.lines = lines;
    }

    String key(int line) {
        return "grudge.say." + name().toLowerCase(Locale.ROOT) + "." + line;
    }

    static Talk of(Scar scar) {
        return valueOf("SCAR_" + scar.name());
    }

    static Talk newStyle(CombatStyle style) {
        return valueOf("NEW_" + style.name());
    }

    /** Picks a line it hasn't used lately and notes it down in {@code said}. */
    static String pick(List<Talk> topics, List<String> said, RandomSource random) {
        List<String> all = new ArrayList<>();
        for (Talk topic : topics) {
            for (int line = 0; line < topic.lines; line++) {
                all.add(topic.key(line));
            }
        }
        List<String> fresh = new ArrayList<>(all);
        fresh.removeAll(said);
        if (fresh.isEmpty()) {
            // all used up: any but the one it said last
            fresh.addAll(all);
            all.stream()
                    .max(Comparator.comparingInt(said::lastIndexOf))
                    .filter(last -> all.size() > 1)
                    .ifPresent(fresh::remove);
        }
        String line = fresh.get(random.nextInt(fresh.size()));
        said.remove(line);
        said.add(line);
        while (said.size() > REMEMBERS) {
            said.removeFirst();
        }
        return line;
    }

    static void say(Nemesis nemesis, ServerPlayer player, Talk... topics) {
        String line = pick(List.of(topics), nemesis.said, player.getRandom());
        player.sendSystemMessage(Component.translatable("grudge.nemesis.says", nemesis.fullName(),
                Component.translatable(line, player.getDisplayName(), nemesis.kills).withStyle(ChatFormatting.WHITE)));
    }
}
