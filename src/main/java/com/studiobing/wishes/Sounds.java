package com.studiobing.wishes;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Speech recognition writes down real words, and Minecraft is full of made-up ones: a pickaxe comes back as a "pig axe"
 * and a lodestone as a "load stone". Where a wish has room for a thing from the game and names none, this finds the
 * thing that sounds the same. Only for spoken wishes: whoever types "house" doesn't mean a horse.
 */
public final class Sounds {
    /** Too short to compare by sound without turning real words into something else, so these are spelled out. */
    private static final Map<String, String> SHORT = Map.ofEntries(Map.entry("maze", "mace"), Map.entry("mase", "mace"), Map.entry("amaze", "mace"), Map.entry("keg", "cake"), Map.entry("stake", "steak"), Map.entry("stag", "steak"),
            Map.entry("bet", "bed"), Map.entry("guest", "ghast"), Map.entry("guests", "ghasts"), Map.entry("gust", "ghast"), Map.entry("gusts", "ghasts"), Map.entry("gas", "ghast"), Map.entry("aghast", "ghast"), Map.entry("tough", "tuff"),
            Map.entry("with her", "wither"), Map.entry("with a", "wither"), Map.entry("with hers", "withers"), Map.entry("weathers", "withers"), Map.entry("vex is", "vexes"), Map.entry("vexas", "vexes"), Map.entry("vexus", "vexes"), Map.entry("kriking", "creaking"),
            Map.entry("creeking", "creaking"), Map.entry("creekings", "creaking"), Map.entry("squids", "squid"), Map.entry("sheeps", "sheep"), Map.entry("b", "bees"), Map.entry("bs", "bees"), Map.entry("mushrooms", "mooshrooms"), Map.entry("beau", "bow"),
            Map.entry("lamas", "llamas"), Map.entry("yamas", "llamas"), Map.entry("cape", "cake"), Map.entry("state", "steak"), Map.entry("upper", "hopper"), Map.entry("snippers", "sniffers"), Map.entry("bogd", "bogged"));
    private static final List<String> NUMBERS = List.of("two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty");

    private static final Pattern HAVE = Pattern.compile("(?i)(.*?\\bwish (?:that )?(?:i|we|my \\w+|\\w+) (?:just |really |only |already )?had |.*?\\bwish for )((?:a|an|some|the|\\d+)\\b ?)?(.+)");
    private static final Pattern SPAWN = Pattern.compile("(?i)(.*?\\bwish (?:that )?(?:a |an |the )?)(.+?) ?(?:s?spawn(?:ed|s)?|s? born)\\b(.*)");
    private static final Pattern ALL = Pattern.compile("(?i)(.*?\\bwish (?:that )?(?:all|every|every single) (?:of )?(?:the )?)(.+?)( (?:was|were|is|are|turned into|turned to|became|would be|was made of|were made of) (?:all |just |made of )?)(.+)");
    private static final Pattern GIVE = Pattern.compile("(?i)(.*?\\bwish .*?\\b(?:give|gave|gives|hand|handed|bring|brought) (?:me|us|him|her|them|everyone|my \\w+) )((?:a|an|some|the|\\d+)\\b ?)?(.+)");
    /** "20 rabbits around me", "50 bees would attack my friend". */
    private static final Pattern CROWD = Pattern.compile("(?i)(.*?\\bwish (?:that |for |there (?:was|were) |(?:i|we) had )?)(\\d+) (.+?)( (?:around|near|behind|in front|next to|above|below|under|on top|all over|everywhere|were|was|would|could|attack(?:ed)?|chased?|follow(?:ed)?|fell|appeared|came|showed|in my|in the|on me|at my)\\b.*)");
    private static final Pattern FOR = Pattern.compile("(?i)(.*?\\bwish for )(\\d+) (.+)");
    private static final Pattern EVERYWHERE = Pattern.compile("(?i)(.*?\\bwish (?:that )?)(.+?)( (?:was|were|are) (?:everywhere|extinct)\\b.*)");
    private static final Pattern MADE = Pattern.compile("(?i)(.*?\\bwish (?:that )?(?:the )?)(?!my |your |his |her |our |their |i |we |every|all )(.+?)( (?:was|were|is|are) (?:all )?made (?:out )?of )(.+)");
    /** "All the end stone in the world would disappear", "every ice block turned into gold". */
    private static final Pattern GONE = Pattern.compile("(?i)(.*?\\bwish (?:that )?(?:all|every|every single) (?:of )?(?:the )?)(.+?)((?: blocks?)?(?: in the (?:world|game|nether|end|overworld|universe))? (?:(?:would |could )?(?:disappear|vanish|explode|turn|become)(?:ed|d)?|(?:was|were|would be) gone|became)\\b.*)");
    /** Where the thing ends and the rest of the sentence begins. */
    private static final Pattern REST = Pattern.compile("(?i)\\s+(?:with|that|which|right now|so|please|because|and|but|named|called|on|in|instead|too|already|again|to|for|from)\\b.*$");

    private Sounds() {}

    /** The wish with its Minecraft words put right. */
    public static String mend(String text) {
        // Names, not things: "eddie hartz" is how eighty hearts sound.
        text = text.replaceAll("(?i)\\bh[ae]a?rt[sz]+\\b", "hearts").replaceAll("(?i)\\b(?:eddie|addie|edie) (?=hearts\\b)", "80 ").replaceAll("(?i)\\bbicorn nits\\b", "the coordinates").replaceAll("(?i)\\bpail(?= (?:garden|biome|forest|oak))", "pale");
        if (Exact.knows(Wish.tidy(text))) return text;
        Matcher m = GONE.matcher(text);
        if (m.matches()) return m.group(1) + thing(m.group(2), Sounds::isThing, Registries.BLOCK) + m.group(3);
        m = ALL.matcher(text);
        if (m.matches()) {
            // Air isn't a block it would know, and the nearest name that is would be a different wish.
            String from = m.group(2).matches("(?i)(?:h?air|heir|ere|err)(?: blocks?)?") ? "air" : thing(m.group(2), Sounds::isThing, Registries.BLOCK), to = m.group(4);
            // Nobody wishes that all end stone was here.
            if (to.matches("(?i)(here|hair|heir|ere|her|there|error|era|err|hare)")) to = "air";
            else to = thing(to, Sounds::isThing, Registries.BLOCK);
            return m.group(1) + from + m.group(3) + to;
        }
        m = SPAWN.matcher(text);
        if (m.matches()) return m.group(1) + crowd(m.group(2)) + " spawned" + m.group(3);
        m = MADE.matcher(text);
        if (m.matches()) return m.group(1) + thing(m.group(2), Sounds::isThing, Registries.BLOCK) + m.group(3) + thing(m.group(4), Sounds::isThing, Registries.BLOCK);
        m = EVERYWHERE.matcher(text);
        // Real mushrooms can be everywhere too.
        if (m.matches()) return m.group(1) + (m.group(2).equalsIgnoreCase("mushrooms") ? m.group(2) : mobs(m.group(2))) + m.group(3);
        m = CROWD.matcher(text);
        if (m.matches()) return m.group(1) + m.group(2) + " " + mobs(m.group(3)) + m.group(4);
        m = FOR.matcher(text);
        if (m.matches()) {
            String some = mobs(m.group(3));
            if (!some.equals(m.group(3))) return m.group(1) + m.group(2) + " " + some;
        }
        m = GIVE.matcher(text);
        if (!m.matches()) m = HAVE.matcher(text);
        if (m.matches()) {
            String article = m.group(2) == null ? "" : m.group(2), fixed = thing(m.group(3), Sounds::isThing, Registries.ITEM);
            // "Amaze" was "a mace" all along.
            if (article.isEmpty() && !fixed.equals(m.group(3)) && !fixed.endsWith("s")) article = "a ";
            return m.group(1) + article + fixed;
        }
        return text;
    }

    private static boolean isThing(String s) {
        return Things.isNamed(s) || s.matches("(?i).*\\b(armor|armour|gear|tools?|potions?|arrows?|food|levels?|xp|wish(es)?)\\b.*");
    }

    /** "Tense limes" is "ten slimes", and "10 guests" are "10 ghasts". */
    private static String crowd(String said) {
        String s = said.trim();
        Matcher n = Pattern.compile("(\\d+) ?(.+)").matcher(s);
        if (n.matches()) return n.group(1) + " " + mobs(n.group(2));
        Matcher w = Pattern.compile("(?i)(ten|tense|tents|tens) (.+)").matcher(s);
        boolean ten = w.matches(), known = Things.mobIn(s) != null || Things.droppable(s) != null;
        if (known && !ten) return s;
        String short_ = SHORT.get(s.toLowerCase(Locale.ROOT));
        if (short_ != null) return short_;
        String heard = code(s), best = null;
        double least = 0.13;
        for (String id : Things.ids(Registries.ENTITY_TYPE)) {
            if (Things.mob(id) == null) continue;
            for (int i = 0; i < NUMBERS.size(); i++) {
                // These start with a vowel, which is the first thing to go missing.
                if (i == 6 || i == 9) continue;
                double far = far(heard, code(NUMBERS.get(i) + " " + Things.plural(id)));
                if (far < least) {
                    least = far;
                    best = i + 2 + " " + Things.plural(id);
                }
            }
        }
        return best != null ? best : known ? "10 " + w.group(2) : mobs(s);
    }

    private static String mobs(String s) {
        if (Things.mobIn(s) != null || Things.droppable(s) != null) return s;
        String found = SHORT.get(s.toLowerCase(Locale.ROOT));
        if (found != null) return found;
        found = closest(s, Registries.ENTITY_TYPE, false);
        return found == null ? s : Things.plural(found);
    }

    private static String thing(String said, Predicate<String> known, Registry<?> names) {
        Matcher r = REST.matcher(said);
        String after = r.find() ? r.group() : "", all = said.substring(0, said.length() - after.length());
        // "Protection for netherite boots": it can't tell 4 from "for" by itself.
        for (String[] x : new String[][]{{"for|four", "4"}, {"to|too|two", "2"}, {"free|three|tree", "3"}, {"won|one", "1"}, {"five", "5"}, {"ten", "10"}}) {
            Matcher e = Pattern.compile("(?i)^(.*?) (?:" + x[0] + ") (.+)$").matcher(said);
            if (e.matches() && !Gear.enchantments(e.group(1)).isEmpty() && Gear.bare(e.group(1)).matches("(and|an|with|plus| )*")) return e.group(1) + " " + x[1] + " " + thing(e.group(2), known, names);
        }
        String bare = Gear.bare(all);
        if (bare.isEmpty() || known.test(bare)) return said;
        // Enchantments come first and stay as they are.
        String before = "", s = all;
        int at = all.toLowerCase(Locale.ROOT).lastIndexOf(bare);
        if (at > 0) {
            before = all.substring(0, at);
            s = all.substring(at);
        }
        String found = SHORT.get(s.toLowerCase(Locale.ROOT));
        if (found != null) return before + found + after;
        String[] w = s.split(" ");
        if (w.length > 5 || s.matches("(?i)(another|a|new|better|more|good|bigger|different) .*") && known.test(w[w.length - 1])) return said;
        // The end of it may already be something ("etherite sword"), and then it has to sound nearly the same to change.
        boolean partly = false;
        for (int i = 1; i < w.length; i++) partly |= known.test(String.join(" ", java.util.Arrays.copyOfRange(w, i, w.length)));
        found = closest(s, names, partly);
        if (found == null && w.length > 1 && !partly) {
            // Only the last word went wrong: "stone maze".
            String last = SHORT.get(w[w.length - 1].toLowerCase(Locale.ROOT));
            if (last != null) return before + s.substring(0, s.length() - w[w.length - 1].length()) + last + after;
        }
        if (found == null) return said;
        String name = Things.words(found);
        return before + (s.endsWith("s") && names == Registries.BLOCK ? Things.plural(found) : name) + after;
    }

    /** Sixteen of everything sounds like a lot of things: "creep ahead" is no gray bed. */
    private static final Pattern DYED = Pattern.compile("(light_blue|light_gray|red|blue|yellow|white|pink|orange|purple|black|gray|green|lime|cyan|magenta|brown)_(?!tulip|sand).*");

    private static String closest(String said, Registry<?> names, boolean partly) {
        String heard = code(said), best = null;
        if (heard.length() < 5) return null;
        // The shorter it is, the more real words are nearly the same. "A castle" is no ghast tear.
        double least = heard.length() < 6 ? 0.06 : heard.length() < 9 ? 0.08 : partly ? 0.1 : 0.12;
        for (String id : Things.ids(names)) {
            if (names == Registries.ENTITY_TYPE && Things.mob(id) == null || id.endsWith("spawn_egg") || DYED.matcher(id).matches() || id.endsWith("template")) continue;
            for (String form : List.of(Things.words(id), Things.plural(id))) {
                String c = code(form);
                if (c.length() < 5) continue;
                double far = far(heard, c);
                if (far < least || far == least && best != null && id.length() < best.length()) {
                    least = far;
                    best = id;
                }
            }
        }
        return best;
    }

    // --- How words sound ---

    private static final String[][] SPELLING = {{"\\b(t|r|en)ough", "$1af"}, {"\\bgh", "k"}, {"e?igh", "a"}, {"gh", ""}, {"ph", "f"}, {"tch|dge?", "C"}, {"sch", "sk"}, {"sh", "S"}, {"ch", "C"}, {"th", "0"}, {"ck", "k"}, {"qu", "kw"},
            {"x", "ks"}, {"wh", "w"}, {"\\bkn", "n"}, {"\\bwr", "r"}, {"c(?=[eiy])", "s"}, {"c", "k"}, {"(?<=[a-zS0C]{2}[^aeiou\\W])e\\b", ""}, {"g", "k"}, {"j", "C"}, {"z", "s"}, {"b", "p"}, {"d", "t"}, {"v", "f"}, {"h", ""},
            {"[aeiouy]+", "a"}, {"[^a-zSC0]", ""}, {"a+", "a"}, {"([^a])\\1+", "$1"}};
    private static final Pattern[] STEPS = java.util.Arrays.stream(SPELLING).map(s -> Pattern.compile(s[0])).toArray(Pattern[]::new);
    private static final Map<String, String> CODES = new java.util.concurrent.ConcurrentHashMap<>();

    /** Roughly how it sounds, with everything that's easy to mix up made the same: all vowels, b and p, d and t, g and k. */
    static String code(String words) {
        return CODES.computeIfAbsent(words, w -> {
            String s = w.toLowerCase(Locale.ROOT).replaceAll("\\b10\\b", "ten").replaceFirst("^(a|an) ", "");
            for (int i = 0; i < STEPS.length; i++) s = STEPS[i].matcher(s).replaceAll(SPELLING[i][1]);
            return s.startsWith("a") ? s.substring(1) : s;
        });
    }

    private static double drop(char c) {
        return switch (c) {
            case 'a' -> 0.25;
            case 'r', 'w' -> 0.4;
            case 's' -> 0.5;
            default -> 0.9;
        };
    }

    private static final List<String> ALIKE = List.of("pf", "ptk", "f0", "s0", "sS", "SC", "mn", "lr", "wr", "t0", "ar", "tC", "lw");

    private static double swap(char a, char b) {
        if (a == b) return 0;
        for (String s : ALIKE) if (s.indexOf(a) >= 0 && s.indexOf(b) >= 0) return 0.5;
        return 1;
    }

    /** How different two sound codes are: 0 for the same, 1 for nothing alike. */
    static double far(String a, String b) {
        double[] row = new double[b.length() + 1];
        for (int j = 1; j <= b.length(); j++) row[j] = row[j - 1] + drop(b.charAt(j - 1));
        for (int i = 1; i <= a.length(); i++) {
            double corner = row[0];
            row[0] += drop(a.charAt(i - 1));
            for (int j = 1; j <= b.length(); j++) {
                double was = row[j];
                row[j] = Math.min(corner + swap(a.charAt(i - 1), b.charAt(j - 1)), Math.min(was + drop(a.charAt(i - 1)), row[j - 1] + drop(b.charAt(j - 1))));
                corner = was;
            }
        }
        return row[b.length()] / Math.max(1, Math.max(a.length(), b.length()));
    }
}
