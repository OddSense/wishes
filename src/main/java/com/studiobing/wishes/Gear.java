package com.studiobing.wishes;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Unit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything a wish says about an item besides which item it is: "sharpness 255", "fully enchanted", "unbreakable",
 * "named Bob". The AI mixes these up with the item itself (a sharpness 255 sword once became 255 netherite ingots), so
 * they are read here and taken out before anything looks for the item.
 */
public final class Gear {
    /** An enchantment as it was said. Level 0 when no level was. */
    public record Said(String id, int level) {}

    private static final Map<String, String> SHORT = Map.ofEntries(Map.entry("sharp", "sharpness"), Map.entry("prot", "protection"), Map.entry("fire prot", "fire_protection"), Map.entry("blast prot", "blast_protection"),
            Map.entry("projectile prot", "projectile_protection"), Map.entry("feather fall", "feather_falling"), Map.entry("eff", "efficiency"), Map.entry("silk", "silk_touch"), Map.entry("sweeping", "sweeping_edge"),
            Map.entry("curse of binding", "binding_curse"), Map.entry("curse of vanishing", "vanishing_curse"), Map.entry("bane", "bane_of_arthropods"), Map.entry("fire aspects", "fire_aspect"));
    /** What was said, longest first, and which enchantment that is. */
    private static final Map<String, String> NAMES = names();
    private static final Map<String, Integer> NUMBERS = Map.ofEntries(Map.entry("one", 1), Map.entry("two", 2), Map.entry("three", 3), Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6), Map.entry("seven", 7),
            Map.entry("eight", 8), Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("ii", 2), Map.entry("iii", 3), Map.entry("iv", 4), Map.entry("v", 5), Map.entry("x", 10), Map.entry("max", 0));
    private static final String LEVEL = "(?:\\s+(?:level\\s+|lvl\\s+)?(\\d{1,9}|" + String.join("|", NUMBERS.keySet()) + ")\\b)?";
    private static final Pattern ENCHANT = Pattern.compile("\\b(" + String.join("|", NAMES.keySet().stream().map(n -> n.replace(" ", "[ _-]?")).toList()) + ")" + LEVEL + "(?![a-z])");
    /** "Fully enchanted", "a god sword", "every enchantment at level 255". */
    private static final Pattern ALL = Pattern.compile("\\b(?:fully |max(?:ed)?(?: out)? |super |insanely )?enchanted\\b(?! (?:golden )?(?:apple|gapple|book)| book)|\\bmaxed(?: out)?\\b|\\b(?:god|op|overpowered)\\b(?! apple)"
            + "|\\b(?:all|every|the best|max|best)(?: the| of the)? enchant\\w*(?: (?:at |on it at |on )?(?:level |lvl )?(\\d{1,9}))?");
    private static final Pattern NEVER_BREAKS = Pattern.compile("\\bunbreakable\\b|\\bthat (?:never|can'?t|cannot|doesn'?t|won'?t) breaks?\\b|\\bindestructible\\b");
    private static final Pattern NAMED = Pattern.compile("\\b(?:named|called)\\s+[\"']?(.+?)[\"']?(?=\\s+(?:with|that|and)\\b|[.!?]*\\s*$)", Pattern.CASE_INSENSITIVE);
    /** Left at the end when making something "fully enchanted", since they rule out something better. */
    private static final List<String> LAST = List.of("silk_touch", "infinity", "riptide", "frost_walker", "smite", "bane_of_arthropods", "fire_protection", "blast_protection", "projectile_protection", "density", "piercing");

    private static final Map<String, String> EFFECTS = Map.ofEntries(Map.entry("speed", "swiftness"), Map.entry("jump boost", "leaping"), Map.entry("instant health", "healing"), Map.entry("health", "healing"),
            Map.entry("instant damage", "harming"), Map.entry("damage", "harming"), Map.entry("harm", "harming"), Map.entry("regen", "regeneration"), Map.entry("fire res", "fire_resistance"), Map.entry("invis", "invisibility"), Map.entry("swift", "swiftness"));
    private static final Pattern POTION = Pattern.compile("\\b(potions?|arrows?|splash|lingering)\\b");

    private Gear() {}

    private static Map<String, String> names() {
        Map<String, String> all = new java.util.HashMap<>(SHORT);
        for (var f : Enchantments.class.getFields()) {
            try {
                if (f.get(null) instanceof RegistryKey<?> k) all.put(k.getValue().getPath().replace('_', ' '), k.getValue().getPath());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        Map<String, String> out = new LinkedHashMap<>();
        all.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed().thenComparing(s -> s)).forEach(n -> out.put(n, all.get(n)));
        return out;
    }

    private static int number(String s) {
        if (s == null) return 0;
        return s.matches("\\d+") ? (int) Math.max(1, Math.min(255, Long.parseLong(s))) : NUMBERS.getOrDefault(s, 0);
    }

    public static List<Said> enchantments(String text) {
        List<Said> out = new ArrayList<>();
        Matcher m = ENCHANT.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String said = m.group(1).replaceAll("[ _-]", "");
            for (var n : NAMES.entrySet()) if (n.getKey().replace(" ", "").equals(said)) {
                if (out.stream().noneMatch(s -> s.id.equals(n.getValue()))) out.add(new Said(n.getValue(), number(m.group(2))));
                break;
            }
        }
        return out;
    }

    /** Whether the wish says how an item should be, not only which one. */
    public static boolean isSpecial(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return ENCHANT.matcher(t).find() || ALL.matcher(t).find() || NEVER_BREAKS.matcher(t).find();
    }

    /** The text without any of this, so what's left names the item and how many. */
    public static String bare(String text) {
        String t = NAMED.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ");
        t = ALL.matcher(ENCHANT.matcher(t).replaceAll(" ")).replaceAll(" ");
        return NEVER_BREAKS.matcher(t).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }

    /** The same without the level of a potion: "a strength 255 potion" is one, and "3 strength 2 potions" are three. */
    public static String counted(String text) {
        String t = bare(text);
        if (!POTION.matcher(t).find()) return t;
        List<String> names = new ArrayList<>(EFFECTS.keySet());
        for (Identifier id : Registries.POTION.getIds()) names.add(id.getPath().replace('_', ' '));
        for (String n : names) t = t.replaceAll("\\b" + n.replace(" ", "[ _-]?") + "\\s+(?:level\\s+|lvl\\s+)?(?:\\d{1,9}|ii|iii|iv|v|one|two|three|four|five|six|seven|eight|nine|ten)\\b", n);
        return t.replaceAll("\\b(?:level|lvl)\\s+\\d{1,9}\\b", " ").replaceAll("\\b(potions?|arrows?)\\s+\\d{1,9}\\b", "$1").replaceAll("\\s+", " ").trim();
    }

    /** A potion or arrow with the effect that was said, or null. */
    public static ItemStack potion(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        if (!POTION.matcher(t).find()) return null;
        List<String> names = new ArrayList<>(EFFECTS.keySet());
        for (Identifier id : Registries.POTION.getIds()) if (!id.getPath().matches("(long|strong)_.*|water|awkward|mundane|thick")) names.add(id.getPath().replace('_', ' '));
        names.sort(Comparator.comparingInt(String::length).reversed());
        for (String n : names) {
            Matcher m = Pattern.compile("\\b" + n.replace(" ", "[ _-]?") + LEVEL + "(?![a-z])").matcher(t);
            if (!m.find()) continue;
            String id = EFFECTS.getOrDefault(n, n.replace(' ', '_'));
            int level = number(m.group(1));
            if (level == 0) {
                Matcher after = Pattern.compile("\\b(?:potions?|arrows?)\\s+(?:level\\s+)?(\\d{1,9}|ii|iii|iv|v)\\b|\\blevel\\s+(\\d{1,9})").matcher(t);
                if (after.find()) level = number(after.group(1) != null ? after.group(1) : after.group(2));
            }
            RegistryEntry<net.minecraft.potion.Potion> plain = entry(id), strong = entry("strong_" + id);
            if (plain == null) return null;
            Item item = t.contains("arrow") ? Items.TIPPED_ARROW : t.contains("splash") ? Items.SPLASH_POTION : t.contains("lingering") ? Items.LINGERING_POTION : Items.POTION;
            if (level == 2 && strong != null) return PotionContentsComponent.createStack(item, strong);
            ItemStack out = PotionContentsComponent.createStack(item, plain);
            if (level > 1) {
                List<StatusEffectInstance> effects = new ArrayList<>();
                for (StatusEffectInstance e : plain.value().getEffects()) effects.add(new StatusEffectInstance(e.getEffectType(), e.getDuration(), level - 1));
                out.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Optional.of(plain), Optional.empty(), effects, Optional.empty()));
            }
            return out;
        }
        // "A potion with every effect" has every effect.
        List<StatusEffectInstance> every = new ArrayList<>();
        for (Effects.Said s : Exact.every(t)) every.add(new StatusEffectInstance(Effects.entry(s.id()), 3600, s.level() - 1));
        if (every.isEmpty()) return null;
        ItemStack out = new ItemStack(t.contains("arrow") ? Items.TIPPED_ARROW : t.contains("splash") ? Items.SPLASH_POTION : t.contains("lingering") ? Items.LINGERING_POTION : Items.POTION);
        out.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Optional.empty(), Optional.empty(), every, Optional.empty()));
        return out;
    }

    private static RegistryEntry<net.minecraft.potion.Potion> entry(String id) {
        return Registries.POTION.getEntry(Identifier.ofVanilla(id)).orElse(null);
    }

    /** Puts on everything the wish asked for. {@code alone} is false for a whole set, where boots don't get sharpness. */
    public static ItemStack dress(ItemStack stack, String text, boolean alone, RegistryWrapper.WrapperLookup game) {
        String t = text.toLowerCase(Locale.ROOT);
        List<Said> said = enchantments(t);
        if (!said.isEmpty() && stack.isOf(Items.BOOK)) stack = new ItemStack(Items.ENCHANTED_BOOK, stack.getCount());
        var all = game.getOrThrow(RegistryKeys.ENCHANTMENT);
        for (Said s : said) {
            var e = all.getOptional(RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.ofVanilla(s.id))).orElse(null);
            if (e != null && (alone || e.value().isAcceptableItem(stack))) stack.addEnchantment(e, s.level > 0 ? s.level : e.value().getMaxLevel());
        }
        Matcher m = ALL.matcher(t);
        if (m.find() && !stack.isOf(Items.ENCHANTED_BOOK)) {
            int level = number(m.group(1));
            List<RegistryEntry<Enchantment>> on = new ArrayList<>(EnchantmentHelper.getEnchantments(stack).getEnchantments());
            List<String> ids = new ArrayList<>(new java.util.LinkedHashSet<>(NAMES.values()));
            ids.sort(Comparator.comparingInt((String i) -> LAST.contains(i) ? 1 : 0).thenComparing(i -> i));
            for (String id : ids) {
                var e = all.getOptional(RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.ofVanilla(id))).orElse(null);
                if (e == null || id.endsWith("_curse") || !e.value().isAcceptableItem(stack) || !EnchantmentHelper.isCompatible(on, e)) continue;
                stack.addEnchantment(e, level > 0 ? level : e.value().getMaxLevel());
                on.add(e);
            }
        }
        if (NEVER_BREAKS.matcher(t).find() && stack.isDamageable()) stack.set(DataComponentTypes.UNBREAKABLE, Unit.INSTANCE);
        Matcher name = NAMED.matcher(text);
        if (name.find() && name.group(1).length() <= 50) stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name.group(1)).setStyle(Style.EMPTY.withItalic(false)));
        return stack;
    }
}
