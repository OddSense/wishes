package com.studiobing.wishes;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Turns the words people use ("dogs", "chicken nuggets", "gold") into the game's own items, blocks, mobs and places. */
public final class Things {
    private static final Map<String, String> ITEMS = Map.ofEntries(
            Map.entry("gold", "gold_ingot"), Map.entry("iron", "iron_ingot"), Map.entry("copper", "copper_ingot"),
            Map.entry("netherite", "netherite_ingot"), Map.entry("wood", "oak_log"), Map.entry("log", "oak_log"),
            Map.entry("plank", "oak_planks"), Map.entry("bed", "white_bed"), Map.entry("wool", "white_wool"),
            Map.entry("food", "cooked_beef"), Map.entry("steak", "cooked_beef"), Map.entry("sword", "diamond_sword"),
            Map.entry("pickaxe", "diamond_pickaxe"), Map.entry("axe", "diamond_axe"), Map.entry("shovel", "diamond_shovel"),
            Map.entry("spear", "diamond_spear"), Map.entry("boat", "oak_boat"), Map.entry("door", "oak_door"),
            Map.entry("sign", "oak_sign"), Map.entry("gapple", "golden_apple"), Map.entry("god apple", "enchanted_golden_apple"),
            Map.entry("totem", "totem_of_undying"), Map.entry("pearl", "ender_pearl"), Map.entry("rocket", "firework_rocket"),
            Map.entry("lava", "lava_bucket"), Map.entry("water", "water_bucket"), Map.entry("milk", "milk_bucket"),
            Map.entry("gravel", "gravel"), Map.entry("money", "emerald"), Map.entry("shulker", "shulker_box"),
            Map.entry("cookies", "cookie"), Map.entry("carpet", "white_carpet"),
            Map.entry("notch", "enchanted_golden_apple"), Map.entry("notch apple", "enchanted_golden_apple"), Map.entry("god gapple", "enchanted_golden_apple"), Map.entry("enchanted gapple", "enchanted_golden_apple"), Map.entry("enchanted apple", "enchanted_golden_apple"),
            Map.entry("dripstone", "pointed_dripstone"), Map.entry("stalactite", "pointed_dripstone"), Map.entry("seed", "wheat_seeds"), Map.entry("leaf", "oak_leaves"), Map.entry("leaves", "oak_leaves"), Map.entry("slime", "slime_ball"),
            Map.entry("totem of undime", "totem_of_undying"), Map.entry("totem of undine", "totem_of_undying"), Map.entry("totem of undyne", "totem_of_undying"), Map.entry("totem of dying", "totem_of_undying"), Map.entry("totem of the undying", "totem_of_undying"), Map.entry("totem of immortality", "totem_of_undying"));
    private static final Map<String, String> BLOCKS = Map.ofEntries(Map.entry("cheese", "sponge"), Map.entry("cheese block", "sponge"), Map.entry("wood", "oak_log"), Map.entry("grass", "grass_block"), Map.entry("cobble", "cobblestone"), Map.entry("workbench", "crafting_table"), Map.entry("crafting bench", "crafting_table"),
            Map.entry("hay bale", "hay_block"), Map.entry("hay", "hay_block"), Map.entry("mob spawner", "spawner"), Map.entry("monster spawner", "spawner"), Map.entry("leaf", "oak_leaves"), Map.entry("ocean", "water"), Map.entry("sea", "water"), Map.entry("lake", "water"));
    private static final Map<String, String> MOBS = Map.ofEntries(
            Map.entry("dog", "wolf"), Map.entry("puppy", "wolf"), Map.entry("wolves", "wolf"), Map.entry("kitten", "cat"),
            Map.entry("kitty", "cat"), Map.entry("bunny", "rabbit"), Map.entry("dragon", "ender_dragon"),
            Map.entry("endermen", "enderman"), Map.entry("golem", "iron_golem"), Map.entry("bird", "parrot"),
            Map.entry("fish", "cod"), Map.entry("pony", "horse"), Map.entry("trader", "wandering_trader"));
    private static final Map<String, String> PLACES = Map.ofEntries(
            Map.entry("nether", "the_nether"), Map.entry("hell", "the_nether"), Map.entry("the end", "the_end"),
            Map.entry("end dimension", "the_end"), Map.entry("home", "home"), Map.entry("house", "home"), Map.entry("base", "home"),
            Map.entry("spawn", "spawn"), Map.entry("village", "#village"), Map.entry("stronghold", "stronghold"),
            Map.entry("end portal", "stronghold"), Map.entry("mansion", "mansion"), Map.entry("fortress", "fortress"),
            Map.entry("bastion", "bastion_remnant"), Map.entry("ancient city", "ancient_city"), Map.entry("end city", "end_city"),
            Map.entry("trial chamber", "trial_chambers"), Map.entry("monument", "monument"), Map.entry("mineshaft", "#mineshaft"),
            Map.entry("temple", "desert_pyramid"), Map.entry("pyramid", "desert_pyramid"), Map.entry("outpost", "pillager_outpost"),
            Map.entry("shipwreck", "#shipwreck"), Map.entry("igloo", "igloo"), Map.entry("ruined portal", "#ruined_portal"));

    private Things() {}

    /** The words, the last one also without its plural ending. */
    private static List<String> forms(String words) {
        String w = words.toLowerCase(Locale.ROOT).replace('_', ' ').trim();
        List<String> out = new ArrayList<>(List.of(w));
        if (w.endsWith("ies")) out.add(w.substring(0, w.length() - 3) + "y");
        if (w.endsWith("ves")) out.add(w.substring(0, w.length() - 3) + "f");
        if (w.endsWith("men")) out.add(w.substring(0, w.length() - 3) + "man");
        if (w.endsWith("es")) out.add(w.substring(0, w.length() - 2));
        if (w.endsWith("s")) out.add(w.substring(0, w.length() - 1));
        // "Eyes of ender" and "totems of undying" are plural at the front.
        java.util.regex.Matcher of = java.util.regex.Pattern.compile("^(\\w+?)(?:es|s) (of|o') (.+)$").matcher(w);
        if (of.matches()) {
            out.add(of.group(1) + " " + of.group(2) + " " + of.group(3));
            if (w.startsWith(of.group(1) + "es")) out.add(of.group(1) + "e " + of.group(2) + " " + of.group(3));
        }
        return out;
    }

    private static <T> String find(Registry<T> registry, Map<String, String> nicknames, String words) {
        if (words == null || words.isBlank()) return null;
        for (String f : forms(words)) {
            String id = nicknames.getOrDefault(f, f.replace(' ', '_'));
            Identifier key = Identifier.tryParse(id);
            if (key != null && registry.containsId(key) && !id.equals("air")) return id;
        }
        // Nobody spaces these like the game does: "endstone", "glow stone", "stone brick".
        Map<String, String> names = names(registry);
        for (String f : forms(words)) {
            String id = names.get(squash(f));
            if (id != null) return id;
        }
        return null;
    }

    private static final Map<Registry<?>, Map<String, String>> NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether these words, all of them, are a name for something in the game. */
    static boolean isNamed(String words) {
        return item(words) != null || mob(words) != null || solid(words) != null || group(words) != null || TREE.matcher(words).matches() || EVERYWHERE.matcher(words.toLowerCase(Locale.ROOT)).matches();
    }

    /** Every id in the game of this kind. */
    static java.util.Collection<String> ids(Registry<?> registry) {
        return new java.util.HashSet<>(names(registry).values());
    }

    private static String squash(String words) {
        return words.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Every id in the game without its spaces, and the ones that end in "s" without that too. */
    private static Map<String, String> names(Registry<?> registry) {
        return NAMES.computeIfAbsent(registry, r -> {
            Map<String, String> out = new java.util.HashMap<>(), one = new java.util.HashMap<>();
            for (Identifier id : r.getIds()) {
                if (!id.getNamespace().equals("minecraft") || id.getPath().endsWith("air")) continue;
                String s = squash(id.getPath());
                out.put(s, id.getPath());
                if (s.endsWith("s")) one.put(s.substring(0, s.length() - 1), id.getPath());
            }
            one.forEach(out::putIfAbsent);
            // The names the game shows, where they're more than one word: "Eye of Ender", "Block of Diamond".
            for (Identifier id : r.getIds()) {
                if (!id.getNamespace().equals("minecraft") || id.getPath().endsWith("air")) continue;
                String shown = r == Registries.ITEM ? Registries.ITEM.get(id).getName().getString() : r == Registries.BLOCK ? Registries.BLOCK.get(id).getName().getString() : "";
                if (shown.trim().contains(" ")) out.putIfAbsent(squash(shown), id.getPath());
            }
            return out;
        });
    }

    public static String item(String words) {
        String id = find(Registries.ITEM, ITEMS, words);
        if (id != null || words == null) return id;
        // The game says golden sword, wooden axe and chainmail boots. Nobody else does.
        String w = words.toLowerCase(Locale.ROOT).replace('_', ' ');
        String better = w.replaceAll("\\bpick\\b", "pickaxe").replaceAll("\\bpants\\b", "leggings").replaceAll("\\bhelm\\b", "helmet").replaceAll("\\bswords? of\\b", "sword");
        better = better.replaceAll("\\bgold (?=(sword|pickaxe|axe|shovel|hoe|spear|helmet|chestplate|leggings|boots|apple|carrot|horse armor))", "golden ")
                .replaceAll("\\bwood (?=(sword|pickaxe|axe|shovel|hoe|spear))", "wooden ").replaceAll("\\bchain (?=(helmet|chestplate|leggings|boots))", "chainmail ");
        return better.equals(w) ? null : find(Registries.ITEM, ITEMS, better);
    }

    /** The longest item in {@code text} whose name has {@code word} in it: "netherite" is part of "netherite sword". */
    private static String itemAround(String text, String word) {
        String[] w = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_ ]", " ").trim().split("\\s+");
        for (int len = Math.min(LONGEST, w.length); len > 1; len--) for (int i = 0; i + len <= w.length; i++) {
            String span = String.join(" ", java.util.Arrays.copyOfRange(w, i, i + len));
            if ((" " + span + " ").contains(" " + word.toLowerCase(Locale.ROOT).replace('_', ' ') + " ") && item(span) != null) return item(span);
        }
        return null;
    }

    public static String block(String words) {
        String id = find(Registries.BLOCK, BLOCKS, words);
        return id != null && Registries.BLOCK.get(Identifier.ofVanilla(id)).getDefaultState().isAir() ? null : id;
    }

    public static String mob(String words) {
        String id = find(Registries.ENTITY_TYPE, MOBS, words);
        if (id == null) id = misspelled(words);
        // The game has an unused mob called "giant". Players mean the size.
        if (id == null || id.equals("giant")) return null;
        EntityType<?> type = Registries.ENTITY_TYPE.get(Identifier.ofVanilla(id));
        return type.getSpawnGroup() == net.minecraft.entity.SpawnGroup.MISC && !List.of("villager", "iron_golem", "snow_golem").contains(id) ? null : id;
    }

    private static List<String> mobNames;

    /** "Chikens" and "skelton": one letter off a mob's name, and not a word of its own. */
    private static String misspelled(String words) {
        if (words == null || words.length() < 6 || !words.matches("[A-Za-z]+") || words.toLowerCase(Locale.ROOT).matches("villages?|horsed|creeped|withered")) return null;
        if (mobNames == null) {
            List<String> names = new ArrayList<>();
            for (EntityType<?> t : Registries.ENTITY_TYPE) {
                String n = Registries.ENTITY_TYPE.getId(t).getPath();
                if (t.getSpawnGroup() != net.minecraft.entity.SpawnGroup.MISC && n.length() >= 5 && !n.contains("_")) names.add(n);
            }
            names.add("villager");
            mobNames = names;
        }
        for (String f : forms(words)) for (String n : mobNames) if (f.length() >= 5 && f.charAt(0) == n.charAt(0) && Wish.slip(f, n)) return n;
        return null;
    }

    /** Whether a word is a slip of the finger for a block or mob, so nobody thinks it's a player. */
    static boolean isMisspelled(String word) {
        return misspelled(word) != null || misspelledBlock(word) != null;
    }

    /** The longest name in the game is this many words: "wayfinder armor trim smithing template". */
    private static final int LONGEST = 6;

    /** The longest run of words in {@code text} that {@code look} knows. */
    private static String scan(String text, java.util.function.Function<String, String> look) {
        String[] w = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_ ]", " ").trim().split("\\s+");
        for (int len = Math.min(LONGEST, w.length); len > 0; len--) {
            for (int i = 0; i + len <= w.length; i++) {
                String hit = look.apply(String.join(" ", java.util.Arrays.copyOfRange(w, i, i + len)));
                if (hit != null) return hit;
            }
        }
        return null;
    }

    /** The text without things that only have a mob in their name: slime blocks, shulker boxes, spider eyes, creeper heads. */
    private static String noNamesakes(String text) {
        String[] w = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_ ]", " ").trim().split("\\s+");
        StringBuilder out = new StringBuilder();
        next:
        for (int i = 0; i < w.length; i++) {
            for (int len = Math.min(LONGEST, w.length - i); len > 1; len--) {
                String span = String.join(" ", java.util.Arrays.copyOfRange(w, i, i + len));
                if (mob(span) == null && (block(span) != null || item(span) != null)) {
                    i += len - 1;
                    out.append(" ,");
                    continue next;
                }
            }
            out.append(' ').append(w[i]);
        }
        return out.toString();
    }

    public static String mobIn(String text) {
        return scan(noNamesakes(text), Things::mob);
    }

    /** Mobs players mean together: "zombies" covers husks, "fish" covers salmon. */
    private static final Map<String, List<String>> FAMILIES = Map.of(
            "zombie", List.of("zombie", "husk", "drowned", "zombie_villager"), "skeleton", List.of("skeleton", "stray", "bogged"),
            "spider", List.of("spider", "cave_spider"), "squid", List.of("squid", "glow_squid"), "cod", List.of("cod", "salmon", "tropical_fish", "pufferfish"),
            "slime", List.of("slime", "magma_cube"), "piglin", List.of("piglin", "piglin_brute"), "horse", List.of("horse", "donkey", "mule"));

    /** This mob and its relatives. Somebody who says "cod" means cod, so the other fish only join in for "fish". */
    public static List<String> family(String mob, String text) {
        if (mob.equals("cod") && !text.toLowerCase(Locale.ROOT).contains("fish")) return List.of(mob);
        return FAMILIES.getOrDefault(mob, List.of(mob));
    }

    /** Everything {@code look} knows in the order it was said: "cows were pigs" is [cow, pig]. */
    private static List<String> all(String text, java.util.function.Function<String, String> look) {
        String[] w = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_ ]", " ").trim().split("\\s+");
        List<String> out = new ArrayList<>();
        for (int i = 0; i < w.length; i++) {
            for (int len = Math.min(LONGEST, w.length - i); len > 0; len--) {
                String hit = look.apply(String.join(" ", java.util.Arrays.copyOfRange(w, i, i + len)));
                if (hit == null) continue;
                if (!out.contains(hit)) out.add(hit);
                i += len - 1;
                break;
            }
        }
        return out;
    }

    public static List<String> mobsIn(String text) {
        return all(noNamesakes(text), Things::mob);
    }

    /** Colors players say, and the small flowers the game has in them. Two-block-tall flowers stay out: half of one looks broken. */
    private static final Map<String, List<String>> FLOWERS = Map.of(
            "red", List.of("poppy", "red_tulip"), "blue", List.of("cornflower", "blue_orchid"), "yellow", List.of("dandelion"), "white", List.of("oxeye_daisy", "white_tulip", "lily_of_the_valley", "azure_bluet"),
            "pink", List.of("pink_tulip"), "orange", List.of("orange_tulip", "torchflower"), "purple", List.of("allium"), "black", List.of("wither_rose"), "gray", List.of("closed_eyeblossom"));
    private static final List<String> COLORS = List.of("light_blue", "light_gray", "red", "blue", "yellow", "white", "pink", "orange", "purple", "black", "gray", "green", "lime", "cyan", "magenta", "brown");

    /** Several blocks under one word, like "red flowers", "tulips" or "ores". Its rule name starts with "#". */
    private static String group(String words) {
        String w = words.toLowerCase(Locale.ROOT).trim();
        if (w.matches("(small )?flowers?")) return "#flowers";
        if (w.matches("tulips?")) return "#tulips";
        if (w.matches("ores?")) return "#ores";
        if (w.matches("leaves|leafs")) return "#leaves";
        if (w.matches("logs?|wood")) return "#logs";
        if (w.matches("wool|planks|glass|concrete|terracotta|beds?|carpets?")) return "#" + w.replaceAll("^(bed|carpet)s$", "$1");
        for (String c : FLOWERS.keySet()) if (w.matches(c + " flowers?")) return "#" + c + "_flowers";
        return null;
    }

    private static boolean inGroup(String group, String id) {
        return switch (group) {
            case "#flowers" -> FLOWERS.values().stream().anyMatch(l -> l.contains(id));
            case "#tulips" -> id.endsWith("_tulip") && !id.startsWith("potted");
            case "#ores" -> id.endsWith("_ore") || id.equals("ancient_debris");
            case "#leaves" -> id.endsWith("_leaves");
            case "#logs" -> id.endsWith("_log");
            case "#wool", "#planks", "#concrete", "#terracotta", "#bed", "#carpet" -> id.endsWith("_" + group.substring(1)) || id.equals(group.substring(1));
            case "#glass" -> id.equals("glass") || id.endsWith("_stained_glass");
            default -> group.endsWith("_flowers") && FLOWERS.getOrDefault(group.substring(1, group.length() - 8), List.of()).contains(id);
        };
    }

    /** One real block to stand for a word that may mean several: "blue flowers" is a cornflower. */
    public static String one(String block) {
        return switch (block) {
            case GROUND -> "dirt";
            case TREES, "#logs" -> "oak_log";
            case "#flowers" -> "poppy";
            case "#tulips" -> "red_tulip";
            case "#ores" -> "iron_ore";
            case "#leaves" -> "oak_leaves";
            case "#planks" -> "oak_planks";
            case "#glass" -> "glass";
            case "#terracotta" -> "terracotta";
            case "#wool", "#concrete", "#bed", "#carpet" -> "white_" + block.substring(1);
            default -> block.startsWith("#") ? FLOWERS.get(block.substring(1, block.length() - 8)).getFirst() : block;
        };
    }

    /** "Tulips were pink": the same block in another color, or the nearest thing the game has. */
    private static String dyed(String block, String color) {
        if (block.equals("#flowers") || block.endsWith("_flowers") || FLOWERS.values().stream().anyMatch(l -> l.contains(block)) && !block.endsWith("_tulip")) {
            return FLOWERS.containsKey(color) ? FLOWERS.get(color).getFirst() : null;
        }
        if (block.equals("#leaves") && color.equals("pink")) return "cherry_leaves";
        String base = block.replace("#", "");
        for (String c : COLORS) if (base.startsWith(c + "_")) base = base.substring(c.length() + 1);
        for (String id : List.of(color + "_" + base.replaceAll("s$", ""), color + "_stained_" + base, color + "_concrete")) if (Registries.BLOCK.containsId(Identifier.ofVanilla(id))) return id;
        return null;
    }

    /** The color at the end of "tulips to be pink" or "all grass was blue", or null. */
    private static String color(String text) {
        java.util.regex.Matcher m = Pattern.compile("\\b(?:was|were|be|became|turned|turn|colored|instead of being|looked)\\s+(?:all\\s+|just\\s+|bright\\s+|dark\\s+|really\\s+)*(light blue|light gray|[a-z]+)\\b(?!\\s+[a-z]*(?:flower|tulip|wool|concrete|glass|bed|block|carpet|terracotta))").matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String c = m.group(1).replace(' ', '_').replace("grey", "gray");
            if (COLORS.contains(c)) return c;
        }
        return null;
    }

    // --- Things that aren't mobs but can still turn up out of nowhere ---

    private static final Pattern SPECIAL = Pattern.compile("\\b(?:(tnt|dynamite|bombs?|nukes?|explosives?)|(lightning)|(anvils?)|(arrows?)|(fireballs?|meteors?|asteroids?)|((?:pointed )?dripstones?|stalactites?))\\b", Pattern.CASE_INSENSITIVE);

    /** "tnt", "lightning", "anvil", "arrow", "fireball", an item, or null. */
    public static String droppable(String text) {
        java.util.regex.Matcher m = SPECIAL.matcher(text);
        if (m.find()) return m.group(1) != null ? "tnt" : m.group(2) != null ? "lightning" : m.group(3) != null ? "anvil" : m.group(4) != null ? "arrow" : m.group(5) != null ? "fireball" : "pointed_dripstone";
        String item = scan(text, s -> s.length() < 3 || s.matches("snow|rain|water|light|spawn.*|sky") ? null : item(s));
        return item;
    }

    public static boolean isSpecial(String drop) {
        return List.of("tnt", "lightning", "anvil", "arrow", "fireball", "pointed_dripstone").contains(drop);
    }

    /** Stands for whatever the ground is made of, for "everything was diamond" and "the floor was lava". */
    public static final String GROUND = "#ground";
    public static final String TREES = "#trees";
    private static final Pattern TREE = Pattern.compile("\\b(trees?|forests?)\\b");
    private static final java.util.Set<String> GROUND_BLOCKS = java.util.Set.of("dirt", "grass_block", "coarse_dirt", "podzol", "mud", "stone", "deepslate", "granite", "diorite", "andesite",
            "tuff", "sand", "red_sand", "sandstone", "gravel", "clay", "snow_block", "calcite", "netherrack", "basalt", "blackstone", "soul_sand", "soul_soil", "end_stone", "terracotta");
    private static final Pattern EVERYWHERE = Pattern.compile("everything|every block(?! of)|all blocks(?! of)|all the blocks(?! of)|the world|whole world|the ground|the floor|floor|ground|the earth");

    /** Air, cave air and the rest, as the block a wish changes. */
    public static final String AIR = "air";
    /** "All air was water": air turning into something. "Stone was air" is the other way round and means gone. */
    private static final Pattern AIR_FIRST = Pattern.compile("\\b(?<!my |your |his |her |their |our )air(?: blocks?)?(?: (?:in|of) the (?:whole )?world| everywhere| in minecraft)?\\s+(?:was|were|is|are|turned|turns|turn|became|become|would be|could be|to be|be|got|changed)\\b");

    /** "Was air", "turned into nothing": the same as wishing it gone. */
    private static final Pattern NOTHING = Pattern.compile("\\b(?:was|were|be|became|become|turned|turn|turns|into|to|just|of|like)\\s+(?:just\\s+|only\\s+|all\\s+|pure\\s+|thin\\s+|into\\s+|to\\s+|made\\s+(?:out\\s+)?of\\s+)*(?:air|nothing|nothingness|void|the void|empty|emptiness)\\b", Pattern.CASE_INSENSITIVE);

    public static boolean isNothing(String text) {
        return NOTHING.matcher(text).find();
    }

    /** Words around the blocks in a wish, never a misspelled block themselves. */
    private static final java.util.Set<String> PLAIN = java.util.Set.of("wish", "was", "were", "all", "turned", "to", "into", "be", "became", "become", "the", "a", "an", "of", "made", "just", "is", "are", "every", "and",
            "would", "could", "i", "we", "it", "in", "on", "that", "for", "gone", "instead", "with", "world", "stop", "store", "started", "strong", "string", "travel");

    /** "Obsidain" and "end stoen": one letter off a block's name. */
    private static String misspelledBlock(String words) {
        for (String w : words.split(" ")) if (PLAIN.contains(w)) return null;
        String said = squash(words);
        if (said.length() < 5) return null;
        String best = null;
        for (var e : names(Registries.BLOCK).entrySet()) {
            String n = e.getKey();
            // The shortest name wins, so a slip in "gravel" never becomes something rarer.
            if (n.length() >= 5 && n.charAt(0) == said.charAt(0) && Wish.slip(said, n) && (best == null || e.getValue().length() < best.length() || e.getValue().length() == best.length() && e.getValue().compareTo(best) < 0)) best = e.getValue();
        }
        return best;
    }

    /**
     * The blocks a wish is about, what changes first. Exact names come first, then slips of the finger, and only then
     * the AI's guess, for things the game doesn't have: "all stone was cheese".
     */
    public static List<String> blocks(String text, boolean change, String thing, String closest) {
        List<String> out = blocksIn(text, false);
        int need = change ? 2 : 1;
        if (out.size() < need) {
            List<String> loose = blocksIn(text, true);
            if (loose.size() > out.size()) out = loose;
        }
        if (change && out.size() == 1 && !isNothing(text)) {
            String has = out.getFirst();
            for (String guess : List.of(closest, thing)) {
                String b = guess.isBlank() ? null : solid(guess);
                if (b == null || sameBlock(has, b) || has.equals(b)) continue;
                // Which side of "was" the known one is on says which one is missing.
                String[] sides = text.split("(?i)\\b(?:was|were|turned|became|would be|to be|made (?:out )?of|into)\\b", 2);
                if (sides.length < 2 || sides[1].trim().split("\\s+").length > 3) break;
                return blocksIn(sides[0], true).isEmpty() ? List.of(b, has) : List.of(has, b);
            }
        }
        return out;
    }

    public static List<String> blocks(Wish w) {
        return blocks(w.text(), w.kind().equals("change_block"), w.thing(), w.closest());
    }

    /** The blocks in a "this was that" wish, in order. */
    private static List<String> blocksIn(String text, boolean loose) {
        List<String> out = new ArrayList<>();
        String t = text.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher m = AIR_FIRST.matcher(t);
        if (m.find()) {
            out.add(AIR);
            t = t.substring(m.end());
        }
        m = EVERYWHERE.matcher(t);
        if (m.find()) {
            out.add(GROUND);
            t = t.substring(m.end());
        }
        if (TREE.matcher(t).find()) {
            out.add(TREES);
            t = TREE.matcher(t).replaceAll(" ");
        }
        for (String b : all(t, s -> s.length() < 3 || s.equals("light") ? null : group(s) != null ? group(s) : solid(s) != null ? solid(s) : loose ? misspelledBlock(s) : null)) if (!out.contains(b)) out.add(b);
        String color = color(t);
        if (out.size() == 1 && color != null) {
            String b = dyed(out.getFirst(), color);
            if (b != null) out.add(b);
        }
        return out;
    }

    /** The block or blocks that exactly these words name, misspelled or not, or null. */
    static String named(String words) {
        if (words.length() < 3) return null;
        if (TREE.matcher(words).matches()) return TREES;
        if (group(words) != null) return group(words);
        // "Dirt blocks" is dirt.
        String bare = words.replaceFirst("(?<=.) blocks?$", "");
        if (group(bare) != null) return group(bare);
        String b = solid(words);
        if (b == null) b = solid(bare);
        return b != null ? b : misspelledBlock(bare);
    }

    /** A block for a word that may only be a material: "diamond" is a diamond block. */
    public static String solid(String words) {
        String b = block(words);
        if (b != null) return b;
        // "Snow block" is already a whole name; "a block" isn't one.
        for (String f : forms(words)) if ((b = block(f + " block")) != null) return b;
        return null;
    }

    public static boolean sameBlock(String rule, String id) {
        if (rule.startsWith("#") && inGroup(rule, id)) return true;
        // What players call oak wood is mostly the logs in a tree.
        if (rule.endsWith("_wood") && id.equals(rule.replace("_wood", "_log"))) return true;
        return rule.equals(id) || rule.equals(TREES) && (id.endsWith("_log") || id.endsWith("_leaves") || id.equals("crimson_stem") || id.equals("warped_stem")) || rule.equals(GROUND) && GROUND_BLOCKS.contains(id) || rule.endsWith("_ore") && id.equals("deepslate_" + rule);
    }

    private static final Pattern VALUABLE = Pattern.compile("diamond|netherite|emerald|gold|iron_(ingot|block)|raw_iron|_ore$|ancient_debris|beacon|totem|elytra|nether_star|enchanted|dragon|shulker|trident|"
            + "mace|heavy_core|spawner|conduit|ender_(pearl|eye|chest)|experience_bottle|trial_key|template|music_disc|lapis_block|redstone_block|coal_block");

    /** Worth enough that getting it for free, or over and over, would ruin the game. */
    public static boolean valuable(Item item) {
        return VALUABLE.matcher(Registries.ITEM.getId(item).getPath()).find() || item.getComponents().getOrDefault(DataComponentTypes.RARITY, net.minecraft.util.Rarity.COMMON) != net.minecraft.util.Rarity.COMMON;
    }

    public static String blockIn(String text) {
        return scan(text, s -> s.length() < 3 ? null : block(s));
    }

    public static String itemIn(String text) {
        return scan(text, s -> s.length() < 3 ? null : item(s));
    }

    /** "End stone" and "nether wart" are things, not places. */
    private static final Pattern FROM_THERE = Pattern.compile("\\b(the\\s+)?(nether|end)[\\s_]*(?=(stones?|crystals?|rods?|bricks?|warts?|quartz|stars?|gold|sprouts?)\\b)", Pattern.CASE_INSENSITIVE);

    public static String place(String text) {
        return scan(FROM_THERE.matcher(text).replaceAll(" "), s -> {
            for (String f : forms(s)) if (PLACES.containsKey(f)) return PLACES.get(f);
            return null;
        });
    }

    public static boolean isKnown(String words) {
        return item(words) != null || mob(words) != null || block(words) != null || place(words) != null;
    }

    public static String firstOf(String text, String... words) {
        String t = text.toLowerCase(Locale.ROOT);
        for (String w : words) if (t.contains(w)) return w;
        return "";
    }

    /** What to hand over for an item wish, one of each. Made-up things become the nearest real item with the wished-for name on it. Empty if nothing fits. */
    public static List<ItemStack> stacks(Wish wish) {
        List<ItemStack> whole = Belongings.stacks(wish);
        if (whole != null) return whole;
        ItemStack brew = Gear.potion(wish.text());
        if (brew != null) return List.of(brew);
        // Without "sharpness 255" and such, which are put on later.
        String said = Gear.bare(wish.thing()), text = Gear.bare(wish.text());
        List<ItemStack> out = new ArrayList<>();
        String material = firstOf(wish.text(), "netherite", "diamond", "iron", "gold", "copper", "chain", "leather");
        // "Diamond armor" is four things, but "armor stand" and "wolf armor" are one.
        boolean one = item(said) != null || item(wish.closest()) != null && (said.contains("stand") || said.contains("trim") || said.contains("wolf") || said.contains("horse"));
        if (!one && wish.says("armor", "armour", "gear")) {
            String m = material.isEmpty() ? "diamond" : material.equals("gold") ? "golden" : material.equals("chain") ? "chainmail" : material;
            for (String part : List.of("helmet", "chestplate", "leggings", "boots")) out.add(new ItemStack(get(m + "_" + part)));
            if (!wish.says("gear")) return out;
        }
        if (!one && wish.says("tool", "gear")) {
            String m = material.isEmpty() || material.equals("chain") || material.equals("leather") ? "diamond" : material.equals("gold") ? "golden" : material;
            for (String part : List.of("sword", "pickaxe", "axe", "shovel")) out.add(new ItemStack(get(m + "_" + part)));
            return out;
        }
        String id = said.isEmpty() ? null : itemAround(text, said);
        if (id == null) id = item(said);
        boolean madeUp = false;
        if (id == null && said.isEmpty()) id = itemIn(text);
        if (id == null) {
            madeUp = !said.isEmpty();
            id = item(Gear.bare(wish.closest()));
        }
        if (id == null) id = said.isEmpty() ? null : scan(said, s -> item("cooked " + s));
        if (id == null) id = itemIn(said);
        if (id == null) return List.of();
        ItemStack stack = new ItemStack(get(id));
        if (madeUp) stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(title(said)).setStyle(Style.EMPTY.withItalic(false)));
        out.add(stack);
        return out;
    }

    /** The same, with every enchantment and name that was asked for. Enchantments belong to a world, so this needs one. */
    public static List<ItemStack> stacks(Wish wish, net.minecraft.registry.RegistryWrapper.WrapperLookup game) {
        List<ItemStack> all = stacks(wish);
        boolean alone = all.stream().map(ItemStack::getItem).distinct().count() == 1;
        return all.stream().map(s -> Gear.dress(s, wish.text(), alone, game)).toList();
    }

    public static Item get(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null || !Registries.ITEM.containsId(key) ? Items.PAPER : Registries.ITEM.get(key);
    }

    public static EntityType<?> type(String id) {
        return Registries.ENTITY_TYPE.get(Identifier.ofVanilla(id));
    }

    public static String title(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.split(" ")) if (!w.isEmpty()) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }

    public static String words(String id) {
        return id.replace("#", "").replace('_', ' ').replaceAll("\\btnt\\b", "TNT");
    }

    public static String plural(String id) {
        String w = words(id);
        if (w.matches(".*(sheep|cod|salmon|fish|squid|seeds|leggings|boots|planks|stairs|glass|ice|TNT|leaves|concrete|terracotta|mud|snow|lightning|grass|bread|netherrack|deepslate|tuff|granite|diorite|andesite|basalt|calcite|clay|podzol|mycelium|bamboo|honey|flesh|sand|gravel|dirt|kelp|string|beef|wood|wool|leather|obsidian|cobblestone|stone|armor|water|lava)$")) return w;
        if (w.endsWith("man")) return w.substring(0, w.length() - 3) + "men";
        if (w.endsWith("wolf")) return w.substring(0, w.length() - 1) + "ves";
        if (w.endsWith("y") && !w.matches(".*[aeiou]y")) return w.substring(0, w.length() - 1) + "ies";
        if (w.matches(".*(s|x|ch|sh)$")) return w + "es";
        return w + "s";
    }
}
