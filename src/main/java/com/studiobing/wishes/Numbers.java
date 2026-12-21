package com.studiobing.wishes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Numbers the way people say them: "3 million", "two hundred and fifty", "5k", "10,000", "a stack", "twice as big".
 * The small AI loses zeros, so every amount is read from the words themselves.
 */
final class Numbers {
    private static final List<String> ONES = List.of("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen");
    private static final List<String> TENS = List.of("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety");
    private static final Map<String, Long> BIG = Map.of("hundred", 100L, "thousand", 1000L, "grand", 1000L, "million", 1000000L, "mil", 1000000L, "billion", 1000000000L, "trillion", 1000000000000L, "dozen", 12L);
    /** One number, as digits or a small word. */
    static final String N = "(\\d+(?:\\.\\d+)?|half an?|an?|one|two|three|four|five|six|seven|eight|nine|ten)";

    private Numbers() {}

    /** Turns every bigger number in the text into digits. Small words stay, since "one" and "two" are often just words. */
    static String tidy(String text) {
        String t = text.replaceAll("(?<=\\d),(?=\\d{3}(?!\\d))", "").replaceAll("(?i)\\b(\\d+(?:\\.\\d+)?)k\\b", "$1 thousand").replaceAll("(?i)\\b(\\d+)(?=(?!st\\b|nd\\b|rd\\b|th\\b)[a-z]{4,})", "$1 ")
                .replaceAll("(?i)\\bhundreds of\\b", "300").replaceAll("(?i)\\bthousands of\\b", "3000").replaceAll("(?i)\\bmillions of\\b", "3000000").replaceAll("(?i)\\bbillions of\\b", "3000000000")
                .replaceAll("(?i)\\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)-(?=[a-z])", "$1 ")
                // How speech recognition hears "50 times bigger".
                .replaceAll("(?i)(?<=\\d )tennis(?= (?:bigger|smaller|faster|slower|stronger|higher|taller|larger|more|as)\\b)", "times");
        String[] w = t.split("(?<=\\s)|(?=\\s)");
        List<Integer> at = new ArrayList<>();
        for (int i = 0; i < w.length; i++) if (!w[i].isBlank()) at.add(i);
        StringBuilder out = new StringBuilder();
        int written = 0;
        for (int i = 0; i < at.size(); i++) {
            double total = 0, cur = 0;
            boolean big = false, last = false;
            int j = i;
            for (; j < at.size(); j++) {
                String s = w[at.get(j)].toLowerCase(Locale.ROOT).replaceAll("[.!?,;:]+$", "");
                String next = j + 1 < at.size() ? w[at.get(j + 1)].toLowerCase(Locale.ROOT).replaceAll("[.!?,;:]+$", "") : "";
                if (j == i && s.matches("an?") && BIG.containsKey(next)) {
                    cur = 1;
                } else if (s.equals("and") && last && (ONES.contains(next) || TENS.contains(next) || next.matches("\\d+"))) {
                    continue;
                } else if (s.matches("\\d+(\\.\\d+)?") && cur == 0) {
                    cur = Double.parseDouble(s);
                    last = false;
                } else if (ONES.contains(s) && (cur % 100 == 0 || cur % 10 == 0 && cur % 100 >= 20 && ONES.indexOf(s) < 10)) {
                    cur += ONES.indexOf(s);
                    last = false;
                } else if (!s.isEmpty() && TENS.contains(s) && cur % 100 == 0) {
                    cur += TENS.indexOf(s) * 10;
                    last = false;
                } else if (s.equals("hundred")) {
                    cur = Math.max(1, cur) * 100;
                    big = last = true;
                } else if (BIG.containsKey(s)) {
                    total += Math.max(1, cur) * BIG.get(s);
                    cur = 0;
                    big = last = true;
                } else {
                    break;
                }
                // The end of a sentence is also the end of a number.
                if (w[at.get(j)].matches(".*[.!?,;:]+")) {
                    j++;
                    break;
                }
            }
            double n = total + cur;
            boolean digits = j == i + 1 && w[at.get(i)].matches("\\d.*");
            if (j == i || digits || !big && n < 11) continue;
            for (int k = written; k < at.get(i); k++) out.append(w[k]);
            String end = w[at.get(j - 1)];
            out.append((long) n).append(end.replaceAll("^.*?([.!?,;:]*)$", "$1"));
            written = at.get(j - 1) + 1;
            // "A hundred of them", "a dozen of the eggs".
            if (big && j < at.size() && w[at.get(j)].equalsIgnoreCase("of")) written = at.get(j) + 1;
            i = j - 1;
        }
        for (int k = written; k < w.length; k++) out.append(w[k]);
        return out.toString();
    }

    /** What one number word stands for, 0 if it's none. */
    static double value(String s) {
        if (s == null) return 0;
        String w = s.toLowerCase(Locale.ROOT);
        if (w.matches("\\d+(\\.\\d+)?")) return Double.parseDouble(w);
        if (w.startsWith("half")) return 0.5;
        return w.matches("an?") ? 1 : Math.max(0, ONES.indexOf(w));
    }

    private static double find(String text, String regex) {
        Matcher m = Pattern.compile("(?i)(?<![a-z0-9.])" + regex).matcher(text);
        return m.find() ? value(m.group(1)) : 0;
    }

    /** "50 times", "3x", "twice", "half as": how many times over, or 0 when nobody said. */
    static double times(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        double n = find(t, N + "\\s*(?:times|x|fold)\\b");
        if (n > 0) return n;
        double percent = find(t, "(\\d+)\\s*(?:%|percent)");
        if (percent > 0) return t.matches(".*(more|bigger|faster|stronger|higher|taller|larger).*") ? 1 + percent / 100 : percent / 100;
        return t.matches(".*\\b(twice|double|doubled)\\b.*") ? 2 : t.matches(".*\\b(triple|tripled)\\b.*") ? 3 : t.matches(".*\\bhalf (as|the|my)\\b.*") ? 0.5 : 0;
    }

    /** "Two blocks tall" and "50 feet tall", in blocks, or 0. */
    static double tall(String text) {
        Matcher m = Pattern.compile("(?i)(?<![a-z0-9.])" + N + "[ -]*(blocks?|box(?:es)?|blocs?|feet|foot|ft|meters?|metres?|m|inch(?:es)?|miles?)[ -]*(?:tall|high|big|large|long|in height)\\b").matcher(text);
        if (!m.find()) return 0;
        String unit = m.group(2).toLowerCase(Locale.ROOT);
        return value(m.group(1)) * (unit.startsWith("f") ? 0.3048 : unit.startsWith("in") ? 0.0254 : unit.startsWith("mi") ? 1609 : 1);
    }

    /** How much bigger or smaller somebody {@code height} blocks tall should get, or 0 if there's no number for it. */
    static double size(String text, double height) {
        double tall = tall(text);
        if (tall > 0) return tall / height;
        double n = times(text);
        if (n > 0 && n != 1 && text.toLowerCase(Locale.ROOT).matches(".*\\b(smaller|shorter|tinier)\\b.*")) return n < 1 ? n : 1 / n;
        return text.toLowerCase(Locale.ROOT).matches(".*\\b(big|bigger|size|sized|tall|taller|large|larger|huge|height)\\b.*") ? n : 0;
    }

    /** "300 hearts" and "1000 hp", in hearts, or 0. */
    static double hearts(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        if (t.matches(".*\\b(infinite|unlimited|endless|max|maximum)\\s+(hearts?|health|hp)\\b.*")) return 512;
        double n = find(t, N + "\\s+(?:(?:extra|more|additional|whole|full|golden|red)\\s+)*hearts?\\b");
        if (n == 0) n = find(t, N + "\\s*(?:(?:extra|more|additional)\\s+)?(?:hp|health(?: points?)?|hit ?points?)\\b") / 2;
        return n > 0 && t.matches(".*\\b(extra|more|additional)\\b.*") ? n + 10 : n;
    }

    /** How hard somebody has to push off to jump this many blocks, compared to a normal jump. */
    static double jump(double blocks) {
        double low = 0.42, high = 32;
        for (int i = 0; i < 40; i++) {
            double v = (low + high) / 2, y = 0, now = v;
            while (now > 0) {
                y += now;
                now = (now - 0.08) * 0.98;
            }
            if (y < blocks) low = v;
            else high = v;
        }
        return low / 0.42;
    }

    private static final Pattern STACKS = Pattern.compile("(?i)(?<![a-z0-9.])" + N + "?\\s*(?:(?:full|whole|entire|big|single)\\s+)*stacks?\\b(?:\\s+and a half)?");
    private static final Pattern COUNT = Pattern.compile("(?<![a-z0-9.])(\\d{1,15})(?![0-9.]|\\s*(?:levels?|percent|%|hearts?|blocks? (?:above|over|up|high|tall|away|wide)|meters?|times|th|st|nd|rd|x)\\b)");

    /** How many of something somebody wants, 0 if nobody said, or -1 for no end. {@code stack} is how many fit in one slot. */
    static long amount(String text, long guess, int stack) {
        String t = text.toLowerCase(Locale.ROOT);
        if (Wish.saysIn(t, "infinite", "unlimited", "endless")) return -1;
        // "A stack of totems" still means a lot of totems.
        int full = stack == 1 ? 64 : stack;
        Matcher m = STACKS.matcher(t);
        if (m.find()) {
            double n = m.group(1) == null ? t.contains("stacks") ? 3 : 1 : value(m.group(1));
            if (m.group().endsWith("half")) n += 0.5;
            return Math.max(1, Math.round(n * full));
        }
        if (Pattern.compile("\\b(?:(?:full|whole|entire) inventor(?:y|ies)|inventory (?:was |is |that was )?(?:full|filled))\\b").matcher(t).find()) return 36L * stack;
        m = COUNT.matcher(t);
        if (m.find()) return Math.max(1, Long.parseLong(m.group(1)));
        m = Pattern.compile("\\b(two|three|four|five|six|seven|eight|nine|ten)\\b(?!\\s+(?:levels?|hearts?|times))").matcher(t);
        if (m.find()) return (long) value(m.group(1));
        if (Pattern.compile("\\ba couple\\b").matcher(t).find()) return 2;
        if (Pattern.compile("\\b(a few|several)\\b").matcher(t).find()) return 5;
        if (Pattern.compile("\\b(a lot|lots|loads|tons|plenty|a bunch|so many|so much|a ton)\\b").matcher(t).find()) return full;
        // The AI only counts for something when it isn't seeing things.
        return guess > 0 && guess <= 64 && !t.matches(".*\\d.*") ? guess : 0;
    }

    /** The same for a wish. Levels of enchantments and potions don't count, and the AI likes to mistake one for an amount. */
    static long wanted(Wish w, int stack) {
        String t = Gear.counted(w.text());
        boolean levels = !t.equals(w.text().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim());
        return amount(t, levels ? 0 : w.amount(), stack);
    }

    static String commas(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }
}
