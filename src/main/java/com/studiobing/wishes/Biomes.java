package com.studiobing.wishes;

import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Biomes by the names people use: "the pale biome", "deserts", "the biome I'm in". */
public final class Biomes {
    /** The one the player is standing in. */
    public static final String HERE = "here";
    private static final List<String> IDS = ids();
    private static final Map<String, String> SHORT = Map.ofEntries(Map.entry("mesa", "#badlands"), Map.entry("mushroom island", "mushroom_fields"), Map.entry("mooshroom island", "mushroom_fields"), Map.entry("mushroom field", "mushroom_fields"),
            Map.entry("cherry blossom", "cherry_grove"), Map.entry("cherry blossom forest", "cherry_grove"), Map.entry("cherry forest", "cherry_grove"), Map.entry("pale forest", "pale_garden"), Map.entry("roofed forest", "dark_forest"), Map.entry("dark oak forest", "dark_forest"),
            Map.entry("jungle", "#jungle"), Map.entry("ocean", "#ocean"), Map.entry("swamp", "#swamp"), Map.entry("taiga", "#taiga"), Map.entry("savanna", "#savanna"), Map.entry("savannah", "#savanna"), Map.entry("badland", "#badlands"), Map.entry("badlands", "#badlands"),
            Map.entry("river", "#river"), Map.entry("beach", "#beach"), Map.entry("snow", "#snowy"), Map.entry("snowy", "#snowy"), Map.entry("ice", "ice_spikes"), Map.entry("mountain", "#peaks"), Map.entry("forest", "#forest"));
    /** "Desert temple" and "jungle wood" name something else. */
    private static final String NOT = "(?!\\s+(?:mine ?shafts?|hanging|pressure|shel(?:f|fs|ves)\\b|temples?|pyramids?|villages?|villagers?|wells?|houses?|wood|logs?|planks?|leaves|saplings?|monuments?|doors?|trapdoors?|boats?|rafts?|huts?|outposts?|ruins?|portals?|fences?|gates?|slabs?|stairs|signs?|buttons?|blocks?|moss|petals|trees?|temple))";
    private static final Pattern NAMED = Pattern.compile("(?:^|\\s)((?:[a-z']+\\s+){0,4})biomes?\\b");
    private static final Set<String> SMALL = Set.of("the", "this", "that", "a", "an", "my", "our", "whole", "entire", "current", "every", "all", "wish", "i", "we", "in", "was", "were", "of", "to", "find", "single", "same", "for", "had", "just", "really", "stupid", "ugly", "whatever", "each");

    private Biomes() {}

    private static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (var f : BiomeKeys.class.getFields()) {
            try {
                if (f.get(null) instanceof RegistryKey<?> k && !Set.of("the_void", "the_end").contains(k.getValue().getPath())) out.add(k.getValue().getPath());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        out.sort(Comparator.comparingInt(String::length).reversed().thenComparing(s -> s));
        return out;
    }

    static List<String> all() {
        return IDS;
    }

    private static String known(String name) {
        String n = name.trim(), one = n.endsWith("s") ? n.substring(0, n.length() - 1) : n;
        if (SHORT.containsKey(n)) return SHORT.get(n);
        if (SHORT.containsKey(one)) return SHORT.get(one);
        String id = n.replace(' ', '_');
        // "A lush cave" as well: the game has most of them as more than one.
        return IDS.contains(id) ? id : IDS.contains(one.replace(' ', '_')) ? one.replace(' ', '_') : id.contains("_") && IDS.contains(id + "s") ? id + "s" : null;
    }

    /** The biome a wish names: an id, "#ocean" for every biome with that word in it, {@link #HERE}, or null. */
    public static String in(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z' ]", " ").replaceAll("\\s+", " ");
        Matcher m = NAMED.matcher(t);
        while (m.find()) {
            List<String> words = new ArrayList<>(List.of(m.group(1).trim().split(" ")));
            while (!words.isEmpty() && (words.getFirst().isEmpty() || SMALL.contains(words.getFirst()))) words.removeFirst();
            if (words.isEmpty()) {
                if (t.contains("every biome") || t.contains("all biomes")) return null;
                return HERE;
            }
            for (int i = 0; i < words.size(); i++) {
                String id = known(String.join(" ", words.subList(i, words.size())));
                if (id != null) return id;
            }
            // "The pale biome": nobody says the whole name.
            for (String w : words) {
                String part = w.endsWith("s") && w.length() > 4 ? w.substring(0, w.length() - 1) : w;
                List<String> hits = part.length() < 3 || SMALL.contains(w) ? List.of() : IDS.stream().filter(id -> List.of(id.split("_")).stream().anyMatch(x -> x.equals(part) || x.equals(part + "s") || x.equals(w))).toList();
                if (!hits.isEmpty()) return hits.size() == 1 ? hits.getFirst() : "#" + part;
            }
        }
        List<String> names = new ArrayList<>(IDS.stream().map(id -> id.replace('_', ' ')).toList());
        // One word on its own means the whole family, except where the word is also something else.
        SHORT.keySet().stream().filter(s -> !Set.of("snow", "snowy", "ice", "mountain", "forest").contains(s)).forEach(names::add);
        names.sort(Comparator.comparingInt(String::length).reversed().thenComparing(s -> s));
        for (String n : names) {
            if (n.equals("forest") || n.equals("grove")) continue;
            if (Pattern.compile("(?<![a-z])" + (n.contains(" ") && n.endsWith("s") ? n.substring(0, n.length() - 1) : n) + "(?:s|es)?(?![a-z])" + NOT).matcher(t).find()) return known(n);
        }
        return null;
    }

    private static final Pattern AT = Pattern.compile("\\b(?:in|at|on|inside|near|to|into|by|on top of)\\s+(?:(?:an?|the|some|another|nearest|closest|big|huge|random|middle of|real|tall|different|very|deep(?! dark| ocean| cold| lukewarm| frozen))\\s+)*([a-z' ]+)");

    /** The biome somebody wants to be in. After "in a" even words like "forest" and "mountain" can only mean one. */
    static String at(String text) {
        Matcher m = AT.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String[] w = m.group(1).trim().split(" ");
            for (int len = Math.min(4, w.length); len > 0; len--) {
                String id = known(String.join(" ", java.util.Arrays.copyOf(w, len)));
                boolean more = len < w.length && !w[len].matches("biomes?|and|with|now|right|again|forever|where|that|by|near|please|far|alone|when|somewhere|instead");
                if (id != null && !more) return id;
            }
        }
        String in = text.toLowerCase(Locale.ROOT).contains("biome") ? in(text) : null;
        return HERE.equals(in) ? null : in;
    }

    public static boolean matches(RegistryEntry<Biome> biome, String name) {
        String id = id(biome);
        return name.startsWith("#") ? id.contains(name.substring(1)) : id.equals(name);
    }

    static String id(RegistryEntry<Biome> biome) {
        return biome.getKey().map(k -> k.getValue().getPath()).orElse("");
    }

    /** Biomes with a roof over them. There's no surface to dig up, so only what can be seen goes. */
    static boolean isInside(String id) {
        return Set.of("lush_caves", "dripstone_caves", "deep_dark", "nether_wastes", "warped_forest", "crimson_forest", "soul_sand_valley", "basalt_deltas").contains(id);
    }

    static String dimension(String name) {
        return Set.of("nether_wastes", "warped_forest", "crimson_forest", "soul_sand_valley", "basalt_deltas").contains(name) ? "nether" : name.startsWith("end_") || name.equals("small_end_islands") ? "end" : "overworld";
    }
}
