package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Potion effects by name: "I wish I had resistance 255" gives Resistance 255, with its icon, for as long as the wish
 * lasts. The small AI only knows "more health" and "easier", so the name is read here.
 */
public final class Effects {
    /** An effect and the level that was asked for. */
    public record Said(String id, int level) {}

    private static final Map<String, String> SHORT = Map.ofEntries(Map.entry("regen", "regeneration"), Map.entry("fire res", "fire_resistance"), Map.entry("invis", "invisibility"), Map.entry("night vis", "night_vision"),
            Map.entry("jump", "jump_boost"), Map.entry("leaping", "jump_boost"), Map.entry("swiftness", "speed"), Map.entry("bad luck", "unluck"), Map.entry("res", "resistance"), Map.entry("dolphin's grace", "dolphins_grace"),
            Map.entry("blind", "blindness"), Map.entry("blinded", "blindness"), Map.entry("poisoned", "poison"), Map.entry("levitating", "levitation"), Map.entry("levitated", "levitation"), Map.entry("levitate", "levitation"), Map.entry("glow", "glowing"), Map.entry("nauseous", "nausea"),
            Map.entry("dizzy", "nausea"), Map.entry("nauseated", "nausea"), Map.entry("slow fall", "slow_falling"), Map.entry("hero of village", "hero_of_the_village"), Map.entry("weakened", "weakness"));
    /** Everyday words. These only mean the effect with a level or "effect" next to them: "more speed" is a wish of its own. */
    private static final Set<String> PLAIN = Set.of("speed", "strength", "hunger", "weakness", "poison", "luck", "wither", "invisibility", "invis", "glowing", "darkness", "jump", "swiftness", "bad luck", "res", "slowness", "glow", "weaving", "infested", "unluck", "leaping");
    /** The ones that come in levels people know from potions and beacons. Without a number they get level 2. */
    private static final Set<String> LEVELED = Set.of("speed", "haste", "strength", "jump_boost", "regeneration", "resistance");
    /** What was said, longest first, and which effect that is. */
    private static final Map<String, String> NAMES = names();
    private static final Pattern ANY = Pattern.compile("(?<![a-z])(?:(?:level|lvl)\\s+(\\d{1,9})\\s+)?(" + String.join("|", NAMES.keySet().stream().map(n -> Pattern.quote(n).replace(" ", "\\E[ _-]?\\Q")).toList())
            + ")(?![a-z'])(\\s+(?:potion\\s+)?effects?)?(?:\\s+(?:at\\s+)?(?:level\\s+|lvl\\s+)?(\\d{1,9}|one|two|three|four|five|six|seven|eight|nine|ten|ii|iii|iv|v|vi|x|max)(?![a-z0-9]|\\s*(?:blocks?|times|hearts?|percent|%)))?");
    private static final List<String> NUMBERS = List.of("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten");

    private static final AttachmentType<List<String>> GIVEN = AttachmentRegistry.createPersistent(Wishes.id("effects"), Codec.STRING.listOf());

    private Effects() {}

    /** Makes sure the saved data is registered before any world loads. */
    public static void init() {}

    private static Map<String, String> names() {
        Map<String, String> all = new java.util.HashMap<>(SHORT);
        for (Identifier id : Registries.STATUS_EFFECT.getIds()) {
            // These two happen once, there's nothing to keep.
            if (!id.getPath().startsWith("instant_")) all.put(id.getPath().replace('_', ' '), id.getPath());
        }
        Map<String, String> out = new LinkedHashMap<>();
        all.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed().thenComparing(s -> s)).forEach(n -> out.put(n, all.get(n)));
        return out;
    }

    private static int level(String s) {
        if (s == null) return 0;
        if (s.matches("\\d+")) return (int) Math.max(1, Math.min(255, Long.parseLong(s)));
        if (s.equals("max")) return 255;
        return NUMBERS.contains(s) ? NUMBERS.indexOf(s) + 1 : switch (s) {
            case "ii" -> 2;
            case "iii" -> 3;
            case "iv" -> 4;
            case "v" -> 5;
            case "vi" -> 6;
            default -> 10;
        };
    }

    /** Every effect in the text. Things that only share a word ("soul speed 3", "mining speed", "fire resistance potion") don't count. */
    public static List<Said> in(String text) {
        List<Said> out = new ArrayList<>();
        // Power is also an enchantment, and those are taken out first.
        String t = Gear.bare(text.replaceAll("(?i)\\bconduit[ _-]power\\b", "conduitpower").replaceAll("(?i)\\b(mining|attack|walking|running|run|walk|flying|break(ing)?) speed\\b", " ")) + " ";
        Matcher m = ANY.matcher(t);
        while (m.find()) {
            String said = m.group(2).replaceAll("[ _-]", "");
            String name = NAMES.keySet().stream().filter(n -> n.replace(" ", "").equals(said)).findFirst().orElseThrow();
            int level = Math.max(level(m.group(1)), level(m.group(4)));
            if (PLAIN.contains(name) && level == 0 && m.group(3) == null) continue;
            String id = NAMES.get(name);
            if (level == 0) level = LEVELED.contains(id) ? 2 : 1;
            if (out.stream().noneMatch(s -> s.id.equals(id))) out.add(new Said(id, level));
        }
        return out;
    }

    /** The text without the effects, to see whether anything else was asked for. */
    static String without(String text) {
        return ANY.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ");
    }

    public static RegistryEntry<StatusEffect> entry(String id) {
        return Registries.STATUS_EFFECT.getEntry(Identifier.ofVanilla(id)).orElse(null);
    }

    static boolean isName(String word) {
        return NAMES.containsKey(word);
    }

    /** Every effect there is that lasts. */
    static List<String> all() {
        return Registries.STATUS_EFFECT.getIds().stream().map(Identifier::getPath).filter(id -> !id.startsWith("instant_")).sorted().toList();
    }

    public static boolean isGood(String id) {
        var e = entry(id);
        return e != null && e.value().isBeneficial();
    }

    /** Gives exactly these effects and takes back the ones the mod gave before. Called again and again, so milk and death don't end them. */
    static void apply(LivingEntity e, Map<String, Integer> want) {
        List<String> had = e.getAttachedOrElse(GIVEN, List.of());
        if (want.isEmpty() && had.isEmpty()) return;
        for (String id : had) if (!want.containsKey(id) && entry(id) != null) e.removeStatusEffect(entry(id));
        want.forEach((id, level) -> {
            var effect = entry(id);
            if (effect == null) return;
            StatusEffectInstance now = e.getStatusEffect(effect);
            if (now != null && now.isInfinite() && now.getAmplifier() == level - 1) return;
            // A lower level asked for later has to win over the higher one from before.
            if (now != null && now.isInfinite()) e.removeStatusEffect(effect);
            e.addStatusEffect(new StatusEffectInstance(effect, StatusEffectInstance.INFINITE, level - 1, false, false, true));
            if (effect == StatusEffects.HEALTH_BOOST) e.setHealth(e.getMaxHealth());
        });
        if (want.isEmpty()) e.removeAttached(GIVEN);
        else if (!Set.copyOf(had).equals(want.keySet())) e.setAttached(GIVEN, List.copyOf(want.keySet()));
    }
}
