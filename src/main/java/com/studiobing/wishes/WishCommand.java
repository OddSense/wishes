package com.studiobing.wishes;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.command.permission.Permission;
import net.minecraft.command.permission.PermissionLevel;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * /wishes shows every wish so far. /wishes undo &lt;number> and /wishes reset take one or all of them back, for free, and
 * /wishes downsides switches the prices on and off, and /wishes dragon switches dragon mode ({@link Dragon}). Those are
 * for operators and whoever's world it is.
 */
public final class WishCommand {
    private WishCommand() {}

    private static boolean mayChange(ServerCommandSource s) {
        return s.getPermissions().hasPermission(new Permission.Level(PermissionLevel.GAMEMASTERS)) || s.getPlayer() != null && s.getServer().isHost(s.getPlayer().getPlayerConfigEntry());
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(literal("wishes").executes(c -> {
            WishState state = WishState.of(c.getSource().getServer());
            if (state.wishes.isEmpty()) {
                c.getSource().sendFeedback(() -> Text.literal("No wishes yet"), false);
                return 0;
            }
            for (WishState.Past w : state.wishes) {
                boolean on = !w.undone() && state.rules.stream().anyMatch(r -> Rules.base(r.wish()) == w.id() && !Dragon.isDragon(r));
                c.getSource().sendFeedback(() -> Text.literal(w.id() + ". " + w.player() + ": ").append(w.text())
                        .append(Text.literal(w.line().isEmpty() ? "" : "  ·  " + w.line()).formatted(on ? Formatting.DARK_RED : Formatting.DARK_GRAY)), false);
            }
            String dragon = Dragon.on() ? Dragon.summary() : null;
            if (dragon != null) c.getSource().sendFeedback(() -> Text.literal(dragon).formatted(Formatting.DARK_PURPLE), false);
            return state.wishes.size();
        }).then(literal("reset").requires(WishCommand::mayChange).executes(c -> {
            var server = c.getSource().getServer();
            WishState state = WishState.of(server);
            Undo.undo(server, state, state.wishes.stream().map(WishState.Past::id).toList());
            state.rules.clear();
            state.wishes.clear();
            state.grown.clear();
            state.used.clear();
            state.owed.clear();
            Rules.changed(server, state);
            c.getSource().sendFeedback(() -> Text.literal("All wishes undone"), true);
            return 1;
        })).then(literal("downsides").requires(WishCommand::mayChange).executes(c -> {
            WishState state = WishState.of(c.getSource().getServer());
            state.downsides = !state.downsides;
            Rules.changed(c.getSource().getServer(), state);
            c.getSource().sendFeedback(() -> Text.literal(state.downsides ? "Downsides on" : "Downsides off"), true);
            return 1;
        })).then(literal("dragon").requires(WishCommand::mayChange).executes(c -> {
            WishState state = WishState.of(c.getSource().getServer());
            state.dragon = !state.dragon;
            Rules.changed(c.getSource().getServer(), state);
            c.getSource().sendFeedback(() -> Text.literal(state.dragon ? "Dragon mode on" : "Dragon mode off"), true);
            return 1;
        })).then(literal("undo").requires(WishCommand::mayChange)
                .then(argument("wish", IntegerArgumentType.integer(1)).executes(c -> {
            var server = c.getSource().getServer();
            WishState state = WishState.of(server);
            int id = IntegerArgumentType.getInteger(c, "wish");
            if (state.wishes.stream().noneMatch(w -> w.id() == id && !w.undone())) {
                c.getSource().sendError(Text.literal("No such wish"));
                return 0;
            }
            Undo.undo(server, state, java.util.List.of(id));
            c.getSource().sendFeedback(() -> Text.literal("Wish undone"), true);
            return 1;
        }))));
    }
}
