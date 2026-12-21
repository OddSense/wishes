package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.ClampedEntityAttribute;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Every attribute the game has, by name or by what it does: "my step height was 10", "100 attack damage", "no gravity",
 * "64 block reach". A number is the exact value from then on, whatever armor or potions add to it.
 */
public final class Attributes {
    /** Which ones, what they should be, and whether that's a value or how many times as much. */
    public record Said(List<String> ids, double value, boolean times) {}

    /** @param more what "more" or "better" makes it, {@code less} the opposite */
    private record Kind(String id, double more, double less, Pattern own, Pattern names) {}

    /** Special names first: "underwater mining speed" is no mining speed. */
    private static final List<Kind> KINDS = List.of(
            kind("explosion_knockback_resistance", 1, 0, "(?:explosion|blast)s? knock ?back(?: resist\\w*)?"), kind("knockback_resistance", 1, 0, "(?:anti ?knock ?back|knock ?back resist\\w*|resist\\w* to knock ?back)"),
            kind("attack_knockback", 5, 0, "(?:attack |hit |punch |melee )?knock ?back"), kind("armor_toughness", 12, 0, "(?:armou?r )?toughness"),
            kind("armor", 20, 0, "(?:armou?r|defen[cs]e) (?:points?|values?|stats?|bars?|levels?)|natural armou?r|defen[cs]e|armou?r(?= (?:was|were|is|would be) (?:[a-z0-9]+ )*(?:higher|lower|better|stronger|weaker|worse)\\b)"), kind("submerged_mining_speed", 5, 0.05, "(?:submerged|under ?water) (?:mining|digging|breaking)(?: speed)?|(?:mining|digging) speed (?:under ?water|in water)"),
            kind("block_break_speed", 6, 0.3, "(?:block )?(?:break(?:ing)?|mining|digging) speed"), kind("mining_efficiency", 100, 0, "(?:mining|digging) efficiency"), kind("attack_speed", 20, 1, "(?:attack|swing|hit|hitting|punch|punching|swinging) ?speed"),
            kind("attack_damage", 20, 0.2, "(?:attack|melee|hit|punch|punching|fist|hand) damage|damage (?:output|attribute|stat)"), kind("block_interaction_range", 20, 2, "(?:block(?: interaction)?|build(?:ing)?|mining|placing) (?:range|reach)"),
            kind("entity_interaction_range", 20, 1.5, "(?:(?:entity|mob)(?: interaction)?|attack|attacking|hit|hitting|punch|melee|pvp|sword) (?:range|reach)"), kind("reach", 20, 2, "(?:interaction |player |arm )?(?:reach|range)"),
            kind("burning_time", 10, 0, "(?:burn(?:ing)?|fire) (?:time|duration|length)"), kind("camera_distance", 20, 2, "(?:camera|third person|f5|zoom)(?: view)? (?:distance|range|zoom)"),
            kind("fall_damage_multiplier", 5, 0.3, "fall(?:ing)? damage(?: multiplier)?"), kind("flying_speed", 0.25, 0.02, "(?:fly(?:ing)?|flight) speed"), kind("follow_range", 128, 4, "(?:follow|detection|aggro|agro|sight|vision|chase) (?:range|distance)"),
            kind("gravity", 0.24, 0.02, "gravity"), kind("jump_strength", 1, 0.2, "jump(?:ing)? (?:strength|power|force)"), kind("max_absorption", 20, 0, "max(?:imum)? absorption|absorption (?:hearts?|health|points?)"),
            kind("max_health", 100, 6, "max(?:imum)? (?:health|hp|hearts)|(?:health|hp) (?:bar|attribute|stat|points)"), kind("movement_efficiency", 1, 0, "movement efficiency"), kind("water_movement_efficiency", 1, 0, "water movement(?: efficiency| speed)?|swim(?:ming)? speed|swim efficiency"),
            kind("movement_speed", 0.3, 0.05, "(?:movement|move|moving|walk(?:ing)?|run(?:ning)?|sprint(?:ing)?) speed"), kind("oxygen_bonus", 20, 0, "oxygen(?: bonus| supply| level)?|lung capacity|air supply"), kind("safe_fall_distance", 50, 1, "safe fall(?:ing)?(?: distance| height)?"),
            kind("sneaking_speed", 1, 0.05, "(?:sneak(?:ing)?|crouch(?:ing)?|shift(?:ing)?) speed"), kind("spawn_reinforcements", 1, 0, "(?:spawn|zombie) reinforcements?"), kind("step_height", 1.1, 0.1, "step(?:ping)? (?:height|size|distance)|step(?: up)? height"),
            kind("sweeping_damage_ratio", 1, 0, "sweep(?:ing)? (?:edge )?(?:damage|attack)s?(?: ratio)?"), kind("tempt_range", 64, 2, "tempt(?:ation|ing)? (?:range|distance)"), kind("waypoint_transmit_range", 60000000, 0, "way ?point transmit(?:ting)?(?: range| distance)?"),
            kind("waypoint_receive_range", 60000000, 0, "(?:way ?point|locator bar)(?: receiv\\w*)?(?: range| distance)?"), kind("scale", 3, 0.4, "(?<!could |can |to )scale"), kind("luck", 100, -100, "luck"));

    private static final List<Kind> LONGEST = KINDS.stream().sorted(java.util.Comparator.comparingInt((Kind k) -> k.id.length()).reversed()).toList();

    private static final String NUM = "(-?\\d+(?:\\.\\d+)?|-?\\.\\d+|half|zero|one|two|three|four|five|six|seven|eight|nine|ten)(\\s*(?:%|percent))?(?![a-z0-9]|\\s*(?:times|x)\\b)";
    private static final Pattern AFTER = Pattern.compile("#\\s*(?:attribute\\s+|stat\\s+|value\\s+|level\\s+)?(?:(?:was|were|is|be|to|at|of|=|equal(?:s|ed)?|set|went|up|became|would|just|only|exactly|always|like|all|all the way|as high as|level|lvl)\\s*)*" + NUM);
    private static final Pattern BEFORE = Pattern.compile("(?<![a-z0-9.])" + NUM.replace("(?![a-z0-9]|\\s*(?:times|x)\\b)", "") + "[\\s-]*(?:(?:points?|blocks?|hearts?|levels?|extra|more|of|whole|full|in)[\\s-]+)*#");
    private static final Pattern MOST = Pattern.compile("\\b(?:infinite|infinity|max|maxed|maximum|unlimited|endless|highest|insane|perfect)\\b");
    private static final Pattern NONE = Pattern.compile("\\b(?:no|zero|without|off|gone|nonexistent|disabled|removed|turned off|disappeared|stopped)\\b|\\b(?:didn'?t|don'?t|did not) (?:have|exist|take|get|work|affect)|\\bnever (?:took|take|get|got|had)\\b");
    private static final Pattern MORE = Pattern.compile("\\b(?:more|higher|high|better|increased|bigger|big|longer|long|faster|fast|greater|great|good|extra|stronger|strong|huge|super|upgraded|full|extreme\\w*|farther|further|far|crazy|double|raised|heavier|heavy|insanely)\\b");
    private static final Pattern LESS = Pattern.compile("\\b(?:less|lower|low|worse|reduced|shorter|short|slower|slow|smaller|small|decreased|weaker|weak|bad|tiny|closer|close|lighter|light|half|moon)\\b");
    private static final Pattern HAS = Pattern.compile("\\b(?:had|have|has|got|get|for|with|gain|gained|want|wanted)\\b");

    /** What people say when they don't know there's a word for it. */
    private static final Map<Pattern, Said> PHRASES = new LinkedHashMap<>();
    static {
        phrase("\\bgravity\\b.*\\b(?:revers\\w*|invert\\w*|negative|upside down|flipped|backwards?)\\b|\\b(?:revers\\w*|inverted|negative|upside down|anti|backwards?)[ -]?gravity\\b|\\b(?:fell|fall|falling) (?:up|upwards|into the sky)\\b", -0.03, "gravity");
        phrase("\\b(?:moon gravity|gravity (?:was |were )?(?:like|as low as|the same as) (?:on |the |it is on )*moon)\\b", 0.0133, "gravity");
        phrase("\\b(?:no|zero|without|never had|didn'?t have)(?: (?:an?|any|attack|hit|sword|weapon|swing))* cool ?downs?\\b|\\bcool ?downs? (?:was|were|didn'?t|disappeared|wasn'?t)\\b.*|\\b(?:could|can) spam(?: click)?\\b|\\b1\\.8 (?:combat|pvp)\\b", 1024, "attack_speed");
        phrase("\\b(?:didn'?t|never|couldn'?t|don'?t|can'?t|wouldn'?t|not) (?:ever )?(?:take|took|get|got|be|have|feel) (?:any )?(?:knock ?back|knocked back|knocked around|pushed(?: around| back)?)\\b|\\bimmune to knock ?back\\b|\\bno knock ?back\\b", 1, "knockback_resistance");
        phrase("\\b(?:punch\\w*|hits?|attacks?|fists?|sword) (?:\\w+ )?(?:sent|send|knocked|knock|launched|launch|flung|threw|throw|made) (?:people|players|mobs|them|things|everything|everyone|everybody|enemies)\\b.*\\b(?:fly\\w*|away|back|far|air|sky)\\b", 5, "attack_knockback");
        phrase("\\b(?:walk|walked|step|stepped|run|climb|go)(?: right| straight)? up (?:full |whole |entire |a |one |any |all )*blocks?\\b|\\b(?:auto ?-?jump(?:ed)?|didn'?t (?:have|need) to jump)\\b", 1.1, "step_height");
        phrase("\\b(?:crouch|sneak|shift)\\w*\\b.*\\b(?:faster|fast|full speed|normal speed|sprint\\w*|as fast|quick\\w*|normally)\\b", 1, "sneaking_speed");
        phrase("\\b(?:mine|mined|dig|dug|break blocks|broke blocks)\\b.*\\b(?:normal\\w*|just as fast|properly)\\b.*\\b(?:under ?water|in (?:the )?water)\\b", 1, "submerged_mining_speed");
        phrase("\\b(?:mine|mined|dig|dug|break blocks|broke blocks)\\b.*\\b(?:fast\\w*|quick\\w*|instantly)\\b.*\\b(?:under ?water|in (?:the )?water)\\b", 10, "submerged_mining_speed");
        phrase("\\bhold (?:my|our|his|her|their) breath\\b.*\\b(?:longer|forever|for (?:hours|days|ages)|better|infinite\\w*)\\b", 100, "oxygen_bonus");
        phrase("\\b(?:burn(?:ed|t)?|was on fire|stayed on fire)\\b.*\\b(?:longer|forever)\\b", 20, "burning_time");
        phrase("\\bstop(?:ped)? burning (?:instantly|right away|immediately|faster|sooner)\\b|\\bfire went out (?:instantly|right away|immediately)\\b", 0, "burning_time");
        phrase("\\bcamera\\b.*\\b(?:further|farther|far|zoomed out|back|away)\\b|\\bzoomed out\\b", 20, "camera_distance");
        phrase("\\b(?:reach|grab|hit|touch|place|mine|break|build)\\b.*\\b(?:from )?(?:further|farther|far)(?: away)?\\b|\\b(?:had|have|with) (?:really |very |super )?long(?:er)? arms\\b|\\b(?:my|our|his|her) arms (?:was|were) (?:\\w+ )?long(?:er)?\\b", 20, "reach");
        phrase("\\b(?:wasn'?t|weren'?t|didn'?t (?:show up|appear)|not|hidden|never|invisible|off|gone|disappeared|removed)\\b.*\\blocator(?: bar)?\\b", 0, "waypoint_transmit_range");
        phrase("\\bsoul sand\\b.*\\b(?:didn'?t|never|wouldn'?t) slow\\b|\\b(?:walk|run)\\b.*\\bnormally (?:on|in) (?:soul sand|honey)\\b", 1, "movement_efficiency");
    }

    private static final Pattern FALL = Pattern.compile("\\b(?:fall|fell|drop|jump down) (?:from )?(\\d+|two|three|four|five|six|seven|eight|nine|ten) blocks?\\b.*\\b(?:without|and not|no damage|not get|safely|unharmed|fine|not take|never)\\b");
    private static final Pattern STEP = Pattern.compile("\\b(?:walk|walked|step|stepped|run|climb|go)(?: right| straight)? up (\\d+|two|three|four|five|six|seven|eight|nine|ten)(?: tall| high| full)* blocks?\\b");
    private static final Pattern BREATH = Pattern.compile("\\bhold (?:my|our|his|her|their) breath (?:for )?(\\d+|an?|one|two|three|four|five|six|seven|eight|nine|ten) (minutes?|hours?|seconds?)\\b");
    private static final Pattern DAMAGE = Pattern.compile("\\b(?:do|did|does|dealt|deal|deals|doing)\\s+(?:like\\s+|over\\s+|exactly\\s+|up to\\s+)?(\\d+(?:\\.\\d+)?)\\s+(?:points? of\\s+)?(?:attack |melee )?damage\\b");
    private static final Pattern GOLDEN = Pattern.compile("(?<![a-z0-9.])(\\d+|an?|one|two|three|four|five|six|seven|eight|nine|ten)\\s+(?:extra\\s+)?(?:golden|gold|yellow|absorption)\\s+hearts?\\b");
    private static final Pattern MY = Pattern.compile("\\b(?:my|our|his|her|their|[a-z0-9_]+'s)\\s+(size|health|hp|speed|damage|armou?r|defen[cs]e)\\s+(?:(?:was|were|is|be|to|at|set|became|would|went|up|just|only)\\s+)+" + NUM);
    private static final Pattern ARMOR = Pattern.compile("(?<![a-z0-9.])(\\d+)\\s+armou?r(?:\\s*[.!?]*$|\\s+(?:points?|without|and)\\b)");

    private static final AttachmentType<List<String>> GIVEN = AttachmentRegistry.createPersistent(Wishes.id("attributes"), Codec.STRING.listOf());

    private Attributes() {}

    /** Makes sure the saved data is registered before any world loads. */
    public static void init() {}

    private static Kind kind(String id, double more, double less, String names) {
        // The game's own name always works too.
        String own = id.equals("reach") || id.equals("armor") || id.equals("luck") || id.equals("scale") ? id + " attribute" : id.replace("_", "[ _-]?") + "(?: attribute)?";
        return new Kind(id, more, less, Pattern.compile("(?<![a-z])" + own + "(?![a-z])"), Pattern.compile("(?<![a-z])(?:" + own + "|(?:" + names + ")(?: attribute)?)(?![a-z])"));
    }

    private static void phrase(String regex, double value, String id) {
        PHRASES.put(Pattern.compile(regex), new Said(both(id), value, false));
    }

    private static List<String> both(String id) {
        return id.equals("reach") ? List.of("block_interaction_range", "entity_interaction_range") : List.of(id);
    }

    static ClampedEntityAttribute of(String id) {
        return (ClampedEntityAttribute) Registries.ATTRIBUTE.get(Identifier.ofVanilla(id));
    }

    private static double clamp(String id, double v) {
        return of(both(id).getFirst()).clamp(v);
    }

    /** The attribute a wish is about and what it should be, or null. */
    public static Said in(String text) {
        // An effect, whatever "infinite health" would mean.
        if (text.toLowerCase(Locale.ROOT).contains("health boost")) return null;
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\b(?:minus|negative) (?=\\d)", "-").replaceAll("\\bpoint (?=\\d)", ".")
                // "64 block reach" is how far, not only how far for blocks.
                .replaceAll("(\\d+)[ -]blocks? (?:of )?(?=reach\\b|range\\b)", "$1 ");
        // "A knockback 255 stick" is a stick.
        boolean named = LONGEST.stream().anyMatch(k -> k.own.matcher(t).find());
        if (!named && Gear.isSpecial(t) && Things.itemIn(Gear.bare(t)) != null && HAS.matcher(t).find()) return null;
        double times = Numbers.times(t);
        Matcher m = GOLDEN.matcher(t);
        if (m.find()) return new Said(List.of("max_absorption"), clamp("max_absorption", Numbers.value(m.group(1)) * 2), false);
        if ((m = FALL.matcher(t)).find()) return new Said(List.of("safe_fall_distance"), Numbers.value(m.group(1)) + 1, false);
        if ((m = STEP.matcher(t)).find()) return new Said(List.of("step_height"), clamp("step_height", Numbers.value(m.group(1)) + 0.1), false);
        if ((m = DAMAGE.matcher(t)).find()) return new Said(List.of("attack_damage"), clamp("attack_damage", Double.parseDouble(m.group(1))), false);
        if ((m = ARMOR.matcher(t)).find()) return new Said(List.of("armor"), clamp("armor", Double.parseDouble(m.group(1))), false);
        // Fifteen seconds is one breath.
        if ((m = BREATH.matcher(t)).find()) return new Said(List.of("oxygen_bonus"), clamp("oxygen_bonus", Math.max(0, Numbers.value(m.group(1)) * (m.group(2).startsWith("h") ? 3600 : m.group(2).startsWith("m") ? 60 : 1) / 15 - 1)), false);
        if ((m = MY.matcher(t)).find()) {
            double v = number(m.group(2), m.group(3));
            return switch (m.group(1)) {
                case "size" -> new Said(List.of("scale"), clamp("scale", v), false);
                case "health", "hp" -> new Said(List.of("max_health"), clamp("max_health", v), false);
                // Nobody knows that normal speed is 0.1.
                case "speed" -> new Said(List.of("movement_speed"), v, true);
                case "damage" -> new Said(List.of("attack_damage"), clamp("attack_damage", v), false);
                default -> new Said(List.of("armor"), clamp("armor", v), false);
            };
        }
        for (var p : PHRASES.entrySet()) if (p.getKey().matcher(t).find()) return p.getValue();
        // The game's own names first and the longest of those, or "follow range" would only be a range.
        for (boolean own : new boolean[]{true, false}) for (Kind k : own ? LONGEST : KINDS) {
            m = (own ? k.own : k.names).matcher(t);
            if (!m.find()) continue;
            Said s = amount(k, t.substring(0, m.start()) + "#" + t.substring(m.end()), times, t.contains("attribute") || m.group().contains("_"));
            if (s != null) return s;
        }
        return null;
    }

    private static double number(String n, String percent) {
        double v = n.matches("-?[.\\d]+") ? Double.parseDouble(n) : Numbers.value(n);
        return percent != null ? v / 100 : v;
    }

    private static Said amount(Kind k, String t, double times, boolean attribute) {
        var ids = both(k.id);
        double normal = of(ids.getFirst()).getDefaultValue();
        boolean less = LESS.matcher(t).find();
        if (times > 0 && !t.matches(".*#\\s*(?:was|were|is)?\\s*-?[\\d.]+(?!\\s*(?:times|x|%)|[\\d.]).*")) {
            double n = less && times > 1 ? 1 / times : times;
            // Ten times nothing would still be nothing.
            return normal == 0 ? new Said(ids, clamp(k.id, k.more), false) : new Said(ids, n, true);
        }
        Matcher m = AFTER.matcher(t);
        if (!m.find() && !(m = BEFORE.matcher(t)).find()) m = null;
        if (m != null) {
            double v = number(m.group(1), m.group(2));
            if (k.id.equals("movement_speed") && v > 2 && !attribute) return new Said(ids, v, true);
            // Falling and jumping are measured in blocks by everyone but the game.
            return new Said(ids, clamp(k.id, v), false);
        }
        // Luck on its own is a wish of its own.
        if (k.id.equals("luck") && !attribute) return null;
        if (MOST.matcher(t).find()) return new Said(ids, k.id.equals("gravity") ? 1 : k.id.equals("movement_speed") ? 1 : k.id.equals("flying_speed") ? 0.5 : clamp(k.id, Double.MAX_VALUE), false);
        if (NONE.matcher(t).find()) return new Said(ids, k.id.equals("max_health") ? 1 : clamp(k.id, 0), false);
        if (less) return new Said(ids, k.less, false);
        if (MORE.matcher(t).find() || HAS.matcher(t).find() && !k.id.equals("gravity") && (!k.id.equals("scale") || attribute)) return new Said(ids, k.more, false);
        return null;
    }

    /** The rules for it. Some only mean something on mobs, and gravity without anybody's name on it is everyone's. */
    static List<String> rules(Said s, String who, String mob) {
        List<String> out = new ArrayList<>();
        for (String id : s.ids) {
            boolean mobs = Set.of("follow_range", "tempt_range", "spawn_reinforcements").contains(id);
            String of = mob != null ? mob : id.equals("spawn_reinforcements") ? "zombie" : "all";
            if (mob == null && !mobs) out.add("always " + who + " attribute " + id + (s.times ? ">times" : "") + " x" + num(s.value));
            if (mob != null || mobs || id.equals("gravity") && who.equals("E")) out.add("always E mob_attribute " + of + ">" + id + (s.times ? ":times" : "") + " x" + num(s.value));
        }
        return out;
    }

    /** A number the rule language can read: no "1.0E7". */
    static String num(double v) {
        String s = new java.math.BigDecimal(v).setScale(5, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return s.equals("-0") ? "0" : s;
    }

    // --- Having them ---

    /** Sets exactly these and clears the ones from before. {@code rules} come oldest first, so the newest wish wins. */
    static void apply(LivingEntity e, List<Rule> rules, boolean mob) {
        List<String> had = e.getAttachedOrElse(GIVEN, List.of());
        if (rules.isEmpty() && had.isEmpty()) return;
        Map<String, Rule> want = new LinkedHashMap<>();
        for (Rule r : rules) want.put(mob ? r.into().replace(":times", "") : r.thing(), r);
        for (String id : had) if (!want.containsKey(id)) {
            EntityAttributeInstance a = e.getAttributeInstance(entry(id));
            if (a != null) a.removeModifier(modifier(id));
            if (id.equals("flying_speed") && e instanceof ServerPlayerEntity p) wings(p, 0.05F);
        }
        want.forEach((id, r) -> {
            boolean times = (mob ? r.into() : r.thing() + ":" + r.into()).endsWith(":times");
            // Players keep how fast they fly somewhere else.
            if (id.equals("flying_speed") && e instanceof ServerPlayerEntity p) wings(p, (float) (times ? 0.05 * r.amount() : r.amount()));
            EntityAttributeInstance a = e.getAttributeInstance(entry(id));
            if (a == null) return;
            double was = a.getValue();
            set(a, modifier(id), r.amount(), times);
            if (had.contains(id) && Math.abs(a.getValue() - was) < 1e-6) return;
            if (id.equals("max_health")) e.setHealth(a.getValue() > was || e.getHealth() > e.getMaxHealth() ? e.getMaxHealth() : e.getHealth());
            if (id.equals("max_absorption")) e.setAbsorptionAmount((float) a.getValue());
        });
        if (want.isEmpty()) e.removeAttached(GIVEN);
        else if (!Set.copyOf(had).equals(want.keySet())) e.setAttached(GIVEN, List.copyOf(want.keySet()));
    }

    private static void wings(ServerPlayerEntity p, float speed) {
        if (p.getAbilities().getFlySpeed() == speed) return;
        p.getAbilities().setFlySpeed(speed);
        p.sendAbilitiesUpdate();
    }

    private static RegistryEntry<EntityAttribute> entry(String id) {
        return Registries.ATTRIBUTE.getEntry(Identifier.ofVanilla(id)).orElseThrow();
    }

    private static Identifier modifier(String id) {
        return Wishes.id("attribute/" + id);
    }

    /** Works out what has to be added so everything together comes to exactly this. Sprinting still adds its bit on top. */
    static void set(EntityAttributeInstance a, Identifier name, double value, boolean times) {
        double add = 0, base = 1, all = 1;
        for (EntityAttributeModifier m : a.getModifiers()) {
            if (m.id().equals(name) || m.id().getPath().equals("sprinting")) continue;
            switch (m.operation()) {
                case ADD_VALUE -> add += m.value();
                case ADD_MULTIPLIED_BASE -> base += m.value();
                case ADD_MULTIPLIED_TOTAL -> all *= 1 + m.value();
            }
        }
        double n = times ? value - 1 : Math.abs(base * all) < 1e-9 ? 0 : value / (base * all) - a.getBaseValue() - add;
        EntityAttributeModifier had = a.getModifier(name);
        if (had == null || Math.abs(had.value() - n) > 1e-7) a.updateModifier(new EntityAttributeModifier(name, n, times ? EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL : EntityAttributeModifier.Operation.ADD_VALUE));
    }
}
