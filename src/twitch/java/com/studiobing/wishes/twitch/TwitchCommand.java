package com.studiobing.wishes.twitch;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.studiobing.wishes.WishCommand;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.List;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * /twitch &lt;channel&gt; links your own stream, so everyone in a world can stream their own chat into it. /twitch off
 * unlinks it. /twitch wishes sets how many wishes each viewer gets, and /twitch moderator add or remove picks who
 * never runs out; only the host or an op may change those, like the wish settings.
 */
final class TwitchCommand {
    private TwitchCommand() {}

    static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(literal("twitch").executes(TwitchCommand::status)
                .then(literal("off").executes(c -> {
                    ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                    Settings.link(p.getUuidAsString(), null);
                    Twitch.connect();
                    c.getSource().sendFeedback(() -> Text.literal("Twitch unlinked"), false);
                    return 1;
                }))
                .then(literal("wishes").requires(WishCommand::mayChange)
                        .then(literal("infinite").executes(c -> wishes(c, -1)))
                        .then(argument("each", IntegerArgumentType.integer(1)).executes(c -> wishes(c, IntegerArgumentType.getInteger(c, "each")))))
                .then(literal("moderator").requires(WishCommand::mayChange).executes(c -> {
                            c.getSource().sendFeedback(() -> Text.literal(moderators()), false);
                            return 1;
                        })
                        .then(literal("add").then(argument("user", StringArgumentType.greedyString()).executes(c -> moderator(c, true))))
                        .then(literal("remove").then(argument("user", StringArgumentType.greedyString())
                                .suggests((c, b) -> CommandSource.suggestMatching(Settings.moderators(), b)).executes(c -> moderator(c, false)))))
                .then(argument("channel", StringArgumentType.greedyString()).executes(c -> {
                    ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                    String channel = channel(StringArgumentType.getString(c, "channel"));
                    if (channel == null) {
                        c.getSource().sendError(Text.literal("Not a Twitch channel"));
                        return 0;
                    }
                    Settings.link(p.getUuidAsString(), channel);
                    Twitch.connect();
                    c.getSource().sendFeedback(() -> Text.literal("Linked to " + channel), false);
                    return 1;
                })));
    }

    private static int status(CommandContext<ServerCommandSource> c) {
        ServerCommandSource s = c.getSource();
        ServerPlayerEntity p = s.getPlayer();
        String channel = p == null ? null : Settings.links().get(p.getUuidAsString());
        s.sendFeedback(() -> Text.literal(channel == null ? "Not linked" : "Linked to " + channel), false);
        s.sendFeedback(() -> Text.literal(each(Settings.wishes())), false);
        s.sendFeedback(() -> Text.literal(moderators()), false);
        return 1;
    }

    private static String moderators() {
        List<String> all = Settings.moderators();
        return all.isEmpty() ? "No moderators" : "Moderators: " + String.join(", ", all);
    }

    private static int moderator(CommandContext<ServerCommandSource> c, boolean add) {
        // A Twitch login is shaped like a channel name: everyone's chat is a channel.
        String user = channel(StringArgumentType.getString(c, "user"));
        if (user == null) {
            c.getSource().sendError(Text.literal("Not a Twitch user"));
            return 0;
        }
        if (!Settings.moderator(user, add)) {
            c.getSource().sendError(Text.literal(add ? user + " is already a moderator" : user + " isn't a moderator"));
            return 0;
        }
        c.getSource().sendFeedback(() -> Text.literal(add ? user + " gets infinite wishes" : user + " no longer gets infinite wishes"), true);
        return 1;
    }

    private static int wishes(CommandContext<ServerCommandSource> c, int each) {
        Settings.wishes(each);
        c.getSource().sendFeedback(() -> Text.literal(each(each)), true);
        return 1;
    }

    private static String each(int each) {
        if (each < 0) return "Viewers get infinite wishes";
        return "Each viewer gets " + each + (each == 1 ? " wish" : " wishes");
    }

    /** The channel name from "name", "#name", or a twitch.tv link. Null if it can't be one. */
    static String channel(String said) {
        String c = said.strip().toLowerCase(java.util.Locale.ROOT);
        c = c.replaceFirst("^(https?://)?(www\\.|m\\.)?twitch\\.tv/", "");
        c = c.replaceFirst("^[#@]", "");
        int cut = c.indexOf('/');
        if (cut >= 0) c = c.substring(0, cut);
        cut = c.indexOf('?');
        if (cut >= 0) c = c.substring(0, cut);
        return c.matches("[a-z0-9_]{3,25}") ? c : null;
    }
}
