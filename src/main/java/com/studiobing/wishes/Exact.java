package com.studiobing.wishes;

import net.minecraft.util.DyeColor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads wishes word for word before the small AI gets a say. Whatever names an attribute, effect, disease, limb, biome,
 * structure, chunk, place or number leaves nothing to guess, and guessing is how an ancient city became an igloo. It
 * writes the rules itself; anything it isn't sure about goes on to the AI as before.
 */
final class Exact {
    static final Pattern FIND = Pattern.compile("\\b(?:find|finds|found|finding|locate|located|location|where|discover(?:ed)?|track(?:ed)?|know|knew|show(?:ed|n)? me|lead|led|compass|directions?|point(?:ed)? me|coordinates of|coords of)\\b");
    private static final Pattern NOT = Pattern.compile("\\b(?:not|no|never|without|stop\\w*|don'?t|didn'?t|doesn'?t|wasn'?t|weren'?t|isn'?t|aren'?t|wouldn'?t|can'?t|couldn'?t|hadn'?t|haven'?t|won'?t|nobody|lost|rid)\\b");
    private static final String VERB = "(?:was|were|is|are|be|had|has|have|got|would|could|couldn'?t|can'?t|cannot|can|didn'?t|never|lost|turned|became|become|took|wasn'?t|weren'?t|only|just|always|dropped|did|suddenly|randomly|forgot|caught|teleported|spawned|became|looked|only|ran|fell|kept)";
    private static final Pattern NAMED = Pattern.compile("^(?:my friend )?([a-z0-9_]{3,16})(?:'s\\s|s'\\s|\\s+(?:also |all )?" + VERB + "\\b).*");
    private static final Pattern HANDED = Pattern.compile("^(?:i|we|you|someone|somebody|it)\\b.*?(?<!was |were |got |been |be |get )\\b(?:make|made|give|gave|given|turn|turned|infect(?:ed)?|curse[d]?|change[d]?|transform(?:ed)?)\\s+(me|myself|us|everyone|everybody|(?:all )?(?:my |our )?friends?|[a-z0-9_]{3,16})\\b.*");
    private static final Set<String> NOBODY = Set.of("there", "this", "that", "something", "someone", "somebody", "nobody", "nothing", "everything", "anything", "falling", "things", "life", "food", "lava", "fire", "water", "you", "they", "these", "those", "one", "swimming", "fighting",
            "gravity", "time", "weather", "sleep", "night", "day", "school", "minecraft", "trees", "blocks", "block", "mobs", "animals", "monsters", "villages", "players", "hunger", "reality", "wish", "all", "every", "the", "each", "both", "tick", "ticks", "chunk", "chunks", "biome", "biomes", "world", "game",
            "gold", "server", "sun", "moon", "rain", "attack", "armor", "damage", "speed", "health", "movement", "jump", "wishes", "for", "and", "she", "her", "him", "his", "its", "structures", "caves", "ground", "random", "breaking", "mining", "walking", "running", "eating", "nights", "days", "seeds", "crops", "plants", "more", "less",
            "some", "any", "sunflowers", "clouds", "people", "explosions", "cooldown", "cooldowns", "death", "dying");

    /** Words a structure, mob or biome can have in front of it without changing which one it is. */
    private static final String THE = "(?:(?:an?|the|some|another|one|my|our|own|any|every|all|this|that|nearest|closest|real|big|huge|giant|small|random|new|abandoned|actual|different|whole|entire|single|of|\\d+)\\s+)*";

    private Exact() {}

    /** The wish with its rules worked out, or null if it takes the AI after all. */
    static Wish read(Wish w) {
        String rest = w.rest().toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\s+", " ").trim();
        // "I wish to be" is "I wish I could be".
        rest = rest.replaceFirst("^to (?=[a-z])", "i could ");
        if (Wish.CRUDE.matcher(rest).find()) return null;
        Reader r = new Reader(w, rest);
        return r.read() ? new Wish(w.text(), r.kind, r.thing, "", w.amount(), r.who, w.finePrint(), List.copyOf(r.rules)) : null;
    }

    /** Whether the text alone says it all. */
    static boolean knows(String text) {
        return read(new Wish(text, "something_else", "", "", 0, "me", List.of())) != null;
    }

    private static boolean has(String t, String regex) {
        return Pattern.compile("\\b(?:" + regex + ")\\b").matcher(t).find();
    }

    /** "Didn't exist", but also "there was no": the wish wants it gone. */
    private static boolean isGone(String t) {
        return Area.isGone(t) || has(t, "there (?:was|were|is|are|would be) (?:no|zero|never)|there (?:wasn'?t|weren'?t|isn'?t|aren'?t) (?:an?|any)|(?:didn'?t|never) (?:generate[d]?|spawn(?:ed)?)|no more");
    }

    /** Whether this is a word the game or the mod already has a use for, so it's no name somebody nearly said. */
    static boolean isWord(String word) {
        return NOBODY.contains(word) || Things.isNamed(word) || Structures.in(word) != null || Biomes.in(word) != null || Effects.isName(word) || Ills.in(word) != null;
    }

    static boolean isNobody(String word) {
        return NOBODY.contains(word) || Things.droppable(word) != null || Things.mob(word) != null || Things.block(word) != null || Structures.in(word) != null || Biomes.in(word) != null || Effects.isName(word) || Ills.in(word) != null || Things.isMisspelled(word);
    }

    /** Who it happens to: "me", "us", "everyone", "friends", "another_player", or null when nobody was named. */
    static String owner(String rest) {
        Matcher m = HANDED.matcher(rest);
        if (m.matches()) {
            String o = m.group(1);
            if (o.matches("me|myself|us")) return o.equals("us") ? "us" : "me";
            if (o.startsWith("every")) return "everyone";
            if (o.contains("friend")) return "friends";
            if (!isNobody(o) && !o.matches("it|them|him|her|this|that|my|our|the|all|every|a|an|into|back|up|sure|sense|love|gold|off|on|out|down")) return "another_player";
        }
        if (rest.matches("(?:all )?(?:of )?(?:my |our )?(?:friends?|teammates?|the others)\\b(?!'s? chunk).*|(?:everyone|everybody) else\\b.*")) return rest.matches("my friend [a-z0-9_]{3,16} " + VERB + "\\b.*") && !rest.matches("my friend " + VERB + "\\b.*") ? "another_player" : "friends";
        if (rest.matches("(?:everyone|everybody|all of us|all (?:the )?players|every player|each player|players)\\b.*")) return "everyone";
        if (rest.matches("(?:we|us|we're|our)\\b.*")) return "us";
        if (rest.matches("(?:i|i'm|im|i'd|id|my|me|myself)\\b.*")) return "me";
        m = NAMED.matcher(rest);
        return m.matches() && !isNobody(m.group(1)) ? "another_player" : null;
    }

    /** "Every positive effect" and the like, or nothing. */
    static List<Effects.Said> every(String t) {
        Matcher m = Reader.EVERY.matcher(t);
        List<Effects.Said> all = new ArrayList<>();
        if (!m.find()) return all;
        boolean bad = m.group(2) != null || t.contains("debuff"), good = !bad && (m.group(1) != null || has(t, "buffs?"));
        Matcher level = Pattern.compile("\\b(?:level|lvl|effects?|at)\\s+(\\d{1,9})\\b|\\b(\\d{1,9})\\s*$").matcher(t);
        int l = level.find() ? (int) Math.min(255, Long.parseLong(level.group(1) != null ? level.group(1) : level.group(2))) : 0;
        for (String id : Effects.all()) if (!good && !bad || Effects.isGood(id) == good) all.add(new Effects.Said(id, l > 0 ? l : 1));
        return all;
    }

    private static final class Reader {
        final Wish w;
        final String t;
        final String owner;
        /** The mob it's about, "all", or null. */
        final String mob;
        final boolean against;
        final List<String> rules = new ArrayList<>();
        String kind, thing = "", who;

        Reader(Wish w, String rest) {
            this.w = w;
            t = rest;
            owner = Exact.owner(rest);
            mob = owner != null ? null : w.subject();
            against = NOT.matcher(rest).find();
            who = owner == null ? "me" : owner;
        }

        String me() {
            return letter(who);
        }

        static String letter(String who) {
            return switch (who) {
                case "us", "everyone" -> "E";
                case "friends" -> "F";
                case "another_player" -> "T";
                default -> "W";
            };
        }

        boolean is(String kind, String... rules) {
            this.kind = kind;
            this.rules.addAll(List.of(rules));
            return true;
        }

        boolean read() {
            // "Rain" and "love" mean different things in names: whoever is only mentioned stays out of it.
            // Game rules go early: their names are exact, and "the weather cycle was disabled" is no disability.
            return nothing() || leave() || ground() || look() || gameRules() || ticks() || infest() || go() || weather() || size() || safe() || jump() || attributes() || numbers() || ills() || see() || biome() || area() || clear() || structure() || items() || effects()
                    || crowd() || become() || rain() || drops() || mobs() || spawn();
        }

        // --- Women and men ---

        private static final String GIRL = "girls?|gals?", WOMAN = "woman|women|females?|lady|ladies", MAN = "man|men|boys?|guys?|males?|dudes?|gentlem[ae]n";
        private static final String KEEP = "(?:\\s+(?:now|forever|right now|please|too|instead|permanently|for real|also|again|anymore|any more|in minecraft|in the game))*$";
        private static final String GROUP = "(?:all (?:of )?)?(?:my |our )?(?:friends?|teammates?)|the others|(?:everyone|everybody)(?: else)?|all of us|(?:all (?:the )?|every |each )?players?", NAME = "[a-z0-9_]{3,16}";
        /** Only the players themselves: "my dog was a girl" and "I was nice to women" are about somebody else. */
        private static final String START = "^(?:i|i'?m|we|you|it|" + GROUP + "|my friend " + NAME + "|" + NAME + "(?:(?:,| and|, and) " + NAME + ")*)(?:\\s+(?:could|would|can|will|just|really|actually|always|all|both|somehow|magically|suddenly|randomly|instantly|permanently|finally|never|not|got|get|did|didn'?t))*\\s+";
        private static final Pattern LOOK = Pattern.compile(START + "(?:(?:was|were|be|became|become|looked like|look like|wasn'?t|weren'?t|isn'?t)|(?:turn|change|transform|morph)(?:e?d)?(?:\\s+(me|us|" + GROUP + "|" + NAME + "))??(?:\\s+back)?\\s+(?:in)?to|(?:went|go|gone|return(?:ed)?|revert(?:ed)?)(?: back)? to(?: being)?|ma[dk]e\\s+(me|us|" + GROUP + "|" + NAME + "))"
                + "\\s+(?:(?:actually|really|just|literally|secretly|magically|suddenly|now|all|both|born|never|not|(?:turned|transformed|changed)(?: back)?(?: in)?to|back to(?: being)?|be|become|into|like|an?|the|real|actual)\\s+)*"
                + "(?<how>(?:(?:tall|short|big|small|tiny|little|baby|giant|huge|massive|young|old|grown|pretty|beautiful|handsome|normal|regular|cool)\\s+)*)(?:(?<woman>" + WOMAN + ")|(?<girl>" + GIRL + ")|(?:" + MAN + "))" + KEEP);
        private static final Pattern BODY = Pattern.compile(START.replace("^(?:i|", "^(?:i|i'?d|") + "(?:had|have|has)\\s+(?:an?|the)\\s+(?:body of an?\\s+)?(?:(?<woman>" + WOMAN + ")|(?<girl>" + GIRL + ")|(?:" + MAN + "))(?:(?:'s|s)?\\s+(?:body|body shape|shape|figure)|(?<=body of an? [a-z]{3,9}))" + KEEP);

        /**
         * "I wish I was a woman". A man is what everybody's ordinary body is here, so that one only takes it back.
         * A girl can be a kid, so she's a word of her own, and a little one is only small.
         */
        boolean look() {
            if (owner == null) return false;
            Matcher m = LOOK.matcher(t);
            String how = "";
            if (m.find()) {
                how = m.group("how");
                String whom = m.group(1) != null ? m.group(1) : m.group(2);
                // "I turned villagers into women" isn't about anybody who plays.
                if (whom != null && !whom.matches("me|us|" + GROUP) && !owner.equals("another_player")) return false;
            } else {
                m = BODY.matcher(t);
                if (!m.find()) return false;
            }
            String is = m.group("woman") != null ? "woman" : m.group("girl") != null ? "girl" : "man";
            if (is.equals("man") && has(how, "old")) return false;
            if (against) {
                rules.add("always " + me() + " look " + (is.equals("man") ? "woman" : "man"));
                return is("new_look");
            }
            String size = has(how, "tiny|baby") ? "0.4" : has(how, "short|small|little") || is.equals("girl") && has(how, "young") ? "0.6" : has(how, "giant|huge|massive") ? "4" : has(how, "tall|big") ? "1.5" : null;
            boolean child = !is.equals("man") && has(how, "baby") || is.equals("girl") && size != null && size.startsWith("0");
            if (!child) rules.add("always " + me() + " look " + is);
            if (size != null) rules.add("always " + me() + " size x" + size);
            return is(child ? "smaller" : "new_look");
        }

        // --- Nothing, everything and no more wishes ---

        boolean nothing() {
            if (t.matches("(?:absolutely |literally )?nothing(?: at all)?[.!]*")) return is("nothing", "now W nothing");
            if (t.matches(".*\\b(?:wasn'?t able to|weren'?t able to|couldn'?t|can'?t|could not|could never|wasn'?t allowed to|not be able to|never could)(?: ever| even)? (?:make (?:any |a |more )*)?wish(?:es)?\\b.*") || t.matches(".*\\b(?:wasn'?t|weren'?t) (?:granted )?(?:any |allowed )?(?:more )?wishes\\b.*"))
                return is("no_wishes", "always " + me() + " no_wishes");
            return false;
        }

        // --- Time itself ---

        private static final Pattern RATE = Pattern.compile("\\b(?:tick ?rates?|tick ?speeds?|ticking (?:rate|speed)|ticks?(?: rate)? (?:per|a|every) second|tps|(?:game|server|world|minecraft)(?:'s)? ?(?:tick|speed|rate)|speed of (?:the |this )?(?:game|time|server|world|minecraft))\\b");
        private static final Pattern RANDOM = Pattern.compile("\\brandom ?tick(?:ing)?(?: ?(?:speed|rate))?s?\\b");
        private static final Pattern FROZEN = Pattern.compile("\\btime (?:itself )?(?:just |completely |would |had |could |to |was |suddenly )*(?:stop(?:ped)?|froze(?:n)?|freeze|stood still|paused?|stand still)\\b|\\b(?:everything|the (?:whole |entire )?(?:game|world|server)|the ticks?|ticks?) (?:just |completely |would |was |were |got |suddenly |around me )*(?:froze(?:n)?|freeze|paused?|stopped moving|stood still|stop moving)\\b|\\b(?:stop|freeze|froze|pause) time\\b");
        private static final Pattern FLOW = Pattern.compile("\\b(?:time|the (?:whole |entire )?(?:game|world|server)|everything|minecraft)(?: itself)? (?:just |would |was |were |went |go |goes |ran |run |runs |running |moved |move |moves |moving |passed |played |happened |sped |slowed |in |at |all |by )*(?:\\w+ ?\\w* times (?:as )?)?(?:twice as |half as |much |way |a lot |super |really |so |very )*(?:fast|faster|slow|slower|quick|quicker|slow motion|slowmo|slow-motion|(?:half|double|twice|normal|full|triple|\\w+ times) (?:the )?(?:normal )?speed|sped up|slowed down|up|down)\\b");

        boolean ticks() {
            if (RANDOM.matcher(t).find()) return is("change_time", "always E random_ticks x" + (long) Math.max(0, Math.min(100000, number(3, 3))));
            if (has(t, "(?:crops?|plants?|trees|wheat|saplings?|farms?|sugar ?cane|bamboo|everything i planted) (?:would |could |all |always )*(?:grew|grow|grown|growing)") && mob == null && has(t, "faster|fast|instantly|immediately|quicker|quickly|times|speed")) {
                double n = Numbers.times(t);
                return is("change_time", "always E random_ticks x" + (long) Math.min(100000, 3 * (n > 0 ? n : has(t, "instantly|immediately") ? 1000 : 10)));
            }
            // "Time stopped" isn't against anything.
            if (FROZEN.matcher(t).find() && !NOT.matcher(t.replaceAll("\\bstop\\w*", " ")).find()) return is("change_time", "always E tick_freeze");
            if (RATE.matcher(t).find()) {
                double n = number(20, 20);
                return n <= 0 ? is("change_time", "always E tick_freeze") : is("change_time", "always E tick_rate x" + Attributes.num(Math.max(1, Math.min(10000, n))));
            }
            if (!against && FLOW.matcher(t).find() && !has(t, "night|day|sun")) return is("change_time", "always E tick_rate x" + Attributes.num(Math.max(1, Math.min(10000, number(20, 20)))));
            return false;
        }

        /** The number at the end, or what "faster", "double" and "normal" make of {@code normal}. */
        double number(double normal, double back) {
            double times = Numbers.times(t);
            boolean slow = has(t, "slow|slower|slowed|slow motion|slowmo|lower|low|down|less|reduced");
            if (times > 0) return slow && times > 1 ? normal / times : normal * times;
            Matcher m = Pattern.compile("(?<![a-z0-9.])(-?\\d+(?:\\.\\d+)?|won|one|two|three|four|five|six|seven|eight|nine|ten|zero)(?![a-z0-9])").matcher(t);
            String last = null;
            while (m.find()) last = m.group(1);
            if (last != null) return last.equals("won") ? 1 : last.matches("[a-z]+") ? Numbers.value(last) : Double.parseDouble(last);
            if (has(t, "normal|default|regular|back|vanilla|usual|fixed|reset")) return back;
            if (has(t, "half")) return normal / 2;
            if (has(t, "max|maximum|infinite|insane|insanely|crazy")) return normal * 25;
            return slow ? normal / 4 : normal * 3;
        }

        // --- Something living in every block ---

        private static final Pattern BLOCKS = Pattern.compile("\\b(?:every|each|all(?: of)?(?: the)?|any|the)\\s+(?:single\\s+)?(?:blocks?|caves?|world|ground|earth|walls?)\\b|\\bblocks\\b|\\beverything\\b|\\bworld\\b");
        private static final Pattern INFEST = Pattern.compile("\\b(?:infest(?:ed|s|ing|ation|ations)?|invested(?= (?:with|by)))\\b");
        private static final String ONE = "(this|that) (?:one |exact |single |very )?block|the (?:one |exact |single )?block (?:that )?(?:i'?m |i am |i was |i )?(?:(looking at|look at|in front of me|facing)|(?:standing on|stand on|on|under me|below me|beneath me))";
        private static final String LETS = "(?:spawn(?:ed|s)?|release[ds]?|summon(?:ed|s)?|let (?:out )?|made|dropped|(?:was|were|is|are) (?:full of|filled with)|contain(?:ed|s)?|hid)", BREAK = "(?:break|broke|breaking|mine|mined|mining|dig|dug|digging|destroy|destroyed|chop|chopped|chopping|punch|punched)(?: up| down)?";
        /** Every way to say that a mob is in a block: the block first, the mob first, or the breaking first. */
        private static final List<Pattern> LIVES = List.of(
                Pattern.compile("^(?<block>.+?)(?: (?:that |when |whenever )?(?:i|we|you|someone|anyone) " + BREAK + ")? (?:would |could |just |always |all |only |randomly )*" + LETS + " (?<mob>.+)$"),
                Pattern.compile("^(?<block>.+?) (?:had|have|has) (?<mob>.+?) (?:in(?:side)?(?: of)? (?:it|them|every one|each one|there)|inside|living in (?:it|them)|hiding in (?:it|them))$"),
                Pattern.compile("^(?:when|whenever|every time|each time|any ?time|if)? ?(?:(?:i|we|you|someone|anyone) )?" + BREAK + " (?<block>.+?),? (?:would |always |just |could )*" + LETS + " (?<mob>.+)$"),
                Pattern.compile("^(?:when|whenever|every time|each time|any ?time|if) (?:i|we|you|someone|anyone) " + BREAK + " (?<block>.+?),? (?<mob>(?:an?|some|\\d+|one|two|three) .+?) (?:would |always |just |could )*(?:spawned|spawns?|came out|comes? out|appear(?:ed|s)?|popp?(?:ed|s)? out|jump(?:ed|s)? out|attack(?:ed|s)? me)$"),
                Pattern.compile("^(?:there (?:was|were) )?(?<mob>.+?) (?:would |always |just |could |all )*(?:came|come|popped|pop|jumped|jump|crawled|crawl|burst|spawned|spawn) (?:out )?(?:of|from)(?: inside)? (?<block>.+?)(?: (?:when|whenever|every time|each time|if) .+)?$"),
                Pattern.compile("^(?:there (?:was|were) )?(?<mob>.+?) (?:would |always |just |could |all )*(?:lived|live|living|hid|hide|hiding|(?:was|were) hiding|(?:was|were) living|nested) (?:in|inside)(?: of)? (?<block>.+)$"),
                Pattern.compile("^(?:there (?:was|were) )?(?<mob>.+?) (?:(?:was|were) )?(?:in|inside)(?: of)? (?<block>(?:every|all|each|any) .+)$"));

        /** The blocks these words name and nothing else: "all the spruce logs", "dirt and stone". One "" for every block there is, null for anything that isn't a block. */
        private static List<String> hosts(String words) {
            String w = words.replaceAll("\\b(?:in|on|of|around) (?:the |this |my |our )?(?:whole |entire )?(?:world|game|minecraft|server|earth|map)\\b", " ").replaceAll("[.!?]+$", "").trim();
            w = w.replaceFirst("^(?:(?:just|only|literally|even) )*", "");
            Matcher one = Pattern.compile("^(?:" + ONE + ")$").matcher(w);
            if (one.matches()) return List.of(one.group(1) != null || one.group(2) != null ? "@look" : "@under");
            if (w.matches("(?:(?:every|each|all|any|the|of|a|single|type|kind) )*(?:blocks?|everything|things?|world|ground)(?: there (?:is|are|was|were))?|everything")) return List.of("");
            List<String> out = new ArrayList<>();
            // "Block and quill" and the like aren't blocks, so an "and" always stands between two of them.
            for (String part : w.split("\\s*,\\s*(?:and\\s+)?|\\s+and\\s+")) {
                String b = Things.named(part.replaceFirst("^(?:(?:every|each|all|any|the|of|an?|some|my|single|types? of|kinds? of|natural|normal|regular|blocks? of|pieces? of) ?\\b\\s*)+", "").trim());
                if (b == null) return null;
                if (!out.contains(b)) out.add(b);
            }
            return out.isEmpty() ? null : out;
        }

        boolean infest() {
            if (against) return false;
            String in = Things.mobIn(t);
            List<String> where = null;
            Matcher m = INFEST.matcher(t);
            // "Infested stone" is a block of its own, one to have or to change.
            boolean said = m.find() && !Pattern.compile("(?<!silverfish )(?<!silver fish )infested (?:stone|cobble\\w*|deepslate|brick\\w*|mossy|cracked|chiseled|effect|potion)\\b").matcher(t).find();
            if (said) {
                String before = t.substring(0, m.start()).replaceAll("(?: (?:was|were|is|are|be|got|get|had|has|have|would|could|just|all|always|completely|fully|totally|really|secretly|suddenly|became|being))+ *$", "").trim(), after = t.substring(m.end()).trim();
                boolean mobFirst = Things.mobIn(before) != null;
                where = hosts(mobFirst ? after.replaceFirst("^(?:in|inside|of|into) ", "") : before);
                if (where == null && !mobFirst) where = hosts(after.replaceFirst("^(?:in|inside|of) ", ""));
                if (where == null && BLOCKS.matcher(t).find()) where = List.of("");
            } else if (in != null) for (Pattern p : LIVES) {
                m = p.matcher(t.replaceAll("[.!?]+$", ""));
                if (!m.matches() || Things.mobIn(m.group("mob")) == null || Things.mobIn(m.group("block")) != null) continue;
                // "Leaves dropped chicken" is dinner.
                if (t.contains("dropped") && Things.item(m.group("mob").replaceFirst("^(?:an?|some|\\d+) ", "")) != null) continue;
                where = hosts(m.group("block"));
                // Spawners and eggs already do that on their own.
                if (where != null && has(t, "spawn(?:ed|s)?|summon(?:ed|s)?") && where.stream().anyMatch(b -> b.matches(".*(?:spawner|_egg|portal|frogspawn).*"))) return false;
                if (where != null) break;
            }
            // Nobody can break water.
            if (where == null || where.stream().anyMatch(b -> b.matches("water|lava|fire|soul_fire|bubble_column"))) return false;
            thing = in == null ? "silverfish" : in;
            for (String b : where) rules.add("always E infested " + thing + (b.isEmpty() ? "" : ">" + b));
            return is("infest");
        }

        // --- Going places ---

        private static final String NUM = "(?:[xyz]\\s*[=:]?\\s*(?:is |was )?)?((?:-\\s?|minus |negative )?\\d{1,8}(?:\\.\\d+)?|zero|one|two|three|four|five|six|seven|eight|nine|ten)";
        private static final Pattern COORDS = Pattern.compile("(?<![a-z0-9])(?:" + NUM + ")[,;\\s]+(?:and\\s+)?" + NUM + "(?:[,;\\s]+(?:and\\s+)?" + NUM + ")?(?![a-z0-9]|\\s*(?:blocks?|times|levels?|hearts?))");
        private static final Pattern MOVE = Pattern.compile("(?<![a-z0-9.])(\\d+|a|one|two|three|four|five|six|seven|eight|nine|ten)(?:\\s+more)?\\s+(?:blocks?|meters?|feet|miles?)\\s+(?:to the\\s+|further\\s+|straight\\s+)?(up|higher|above|in the air|in the sky|into the air|off the ground|down|lower|below|under(?:ground)?|deeper|north|south|east|west|forward|ahead|back|away)\\b");
        private static final Pattern MOVED = Pattern.compile("^(?:\\S+(?: \\S+)?) (?:(?:was|were|is|would|could|got|be|to|just|all|always|get|suddenly|had been|instantly|currently)\\s+)*(?:(?:teleport(?:ed)?|tp'?e?d?|sent|moved?|transported|warped|go|went|brought|back|standing|stuck|taken|put|placed|warp|dropped|trapped|lost|live[d]?|hiding|somewhere|spawned)\\s+)*(?:back\\s+)?(?:in|into|inside|at|to|on|onto|near|under|above|over|up|down|in front of|next to|underground|\\d+|a mile|one|two|three|four|five|six|seven|eight|nine|ten)\\b.*");

        /** "Tyler left the game", "my friends got kicked", "I rage quit". */
        private static final Pattern LEAVE = Pattern.compile("^(?<who>.+?) (?:(?:would|could|will|just|finally|instantly|suddenly|had to|got to) )*(?<how>left|leave|leaves|quit|quits|rage ?quit(?:ted|s)?|disconnected|disconnect|disconnects|logged (?:off|out)|logs? (?:off|out)"
                + "|(?:got|get|gets|was|were|be|is|are) (?:kicked|booted|disconnected|thrown)(?: out)?)(?<from> (?:out )?(?:of |from )?(?:the |this |my |our )?(?:game|server|match|lobby|minecraft))?(?: (?:right now|now|forever|already|immediately|instantly|please|for good))*[.!]*$");

        boolean leave() {
            Matcher m = LEAVE.matcher(t);
            if (!m.matches() || against) return false;
            String s = m.group("who"), them = Names.SOMEBODY.toLowerCase(Locale.ROOT);
            String to = s.matches("i|me") ? "me" : s.matches("we|all of us|everyone|everybody|every player|all (?:the )?players") ? "everyone"
                    : s.matches("(?:all )?(?:of )?(?:my |our )?friends?|everyone else|everybody else|the others") ? "friends" : s.matches("(?:my friend )?" + them) ? "another_player" : null;
            if (to == null) return false;
            // "I wish I left" is about something else. Leaving the game has to say so, unless somebody else is going.
            if (m.group("from") == null && m.group("how").matches("left|leave|leaves|quit|quits") && to.matches("me|everyone")) return false;
            who = to;
            return is("player_leaves", "now " + me() + " leave");
        }

        /** "All the items on the ground were gone": everything lying around, but nothing anyone is holding. */
        private static final Pattern GROUND_ITEMS = Pattern.compile("\\b(?:(?:dropped|loose|floating) items?|items? (?:that (?:were|are) )?(?:on|lying on|lying around on|all over) the (?:ground|floor)|items? lying (?:around|on the ground|on the floor)"
                + "|item entit(?:y|ies)|items? (?:that )?(?:people|players|everyone|i|we) dropped|(?:ground|floor) items?)\\b");
        private static final Pattern CLEARED = Pattern.compile("\\b(?:gone|disappear(?:ed)?|vanish(?:ed)?|despawn(?:ed)?|removed|deleted|cleared|cleaned(?: up)?|went away|(?:did ?n'?t|did not|never) exist(?:ed)?|(?:were|was) no|no more)\\b");

        boolean ground() {
            if (!GROUND_ITEMS.matcher(t).find() || !CLEARED.matcher(t).find() && !isGone(t)) return false;
            // Items that never go away are the other way round.
            if (has(t, "(?:never|did ?n'?t|would ?n'?t|do ?n'?t|wo ?n'?t|could ?n'?t) (?:de)?spawn\\w*|stop(?:ped)? (?:de)?spawning")) return false;
            who = "everyone";
            return is("clear_ground", "now E clear_ground");
        }

        boolean go() {
            if (owner == null || against || FIND.matcher(t).find()) return false;
            boolean moved = MOVED.matcher(t).matches() || has(t, "teleport(?:ed)?|tp|warp(?:ed)?");
            String in = has(t, "nether") ? ">the_nether" : has(t, "the end") ? ">the_end" : "";
            Matcher m = COORDS.matcher(t);
            if (m.find() && (has(t, "coord\\w*|co-?ordinates?|position|teleport(?:ed)?|tp") || t.matches(".*\\b(?:at|to)\\b.*") && moved)) {
                String x = coordinate(m.group(1)), y = m.group(3) == null ? "" : coordinate(m.group(2)), z = coordinate(m.group(3) == null ? m.group(2) : m.group(3));
                return is("teleport", "now " + me() + " go at:" + x + "," + y + "," + z + in);
            }
            if (!moved) return false;
            if ((m = MOVE.matcher(t)).find()) {
                long n = Math.max(1, Math.round(Numbers.value(m.group(1)))) * (m.group().contains("mile") ? 1609 : 1);
                String way = m.group(2);
                String by = way.matches("up|higher|above|in the .*|into the .*|off the .*") ? "0," + n + ",0" : way.matches("down|lower|below|under.*|deeper") ? "0,-" + n + ",0" : switch (way) {
                    case "north" -> "0,,-" + n;
                    case "south" -> "0,," + n;
                    case "east" -> n + ",,0";
                    case "west" -> "-" + n + ",,0";
                    default -> "";
                };
                return is("teleport", by.isEmpty() ? "now " + me() + " " + (way.equals("away") ? "scatter" : "ahead") + " x" + (way.equals("back") ? "-" : "") + n : "now " + me() + " go by:" + by);
            }
            if (Structures.in(t) == null && Biomes.in(t) == null && (has(t, "(?:in|inside|into|to|at)(?: \\w+)? (?:\\w+ )?(?:caves?|caverns?|ravine)") || has(t, "underground"))) return is("teleport", "now " + me() + " go cave");
            if (has(t, "(?:in|into|to|up in) (?:the )?(?:outer )?space")) return is("teleport", "now " + me() + " go by:0,1000,0");
            if (has(t, "(?:in|into|to|up in|above) (?:the )?(?:sky|clouds?|air)") && !has(t, "house|castle|base|island")) return is("teleport", "now " + me() + " go by:0,130,0");
            if (has(t, "(?:at|to|on|near|down at) (?:the )?bedrock(?: level)?")) return is("teleport", "now " + me() + " go bedrock");
            if (has(t, "(?:at|to|on|near|by) (?:the )?(?:world ?border|edge of the world|end of the world)")) return is("teleport", "now " + me() + " go border");
            if (has(t, "(?:at|to|back at|back to|in) (?:the )?(?:world )?spawn(?:ed|point| point)?") && !has(t, "egg|my friends?")) return is("teleport", "now " + me() + " go spawn");
            return false;
        }

        /** "The world spawn was here", "spawn was at 100 64 -200", "this was the spawn". Their own bed is another wish. */
        private static final Pattern SPAWN = Pattern.compile("^(?:(?:the|our) )?(?:new )?(?:world ?|server |game )?spawn(?: ?point)?(?: of the (?:world|server))? (?:(?:was|were|is|would be|could be|got|be|became)(?: (?:moved|changed|set|put))?|moved|changed)(?: (?:to|at))? (?<where>.+)$"
                + "|^(?:this|here|this spot|this place|where i am)(?: (?:was|is|would be|became))? (?:the )?(?:new )?(?:world ?|server )?spawn(?: ?point)?$|^(?:i|we|you) (?:could )?(?:set|change|move|moved|changed)(?: the)? (?:world ?|server )?spawn(?: ?point)?(?: (?:to|at))? (?<to>.+)$");

        boolean spawn() {
            Matcher m = SPAWN.matcher(t.replaceFirst("[.!]+$", ""));
            if (!m.matches() || against) return false;
            String where = m.group("where") != null ? m.group("where") : m.group("to") != null ? m.group("to") : "here";
            who = "everyone";
            Matcher c = COORDS.matcher(where);
            if (c.find()) {
                String x = coordinate(c.group(1)), y = c.group(3) == null ? "" : coordinate(c.group(2)), z = coordinate(c.group(3) == null ? c.group(2) : c.group(3));
                return is("change_spawn", "always E world_spawn at:" + x + "," + y + "," + z);
            }
            return where.matches("(?:right )?(?:here|where i am|where i'm standing|where im standing|on me)(?: (?:right )?now)?") && is("change_spawn", "always E world_spawn here");
        }

        /** Any game rule there is: "keep inventory was on", "there was no mob griefing", "random tick... ", "players sleeping percentage was 0". */
        boolean gameRules() {
            String r = WorldRules.read(t.replaceFirst("[.!]+$", ""));
            if (r == null) return false;
            who = "everyone";
            thing = r.split(" ")[3].split(">")[0];
            return is("game_rule", r);
        }

        static String coordinate(String s) {
            String n = s.replaceAll("(?:minus|negative) |-\\s?", "-");
            double v = n.matches("-?[\\d.]+") ? Double.parseDouble(n) : Numbers.value(n);
            return String.valueOf((long) Math.floor(Math.max(-29999900, Math.min(29999900, v))));
        }

        boolean weather() {
            if (has(t, "(?:clear|sunny|nice|good|perfect) (?:weather|sk(?:y|ies))|weather (?:was|were|is|would be|stayed|to be)(?: always| all)? (?:clear|sunny|nice|good|perfect)|it (?:was|were)(?: always)? sunny|(?:the )?sk(?:y|ies) (?:was|were)(?: always)? clear") && !against) return is("no_rain", "always E clear");
            if (!against && has(t, "(?:it|there) (?:was|were|is|would|started|always|had)(?: always| a| an| constantly)* (?:thunder(?:ing|ed|s|storms?|y)?|storming|stormy|lightning)")) return is("rain", "always E thunder");
            return false;
        }

        // --- Sizes, hearts, jumps and everything else with a number ---

        boolean size() {
            if (mob != null || !has(t, "(?:normal|regular|original|usual|average|ordinary|default|proper)[ -]*(?:human |player |person )?(?:sized?|side|height|heights|sizes|tall|scale)|(?:sized?|height|scale) (?:was |were |to be |to |went )?(?:back )?(?:to )?(?:normal|regular)")) return false;
            return is("normal_size", "now " + me() + " normal_size");
        }

        boolean safe() {
            if (owner == null) return false;
            String never = "(?:didn'?t|couldn'?t|never|don'?t|can'?t|wouldn'?t|not|wasn'?t able to|stopped)(?: ever| even| to| be able to)? (?:take|taking|took|get|getting|got|be|receive|suffer)(?: any| any more| hurt from| damaged? from| damage from)*";
            if (t.matches(".*\\b" + never + " (?:fall(?:ing)?(?: damage)?|heights)\\b.*") || has(t, "no fall damage|immune to fall(?: damage|ing)?|without fall damage|die(?:d)? from fall(?:ing)?") && !t.contains("more")) return is("no_fall_damage", "always " + me() + " no_fall");
            if (t.matches(".*\\b" + never + " (?:fire|burn(?:ing|ed|t)?|lava)(?: damage)?\\b.*") || has(t, "immune to (?:fire|lava|burning)(?: damage)?")) return is("fireproof", "always " + me() + " fireproof");
            if (t.matches(".*\\b" + never + " (?:damage|hurt|damaged|hit|injured)\\b(?! (?:from|by|with|to|as)).*") || has(t, "immune to (?:all )?(?:damage|everything|pain)|invulnerable|invulnerability|god ?mode|(?:no|zero) damage(?! (?:from|by))")) return is("easier", "always " + me() + " damage_taken x0");
            return false;
        }

        boolean jump() {
            if (owner == null || against) return false;
            Matcher m = Pattern.compile("\\b(?:jump|jumped|jumps|leap)\\b(?: up| over| as high as| really| super)*(?: to)? (\\d+|an?|one|two|three|four|five|six|seven|eight|nine|ten)(?: full| whole)? (?:blocks?|feet|meters?)\\b").matcher(t);
            if (!m.find()) return false;
            return is("jump_high", "always " + me() + " attribute jump_strength x" + Attributes.num(0.42 * Numbers.jump(Numbers.value(m.group(1)) + 0.05)), "always " + me() + " falldmg x0.5");
        }

        boolean attributes() {
            if (has(t, "pearls?|shields?|wish(?:es|ing)?|goat|chorus") && has(t, "cool ?downs?")) return false;
            Attributes.Said s = Attributes.in(t);
            if (s == null) return false;
            // "There was no gravity" is about everyone.
            if (owner == null && mob == null && s.ids().contains("gravity")) who = "everyone";
            thing = s.ids().getFirst();
            is("get_attribute", Attributes.rules(s, me(), mob).toArray(String[]::new));
            return true;
        }

        boolean numbers() {
            if (owner == null && mob == null) return false;
            double hearts = has(t, "hearts? (?:of|pottery|sherds?|shaped)|health boost") ? 0 : Numbers.hearts(t);
            if (hearts > 0 && !against) {
                hearts = Math.max(0.5, Math.min(512, hearts));
                if (mob != null) return is("change_mob", "always E mob_attribute " + mob + ">max_health x" + Attributes.num(hearts * 2));
                return is("more_health", "always " + me() + " attribute max_health x" + Attributes.num(hearts * 2));
            }
            double height = mob == null || mob.equals("all") ? 1.8 : Things.type(mob).getHeight();
            double size = Numbers.size(t, height);
            // "A big chicken 3 times" would still be a chicken.
            if (size > 0 && !against && !has(t, "jump\\w*|reach|chest|inventory|backpack|step|house|base")) {
                size = Math.max(0.0625, Math.min(16, size));
                if (mob != null) return is("change_mob", "always E mob_size " + mob + " x" + Attributes.num(size));
                if (!has(t, "as|like|of|than") || Things.mobIn(t) == null) return is(size < 1 ? "smaller" : "bigger", "always " + me() + " size x" + Attributes.num(size));
            }
            double times = Numbers.times(t);
            if (times <= 0 || against) return false;
            boolean slow = has(t, "slower|weaker|less|worse|lower");
            String n = " x" + Attributes.num(slow && times > 1 ? 1 / times : times);
            if (mob != null) {
                if (has(t, "eggs?")) return is("change_mob", "always E mob_eggs " + mob + n);
                if (has(t, "fast|faster|speed|quick|quicker|slow|slower")) return is("change_mob", "always E mob_speed " + mob + n);
                if (has(t, "health|hearts|hp|tougher|harder to kill")) return is("change_mob", "always E mob_health " + mob + n);
                if (has(t, "damage|strong|stronger|harder|strength|weaker")) return is("change_mob", "always E mob_attribute " + mob + ">attack_damage:times" + n);
                return false;
            }
            if (has(t, "mine|mined|mining|dig|dug|break|broke")) return is("mine_fast", "always " + me() + " mining" + n);
            if (has(t, "fly|flew|flying")) return is("fly", "always " + me() + " fly", "always " + me() + " attribute flying_speed>times" + n);
            if (has(t, "jump|jumped|jumping")) return is("jump_high", "always " + me() + " attribute jump_strength x" + Attributes.num(0.42 * Numbers.jump(1.25 * times)), "always " + me() + " falldmg x0.5");
            if (has(t, "damage|harder|stronger|strong|strength|weaker")) return is("strong", "always " + me() + " damage" + n);
            if (has(t, "health|hearts|hp")) return is("more_health", "always " + me() + " hearts" + n, "now " + me() + " heal");
            if (has(t, "fast|faster|speed|quick|quicker|slower|run|ran|walk|walked")) return is("fast", "always " + me() + " speed" + n);
            return false;
        }

        // --- What a body can have or miss ---

        boolean ills() {
            if (mob != null) return false;
            Ills.Said s = Ills.in(t);
            if (s == null) return false;
            Matcher cut = Ills.CUT.matcher(t);
            boolean theirs = cut.find();
            if (theirs) who = switch (cut.group(1)) {
                case "my" -> "me";
                case "our" -> "us";
                case "his", "her", "their" -> who;
                default -> cut.group(1).startsWith("every") ? "everyone" : cut.group(1).startsWith("my friend") ? "friends" : "another_player";
            };
            // "The flu didn't exist" is everybody's.
            if (owner == null && !theirs && !has(t, "me|my|i")) who = "everyone";
            thing = s.ids().getFirst();
            if (s.cure()) {
                List<String> ids = new ArrayList<>(s.ids());
                for (var e : Effects.in(t)) ids.add("effect:" + e.id());
                if (ids.contains("disabilities:blind")) ids.add("effect:blindness");
                return is("cure", ids.stream().distinct().map(id -> "now " + me() + " cure " + id).toArray(String[]::new));
            }
            return is(Ills.isLimb(thing) ? "lose_limb" : "get_ill", Ills.rules(s.ids(), me(), t).toArray(String[]::new));
        }

        boolean see() {
            if (against) return false;
            String m = mob != null ? mob : has(t, "(?:see|saw|spot)\\b.*") ? has(t, "(?:mobs|monsters|animals|entities)") ? "all" : Things.mobIn(t) : null;
            String s = t.replaceAll("glow ?(?:squids?|stone|berr(?:y|ies)|lichen|ink)", " ");
            if (m == null || !(mob != null ? has(s, "glow|glowed|glowing|glows|were outlined|visible through walls|(?:easy|easier) to (?:see|find|spot)") : has(t, "all|every|where|through|everywhere|glow\\w*"))) return false;
            if (mob == null && has(t, "spawn\\w*|have|had")) return false;
            thing = m;
            return is("change_mob", "always E mob_glows " + m);
        }

        // --- Pieces of the world ---

        boolean biome() {
            if (mob != null || has(t, "effect|potion|seeds?")) return false;
            String b = Biomes.in(t);
            boolean gone = b != null && isGone(t) && !Area.isBack(t);
            if (gone && !b.equals(Biomes.HERE) && (owner == null || t.contains("biome"))) {
                thing = b;
                return is("remove_biome", "always E biome_gone " + b);
            }
            if (gone) {
                thing = b;
                return is("remove_biome", "always E biome_gone here");
            }
            if (FIND.matcher(t).find() && owner != null && b != null && !b.equals(Biomes.HERE)) return is("find", "now W find biome:" + b);
            if (owner == null || against || !MOVED.matcher(t).matches() && !has(t, "teleport(?:ed)?")) return false;
            String at = Biomes.at(t);
            return at != null && is("teleport", "now " + me() + " go biome:" + at);
        }

        boolean area() {
            Area.Where a = Area.in(t);
            if (a == null || !a.shape().equals("chunk") && Things.mobIn(t) != null) return false;
            if (Area.isBack(t)) return is("undo");
            String into = Area.into(t, w.closest());
            if (into == null || against && !Area.isGone(t)) return false;
            who = a.who().isEmpty() ? "me" : a.who().equals("everyone") ? "everyone" : a.who().startsWith("my friend") ? "friends" : "another_player";
            thing = into;
            return is("change_area", "now " + me() + " area " + into + ">" + a.shape() + " x" + a.size());
        }

        boolean clear() {
            if (mob != null) return false;
            String what = Belongings.lost(t);
            if (what == null) return false;
            thing = what;
            return is("clear_items", "now " + me() + " clear " + what);
        }

        boolean structure() {
            // A village full of zombies is no reason to build another one.
            if (INFEST.matcher(t).find()) return false;
            String s = Structures.in(t);
            if (s == null) return false;
            Matcher m = Structures.said(t);
            String before = m.find() ? t.substring(0, m.start()) : t;
            thing = s;
            // Those are blocks as much as buildings, and blocks can go or change by themselves.
            if (s.endsWith("_portal") && !s.startsWith("#") && (isGone(t) || has(t, "turn(?:ed)?|into|became|become|made of"))) return false;
            if (isGone(t)) return !Area.isBack(t) && !has(t, "here") && !t.matches(".*\\bthere$") && is("remove_place", "always E structure_gone " + s);
            if (against || has(t, "portals?") && has(t, "open|opened|lit|active|activated|worked|closed|broken|turned on")) return false;
            if (FIND.matcher(t).find() && !has(t, "teleport(?:ed)?")) return is("find", "now W find " + s);
            boolean in = before.matches(".*\\b(?:in|at|to|inside|into|on|near|by|outside|next to)\\s+" + THE + "$") && !has(before, "lived? in|living in");
            if (in && owner != null) return is("teleport", "now " + me() + " go " + s);
            if (has(before, "there (?:was|were|is|be|would be|could be|to be)|had|have|has|got|get|own|owned|lived? in|living in|build|built|made|make|spawn(?:ed|s)?|appear(?:ed|s)?|put|placed?|give|gave|generated?|want|wanted") || has(t, "spawn(?:ed|s)?|appear(?:ed|s)?|here|in front of me|generated?|was built|next to me|in my|near me") || before.matches("\\s*" + THE)) {
                return !has(t, "map|loot|chest|key") && is("get_building", "now W build " + s);
            }
            return false;
        }

        boolean items() {
            boolean all = t.matches("(?:literally |absolutely )?everything[.!]*");
            if (against || !all && Belongings.stacks(w) == null) return false;
            thing = "";
            return is("get_item", "now " + me() + " give_wish");
        }

        static final Pattern EVERY = Pattern.compile("\\b(?:every(?: single)?|all(?: of)?(?: the)?|each)\\s+(?:(positive|good|beneficial|helpful|buff|nice|useful)|(negative|bad|harmful|evil|debuff|terrible))?\\s*(?:minecraft\\s+)?(?:potions?|status|beacon|buff)?\\s*(?:effects?|buffs?|debuffs?)\\b");

        boolean effects() {
            if (has(t, "potions?|arrows?|bottles?|beacons?|books?|splash|lingering") && !has(t, "effects?") || has(t, "sound|particle|special|side") && has(t, "effects?")) return false;
            // "A beacon with all effects" is a beacon.
            if (has(t, "beacons?|(?:potion|arrow|bottle)s? (?:with|of|that)")) return false;
            List<Effects.Said> all = new ArrayList<>(every(t));
            if (all.isEmpty()) {
                all.addAll(Effects.in(t));
                if (all.isEmpty() && has(t, "(?:was|were|be) glowing|glowed") && Things.mobIn(t) == null && Things.blockIn(t) == null) all.add(new Effects.Said("glowing", 1));
            }
            if (all.isEmpty() || owner == null && mob == null && !has(t, "me|my|there")) return false;
            thing = all.getFirst().id();
            if (against || has(t, "cured?|gone|went away|ran out|wore off|removed|disappeared|cleared")) return mob == null && is("cure", all.stream().map(e -> "now " + me() + " cure effect:" + e.id()).toArray(String[]::new));
            for (var e : all) rules.add(mob != null ? "always E mob_effect " + mob + ">" + e.id() + " x" + e.level() : "always " + me() + " effect " + e.id() + " x" + e.level());
            return is(mob != null ? "change_mob" : "get_effect");
        }

        // --- Mobs ---

        boolean crowd() {
            if (against) return false;
            Matcher m = Pattern.compile("^there (?:was|were|would be|is|are|could be|to be) (.+)$").matcher(t);
            if (!m.matches()) return false;
            // "There were creepers in my house" as well as "there were 100 withers", but not "there was a mob farm".
            String what = m.group(1).replaceFirst("^(?:always|suddenly|just|like|about|over|only) ", "");
            String s = what.replaceFirst("^(?:(?:an?|the|some|more|many|lots of|a lot of|tons of|a bunch of|another|way|\\d+|one|two|three|four|five|six|seven|eight|nine|ten|so many|a few|several|a couple(?: of)?|a million|an army of|a horde of|a herd of|a swarm of|evil|angry|giant|baby)\\s+)*", "");
            String who = mobAt(s);
            if (who == null) return false;
            thing = who;
            long n = Numbers.amount(what, 0, 64);
            boolean many = !what.matches("(?:an?|one|the|another)\\b.*");
            return is("spawn_mob", "now W horde " + who + (w.height() > 0 ? ">" + w.height() : "") + " x" + (n > 0 ? n : many ? 12 : 1));
        }

        /** The mob these words start with, if they don't go on to name something else ("cow farm", "creeper head"). */
        static String mobAt(String s) {
            String[] a = s.replaceAll("[^a-z0-9_ ]", " ").trim().split("\\s+");
            for (int len = Math.min(4, a.length); len > 0; len--) {
                String m = Things.mob(String.join(" ", Arrays.copyOfRange(a, 0, len)));
                if (m == null) continue;
                return a.length == len || a[len].matches("with|who|that|for|and|forever|again|now|instead|in|on|when|so|permanently|until|every|everywhere|here|there|around|near|behind|next|at|from|or|but|right|because|all|too|as|please|today|which|attacking|chasing|under|above|inside|mob|mobs|to|like|up|everyone|everybody|standing|walking|above|over|falling|if|while|by|outside") ? m : null;
            }
            return null;
        }

        private static final Pattern BECOME = Pattern.compile("\\b(?:was|were|be|became|become|into|to|am|looked like|act like|acted like)\\s+(?:(?:actually|really|just|literally|secretly|now|all|both|suddenly|turned into|like)\\s+)*(?:(?:an?|the|one|some|kind of|real|actual|living|friendly)\\s+)*((?:(?:baby|little|tiny|giant|huge|big|massive|small|adult|cute)\\s+)*)(.+)$");

        boolean become() {
            if (owner == null || against || has(t, "teleport(?:ed)?|friends with|next to|afraid|scared|spawn\\w*")) return false;
            Matcher m = BECOME.matcher(t);
            if (!m.find()) return false;
            String as = mobAt(m.group(2));
            if (as == null) return false;
            thing = as;
            String how = m.group(1);
            if (how.matches(".*(giant|huge|big|massive).*")) rules.add("always " + me() + " size x4");
            else if (how.matches(".*(tiny|small).*")) rules.add("always " + me() + " size x0.4");
            return is("become_mob", "always " + me() + " disguise " + as + (how.matches(".*(baby|little|cute).*") ? ">baby" : ""));
        }

        boolean rain() {
            Matcher m = Pattern.compile("^(?:it|the sky|the clouds) (?:was |were |would |could |always |just |started |suddenly )*rain(?:ed|ing|s)?\\s+(?:down\\s+)?(?:with\\s+)?(?:\\d+\\s+|some\\s+|lots of\\s+)?(.+)$").matcher(t);
            if (against || !m.matches()) return false;
            String what = mobAt(m.group(1));
            if (what == null) return false;
            thing = what;
            return is("spawn_mob", "now W raining " + what + " x12", "minute E raining " + what + " x6");
        }

        boolean drops() {
            Matcher m = Pattern.compile("^(?:when (?:i|you|we) (?:kill(?:ed)?|break|broke|mine[d]?) (?:an?|the)? ?)?(.+?)(?:'s)?[ -](?:always |just |only |all |would |could |to )*(?:dropped|drops?|gave me|give me|lay|laid|pooped|poop(?:ed)?)\\s+(.+)$").matcher(t);
            if (against || !m.matches() || owner != null && !owner.equals("another_player")) return false;
            String said = m.group(2).replaceFirst("^(?:me|us|like|always|only|just)\\s+", "").replaceAll("\\s+(?:instead|when|every time|each time|if|all the time|too).*$|[.!?]+$", "");
            String item = Things.item(said.replaceFirst("^(?:an?|some|\\d+|one|two|three|four|five|six|seven|eight|nine|ten|a stack of|stacks of|a lot of|lots of)\\s+", ""));
            if (item == null) item = Things.itemIn(said);
            if (item == null) return false;
            long n = Numbers.amount(said, 0, Things.get(item).getMaxCount());
            String x = " x" + Math.max(1, Math.min(1000, n)), from = m.group(1);
            who = "me";
            thing = item;
            String mob = has(from, "(?:mobs?|monsters?|animals?)") ? "all" : Things.mobIn(from);
            if (mob != null) return is("change_drops", "always E " + (t.matches(".*\\b(?:lay|laid)\\b.*") ? "mob_lays " : "mob_drops ") + mob + ">" + item + x);
            List<String> blocks = Things.blocks(from, false, "", "");
            if (blocks.isEmpty()) return false;
            return is("change_drops", "always E block_drops " + (blocks.getFirst().equals(Things.GROUND) || has(from, "(?:every|all|any)(?: the| single)? blocks?") ? "all" : blocks.getFirst()) + ">" + item + x);
        }

        private static final Map<String, String> COLORS = Map.of("grey", "gray", "light grey", "light_gray", "light gray", "light_gray", "light blue", "light_blue", "violet", "purple", "turquoise", "cyan", "gold", "yellow", "tan", "brown");

        boolean mobs() {
            if (mob == null) return false;
            boolean gone = Area.isGone(t);
            if (has(t, "bab(?:y|ies)|children|kids")) return is("change_mob", "always E " + (against || gone ? "mob_grown " : "mob_baby ") + mob);
            if (!against && has(t, "adults?|grown ups?|grown-ups?|fully grown|full grown")) return is("change_mob", "always E mob_grown " + mob);
            if (against) return false;
            Matcher m = Pattern.compile("\\b(?:was|were|be|became|become|turned?|turn|to|into|colou?red|dyed|painted|are|is)\\s+(?:(?:all|always|just|only|bright|dark|really|colou?red|turned|dyed|be|the colou?r|into)\\s+)*([a-z]+(?: [a-z]+)*)").matcher(t);
            if (m.find()) {
                String said = m.group(1).replaceAll("[.!?]+$", "").trim();
                String color = said.replaceFirst("\\s+(?:colou?red|sheep|shulkers?|wool|instead|forever|now)$", "");
                color = COLORS.getOrDefault(color, color.replace(' ', '_'));
                boolean dyes = mob.equals("sheep") || mob.equals("shulker");
                if (color.matches("rainbow|multicolou?red|random_colou?rs?|different_colou?rs|colou?rful")) return dyes && is("change_mob", "always E mob_color " + mob + ">rainbow");
                if (DyeColor.byId(color, null) != null) return dyes && is("change_mob", "always E mob_color " + mob + ">" + color);
                if (said.equals("upside down")) return is("change_mob", "always E mob_flipped " + mob);
                if (said.matches("silent|quiet|muted?|speechless")) return is("change_mob", "always E mob_silent " + mob);
                if (said.matches("on fire|burning|always on fire")) return is("change_mob", "always E mob_burns " + mob);
                if (said.matches("frozen|paralyzed|statues?|stuck in place|unable to move|motionless")) return is("change_mob", "always E mob_frozen " + mob);
                String block = said.replaceFirst("^(?:(?:an?|the|some|made|out|of|pure|solid|actual|real|big|giant)\\s+)+", "");
                // "Cows were pigs" is one mob for another, and "nice" or "dead" aren't things at all.
                if (Things.mob(block) == null && !block.matches("dead|gone|air|nothing|light|barrier|lead|leash|bow|target|repeater|observer")) {
                    String into = Things.solid(block) != null ? Things.solid(block) : Things.item(block);
                    if (into != null) return is("change_mob", "always E mob_block " + mob + ">" + into);
                }
            }
            return false;
        }
    }
}
