package com.studiobing.wishes;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import net.minecraft.block.Block;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.EmptyBlockView;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks the price of a wish. Every twist in twists.json belongs to one kind of wish, so it always follows from what
 * was asked for; the blanks in it ({animal}, {action}...) are filled at random, and one that was already used in this
 * world never comes up the same way again.
 */
public final class Twists {
    private record Raw(@SerializedName("for") String kind, List<String> flags, String say, @SerializedName("do") List<String> rules) {}

    /** A twist with its blanks filled in. */
    public record Twist(String key, String line, List<String> rules, Set<String> flags) {}

    /** What the mod knows while filling in blanks. */
    public record Scene(Wish wish, String me, String friend, boolean friendsOnline, boolean named) {}

    private static final List<Raw> ALL = load();
    private static final Pattern BLANK = Pattern.compile("\\{(\\w+)}");

    private static final List<String> ANIMALS = List.of("cow", "pig", "sheep", "chicken", "rabbit", "goat", "fox", "cat", "parrot", "turtle",
            "frog", "horse", "llama", "camel", "armadillo", "bee", "panda");
    private static final List<String> COMMON_ANIMALS = List.of("cow", "pig", "sheep", "chicken");
    private static final List<String> MONSTERS = List.of("zombie", "skeleton", "creeper", "spider", "witch", "slime", "husk", "stray", "cave_spider",
            "silverfish", "vindicator", "pillager", "endermite", "enderman", "bogged");
    private static final List<String> COMMON_MONSTERS = List.of("zombie", "skeleton", "creeper", "spider");
    private static final List<String> COMMON_BLOCKS = List.of("dirt", "stone", "grass_block", "sand", "deepslate", "oak_log", "cobblestone");
    private static final List<String> WEIRD_BLOCKS = List.of("tnt", "slime_block", "magma_block", "cobweb", "powder_snow", "honey_block", "ice", "soul_sand");
    /** Everyday things a wish can take out of the game along with the one wished away. */
    private static final List<String> USEFUL = List.of("bread", "arrow", "coal", "apple", "string", "leather", "feather", "bone", "flint", "paper");
    private static final List<String> JUNK = List.of("rotten_flesh", "dirt", "stick", "wheat_seeds", "poisonous_potato", "dead_bush", "string", "kelp", "clay_ball");
    /** What sets off an "every ..." twist, and how the mod says it. */
    private static final Map<String, String> ACTIONS = Map.of("jump", "jump", "crouch", "crouch", "eat", "bite", "mine", "block mined",
            "attack", "hit", "open", "chest opened", "chat", "message");

    private static final Set<String> HURTS = Set.of("hurt", "ignite", "explode", "lightning", "anvil", "ground_hurts", "sun_burns", "water_burns",
            "fish", "hunted", "coveted", "blind_dark", "blind_day", "horde");
    private static final Set<String> NEEDS_FRIENDS = Set.of("kill_friend", "hurt_friend", "launch_friends", "rob", "summon_friends", "swap", "link_damage", "pass_on", "summon_to_wisher");

    private Twists() {}

    private static List<Raw> load() {
        try (Reader in = new InputStreamReader(Twists.class.getResourceAsStream("/wishes/twists.json"), StandardCharsets.UTF_8)) {
            return List.of(new Gson().fromJson(in, Raw[].class));
        } catch (IOException e) {
            throw new IllegalStateException("twists.json is missing", e);
        }
    }

    public static Set<String> kinds() {
        Set<String> out = new java.util.TreeSet<>();
        for (Raw r : ALL) out.add(r.kind);
        return out;
    }

    /** Every twist for one kind, blanks filled, for tests. */
    public static List<Twist> everyFor(String kind, Scene scene, Random random) {
        List<Twist> out = new ArrayList<>();
        for (Raw r : ALL) if (r.kind.equals(kind)) {
            Twist t = fill(r, scene, random);
            if (t != null) out.add(t);
        }
        return out;
    }

    public static Twist pick(Scene scene, List<String> used, Random random) {
        Twist t = null;
        // Many prices roll something of their own. Another roll beats the same one twice.
        for (int i = 0; i < 12; i++) if ((t = roll(scene, used, random)) == null || !used.contains(t.key + t.rules)) return t;
        return t;
    }

    private static Twist roll(Scene scene, List<String> used, Random random) {
        List<Twist> fresh = new ArrayList<>(), seen = new ArrayList<>(), old = new ArrayList<>();
        // A wish about somebody else has its own prices: "The hearts shrank too" makes no sense to a wisher who didn't shrink.
        String kind = kindFor(scene.wish);
        for (Raw r : ALL) {
            boolean own = r.kind.equals(kind);
            // Only twists about this very wish. 0.2.0 mixed in some that fit any wish, and frogs for pink tulips made no sense to anyone.
            if (!own) continue;
            Twist t = fill(r, scene, random);
            // A price can't hand out the way to the End either.
            if (t == null || Dragon.on() && Dragon.refused(scene.wish, t.rules()) != null) continue;
            if (used.contains(t.key + t.rules)) old.add(t);
            else (used.contains(t.key) ? seen : fresh).add(t);
        }
        List<Twist> from = !fresh.isEmpty() ? fresh : !seen.isEmpty() ? seen : old;
        // Every loophole closed at once: well played.
        if (from.isEmpty()) return null;
        return from.get(random.nextInt(from.size()));
    }

    static String kindFor(Wish w) {
        boolean others = w.who().equals("another_player") || w.who().equals("friends");
        return others && !Set.of("player_dies", "player_leaves", "friends_behave", "undo").contains(w.kind()) && Granter.grant(w).stream().anyMatch(r -> r.contains(" T ") || r.contains(" F ")) ? "for_friend" : w.kind();
    }

    private static Twist fill(Raw raw, Scene scene, Random random) {
        Wish wish = scene.wish;
        // "free" twists cost the wisher nothing, "cheap" ones hand out more of the item. Neither goes with something worth a lot.
        if ((raw.flags.contains("free") || raw.flags.contains("cheap")) && Granter.isStrong(wish)) return null;
        for (String rule : raw.rules) {
            String[] w = rule.split(" ");
            boolean onFriends = w[1].equals("F") || w[1].equals("R") || w[1].equals("T") && !scene.named;
            if (!scene.friendsOnline && (onFriends || NEEDS_FRIENDS.contains(w[2]))) return null;
            // Loopholes the player closed.
            // The third word matters too: "jump W hurt_friend" is set off by the wisher and lands on a friend.
            if (wish.finePrint().contains("must_not_hurt_friends") && (!w[1].equals("W") || NEEDS_FRIENDS.contains(w[2]))) return null;
            if (wish.finePrint().contains("no_mobs") && (w[2].equals("spawn") || w[2].startsWith("mob_") || w[2].equals("hunted"))) return null;
            if (wish.finePrint().contains("must_not_hurt_me") && !onFriends && HURTS.contains(w[2])) return null;
        }
        if ((raw.say.contains("{friend}") || raw.flags.contains("friend")) && !scene.friendsOnline) return null;
        if (raw.flags.contains("stolen") && wish.finePrint().contains("must_be_mine")) return null;

        Map<String, String> blanks = new HashMap<>();
        Item item = wish.kind().equals("get_item") ? Things.stacks(wish).getFirst().getItem() : null;
        if (item != null) blanks.put("item", net.minecraft.registry.Registries.ITEM.getId(item).getPath());
        if (raw.flags.contains("food") && (item == null || !item.getComponents().contains(DataComponentTypes.FOOD))) return null;
        if (raw.flags.contains("cube")) {
            if (!(item instanceof BlockItem b) || !Block.isShapeFullCube(b.getBlock().getDefaultState().getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN))) return null;
        }
        String mob = Granter.mob(wish);
        if (mob != null) blanks.put("mob", mob);
        blanks.put("mob_meat", mob == null ? "beef" : switch (mob) {
            case "pig" -> "porkchop";
            case "chicken" -> "chicken";
            case "sheep" -> "mutton";
            case "rabbit" -> "rabbit";
            case "cod", "salmon" -> mob;
            default -> "beef";
        });
        String block = Granter.block(wish);
        if (block != null) blanks.put("block", Things.one(block));
        // "I wish diamond ore was gone" shouldn't end with a bag full of diamond ore.
        if (block != null && raw.flags.contains("cheap") && raw.rules.toString().contains("{block}") && Things.valuable(Things.get(Things.one(block)))) return null;
        if (wish.kind().equals("change_block") && Things.blocks(wish).size() > 1) {
            String into = Things.one(Things.blocks(wish).get(1));
            blanks.put("into", into);
            // Lava with every step would be the last step.
            if (raw.flags.contains("dry") && net.minecraft.registry.Registries.BLOCK.get(net.minecraft.util.Identifier.ofVanilla(into)).getDefaultState().getFluidState().isEmpty() == false) return null;
        }
        // "item" twists hand the block over, so it has to be one that can be held.
        for (String b : List.of("block", "into")) if (raw.flags.contains("item") && raw.rules.toString().contains("{" + b + "}") && (!net.minecraft.registry.Registries.ITEM.containsId(net.minecraft.util.Identifier.ofVanilla(blanks.getOrDefault(b, "air"))) || blanks.getOrDefault(b, "air").equals(Things.AIR))) return null;
        // What all the air turned into is everywhere, so a price for touching it would never stop.
        if (raw.flags.contains("avoidable") && Things.AIR.equals(block)) return null;
        String drop = wish.kind().equals("spawn_thing") ? Things.isSpecial(wish.thing()) ? wish.thing() : net.minecraft.registry.Registries.ITEM.getId(Things.stacks(wish).getFirst().getItem()).getPath() : null;
        if (drop != null) blanks.put("drop", drop);
        if (raw.flags.contains("tnt") && !"tnt".equals(drop)) return null;
        if (!named(raw, wish, blanks, random)) return null;
        // What a wish to get hurt does, a bit weaker, for doing it again and again.
        if (wish.kind().equals("hurt_me")) blanks.put("again", switch (Granter.grant(wish).getFirst().split(" ")[2]) {
            case "lightning" -> "lightning";
            case "ignite" -> "ignite x4";
            case "anvil" -> "anvil";
            case "launch" -> "launch x1.6";
            case "hurt", "kill" -> "hurt x3";
            default -> "explode x2.5";
        });
        // Looking for a place and looking for an ore go wrong in different ways.
        if (raw.flags.contains("place") && Things.place(wish.text()) == null) return null;
        if ("all".equals(mob) && raw.rules.stream().anyMatch(r -> r.contains("{mob}") && !r.contains(" mob_"))) return null;
        if ("all".equals(mob) && raw.say.contains("{mob")) return null;
        // Rules that change a mob everywhere should name one people actually meet.
        boolean wide = raw.rules.stream().anyMatch(r -> r.contains(" mob_"));
        blanks.put("animal", other(wide ? COMMON_ANIMALS : ANIMALS, mob, random));
        blanks.put("monster", other(wide ? COMMON_MONSTERS : MONSTERS, mob, random));
        blanks.put("common", other(COMMON_BLOCKS, block, random));
        blanks.put("weird", other(WEIRD_BLOCKS, block, random));
        blanks.put("junk", other(JUNK, blanks.get("item"), random));
        blanks.put("useful", other(USEFUL, wish.kind().equals("remove_item") ? wish.closest() : null, random));
        blanks.put("place_mob", List.of("the_end", "ender_dragon", "end_crystal").contains(String.valueOf(Granter.place(wish))) ? "enderman" : other(List.of("blaze", "piglin_brute", "magma_cube", "hoglin", "wither_skeleton"), null, random));
        List<String> actions = List.copyOf(new java.util.TreeSet<>(ACTIONS.keySet()));
        String action = actions.get(random.nextInt(actions.size()));
        blanks.put("action", action);
        blanks.put("act", ACTIONS.get(action));

        List<String> rules = new ArrayList<>();
        for (String r : raw.rules) {
            String done = put(r, blanks);
            if (done.contains("{")) return null;
            rules.add(done);
        }
        Map<String, String> words = new HashMap<>();
        blanks.forEach((k, v) -> {
            String one = Things.words(v), many = Things.plural(v);
            words.put(k, one);
            words.put(k + "s", many);
            words.put(Things.title(k), Things.title(one));
            words.put(Things.title(k) + "s", capital(many));
        });
        words.put("friend", scene.friend);
        words.put("me", scene.me);
        String line = put(raw.say, words);
        return line.contains("{") ? null : new Twist(raw.say, line, rules, Set.copyOf(raw.flags));
    }

    private static final List<String> SIDE_EFFECTS = List.of("hunger", "weakness", "mining_fatigue", "glowing", "unluck");

    /** Fills in what a wish that was read word for word is about. False if this price doesn't go with it. */
    private static boolean named(Raw raw, Wish wish, Map<String, String> blanks, Random random) {
        String thing = wish.thing(), rules = raw.rules.toString();
        blanks.put("side", other(SIDE_EFFECTS, thing, random));
        if (wish.rules().isEmpty()) return true;
        switch (wish.kind()) {
            case "get_effect" -> blanks.put("effect", thing);
            case "change_area" -> {
                blanks.put("into", thing);
                String[] w = wish.rules().getFirst().split(" ");
                blanks.put("area", String.join(" ", w[2], w[3], w[4]));
            }
            case "get_attribute" -> {
                String rule = wish.rules().getFirst();
                String[] w = rule.split(" ");
                blanks.put("attribute", w[2].equals("attribute") ? w[3].replace(">times", ":times") : w[3].substring(w[3].indexOf('>') + 1));
                blanks.put("value", w[4]);
                // It's on mobs already.
                if (rules.contains("mob_attribute") && w[2].equals("mob_attribute")) return false;
            }
            case "game_rule" -> {
                // A price that changes the rule the wish just changed would undo it.
                for (String g : wish.rules()) if (rules.contains("game_rule " + g.split(" ")[3].split(">")[0] + ">")) return false;
            }
            case "player_leaves" -> {
                // Going along with everybody who leaves anyway is no price.
                String gone = wish.rules().getFirst().split(" ")[1];
                if (rules.contains(" leave") && (gone.equals("E") || rules.contains(gone + " leave"))) return false;
            }
            case "get_ill" -> {
                blanks.put("ill", wish.rules().getFirst().split(" ")[3]);
                String more = Ills.another(wish.rules().stream().map(r -> r.split(" ")[3]).toList(), random);
                if (more != null) blanks.put("another", more);
                // Everybody has it already.
                if (raw.flags.contains("friend") && !wish.who().equals("me")) return false;
            }
            case "lose_limb" -> {
                List<String> gone = wish.rules().stream().map(r -> r.split(" ")[3]).toList();
                List<String> left = List.of("left_arm", "right_arm", "left_leg", "right_leg").stream().filter(l -> !gone.contains(l)).toList();
                blanks.put("limb", gone.getFirst());
                if (!left.isEmpty()) blanks.put("another", left.get(random.nextInt(left.size())));
            }
            case "cure" -> {
                String id = wish.rules().getFirst().split(" ")[3];
                if (!id.startsWith("effect:") && !id.equals("all") && !id.contains("*") && !id.contains("?")) blanks.put("lost", (Ills.isLimb(id) ? "limb " + id.substring(5) : "ill " + id));
            }
            case "change_mob" -> {
                // A cow can't be blue or lay its eggs any faster.
                if (rules.contains(" also ") && wish.rules().toString().matches(".*mob_(color|eggs|gone|grown).*")) return false;
            }
            default -> { }
        }
        return true;
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String put(String text, Map<String, String> blanks) {
        Matcher m = BLANK.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(blanks.getOrDefault(m.group(1), m.group())));
        return m.appendTail(out).toString();
    }

    private static String other(List<String> from, String not, Random random) {
        String pick;
        do pick = from.get(random.nextInt(from.size())); while (pick.equals(not));
        return pick;
    }
}
