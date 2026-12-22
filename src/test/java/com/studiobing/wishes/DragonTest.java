package com.studiobing.wishes;

import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Dragon mode: which wishes skip the game, and what the dragon gets out of the rest. */
public class DragonTest {
    @BeforeAll
    static void wakeTheGame() {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
    }

    /** As the mod reads it without the AI, or as the AI would sort it: {text, kind, thing}. */
    static Wish wish(String... w) {
        String text = Wish.tidy(w[0]);
        if (w.length == 1) {
            Wish plain = Wish.plain(text);
            return plain == null ? null : plain;
        }
        return new Wish(text, w[1], w.length > 2 ? w[2] : "", "", 0, "me", List.of()).fixed();
    }

    static final String[][] REFUSED = {
            {"I wish I was in the end", "teleport", "the end"}, {"I wish I was in the nether"}, {"I wish to be in the nether"}, {"I wish I was in the End", "teleport", "the end"},
            {"I wish for eyes of ender", "get_item", "eyes of ender"}, {"I wish I had 16 eyes of ender", "get_item", "eye of ender"}, {"I wish for eyes of ender"}, {"I wish for 12 eyes of ender"}, {"I wish for ender pearls"}, {"I wish for 64 blaze rods"}, {"I wish for blaze powder"}, {"I wish I had obsidian"},
            {"I wish for the dragon egg"}, {"I wish to be immortal", "never_die"}, {"I wish I was immortal", "never_die"},
            {"I wish the ender dragon died"}, {"I wish the ender dragon was dead"}, {"I wish the ender dragon was weak", "kill_boss", "ender dragon"},
            {"I wish I was next to the ender dragon", "teleport", "ender dragon"}, {"I wish I was in a stronghold", "teleport", "stronghold"}, {"I wish I was at a nether fortress", "teleport", "nether fortress"},
            {"I wish I had resistance 255"}, {"I wish I couldn't take damage"}, {"I wish time stopped"},
            {"I wish all dirt was obsidian"}, {"I wish 100 blazes spawned"}, {"I wish I was in a crimson forest"},
            {"I wish the end didn't exist", "remove_place", "the end"}, {"I wish the ender dragon didn't exist"},
    };

    static final String[][] ALLOWED = {
            {"I wish for 64 diamonds"}, {"I wish I was huge"}, {"I wish I had 100 hearts"}, {"I wish I could fly"}, {"I wish I was invisible"}, {"I wish I was in a village", "teleport", "village"},
            {"I wish I had strength 5"}, {"I wish obsidian didn't exist"}, {"I wish ender pearls didn't exist"}, {"I wish it was always day"}, {"I wish keep inventory was on"},
            {"I wish I had a netherite sword with sharpness 255", "get_item", "netherite sword"}, {"I wish for diamonds and ender pearls", "get_item", "diamonds"}, {"I wish I was an ender dragon", "become_mob", "ender dragon"}, {"I wish all zombies were huge"},
    };

    @Test
    void skipsNothing() {
        for (String n : List.of("eyes of ender", "eye of ender", "ender eyes", "ender eye", "an eye of ender"))
            System.out.println("@@ NAME " + n + " => " + Things.item(n) + " / " + Things.stacks(new Wish("i wish for " + n, "get_item", n, "", 0, "me", List.of())));
        List<String> problems = new ArrayList<>();
        for (String[] w : REFUSED) {
            Wish wish = wish(w);
            if (wish == null) {
                problems.add("needs the AI: " + w[0]);
                continue;
            }
            List<String> rules = Granter.grant(wish);
            String why = Dragon.refused(wish, rules);
            System.out.println("@@ NO  " + w[0] + " => " + rules + " (" + why + ")");
            if (why == null) problems.add("let through: " + w[0] + " => " + rules);
        }
        for (String[] w : ALLOWED) {
            Wish wish = wish(w);
            if (wish == null) {
                problems.add("needs the AI: " + w[0]);
                continue;
            }
            List<String> rules = Granter.grant(wish);
            String why = Dragon.refused(wish, rules);
            System.out.println("@@ YES " + w[0] + " => " + rules);
            if (why != null) problems.add("refused: " + w[0] + " => " + rules + " (" + why + ")");
            if (rules.isEmpty()) problems.add("grants nothing: " + w[0]);
        }
        problems.forEach(p -> System.out.println("@@ DRAGON " + p));
        assertEquals(List.of(), problems);
    }

    static String share(String... w) {
        Wish wish = wish(w);
        return Dragon.share(1, wish, Granter.grant(wish)).stream().map(r -> r.act().substring(7) + " " + Attributes.num(r.amount())).collect(Collectors.joining(", "));
    }

    @Test
    void getsItToo() {
        String[][] want = {
                {"I wish for a stick", "greed 1"}, {"I wish for 64 diamonds", "greed 3"}, {"I wish I was huge", "greed 1, size 1.8"},
                {"I wish I had 100 hearts", "greed 3, health 10"}, {"I wish I had strength 5", "greed 3, damage 2.5"}, {"I wish I was invisible", "greed 1, invisible 1"},
                {"I wish I had one heart", "greed 1"}, {"I wish I was tiny", "greed 1, size 0.4"}, {"I wish I had regeneration 3", "greed 3, regen 3"},
        };
        List<String> problems = new ArrayList<>();
        for (String[] w : want) {
            String got = share(w[0]);
            System.out.println("@@ SHARE " + w[0] + " => " + got);
            if (!got.equals(w[1])) problems.add(w[0] + " => " + got + ", wanted " + w[1]);
        }
        problems.forEach(p -> System.out.println("@@ DRAGON " + p));
        assertEquals(List.of(), problems);
    }
}
