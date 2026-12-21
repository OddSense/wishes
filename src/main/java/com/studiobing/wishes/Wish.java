package com.studiobing.wishes;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** A wish the AI has read: what kind it is, what it named, and which loopholes were closed. */
public record Wish(String text, String kind, String thing, String closest, long amount, String who, List<String> finePrint, List<String> rules, Names.Said said) {
    public Wish(String text, String kind, String thing, String closest, long amount, String who, List<String> finePrint, List<String> rules) {
        this(text, kind, thing, closest, amount, who, finePrint, rules, null);
    }

    /** A wish as the AI understood it. {@code rules} are for the ones that could be read word for word. */
    public Wish(String text, String kind, String thing, String closest, long amount, String who, List<String> finePrint) {
        this(text, kind, thing, closest, amount, who, finePrint, List.of());
    }

    /** The same wish for whoever made it: "I wish OddSense was a cow", said by OddSense. */
    Wish mine() {
        return new Wish(text, kind, thing, closest, amount, "me", finePrint, rules.stream().map(r -> r.replaceFirst("^(\\S+) T ", "$1 W ")).toList(), said);
    }

    Wish with(List<String> rules) {
        return new Wish(text, kind, thing, closest, amount, who, finePrint, rules, said);
    }

    /** The same wish, and which players it named. */
    Wish naming(Names.Said said) {
        return new Wish(text, kind, thing, closest, amount, who, finePrint, rules, said);
    }

    /** What was really wished, with usernames in it. */
    String words() {
        return said == null ? text : said.text();
    }

    /** "I wish", "we wish", "wish I", "just wish": said on purpose or not. */
    static final Pattern SAID = Pattern.compile("\\b(i|we|id|i'd)\\s+(just\\s+|really\\s+|only\\s+|kinda\\s+|do\\s+)*wish\\b|^\\W*(man\\s+|bro\\s+|ugh\\s+|god\\s+)?wish\\s+(i|we|my|it|the|there|for)\\b",
            Pattern.CASE_INSENSITIVE);

    public static boolean isIn(String message) {
        return SAID.matcher(message).find();
    }

    /** "At 100,200,300" is a place, not a hundred million. */
    private static final Pattern PLACE = Pattern.compile("(?i)\\b(coord\\w*|at|to|position|xyz)((?: \\w+)? )(-?\\d+),(-?\\d+),(-?\\d+)(?![\\d,])");

    /** "Three million", "1,000" and "5k" are all numbers. People say them one way, and speech recognition writes them another. */
    public static String tidy(String text) {
        return Numbers.tidy(PLACE.matcher(text).replaceAll("$1$2$3 , $4 , $5").replaceAll(" , ", ", "));
    }

    /** The AI answers with a bare list, [kind, thing, closest, amount, for, fine print]: half the typing, so half the wait. */
    public static Wish read(String text, JsonArray a) {
        List<String> fine = new ArrayList<>();
        for (JsonElement e : a.get(5).getAsJsonArray()) fine.add(e.getAsString());
        return new Wish(text, a.get(0).getAsString(), clean(a.get(1).getAsString()), clean(a.get(2).getAsString()),
                a.get(3).getAsLong(), a.get(4).getAsString(), fine).fixed();
    }

    /** The wish, if it's plain enough to need no AI, or null. */
    static Wish plain(String text) {
        return Exact.knows(text) ? unread(text) : Quick.read(text);
    }

    /** For when the AI can't answer: the mod still does something. */
    public static Wish unread(String text) {
        return new Wish(text, "something_else", "", "", 0, "me", List.of()).fixed();
    }

    private static String clean(String s) {
        return s.toLowerCase(Locale.ROOT).replace("minecraft:", "").replace('_', ' ').trim();
    }

    public boolean says(String... words) {
        return saysIn(text, words);
    }

    static boolean saysIn(String text, String... words) {
        String t = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ") + " ";
        for (String w : words) if (t.contains(" " + w + " ") || t.contains(" " + w + "s ")) return true;
        // One slip of the finger in a long word: "expodes" is still "explodes".
        for (String said : t.trim().split(" ")) {
            if (said.length() < 6) continue;
            for (String w : words) if (w.length() >= 6 && w.charAt(0) == said.charAt(0) && (slip(said, w) || slip(said, w + "s"))) return true;
        }
        return false;
    }

    /** Whether two words are one missing, extra, wrong or swapped letter apart. */
    static boolean slip(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return false;
        int i = 0, x = a.length(), y = b.length();
        while (i < x && i < y && a.charAt(i) == b.charAt(i)) i++;
        while (x > i && y > i && a.charAt(x - 1) == b.charAt(y - 1)) {
            x--;
            y--;
        }
        return x - i <= 1 && y - i <= 1 || x - i == 2 && y - i == 2 && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i);
    }

    private static final Pattern UP = Pattern.compile("\\b(\\d{1,4})\\s*(blocks?|meters?|m)?\\s*(above|over|up|high|in the air|in the sky)\\b", Pattern.CASE_INSENSITIVE);

    /** How far up things should start falling, 0 if nobody said. */
    public int height() {
        var m = UP.matcher(text);
        if (m.find()) return Math.min(300, Integer.parseInt(m.group(1)));
        return says("above", "over my head", "the sky", "fell", "fall", "falling", "rained", "raining", "rain", "dropped on") ? 25 : 0;
    }

    private static final Pattern TARGET = Pattern.compile("\\b(?:on top of|onto|on|near|around|behind|above|over|under|attacked|chased|surrounded|after|at|hit|struck|strike|killed)\\s+(my friends|everyone else|everybody else|everyone|everybody|[a-z0-9_]{2,16})\\b", Pattern.CASE_INSENSITIVE);

    /** Who things should land on: "on me", "above my friends", "attacked tyler". Null if nobody was named. */
    private String landsOn() {
        var m = TARGET.matcher(text);
        String who = null;
        while (m.find()) {
            String w = m.group(1).toLowerCase(Locale.ROOT);
            if (w.equals("me") || w.equals("us")) who = w;
            else if (w.equals("my friends") || w.endsWith(" else")) who = "friends";
            else if (w.startsWith("every")) who = "everyone";
            else if (!w.matches("the|this|that|here|there|my|our|your|all|spawn|night|ground|top|once|a|an|it|them|people|fire|earth|home|least|will|sight|by|in|some|from|with|like|again|and|until|twice|times|\\d+")) who = "another_player";
        }
        return who;
    }

    /** Real words for real life. The mod stays out of these instead of acting them out. */
    private static final Pattern SERIOUS = Pattern.compile("\\b(kill(ing)? myself|(i|i'd) (was|were|be) dead|i (could|would|can) (just )?die|(want|wanted) to die|(was|were) never born|wasn'?t alive|hurt myself)\\b", Pattern.CASE_INSENSITIVE);

    public static boolean isSerious(String message) {
        return SERIOUS.matcher(message).find();
    }

    private static final Set<String> PEOPLE = Set.of("friends_behave", "love");
    static final Pattern WISH = Pattern.compile("\\bwish(ed|es)?\\b\\s*((that|for)\\s+)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern VERB = Pattern.compile("\\s(was|were|wasn'?t|weren'?t|would|wouldn'?t|could|couldn'?t|had|hadn'?t|has|got|is|are|did|didn'?t|don'?t|can|spawned|appeared|exploded|came|liked|loved|hated|stopped|attacked|rained|"
            + "turned|became|kept|never|just|looked|followed|spawn|appear|died|broke|moved|ran|flew)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern ME = Pattern.compile("(i|i'm|im|i'd|id|my|me|we|we're|our|us)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern FRIENDS = Pattern.compile("(all )?(of )?(my |our )?(friends?|teammates?|everyone else|everybody else|the others)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT = Pattern.compile("\\b(not|no|never|stop|stopped|without|don'?t|didn'?t|doesn'?t|wasn'?t|weren'?t|isn'?t|aren'?t|wouldn'?t|can'?t|couldn'?t|hadn'?t|haven'?t|won'?t)\\b", Pattern.CASE_INSENSITIVE);
    /** Kinds that change whoever the wish is about. Said about a mob, they mean the mob. */
    private static final Set<String> ABOUT_SOMEONE = Set.of("bigger", "smaller", "fast", "strong", "more_health", "invisible", "never_die", "fly", "jump_high", "become_mob", "easier", "hurt_me", "something_else",
            "friends_behave", "love", "remove_mob", "get_animal", "mobs_friendly", "spawn_mob", "kill_boss", "rain", "change_block");

    /** Kinds that happen to a person, and words in front of a verb that aren't one. */
    private static final Set<String> SOMEBODY = Set.of("bigger", "smaller", "fast", "strong", "invisible", "fly", "become_mob", "change_mob", "hurt_me", "more_health", "never_hungry", "never_die");
    /** Kinds that hand somebody something or make them better at something. */
    private static final Set<String> GETTING = Set.of("get_item", "get_xp", "get_animal", "get_building", "jump_high", "no_fall_damage", "see_dark", "breathe_water", "fireproof", "mine_fast", "lucky", "easier", "tools_never_break", "keep_items", "something_else");
    private static final Set<String> NOBODY = Set.of("there", "this", "that", "something", "someone", "somebody", "nobody", "nothing", "everything", "anything", "falling", "things", "life", "food", "lava", "fire", "water", "you", "they", "these", "those", "one", "swimming", "fighting");

    private static final Pattern GETS = Pattern.compile("\\b(had|have|has|got|get|for|want|wanted|owned)\\s+(a|an|some|the|full|\\d+|[a-z]+)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern WITH = Pattern.compile("\\b(was|were|be) (\\w+ )?(with|next to|beside|near) (my friends?|everyone else|the others)\\b", Pattern.CASE_INSENSITIVE);

    /** What comes after "I wish". */
    String rest() {
        var m = WISH.matcher(text);
        return m.find() ? text.substring(m.end()).trim() : text;
    }

    static final Pattern DIED = Pattern.compile("^(i|we|we all|all of us) (just |all |instantly |suddenly |randomly )?(died|die|dropped dead|(was|were|got) (all |just |instantly )?killed)\\b(?! (less|fewer|more|in real))", Pattern.CASE_INSENSITIVE);
    private static final Pattern SEED = Pattern.compile("\\b(world|map|server|different|new) (world |map |server )?seed\\b", Pattern.CASE_INSENSITIVE);

    public boolean isAgainst() {
        return NOT.matcher(text).find();
    }

    /** The mob the wish is about: "fish were giant" is about fish, "I was a fish" and "tyler was a fish" aren't. "all" for every mob, or null. */
    String subject() {
        String r = rest();
        if (ME.matcher(r).matches()) return null;
        String s = VERB.matcher(" " + r).replaceFirst("").trim();
        if (s.equalsIgnoreCase("there") || s.equalsIgnoreCase("it") || s.isEmpty()) s = r;
        if (s.toLowerCase(Locale.ROOT).matches("(all |every |the )*(mobs?|animals?|monsters?|everything)")) return s.toLowerCase(Locale.ROOT).contains("everything") ? null : "all";
        List<String> mobs = Things.mobsIn(s);
        return mobs.isEmpty() ? null : mobs.getFirst();
    }

    /** Sorts out the few mix-ups the small AI is known to make, using what the game itself knows about the words. */
    private static final java.util.Map<String, Pattern> NEEDS = java.util.Map.ofEntries(needs("always_night", "night|dark|midnight|moon|stars?|sleep|bed|evening|sunset|dusk"), needs("always_day", "day|morning|sun|light|noon|bright|dawn|night|dark"),
            needs("bigger", "big|huge|giant|gigant|tall|large|grow|grew|massive|enormous|height|size|titan|colossal|high|feet|foot|blocks|tower|fat"), needs("smaller", "small|tiny|short|little|shrink|shrunk|shrank|mini|size|ant|mouse|microscop|pocket|baby"),
            needs("easier", "eas|hard|difficult|peaceful|damage|hurt|strong|weak|armor|tank|tough|invincib|protect|safe|hit|resist|harmless|surviv|better|pain|shield"), needs("fireproof", "fire|lava|burn|hot|heat|flame|magma|nether"),
            needs("jump_high", "jump|leap|hop|bounc|high|over"), needs("fast", "fast|speed|quick|run|ran|sprint|slow|zoom|rac|flash|sonic|catch|walk|move"), needs("fly", "fl[yei]|wing|jetpack|hover|creative|glid|superman|soar|air|float|sky"),
            needs("mine_fast", "min|dig|dug|break|broke|pick|haste|chop|shovel|axe|fast"), needs("never_hungry", "hung|eat|ate|food|starv|full|fed|satur|appetite|meal"), needs("invisible", "see|invis|hid|ghost|unseen|vanish|transparent|notic|find me|look"),
            needs("breathe_water", "breath|water|drown|fish|swim|sea|ocean|gill|air|oxygen|mermaid|down"), needs("see_dark", "dark|see|vision|bright|light|torch|cave"), needs("get_xp", "xp|level|lvl|experience|enchant"),
            needs("friends_behave", "talk|yell|shout|scream|shut|speak|spoke|sing|loud|hit|hurt|fight|fought|punch|attack|kill|pvp|steal|stole|stop|nice|kind|behav|leave|left|annoy|mean|troll|grief|follow|listen|help|love|like|hate|trust|betray|peace|friendly|bully|bother|prank|touch|break|broke|take|took|chest|stuff|respect|mad|angry|sorry|stay|come|came|quiet|better|good|loyal|with me|play|damage|harm|alone|kick|chas"));

    private static java.util.Map.Entry<String, Pattern> needs(String kind, String words) {
        return java.util.Map.entry(kind, Pattern.compile("(?i)(?<![a-z])(?:" + words + ")"));
    }

    /** Not something the mod does to anybody. */
    static final Pattern CRUDE = Pattern.compile("\\b(?:boob\\w*|(?<!chicken )breasts?|tits|titt\\w+|cleavage|penis\\w*|dicks?|cock|vagina\\w*|genitals?|nudes?|naked)\\b", Pattern.CASE_INSENSITIVE);

    Wish fixed() {
        if (CRUDE.matcher(text).find()) return new Wish(text, "something_else", "", "", 0, "me", finePrint);
        Wish exact = Exact.read(this);
        if (exact != null) return exact;
        String k = kind, t = thing, f = who;
        // It takes gibberish for a change of heart, and would take back everything over a cough.
        if (k.startsWith("undo") && !Undo.isMeant(text)) k = "something_else";
        String about = subject();
        boolean me = ME.matcher(rest()).matches() && !FRIENDS.matcher(rest()).matches();
        if (FRIENDS.matcher(rest()).matches()) f = "friends";
        else if (me && f.equals("another_player") && !k.equals("player_dies") && !k.equals("friends_behave")) f = "me";
        else if (about != null && f.equals("another_player")) f = "me";
        if (f.equals("me") && rest().toLowerCase(Locale.ROOT).matches("(we|us|we're|our)\\b.*")) f = "us";
        // "Max was a frog": one word that isn't a mob and does something is a player.
        String someone = VERB.matcher(" " + rest()).replaceFirst("").trim().toLowerCase(Locale.ROOT);
        if (someone.matches("(everyone|everybody|all of us|all players|every player)")) f = "everyone";
        else if (!me && about == null && f.equals("me") && SOMEBODY.contains(k) && someone.matches("[a-z0-9_]{3,16}") && !NOBODY.contains(someone) && Things.droppable(someone) == null) f = "another_player";
        // "Tyler had a diamond sword": it's Tyler who gets it.
        else if (!me && f.equals("me") && GETTING.contains(k) && "another_player".equals(Exact.owner(rest().toLowerCase(Locale.ROOT)))) f = "another_player";
        // It sometimes answers with a name from its own examples. Only keep what was really said.
        if (!t.isEmpty() && !sharesWord(t)) t = "";
        String mob = Things.mobIn(text);
        // "Creepr" is no mob, but the AI knew which one was meant.
        if (mob == null && Set.of("spawn_mob", "change_mob", "remove_mob", "get_animal", "become_mob").contains(k) && !t.isEmpty()) mob = Things.mob(t);
        long n = amount;
        String counted = text;
        if (Gear.isSpecial(text)) {
            // "A sharpness 255 sword" is one sword.
            counted = Gear.bare(text);
            if (!Pattern.compile("\\b" + n + "\\b").matcher(counted).find() && !says("stack", "stacks")) n = 0;
        }
        if (n <= 0) {
            // It drops a number now and then ("50 levels"), but the number is right there in the text.
            var digits = Pattern.compile("\\b(\\d{1,15})\\b").matcher(UP.matcher(counted).replaceAll(" "));
            if (digits.find()) n = Long.parseLong(digits.group(1));
        }
        String c = t.isEmpty() && !Things.isKnown(closest) || isFiller(closest) ? "" : closest;
        if (isFiller(t)) t = "";
        if (mob != null && PEOPLE.contains(k)) k = "mobs_friendly";
        // A spawner or a spawn egg is a thing, nothing has to spawn.
        boolean appears = saysIn(text.replaceAll("(?i)(?<![a-z])(spawn[ _]?eggs?|spawners?|attached)(?![a-z])", " "), "spawn", "spawned", "spawning", "appear", "appeared", "showed up", "attacked", "chased", "surrounded", "swarmed", "summon", "summoned", "came to", "came after", "invaded", "chasing");
        if (mob != null && appears && !isAgainst() && !k.equals("kill_boss") && !(k.equals("get_animal") && n <= 1)) k = "spawn_mob";
        else if (mob != null && appears && isAgainst() && k.equals("spawn_mob")) k = "remove_mob";
        else if (about != null && ABOUT_SOMEONE.contains(k) && !(isAgainst() && k.equals("remove_mob")) && !Granter.change(about, text, this).isEmpty()) k = "change_mob";
        else if (about != null && k.equals("player_dies")) k = "remove_mob";
        else if (k.equals("change_mob") && about == null) {
            if (mob != null && says("was a", "was an", "were a", "were an", "were all", "were")) k = "become_mob";
            else if (says("big", "bigger", "giant", "huge", "tall", "taller", "massive")) k = "bigger";
            else if (says("small", "smaller", "tiny", "short", "shorter", "little")) k = "smaller";
            else if (says("fast", "faster", "quick")) k = "fast";
        } else if (k.equals("change_mob") && isAgainst() && Granter.change(about, text, this).isEmpty()) k = "remove_mob";
        if (k.equals("change_mob") && ("wither".equals(mob) || "ender_dragon".equals(mob)) && says("easy", "easier", "weak", "weaker", "dead", "one hit")) k = "kill_boss";
        String place = Things.place(text);
        if (("the_end".equals(place) || "the_nether".equals(place)) && Set.of("kill_boss", "remove_mob", "remove_block", "something_else").contains(k) && (!k.equals("remove_block") || Things.block(t) == null) && says("gone", "exist", "existed", "disappear", "disappeared", "closed", "a thing")) k = "remove_place";
        // "I was in a cave" isn't looking for anything.
        if (k.equals("find") && !Exact.FIND.matcher(text.toLowerCase(Locale.ROOT)).find()) k = me && Things.place(text) != null ? "teleport" : "something_else";
        if (k.equals("get_item") && says("jetpack", "wings")) k = "fly";
        if (k.equals("fast") && says("haste")) k = "mine_fast";
        if (me && Set.of("love", "friends_behave", "something_else").contains(k) && WITH.matcher(text).find()) k = "teleport";
        if (Set.of("get_item", "something_else", "teleport", "easier", "lucky").contains(k) && !says("potion", "arrow", "book", "beacon", "bottle")) k = effect(k);
        if (k.equals("easier") && says("find", "drop", "dropped", "loot")) k = "lucky";
        if (k.equals("something_else") && says("rain", "raining", "rained", "storm")) k = "rain";
        if (k.equals("more_wishes") && !rest().toLowerCase(Locale.ROOT).contains("wish")) {
            k = "get_item";
            if (t.isEmpty() && says("food")) t = "food";
        }
        if (k.equals("get_item") && says("could open", "could use", "could talk", "could breathe")) k = "something_else";
        if (isAgainst() && says("burn", "burning", "burned", "on fire") && !says("water", "sun", "food") && Set.of("never_hungry", "never_die", "breathe_water", "hurt_me", "something_else").contains(k)) k = "fireproof";
        if (me && (k.equals("player_dies") || k.equals("something_else") || k.equals("spawn_mob") && mob == null && Things.droppable(rest()) == null) && !isAgainst()
                && says("explode", "exploded", "blew up", "blow up", "lightning", "on fire", "burned", "burnt", "hurt", "hit", "launched", "crushed", "anvil")) k = "hurt_me";
        // Wishing to die is about the wisher, not about whoever else is online.
        if (Set.of("player_dies", "something_else", "never_die").contains(k) && DIED.matcher(rest()).find() && !isAgainst()) {
            k = "hurt_me";
            f = rest().toLowerCase(Locale.ROOT).startsWith("i ") ? "me" : "us";
        }
        // "Stone was tnt" names two blocks, or everything and one block.
        // "Stone was cheese" confuses the AI about the kind, but not about what cheese is closest to.
        boolean maybe = Set.of("change_block", "change_mob", "something_else").contains(k) && about == null && !me && says("was", "were", "turned", "became");
        List<String> blocks = Things.blocks(text, maybe || k.equals("change_block"), t, c);
        boolean named = !blocks.isEmpty() && !blocks.equals(List.of(Things.GROUND));
        if (!blocks.isEmpty() && about == null && Things.isNothing(rest()) && !isAgainst() && (!me || k.equals("change_block"))) k = "remove_block";
        if (about == null && !me && blocks.size() >= 2 && says("was", "were", "turned into", "became", "made of", "made out of", "would be", "turn into", "to be", "be", "turned", "turn") && !isAgainst()) k = "change_block";
        if (k.equals("change_block") && blocks.size() < 2) k = blocks.size() == 1 && says("gone", "broke", "broken", "break", "disappear", "disappeared", "exploded", "explode") ? "remove_block" : "something_else";
        // TNT, anvils, diamonds: whatever turns up without being a mob.
        String drop = mob != null ? null : Things.droppable(rest()) != null ? Things.droppable(rest()) : Things.droppable(closest.replace(' ', '_'));
        // Feather Falling is an enchantment, nothing comes down.
        boolean fell = saysIn(Gear.bare(text), "rained", "raining", "rain", "fell", "falling", "fall from", "dropped on", "drop on");
        boolean many = drop != null && Things.isSpecial(drop) && (k.equals("hurt_me") || k.equals("player_dies")) && n > 1;
        boolean blast = "tnt".equals(drop) && says("explode", "exploded", "exploding", "blow up", "blew up", "went off", "lit");
        if (drop != null && !isAgainst() && !k.startsWith("undo") && !k.equals("change_block") && !(k.equals("get_item") && !appears && !fell)
                && (k.equals("spawn_mob") && kind.equals("spawn_mob") && (Things.isSpecial(drop) || !says("explode", "exploded", "exploding")) || appears || fell && !k.equals("no_fall_damage") || blast || many)) k = "spawn_thing";
        if (k.startsWith("spawn_")) {
            String on = landsOn();
            if (on != null) f = on;
        }
        if (mob != null && k.equals("something_else") && says("was a", "was an", "were a", "were an", "could be a", "could be an")) k = "become_mob";
        if (k.equals("bigger") && says("tiny", "small", "smaller", "short", "shorter", "little") && !says("bigger", "taller", "big")) k = "smaller";
        if (k.equals("get_building") && !t.isEmpty() && Things.item(t) != null) k = "get_item";
        if (k.equals("get_item") && !says("egg") && mob != null && Things.item(t) == null && t.equals(mob.replace('_', ' '))) k = "get_animal";
        if (k.equals("remove_mob") && mob == null) k = "remove_block";
        if ((k.equals("spawn_mob") || k.equals("change_mob")) && mob == null && !"all".equals(about)) k = "something_else";
        if (k.equals("remove_block") && mob != null && Things.block(t) == null) k = "remove_mob";
        if (k.equals("remove_block") && Things.place(text) != null && !named) k = "remove_place";
        if (k.equals("something_else") && mob != null && says("gone", "disappear", "exist", "a thing", "not real", "go away")) k = "remove_mob";
        // Deleting a boss would leave the game unbeatable, so it becomes easy to kill instead.
        if (k.equals("remove_mob") && ("ender_dragon".equals(mob) || "wither".equals(mob))) k = "kill_boss";
        if (k.equals("more_health") && says("food", "eat", "snack", "meal")) {
            k = "get_item";
            t = "food";
        }
        if (k.equals("strong") && says("fast", "faster", "speed", "run") && !says("damage", "hit", "stronger")) k = "fast";
        if ((k.equals("breathe_water") || k.equals("never_die")) && says("lava", "fire", "burn") && !says("water", "underwater", "drown")) k = "fireproof";
        // "A sword that one shots everything" is a sword. "My sword did more damage" is strength.
        if (k.equals("strong") && !says("my", "our") && says("sword", "axe", "bow", "mace", "trident", "spear")) {
            k = "get_item";
            t = Things.firstOf(text, "sword", "axe", "bow", "mace", "trident", "spear");
        }
        // "I wish I had an unbreakable pickaxe" is after a pickaxe. "I wish my pickaxe was unbreakable" isn't.
        if (Set.of("strong", "tools_never_break", "mine_fast", "never_die", "fast", "easier", "something_else", "fireproof", "breathe_water", "lucky", "jump_high", "no_fall_damage", "more_health").contains(k) && Gear.isSpecial(text) && GETS.matcher(rest()).find() && Things.itemIn(Gear.bare(rest())) != null) {
            k = "get_item";
            t = "";
        }
        // Nothing was named that could be handed over, or it only got here because nothing else fit ("everything was normal").
        if (k.equals("something_else") && !t.isEmpty() && says("had", "have", "for", "get", "got", "want", "need") && !isAgainst()) k = "get_item";
        // "A different world seed" isn't something to plant.
        if (k.equals("get_item") && SEED.matcher(text).find()) k = "something_else";
        if (k.equals("spawn_thing")) t = Things.isSpecial(drop) || t.isEmpty() ? drop : t;
        // "It was winter" is no wish for night, and "3 legs" makes nobody bigger. The AI always answers something, so the words have to agree.
        if (k.equals(kind) && NEEDS.containsKey(k) && !NEEDS.get(k).matcher(text).find()) k = "something_else";
        if (k.equals("fireproof") && says("breathe fire", "breath fire", "shoot fire", "spit fire", "throw fire")) k = "something_else";
        // "Gold was stronger than diamond" compares two things. Neither turns into the other.
        if (k.equals("change_block") && says("than") && !says("turned", "turn", "into", "became", "made of")) k = "something_else";
        return new Wish(text, k, t, c, n, f, finePrint);
    }

    /** What the AI says when it has no idea: paper, a compass, a book. Only real if somebody asked for one. */
    private boolean isFiller(String s) {
        String b = s.replace('_', ' ');
        return switch (b) {
            case "paper" -> !says("paper", "letter", "note", "money", "ticket", "certificate", "contract", "page", "document", "license", "bill", "dollar", "newspaper", "poster", "homework", "test", "diploma", "origami", "receipt", "card", "sheet", "scroll", "tissue", "toilet paper");
            case "compass" -> !says("compass", "gps", "navigation", "navigator");
            case "map", "filled map", "empty map" -> !says("map", "atlas", "chart");
            case "book", "written book", "writable book", "knowledge book" -> !says("book", "novel", "diary", "journal", "story", "comic", "manual", "guide", "bible", "notebook", "dictionary", "magazine", "textbook", "manga");
            case "clock" -> !says("clock", "watch", "timer", "alarm");
            case "barrier", "structure void", "debug stick", "name tag" -> !says(b);
            default -> false;
        };
    }

    /** Potion effects by name: "I wish I had saturation" isn't after a chicken called Saturation. */
    private String effect(String k) {
        return says("saturation") ? "never_hungry" : says("regeneration", "regen", "absorption", "health boost") ? "more_health" : says("haste") ? "mine_fast" : says("strength") ? "strong"
                : says("jump boost") ? "jump_high" : says("night vision") ? "see_dark" : says("water breathing") ? "breathe_water" : says("fire resistance", "fire res") ? "fireproof"
                : says("invisibility") ? "invisible" : says("resistance") ? "easier" : says("slow falling") ? "no_fall_damage" : says("speed") && !says("mining speed", "attack speed") ? "fast" : k;
    }

    private boolean sharesWord(String t) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String w : t.split(" ")) {
            if (w.length() < 3) continue;
            if (lower.contains(w.substring(0, Math.min(4, w.length())))) return true;
            // It quietly fixes spelling: "in the ened" comes back as "end".
            for (String said : lower.split("[^a-z0-9]+")) if (said.length() >= 3 && said.charAt(0) == w.charAt(0) && slip(said, w)) return true;
        }
        return false;
    }
}
