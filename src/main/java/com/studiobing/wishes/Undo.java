package com.studiobing.wishes;

import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Wishing things back. Nobody says "undo wish 3": they say "I wish not everything was diamond" or "I wish I could
 * sleep". So this looks at what is in force right now and works out which wish the words are complaining about.
 */
public final class Undo {
    /** "I wish everything was normal", "I wish I had never wished at all", "undo everything". */
    private static final Pattern ALL = Pattern.compile("\\bnone of (my|our|the|these|those) (\\w+ )?wishes\\b|\\b(my|our|the) wishes (never|hadn'?t|didn'?t) (ever )?(happen|happened|come true|came true)\\b|\\b(everything|every thing|it all|all of (it|this)|the (world|game)|things|life|we|it) (was|were|is|went|would go|could go|could be|would be|goes) (all )?(just )?(back|normal|the way|like it was|like before)\\b"
            + "|\\b(undo|reverse|cancel|forget|take back) (everything|all|every wish)\\b|\\bback to normal\\b"
            + "|\\b(never|hadn'?t|had not|didn'?t|havent|haven't) (ever |even )?(made |make )?(any |a single )?wish(ed|es)?( (at all|anything|for anything|ever))?\\s*[.!]*$"
            + "|\\b(never|hadn'?t|didn'?t) (even )?(found|find|touched|touch|picked up|pick up|got|used|met|had|opened|seen|saw) (this|the|that|a) (\\w+ )?mod\\b"
            + "|\\ball (of )?(my|our|the|these) wishes\\b.*\\b(undone|gone|away|back|never|reversed)\\b", Pattern.CASE_INSENSITIVE);
    // "End" only counts as a verb. The End, end stone and end crystals once undid people's wishes.
    private static final Pattern AGAINST = Pattern.compile("\\b(not|no|never|stop|stops|stopped|stopping|quit|ended|without|undo|undone|reverse|back|again|anymore|normal|rid|fixed|fix|less|"
            + "don'?t|didn'?t|doesn'?t|wasn'?t|weren'?t|isn'?t|aren'?t|wouldn'?t|can'?t|couldn'?t|hadn'?t|haven'?t|won'?t|dont|didnt)\\b|\\b(would|could|will|should|can) (just |finally |please )?end\\b(?! (stone|crystal|rod|portal|cit))", Pattern.CASE_INSENSITIVE);

    /** What players call each effect. */
    private static final Map<String, String> WORDS = Map.ofEntries(
            Map.entry("explode", "explode exploding exploded explosion explosions boom blow blowing"), Map.entry("lightning", "lightning struck strike"),
            Map.entry("launch", "bounce bouncing launch launched launching flung flinging flying"), Map.entry("launch_friends", "bounce launch launched flying"),
            Map.entry("scatter", "teleport teleporting teleported moved"), Map.entry("swap", "swap swapping swapped switching teleport teleporting"),
            Map.entry("summon_to_wisher", "teleport teleporting teleported"), Map.entry("tether", "teleport teleporting stuck follow following leave"),
            Map.entry("grow", "grow growing growth size big huge giant"), Map.entry("shrink", "shrink shrinking size small tiny little"),
            Map.entry("size", "size big huge giant small tiny little tall short"), Map.entry("drop_hand", "drop dropping"),
            Map.entry("take", "stealing taking stolen disappearing losing rent"), Map.entry("rob", "stealing stole robbing"),
            Map.entry("hunted", "chased hunted chasing hunting attacked attacking"), Map.entry("coveted", "chased hunted chasing attacked"),
            Map.entry("spawn", "spawn spawning spawned appearing"), Map.entry("pour", "falling fall raining rain dropping spawning"), Map.entry("trail", "step steps walk walking ground floor"), Map.entry("hurt", "hurt hurting damage pain"), Map.entry("hurt_friend", "hurt hurting damage"),
            Map.entry("lose_xp", "xp levels"), Map.entry("speed", "slow slower speed"), Map.entry("gravity", "gravity heavy"), Map.entry("jump", "jump jumping"),
            Map.entry("hearts", "hearts health"), Map.entry("damage_taken", "damage hurt"), Map.entry("hungry", "hungry hunger"),
            Map.entry("sun_burns", "sun sunlight burning burn"), Map.entry("fire_steps", "fire"), Map.entry("water_burns", "water rain"),
            Map.entry("ground_hurts", "ground floor"), Map.entry("floor_breaks", "floor ground falling breaking"), Map.entry("blind_dark", "blind blindness see"),
            Map.entry("blind_day", "blind blindness see"), Map.entry("invisible", "invisible visible see seen"), Map.entry("glowing", "glow glowing"),
            Map.entry("fish", "breathe air fish"), Map.entry("no_sleep", "sleep sleeping bed"), Map.entry("muted", "talk talking chat speak muted"),
            Map.entry("no_containers", "chest chests open furnace"), Map.entry("cant_eat", "eat eating food"), Map.entry("only_eat", "eat eating food"),
            Map.entry("disguise", "human player person myself"), Map.entry("look", "woman women girl female lady body shape figure myself"), Map.entry("acts_like", "human player person myself"), Map.entry("fragile_tools", "tools breaking break"),
            Map.entry("breaks_used", "doors door breaking break"), Map.entry("drops_only", "drop drops dropping mine mining blocks everything"),
            Map.entry("drops_none", "drop drops dropping mine mining"), Map.entry("item_becomes", "items food"), Map.entry("raining", "rain raining falling"),
            Map.entry("anvil", "anvil anvils falling"), Map.entry("link_damage", "damage sharing shared"), Map.entry("all_wishes", "wish wishes wishing"),
            Map.entry("no_pvp", "hit fight pvp"), Map.entry("mob_size", "size big huge giant small tiny"), Map.entry("mob_hostile", "attack attacking angry evil hostile"),
            Map.entry("mob_speed", "fast speed"), Map.entry("mob_explodes", "explode exploding"), Map.entry("mob_invisible", "invisible visible see"),
            Map.entry("mob_immortal", "die kill killed"), Map.entry("mob_follows", "follow following"), Map.entry("mob_steals", "steal stealing"),
            Map.entry("respawn_bigger", "back bigger respawn"), Map.entry("block_becomes", "blocks"), Map.entry("time_night", "night dark"), Map.entry("time_day", "day"),
            Map.entry("raining_now", "rain raining"), Map.entry("thunder", "thunder storm rain raining"), Map.entry("clear", "sunny"), Map.entry("respawn_here", "respawn"),
            Map.entry("effect", "effect effects potion"), Map.entry("mob_effect", "effect effects"), Map.entry("ill", "sick disease healthy cured disabled"), Map.entry("limb", "arm arms leg legs limb limbs head hand hands foot feet"), Map.entry("attribute", "attribute attributes"), Map.entry("mob_attribute", "attribute attributes"),
            Map.entry("biome_gone", "biome biomes hole holes"), Map.entry("structure_gone", "structure structures building buildings"), Map.entry("infested", "infested blocks block spawning spawn"), Map.entry("tick_rate", "tick ticks rate speed slow slower fast faster time game lag lagging"),
            Map.entry("tick_freeze", "time frozen freeze froze stopped stuck move moving"), Map.entry("random_ticks", "tick random crops plants growing grow"), Map.entry("no_wishes", "wish wishes"), Map.entry("game_rule", "rule rules gamerule gamerules"), Map.entry("item_gone", "exist existed back items"), Map.entry("world_spawn", "spawn spawnpoint"), Map.entry("block_drops", "drop drops dropping"), Map.entry("mob_drops", "drop drops dropping"),
            Map.entry("mob_lays", "eggs laying lay"), Map.entry("mob_eggs", "eggs laying lay"), Map.entry("mob_baby", "baby babies small tiny"), Map.entry("mob_grown", "adult adults baby babies"), Map.entry("mob_color", "color colors colored blue red green white"), Map.entry("mob_block", "blocks block"),
            Map.entry("mob_glows", "glow glowing outline"), Map.entry("mob_silent", "silent quiet"), Map.entry("mob_flipped", "upside flipped"), Map.entry("mob_burns", "fire burning"), Map.entry("mob_frozen", "frozen move moving stuck"));
    /** Things the mod forbids. Asking for one of these back needs no "not": "I wish I could sleep" is plain enough. */
    private static final Set<String> FORBIDS = Set.of("no_sleep", "no_containers", "cant_eat", "only_eat", "muted", "disguise", "acts_like", "look");
    private static final Set<String> SMALL = Set.of("the", "and", "wish", "had", "have", "was", "were", "for", "that", "this", "could", "would", "not", "didn't", "didnt", "all", "get", "got",
            "just", "with", "there", "more", "some", "you", "our", "like", "but", "are", "his", "her", "its", "it's", "from", "they", "them", "can", "now", "only", "everything", "every");

    private Undo() {}

    public static boolean isUndo(Wish w) {
        return w.kind().equals("undo") || w.kind().equals("undo_all");
    }

    /** Whether the words themselves want something back, and not only the AI. */
    static boolean isMeant(String text) {
        return ALL.matcher(text).find() || AGAINST.matcher(text).find() || Wish.saysIn(text, "gone", "away", "reversed", "removed", "reset", "over", "regret", "unwish", "restored", "cancelled", "canceled");
    }

    private static Set<String> words(String text) {
        Set<String> out = new HashSet<>();
        for (String w : text.toLowerCase(Locale.ROOT).replace('_', ' ').split("[^a-z0-9']+")) {
            if (w.length() < 3 || SMALL.contains(w)) continue;
            out.add(w);
            if (w.endsWith("s")) out.add(w.substring(0, w.length() - 1));
        }
        return out;
    }

    private static boolean share(Set<String> a, Set<String> b) {
        for (String w : a) if (b.contains(w)) return true;
        return false;
    }

    /** Which wishes this one wants back, newest first; empty if it's a wish of its own. */
    public static List<Integer> wanted(WishState state, Wish wish) {
        List<WishState.Past> on = new ArrayList<>();
        for (WishState.Past p : state.wishes) if (!p.undone() && !p.kind().startsWith("undo") || state.rules.stream().anyMatch(r -> Rules.base(r.wish()) == p.id())) on.addFirst(p);
        if (on.isEmpty()) return List.of();
        if (wish.kind().equals("undo_all") || ALL.matcher(wish.text()).find()) return on.stream().map(WishState.Past::id).toList();

        Set<String> said = words(wish.text());
        said.addAll(words(wish.words()));
        for (String b : Things.blocks(wish)) said.addAll(words(b));
        // "Teleported back home" goes somewhere, it doesn't take anything back.
        boolean going = wish.kind().equals("teleport") && Granter.place(wish) != null;
        boolean against = going ? wish.isAgainst() : AGAINST.matcher(wish.text()).find(), plain = wish.kind().equals("undo");
        // "I wish creepers didn't exist" is about creepers, not about whatever the mod did with them.
        boolean own = wish.kind().startsWith("remove_") && wish.says("exist", "existed", "gone", "disappear", "extinct") || wish.kind().equals("kill_boss") || wish.kind().equals("player_dies");
        WishState.Past best = null;
        int top = 0;
        for (WishState.Past p : on) {
            int score = 0;
            for (Rule r : state.rules) {
                if (Rules.base(r.wish()) != p.id()) continue;
                boolean effect = share(said, new HashSet<>(Arrays.asList(WORDS.getOrDefault(r.act(), "").split(" "))));
                boolean thing = share(said, words(r.thing())) || share(said, words(r.into()));
                boolean loose = wish.kind().equals("something_else") || wish.kind().startsWith("change_") || wish.kind().startsWith("remove_") || wish.kind().equals("get_item") || wish.kind().equals("bigger") || wish.kind().equals("smaller");
                if (plain) score = Math.max(score, (effect ? 3 : 0) + (thing ? 3 : 0));
                else if (own) continue;
                else if (effect && FORBIDS.contains(r.act()) && !wish.kind().equals("always_night") && !wish.kind().equals("always_day")) score = Math.max(score, 4);
                else if (against && effect && thing) score = Math.max(score, 6);
                else if (against && effect) score = Math.max(score, 3);
                else if (against && thing && loose) score = Math.max(score, 3);
            }
            if (plain && share(said, words(p.text()))) score += 2;
            if (score > top) {
                top = score;
                best = p;
            }
        }
        if (best != null) return List.of(best.id());
        return plain ? List.of(on.getFirst().id()) : List.of();
    }

    /** Takes wishes back completely: what they do, what they changed, what they took and what they gave. */
    public static List<Rule> undo(MinecraftServer server, WishState state, List<Integer> wishes) {
        List<Rule> gone = state.rules.stream().filter(r -> wishes.contains(Rules.base(r.wish()))).toList();
        state.rules.removeAll(gone);
        state.wishes.replaceAll(p -> wishes.contains(p.id()) ? new WishState.Past(p.id(), p.player(), p.text(), p.line(), p.kind(), true) : p);
        // Growth from before 0.2.0 was saved without its wish, so any undo clears that too.
        state.grown.keySet().removeIf(k -> !k.contains("#") || wishes.contains(Rules.base(Integer.parseInt(k.substring(k.indexOf('#') + 1)))));
        cleanUp(server, gone);
        Rules.changed(server, state);
        return gone;
    }

    /** What would otherwise linger for a while after its rule is gone. */
    static void cleanUp(MinecraftServer server, List<Rule> gone) {
        if (gone.stream().anyMatch(r -> r.act().equals("raining_now") || r.act().equals("thunder"))) server.getOverworld().setWeather(6000, 0, false, false);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            for (var e : List.of(StatusEffects.INVISIBILITY, StatusEffects.NIGHT_VISION, StatusEffects.GLOWING, StatusEffects.WATER_BREATHING, StatusEffects.FIRE_RESISTANCE, StatusEffects.BLINDNESS)) {
                var now = p.getStatusEffect(e);
                if (now != null && now.isAmbient() && !now.shouldShowIcon()) p.removeStatusEffect(e);
            }
        }
    }
}
