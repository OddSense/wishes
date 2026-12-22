package com.studiobing.wishes;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plain wishes, sorted without the AI. While the game is running the AI takes about two seconds, because it shares the
 * graphics chip with it, and "I wish I had a diamond" only has one answer anyway. A wish has to fit from its first word
 * to its last; anything with more to it than this still goes to the AI.
 */
final class Quick {
    private static final String ADV = "(?:(?:just|really|all|suddenly|would|could|randomly|instantly|completely|somehow|simply|to|all the time) )*";
    private static final String END = "(?: (?:right now|now|please|forever|for real|instantly|immediately|already|anymore|completely|in minecraft|in the game|in this game|in this world))*";
    private static final String NUMBER = "(?:\\d[\\d,]*|one|two|three|four|five|six|seven|eight|nine|ten|twenty|thirty|fifty)";
    private static final String COUNT = "(?:(?:just|like|about|literally|only|at least) )*(?:(?:" + NUMBER + " (?:hundred|thousand|million|billion)|" + NUMBER + " stacks? of|a (?:stack|couple|few|bunch|lot|ton|pile|dozen|hundred|thousand|million|billion|horde|herd|swarm|army)(?: of)?|(?:lots|tons|loads|hundreds|thousands|millions) of|" + NUMBER + "|an?|the|some|another|more|my own) )*";
    private static final String WHOLE = "(?:all (?:of )?(?:the )?|every(?: single)? |each |the |any )?";

    /** Who can have something. "My dog had a diamond" isn't for me. */
    private static final String PERSON = "(?:i|we|(?:my |our )?friends?|(?:all )?(?:of )?(?:my|our) friends|(?:everyone|everybody)(?: else)?|all of us|every player|" + Names.SOMEBODY.toLowerCase(Locale.ROOT) + ")";
    private static final Pattern HAVE = Pattern.compile("^(?:for|to (?:have|get)|" + PERSON + " (?:just )?(?:(?:could|would) )?(?:had|have|got|get|owned|own|(?:was|were) given)) " + COUNT + "(?<thing>[a-z' ]+?)" + END + "$");
    private static final Pattern WAS = Pattern.compile("^" + WHOLE + "(?<thing>[a-z' ]+?) " + ADV + "(?:was|were|turn(?:ed)? (?:in)?to|be(?:came|come)?|(?:was|were) (?:made (?:out )?of|replaced (?:with|by)|turned (?:in)?to)) " + ADV + "(?:made (?:out )?of )?(?:an? |the )?(?<into>[a-z' ]+?)" + END + "$");
    private static final Pattern GONE = Pattern.compile("^(?:" + WHOLE + "(?<thing>[a-z' ]+?) " + ADV + "(?:(?:did|do|does)(?:n'?t| not) exist|never existed|(?:was|were) (?:gone|removed|deleted|extinct)|went extinct|disappear(?:ed)?|vanish(?:ed)?)|there (?:was|were) no (?:more )?(?<none>[a-z' ]+?))" + END + "$");
    private static final Pattern MOB = Pattern.compile("^" + WHOLE + "(?<thing>[a-z' ]+?) " + ADV + "(?:explode[ds]?|exploding|blew up|blow up|(?:was|were|got|became) (?:(?:way|much|really|so|super|very|a lot|extremely|all) )*(?:giant|gigantic|huge|massive|enormous|big|bigger|tiny|small|smaller|fast|faster|slow|slower|evil|angry|hostile|aggressive|invisible))" + END + "$");
    private static final Pattern CAME = Pattern.compile("^" + COUNT + "(?<thing>[a-z' ]+?) " + ADV + "(?:spawn(?:ed)?|appear(?:ed)?|show(?:ed)? up|came)(?: (?:on|near|around|next to|behind|beside|in front of) (?:me|us))?(?: right here| here)?" + END + "$");
    private static final Pattern THERE = Pattern.compile("^.+? (?:was|were|got|could be|be|could go|went) (?:(?:teleported|back|right|just) )*(?:(?:to|at|in|with|next to|near) (?:the nearest |an? |the |my )?(?<thing>[a-z']+(?: [a-z']+){0,2}?)|(?<home>home))" + END + "$");

    /** What somebody could be or do. Whoever it's about comes before it. */
    private static final Map<String, Pattern> DO = Map.ofEntries(
            does("fly", "(?:could|can|was able to|were able to) (?:just )?fly"),
            does("hurt_me", "(?:would )?(?:explode|exploded|blew up|blow up)|(?:was|were) on fire|(?:was|were|got) (?:hit|struck) by lightning"),
            does("player_dies", "died|dropped dead"),
            does("never_die", "(?:was|were) (?:invincible|immortal|unkillable)|(?:couldn'?t|could never|would never|never) (?:die|died)"),
            does("fast", "(?:was|were|could be) (?:(?:way|much|super|really|so|very) )*(?:fast|faster)|could run (?:(?:super|really|so|way) )*(?:fast|faster)"),
            does("strong", "(?:was|were|could be) (?:(?:way|much|super|really|so|very) )*(?:strong|stronger)"),
            does("invisible", "(?:was|were|could be|could turn) invisible"),
            does("smaller", "(?:was|were) (?:(?:way|much|super|really|so|very) )*(?:tiny|small|smaller|little)"),
            does("bigger", "(?:was|were) (?:(?:way|much|super|really|so|very) )*(?:big|bigger|huge|giant|a giant|giants|massive|enormous|gigantic|taller)"),
            does("never_hungry", "never (?:got|get|was|were) hungry|(?:didn'?t|never) (?:need(?:ed)? to eat|get hungry|have to eat)"),
            does("breathe_water", "could breathe? under ?water|(?:couldn'?t|didn'?t) drown"));
    /** What the world could be like. */
    private static final Map<String, Pattern> IT = Map.ofEntries(
            does("always_day", "it (?:was|were) (?:always )?(?:day|day ?time|morning)"),
            does("always_night", "it (?:was|were) (?:always )?(?:night|night ?time|midnight)"),
            does("no_rain", "it (?:would stop|stopped|wasn'?t|would quit) raining|the rain (?:stopped|would stop)"),
            does("rain", "it (?:was raining|rained|would rain|started raining|would start raining)"),
            does("undo_all", "(?:i|we) (?:have |had )?never wished(?: (?:for )?anything)?(?: at all)?|(?:i|we) hadn'?t wished(?: at all| anything)?|none of my wishes (?:ever )?happened|everything (?:was|went|would go) (?:back to )?normal(?: again)?"),
            does("kill_boss", "the ender ?dragon (?:died|was dead)"));

    /** Items nobody means: "I wish I had a light" isn't the invisible light block. */
    private static final Pattern TECHNICAL = Pattern.compile("light|barrier|structure_void|structure_block|jigsaw|\\w*command_block\\w*|debug_stick|knowledge_book|test_\\w+|petrified_oak_slab|air|\\w*_spawn_egg|spawner|trial_spawner|vault|bedrock|end_portal_frame|reinforced_deepslate|budding_amethyst|farmland|dirt_path|frogspawn|player_head");

    private static final Pattern FOR = Pattern.compile("\\bwish(?:es|ed)?\\s+for\\b", Pattern.CASE_INSENSITIVE);

    private Quick() {}

    private static Map.Entry<String, Pattern> does(String kind, String said) {
        return Map.entry(kind, Pattern.compile("(?:" + said + ")" + END + "$"));
    }

    /** The wish as the AI would have sorted it, or null if that takes more than a look. */
    static Wish read(String text) {
        Wish plain = new Wish(text, "something_else", "", "", 0, "me", List.of());
        String t = plain.rest().toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[.!?,]+$", "").replaceAll("\\s+", " ").trim().replaceFirst("^that ", "").replaceFirst("^to (?!have |get )(?=[a-z])", "i could ");
        // "I wish for a diamond": the reader drops the "for".
        if (FOR.matcher(text).find()) t = "for " + t;
        if (Wish.CRUDE.matcher(t).find() || !t.matches("[a-z0-9_', ]+")) return null;
        for (var e : IT.entrySet()) if (e.getValue().matcher(t).matches()) return as(text, e.getKey(), "", "", "me");
        String who = Exact.owner(t);
        if (who != null) {
            // "My dog" isn't me, so only the one word may stand before what they do.
            String rest = t.replaceFirst("^(?:i|we|(?:my |our )?friends?|(?:all (?:of )?)?my friends|(?:everyone|everybody)(?: else)?|[a-z0-9_]{3,16}) ", "");
            // "I died" is the wisher wanting to be hurt, not another player gone.
            if (!rest.equals(t)) for (var e : DO.entrySet()) if (e.getValue().matcher(rest).matches() && (Things.mob(t.substring(0, t.length() - rest.length()).trim()) == null))
                return as(text, e.getKey().equals("player_dies") && who.matches("me|us") ? "hurt_me" : e.getKey(), "", "", who);
        }
        Matcher m = HAVE.matcher(t);
        if (m.matches()) {
            if (who == null) who = "me";
            String thing = m.group("thing"), item = Things.item(thing), mob = Things.mob(thing);
            if (isOther(thing) || item != null && mob != null || item != null && TECHNICAL.matcher(item).matches()) return null;
            if (item == null && mob == null && thing.startsWith("pet ")) {
                thing = thing.substring(4);
                mob = Things.mob(thing);
            }
            if (item != null) return as(text, "get_item", thing, item, who);
            if (mob != null) return as(text, "get_animal", thing, mob, who);
            return null;
        }
        if (who == null || who.equals("another_player")) {
            m = GONE.matcher(t);
            if (m.matches()) {
                String thing = m.group("thing") != null ? m.group("thing") : m.group("none"), mob = Things.mob(thing), block = Things.named(thing);
                if (mob != null) return as(text, "remove_mob", thing, mob, "me");
                if (block != null && Things.block(thing) != null) return as(text, "remove_block", thing, Things.one(block), "me");
                // Diamonds and sticks: things that are only ever items.
                // "Food" and "money" are whole kinds of things, never one item.
                String item = thing.matches("(?:the )?(?:food|money|cash|swords?|weapons?|armou?r|tools?|stuff|things|items?|loot|treasure)") ? null : Things.item(thing);
                return item != null && !TECHNICAL.matcher(item).matches() ? as(text, "remove_item", thing, item, "me") : null;
            }
            m = MOB.matcher(t);
            if (m.matches() && Things.mob(m.group("thing")) != null) return as(text, "change_mob", m.group("thing"), Things.mob(m.group("thing")), "me");
            m = CAME.matcher(t);
            if (m.matches() && Things.mob(m.group("thing")) != null) return as(text, "spawn_mob", m.group("thing"), Things.mob(m.group("thing")), "me");
            m = WAS.matcher(t);
            if (m.matches()) {
                String thing = m.group("thing"), into = m.group("into"), a = Things.mob(thing), b = Things.mob(into);
                if (a != null && b != null) return as(text, "change_mob", thing, b, "me");
                if (a != null || b != null) return null;
                boolean ground = thing.matches("everything|ground|floor|world|the (?:ground|floor|world)|air(?: blocks?)?");
                if ((ground || Things.named(thing) != null) && Things.block(into) != null) return as(text, "change_block", into, Things.block(into), "me");
            }
            if (who == null) return null;
        }
        m = THERE.matcher(t);
        if (!m.matches()) return null;
        String to = m.group("home") != null ? "home" : m.group("thing");
        // "My friend's house" is somewhere the reader can't find.
        if (to.contains("'")) return null;
        return to.matches("home|base|house") || to.matches("friends?") && !who.equals("another_player") || Things.place(to) != null || t.contains("teleported") && Things.mob(to) != null ? as(text, "teleport", to, "", who) : null;
    }

    /** A word for an item that means something else just as often: "luck", "the flu", "the end". */
    private static boolean isOther(String thing) {
        return thing.length() < 3 || Effects.isName(thing) || Ills.in(thing) != null || Things.place(thing) != null || Structures.in(thing) != null || Biomes.in(thing) != null;
    }

    private static Wish as(String text, String kind, String thing, String closest, String who) {
        Wish w = new Wish(text, kind, thing, closest, 0, who, List.of()).fixed();
        return w.kind().startsWith("undo") || !Granter.grant(w).isEmpty() ? w : null;
    }
}
