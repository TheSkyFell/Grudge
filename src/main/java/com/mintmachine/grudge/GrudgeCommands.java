package com.mintmachine.grudge;

import com.mintmachine.grudge.invasion.Invasions;
import com.mintmachine.grudge.nemesis.NemesisSystem;
import com.mintmachine.grudge.strength.Strength;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** {@code /grudge}: anyone can see their own strength and nemesis; the rest is for operators. */
final class GrudgeCommands {
    private GrudgeCommands() {
    }

    private interface Action {
        boolean run(ServerPlayer player) throws CommandSyntaxException;
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("grudge")
                .then(Commands.literal("strength")
                        .executes(context -> strength(
                                context.getSource(), context.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(context ->
                                        strength(context.getSource(), EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("invasion")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("start")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("invasion", ResourceLocationArgument.id())
                                                .suggests(
                                                        (context, builder) -> SharedSuggestionProvider.suggestResource(
                                                                Invasions.ids(), builder))
                                                .executes(context -> run(
                                                        context.getSource(),
                                                        EntityArgument.getPlayer(context, "player"),
                                                        player -> Invasions.start(
                                                                player,
                                                                ResourceLocationArgument.getId(
                                                                        context, "invasion")))))))
                        .then(Commands.literal("stop")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> run(
                                                context.getSource(),
                                                EntityArgument.getPlayer(context, "player"),
                                                Invasions::stop)))))
                .then(Commands.literal("nemesis")
                        .executes(context -> {
                            Component page =
                                    NemesisSystem.page(context.getSource().getPlayerOrException());
                            context.getSource().sendSuccess(() -> page, false);
                            return 1;
                        })
                        .then(Commands.literal("info")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            Component text =
                                                    NemesisSystem.describe(EntityArgument.getPlayer(context, "player"));
                                            context.getSource().sendSuccess(() -> text, false);
                                            return 1;
                                        })))
                        .then(Commands.literal("send")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> run(
                                                context.getSource(),
                                                EntityArgument.getPlayer(context, "player"),
                                                NemesisSystem::send))))
                        .then(Commands.literal("forget")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> run(
                                                context.getSource(),
                                                EntityArgument.getPlayer(context, "player"),
                                                NemesisSystem::forget))))));
    }

    private static int strength(CommandSourceStack source, ServerPlayer player) {
        double strength = Strength.refresh(player);
        String hits = String.format("%.0f", Strength.hits(player) * 100.0);
        source.sendSuccess(() -> Component.translatable("grudge.command.strength", player.getDisplayName(),
                String.format("%.0f", strength), hits), false);
        return (int) strength;
    }

    private static int run(CommandSourceStack source, ServerPlayer player, Action action)
            throws CommandSyntaxException {
        if (action.run(player)) {
            source.sendSuccess(() -> Component.translatable("grudge.command.done"), true);
            return 1;
        }
        source.sendFailure(Component.translatable("grudge.command.not_done"));
        return 0;
    }
}
