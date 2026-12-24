package com.studiobing.wishes.twitch;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.studiobing.wishes.Wishes;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * config/wishes-twitch.json: which player reads which channel, how many wishes each viewer gets, and the moderators,
 * whose wishes never run out. Kept outside the world, so a streamer links once and every new world just works.
 */
final class Settings {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("wishes-twitch.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** What the file holds. {@code wishes} below zero is infinite. */
    private static final class Saved {
        Map<String, String> links = new LinkedHashMap<>();
        int wishes = 1;
        /** Twitch logins. OddSense's own to start with: a file from before this list gets it too. */
        List<String> moderators = new ArrayList<>(List.of("odsens"));
    }

    private static Saved saved = new Saved();

    private Settings() {}

    static synchronized void load() {
        try {
            if (Files.exists(FILE)) {
                Saved read = GSON.fromJson(Files.readString(FILE), Saved.class);
                if (read != null) {
                    if (read.links == null) read.links = new LinkedHashMap<>();
                    if (read.moderators == null) read.moderators = new Saved().moderators;
                    saved = read;
                }
            }
        } catch (Exception e) {
            Wishes.LOG.warn("Couldn't read {}: {}", FILE, e.toString());
        }
    }

    private static synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(saved));
        } catch (Exception e) {
            Wishes.LOG.warn("Couldn't save {}: {}", FILE, e.toString());
        }
    }

    /** Player id to channel. A copy: chat threads read it too. */
    static synchronized Map<String, String> links() {
        return Map.copyOf(saved.links);
    }

    static synchronized void link(String player, String channel) {
        if (channel == null) saved.links.remove(player);
        else saved.links.put(player, channel);
        save();
    }

    static synchronized List<String> moderators() {
        return List.copyOf(saved.moderators);
    }

    static synchronized boolean isModerator(String login) {
        return saved.moderators.contains(login.toLowerCase(Locale.ROOT));
    }

    /** Whether it changed anything. */
    static synchronized boolean moderator(String login, boolean add) {
        boolean changed = add ? !saved.moderators.contains(login) && saved.moderators.add(login) : saved.moderators.remove(login);
        if (changed) save();
        return changed;
    }

    static synchronized int wishes() {
        return saved.wishes;
    }

    static synchronized void wishes(int each) {
        saved.wishes = each;
        save();
    }
}
