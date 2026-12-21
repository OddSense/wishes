package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import com.studiobing.disabilities.Disability;
import com.studiobing.diseases.Disease;
import com.studiobing.lostlimbs.Limb;
import com.studiobing.lostlimbs.Limbs;
import com.studiobing.lostlimbs.Toll;
import com.studiobing.phobias.Phobia;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Disabilities, phobias, diseases and missing limbs. The mod has none of its own: it carries the real Disabilities,
 * Phobias, Diseases and Lost Limbs mods inside its jar and asks them, so each one works exactly like it does there.
 * Written as "disabilities:blind", "phobias:arachnophobia", "diseases:flu" and "limb:left_arm".
 */
public final class Ills {
    /** What a wish names, and whether it wants it gone. */
    public record Said(List<String> ids, boolean cure) {}

    private static final AttachmentType<List<String>> GIVEN = AttachmentRegistry.create(Wishes.id("ills"), b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
    private static final List<String> ARMS = List.of("limb:left_arm", "limb:right_arm"), LEGS = List.of("limb:left_leg", "limb:right_leg");

    private Ills() {}

    /** Makes sure the saved data is registered before any world loads. */
    public static void init() {}

    /** Whether this mod is only here because it came inside the mod. Then its own timer and screens stay off. */
    public static boolean isOurs(String mod) {
        return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getContainingMod().isPresent()).orElse(false);
    }

    /** Nobody who installed the mod asked for a random disability every ten minutes. */
    static void quiet(MinecraftServer server) {
        if (isOurs("disabilities") && com.studiobing.disabilities.RunState.timerEnabled()) com.studiobing.disabilities.RunState.setTimerEnabled(false);
        if (isOurs("phobias") && com.studiobing.phobias.RunState.timerEnabled()) com.studiobing.phobias.RunState.setTimerEnabled(false);
        if (isOurs("diseases") && com.studiobing.diseases.RunState.timerEnabled()) com.studiobing.diseases.RunState.setTimerEnabled(false);
    }

    // --- Having them ---

    private static String name(String id) {
        return id.substring(id.indexOf(':') + 1);
    }

    private static <E extends Enum<E>> E of(Class<E> all, String id) {
        return Enum.valueOf(all, name(id).toUpperCase(Locale.ROOT));
    }

    public static boolean isLimb(String id) {
        return id.startsWith("limb:");
    }

    public static boolean has(ServerPlayerEntity p, String id) {
        UUID u = p.getUuid();
        return switch (id.substring(0, id.indexOf(':'))) {
            case "disabilities" -> com.studiobing.disabilities.RunState.has(u, of(Disability.class, id));
            case "phobias" -> com.studiobing.phobias.RunState.has(u, of(Phobia.class, id));
            case "diseases" -> com.studiobing.diseases.RunState.has(u, of(Disease.class, id));
            default -> Limbs.isMissing(Limbs.missing(p), Limb.byId(name(id)));
        };
    }

    private static void give(ServerPlayerEntity p, String id) {
        UUID u = p.getUuid();
        switch (id.substring(0, id.indexOf(':'))) {
            case "disabilities" -> com.studiobing.disabilities.RunState.give(u, of(Disability.class, id));
            case "phobias" -> com.studiobing.phobias.RunState.give(u, of(Phobia.class, id));
            case "diseases" -> com.studiobing.diseases.RunState.give(u, of(Disease.class, id));
            default -> Toll.takeLimb(p, Limb.byId(name(id)), false);
        }
    }

    static void take(ServerPlayerEntity p, String id) {
        UUID u = p.getUuid();
        switch (id.substring(0, id.indexOf(':'))) {
            case "disabilities" -> com.studiobing.disabilities.RunState.remove(u, of(Disability.class, id));
            case "phobias" -> {
                com.studiobing.phobias.RunState.remove(u, of(Phobia.class, id));
                if (name(id).equals("batrachophobia")) frogs(p);
            }
            case "diseases" -> com.studiobing.diseases.RunState.remove(u, of(Disease.class, id));
            default -> Toll.giveLimb(p, Limb.byId(name(id)));
        }
    }

    /** The frog that comes with that phobia can't be killed, so it has to leave with it. */
    private static void frogs(ServerPlayerEntity p) {
        for (ServerWorld w : p.getEntityWorld().getServer().getWorlds()) {
            List<Entity> gone = new ArrayList<>();
            for (Entity e : w.iterateEntities()) if (e instanceof com.studiobing.phobias.frog.PhobiaFrogEntity f && p.getUuid().equals(f.getOwner())) gone.add(e);
            gone.forEach(Entity::discard);
        }
    }

    /** Gives a player what the wishes in force say and takes back the rest. What they caught some other way is theirs to keep. */
    public static void apply(ServerPlayerEntity p) {
        List<String> had = p.getAttachedOrElse(GIVEN, List.of());
        Set<String> want = new LinkedHashSet<>();
        for (Rule r : Rules.rules("ill")) if (r.hits(p.getUuid())) want.add(r.thing());
        for (Rule r : Rules.rules("limb")) if (r.hits(p.getUuid())) want.add("limb:" + r.thing());
        if (want.isEmpty() && had.isEmpty()) return;
        List<String> now = new ArrayList<>();
        for (String id : had) {
            if (want.contains(id)) now.add(id);
            else if (has(p, id)) take(p, id);
        }
        for (String id : want) {
            if (now.contains(id) || has(p, id)) continue;
            give(p, id);
            now.add(id);
        }
        if (now.isEmpty()) p.removeAttached(GIVEN);
        else if (!now.equals(had)) p.setAttached(GIVEN, now);
    }

    // --- Names ---

    /** Every condition there is, without the limbs. */
    static List<String> all() {
        List<String> out = new ArrayList<>();
        for (Disability d : Disability.values()) out.add("disabilities:" + d.name().toLowerCase(Locale.ROOT));
        for (Phobia d : Phobia.values()) out.add("phobias:" + d.name().toLowerCase(Locale.ROOT));
        for (Disease d : Disease.values()) out.add("diseases:" + d.name().toLowerCase(Locale.ROOT));
        return out;
    }

    static boolean exists(String id) {
        return all().contains(id) || id.startsWith("limb:") && Limb.byId(name(id)) != null;
    }

    static String displayName(String id) {
        return switch (id.substring(0, id.indexOf(':'))) {
            case "disabilities" -> of(Disability.class, id).displayName;
            case "phobias" -> of(Phobia.class, id).displayName;
            case "diseases" -> of(Disease.class, id).displayName;
            default -> Things.title(name(id).replace('_', ' '));
        };
    }

    /** Something else from the same mod that isn't already named, for prices like "It brought a friend". */
    static String another(List<String> not, net.minecraft.util.math.random.Random random) {
        String mod = not.isEmpty() || isLimb(not.getFirst()) ? "disabilities" : not.getFirst().substring(0, not.getFirst().indexOf(':'));
        // These two end a run instead of making it worse, and the last one hides the joke.
        List<String> from = all().stream().filter(i -> i.startsWith(mod) && !not.contains(i) && !i.matches("disabilities:(amputated_.*|anosognosia|blind)")).toList();
        return from.isEmpty() ? null : from.get(random.nextInt(from.size()));
    }

    private static final String COULDNT = "(?:couldn'?t|can'?t|cannot|could not|can not|wasn'?t able to|were unable to|was unable to)";
    private static final String END = "(?=\\s*(?:$|[.!,]|\\banymore|\\bat all|\\bagain|\\bever|\\bnow|\\bright now|\\bfor))";
    /** What people say instead of the proper name. */
    private static final Map<String, String> SAID = Map.ofEntries(
            Map.entry("disabilities:color_blind", "colou?r[ -]?blind(?:ness)?|(?:saw|see) (?:everything )?in black and white|" + COULDNT + " see (?:any )?colou?rs?|everything (?:was|is) black and white"),
            Map.entry("disabilities:blind", "blind(?!ed| ?ness (?:effect|level|lvl|\\d)| spot)(?:ness)?|" + COULDNT + " see(?: anything| a thing| at all)?" + END + "|lost (?:my|his|her|their) (?:sight|eyes|eyesight|vision)|(?:had|have) no eyes"),
            Map.entry("disabilities:deaf", "deaf(?:ness)?|" + COULDNT + " hear(?: anything| a thing| at all)?" + END + "|lost (?:my|his|her|their) hearing|(?:had|have) no ears"),
            Map.entry("disabilities:mute", "mute(?!d)(?:ness)?|" + COULDNT + " (?:talk|speak)" + END + "|lost (?:my|his|her|their) (?:voice|tongue)|(?:had|have) no (?:mouth|voice)"),
            Map.entry("disabilities:diabetes", "diabetes|diabetic"), Map.entry("disabilities:schizophrenia", "schizophreni\\w*|(?:heard|hear|hearing) voices"),
            Map.entry("disabilities:seizures", "seizures?|epilep\\w+"), Map.entry("disabilities:cancer", "cancer"), Map.entry("disabilities:ocd", "ocd|o c d|o\\.c\\.d\\.?|obsessive compulsive(?: disorder)?"),
            Map.entry("disabilities:dyslexia", "dyslexi\\w+|" + COULDNT + " read(?: anything)?" + END + "|illiterate"), Map.entry("disabilities:short", "dwarfism|an? dwarf"),
            Map.entry("disabilities:dementia", "dementia|alzheimer'?s?(?: disease)?"), Map.entry("disabilities:asthma", "asthma(?:tic)?"), Map.entry("disabilities:cerebral_palsy", "cerebral palsy|palsy"),
            Map.entry("disabilities:narcolepsy", "narcolep\\w+|(?:kept|keep) falling asleep|randomly (?:fell|fall) asleep"), Map.entry("disabilities:parkinsons", "parkinson'?s?(?: disease)?|shaky hands"),
            Map.entry("disabilities:pollen_allergy", "pollen allerg\\w+|allerg(?:y|ies|ic) (?:to )?(?:pollen|flowers|plants|grass|bees)|allergies|hay fever"), Map.entry("disabilities:insomnia", "insomnia\\w?|" + COULDNT + " sleep" + END),
            Map.entry("disabilities:arthritis", "arthriti[sc]"), Map.entry("disabilities:brittle_bones", "brittle bones?|glass bones|bones (?:were|was) (?:made of )?glass|weak bones"), Map.entry("disabilities:adhd", "adhd|a d h d|add(?= *$)"),
            Map.entry("disabilities:tourettes", "tourette?'?s?(?: syndrome)?|turrets? syndrome"), Map.entry("disabilities:vertigo", "vertigo"), Map.entry("disabilities:prosopagnosia", "prosopagnosia|face[ -]?blind(?:ness)?|" + COULDNT + " recogni[sz]e faces"),
            Map.entry("disabilities:scoliosis", "scoliosis"), Map.entry("disabilities:kleptomania", "kleptomania\\w?|klepto"), Map.entry("disabilities:lactose_intolerance", "lactose intoleran\\w+|allergic to milk"), Map.entry("disabilities:anosognosia", "anosognosia"),
            Map.entry("disabilities:amputated_offhand", "amputated off ?hand|no off ?hand"),
            Map.entry("diseases:common_cold", "common cold|(?<=(?:had|have|got|caught|with|gave|give me) )(?:a |the )(?:bad |nasty |really bad )?cold" + END), Map.entry("diseases:flu", "(?:the )?flu|influenza|a fever|(?:was|were) (?:really |very |so )?(?:sick|ill)" + END),
            Map.entry("diseases:smallpox", "small ?pox"), Map.entry("diseases:covid", "covid(?:[ -]?(?:19|nineteen))?|corona ?virus|corona"), Map.entry("diseases:rabies", "rabies|rabid"), Map.entry("diseases:lyme", "l[yi]me disease|lyme"), Map.entry("diseases:leprosy", "leprosy|an? leper"),
            Map.entry("diseases:tetanus", "tetanus|lockjaw"), Map.entry("diseases:dysentery", "dysentery|diarrhea"), Map.entry("diseases:creutzfeldt_jakob", "creutzfeldt[ -]?jako\\w*(?: disease)?|creutzfeldt|mad cow(?: disease)?|prions?(?: disease)?"),
            Map.entry("diseases:plague", "(?:the )?(?:bubonic |black )?plague|black death"), Map.entry("diseases:encephalitis_lethargica", "encephalitis(?: lethargica)?|sleeping sickness"), Map.entry("diseases:beriberi", "beri ?beri"),
            Map.entry("diseases:cerebellar_ataxia", "(?:cerebellar )?ataxia"), Map.entry("diseases:crimean_congo_fever", "crimean[ -]?congo(?: (?:hemorrhagic )?fever)?|hemorrhagic fever"), Map.entry("diseases:rift_valley_fever", "rift valley(?: fever)?"),
            Map.entry("diseases:tropical_spastic_paraparesis", "(?:tropical )?(?:spastic )?paraparesis|tropical spastic"), Map.entry("diseases:vestibular_neuritis", "vestibular(?: neuritis)?"), Map.entry("diseases:choreomania", "choreomania|dancing (?:plague|mania|disease)|" + COULDNT + " stop dancing"));
    /** "Afraid of ..." and what follows. */
    private static final Map<String, String> FEARS = Map.ofEntries(
            Map.entry("phobias:arachnophobia", "spiders?|arachnids?"), Map.entry("phobias:aquaphobia", "water|oceans?|swimming|drowning|sea"), Map.entry("phobias:acrophobia", "heights?|falling|high places|being high(?: up)?"),
            Map.entry("phobias:pyrophobia", "fire|flames?|lava|burning"), Map.entry("phobias:necrophobia", "dead(?: things| people| bodies)?|zombies?|undead|skeletons?|death|dying|corpses?"),
            Map.entry("phobias:claustrophobia", "(?:tight|small|enclosed|closed|cramped) (?:spaces?|rooms?|places?)|caves?"), Map.entry("phobias:sitophobia", "eating|food"), Map.entry("phobias:aurophobia", "gold"), Map.entry("phobias:chiroptophobia", "bats?"),
            Map.entry("phobias:mysophobia", "filth|dirt|germs|mud|(?:getting|being) dirty"), Map.entry("phobias:anatidaephobia", "ducks?"), Map.entry("phobias:achluophobia", "dark(?:ness)?|night"), Map.entry("phobias:aphenphosmphobia", "(?:being |getting )?touch(?:ed)?"),
            Map.entry("phobias:nosophobia", "illness(?:es)?|(?:becoming|getting|being) (?:ill|sick)|diseases?|sickness"), Map.entry("phobias:batrachophobia", "frogs?|toads?"), Map.entry("phobias:heptadecaphobia", "(?:number )?(?:17|seventeen)"),
            Map.entry("phobias:heliophobia", "sun(?:light)?|daylight|daytime"), Map.entry("phobias:mageirocophobia", "cooking|furnaces?"), Map.entry("phobias:trypophobia", "holes?"), Map.entry("phobias:vestiphobia", "(?:wearing )?(?:clothing|clothes|armor)"),
            Map.entry("phobias:koumpounophobia", "buttons?"), Map.entry("phobias:phobophobia", "fear(?: itself)?|being (?:afraid|scared)|phobias"), Map.entry("phobias:bovinophobia", "cows?|cattle"), Map.entry("phobias:ichthyophobia", "fish(?:es)?"),
            Map.entry("phobias:ataxophobia", "disorder|mess(?:es)?|being messy"), Map.entry("phobias:algophobia", "pain|(?:getting|being) hurt"), Map.entry("phobias:astraphobia", "(?:thunder)?storms?|thunder|lightning|rain"),
            Map.entry("phobias:decidophobia", "(?:making )?(?:decisions?|choices?)|choosing"), Map.entry("phobias:tachophobia", "speed|(?:going|moving) fast"), Map.entry("phobias:siderodromophobia", "trains?|minecarts?|railroads?|rails"));
    private static final String AFRAID = "(?:afraid|scared|terrified|frightened|fear|feared|phobia|petrified)\\s+(?:of\\s+)?(?:the\\s+|any\\s+|all\\s+|every\\s+|being in\\s+|being around\\s+|being near\\s+|going near\\s+)*";
    /** Longest first, so "dancing plague" isn't the plague. */
    private static final Map<String, Pattern> NAMES = names();

    private static Map<String, Pattern> names() {
        Map<String, String> all = new LinkedHashMap<>();
        for (String id : all()) {
            List<String> ways = new ArrayList<>();
            // "short" and "blind" have their own meanings and are spelled out above.
            if (!id.equals("disabilities:short") && !id.equals("disabilities:blind") && !id.equals("disabilities:mute"))
                ways.add(displayName(id).toLowerCase(Locale.ROOT).replaceFirst("^the ", "").replaceAll("[^a-z0-9]+", "[ '-]?"));
            if (SAID.containsKey(id)) ways.add(SAID.get(id));
            // "Arachnophobic".
            if (id.startsWith("phobias:")) ways.add(name(id).replaceFirst("a$", "ic"));
            if (FEARS.containsKey(id)) ways.add(AFRAID + "(?:" + FEARS.get(id) + ")");
            all.put(id, String.join("|", ways));
        }
        Map<String, Pattern> out = new LinkedHashMap<>();
        List<String> first = List.of("disabilities:color_blind", "disabilities:prosopagnosia", "diseases:choreomania", "disabilities:amputated_offhand", "phobias:nosophobia", "phobias:phobophobia");
        for (String id : first) out.put(id, compile(all.get(id)));
        all.forEach((id, p) -> out.putIfAbsent(id, compile(p)));
        return out;
    }

    private static Pattern compile(String s) {
        return Pattern.compile("(?<![a-z'])(?:" + s + ")(?![a-z])");
    }

    private static final Pattern SOME = Pattern.compile("\\b(every(?: single)?|all(?: of)?(?: the| these)?|an?(?: random| new)?|some(?: random)?|random)\\s+(disabilit(?:y|ies)|handicaps?|phobias?|fears?|diseases?|illness(?:es)?|sickness(?:es)?)\\b|\\b(?:was|were|be)\\s+(disabled|diseased|handicapped)\\b|\\b(?:was|were|be) (?:afraid|scared|terrified) of (everything)\\b");
    private static final Pattern AGAINST = Pattern.compile("\\b(?:not|no|never|without|stop\\w*|cure[ds]?|heal\\w*|rid|didn'?t|don'?t|wasn'?t|weren'?t|isn'?t|hadn'?t|haven'?t|wouldn'?t|nobody)\\b");
    private static final Pattern OVER = Pattern.compile("\\b(?:gone|cured?|healed|went away|go away|goes away|better|disappear\\w*|vanish\\w*|fixed|away|didn'?t exist|wasn'?t real|stopped)\\b");
    private static final Pattern WELL = Pattern.compile("\\b(?:(?:was|were|be|got|felt) (?:all |completely |fully |totally )?(?:cured|healed|healthy)|(?:all )?(?:my|our) (?:diseases?|disabilit(?:y|ies)|phobias?|fears?|illness(?:es)?|sickness) (?:was|were|would be|is|are) (?:all )?(?:gone|cured|healed)|(?:no|any) (?:more )?(?:diseases?|disabilit(?:y|ies)|phobias?|illness(?:es)?))\\b");
    private static final Pattern ABLE = Pattern.compile("(?<!wish )\\bcould (see|hear|talk|speak|read|sleep) (?:again|normally|properly)\\b");

    // --- Limbs ---

    private static final String LIMB = "(arms?|legs?|limbs?|hands?|feet|foot|head)";
    private static final String OFF = "(?:gone|missing|broken|shattered|paralyzed|(?:fell|fall|falls|fallen|cut|chopped|ripped|torn|blew|blown|bitten|came|come) (?:right |clean )?off|amputated|removed|disappeared|vanished|exploded|taken|stolen|lost|didn'?t exist)";
    private static final Pattern NONE = Pattern.compile("\\b(?:no|zero|without(?: any| my)?|(?:didn'?t|don'?t) have (?:any |my |a )?|nobody had (?:any )?|lost (?:all )?(?:of )?(?:(?:my|his|her|their|our) )?(?:both )?(?:of )?(?:(?:my|his|her|their|our) )?|missing (?:both |my |all )*)\\s*(arms|legs|limbs|hands|feet|head)(?:\\s+(?:and|or)\\s+(?:no\\s+|my\\s+)?(arms|legs|hands|feet|head))?\\b");
    private static final Pattern ONE = Pattern.compile("\\b(?:had|have|with|was|were)\\s+(?:only\\s+|just\\s+)?(?:one|1|a single)[ -](arm|leg|hand|foot)(?:ed)?\\b|\\b(?:one|1)[ -](arm|leg|hand)(?:g?ed)\\b|\\blost\\s+(?:an?|one|my|his|her|their)\\s+(?:of my\\s+)?(arm|leg|limb|hand|foot)\\b|\\b(an amputee)\\b");
    private static final Pattern SIDE = Pattern.compile("\\b(left|right)\\s+(arm|leg|hand|foot)\\b");
    private static final Pattern FELL = Pattern.compile("\\b(?:my|his|her|their|our|everyone'?s|[a-z0-9_]+'s)\\s+(?:both\\s+|whole\\s+)?" + LIMB + "(?:\\s+and\\s+(?:my\\s+)?" + LIMB + ")?\\s+(?:(?:was|were|would|just|got|both|all|had|is|are|be|to|suddenly|randomly)\\s+)*" + OFF + "\\b");
    private static final Pattern LESS = Pattern.compile("\\b(armless|legless|headless|limbless|decapitated|beheaded|just a torso|only a torso|a torso)\\b");
    private static final Pattern WHOLE = Pattern.compile("\\b(?:(?:my|our|his|her|their|both|all|all my|two|the)\\s+)*" + LIMB + "\\s+(?:to\\s+|would\\s+|were\\s+|was\\s+|just\\s+)*(?:back|again|grew back|grow back|regrew|regrow|reattached|restored|returned|came back)\\b|\\bgot\\s+(?:my|our)\\s+" + LIMB + "\\s+back\\b|\\b(?:had|have)\\s+(?:both(?: my| of my)?|two|all my|all of my)\\s+" + LIMB + "\\b");

    /** "Someone cut off my arms", "a shark bit tyler's leg off". Whose it is counts, not who does it. */
    static final Pattern CUT = Pattern.compile("\\b(?:cut|chop(?:ped)?|rip(?:ped)?|tore|took|pull(?:ed)?|blew|bit|bite|saw(?:ed)?|slice[d]?|hack(?:ed)?|knocked|broke|ate|stole|removed?|amputated?)\\s+(?:off\\s+)?(?:both\\s+|all\\s+)?(?:of\\s+)?(my|his|her|their|our|everyone'?s|everybody'?s|my friends?'?s?'?|[a-z0-9_]+'s)\\s+(left |right )?" + LIMB + "\\b");

    private static List<String> limbs(String word) {
        if (word == null) return List.of();
        return switch (word.replaceAll("s$", "")) {
            case "arm", "hand" -> ARMS;
            case "leg", "feet", "foot" -> LEGS;
            case "head" -> List.of("limb:head");
            default -> List.of(ARMS.getFirst(), ARMS.getLast(), LEGS.getFirst(), LEGS.getLast());
        };
    }

    private static Said limb(String t) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = WHOLE.matcher(t);
        if (m.find() && !NONE.matcher(t).find()) {
            for (int i = 1; i <= 3; i++) out.addAll(limbs(m.group(i)));
            Matcher side = SIDE.matcher(t);
            if (side.find()) return new Said(List.of("limb:" + side.group(1) + (side.group(2).matches("arm|hand") ? "_arm" : "_leg")), true);
            return new Said(List.copyOf(out), true);
        }
        m = SIDE.matcher(t);
        boolean lose = Pattern.compile("\\b" + OFF + "\\b|\\b(?:no|without|lost|missing|didn'?t have|don'?t have)\\b").matcher(t).find();
        if (lose) while (m.find()) out.add("limb:" + m.group(1) + (m.group(2).matches("arm|hand") ? "_arm" : "_leg"));
        if (!out.isEmpty()) return new Said(List.copyOf(out), false);
        if ((m = NONE.matcher(t)).find() || (m = FELL.matcher(t)).find()) {
            for (int i = 1; i <= 2; i++) {
                String w = m.group(i);
                // "My arm fell off" is one arm.
                if (w != null && w.matches("arm|leg|hand|foot|limb")) out.add(limbs(w).getFirst());
                else out.addAll(limbs(w));
            }
            return new Said(List.copyOf(out), false);
        }
        if ((m = CUT.matcher(t)).find()) return new Said(m.group(3).matches("arm|leg|hand|foot|limb") ? List.of(limbs(m.group(3)).getFirst()) : limbs(m.group(3)), false);
        // One you can't use is as good as gone.
        if ((m = Pattern.compile("\\b(?:had|have|has|got|with) (?:an? |two |both |only )?(?:broken|missing) " + LIMB + "\\b|\\b(?:broke) (?:my|his|her|their|an?) " + LIMB + "\\b").matcher(t)).find()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            return new Said(w.matches("arm|leg|hand|foot|limb") ? List.of(limbs(w).getFirst()) : limbs(w), false);
        }
        if ((m = LESS.matcher(t)).find()) return new Said(limbs(switch (m.group(1).substring(0, 3)) {
            case "arm" -> "arm";
            case "leg" -> "leg";
            case "hea", "dec", "beh" -> "head";
            default -> "limbs";
        }), false);
        if ((m = ONE.matcher(t)).find()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : "arm";
            return new Said(List.of(limbs(w).getFirst()), false);
        }
        return null;
    }

    /** What the wish names, or null when it's about something else. */
    public static Said in(String text) {
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\s+", " ").trim();
        Said limb = limb(t);
        if (limb != null) return limb;
        Matcher able = ABLE.matcher(t);
        if (able.find()) return new Said(List.of("disabilities:" + switch (able.group(1)) {
            case "see" -> "blind";
            case "hear" -> "deaf";
            case "read" -> "dyslexia";
            case "sleep" -> "insomnia";
            default -> "mute";
        }), true);
        List<String> out = new ArrayList<>();
        String left = t;
        int first = Integer.MAX_VALUE;
        for (var n : NAMES.entrySet()) {
            Matcher m = n.getValue().matcher(left);
            if (!m.find()) continue;
            first = Math.min(first, m.start());
            out.add(n.getKey());
            // Same length, so everything else stays where it was.
            left = left.substring(0, m.start()) + "#".repeat(m.end() - m.start()) + left.substring(m.end());
        }
        if (out.isEmpty()) {
            Matcher m = SOME.matcher(t);
            // Nothing named, so everything.
            if (!m.find()) return WELL.matcher(t).find() ? new Said(List.of("all"), true) : null;
            String what = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : "phobia";
            String mod = what.startsWith("disab") || what.startsWith("handi") ? "disabilities" : what.startsWith("phob") || what.startsWith("fear") ? "phobias" : "diseases";
            boolean every = m.group(4) != null || m.group(1) != null && m.group(1).matches("(every|all).*");
            first = m.start();
            out.add(every ? mod + ":*" : mod + ":?");
        }
        boolean cure = AGAINST.matcher(t.substring(0, first)).find() || OVER.matcher(left).find();
        return new Said(out, cure);
    }

    /** The rules for having these: "ill disabilities:blind", "limb left_arm". */
    static List<String> rules(List<String> ids, String who, String text) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            if (id.endsWith(":*")) {
                for (String i : all()) if (i.startsWith(id.substring(0, id.length() - 1)) && !i.matches("disabilities:amputated_.*")) out.add("always " + who + " ill " + i);
            } else if (id.endsWith(":?")) {
                List<String> from = all().stream().filter(i -> i.startsWith(id.substring(0, id.length() - 1)) && !i.matches("disabilities:amputated_.*")).toList();
                // The same wish always has to come to the same thing, so the price can talk about it.
                out.add("always " + who + " ill " + from.get(Math.floorMod(text.hashCode() + from.size() * 31, from.size())));
            } else {
                out.add("always " + who + (isLimb(id) ? " limb " + name(id) : " ill " + id));
            }
        }
        return out;
    }

    /** Everything this player could be cured of, out of what the wish named. */
    static List<String> curable(ServerPlayerEntity p, List<String> ids) {
        List<String> from = new ArrayList<>(ids);
        if (ids.contains("all")) from = new ArrayList<>(all());
        for (String id : ids) if (id.endsWith(":*") || id.endsWith(":?")) from.addAll(all().stream().filter(i -> i.startsWith(id.substring(0, id.length() - 1))).toList());
        from.removeIf(id -> id.equals("all") || id.contains("*") || id.contains("?") || !has(p, id));
        return from;
    }

    static List<String> limbNames() {
        return Arrays.stream(Limb.values()).map(l -> "limb:" + l.id).toList();
    }
}
