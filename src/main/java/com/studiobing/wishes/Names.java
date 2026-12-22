package com.studiobing.wishes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the players a wish names, however they were spelled or heard: "Ipad Gamer 6551" is iPadGamer6551, "Toxin" is
 * t_0xin and "Odd Sense" is OddSense_. The wish is then read with an ordinary name in that place, because a player
 * called DiamondDave would otherwise make every wish about them a wish for diamonds.
 */
final class Names {
    /** What the mod reads instead of a username. */
    static final String SOMEBODY = "Tyler";

    /**
     * @param text    the wish with real usernames in it
     * @param plain   the wish the way it's read
     * @param players who it's about, in the order they were said. More than one for "Toxin and Odd Sense were pigs".
     */
    record Said(String text, String plain, List<String> players) {}

    private record Word(String text, int from, int to) {}

    private record Hit(String player, int first, int last, int from, int to, boolean owns, double far) {}

    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_]+");
    /** Small words. On their own they're never a name that was only nearly said. */
    private static final Set<String> LITTLE = Set.of("i", "a", "an", "the", "my", "me", "we", "us", "our", "you", "your", "he", "she", "they", "them", "him", "her", "his", "its", "it", "all", "every", "everyone", "everybody", "everything", "someone", "somebody", "anyone", "nobody", "nothing", "some", "any", "no", "not",
            "this", "that", "these", "those", "there", "here", "to", "of", "in", "on", "at", "for", "with", "from", "by", "and", "or", "so", "but", "if", "as", "into", "friend", "friends", "player", "players", "people", "more", "most", "less", "never", "always", "just", "really", "each", "both", "one", "two", "three",
            "house", "home", "world", "game", "server", "thing", "things", "time", "day", "night", "hand", "hands", "head", "face", "arm", "arms", "leg", "legs", "foot", "feet", "body", "skin", "name", "life", "team", "mom", "dad", "sister", "brother", "school", "forever", "again", "now", "right", "left", "like", "next",
            "inventory", "base", "stuff", "items", "sword", "place", "spot", "ground", "floor", "sky", "sun", "moon", "weather", "gravity", "height", "size", "speed", "health", "hearts", "damage", "power", "death", "love", "money", "music", "fun", "real", "big", "small", "good", "bad", "best", "better", "different", "other", "others", "else");
    private static final String VERBS = "was|were|wasn|weren|is|isn|are|be|been|had|hadn|has|hasn|have|haven|got|get|gets|would|wouldn|could|couldn|can|cannot|did|didn|does|doesn|do|don|will|won|never|always|just|also|both|all|lost|turned|became|become|took|spawned|died|fell|went|came|ran|flew|felt|hit|kept|only|suddenly|forgot|caught|looked|loses|gets|dies|to|stopped|started|broke|wasnt|werent|didnt|couldnt|cant|hadnt|really|randomly|instantly|permanently|slowly|not|ate|drank|spoke|sounded|smelled|grew|shrank|vanished|disappeared|exploded|teleported|dropped|left|leave|leaves|quit|quits|disconnected|logged";
    private static final Pattern VERB = Pattern.compile(VERBS + "|[a-z]{3,}ed");
    private static final Set<String> ACTS = new java.util.HashSet<>(List.of(VERBS.split("\\|")));
    /** What comes right before somebody it's done to. */
    private static final Set<String> BEFORE = Set.of("give", "gave", "given", "make", "made", "turn", "turned", "kill", "killed", "hit", "struck", "strike", "love", "loved", "hate", "hated", "with", "to", "near", "by", "on", "onto", "at", "like", "than", "after", "from", "behind", "beside",
            "around", "above", "below", "under", "over", "friend", "player", "attack", "attacked", "follow", "followed", "chase", "chased", "teleport", "teleported", "hurt", "steal", "stole", "of", "and", "infect", "infected", "curse", "cursed", "launch", "launched", "freeze", "froze", "blind", "blinded", "undo", "cure", "cured",
            "let", "against", "inside", "towards", "toward", "poisoned", "burned", "crushed", "surrounded");
    /** Bits of usernames that say nothing about whose it is. */
    private static final Set<String> FILLER = Set.of("the", "mr", "mrs", "ms", "miss", "dr", "its", "im", "iam", "real", "official", "ttv", "yt", "tv", "gaming", "gamer", "games", "plays", "playz", "pro", "mc", "xx", "xd", "not", "just", "lol", "king", "queen", "lord", "sir", "boy", "girl", "man", "guy", "kid", "craft", "noob", "god", "and", "hd");

    /** What can come right after somebody without being part of their name. */
    private static final Set<String> THEN = Set.of("into", "with", "and", "for", "in", "on", "at", "from", "to", "a", "an", "the", "forever", "please", "again", "instead", "around", "off", "away", "out", "so", "right", "now", "every", "like", "or", "until", "when", "while", "because", "but", "today", "too", "less", "more", "no");
    private static Set<String> vocabulary;

    private Names() {}

    /** Whether the game itself uses this word: the "ender" in "ender pearl". */
    private static boolean isGame(String word) {
        if (vocabulary == null) {
            Set<String> all = new java.util.HashSet<>();
            for (var names : List.of(net.minecraft.registry.Registries.ITEM, net.minecraft.registry.Registries.BLOCK, net.minecraft.registry.Registries.ENTITY_TYPE)) for (String id : Things.ids(names)) all.addAll(List.of(id.split("_")));
            vocabulary = all;
        }
        return vocabulary.contains(word) || word.length() > 3 && word.endsWith("s") && vocabulary.contains(word.substring(0, word.length() - 1)) || Exact.isWord(word);
    }

    /** Reads {@code text}, a wish by {@code me}, with {@code others} being everybody else online. */
    static Said find(String text, String me, Collection<String> others) {
        Matcher wish = Wish.WISH.matcher(text);
        int start = wish.find() ? wish.end() : 0;
        List<Word> words = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        for (int at = start; m.find(at); at = m.end()) words.add(new Word(m.group(), m.start(), m.end()));

        List<Hit> hits = new ArrayList<>();
        for (String p : others) hits.addAll(hits(text, words, p));
        if (me != null) hits.addAll(hits(text, words, me));
        // The surest first, and the longest of those: "iPad Gamer 6551" and not only "iPad".
        hits.sort(Comparator.<Hit>comparingDouble(Hit::far).thenComparing(h -> h.first - h.last).thenComparingInt(Hit::first).thenComparingInt(h -> h.player.length()));
        List<Hit> kept = new ArrayList<>();
        for (Hit h : hits) if (kept.stream().noneMatch(k -> h.first <= k.last && k.first <= h.last)) kept.add(h);
        kept.sort(Comparator.comparingInt(Hit::first));
        if (kept.isEmpty()) return new Said(text, text, List.of());

        StringBuilder real = new StringBuilder(), plain = new StringBuilder();
        List<String> players = new ArrayList<>();
        int at = 0;
        for (Hit h : kept) {
            String between = text.substring(at, h.from), s = h.owns ? "'s" : "";
            real.append(between).append(h.player).append(s);
            boolean own = h.player.equals(me);
            String rest = text.substring(h.to);
            // "I wish OddSense was a cow", said by OddSense.
            if (own) plain.append(between).append(h.first > 0 ? h.owns || rest.startsWith("'s") ? "my" : "me" : h.owns || rest.startsWith("'s") ? "my" : "I");
            else plain.append(between).append(SOMEBODY).append(s);
            if (!own && !players.contains(h.player)) players.add(h.player);
            at = own && rest.startsWith("'s") ? h.to + 2 : h.to;
            if (own && rest.startsWith("'s")) real.append("'s");
        }
        real.append(text.substring(at));
        plain.append(text.substring(at));
        String read = plain.toString();
        // "Me and Toxin were pigs" and "Toxin, Sam and Odd Sense were pigs" are about all of them.
        Matcher group = GROUP.matcher(read);
        boolean many = group.find();
        if (many) {
            if (Pattern.compile("(?i)\\b(me|i|myself)\\b").matcher(group.group(2)).find() && me != null) players.add(me);
            read = read.substring(0, group.start(2)) + SOMEBODY + read.substring(group.end(2)).replaceFirst("^(\\s+(?:both |all )?)were\\b", "$1was");
        }
        return new Said(real.toString(), read, many ? List.copyOf(players) : players.isEmpty() ? List.of() : List.of(players.getFirst()));
    }

    private static final Pattern GROUP = Pattern.compile("(?i)^(.*?\\bwish(?:ed|es)?\\s+(?:that\\s+|for\\s+)?)((?:(?:me|i|myself|" + SOMEBODY + ")\\s*(?:,\\s*and\\s+|,\\s*|\\s+and\\s+|\\s*&\\s*))+(?:me|i|myself|" + SOMEBODY + "))(?=['\\s])");

    /** Whether the wish is about one player by name, whoever that may be. */
    static boolean isAboutSomebody(String text) {
        String rest = new Wish(text, "", "", "", 0, "me", List.of()).rest().toLowerCase(Locale.ROOT);
        return "another_player".equals(Exact.owner(rest));
    }

    private static List<Hit> hits(String text, List<Word> words, String player) {
        List<Hit> hits = new ArrayList<>();
        Keys keys = Keys.of(player);
        for (int i = 0; i < words.size(); i++) {
            StringBuilder squashed = new StringBuilder(), spaced = new StringBuilder();
            for (int j = i; j < Math.min(words.size(), i + 8); j++) {
                if (j > i && !text.substring(words.get(j - 1).to, words.get(j).from).matches("[ ,.\\-_]{1,2}")) break;
                squashed.append(words.get(j).text.toLowerCase(Locale.ROOT).replace("_", ""));
                spaced.append(j > i ? " " : "").append(words.get(j).text.toLowerCase(Locale.ROOT));
                Hit h = hit(text, words, i, j, squashed.toString(), spaced.toString(), keys);
                if (h != null) hits.add(h);
            }
        }
        return hits;
    }

    private static Hit hit(String text, List<Word> words, int i, int j, String squashed, String spaced, Keys keys) {
        if (squashed.length() < 2 || !squashed.matches(".*[a-z].*") && !squashed.equals(keys.full)) return null;
        int to = words.get(j).to;
        squashed = squashed.replaceFirst("^mister", "mr").replaceFirst("^doctor", "dr");
        String after = text.substring(to), next = j + 1 < words.size() ? words.get(j + 1).text.toLowerCase(Locale.ROOT) : "", before = i > 0 ? words.get(i - 1).text.toLowerCase(Locale.ROOT) : "";
        boolean owns = after.startsWith("'s") || after.startsWith("' "), first = i == 0 || i == 1 && Set.of("that", "player", "for").contains(before) || i == 2 && before.equals("friend");
        boolean acts = owns || VERB.matcher(next).matches() || (next.equals("and") || after.startsWith(",") || next.equals("i"));
        boolean list = i > 0 && text.substring(words.get(i - 1).to, words.get(i).from).startsWith(",");
        boolean subject = first && acts, object = BEFORE.contains(before);
        boolean digits = squashed.matches(".*\\d.*");
        boolean exact = keys.isFull(squashed);
        // "Toxins arms": the apostrophe is easily lost.
        boolean lost = !exact && squashed.endsWith("s") && !next.isEmpty() && !owns && !VERB.matcher(next).matches() && !THEN.contains(next) && keys.isFull(squashed.substring(0, squashed.length() - 1));
        // "The toxin" and "a wolf" are things. With an "a" in front it's nobody.
        boolean thing = before.matches("an?|the|my|our|some|every|all|any|another|this|that|no|\\d+") && !(before.equals("that") && i == 1);
        double far = 9;
        if (exact || lost) {
            // A player can be called Dream or Gold. Then it's only them where a player would be, and only with their capitals if it's a thing.
            boolean odd = i < j || !squashed.matches("[a-z]+") || !words.get(j).text.equals(words.get(j).text.toLowerCase(Locale.ROOT)) && text.contains(keys.name);
            boolean common = i == j && (LITTLE.contains(squashed) || Exact.isWord(squashed));
            if (thing && !digits && !text.substring(words.get(i).from, to).equals(keys.name)) return null;
            if (common && !text.substring(words.get(i).from, to).equals(keys.name)) return null;
            if (i < j && !subject && !object && !list && !digits && LITTLE.contains(words.get(i).text.toLowerCase(Locale.ROOT))) return null;
            if (!odd && !subject && !object && !list && !lost && !first && !owns) return null;
            far = lost ? 0.02 : 0;
        } else if ((subject || object || list) && !thing) {
            List<String> said = words.subList(i, j + 1).stream().map(w -> w.text.toLowerCase(Locale.ROOT)).toList();
            String lead = said.getFirst();
            if (lead.matches("\\d+") || text.substring(words.get(i).from, to).contains(",") || said.stream().anyMatch(ACTS::contains) || said.getLast().equals("i") || i < j && Things.isNamed(spaced)) return null;
            boolean little = said.stream().anyMatch(LITTLE::contains);
            // "A creeper farm" is no CreeperKing, but "a sidifying" could well be Accidifying.
            if (LITTLE.contains(lead) && (i == j || !lead.matches("a|i|the") || isGame(said.get(1)) || LITTLE.contains(said.get(1)))) return null;
            boolean ends = next.isEmpty() || owns || VERB.matcher(next).matches() || THEN.contains(next), part = keys.isPart(squashed) && !little;
            // "Lily was" can be lilyxo, "lily pads were" can't.
            if (said.stream().allMatch(w -> LITTLE.contains(w) || w.matches("\\d+") || isGame(w)) && !(part && ends && i == j && !before.equals("of") && !Exact.isWord(squashed))) return null;
            if (part) far = ends ? 0.1 : 0.3;
            else if (list) return null;
            else {
                double sound = keys.sound(spaced), typed = keys.typed(squashed);
                double most = squashed.length() < 5 ? 0.02 : lead.equals("i") ? 0.08 : little ? 0.13 : subject ? 0.24 : 0.18;
                double least = Math.min(sound, typed);
                if (least <= most) far = 0.15 + least;
            }
        }
        if (far >= 9) return null;
        // "iPad Gamer 6651 was": the number was heard a bit wrong, but it belongs to the name.
        int last = j;
        if (!owns && !lost && keys.numbered && !squashed.matches(".*\\d")) {
            int k = j;
            while (k + 1 < words.size() && words.get(k + 1).text.matches("\\d+") && text.substring(words.get(k).to, words.get(k + 1).from).matches("[ ,.\\-]{1,2}")) k++;
            String then = text.substring(words.get(k).to), follows = k + 1 < words.size() ? words.get(k + 1).text.toLowerCase(Locale.ROOT) : "";
            if (k > j && (then.isBlank() || then.startsWith("'s") || VERB.matcher(follows).matches() || THEN.contains(follows))) last = k;
        }
        return new Hit(keys.name, i, last, words.get(i).from, words.get(last).to, lost, far);
    }

    /** Everything somebody could be called. */
    private record Keys(String name, String full, Set<String> fulls, Set<String> parts, List<String> codes, boolean numbered) {
        private static final java.util.Map<String, Keys> KNOWN = new java.util.concurrent.ConcurrentHashMap<>();

        static Keys of(String name) {
            return KNOWN.computeIfAbsent(name, Keys::make);
        }

        private static Keys make(String name) {
            String full = name.toLowerCase(Locale.ROOT).replace("_", "");
            boolean numbered = full.matches(".*[a-z].*\\d");
            Set<String> fulls = new java.util.LinkedHashSet<>(), parts = new java.util.LinkedHashSet<>();
            fulls.add(full);
            // "t_0xin" is said "toxin", but the 6551 at the end is a number.
            String bare = full.replaceAll("^\\d{2,}|\\d+$", "");
            for (String b : List.of(full, bare)) {
                fulls.add(letters(b, 'i'));
                fulls.add(letters(b, 'l'));
            }
            if (bare.length() >= 3) fulls.add(bare);
            String[] split = name.replaceAll("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])", " ").replace('_', ' ').replaceAll("(?<=[A-Za-z]{2})(?=\\d{2,})|(?<=\\d{2})(?=[A-Za-z]{2})", " ").trim().toLowerCase(Locale.ROOT).split("\\s+");
            // "xX_Tyler_Xx", "TheRealTyler" and "Mr_Copey" are Tyler and Copey.
            int a = 0, b = split.length;
            while (a < b - 1 && (FILLER.contains(split[a]) || split[a].matches("x+|\\d+"))) a++;
            while (b > a + 1 && (FILLER.contains(split[b - 1]) || split[b - 1].matches("x+|\\d+"))) b--;
            String core = letters(String.join("", java.util.Arrays.copyOfRange(split, a, b)), 'i');
            if (core.length() >= 3) parts.add(core);
            String unframed = bare.replaceAll("^x{1,2}(?=[a-z]{3,}x{1,2}$)|(?<=[a-z]{3})x{2}$", "");
            if (!unframed.equals(bare)) parts.add(unframed.replaceAll("x{1,2}$", ""));
            for (int i = 0; i < split.length; i++) {
                StringBuilder run = new StringBuilder();
                for (int j = i; j < split.length; j++) {
                    run.append(split[j]);
                    String part = letters(run.toString(), 'i');
                    if (part.length() >= 4 && !FILLER.contains(part) || part.length() == 3 && i == j && split.length <= 3 && !FILLER.contains(part)) parts.add(part);
                }
            }
            fulls.removeIf(f -> f.length() < 2 || FILLER.contains(f) && !f.equals(full));
            List<String> codes = new ArrayList<>();
            for (String f : List.of(letters(bare, 'i'), letters(bare, 'l'), core, letters(String.join(" ", java.util.Arrays.stream(split).filter(s -> !s.matches("\\d+")).toList()), 'i'))) {
                String c = Sounds.code(f);
                if (c.length() >= 3 && !codes.contains(c)) codes.add(c);
            }
            return new Keys(name, full, fulls, parts, codes, numbered);
        }

        /** Numbers that stand for letters. */
        private static String letters(String s, char one) {
            return s.replace('0', 'o').replace('1', one).replace('3', 'e').replace('4', 'a').replace('5', 's').replace('7', 't').replace('8', 'b');
        }

        boolean isFull(String said) {
            return fulls.contains(said) || said.matches(".*[a-z]\\d+[a-z].*") && fulls.contains(letters(said, 'i'));
        }

        boolean isPart(String said) {
            if (parts.contains(said)) return true;
            // "suitedduck" has nothing to split it at.
            return said.length() >= 4 && (full.startsWith(said) || full.endsWith(said)) && !FILLER.contains(said);
        }

        /** How far off it sounds, 0 for the same. */
        double sound(String said) {
            String c = Sounds.code(said.replaceAll("\\b\\d+\\b", " ").trim());
            double best = 9;
            if (c.length() < 3) return best;
            for (String mine : codes) best = Math.min(best, Sounds.far(c, mine));
            return best;
        }

        /** How far off it's spelled, 0 for the same. */
        double typed(String said) {
            double best = 9;
            for (String f : fulls) {
                if (Math.abs(f.length() - said.length()) > 3 || f.length() < 4) continue;
                int[] row = new int[f.length() + 1], old = null, was;
                for (int k = 0; k < row.length; k++) row[k] = k;
                for (int a = 1; a <= said.length(); a++) {
                    was = old;
                    old = row;
                    row = new int[f.length() + 1];
                    row[0] = a;
                    for (int b = 1; b <= f.length(); b++) {
                        row[b] = Math.min(old[b - 1] + (said.charAt(a - 1) == f.charAt(b - 1) ? 0 : 1), Math.min(old[b], row[b - 1]) + 1);
                        if (was != null && b > 1 && said.charAt(a - 1) == f.charAt(b - 2) && said.charAt(a - 2) == f.charAt(b - 1)) row[b] = Math.min(row[b], was[b - 2] + 1);
                    }
                }
                best = Math.min(best, (double) row[f.length()] / Math.max(said.length(), f.length()));
            }
            return best;
        }
    }
}
