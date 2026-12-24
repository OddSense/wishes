package com.studiobing.wishes.twitch;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.studiobing.wishes.Wishes;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * config/wishes-twitch.json: which player reads which channel, and how many wishes each viewer gets. Kept outside the
 * world, so a streamer links once and every new world just works.
 */
final class Settings {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("wishes-twitch.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** What the file holds. {@code wishes} below zero is infinite. */
    private static final class Saved {
        Map<String, String> links = new LinkedHashMap<>();
        int wishes = 1;
    }

    private static Saved saved = new Saved();

    private Settings() {}

    static synchronized void load() {
        try {
            if (Files.exists(FILE)) {
                Saved read = GSON.fromJson(Files.readString(FILE), Saved.class);
                if (read != null) {
                    if (read.links == null) read.links = new LinkedHashMap<>();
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

    static synchronized int wishes() {
        return saved.wishes;
    }

    static synchronized void wishes(int each) {
        saved.wishes = each;
        save();
    }
}
