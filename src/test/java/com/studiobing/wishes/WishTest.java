package com.studiobing.wishes;

import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Everything that can be checked without starting a world. */
public class WishTest {
    @BeforeAll
    static void wakeTheGame() {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
        readSamples();
    }

    /** Every hook finds the code it hooks into. */
    @Test
    void hooksFit() {
        MixinEnvironment.getCurrentEnvironment().audit();
        // The audit only logs a hook that didn't fit, so look for each one inside the game's own classes.
        java.util.Map<String, String> hooks = java.util.Map.of("net.minecraft.block.Block", "drops", "net.minecraft.world.explosion.ExplosionImpl", "remember", "net.minecraft.block.AbstractBlock$AbstractBlockState", "really", "net.minecraft.component.type.ConsumableComponent", "ate",
                "net.minecraft.entity.ItemEntity", "pickedUp",
                "net.minecraft.item.ItemStack", "wear,broke", "net.minecraft.entity.LivingEntity", "friendly,amount",
                "net.minecraft.entity.player.PlayerEntity", "keep", "net.minecraft.server.network.ServerPlayerEntity", "jumped");
        hooks.forEach((where, names) -> {
            try {
                String all = java.util.Arrays.toString(Class.forName(where).getDeclaredMethods());
                for (String name : names.split(",")) assertTrue(all.contains("wishes$" + name), where + " is missing " + name);
            } catch (ClassNotFoundException e) {
                fail(e);
            }
        });
    }

    /** Every single hook in all three lists, those into the user's other mods included: each method has to turn up in the class it's meant for. */
    @Test
    void everyHookFits() throws Exception {
        Set<String> problems = new TreeSet<>();
        int hooks = 0;
        for (String list : List.of("wishes.mixins.json", "wishes.body.mixins.json", "wishes.nested.mixins.json")) {
            var json = com.google.gson.JsonParser.parseString(new String(WishTest.class.getClassLoader().getResourceAsStream(list).readAllBytes())).getAsJsonObject();
            List<String> names = new ArrayList<>();
            for (String side : List.of("mixins", "client")) if (json.has(side)) json.getAsJsonArray(side).forEach(n -> names.add(n.getAsString()));
            for (String name : names) {
                var node = new org.objectweb.asm.tree.ClassNode();
                // Mixins can't be loaded as classes, only read.
                new org.objectweb.asm.ClassReader(Files.readAllBytes(Path.of(System.getProperty("wishes.source")).resolve("../../../build/classes/java/main/" + json.get("package").getAsString().replace('.', '/') + "/" + name + ".class").normalize())).accept(node, 0);
                var mixin = node.invisibleAnnotations.stream().filter(x -> x.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
                List<String> targets = new ArrayList<>();
                for (int i = 0; i < mixin.values.size(); i += 2) {
                    if (mixin.values.get(i).equals("value")) ((List<?>) mixin.values.get(i + 1)).forEach(x -> targets.add(((org.objectweb.asm.Type) x).getClassName()));
                    if (mixin.values.get(i).equals("targets")) ((List<?>) mixin.values.get(i + 1)).forEach(x -> targets.add((String) x));
                }
                for (String target : targets) {
                    String all;
                    try {
                        all = java.util.Arrays.toString(Class.forName(target, false, WishTest.class.getClassLoader()).getDeclaredMethods());
                    } catch (Throwable e) {
                        problems.add(name + " can't get into " + target + ": " + e);
                        continue;
                    }
                    for (var m : node.methods) {
                        if (m.name.startsWith("<") || m.name.startsWith("lambda$")) continue;
                        hooks++;
                        if (!all.contains(m.name)) problems.add(name + "." + m.name + " is missing in " + target);
                    }
                }
            }
        }
        System.out.println("@@ " + hooks + " hooks, " + problems.size() + " missing");
        problems.forEach(p -> System.out.println("@@ HOOK " + p));
        assertEquals(Set.of(), problems);
    }

    @Test
    void hearsWishes() {
        for (String s : List.of("I wish for a dog", "man i wish we had a bed", "bro I just wish I had food", "wish i could fly", "ugh wish it wasnt raining", "I'd wish for more", "we wish we were home"))
            assertTrue(Wish.isIn(s), s);
        for (String s : List.of("as you wish", "best wishes", "hello", "make a wish", "my wish list")) assertFalse(Wish.isIn(s), s);
    }

    private static Wish wish(String kind, String text, String thing, String closest, String... fine) {
        return new Wish(text, kind, thing, closest, 0, "me", List.of(fine));
    }

    @Test
    void knowsTheWords() {
        assertEquals("wolf", Things.mob("dogs"));
        assertEquals("creeper", Things.mobIn("i wish creepers didn't exist"));
        assertEquals("enderman", Things.mobIn("no more endermen please"));
        assertEquals("gold_ingot", Things.item("gold"));
        assertEquals("gravel", Things.block("gravel"));
        assertEquals("the_nether", Things.place("I wish the nether was gone"));
        assertEquals("#village", Things.place("find a village already"));
        assertEquals("chicken", Things.mob("chikens"));
        assertEquals("skeleton", Things.mob("skelton"));
        assertNull(Things.mob("village"));
        assertEquals("cherry leaves", Things.plural("cherry_leaves"));
        assertEquals("wolves", Things.plural("wolf"));
        assertEquals("endermen", Things.plural("enderman"));
        List<ItemStack> nuggets = Things.stacks(wish("get_item", "I wish we had some chicken nuggets", "chicken nuggets", "chicken nuggets"));
        assertEquals("cooked_chicken", Registries.ITEM.getId(nuggets.getFirst().getItem()).getPath());
        assertEquals("Chicken Nuggets", nuggets.getFirst().getName().getString());
        assertEquals(4, Things.stacks(wish("get_item", "I wish for full netherite armor", "netherite armor", "")).size());
        assertEquals("Burger", Things.stacks(wish("get_item", "wish i had a burger", "burger", "cooked beef")).getFirst().getName().getString());
    }

    private static final java.util.Map<String, Wish> SAMPLE = new TreeMap<>();
    static {
        SAMPLE.put("get_item", wish("get_item", "i wish for bread", "bread", "bread"));
        SAMPLE.put("get_animal", wish("get_animal", "i wish i had a dog", "dog", "wolf"));
        SAMPLE.put("remove_mob", wish("remove_mob", "i wish creepers were gone", "creeper", "creeper"));
        SAMPLE.put("remove_block", wish("remove_block", "i wish gravel was gone", "gravel", "gravel"));
        SAMPLE.put("remove_place", wish("remove_place", "i wish the nether was gone", "nether", "the nether"));
        SAMPLE.put("become_mob", wish("become_mob", "i wish i was a chicken", "chicken", "chicken"));
        SAMPLE.put("new_look", Wish.unread("i wish i was a woman"));
        SAMPLE.put("mobs_friendly", wish("mobs_friendly", "i wish zombies liked me", "zombie", "zombie"));
        SAMPLE.put("spawn_mob", wish("spawn_mob", "i wish creepers spawned on me", "creeper", "creeper"));
        SAMPLE.put("change_mob", wish("change_mob", "i wish fish were giant", "fish", "cod"));
        SAMPLE.put("change_block", wish("change_block", "i wish stone was glass", "stone", "glass"));
        SAMPLE.put("spawn_thing", wish("spawn_thing", "i wish 100 tnt spawned", "tnt", "tnt"));
        SAMPLE.put("hurt_me", wish("hurt_me", "i wish i exploded", "", ""));
        SAMPLE.put("find", wish("find", "i wish i could find a village", "village", "village"));
        SAMPLE.put("for_friend", new Wish("i wish tyler was faster", "fast", "", "", 0, "another_player", List.of()));
        SAMPLE.put("remove_item", wish("remove_item", "i wish diamonds didn't exist", "diamonds", "diamond"));
        SAMPLE.put("kill_boss", wish("kill_boss", "i wish the dragon was dead", "dragon", "ender dragon"));
    }

    /** The kinds that are read word for word, from a real sentence each. The game has to be awake for it. */
    private static void readSamples() {
        String[][] all = {{"get_effect", "I wish I had strength 5"}, {"get_attribute", "I wish my step height was 3"}, {"change_area", "I wish this chunk was lava"}, {"remove_biome", "I wish deserts didn't exist"}, {"clear_items", "I wish my inventory was cleared"},
                {"infest", "I wish every block was infested"}, {"change_time", "I wish the tick rate was 100"}, {"get_ill", "I wish I had asthma"}, {"lose_limb", "I wish I had no arms"}, {"cure", "I wish I didn't have asthma"}, {"normal_size", "I wish I was normal size"},
                {"change_drops", "I wish sunflowers dropped diamonds"}, {"no_wishes", "I wish I couldn't wish"}, {"player_leaves", "I wish Tyler left the game"}, {"game_rule", "I wish keep inventory was on"}, {"change_spawn", "I wish the world spawn was here"}, {"clear_ground", "I wish all the dropped items were gone"}, {"get_building", "I wish there was an igloo here"}};
        for (String[] s : all) {
            Wish w = Exact.read(new Wish(s[1], "something_else", "", "", 0, "me", List.of()));
            if (w == null || !w.kind().equals(s[0])) throw new IllegalStateException(s[1] + " is read as " + w);
            SAMPLE.put(s[0], w);
        }
    }

    private static Wish sample(String kind) {
        return SAMPLE.getOrDefault(kind, wish(kind, "i wish for " + kind, "", ""));
    }

    /** Every rule in every grant and twist names an act the code handles, and real items, mobs and blocks. */
    @Test
    void everyTwistIsBuilt() throws IOException {
        StringBuilder code = new StringBuilder();
        try (var files = Files.walk(Path.of(System.getProperty("wishes.source")))) {
            // Twists only names acts to choose between them, so it doesn't count as handling one.
            for (Path f : files.filter(f -> f.toString().endsWith(".java") && !f.endsWith("Twists.java")).toList()) code.append(Files.readString(f));
        }
        Random random = Random.create(5);
        Set<String> problems = new TreeSet<>(), outcomes = new HashSet<>();
        int twists = 0;
        for (String kind : Twists.kinds()) {
            Wish w = sample(kind);
            Twists.Scene scene = new Twists.Scene(w, "OddSense", "Tyler", true, kind.equals("player_dies"));
            Set<String> lines = new HashSet<>();
            for (int round = 0; round < 400; round++) {
                for (Twists.Twist t : Twists.everyFor(kind, scene, random)) {
                    lines.add(t.key() + t.rules());
                    outcomes.add(kind + t.key() + t.rules());
                    assertFalse(t.line().contains("{"), t.line());
                    for (String r : t.rules()) check(r, code.toString(), problems);
                }
            }
            twists += Twists.everyFor(kind, scene, random).size();
            if (!kind.equals("any")) for (String r : Granter.grant(w)) check(r, code.toString(), problems);
        }
        assertEquals(Set.of(), problems);
        System.out.println(twists + " twists fill in; " + outcomes.size() + " different outcomes from just one sample wish of each kind");
    }

    private static final Set<String> SPECIAL = Set.of("all", "#food", "wolf_angry", "home", "spawn", "the_nether", "the_end", "broken");

    private static void check(String text, String code, Set<String> problems) {
        Rule r = Rule.parse(1, text, x -> x);
        if (!code.contains("\"" + r.act() + "\"")) problems.add("no code for " + r.act());
        if (!r.when().matches("always|now") && !code.contains("fire(\"" + r.when() + "\"")) problems.add("nothing fires " + r.when());
        if (!r.target().matches("[WFERT]")) problems.add("who is " + r.target() + "?");
        for (String s : List.of(r.thing(), r.into())) {
            if (s.isEmpty() || SPECIAL.contains(s) || s.startsWith("#") || s.matches("\\d+") || s.equals("wish") || Things.isSpecial(s) || r.act().equals("find") || r.act().equals("go")) continue;
            // Names that aren't things: effects, attributes, illnesses, limbs, biomes, buildings and parts of an inventory.
            String name = s.replaceFirst(":times$|>times$", "");
            boolean known = switch (r.act()) {
                case "effect", "mob_effect" -> Effects.all().contains(name) || Registries.ENTITY_TYPE.containsId(Identifier.ofVanilla(name));
                case "attribute", "mob_attribute" -> name.equals("times") || Registries.ATTRIBUTE.containsId(Identifier.ofVanilla(name)) || Registries.ENTITY_TYPE.containsId(Identifier.ofVanilla(name));
                case "ill", "limb" -> Ills.exists(name) || Ills.exists("limb:" + name);
                case "cure" -> name.equals("all") || Ills.exists(name) || name.startsWith("effect:") && Effects.all().contains(name.substring(7));
                case "look" -> name.matches("woman|girl|man");
                case "biome_gone" -> Biomes.all().contains(name);
                case "build", "structure_gone" -> Structures.all().contains(name) || name.equals("house");
                case "clear" -> name.matches("all|armor|hotbar|tools") || Registries.ITEM.containsId(Identifier.ofVanilla(name));
                case "area" -> name.matches("air|chunk|around|below|block|look") || Registries.BLOCK.containsId(Identifier.ofVanilla(name));
                case "game_rule" -> WorldRules.rule(name) != null || name.matches("true|false|-?\\d+");
                case "world_spawn" -> name.matches("here|at:-?\\d+,-?\\d*,-?\\d+");
                default -> false;
            };
            if (known) continue;
            Identifier id = Identifier.ofVanilla(s);
            if (!Registries.ITEM.containsId(id) && !Registries.ENTITY_TYPE.containsId(id) && !Registries.BLOCK.containsId(id)) problems.add("no such thing: " + s + " in " + text);
        }
    }

    @Test
    void closedLoopholesStayClosed() {
        Random random = Random.create(9);
        Wish w = wish("get_item", "i wish for a diamond that wont hurt me or my friends", "diamond", "diamond", "must_not_hurt_me", "must_not_hurt_friends", "no_mobs", "must_be_mine");
        for (int i = 0; i < 500; i++) {
            Twists.Twist t = Twists.pick(new Twists.Scene(w, "A", "B", true, false), List.of(), random);
            assertFalse(t.flags().contains("stolen"), t.line());
            for (String r : t.rules()) assertFalse(r.matches(".* (spawn|coveted|hurt|explode|lightning|hurt_friend|kill_friend|launch_friends|link_damage|rob|swap)( .*)?"), t.line() + " " + r);
        }
    }

    /** Good for whoever gets it. A twist may do these to friends, never to the wisher. */
    private static final Set<String> GIFTS = Set.of("immortal", "fly", "double_drops", "no_hunger", "no_fall", "gills", "fireproof", "night_vision", "keep_items", "unbreakable", "invisible", "mobs_ignore", "xp", "give_wish");
    private static final Set<String> MULTIPLIED = Set.of("damage", "hearts", "mining", "speed");

    /** The first real game ended with "I wish I exploded" making the player immortal. No twist may be a present. */
    @Test
    void noTwistIsAPresent() {
        Random random = Random.create(11);
        Set<String> problems = new TreeSet<>();
        List<Wish> wishes = new ArrayList<>();
        for (String kind : Twists.kinds()) if (!kind.equals("any")) wishes.add(sample(kind));
        for (String s : List.of("diamond", "netherite block", "golden apple", "elytra", "diamond block", "emerald", "beacon")) wishes.add(wish("get_item", "i wish i had a " + s, s, s));
        for (Wish w : wishes) for (int i = 0; i < 300; i++) for (boolean online : new boolean[]{true, false}) {
            // Alone, the one who was wished dead is the wisher.
            Twists.Twist t = Twists.pick(new Twists.Scene(w, "A", online ? "B" : "A", online, w.kind().equals("player_dies")), List.of(), random);
            boolean pays = false;
            for (String r : t.rules()) {
                Rule x = Rule.parse(1, r, y -> y);
                boolean mine = x.target().equals("W") || x.target().equals("E") || x.target().equals("T") && !online;
                if (mine && (GIFTS.contains(x.act()) || MULTIPLIED.contains(x.act()) && x.amount() > 1)) problems.add(w.kind() + ": " + t.line() + " gives " + r);
                if (x.act().equals("drops_only") && mine && Things.valuable(Things.get(x.thing()))) problems.add(t.line() + " makes everything drop " + x.thing());
                if (x.act().equals("give") && Things.valuable(Things.get(x.thing()))) problems.add(t.line() + " hands out " + x.thing());
                pays |= mine || x.act().equals("rob");
            }
            if (Granter.isStrong(w) && !pays) problems.add(w.text() + " costs nothing: " + t.line());
        }
        assertEquals(Set.of(), problems);
    }

    /** Blocks, items and wishes survive being saved, and worlds from 0.1.0 still open. */
    @Test
    void savesAndLoads() {
        var ops = net.minecraft.nbt.NbtOps.INSTANCE;
        var dirt = net.minecraft.block.Blocks.DIRT.getDefaultState();
        var gold = net.minecraft.block.Blocks.GOLD_BLOCK.getDefaultState();
        var air = net.minecraft.block.Blocks.AIR.getDefaultState();
        Kept.Chunkful c = new Kept.Chunkful();
        for (int y = -64; y < 320; y += 7) for (int x = 0; x < 16; x++) c.put(Kept.place(new net.minecraft.util.math.BlockPos(x - 32, y, 5)), dirt, gold, 60000);
        var spot = new net.minecraft.util.math.BlockPos(-20, -64, 5);
        assertEquals(spot, Kept.at(Kept.place(spot), -32, 0));
        // Changed again by a second wish: still dirt in the beginning.
        c.put(Kept.place(spot), gold, air, 7);
        var back = Kept.Chunkful.CODEC.parse(ops, Kept.Chunkful.CODEC.encodeStart(ops, c).getOrThrow()).getOrThrow();
        assertEquals(c.blocks, back.blocks);
        long b = back.blocks.get(Kept.place(spot));
        assertEquals(dirt, back.was(b));
        assertEquals(air, back.now(b));
        assertEquals(7, Kept.Chunkful.wish(b));
        assertEquals(60000, Kept.Chunkful.wish(back.blocks.get(Kept.place(new net.minecraft.util.math.BlockPos(-32, 6, 5)))));

        WishState s = cursed();
        s.taken.add(new WishState.Taken(3, "someone", new ItemStack(net.minecraft.item.Items.BREAD, 5)));
        s.given.add(new WishState.Given(1, "someone", "diamond", 1));
        var saved = (net.minecraft.nbt.NbtCompound) WishState.CODEC.encodeStart(ops, s).getOrThrow();
        WishState again = WishState.CODEC.parse(ops, saved).getOrThrow();
        assertEquals(s.rules, again.rules);
        assertEquals(s.wishes, again.wishes);
        assertEquals(5, again.taken.getFirst().stack().getCount());
        assertEquals(s.given, again.given);
        assertTrue(again.downsides);
        // A million diamonds still on their way, and a world played without prices.
        s.owed.add(new Owed.Debt(1, "someone", "item", "", new ItemStack(net.minecraft.item.Items.DIAMOND), 3000000000L, 0, 3000000000L));
        s.downsides = false;
        WishState owing = WishState.CODEC.parse(ops, WishState.CODEC.encodeStart(ops, s).getOrThrow()).getOrThrow();
        assertEquals(3000000000L, owing.owed.getFirst().left());
        assertFalse(owing.downsides);
        saved.remove("owed");
        saved.remove("downsides");
        saved.remove("format");
        saved.remove("taken");
        saved.remove("given");
        for (var w : saved.getListOrEmpty("wishes")) {
            ((net.minecraft.nbt.NbtCompound) w).remove("kind");
            ((net.minecraft.nbt.NbtCompound) w).remove("undone");
        }
        assertEquals(6, WishState.CODEC.parse(ops, saved).getOrThrow().wishes.size());
        // A world from 0.5.0, where wish and price shared a number: the price has to be found by what it did.
        WishState old = new WishState();
        old.format = 0;
        old.wishes.add(new WishState.Past(1, "OddSense_", "i wish i was fast", "The legs got tired", "fast", false));
        old.rules.add(Rule.parse(1, "always W speed x2.2", w -> "someone"));
        old.rules.add(Rule.parse(1, "always W hearts x0.5", w -> "someone"));
        old.used.add("fast:The legs got tired");
        old.used.add("fast:The legs got tired[always W hearts x0.5]");
        old.markPrices();
        assertEquals(List.of(1, 1 | Rules.PRICE), old.rules.stream().map(Rule::wish).toList());
    }

    @Test
    void leavesSeriousWordsAlone() {
        for (String s : List.of("i wish i was dead", "i wish i could just die", "I wish I was never born")) assertTrue(Wish.isSerious(s), s);
        for (String s : List.of("i wish i could never die", "I wish i didnt lose my stuff when i die", "i wish creepers would die", "i wish i exploded", "i wish the dragon was dead")) assertFalse(Wish.isSerious(s), s);
    }

    private static Wish ai(String text, Object... answer) {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (Object o : answer) if (o instanceof Number n) a.add(n); else a.add((String) o);
        a.add(new com.google.gson.JsonArray());
        return Wish.read(text, a);
    }

    @Test
    void forgivesTypos() {
        for (String[] s : new String[][]{{"expodes", "explodes"}, {"exploed", "explode"}, {"spwaned", "spawned"}, {"invisable", "invisible"}}) assertTrue(Wish.slip(s[0], s[1]), s[0]);
        for (String[] s : new String[][]{{"smaller", "taller"}, {"stronger", "spawner"}, {"village", "zombie"}}) assertFalse(Wish.slip(s[0], s[1]), s[0]);
    }

    /** Pink tulips once came with frogs. Whatever a wish names has to be part of its price. */
    @Test
    void twistsAreAboutTheWish() {
        assertFalse(Twists.kinds().contains("any"));
        Random random = Random.create(21);
        Set<String> problems = new TreeSet<>();
        String[][] named = {{"change_block", "i wish red tulips were pink tulips", "red_tulip|pink_tulip"}, {"change_block", "i wish stone was glass", "stone|glass"}, {"change_block", "i wish the ground was lava", "lava|dirt"},
                {"spawn_mob", "i wish creepers spawned on me", "creeper"}, {"change_mob", "i wish fish were giant", "cod"}, {"get_animal", "i wish i had a fox", "fox"}};
        for (String[] n : named) {
            Wish w = wish(n[0], n[1], "", "");
            for (int i = 0; i < 400; i++) {
                Twists.Twist t = Twists.pick(new Twists.Scene(w, "A", "B", true, false), List.of(), random);
                // "also" repeats the granted change for another mob, so it's about the wish by definition.
                if (!(t.rules().toString()).matches(".*(" + n[2] + "| also ).*")) problems.add(n[1] + " -> " + t.line() + " " + t.rules());
            }
        }
        assertEquals(Set.of(), problems);
    }

    /** "End stone", "endstone", "end_stone", "End Stone" and "end stones". */
    private static List<String> spellings(String id) {
        String spaced = id.replace('_', ' ');
        return List.of(spaced, id.replace("_", ""), id, Things.title(spaced), Things.plural(id));
    }

    /**
     * Every block, item and mob in the game, spelled the ways people spell them. 0.3.0 didn't know "endstone" or "air",
     * and nobody finds out about holes like that one wish at a time. The AI's guesses are left out here: worst case.
     */
    @Test
    void knowsEveryName() {
        Map<String, List<String>> problems = new TreeMap<>();
        int tried = 0;
        for (var block : Registries.BLOCK) {
            String id = Registries.BLOCK.getId(block).getPath();
            if (id.endsWith("air") || id.startsWith("potted_") || id.contains("wall_") || id.equals("light") || id.equals("dirt") || block.getDefaultState().isAir()) continue;
            for (String said : spellings(id)) {
                String[][] wishes = {{"i wish all " + said + " was air", "air"}, {"i wish all " + said + " turned to water", "water"}, {"i wish the " + said + " was gone", "air"}, {"i wish all dirt was " + said, id}};
                for (int i = 0; i < wishes.length; i++) {
                    tried++;
                    List<String> g = Granter.grant(ai(wishes[i][0], i == 2 ? "remove_block" : "change_block", said, "", 0, "me"));
                    String[] got = g.size() == 1 && g.getFirst().startsWith("always E block_becomes ") ? g.getFirst().substring(23).split(">") : new String[]{"", ""};
                    boolean ok = i == 3 ? got[0].equals("dirt") && (got[1].equals(id) || id.equals("dirt")) || Things.sameBlock("#" + id.replaceAll("^.*_", ""), got[1]) : got[1].equals(wishes[i][1]) && Things.sameBlock(got[0], id) || id.equals("water") && i == 1;
                    if (!ok) problems.computeIfAbsent("block " + id, k -> new ArrayList<>()).add(wishes[i][0] + " -> " + g);
                }
            }
        }
        for (var item : Registries.ITEM) {
            String id = Registries.ITEM.getId(item).getPath();
            if (id.equals("air")) continue;
            for (String said : spellings(id)) {
                // "Bricks" are the block, not two of the item.
                if (!said.equals(id) && Registries.ITEM.containsId(Identifier.ofVanilla(said.toLowerCase().replace(' ', '_'))) && !said.toLowerCase().replace(' ', '_').equals(id)) continue;
                tried++;
                Wish w = ai("i wish i had a " + said, "get_item", said, "", 1, "me");
                String got = w.kind().equals("get_item") ? Registries.ITEM.getId(Things.stacks(w).getFirst().getItem()).getPath() : w.kind() + " " + w.thing();
                if (!got.equals(id)) problems.computeIfAbsent("item " + id, k -> new ArrayList<>()).add(said + " -> " + got);
            }
        }
        for (var type : Registries.ENTITY_TYPE) {
            String id = Registries.ENTITY_TYPE.getId(type).getPath();
            if (type.getSpawnGroup() == net.minecraft.entity.SpawnGroup.MISC || id.equals("giant")) continue;
            for (String said : spellings(id)) {
                tried++;
                String got = String.valueOf(Granter.grant(ai("i wish 10 " + said + " spawned", "spawn_mob", said, "", 10, "me")));
                if (!got.equals("[now W horde " + id + " x10]")) problems.computeIfAbsent("mob " + id, k -> new ArrayList<>()).add(said + " -> " + got);
            }
        }
        System.out.println("@@ " + tried + " names tried, " + problems.size() + " things with a problem");
        problems.forEach((k, v) -> System.out.println("@@ NAME " + k + ": " + v));
        assertEquals(Set.of(), problems.keySet());
    }

    /** The game's own enchantments with their tags, loaded the way a server does it. */
    private static net.minecraft.registry.RegistryWrapper.WrapperLookup game() throws Exception {
        // Fabric leaves this for when the game really starts.
        var freeze = Registries.class.getDeclaredMethod("freezeRegistries");
        freeze.setAccessible(true);
        freeze.invoke(null);
        var packs = new net.minecraft.resource.ResourcePackManager(new net.minecraft.resource.VanillaDataPackProvider(new net.minecraft.util.path.SymlinkFinder(p -> true)));
        var data = new net.minecraft.server.SaveLoading.DataPacks(packs, net.minecraft.resource.DataConfiguration.SAFE_MODE, false, true);
        var how = new net.minecraft.server.SaveLoading.ServerConfig(data, net.minecraft.server.command.CommandManager.RegistrationEnvironment.DEDICATED, net.minecraft.command.permission.LeveledPermissionPredicate.ALL);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            return net.minecraft.server.SaveLoading.load(how, c -> new net.minecraft.server.SaveLoading.LoadContext<>(net.minecraft.util.Unit.INSTANCE, net.minecraft.registry.DynamicRegistryManager.EMPTY),
                    (manager, contents, registries, unused) -> {
                        contents.applyPendingTagLoads();
                        manager.close();
                        return registries.getCombinedRegistryManager();
                    }, pool, Runnable::run).get();
        } finally {
            pool.shutdown();
        }
    }

    private static Map<String, Integer> on(ItemStack s) {
        Map<String, Integer> out = new TreeMap<>();
        var all = net.minecraft.enchantment.EnchantmentHelper.getEnchantments(s);
        for (var e : all.getEnchantments()) out.put(e.getKey().orElseThrow().getValue().getPath(), all.getLevel(e));
        return out;
    }

    /** The fourth real game: a sharpness 255 netherite sword came back as 255 netherite ingots. */
    @Test
    void enchantsWhatItGives() throws Exception {
        var game = game();
        Set<String> problems = new TreeSet<>();
        int tried = 0;
        for (var e : game.getOrThrow(net.minecraft.registry.RegistryKeys.ENCHANTMENT).streamEntries().toList()) {
            String id = e.registryKey().getValue().getPath(), said = id.replace('_', ' ');
            for (String[] item : new String[][]{{"netherite sword", "netherite_sword", "netherite"}, {"diamond pickaxe", "diamond_pickaxe", "diamond"}, {"golden helmet", "golden_helmet", "gold"}, {"trident", "trident", "trident"}, {"bow", "bow", "bow"}, {"mace", "mace", "mace"}, {"stick", "stick", "stick"}}) {
                for (int level : new int[]{1, 3, 255}) for (String text : List.of("i wish i had a " + said + " " + level + " " + item[0], "I wish I had a " + item[0] + " with " + said + " " + level, "i wish for a " + item[0] + " that has " + said + " level " + level)) {
                    tried++;
                    // The AI's worst: the enchantment as the item, the material as the closest thing, the level as how many.
                    Wish w = ai(text, "get_item", said, item[2], level, "me");
                    List<ItemStack> got = Granter.grant(w).equals(List.of("now W give_wish")) ? Things.stacks(w, game) : List.of();
                    boolean ok = got.size() == 1 && Math.max(1, Numbers.wanted(w, 64)) == 1 && got.getFirst().getCount() == 1 && Registries.ITEM.getId(got.getFirst().getItem()).getPath().equals(item[1]) && on(got.getFirst()).equals(Map.of(id, level));
                    if (!ok) problems.add(text + " -> " + got + got.stream().map(WishTest::on).toList());
                }
            }
        }
        // The rest of what people say about items.
        String[][] more = {{"i wish i had a sharpness 255 netherite sword", "1 netherite_sword {sharpness=255}"}, {"i wish i had a mending book", "1 enchanted_book {mending=1}"}, {"i wish i had 3 unbreaking 10 elytras", "1 elytra {unbreaking=10}"},
                {"i wish i had 256 knockback 5 sticks", "1 stick {knockback=5}"}, {"i wish i had a sharp 5 gold sword", "1 golden_sword {sharpness=5}"}, {"i wish i had an efficiency 100 silk touch netherite pick", "1 netherite_pickaxe {efficiency=100, silk_touch=1}"},
                {"i wish i had a sharpness 99999 wood axe", "1 wooden_axe {sharpness=255}"}, {"i wish i had an enchanted golden apple", "1 enchanted_golden_apple {}"}, {"i wish i had a fully enchanted trident", "1 trident {channeling=1, impaling=5, loyalty=3, mending=1, unbreaking=3}"},
                {"i wish i had a maxed out netherite sword", "1 netherite_sword {fire_aspect=2, knockback=2, looting=3, mending=1, sharpness=5, sweeping_edge=3, unbreaking=3}"}, {"i wish i had diamond boots with every enchantment at level 20", "1 diamond_boots {depth_strider=20, feather_falling=20, mending=20, protection=20, soul_speed=20, thorns=20, unbreaking=20}"},
                {"i wish i had an unbreakable shield", "1 shield {}"}, {"i wish i had a diamond sword named Bob", "1 diamond_sword {}"}, {"i wish i had a wind burst three mace", "1 mace {wind_burst=3}"}, {"i wish i had a sword", "1 diamond_sword {}"}, {"i wish i had an iron sword", "1 iron_sword {}"}};
        for (String[] m : more) {
            Wish w = ai(m[0], "get_item", "", "", 0, "me");
            ItemStack s = Things.stacks(w, game).getFirst();
            String got = s.getCount() + " " + Registries.ITEM.getId(s.getItem()).getPath() + " " + on(s);
            if (!got.equals(m[1])) problems.add(m[0] + " -> " + got + ", wanted " + m[1]);
        }
        // How many, with the AI's guess of the level in the way.
        Object[][] many = {{"i wish i had 256 knockback 5 sticks", 256L, 5}, {"i wish i had 3 unbreaking 10 elytras", 3L, 10}, {"i wish i had a strength 255 potion", 0L, 255}, {"i wish i had 5 strength 2 potions", 5L, 2}, {"i wish i had a potion of swiftness level 5", 0L, 5}, {"i wish i had a stack of sharpness 5 swords", 64L, 5},
                {"i wish i had a wind burst three mace", 0L, 3}, {"i wish i had 2 stacks of harming 2 arrows", 128L, 2}, {"i wish i had a sharpness 255 netherite sword", 0L, 255}};
        for (Object[] m : many) {
            long got = Numbers.wanted(ai((String) m[0], "get_item", "", "", (Integer) m[2], "me"), 64);
            if (got != (Long) m[1]) problems.add(m[0] + " -> " + got + " of them, wanted " + m[1]);
        }
        assertTrue(Things.stacks(ai("i wish i had an unbreakable shield", "tools_never_break", "shield", "shield", 1, "me"), game).getFirst().contains(net.minecraft.component.DataComponentTypes.UNBREAKABLE));
        assertEquals("Bob", Things.stacks(ai("i wish i had a diamond sword named Bob", "get_item", "sword", "diamond_sword", 1, "me"), game).getFirst().getName().getString());
        assertEquals(4, Things.stacks(ai("i wish i had full netherite armor with protection 10", "get_item", "netherite armor", "", 1, "me"), game).stream().filter(s -> on(s).equals(Map.of("protection", 10))).count());
        assertEquals(Effects.all().size(), ((net.minecraft.component.type.PotionContentsComponent) Things.stacks(ai("i wish i had a potion with every effect", "get_item", "potion", "potion", 1, "me"), game).getFirst().get(net.minecraft.component.DataComponentTypes.POTION_CONTENTS)).customEffects().size());
        String[][] brews = {{"i wish i had a strength 2 potion", "strong_strength"}, {"i wish i had a potion of speed", "swiftness"}, {"i wish i had 16 poison arrows", "poison"}, {"i wish i had a splash potion of harming", "harming"}, {"i wish i had a strength 255 potion", "strength"}};
        for (String[] b : brews) {
            Wish w = ai(b[0], "get_item", "potion", "potion", 0, "me");
            ItemStack s = Things.stacks(w, game).getFirst();
            var in = s.get(net.minecraft.component.DataComponentTypes.POTION_CONTENTS);
            String got = in == null ? "nothing" : in.potion().map(x -> x.getKey().orElseThrow().getValue().getPath()).orElse("nothing");
            if (!got.equals(b[1]) || s.getCount() != 1 || Numbers.wanted(ai(b[0], "get_item", "potion", "potion", 2, "me"), 64) != (b[0].contains("16") ? 16 : 2) && Numbers.wanted(w, 64) != 0) problems.add(b[0] + " -> " + s + " " + got);
            if (b[0].contains("255") && in.customEffects().stream().noneMatch(x -> x.getAmplifier() == 254)) problems.add(b[0] + " is too weak");
        }
        // It still has to cost something.
        assertTrue(Granter.isStrong(ai("i wish i had a knockback 255 stick", "get_item", "stick", "stick", 1, "me")));
        assertEquals("always W unbreakable", Granter.grant(ai("i wish my pickaxe was unbreakable", "tools_never_break", "pickaxe", "", 0, "me")).getFirst());
        System.out.println("@@ " + tried + " enchanted items tried, " + problems.size() + " wrong");
        problems.stream().limit(40).forEach(x -> System.out.println("@@ GEAR " + x));
        assertEquals(0, problems.size());
    }

    /** Whatever was understood already has to stay exactly as it was, Minecraft word or not. */
    static final List<String> FINE = List.of("I wish I had a house", "I wish I had a burger", "I wish I had a girlfriend", "I wish I had more time", "I wish I had a break", "I wish I had a pet", "I wish I had some help", "I wish I had a gun", "I wish I had a car",
                "I wish I had a light", "I wish I had a better sword", "I wish I had another sword", "I wish I had a map", "I wish I had some friends", "I wish I had a million dollars", "I wish I had a farm", "I wish I had a ship", "I wish I had an army", "I wish we had a castle", "I wish I had a jetpack",
                "I wish I had a cooler skin", "I wish I had a brain", "I wish I had never touched that mod", "I wish I had won", "I wish I had listened to my mom", "I wish I had a sharpness 255 netherite sword", "I wish all stone was cheese", "I wish all my friends were nice", "I wish all my wishes were undone", "I wish everyone had a horse",
                "I wish someone would give me a hug", "I wish someone would give me a ride", "I wish my mom would give me some money", "I wish he would give me another chance", "I wish there were 20 people around me", "I wish for 5 minutes of peace", "I wish 50 people would subscribe", "I wish for world peace", "I wish for a better life",
                "I wish my house was made of gold", "I wish everything was made of cheese", "I wish roads were everywhere", "I wish flowers were everywhere", "I wish every mountain turned into sand", "I wish all the trees in the world would disappear", "I wish 100 cars fell on me", "I wish my friends were made of glass", "I wish for 3 more wishes",
                "I wish for a puppy", "I wish for a boat", "I wish the moon was made of cheese", "I wish clouds were made of cotton candy", "I wish mushrooms were everywhere", "I wish all the water would turn into chocolate", "I wish all the bad guys would disappear", "I wish 3 girls would follow me", "I wish for 10 million subscribers", "I wish somebody would bring me some pizza", "I wish all the monsters were gone");

    /** What was really heard from test voices, and what it has to become. */
    @Test
    void mendsWhatItMisheard() {
        String[][] all = {{"I wish I had a diamond pig axe.", "I wish I had a diamond pickaxe"}, {"I wish I had a load stone.", "I wish I had a lodestone"}, {"I wish I had amaze.", "I wish I had a mace"}, {"I wish I had an etherite chest clip", "I wish I had an netherite chestplate"},
                {"I wish I had a with a skeleton skull", "I wish I had a wither skeleton skull"}, {"I wish I had a creep ahead.", "I wish I had a creeper head"}, {"I wish I had a gas tear", "I wish I had a ghast tear"}, {"I wish I had a chris marine", "I wish I had a prismarine"},
                {"I wish tense limes spawned.", "I wish 10 slimes spawned"}, {"I wish 10 guests spawned", "I wish 10 ghasts spawned"}, {"I wish Tenzoglin spawned", "I wish 10 zoglins spawned"}, {"I wish ten armor dillows spawn", "I wish 10 armadillos spawned"}, {"I wish 1,000 creepers spawned on me.", "I wish 1000 creepers spawned on me"},
                {"I wish all end stone was here.", "I wish all end stone was air"}, {"I wish all deeps like was air", "I wish all deepslate was air"}, {"I wish all tough was air", "I wish all tuff was air"}, {"I wish all red tulips were pig tulips.", "I wish all red tulips were pink tulips"},
                {"I wish I had a protection for netherite chest plug.", "I wish I had a protection 4 netherite chestplate"}, {"I wish. I had a horse.", "I wish I had a horse"}, {"I wish I had. A netherite pig axe.", "I wish I had. a netherite pickaxe"}, {"I wish I had a wind burst 3 maze", "I wish I had a wind burst 3 mace"},
                {"I wish 50 lamas would attack my friend.", "I wish 50 llamas would attack my friend"}, {"I wish for 5 armor Delos.", "I wish for 5 armadillos"}, {"I wish hublins were everywhere", "I wish hoglins were everywhere"}, {"I wish 50 axelots would attack my friend", "I wish 50 axolotls would attack my friend"},
                {"I wish 50 fantoms would attack my friend", "I wish 50 phantoms would attack my friend"}, {"I wish there were 20 piglin broods around me", "I wish there were 20 piglin brutes around me"}, {"I wish there were 20 gluesquid around me", "I wish there were 20 glow squid around me"},
                {"I wish 50 with a skeleton's would attack my friend", "I wish 50 wither skeletons would attack my friend"}, {"I wish for a cape", "I wish for a cake"}, {"I wish someone would give me a upper", "I wish someone would give me a hopper"}, {"I wish someone would give me a maze", "I wish someone would give me a mace"},
                {"I wish someone would give me an netherite chest-clad", "I wish someone would give me a netherite chestplate"}, {"I wish every tericottive block turned into gold", "I wish every terracotta block turned into gold"}, {"I wish macellium was made of lava", "I wish mycelium was made of lava"},
                {"I wish travel was made of lava", "I wish gravel was made of lava"}, {"I wish Besselt was made of lava", "I wish basalt was made of lava"}, {"I wish I had a mending an unbreaking tree netherite pickaxe", "I wish I had a mending an unbreaking 3 netherite pickaxe"},
                {"I wish I had a mending and on breaking 3 netherite pickaxe", "I wish I had a mending and unbreaking 3 netherite pickaxe"}, {"I wish I had a channel in tritons", "I wish I had a channeling trident"}, {"I wish I had a smite 4T iron sword", "I wish I had a smite 40 iron sword"},
                {"I wish I had a depth stride of 3 boots", "I wish I had a depth strider 3 boots"}, {"I wish I had adept strider 3 boots", "I wish I had a depth strider 3 boots"},
                {"Ok, fine, I wish I never made that wish.", "I wish I never made that wish"}, {"I wish I never made that wish. Okay let's go.", "I wish I never made that wish"}, {"I wish I didn't make a wish.", "I wish I didn't make a wish"}, {"I wish for one shelter box.", "I wish for a shulker box"},
                {"I wish for one amethyst shark", "I wish for a amethyst shard"}, {"I wish I had a sword speed 3 golden boots", "I wish I had a soul speed 3 golden boots"}, {"I wish I had a flamebo", "I wish I had a flame bow"}, {"I wish I had a power by bow", "I wish I had a power 5 bow"}, {"I wish a hundred pepper fish fell from the sky", "I wish a hundred pufferfish fell from the sky"}};
        for (String s : List.of("I wish...", "I wish I had a", "Okay I wish that", "I wish. Um.")) if (Ears.wish(s) != null) System.out.println("@@ MEND not finished: " + s + " -> " + Ears.wish(s));
        Set<String> problems = new TreeSet<>();
        for (String[] a : all) if (!same(a[1]).equals(same(String.valueOf(Ears.wish(Wish.tidy(a[0])))))) problems.add(a[0] + " -> " + Ears.wish(Wish.tidy(a[0])));
        // Whatever was understood already has to stay exactly as it was, Minecraft word or not.
        List<String> fine = new ArrayList<>(FINE);
        for (String[][] b : List.of(SEEN, SECOND, THIRD, NEW, FIFTH, SIXTH)) for (String[] w : b) fine.add(w[0]);
        for (String f : fine) {
            String w = Sounds.mend(f);
            if (!w.replaceAll("(?i)spawn(ed)?", "spawn").equalsIgnoreCase(f.replaceAll("(?i)spawn(ed)?", "spawn"))) problems.add("CHANGED " + f + " -> " + w);
        }
        problems.forEach(x -> System.out.println("@@ MEND " + x));
        assertEquals(Set.of(), problems);
    }

    /** Said by a computer voice in a noisy room, through the same steps as the real microphone. Needs -PwishEars=<speech model> and -PwishSpeech=<folder>. */
    @Test
    void hearsSpeech() throws Exception {
        String ears = System.getProperty("wishes.ears"), folder = System.getProperty("wishes.speech");
        Assumptions.assumeTrue(ears != null && folder != null, "no speech given");
        Ears.open(Path.of(ears));
        boolean brain = System.getProperty("wishes.model") != null;
        if (brain) {
            Brain.wake();
            for (int i = 0; i < 600 && !Brain.ready(); i++) Thread.sleep(200);
        }
        java.util.Random noise = new java.util.Random(1);
        Map<String, int[]> score = new TreeMap<>();
        long[] work = new long[3];
        List<Integer> waits = new ArrayList<>();
        // "clicks" is somebody at a keyboard, "game" has music and steps coming out of the speakers without a break.
        String around = String.valueOf(System.getenv("WISH_NOISE"));
        for (String line : Files.readAllLines(Path.of(folder, "list.tsv"))) {
            String[] f = line.split("\t");
            byte[] b;
            float rate;
            try (var in = javax.sound.sampled.AudioSystem.getAudioInputStream(Path.of(folder, f[0]).toFile())) {
                rate = in.getFormat().getSampleRate();
                b = in.readAllBytes();
            }
            // Half a second of the room before, four after.
            int before = (int) (rate / 2), n = b.length / 2, all = before + n + (int) (rate * 4), frames = 0;
            Ears.Slower slower = new Ears.Slower(rate);
            List<String> wishes = new ArrayList<>();
            // The answer comes back as many frames later as it took to find.
            java.util.ArrayDeque<Object[]> thinking = new java.util.ArrayDeque<>();
            long[] at = {0};
            Ears.Cutter cutter = new Ears.Cutter(sound -> {
                long t = System.nanoTime();
                Ears.Answer answer = Ears.understand(sound);
                t = (System.nanoTime() - t) / 1_000_000;
                work[0] = Math.max(work[0], t);
                work[1] += t;
                work[2]++;
                thinking.add(new Object[]{at[0] + t / 20 + 1, answer});
            }, (w, ago) -> {
                wishes.add(w);
                waits.add(ago);
            });
            float hum = 0;
            double burst = 0;
            int until = 0;
            for (int i = 0; i < all; i++) {
                hum = hum * 0.95F + (float) noise.nextGaussian() * 0.0012F;
                float v = i < before || i >= before + n ? 0 : (short) (b[(i - before) * 2] & 255 | b[(i - before) * 2 + 1] << 8) / 32768F * 0.4F;
                if (!around.equals("null")) {
                    boolean game = around.equals("game");
                    if (i >= until) until = i + (int) (rate * (game ? 0.33 : 0.12 + noise.nextDouble() * 0.4));
                    burst = until - i < rate * (game ? 0.08 : 0.03) ? noise.nextGaussian() * (game ? 0.008 : 0.03) : 0;
                    v += (float) burst;
                    if (game) v += (float) ((Math.sin(i / rate * 2 * Math.PI * 220) + Math.sin(i / rate * 2 * Math.PI * 277) + Math.sin(i / rate * 2 * Math.PI * 330)) * 0.004 * (0.7 + 0.3 * Math.sin(i / rate * 5)));
                }
                slower.add(v + hum, frame -> {
                    at[0]++;
                    while (!thinking.isEmpty() && (long) thinking.peek()[0] <= at[0]) cutter.heard((Ears.Answer) thinking.poll()[1]);
                    cutter.add(frame);
                });
            }
            boolean ok;
            String got = String.join(" | ", wishes);
            if (f[1].equals("chat")) ok = wishes.isEmpty();
            else if (wishes.size() != 1) ok = false;
            else {
                String want = Ears.wish(f[2]);
                ok = same(want).equals(same(got));
                if (!ok && brain) {
                    // Heard a little differently is fine if the same thing happens.
                    String a = outcome(Brain.read(Wish.tidy(want)).get()), c = outcome(Brain.read(Wish.tidy(got)).get());
                    Wish wa = Brain.read(Wish.tidy(want)).get(), wc = Brain.read(Wish.tidy(got)).get();
                    boolean item = a.contains("give_wish") && c.contains("give_wish");
                    ok = a.equals(c) && !a.equals("NOTHING") && (!item || Registries.ITEM.getId(Things.stacks(wa).getFirst().getItem()).equals(Registries.ITEM.getId(Things.stacks(wc).getFirst().getItem())) && Gear.enchantments(want).equals(Gear.enchantments(got)));
                }
            }
            int[] sc = score.computeIfAbsent(f[1], k -> new int[2]);
            sc[1]++;
            if (ok) sc[0]++;
            else System.out.println("@@ EAR " + f[0].replaceAll(".*_|\\..*", "") + ": " + f[2] + " => " + got + (wishes.isEmpty() ? "(nothing)" : ""));
        }
        System.out.println("@@ EARS " + score.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()[0] + "/" + e.getValue()[1]).toList() + ", " + work[1] / work[2] + " ms each, slowest " + work[0] + ", " + work[2] + " looks");
        java.util.Collections.sort(waits);
        System.out.println("@@ EARS known " + waits.get(waits.size() / 2) + " ms after the last word, nine of ten in " + waits.get(waits.size() * 9 / 10) + ", slowest " + waits.getLast());
    }

    private static String same(String s) {
        return Wish.tidy(s).toLowerCase().replaceAll("[^a-z0-9 ]", "").replaceAll("\\bten\\b", "10").replaceAll("\\b(a|an|the|that|just|really)\\b", " ").replaceAll("\\s+", "").replaceAll("s$", "");
    }

    /** The third real game: end stone, and wishes that undid others because they said "end". */
    @Test
    void theEndIsAPlace() {
        for (String s : List.of("i wish all endstone was air", "i wish all end stone was nothing", "i wish endstone turned into air")) assertEquals(List.of("always E block_becomes end_stone>air"), Granter.grant(ai(s, "change_block", "endstone", "end_stone", 0, "me")), s);
        assertEquals(List.of("always E block_becomes end_stone>water"), Granter.grant(ai("i wish all endstone turned to water", "change_block", "endstone", "water", 0, "me")));
        WishState lost = new WishState();
        lost.wishes.add(new WishState.Past(1, "OddSense_", "i wish i was in the end", "", "teleport", false));
        lost.rules.add(new Rule(1, "sleep", "all", "scatter", "", "", 500));
        String[][] go = {{"i wish i was teleported to the nearest end crystal", "end_crystal", "end_crystal", "end_crystal"}, {"i wish i was teleported to the ender dragon", "ender dragon", "ender_dragon", "ender_dragon"},
                {"i wish i was teleported to the ender dragon in the end", "ender dragon", "ender_dragon", "ender_dragon"}, {"i wish i was in the ened", "end", "the_end", "the_end"},
                {"i wish i was teleported back home", "home", "", "home"}, {"i wish i was teleported to a cow", "cow", "cow", "cow"}};
        for (String[] g : go) {
            Wish w = ai(g[0], "teleport", g[1], g[2], 0, "me");
            assertEquals(List.of("now W go " + g[3]), Granter.grant(w), g[0]);
            assertEquals(List.of(), Undo.wanted(lost, w), g[0]);
        }
        assertEquals(List.of(1), Undo.wanted(lost, ai("i wish the teleporting would end", "something_else", "", "", 0, "me")));
        assertEquals(List.of(1), Undo.wanted(lost, ai("i wish i would stop teleporting", "teleport", "", "", 0, "me")));
        assertEquals("never_hungry", ai("i wish i had satruation", "get_item", "saturation", "cooked_chicken", 1, "me").kind());
    }

    /** What the wish hands over, not only what kind it was. */
    @Test
    void grantsWhatWasAsked() {
        assertEquals(List.of("now W xp x50"), Granter.grant(ai("I wish I had 50 levels", "get_xp", "", "", 0, "me")));
        // The AI's real answers from the second real game, which 0.2.0 then threw away because TNT isn't a mob.
        assertEquals(List.of("now W pour tnt>100 x100"), Granter.grant(ai("i wish 100 lit tnt spawned 100 blocks above me", "spawn_mob", "tnt", "tnt", 100, "me")));
        assertEquals(List.of("now W pour tnt>0 x100"), Granter.grant(ai("i wish 100 tnt spawned", "spawn_mob", "tnt", "tnt", 100, "me")));
        assertEquals(List.of("now W pour tnt>0 x100"), Granter.grant(ai("I wish 100 TNT blocks expodes", "change_mob", "tnt", "tnt", 0, "me")));
        assertEquals(List.of("always E block_becomes #red_flowers>cornflower"), Granter.grant(ai("i wish all red flowers were blue flowers instead", "change_block", "red_dirt", "red_dirt", 0, "me")));
        // Air can turn into things too. Things turning into air are gone.
        assertEquals(List.of("always E block_becomes air>water"), Granter.grant(ai("i wish all air was water", "change_block", "air", "water", 0, "me")));
        assertEquals(List.of("always E block_becomes air>water"), Granter.grant(ai("i wish all the air in the world turned into water", "something_else", "air", "water", 0, "me")));
        assertEquals(List.of("always E block_becomes end_stone>air"), Granter.grant(ai("i wish all end stone was air", "change_block", "end stone", "air", 0, "me")));
        assertEquals(List.of(), Granter.grant(ai("i wish my hair was gold", "change_block", "hair", "gold_block", 0, "me")));
        assertEquals(List.of(), Granter.grant(ai("i wish the air was gone", "remove_block", "air", "air", 0, "me")));
        assertEquals("I wish all air was water", Sounds.mend("I wish all hair was water"));
        assertEquals(List.of("always E block_becomes red_tulip>pink_tulip"), Granter.grant(ai("i wish all red tulips were pink tulips", "change_block", "red_tulip", "pink_tulip", 0, "me")));
        assertEquals(List.of("always E block_becomes #tulips>pink_tulip"), Granter.grant(ai("i wish for tulips to be pink", "change_block", "tulips", "pink_tulip", 0, "me")));
        assertTrue(Things.sameBlock("#red_flowers", "poppy") && !Things.sameBlock("#red_flowers", "dandelion"));
        // TNT from 100 blocks up has to get there before it goes off.
        assertTrue(Happenings.fall(100) > 85 && Happenings.fall(100) < 100, "fall " + Happenings.fall(100));
        assertEquals(List.of("now W find diamond"), Granter.grant(wish("find", "I wish I knew where diamonds are", "diamonds", "diamond")));
        assertEquals(List.of("now W find #village"), Granter.grant(wish("find", "I wish I could find a village", "village", "village")));
        assertEquals(List.of("now W find stronghold"), Granter.grant(wish("find", "wish we knew where the stronghold was", "stronghold", "stronghold")));
    }

    @Test
    void neverRepeats() {
        Random random = Random.create(3);
        List<String> used = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            Twists.Twist t = Twists.pick(new Twists.Scene(sample("get_item"), "A", "B", true, false), used, random);
            assertTrue(seen.add(t.key() + t.rules()), "repeated: " + t.line());
            used.add(t.key());
            used.add(t.key() + t.rules());
        }
    }

    /** Wishes this has been corrected against, so they only guard against going backwards: what was said, and its kind or its grant. */
    static final String[][] SEEN = {
            {"I wish I had a pet parrot", "get_animal"},
            {"god i wish we had more food", "get_item"},
            {"I wish blazes werent a thing", "remove_mob"},
            {"wish my sword did more damage", "strong"},
            {"i wish i was faster than everyone", "fast"},
            {"I wish sam would stop hitting me", "friends_behave"},
            {"I wish I could walk through lava", "fireproof"},
            {"i wish we had a house already", "get_building"},
            {"I wish I was a wolf", "become_mob"},
            {"i wish it was night so i could sleep", "always_night"},
            {"I wish thunderstorms would end", "no_rain"},
            {"I wish i never said that", "undo"},
            {"I wish piglins would be nice to me", "mobs_friendly"},
            {"i wish i was huge", "bigger"},
            {"I wish we were at the stronghold", "teleport"},
            {"I wish for 10 enchanted golden apples", "get_item"},
            {"bruh i wish i didnt fall so hard", "no_fall_damage"},
            {"I wish I had infinite health", "more_health"},
            {"I wish my friends would all die", "player_dies"},
            {"i wish the wither was easy to kill", "kill_boss"},
            {"I wish cobblestone would disappear forever", "remove_block"},
            {"i wish this cave wasnt so dark", "see_dark"},
            {"I wish I had a jetpack", "fly"},
            {"I wish for a pizza", "get_item"},
            {"i wish i could breathe down here", "breathe_water"},
            {"I wish I had a fox", "get_animal"},
            {"i wish for a trident", "get_item"},
            {"wish there was no more skeletons", "remove_mob"},
            {"i wish i could just fly there", "fly"},
            {"I wish we had way more hearts", "more_health"},
            {"man i wish i could see anything in here", "see_dark"},
            {"I wish I never got hungry", "never_hungry"},
            {"i wish my pickaxe was faster", "mine_fast"},
            {"I wish i could never die", "never_die"},
            {"i wish endermen would leave me alone", "mobs_friendly"},
            {"I wish it would stop raining", "no_rain"},
            {"i wish i was home right now", "teleport"},
            {"I wish I knew where diamonds are", "find"},
            {"i wish my inventory was bigger", "more_storage"},
            {"I wish my tools would stop breaking", "tools_never_break"},
            {"i wish i was tiny", "smaller"},
            {"I wish nobody could see me", "invisible"},
            {"i wish i kept my stuff when i die", "keep_items"},
            {"I wish i was a bee", "become_mob"},
            {"i wish someone would kill max", "player_dies"},
            {"I wish for 100 more wishes", "more_wishes"},
            {"i wish we had a castle", "get_building"},
            {"I wish I had 50 levels", "get_xp"},
            {"i wish it was morning", "always_day"},
            {"I wish everybody loved me", "love"},
            {"i wish this game was easier", "easier"},
            {"I wish i could jump over that wall", "jump_high"},
            {"i wish we could just beat the dragon already", "kill_boss"},
            {"I wish sand didnt exist", "remove_block"},
            {"i wish my friends would stop stealing from me", "friends_behave"},
            {"I wish i was luckier with loot", "lucky"},
            {"i wish it would snow", "rain"},
            {"I wish for some tacos", "get_item"},
            {"i wish i didnt burn in the nether", "fireproof"},
            {"I wish i could go back in time and not do that", "undo"},
            {"i wish i was the tallest one here", "bigger"},
            {"I wish i had full diamond armor", "get_item"},
            {"i wish i was taller than a house", "bigger"},
            {"I wish falling didnt hurt", "no_fall_damage"},
            {"i wish i could one shot people", "strong"},
            // The ones that went wrong in the first real game.
            {"i wish i had a diamond", "now W give_wish"}, {"i wish everything was normal", "UNDO ALL"}, {"i wish i hadn't wished at all", "UNDO ALL"},
            {"i wish not everything was diamond", "UNDO 1"}, {"i wish fish were giant", "always E mob_size cod x4"}, {"i wish squids didnt exist", "always E mob_gone squid"},
            {"i wish i was small", "always W size x0.4"}, {"i wish i could get wood", "now W give_wish"}, {"i wish 1000 creepers spawned on me", "now W horde creeper x1000"},
            {"i wish all red flowers were blue flowers instead", "#red_flowers>cornflower"}, {"i wish all red tulips were pink tulips", "red_tulip>pink_tulip"}, {"i wish for tulips to be pink", "#tulips>pink_tulip"},
            {"i wish 100 lit tnt spawned 100 blocks above me", "now W pour tnt>100 x100"}, {"i wish 100 lit tnt spawned", "now W pour tnt>0 x100"}, {"i wish 100 tnt spawned", "now W pour tnt>0 x100"}, {"I wish 100 TNT blocks expodes", "now W pour tnt>0 x100"},
            {"i wish i had a sharpness 255 netherite sword", "now W give_wish"}, {"i wish the ender dragon died", "always E mob_slain ender_dragon"}, {"i wish i was invincible", "always W immortal"}, {"i wish all endstone was water", "end_stone>water"},
            {"i wish all endstone was air", "end_stone>air"}, {"i wish all endstone turned to water", "end_stone>water"}, {"i wish all flowers were tulips", "#flowers>red_tulip"},
            {"i wish i was teleported to the nearest end crystal", "now W go end_crystal"}, {"i wish i was teleported to the ender dragon", "now W go ender_dragon"}, {"i wish i was teleported to the ender dragon in the end", "now W go ender_dragon"},
            {"i wish i was in the ened", "now W go the_end"}, {"i wish i was in the End", "now W go the_end"}, {"i wish i had satruation", "always W no_hunger"},
            {"i wish all iron ore block broke", "always E block_becomes iron_ore>broken"}, {"i wish i didnt take fall damage", "always W no_fall"}, {"i wish i exploded", "now W explode x4"}};

    /** Scored 32 of 40 the first time, and the corrections were extended because of it. */
    static final String[][] SECOND = {
            {"i wish cows were tiny", "always E mob_size cow x0.35"}, {"I wish every zombie was a chicken", "always E mob_becomes zombie>chicken"}, {"i wish chickens exploded", "always E mob_explodes chicken"},
            {"I wish pigs would attack people", "always E mob_hostile pig"}, {"i wish spiders were way faster", "always E mob_speed spider x2"}, {"i wish 50 cows would show up right here", "now W horde cow x50"},
            {"I wish a warden spawned", "now W horde warden x1"}, {"i wish we got attacked by like 30 zombies", "now E horde zombie x30"}, {"i wish the ground was lava", "always E block_becomes #ground>lava"},
            {"I wish all the stone was slime blocks", "always E block_becomes stone>slime_block"}, {"i wish water was lava", "always E block_becomes water>lava"}, {"i wish i blew up", "now W explode x4"},
            {"i wish i got hit by lightning", "now W lightning"}, {"I wish max was a frog", "always T disguise frog"}, {"i wish my friends were tiny", "always F size x0.4"},
            {"i wish max could fly", "always T fly"}, {"I wish max would explode", "now T explode x4"}, {"i wish we were all giants", "always E size x1.8"},
            {"I wish things would go back to how they were", "UNDO ALL"}, {"i wish we never found this mod", "UNDO ALL"}, {"i wish i could take that back", "UNDO"},
            {"i wish i would stop dropping my stuff", "UNDO 2"}, {"I wish i could sleep again", "UNDO 3"}, {"i wish i stopped exploding all the time", "UNDO 4"},
            {"i wish blocks dropped normal stuff again", "UNDO 1"}, {"i wish the chickens were normal", "UNDO 5"}, {"I wish i was human again", "UNDO 6"},
            {"i wish i had 3 dogs", "now W spawn_pet wolf x3"}, {"I wish for 20 emeralds", "now W give_wish"}, {"i wish it was raining tacos", "always E raining_now"},
            {"i wish villagers didnt exist", "always E mob_gone villager"}, {"I wish withers were easy", "always E mob_weak wither"}, {"i wish i was as fast as a horse", "always W speed x2.2"},
            {"i wish i was as big as a ghast", "always W size x1.8"}, {"I wish there was a village right here", "now W build"}, {"i wish i had some cake", "now W give_wish"},
            {"I wish sharks were in this game", "NOTHING"}, {"i wish my mom would let me stay up", "NOTHING"}, {"i wish diamonds were easier to find", "always W double_drops"},
            {"i wish phantoms would stop spawning", "always E mob_gone phantom"}};

    /** What the user said in one evening of 0.5.0, the ones it got right as well. */
    static final String[][] REAL = {{"I wish I had every item in the game", "give_wish"}, {"I wish every block broke", "broken"}, {"I wish the entire world reset", "UNDO ALL"}, {"I wish I had a different world seed", "NOTHING"}, {"I wish lava turned into water", "lava>water"}, {"I wish the tick rate was won", "tick_rate x1"}, {"I wish I had a netherite sword with sharpness 255", "give_wish"}, {"I wish there were 100 zombies", "horde zombie x100"}, {"I wish there were 100 husks", "horde husk x100"}, {"I wish I could see all husks", "mob_glows husk"}, {"I wish I was in the end", "go the_end"}, {"I wish I was teleported to the nearest endermen", "go enderman"}, {"I wish I had 64", "NOTHING"}, {"I wish I had 64 steak", "give_wish"}, {"I wish I had 64 hay block", "give_wish"}, {"I wish all endermen were sheep", "mob_becomes enderman>sheep"}, {"I wish the ender dragon was dead", "mob_slain ender_dragon"}, {"I wish there were 100 cows", "horde cow x100"}, {"I wish it was day time", "time_day"}, {"I wish I didn't drown", "gills"}, {"I wish I had permanent night vision", "night_vision"}, {"I wish I had a stack of waxed, weathered, cut copper stairs", "give_wish"}, {"I wish there were 100 endermen", "horde enderman x100"}, {"I wish there were 100 withers", "horde wither x100"}, {"I wish I could jump a block high", "jump_strength"}, {"I wish I didn't take fall damage", "no_fall"}, {"I wish I didn't take damage", "damage_taken x0"}, {"I wish I never wished", "UNDO ALL"}, {"I wish I had 8netherite sword", "give_wish"}, {"I wish I had 10000 apples", "give_wish"}, {"I wish I had 3 million golden apples", "give_wish"}, {"I wish I died", "now W kill"}, {"I wish for nothing", "nothing"}, {"I wish I was teleported to the nearest village", "go #village"}, {"I wish all zombies exploded", "mob_explodes zombie"}, {"I wish she was raining", "raining_now"}, {"I wish skeletons didn't exist", "mob_gone skeleton"}, {"I wish I had Eddie Hartz", "max_health x160"}, {"I wish I had 80 totems of Undime", "give_wish"}, {"I wish I had an every positive potion effect", "effect absorption"}, {"I wish I tell, I do ultra died", "NOTHING"}, {"I wish that it rained dripstone", "pour pointed_dripstone"}, {"I wish that it rained anvils", "pour anvil"}, {"I wish the weather was clear", "clear"}, {"I wish that I had 64 block reach", "range x64"}, {"I wish I had saturation forever", "saturation"}};

    /** About players, by names that need putting right first. */
    static final String[][] OTHERS = {{"I wish Toxin was a woman", "always T look woman"}, {"I wish I was a woman", "always W look woman"}, {"I wish Toxin was a man", "always T look man"}, {"I wish Ipad Gamer 6551 was a cow", "always T disguise cow"}, {"I wish Toxin was faster", "always T speed"}, {"I wish ipad gamer 6551 had a diamond sword", "now T give_wish"}, {"I wish lightning struck Toxin", "now T"},
            {"I wish Odd Sense had wings", "always W fly"}, {"I wish Toxin exploded", "now T explode"}, {"I wish I was next to ipad gamer 6551", "teleport"}, {"I wish Toxin died", "now T kill"}, {"I wish 10 creepers attacked Suited Duck", "now T horde creeper x10"}, {"I wish toxin was tiny", "always T size"},
            {"I wish it rained anvils on Mr Copey", "now T"}, {"I wish diamond dave was invisible", "always T invisible"}, {"I wish Toxin and iPad Gamer were chickens", "always T disguise chicken"}, {"I wish toxin couldnt see", "always T"}, {"I wish Creeper King had 100 diamonds", "now T give_wish"},
            {"I wish toxin had no legs", "always T limb"}, {"I wish ipad gamer was afraid of spiders", "always T ill phobias"}, {"I wish Toxin was teleported to the nether", "now T go the_nether"}, {"I wish toxins inventory was cleared", "now T clear all"}, {"I wish toxin had boobs", "NOTHING"}, {"I wish toxin would shut up", "always T muted"}, {"I wish toxin would stop hitting me", "always T no_pvp"}, {"I wish ipad gamer 6551 would stop stealing my stuff", "always T no_containers"}, {"I wish my friends would stop yelling", "always F muted"},
            {"I wish toxin had a pet wolf", "now T"}, {"I wish toxin could jump really high", "always T jump"}, {"I wish suited duck was level 100", "now T xp"}, {"I wish mr copey was on fire", "now T ignite"}, {"I wish toxin could fly", "always T fly"}, {"I wish i had toxins sword", "give_wish"}};

    /** Got 33 of 40 right the first time, before anything was changed because of it. That is the honest score for 0.6.0. */
    static final String[][] SIXTH = {
            {"i wish that i could turn into a dolphin", "disguise dolphin"}, {"i wish the whole server was asleep", "NOTHING"}, {"i wish tyler had a broken leg", "limb"}, {"i wish i had 2000 arrows", "give_wish"}, {"i wish my friends were all blind", "always F ill disabilities:blind"},
            {"i wish it was winter", "NOTHING"}, {"i wish cows gave me gold when i kill them", "mob_drops cow>gold_ingot"}, {"i wish i was at spawn", "now W go spawn"}, {"i wish skeletons couldnt shoot", "skeleton"}, {"i wish i could jump 20 blocks high", "jump_strength"},
            {"i wish there was a giant zombie", "horde zombie"}, {"i wish the ocean was lava", "water>lava"}, {"i wish i had night vision", "night_vision"}, {"i wish everyone else was tiny", "always F size"}, {"i wish i had every type of wood", "now W give_wish"},
            {"i wish my house was gone", "NOTHING"}, {"i wish we had a million gold ingots", "now E give_wish"}, {"i wish the moon exploded", "NOTHING"}, {"i wish i had 3 legs", "NOTHING"}, {"i wish i could climb walls like a spider", "NOTHING"},
            {"i wish horses were faster", "mob_speed horse"}, {"i wish the world was flat", "NOTHING"}, {"i wish gold was stronger than diamond", "NOTHING"}, {"i wish wardens were friendly", "warden"}, {"i wish i got teleported 500 blocks away", "scatter"},
            {"i wish everything i touched turned to gold", "gold"}, {"i wish i was in the middle of the ocean", "biome:#ocean"}, {"i wish bats were gone forever", "mob_gone bat"}, {"i wish the server ran faster", "tick_rate"}, {"i wish i had a beacon with all effects", "now W give_wish"},
            {"i wish all my friends lost their arms", "always F limb left_arm"}, {"i wish pigs laid eggs", "mob_lays pig>egg"}, {"i wish i was a tiny baby pig", "become_mob"}, {"i wish i was poisoned", "effect poison"}, {"i wish it was thundering", "thunder"},
            {"i wish there were 50 villagers in my house", "horde villager x50"}, {"i wish leaves dropped apples", "block_drops #leaves>apple"}, {"i wish i was level 100", "xp x100"}, {"i wish wool was tnt", "tnt"}, {"i wish i had an extra 5 hearts", "max_health x30"}};

    /** Got 23 of 30 right the first time, before anything was changed because of it. That is the honest score for 0.4.0. */
    static final String[][] FIFTH = {
            {"i wish all netherrack was air", "netherrack>air"}, {"i wish every block of deepslate was nothing", "deepslate>air"}, {"i wish obsidain was slime", "obsidian>slime_block"},
            {"i wish all stone was cheese", "stone>"}, {"i wish cobble turned into sand", "cobblestone>sand"}, {"i wish the nether bricks were gone", "nether_bricks>air"},
            {"i wish all glowstone was tnt", "glowstone>tnt"}, {"I wish soulsand was quicksand", "soul_sand>"}, {"i wish i could turn all dirt into diamonds", "dirt>diamond_block"},
            {"i wish all the lava became water", "lava>water"}, {"i wish leaves didnt exist", "#leaves>air"}, {"i wish all water was gone", "water>air"},
            {"i wish end stone bricks were cake", "end_stone_bricks>cake"}, {"i wish bedrock was breakable", "NOTHING"}, {"i wish all ice was packed ice", "ice>packed_ice"},
            {"i wish 200 endermites spawned", "now W horde endermite x200"}, {"i wish i was teleported to a warden", "now W go warden"}, {"i wish i was at an end city", "now W go end_city"},
            {"i wish we were teleported to the nether", "now E go the_nether"}, {"i wish i was with my friends", "go friend"}, {"i wish i was back at my base", "now W go home"},
            {"i wish i had 16 end crystals", "now W give_wish"}, {"i wish i had an armor stand", "now W give_wish"}, {"i wish i had regeneration", "always W effect regeneration x2"},
            {"i wish i had haste", "always W effect haste x2"}, {"i wish 64 golden carrots rained from the sky", "now W pour"}, {"i wish the end portal was open", "NOTHING"},
            {"i wish the dragon was tiny", "mob_size ender_dragon x0.35"}, {"i wish end crystals exploded", "NOTHING"}, {"i wish the floor was honey", "#ground>honey_block"}};

    /** Got 34 of 40 right the first time, before anything was changed because of it. That is the honest score for 0.3.0. */
    static final String[][] NEW = {
            {"i wish 50 anvils fell on me", "now W pour anvil>25 x50"}, {"I wish it rained diamonds", "now W pour wish>25"}, {"i wish arrows rained from the sky", "pour arrow>25"},
            {"i wish 20 meteors hit us", "now E pour fireball>20 x20"}, {"i wish lightning would strike 10 times", "now W pour lightning>20 x10"}, {"I wish a bomb dropped on tyler", "now T pour tnt>25"},
            {"i wish 30 pigs fell from 50 blocks up", "now W horde pig>50 x30"}, {"i wish creepers spawned on my friends", "now F horde creeper"}, {"I wish 500 chikens spawned", "now W horde chicken x500"},
            {"i wish cobwebs were everywhere", "NOTHING"}, {"i wish all the grass was pink", "grass_block>pink_concrete"}, {"i wish yellow flowers were black", "#yellow_flowers>wither_rose"},
            {"i wish leaves were pink", "#leaves>cherry_leaves"}, {"I wish all ores were diamond ore", "#ores>diamond_ore"}, {"i wish sand was red", "sand>red_sand"},
            {"i wish all the wood was gold", "#logs>gold_block"}, {"I wish white wool was black", ">black_wool"}, {"i wish all snow was tnt", "snow"},
            {"i wish wolfs were as big as horses", "always E mob_size wolf x4"}, {"I wish bees would explode", "mob_explodes bee"}, {"i wish the creepers were invisable", "mob_invisible creeper"},
            {"i wish cows spawned everywhere i go", "horde cow"}, {"I wish iron golems hated me", "mob_hostile iron_golem"}, {"i wish i got hit by 10 anvils", "now W pour anvil>20 x10"},
            {"i wish i had an elytra", "now W give_wish"}, {"I wish we had 64 steak", "now E give_wish"}, {"i wish i had a pet creeper", "spawn_pet creeper"},
            {"i wish my friends would leave me alone", "friends_behave"}, {"I wish i could run super fast", "always W speed x2.2"}, {"i wish i didnt need to eat", "always W no_hunger"},
            {"i wish i could breath underwater", "always W gills"}, {"I wish it was night time", "always E time_night"}, {"i wish it was storming", "always E thunder"},
            {"i wish everything exploded", "explode"}, {"I wish i could undo everything", "UNDO ALL"}, {"i wish my drops were normal", "UNDO"},
            {"i wish i could open chests", "NOTHING"}, {"I wish chickens werent so angry", "UNDO 5"}, {"i wish we had a village to live in", "now W build"},
            {"i wish i knew where a trial chamber was", "now W find trial_chambers"}};

    /** Scored 36 of 40 the first time it ran, before anything was changed because of it. That is the honest score for 0.2.0. */
    static final String[][] THIRD = {
            {"i wish sheep were gigantic", "always E mob_size sheep x4"}, {"i wish skeletons were slower", "always E mob_speed skeleton x0.4"}, {"I wish all the cows turned into creepers", "always E mob_becomes cow>creeper"},
            {"i wish villagers were evil", "always E mob_hostile villager"}, {"I wish sheep would blow up", "always E mob_explodes sheep"}, {"i wish it rained pigs", "raining pig x12"},
            {"i wish an ender dragon spawned right now", "now W horde ender_dragon x1"}, {"I wish 200 zombies chased me", "now W horde zombie x200"}, {"i wish a horde of skeletons attacked us", "horde skeleton"},
            {"i wish grass was ice", "always E block_becomes grass_block>ice"}, {"I wish everything was made of tnt", "always E block_becomes #ground>tnt"}, {"i wish all the trees were gone", "always E block_becomes #trees>air"},
            {"i wish i was on fire", "now W ignite x8"}, {"I wish i got launched into the sky", "now W launch x3"}, {"i wish sam got struck by lightning", "now T lightning"},
            {"i wish alex was a cow", "always T disguise cow"}, {"I wish alex was invisible", "always T invisible"}, {"i wish everyone was tiny", "always E size x0.4"},
            {"i wish everybody was a pig", "always E disguise pig"}, {"I wish none of my wishes ever happened", "UNDO ALL"}, {"i wish everything would just go back to normal", "UNDO ALL"},
            {"I wish i could undo my last wish", "UNDO"}, {"i wish i could go to bed", "UNDO 3"}, {"I wish i could mine normal blocks again", "UNDO 1"},
            {"i wish i wasnt a cat anymore", "UNDO 6"}, {"I wish chickens would stop attacking me", "UNDO 5"}, {"i wish stuff would stop exploding", "UNDO 4"},
            {"i wish i had more wood", "now W give_wish"}, {"I wish i had a saddle", "now W give_wish"}, {"i wish we had a boat", "now E give_wish"},
            {"I wish i was stronger", "always W damage x10"}, {"i wish i could breathe fire", "NOTHING"}, {"I wish we had school off tomorrow", "NOTHING"},
            {"i wish i could find a stronghold", "now W find stronghold"}, {"I wish the end was gone", "always E place_gone the_end"}, {"i wish creepers liked me", "always W mobs_ignore creeper"},
            {"I wish my armor would last forever", "always W unbreakable"}, {"i wish the sun was out", "always E time_day"}, {"I wish i could see in caves", "always W night_vision"},
            {"i wish i was two blocks tall", "always W size x1.11"}};

    /** A world where six wishes went badly. */
    private static WishState cursed() {
        WishState s = new WishState();
        String[][] all = {{"i wish i had a diamond", "always drops_only diamond"}, {"i wish i was strong", "jump drop_hand"}, {"i wish it was day", "always no_sleep"},
                {"i wish i could mine faster", "attack explode"}, {"i wish i never got hungry", "always mob_hostile chicken"}, {"i wish i was a cat", "always disguise cat"}};
        for (int i = 0; i < all.length; i++) {
            String[] w = all[i][1].split(" ");
            s.wishes.add(new WishState.Past(i + 1, "OddSense_", all[i][0], "", "something", false));
            s.rules.add(new Rule(i + 1, w[0], "all", w[1], w.length > 2 ? w[2] : "", "", 1));
        }
        return s;
    }

    /** What a wish comes to in that world: "UNDO ALL", "UNDO 3", "NOTHING" or its first grant. */
    private static String outcome(Wish w) {
        // Word for word means exactly that, unless it's a cure for something the mod did.
        List<Integer> back = w.rules().isEmpty() || w.kind().equals("cure") ? Undo.wanted(cursed(), w.kind().equals("cure") ? new Wish(w.text(), "something_else", "", "", 0, w.who(), w.finePrint()) : w) : List.of();
        if (back.size() > 1) return "UNDO ALL";
        if (!back.isEmpty()) return "UNDO " + back.getFirst();
        List<String> g = Granter.grant(w);
        return g.isEmpty() ? w.kind().equals("more_wishes") ? "more_wishes" : "NOTHING" : g.getFirst();
    }

    /** The real AI. Needs -PwishModel=<the model file>. */
    @Test
    void readsWishes() throws Exception {
        Assumptions.assumeTrue(System.getProperty("wishes.model") != null, "no model given");
        Brain.wake();
        for (int i = 0; i < 600 && !Brain.ready(); i++) Thread.sleep(200);
        assertTrue(Brain.ready(), String.valueOf(Brain.status()));
        System.out.println("@@ first answer ready");
        int others = score("Other players", java.util.Arrays.stream(OTHERS).map(w -> new String[]{Names.find(Wish.tidy(w[0]), "OddSense_", NamesTest.ONLINE).plain(), w[1]}).toArray(String[][]::new));
        int real = score("The user's own", heard(REAL)), seen = score("Seen before", SEEN) + score("Second batch", SECOND) + score("Third batch", THIRD) + score("Fourth batch", NEW), fifth = score("Fifth batch", FIFTH), fresh = score("New", SIXTH);
        assertTrue(seen >= (SEEN.length + SECOND.length + THIRD.length + NEW.length) * 0.95, seen + " of " + (SEEN.length + SECOND.length + THIRD.length + NEW.length) + " seen before");
        assertEquals(REAL.length, real);
        assertEquals(OTHERS.length, others);
        assertTrue(fifth >= FIFTH.length * 0.9, fifth + " of " + FIFTH.length + " from 0.4.0");
        assertTrue(fresh >= SIXTH.length * 0.75, fresh + " of " + SIXTH.length + " new");
    }

    /** Most of those were said out loud, and what the microphone hears gets mended before the AI reads it. */
    private static String[][] heard(String[][] wishes) {
        return java.util.Arrays.stream(wishes).map(w -> new String[]{Sounds.mend(w[0]), w[1]}).toArray(String[][]::new);
    }

    private static int score(String name, String[][] wishes) throws Exception {
        int right = 0;
        long total = 0;
        for (String[] f : wishes) {
            long t = System.nanoTime();
            Wish w = Brain.read(f[0]).get();
            total += System.nanoTime() - t;
            String got = outcome(w);
            boolean ok = w.kind().equals(f[1]) || got.contains(f[1]) || f[1].equals("UNDO") && got.startsWith("UNDO");
            if (ok) right++;
            String line = got.equals("NOTHING") || got.startsWith("UNDO") || w.kind().equals("nothing") ? "" : " -> " + Twists.pick(new Twists.Scene(w, "OddSense", "Tyler", true, w.kind().equals("player_dies")), List.of(), Random.create()).line();
            System.out.printf("@@ %s %-48s %s%s%s%n", ok ? " " : "X", f[0], got + " [" + w.kind() + ", " + w.who() + "]", ok ? "" : " (wanted " + f[1] + "; the AI said " + w.thing() + "/" + w.closest() + ")", line);
        }
        System.out.printf("@@ %s: %d of %d understood, %.2f s each%n", name, right, wishes.length, total / 1e9 / wishes.length);
        return right;
    }
}
