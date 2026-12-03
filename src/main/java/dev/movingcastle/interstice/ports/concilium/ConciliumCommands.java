package dev.movingcastle.interstice.ports.concilium;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.movingcastle.interstice.ports.concilium.fae.FaeQa;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * The fae QA commands, moved from Concilium's {@code TCCommands} {@code qa knot} and {@code qa companion} (split, 2026-12-03):
 * {@code /interstice concilium qa knot <state>} and {@code /interstice concilium qa companion <seconds>} (operator only).
 */
public final class ConciliumCommands {
    private ConciliumCommands() {
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("interstice").requires(s -> s.hasPermission(2))
                .then(Commands.literal("concilium").then(Commands.literal("qa")
                        // C4c: the Tally Knot in a given state, and a fae companion for N seconds.
                        .then(Commands.literal("knot")
                                .then(Commands.argument("state", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(List.of("ready", "resting", "frayed", "dead", "cut"), b))
                                        .executes(ConciliumCommands::knot)))
                        .then(Commands.literal("companion")
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 100000))
                                        .executes(c -> companion(c.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(c, "seconds"), c.getSource())))))));
    }

    private static int knot(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String state = StringArgumentType.getString(ctx, "state");
        if (!FaeQa.knot(player, state)) {
            ctx.getSource().sendFailure(Component.literal("QA: state must be ready, resting, frayed, dead or cut"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("QA: gave a " + state + " knot"), false);
        return 1;
    }

    /** {@code qa companion <seconds>}; public so a GameTest can call it. */
    public static int companion(ServerPlayer player, int seconds, CommandSourceStack source) {
        var fae = FaeQa.companion(player, seconds);
        if (fae == null) {
            source.sendFailure(Component.literal("QA: could not spawn the companion"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("QA: a companion for " + seconds + " seconds"), false);
        return 1;
    }
}
