package com.studiobing.wishes;

import net.minecraft.registry.Registries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Player names, spelled and heard every which way. */
class NamesTest {
    static final List<String> ONLINE = List.of("iPadGamer6551", "t_0xin", "Mr_Copey", "Accidifying", "SuitedDuck", "xX_Tyler_Xx", "DiamondDave", "CreeperKing22", "Dream", "Technoblade", "J4ck50n", "notsofast99", "EnderGirl_", "Wolf", "BigSteve", "lilyxo", "Sam", "FireFox_12", "Kaelthar");
    private static final String ME = "OddSense_";

    @BeforeAll
    static void wake() {
        ExactTest.wakeTheGame();
    }

    private static final String[][] SAID = {
            {"iPadGamer6551", "Ipad Gamer 6551", "ipad gamer 6551", "iPad gamer", "i pad gamer 6551", "I-Pad Gamer 6551", "ipadgamer", "ipadgamer6551", "iPad, Gamer 6551", "iPad Gamer 65 51", "iPad Gamer 6,551", "ipadgmaer6551", "ipad", "iPad Gamer 6651", "eye pad gamer 6551", "iPad game her 6551"},
            {"t_0xin", "Toxin", "toxin", "t0xin", "t_0xin", "tocks in", "T_0XIN", "toxen", "Tox in"},
            {"Mr_Copey", "Mr Copey", "mr. copey", "mister copey", "copey", "Copy", "mrcopey", "Mr. Copy", "Mr Copie"},
            {"Accidifying", "accidifying", "Acidifying", "acidifying", "accidifing", "a sidifying"},
            {"SuitedDuck", "Suited Duck", "suited duck", "suitedduck", "suited", "suited dock", "Suitedduk"},
            {"xX_Tyler_Xx", "Tyler", "tyler", "xx tyler xx", "Tylor", "Tiler"},
            {"DiamondDave", "Diamond Dave", "diamond dave", "dave", "diamonddave", "Diamond Daves"},
            {"CreeperKing22", "Creeper King", "creeper king 22", "creeperking", "Creeper King 22", "creeper kin 22"},
            {"Dream", "Dream", "dream"},
            {"Technoblade", "techno blade", "Techno", "technoblade", "tekno blade", "Technoblaid"},
            {"J4ck50n", "Jackson", "jackson", "j4ck50n", "Jaxon", "Jacksen"},
            {"notsofast99", "not so fast 99", "notsofast", "Not so fast 99"},
            {"EnderGirl_", "ender girl", "EnderGirl", "Ender Girl", "endergirl"},
            {"BigSteve", "big steve", "Big Steve", "steve", "bigsteve"},
            {"lilyxo", "lily xo", "lilyxo", "lily"},
            {"Sam", "Sam", "sam"},
            {"FireFox_12", "firefox", "Fire Fox 12", "fire fox 12", "firefox 12"},
            {"Kaelthar", "Kael thar", "kaelthar", "kale thar", "Kaeltar"}};

    @Test
    void fixesNames() {
        List<String> bad = new ArrayList<>();
        int tried = 0;
        for (String[] s : SAID) for (int i = 1; i < s.length; i++) {
            String[][] wishes = {{"I wish " + s[i] + " was a cow", "I wish " + s[0] + " was a cow", "always T disguise cow"}, {"I wish " + s[i] + " had cancer", "I wish " + s[0] + " had cancer", "always T ill disabilities:cancer"},
                    {"I wish " + s[i] + "'s arms fell off", "I wish " + s[0] + "'s arms fell off", "always T limb left_arm"}, {"I wish that " + s[i] + " had 1 heart", "I wish that " + s[0] + " had 1 heart", "always T attribute max_health x2"},
                    {"I wish I was next to " + s[i], "I wish I was next to " + s[0], null}, {"I wish you would turn " + s[i] + " into a pig", "I wish you would turn " + s[0] + " into a pig", null}};
            for (String[] w : wishes) {
                tried++;
                Names.Said got = Names.find(Wish.tidy(w[0]), ME, ONLINE);
                List<String> rules = w[2] == null ? List.of() : Granter.grant(Wish.unread(got.plain()));
                if (!got.players().equals(List.of(s[0])) || !got.text().equals(w[1]) || w[2] != null && (rules.isEmpty() || !rules.getFirst().equals(w[2]))) bad.add(w[0] + " => " + got + " " + rules);
            }
        }
        done("NAMES", tried, bad);
    }

    @Test
    void knowsWhoWished() {
        List<String> bad = new ArrayList<>();
        String[][] all = {{"I wish Odd Sense was a cow", "always W disguise cow"}, {"I wish oddsense was a pig", "always W disguise pig"}, {"I wish odd sense's arms fell off", "always W limb left_arm"}, {"I wish Odd Cents had 1 heart", "always W attribute max_health x2"}, {"I wish OddSense_ was a cow", "always W disguise cow"}};
        for (String[] a : all) {
            Names.Said got = Names.find(Wish.tidy(a[0]), ME, ONLINE);
            List<String> rules = Granter.grant(Wish.unread(got.plain()));
            if (!got.players().isEmpty() || rules.isEmpty() || !rules.getFirst().equals(a[1])) bad.add(a[0] + " => " + got + " " + rules);
        }
        done("SELF", all.length, bad);
    }

    @Test
    void namesSeveral() {
        List<String> bad = new ArrayList<>();
        Object[][] all = {{"I wish Toxin and iPad Gamer 6551 were cows", List.of("t_0xin", "iPadGamer6551"), "always T disguise cow"}, {"I wish me and Toxin were pigs", List.of("t_0xin", ME), "always T disguise pig"},
                {"I wish Toxin and I were pigs", List.of("t_0xin", ME), "always T disguise pig"}, {"I wish Sam, Toxin and Mr Copey had cancer", List.of("Sam", "t_0xin", "Mr_Copey"), "always T ill disabilities:cancer"}};
        for (Object[] a : all) {
            Names.Said got = Names.find(Wish.tidy((String) a[0]), ME, ONLINE);
            List<String> rules = Granter.grant(Wish.unread(got.plain()));
            if (!got.players().equals(a[1]) || rules.isEmpty() || !rules.getFirst().equals(a[2])) bad.add(a[0] + " => " + got + " " + rules);
        }
        done("SEVERAL", all.length, bad);
    }

    /** With all of them online, wishes that name nobody still name nobody. */
    @Test
    void leavesOtherWordsAlone() {
        List<String> all = new ArrayList<>(WishTest.FINE), bad = new ArrayList<>();
        for (String[][] b : List.of(ExactTest.SAID, WishTest.SEEN, WishTest.SECOND, WishTest.THIRD, WishTest.NEW, WishTest.FIFTH, WishTest.SIXTH, WishTest.REAL)) for (String[] w : b) all.add(w[0]);
        for (var i : Registries.ITEM) all.add("I wish I had a " + Registries.ITEM.getId(i).getPath().replace('_', ' '));
        for (var i : Registries.BLOCK) all.add("I wish all " + Registries.BLOCK.getId(i).getPath().replace('_', ' ') + " was air");
        for (var i : Registries.ENTITY_TYPE) for (String s : List.of("I wish the %s was gone", "I wish %ss were huge", "I wish I was a %s", "I wish it rained %ss", "I wish 10 %ss attacked me"))
            all.add(s.formatted(Registries.ENTITY_TYPE.getId(i).getPath().replace('_', ' ')));
        for (String s : List.of("I wish I could dream", "I wish my dream came true", "I wish I was fast", "I wish I had a diamond sword", "I wish I had a lily pad", "I wish I had the same sword", "I wish my iPad was charged", "I wish I was not so fast", "I wish creepers were friendly", "I wish the creeper king was dead",
                "I wish I was stronger", "I wish wolves were huge", "I wish I had a big steak", "I wish everyone was a cow", "I wish all my friends were girls", "I wish time stopped", "I wish I was better at the game", "I wish we were at the ender dragon", "I wish I had a duck", "I wish everybody loved me", "I wish I was next to a wolf")) all.add(s);
        int named = 0;
        for (String s : all) {
            Names.Said got = Names.find(Wish.tidy(s), ME, ONLINE);
            if (got.players().isEmpty()) continue;
            // Some of the samples are about these very people.
            if (s.toLowerCase().matches(".*\\b(tyler|sam|dream|steve|jackson|dave|suitedduck|technoblade|oddsense_?)\\b.*")) named++;
            else bad.add(s + " => " + got);
        }
        System.out.println("@@ really named: " + named);
        done("OTHERS", all.size(), bad);
    }

    private static void done(String name, int tried, List<String> bad) {
        System.out.println("@@ " + name + ": " + (tried - bad.size()) + " of " + tried);
        bad.stream().limit(70).forEach(b -> System.out.println("@@ X " + b));
        assertEquals(List.of(), bad);
    }
}
