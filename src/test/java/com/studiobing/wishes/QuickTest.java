package com.studiobing.wishes;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Plain wishes read without the AI. A wrong grant is worse than a slow one, so anything unclear has to go on to the AI. */
class QuickTest {
    @BeforeAll
    static void wake() {
        ExactTest.wakeTheGame();
    }

    /** What it has to make of these: the first rule, and the item for item wishes. */
    static final String[][] READS = {
            {"I wish I had a diamond", "now W give_wish diamond"}, {"I wish I had 64 enchanted golden apples", "now W give_wish enchanted_golden_apple"}, {"I wish I had a stack of diamonds", "now W give_wish diamond"},
            {"I wish I had a boat", "now W give_wish oak_boat"}, {"I wish for a diamond", "now W give_wish diamond"}, {"I wish I had an elytra", "now W give_wish elytra"}, {"I wish I had a totem", "now W give_wish totem_of_undying"},
            {"I really wish I had a creeper head right now", "now W give_wish creeper_head"}, {"wait hold on, I wish I had some food", "now W give_wish cooked_beef"}, {"I wish to have 5 diamonds", "now W give_wish diamond"},
            {"I wish my friend had a creeper head", "now F give_wish creeper_head"}, {"I wish everyone had a diamond", "now E give_wish diamond"}, {"I wish I had a dog", "now W spawn_pet wolf x1"}, {"I wish I had 5 cows", "now W spawn_pet cow x5"}, {"I wish I had a pet zoglin", "now W spawn_pet zoglin x1"},
            {"I wish zombies were faster", "always E mob_speed zombie x2"}, {"I wish creepers were invisible", "always E mob_invisible creeper"}, {"I wish zombies exploded", "always E mob_explodes zombie"}, {"I wish cows were tiny", "always E mob_size cow x0.35"},
            {"I wish zombies were creepers", "always E mob_becomes zombie>creeper"}, {"I wish creepers didn't exist", "always E mob_gone creeper"}, {"I wish there were no creepers", "always E mob_gone creeper"}, {"I wish breezes were gone forever", "always E mob_gone breeze"},
            {"I wish 100 zombies spawned", "now W horde zombie x100"}, {"I wish a thousand creepers spawned on me", "now W horde creeper x1000"}, {"I wish grass was dirt", "always E block_becomes grass_block>dirt"},
            {"I wish the floor was lava", "always E block_becomes #ground>lava"}, {"I wish all deepslate turned into diamond blocks", "always E block_becomes deepslate>diamond_block"}, {"I wish all end stone was water", "always E block_becomes end_stone>water"},
            {"I wish all air was water", "always E block_becomes air>water"}, {"I wish diamonds didn't exist", "always E item_gone diamond"}, {"I wish there were no ender pearls", "always E item_gone ender_pearl"}, {"I wish sticks were gone", "always E item_gone stick"}, {"I wish the air was lava", "always E block_becomes air>lava"}, {"I wish all the air turned into stone", "always E block_becomes air>stone"}, {"I wish air was made of slime blocks", "always E block_becomes air>slime_block"},
            {"I wish I could fly", "always W fly"}, {"I wish my friends could fly", "always F fly"}, {"I wish I was invisible", "always W invisible"}, {"I wish I was faster", "always W speed x2.2"}, {"I wish I was tiny", "always W size x0.4"},
            {"I wish I exploded", "now W explode x4"}, {"I wish I died", "now W kill"}, {"I wish my friend died", "now F kill"}, {"I wish I was immortal", "always W immortal"}, {"I wish I could breathe underwater", "always W gills"},
            {"I wish I never got hungry", "always W no_hunger"}, {"I wish it was day", "always E time_day"}, {"I wish it was night", "always E time_night"}, {"I wish it would stop raining", "always E clear"},
            {"I wish I was in the nether", "now W go the_nether"}, {"I wish Tyler was in the nether", "now T go the_nether"}, {"I wish I was home", "now W go home"}, {"I wish we were in the nether", "now E go the_nether"}, {"I wish the ender dragon died", "always E mob_slain ender_dragon"}};

    /** Not plain enough: the AI or the word-for-word reader has to see these. */
    static final List<String> NOT_QUICK = List.of("I wish food didn't exist", "I wish money didn't exist", "I wish I had a light", "I wish I had a house", "I wish I had a girlfriend", "I wish I had more time", "I wish I had a break", "I wish I had some help", "I wish I had won", "I wish I had a brain",
            "I wish my dog had a diamond", "I wish the zombies had diamonds", "I wish creepers had diamond armor", "I wish zombies would attack me", "I wish I had luck", "I wish I had the flu", "I wish I had speed", "I wish I had night vision",
            "I wish I had no diamonds", "I wish I had fewer zombies", "I wish I had less dirt", "I wish my house was made of gold", "I wish my house exploded", "I wish the world exploded", "I wish I was taller than a house", "I wish I was in love",
            "I wish I was in danger", "I wish my sword was diamond", "I wish school didn't exist", "I wish I was a cow", "I wish my dog was a cat", "I wish it was raining diamonds", "I wish I had a cow spawn egg", "I wish I had a spawner",
            "I wish I had a sharpness 5 netherite sword", "I wish I had a netherite sword with sharpness 255", "I wish I had a potion of strength", "I wish I had every item in the game", "I wish I had a shulker full of diamonds",
            "I wish I had a dirt house", "I wish I was a creeper", "I wish creepers were nice", "I wish pigs could fly", "I wish my dog was faster", "I wish I had a diamond sword in my other hand", "I wish I was teleported to my friend's house",
            "I wish I had 64", "I wish I was dead", "I wish I had a", "I wish zombies were", "I wish for world peace", "I wish for more wishes", "I wish I had boobs");

    @Test
    void readsPlainWishes() throws Exception {
        Set<String> problems = new TreeSet<>();
        for (String[] r : READS) {
            Wish w = Quick.read(Wish.tidy(r[0]));
            String got = w == null ? "nothing" : Granter.grant(w).getFirst() + (Granter.grant(w).getFirst().contains("give_wish") ? " " + Things.stacks(w).getFirst().getItem().toString().replace("minecraft:", "") : "");
            if (!got.equals(r[1])) problems.add(r[0] + " -> " + got + ", wanted " + r[1]);
        }
        for (String s : NOT_QUICK) {
            Wish w = Quick.read(Wish.tidy(s));
            if (w != null) problems.add(s + " was read as " + w.kind() + " " + Granter.grant(w));
        }
        // Every wish the AI tests know: what Quick takes has to come out the way it should.
        int taken = 0, all = 0;
        var outcome = WishTest.class.getDeclaredMethod("outcome", Wish.class);
        outcome.setAccessible(true);
        for (var f : WishTest.class.getDeclaredFields()) {
            if (f.getType() != String[][].class) continue;
            f.setAccessible(true);
            for (String[] r : (String[][]) f.get(null)) {
                if (!Wish.isIn(r[0])) continue;
                all++;
                String plain = Names.find(Wish.tidy(r[0]), "OddSense_", NamesTest.ONLINE).plain();
                if (Exact.knows(plain)) continue;
                Wish w = Quick.read(plain);
                if (w == null) continue;
                taken++;
                String got = (String) outcome.invoke(null, w);
                if (!(w.kind().equals(r[1]) || got.contains(r[1]) || r[1].equals("UNDO") && got.startsWith("UNDO"))) problems.add(r[0] + " -> " + got + " [" + w.kind() + "], wanted " + r[1]);
            }
        }
        // Wishes that move somebody else: the AI says they're about the wisher.
        String[][] moves = {{"I wish Tyler was next to me", "teleport", "now T go wisher"}, {"I wish Tyler was with me", "friends_behave", "now T go wisher"}, {"I wish Tyler was here", "something_else", "now T go wisher"},
                {"I wish Tyler was in the nether", "teleport", "now T go the_nether"}, {"I wish Tyler was in the end", "teleport", "now T go the_end"}, {"I wish my friend Tyler was right next to me", "teleport", "now T go wisher"},
                {"I wish I was next to Tyler", "teleport", null}, {"I wish Tyler was in love with me", "love", null}, {"I wish Tyler was nice to me", "friends_behave", null}, {"I wish Tyler was in danger", "something_else", null},
                {"I wish Tyler's house was here", "teleport", null}, {"I wish Tyler was a cow", "become_mob", null}};
        for (String[] m : moves) {
            String got = Granter.moved(new Wish(m[0], m[1], "", "", 0, "me", List.of()));
            if (!java.util.Objects.equals(got, m[2])) problems.add(m[0] + " moves " + got + ", wanted " + m[2]);
        }
        System.out.println("@@ " + taken + " of " + all + " AI test wishes read without the AI, " + problems.size() + " problems");
        problems.forEach(p -> System.out.println("@@ QUICK " + p));
        assertEquals(Set.of(), problems);
    }
}
