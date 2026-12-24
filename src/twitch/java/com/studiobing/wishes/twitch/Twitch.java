package com.studiobing.wishes.twitch;

import com.studiobing.wishes.Granter;
import com.studiobing.wishes.Rules;
import com.studiobing.wishes.Wish;
import com.studiobing.wishes.Wishes;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The Twitch version: the stream's chat makes the wishes instead of the players. Each player links their own channel
 * with /twitch, and any "I wish" in that chat happens to them as if they had said it, "I" and all. Chat is read the
 * way anyone watching reads it, so there's nothing to log in to. Each viewer gets a number of wishes per world
 * (/twitch wishes, 1 to start, up to infinite), and a wish the mod didn't understand doesn't use one up. Moderators
 * (/twitch moderator) never run out, and still get in line even when it's full.
 *
 * <p>Wishes are taken one at a time, in the order they came in. The AI reads one in a second or so, and a busy chat
 * would bury the game otherwise. Past a full queue, or two minutes of waiting, a wish is dropped.
 */
public final class Twitch implements ModInitializer {
    /**
     * One wish from chat, waiting its turn. {@code viewer} is their Twitch id, which stays when they change their
     * name; {@code login} is the lowercase name moderators are listed by; {@code name} is how chat shows it.
     */
    record Said(String channel, String viewer, String login, String name, int color, String text, long at) {}

    private static final ConcurrentLinkedQueue<Said> WAITING = new ConcurrentLinkedQueue<>();
    private static final int MOST_WAITING = 30;
    private static final long TOO_OLD = 120_000;
    /** Twitch's own purple, for viewers who never picked a color. */
    private static final int PURPLE = 0x9146FF;
    private static final Map<String, TwitchChat> CHATS = new HashMap<>();
    private static volatile MinecraftServer server;
    private static boolean busy;
    /** When the wish being granted came up, so one that never finishes can't stop the rest. */
    private static long busySince;
    /** Counts wishes taken, so a late answer for one given up on doesn't end the next one's turn. */
    private static int turn;
    /** While the AI loads, the wish waiting for it is looked at again once a second, not every tick. */
    private static long nextTry;

    @Override
    public void onInitialize() {
        Wishes.playersWish = false;
        Granter.showGranted = false;
        Settings.load();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> TwitchCommand.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            connect();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            synchronized (CHATS) {
                CHATS.values().forEach(TwitchChat::close);
                CHATS.clear();
            }
            WAITING.clear();
            busy = false;
            server = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(Twitch::tick);
        Wishes.RESETS.add(s -> Viewers.of(s).clear());
    }

    /** Reads every linked channel, and stops reading the ones nobody links anymore. */
    static void connect() {
        if (server == null) return;
        synchronized (CHATS) {
            var wanted = new java.util.HashSet<>(Settings.links().values());
            CHATS.entrySet().removeIf(e -> {
                if (wanted.contains(e.getKey())) return false;
                e.getValue().close();
                return true;
            });
            for (String channel : wanted) CHATS.computeIfAbsent(channel, TwitchChat::new);
        }
    }

    /** From a chat thread: somebody in this channel's chat wrote something. */
    static void chat(String channel, String viewer, String login, String name, String color, String message) {
        String text = net.minecraft.util.StringHelper.stripInvalidChars(message).strip();
        if (text.length() > 256) text = text.substring(0, 256);
        if (!Wish.isIn(text) || Wish.isSerious(text) || WAITING.size() >= MOST_WAITING && !Settings.isModerator(login)) return;
        int c = PURPLE;
        if (color != null && color.matches("#[0-9A-Fa-f]{6}")) c = Integer.parseInt(color.substring(1), 16);
        WAITING.add(new Said(channel, viewer, login, name, c, text, System.currentTimeMillis()));
    }

    /** From a chat thread: this channel's chat came or went. Whoever linked it hears about it. */
    static void status(String channel, String line) {
        MinecraftServer s = server;
        if (s != null) s.execute(() -> {
            ServerPlayerEntity p = streamer(s, channel);
            if (p != null) p.sendMessage(Text.literal(line), false);
        });
    }

    /** Whoever linked this channel, if they're playing. */
    private static ServerPlayerEntity streamer(MinecraftServer s, String channel) {
        for (var e : Settings.links().entrySet()) {
            if (!e.getValue().equals(channel)) continue;
            ServerPlayerEntity p = s.getPlayerManager().getPlayer(UUID.fromString(e.getKey()));
            if (p != null) return p;
        }
        return null;
    }

    private static void tick(MinecraftServer s) {
        if (busy && System.currentTimeMillis() - busySince < 60_000 || System.currentTimeMillis() < nextTry) return;
        busy = false;
        Said said = WAITING.peek();
        if (said == null) return;
        ServerPlayerEntity p = streamer(s, said.channel());
        Viewers viewers = Viewers.of(s);
        boolean left = Settings.isModerator(said.login()) || viewers.mayWish(said, Settings.wishes());
        if (p == null || System.currentTimeMillis() - said.at() > TOO_OLD || !left) {
            WAITING.poll();
            return;
        }
        if (Rules.has(p, "no_wishes")) {
            WAITING.poll();
            p.sendMessage(Text.literal("Can't wish"), true);
            return;
        }
        busy = true;
        busySince = System.currentTimeMillis();
        int mine = ++turn;
        // The AI still loading: the wish stays first in line until it's ready.
        if (!Wishes.wishFor(p, said.text(), said.name(), granted -> {
            if (turn == mine) busy = false;
            if (granted) Viewers.of(s).used(said);
        })) {
            busy = false;
            nextTry = System.currentTimeMillis() + 1000;
            p.sendMessage(Text.literal("Wishes still loading"), true);
            return;
        }
        WAITING.poll();
        // Like their chat looks on stream: their name in their color, then what they wrote.
        Text line = Text.literal("<").append(Text.literal(said.name()).withColor(said.color())).append("> " + said.text());
        s.getPlayerManager().broadcast(line, false);
    }
}
