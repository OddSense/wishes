package com.studiobing.wishes;

import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Makes a wish come true, then makes it hurt. */
public final class Granter {
    /** Long enough to enjoy the wish before the finger curls. */
    private static final int BEFORE_TWIST = 70;

    private Granter() {}

    /** The mob a wish is about, or null. */
    public static String mob(Wish w) {
        return switch (w.kind()) {
            case "change_mob" -> {
                // Whichever was said first is the one that changes: "cows were pigs" is about cows.
                if (Things.mob(w.thing()) != null && !w.rules().isEmpty()) yield Things.mob(w.thing());
                List<String> all = Things.mobsIn(w.text());
                yield all.isEmpty() ? w.says("mob", "animal", "monster") ? "all" : Things.mob(w.thing()) : all.getFirst();
            }
            case "get_animal", "remove_mob", "become_mob", "kill_boss", "mobs_friendly", "spawn_mob", "infest" -> {
                String m = Things.mob(w.thing());
                if (m == null) m = Things.mobIn(w.text());
                if (m == null) m = Things.mob(w.closest());
                if (m == null && w.kind().equals("kill_boss")) m = "ender_dragon";
                if (m == null && w.kind().equals("get_animal")) m = "wolf";
                if (m == null && w.kind().equals("become_mob")) m = "chicken";
                yield m;
            }
            default -> null;
        };
    }

    /** The block a wish is about, or null. */
    public static String block(Wish w) {
        if (!w.kind().equals("change_block") && !w.kind().equals("remove_block")) return null;
        List<String> all = Things.blocks(w);
        if (!all.isEmpty()) return all.getFirst();
        String b = Things.block(w.thing());
        if (b == null) b = Things.blockIn(w.text());
        return b != null ? b : Things.block(w.closest());
    }

    private static final java.util.regex.Pattern HOME = java.util.regex.Pattern.compile("\\b(my bed|where i sleep|my stuff|where i live)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern CRYSTAL = java.util.regex.Pattern.compile("\\bend(er)?[ _]?crystals?\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Where a wish wants to go or look: a place, a mob, "end_crystal", "friend", or null. */
    static String place(Wish w) {
        if (!w.kind().equals("teleport")) return Things.place(w.text());
        String mob = Things.mobIn(w.text());
        // These say more than the "in the End" that often comes with them.
        if (CRYSTAL.matcher(w.text()).find()) return "end_crystal";
        if ("ender_dragon".equals(mob)) return mob;
        String place = Things.place(w.text());
        if (place != null) return place;
        if (HOME.matcher(w.text()).find()) return "home";
        if (mob != null) return mob;
        if (w.thing().equals("friend") || w.says("my friend", "my friends", "everyone else", "the others")) return "friend";
        // Spelled wrong, but the AI knew.
        place = Things.place(w.thing());
        return place != null ? place : Things.place(w.closest());
    }

    /** What a mob should become, from how it was described: "always E mob_size cod x4". Empty if nothing fits. */
    static List<String> change(String mob, String text, Wish w) {
        List<String> out = new ArrayList<>();
        if (w.says("giant", "huge", "big", "bigger", "massive", "large", "larger", "enormous", "gigantic", "tall", "taller", "size of")) out.add("always E mob_size " + mob + " x4");
        else if (w.says("tiny", "small", "smaller", "little", "mini", "short", "shorter")) out.add("always E mob_size " + mob + " x0.35");
        if (w.says("fast", "faster", "quick", "quicker", "speedy")) out.add("always E mob_speed " + mob + " x2");
        else if (w.says("slow", "slower")) out.add("always E mob_speed " + mob + " x0.4");
        if (w.says("invisible")) out.add("always E mob_invisible " + mob);
        if (w.says("explode", "exploded", "exploding", "explosive", "blow up", "blew up")) out.add("always E mob_explodes " + mob);
        if (!w.isAgainst() && w.says("angry", "evil", "hostile", "mad", "mean", "aggressive", "attack", "attacked", "dangerous", "violent", "hated us", "hated me", "hated everyone")) out.add("always E mob_hostile " + mob);
        if (w.says("immortal", "invincible", "unkillable", "never died", "couldn't die", "couldnt die")) out.add("always E mob_immortal " + mob);
        else if (w.says("strong", "stronger", "tough", "tougher", "harder", "more health", "more hearts")) out.add("always E mob_health " + mob + " x4");
        else if (w.says("weak", "weaker", "easy", "easier", "one hit", "died faster")) out.add("always E mob_weak " + mob);
        if (w.says("stole", "steal", "stealing", "thieves")) out.add("always E mob_steals " + mob);
        if (!w.isAgainst() && w.says("follow", "followed", "following")) out.add("always W mob_follows " + mob);
        if (w.says("rained", "fell from the sky", "raining", "rain")) {
            out.add("now E raining " + mob + " x12");
            out.add("minute E raining " + mob + " x6");
        }
        List<String> all = Things.mobsIn(text);
        if (out.isEmpty() && all.size() > 1 && all.getFirst().equals(mob) && !w.isAgainst()) out.add("always E mob_becomes " + mob + ">" + all.get(1));
        return out;
    }

    /** "A warden spawned" is one warden. "Wardens spawned" is a crowd. */
    private static boolean one(String text, String mob) {
        String t = text.toLowerCase(java.util.Locale.ROOT);
        return t.matches(".*\\b(a|an|one|the)\\b.*") && !t.contains(Things.plural(mob)) && !t.matches(".*\\b(bunch|lot|army|horde|swarm|ton|crowd|herd|pack)\\b.*");
    }

    private static final java.util.Set<String> ALWAYS_STRONG = java.util.Set.of("never_die", "more_health", "never_hungry", "fly", "strong", "mine_fast", "lucky", "easier", "tools_never_break", "get_xp", "more_storage", "get_effect", "get_attribute");

    /** Wishes worth so much that the wisher has to pay for them personally, not only their friends. */
    public static boolean isStrong(Wish w) {
        return ALWAYS_STRONG.contains(w.kind()) || w.kind().equals("change_drops") && Things.valuable(Things.get(w.thing())) || w.kind().equals("get_item") && Gear.isSpecial(w.text()) || w.kind().equals("get_item") && w.says("infinite", "unlimited", "endless") || w.kind().equals("get_item") && Things.stacks(w).stream().anyMatch(s -> Things.valuable(s.getItem()))
                || w.kind().equals("mobs_friendly") && mob(w) == null
                || w.kind().equals("spawn_thing") && !Things.isSpecial(w.thing()) && Things.stacks(w).stream().anyMatch(s -> Things.valuable(s.getItem()))
                || w.kind().equals("change_block") && Things.blocks(w).size() > 1 && Things.valuable(Things.get(Things.one(Things.blocks(w).get(1))));
    }

    /** Old effects a wish has to end before it can come true: nobody gets rain and no rain at once. */
    private static final java.util.Map<String, java.util.Set<String>> ENDS = java.util.Map.ofEntries(
            java.util.Map.entry("no_rain", java.util.Set.of("raining_now", "thunder", "raining")), java.util.Map.entry("rain", java.util.Set.of("clear")),
            java.util.Map.entry("always_day", java.util.Set.of("time_night")), java.util.Map.entry("always_night", java.util.Set.of("time_day")),
            java.util.Map.entry("bigger", java.util.Set.of("size", "grow", "shrink")), java.util.Map.entry("smaller", java.util.Set.of("size", "grow", "shrink")),
            java.util.Map.entry("never_hungry", java.util.Set.of("hungry", "cant_eat", "only_eat")), java.util.Map.entry("mobs_friendly", java.util.Set.of("hunted", "coveted")),
            java.util.Map.entry("more_health", java.util.Set.of("hearts")), java.util.Map.entry("fast", java.util.Set.of("speed")), java.util.Map.entry("see_dark", java.util.Set.of("blind_dark", "blind_day")),
            java.util.Map.entry("fireproof", java.util.Set.of("sun_burns", "ground_hurts")), java.util.Map.entry("breathe_water", java.util.Set.of("water_burns", "fish")),
            java.util.Map.entry("tools_never_break", java.util.Set.of("fragile_tools")), java.util.Map.entry("lucky", java.util.Set.of("drops_only", "drops_none")),
            java.util.Map.entry("strong", java.util.Set.of("damage")), java.util.Map.entry("become_mob", java.util.Set.of("disguise")), java.util.Map.entry("new_look", java.util.Set.of("disguise")), java.util.Map.entry("jump_high", java.util.Set.of("jump")));

    static java.util.Set<String> ends(Wish w) {
        // "I wish I could get wood" while every block drops something else.
        if (w.kind().equals("get_item") && w.says("could get", "could mine", "could have", "could find")) return java.util.Set.of("drops_only", "drops_none", "item_becomes");
        return ENDS.getOrDefault(w.kind(), java.util.Set.of());
    }

    /** How many mobs or falling things were asked for. No limit: {@link Owed} brings them all, a crowd at a time. */
    private static long count(Wish w, long otherwise) {
        long n = Numbers.wanted(w, 64);
        return n > 0 ? n : n < 0 ? 1000000 : otherwise;
    }

    /** The rules that give the player exactly what they asked for. */
    public static List<String> grant(Wish w) {
        if (!w.rules().isEmpty()) return w.rules();
        // "We" and "everyone" wishes come true for everyone.
        String me = switch (w.who()) {
            case "us", "everyone" -> "E";
            case "friends" -> "F";
            case "another_player" -> "T";
            default -> "W";
        };
        String mob = mob(w), block = block(w), place = place(w);
        List<String> out = new ArrayList<>();
        switch (w.kind()) {
            case "get_item" -> { if (!Things.stacks(w).isEmpty()) out.add("now " + me + " give_wish"); }
            case "get_animal" -> out.add("now " + me + " spawn_pet " + mob + " x" + count(w, 1));
            case "spawn_mob" -> out.add("now " + me + " horde " + mob + (w.height() > 0 ? ">" + w.height() : "") + " x" + count(w, one(w.text(), mob) ? 1 : 12));
            case "spawn_thing" -> {
                String drop = w.thing().replace(' ', '_');
                boolean special = Things.isSpecial(drop);
                if (!special && Things.stacks(w).isEmpty()) break;
                if (!special) drop = "wish";
                int high = w.height() > 0 ? w.height() : drop.equals("tnt") ? 0 : 20;
                out.add("now " + me + " pour " + drop + ">" + high + " x" + count(w, special ? 10 : 32));
            }
            case "change_mob" -> { if (mob != null) out.addAll(change(mob, w.text(), w)); }
            case "change_block" -> {
                List<String> b = Things.blocks(w);
                if (b.size() > 1) out.add("always E block_becomes " + b.get(0) + ">" + Things.one(b.get(1)));
            }
            case "hurt_me" -> {
                if (Wish.DIED.matcher(w.rest()).find()) out.add("now " + me + " kill");
                else if (w.says("lightning", "struck", "thunder")) out.add("now " + me + " lightning");
                else if (w.says("fire", "burned", "burnt", "burn", "burning")) out.add("now " + me + " ignite x8");
                else if (w.says("anvil", "crushed", "squashed")) out.add("now " + me + " anvil");
                else if (w.says("launched", "thrown", "flung", "sky")) out.add("now " + me + " launch x3");
                else if (w.says("hit", "hurt", "punched", "slapped", "damage")) out.add("now " + me + " hurt x8");
                else out.add("now " + me + " explode x4");
            }
            case "get_building" -> out.add("now W build house");
            case "get_xp" -> out.add("now " + me + " xp x" + Math.max(1, Math.min(1000000, w.amount() <= 0 ? 30 : w.amount())));
            case "remove_mob" -> out.add("always E mob_gone " + mob);
            case "remove_item" -> {
                String item = Things.item(w.closest());
                if (item == null) item = Things.item(w.thing());
                // A block is gone from the world with its own wish. Only things that are nothing but items go here.
                if (item != null && Things.block(item) == null) out.add("always E item_gone " + item);
            }
            // "The air was gone" would turn air into air.
            case "remove_block" -> { if (block != null && !block.equals(Things.AIR)) out.add("always E block_becomes " + block + (w.says("break", "broke", "broken", "explode", "exploded", "shatter") ? ">broken" : ">air")); }
            case "remove_place" -> { if (place != null && (place.startsWith("the_") || Structures.all().contains(place))) out.add("always E " + (place.startsWith("the_") ? "place_gone " : "structure_gone ") + place); }
            case "player_dies" -> {
                if (w.says("explode", "exploded", "blew up", "blow up")) out.add("now " + (w.who().equals("friends") ? "F" : "T") + " explode x3");
                out.add("now " + (w.who().equals("everyone") || w.who().equals("friends") || w.says("everyone", "everybody", "all") ? "F" : "T") + " kill");
            }
            case "kill_boss" -> {
                // "I wish the dragon died" means now. "I wish we could beat it" still wants the fight.
                if (w.says("died", "dead", "killed", "slain", "gone", "disappeared", "beat the game", "exist", "existed") && !w.says("could", "would")) out.add("always E mob_slain " + mob);
                out.add("always E mob_weak " + mob);
            }
            case "never_die" -> out.add("always " + me + " immortal");
            case "more_health" -> out.add("always " + me + " hearts x3");
            case "never_hungry" -> out.add("always " + me + " no_hunger");
            case "fly" -> out.add("always " + me + " fly");
            case "no_fall_damage" -> out.add("always " + me + " no_fall");
            case "breathe_water" -> out.add("always " + me + " gills");
            case "fireproof" -> out.add("always " + me + " fireproof");
            case "fast" -> out.add("always " + me + " speed x2.2");
            case "strong" -> out.add("always " + me + " damage x10");
            case "mine_fast" -> out.add("always " + me + " mining x6");
            case "jump_high" -> { out.add("always " + me + " jump x2.2"); out.add("always " + me + " falldmg x0.5"); }
            case "bigger" -> out.add("always " + me + " size x1.8");
            case "smaller" -> out.add("always " + me + " size x0.4");
            case "invisible" -> out.add("always " + me + " invisible");
            case "see_dark" -> out.add("always " + me + " night_vision");
            case "lucky" -> out.add("always " + me + " double_drops");
            case "always_day" -> out.add("always E time_day");
            case "always_night" -> out.add("always E time_night");
            case "no_rain" -> out.add("always E clear");
            case "rain" -> out.add("always E " + (w.says("thunder", "storm", "storming", "stormy", "lightning") ? "thunder" : "raining_now"));
            case "mobs_friendly" -> out.add("always " + me + " mobs_ignore " + (mob == null ? "all" : mob));
            case "friends_behave" -> {
                boolean steal = w.says("steal", "stealing", "take", "taking", "chest", "stuff"), hit = w.says("hit", "hitting", "kill", "killing", "attack", "attacking", "punch", "punching");
                boolean talk = w.says("talk", "talking", "yell", "yelling", "shut up", "quiet", "scream", "screaming");
                // "Tyler would shut up" is about Tyler and nobody else.
                String they = w.who().equals("another_player") && Names.isAboutSomebody(w.text()) ? "T" : "F";
                if (steal) out.add("always " + they + " no_containers");
                if (talk) out.add("always " + they + " muted");
                // "I wish my mom would let me stay up" isn't about anybody in this game.
                boolean here = (w.who().equals("friends") || w.who().equals("another_player")) && !w.says("my mom", "my mum", "my dad", "my parents", "my teacher", "my boss", "my school");
                if (hit || here && !steal && !talk) out.add("always " + they + " no_pvp");
            }
            case "teleport" -> { if (place != null) out.add("now " + me + " go " + place); }
            case "find" -> {
                String ore = Things.item(w.thing());
                if (ore == null) ore = Things.itemIn(w.text());
                // Nothing named, nothing found. It used to hand out a compass to the next village instead.
                if (place != null || ore != null) out.add("now W find " + (place != null ? place : ore));
            }
            case "more_storage" -> out.add("now " + me + " give shulker_box x3");
            case "keep_items" -> out.add("always " + me + " keep_items");
            case "tools_never_break" -> out.add("always " + me + " unbreakable");
            case "easier" -> out.add("always " + me + " damage_taken x0.4");
            case "become_mob" -> out.add("always " + me + " disguise " + mob);
            case "love" -> { for (String a : List.of("cow", "pig", "sheep", "chicken", "wolf", "cat", "villager")) out.add("always W mob_follows " + a); }
            default -> { }
        }
        return out;
    }

    private static final java.util.regex.Pattern MOVES = java.util.regex.Pattern.compile("^(?:my friend )?" + Names.SOMEBODY + " (?:was|were|is|would be|could be|got|gets|went|goes|ended up|teleported|appeared|came|fell|landed|lived|spawned|respawned)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);
    /** Right after the name: "Tyler was in love with me" isn't about where Tyler is. */
    private static final java.util.regex.Pattern TO_ME = java.util.regex.Pattern.compile("^(?:my friend )?" + Names.SOMEBODY + " (?:was|were|is|would be|could be|got|went|came|teleported|appeared|spawned)(?: (?:right|always|just|teleported|back|instantly|suddenly))* (?:(?:next to|with|near|beside|by|close to|in front of|behind|on top of|to) (?:me|us)|(?:right )?here|at my (?:side|house|base))\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * "I wish Tyler was in the Nether" moves Tyler, and "Tyler was next to me" brings Tyler over. The AI often says it's
     * about the wisher, and then the wrong player moved. Null for anything else.
     */
    static String moved(Wish w) {
        if (!w.rules().isEmpty()) return null;
        String plain = w.said() != null ? w.said().plain() : w.text();
        String rest = new Wish(plain, "", "", "", 0, "me", List.of()).rest();
        if (!MOVES.matcher(rest).find()) return null;
        if (TO_ME.matcher(rest).find() && java.util.Set.of("teleport", "friends_behave", "love", "something_else").contains(w.kind())) return "now T go wisher";
        if (!w.kind().equals("teleport")) return null;
        String to = place(w);
        return to == null || to.equals("friend") ? null : "now T go " + to;
    }

    /** Runs on the server thread once the wish has been read. */
    public static void fulfil(MinecraftServer server, UUID wisherId, Wish said) {
        ServerPlayerEntity wisher = server.getPlayerManager().getPlayer(wisherId);
        if (wisher == null) return;
        WishState state = WishState.of(server);
        List<ServerPlayerEntity> friends = new ArrayList<>(server.getPlayerManager().getPlayerList());
        friends.remove(wisher);
        List<ServerPlayerEntity> all = said.said() == null ? List.of() : said.said().players().stream().map(n -> server.getPlayerManager().getPlayer(n)).filter(java.util.Objects::nonNull).toList();
        ServerPlayerEntity named = all.stream().filter(p -> p != wisher).findFirst().orElse(null);
        Wish read = said;
        // A name nobody here has. With only one other player it can't be anybody else.
        if (named == null && friends.size() > 1 && said.who().equals("another_player") && Names.isAboutSomebody(said.text())) {
            wisher.sendMessage(Text.literal("Player not found"), true);
            return;
        }
        // "This biome" is wherever they're standing.
        if (read.rules().equals(List.of("always E biome_gone here"))) read = read.with(List.of("always E biome_gone " + Biomes.id(wisher.getEntityWorld().getBiome(wisher.getBlockPos()))));

        // So is "this block", if they aren't looking at one.
        if (read.rules().size() == 1 && read.rules().getFirst().matches(".* infested \\S+>@\\w+")) read = read.with(List.of(read.rules().getFirst().replaceFirst("@\\w+$", Infest.spot(wisher, read.rules().getFirst().endsWith("@look")))));

        String moved = moved(read);
        if (moved != null && named != null) read = new Wish(read.text(), "teleport", read.thing(), read.closest(), 0, "another_player", read.finePrint(), List.of(moved), read.said());

        boolean exact = !read.rules().isEmpty();
        List<Integer> back = exact ? List.of() : Undo.wanted(state, read);
        // Only "a man": a tall one is a wish of its own.
        if (read.rules().size() == 1 && read.rules().getFirst().endsWith(" look man")) {
            java.util.Set<UUID> them = touched(server, read.rules(), wisherId, all, named != null ? named : friends.isEmpty() ? wisher : friends.getFirst());
            List<Rule> theirs = server.getPlayerManager().getPlayerList().stream().filter(p -> them.contains(p.getUuid())).flatMap(p -> Look.changes(p).stream()).distinct().toList();
            if (theirs.isEmpty()) {
                wisher.sendMessage(Text.literal("Nothing to undo"), true);
                return;
            }
            // The wishes that did it go, price and all, unless they're still about somebody else: then only these change back.
            String who = read.rules().getFirst().split(" ")[1];
            java.util.Set<String> targets = new java.util.HashSet<>(them.stream().map(UUID::toString).toList());
            if (who.equals("F")) targets.add("not:" + wisherId);
            if (who.equals("E") || Look.isOnlyFor(state.rules, theirs, targets)) back = theirs.stream().map(r -> Rules.base(r.wish())).distinct().toList();
        }
        if (read.kind().equals("cure") && !curable(server, read, wisherId, named)) {
            // Not an illness, so maybe something the mod did: blindness in the dark, for one.
            back = Undo.wanted(state, new Wish(read.text(), "something_else", "", "", 0, read.who(), read.finePrint()).naming(read.said()));
            if (back.isEmpty()) {
                wisher.sendMessage(Text.literal("Nothing to cure"), true);
                return;
            }
        }
        // "I wish I was next to Tyler": only the server knows that Tyler is somebody.
        boolean toFriend = !exact && read.kind().equals("teleport") && named != null;
        Wish wish = back.isEmpty() ? toFriend ? new Wish(read.text(), "teleport", "friend", "", 0, read.who(), read.finePrint()).naming(read.said()) : read : new Wish(read.text(), "undo", "", "", 0, "me", read.finePrint()).naming(read.said());
        if (back.isEmpty() && Undo.isUndo(wish)) {
            wisher.sendMessage(Text.literal("Nothing to undo"), true);
            return;
        }

        ServerPlayerEntity friend = named != null ? named : friends.isEmpty() ? null : friends.get(wisher.getRandom().nextInt(friends.size()));
        if (back.isEmpty() && grant(wish).isEmpty() && !wish.kind().equals("more_wishes")) {
            // Better no wish than a wrong one.
            if (Wish.isIn(wish.text())) wisher.sendMessage(Text.literal("Wish not understood"), true);
            return;
        }
        if (friend == null && ("friend".equals(place(wish)) && !exact || wish.who().equals("another_player") || wish.who().equals("friends")) && !wish.kind().equals("player_dies") && !Undo.isUndo(wish)) {
            wisher.sendMessage(Text.literal("Nobody else is here"), true);
            return;
        }
        // Dragon mode: nothing that skips the way to the End, or the fight.
        String skips = back.isEmpty() && Dragon.on() ? Dragon.refused(wish, grant(wish)) : null;
        if (skips != null) {
            Wishes.LOG.info("{} wished \"{}\" ({}), refused in dragon mode: {}", wisher.getGameProfile().name(), wish.words(), wish.kind(), skips);
            wisher.sendMessage(Text.literal("Can't wish for that"), true);
            return;
        }
        int id = state.next++, price = id | Rules.PRICE;
        // Wishing someone dead with nobody else around still kills someone.
        ServerPlayerEntity victim = friend == null ? wisher : friend;
        java.util.function.UnaryOperator<String> who = w -> switch (w) {
            case "W" -> wisherId.toString();
            case "F" -> "not:" + wisherId;
            case "R" -> victim.getUuidAsString();
            case "T" -> victim.getUuidAsString();
            default -> "all";
        };

        Twists.Scene scene = new Twists.Scene(wish, wisher.getGameProfile().name(), victim.getGameProfile().name(), friend != null, wish.kind().equals("player_dies"));
        // Nothing costs nothing, and neither does anything else while the downsides are off.
        Twists.Twist twist = state.downsides && !wish.kind().equals("nothing") ? Twists.pick(scene, state.used, wisher.getRandom()) : null;
        if (twist != null) {
            state.used.add(twist.key());
            state.used.add(twist.key() + twist.rules());
        }
        state.wishes.add(new WishState.Past(id, scene.me(), wish.words(), twist == null ? "" : twist.line(), wish.kind(), false));
        Wishes.LOG.info("{} wished \"{}\" ({}) and got: {} for {} {}", scene.me(), wish.words(), wish.kind(), back.isEmpty() ? grant(wish) : back, twist == null ? "nothing" : twist.line(), twist == null ? "" : twist.rules());

        List<Rule> taken = back.isEmpty() ? List.of() : Undo.undo(server, state, back);
        java.util.Set<String> ends = ends(wish);
        if (!ends.isEmpty()) {
            java.util.Set<UUID> lucky = touched(server, grant(wish), wisherId, all, victim);
            List<Rule> over = state.rules.stream().filter(r -> ends.contains(r.act()) && lucky.stream().anyMatch(r::hits)).toList();
            state.rules.removeAll(over);
            if (ends.contains("size")) state.grown.keySet().removeIf(k -> lucky.stream().anyMatch(u -> k.startsWith(u.toString())));
            Undo.cleanUp(server, over);
        }
        // Now, not after the wish: only a wish that counts may change anything.
        Rules.changed(server, state);
        if (twist != null && twist.flags().contains("before")) apply(server, state, price, twist.rules(), who, wisher, wish, taken);
        // A price that comes instead of the wish hides it. Without the price the wish is still there.
        // "Toxin and Sam were pigs": the same for each of them.
        for (int i = 0; i < Math.max(1, all.size()); i++) {
            String each = all.isEmpty() ? victim.getUuidAsString() : all.get(i).getUuidAsString();
            boolean again = i > 0;
            apply(server, state, id, grant(wish).stream().filter(r -> !again || r.split(" ")[1].equals("T")).toList(), w -> w.equals("T") ? each : who.apply(w), wisher, wish, taken);
        }
        // The dragon's share, kept even while dragon mode is off, so every wish counts once it's on.
        List<Rule> share = back.isEmpty() && !wish.kind().equals("nothing") ? Dragon.share(id, wish, grant(wish)) : List.of();
        state.rules.addAll(share);
        Rules.changed(server, state);

        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(5, 30, 10));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal("Granted").formatted(Formatting.GOLD)));
            p.networkHandler.sendPacket(new TitleS2CPacket(Text.empty()));
            p.getEntityWorld().playSound(null, p.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1, 0.6F);
        }
        if (Dragon.on() && !share.isEmpty()) Dragon.tell(server, share);
        if (twist == null) return;
        Wishes.later(Rules.ticks(server, BEFORE_TWIST), () -> {
            // Somebody else wished it away before the finger even curled.
            if (!Rules.live(price)) return;
            if (!twist.flags().contains("before")) apply(server, state, price, twist.rules(), who, server.getPlayerManager().getPlayer(wisherId), wish, taken);
            Rules.changed(server, state);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                // A finger curling: bone, slowed right down.
                p.getEntityWorld().playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BONE_BLOCK_BREAK, SoundCategory.PLAYERS, 1.5F, 0.5F);
                p.getEntityWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_TURTLE_EGG_CRACK, SoundCategory.PLAYERS, 1.5F, 0.5F);
            }
            server.getPlayerManager().broadcast(Text.literal(twist.line()).formatted(Formatting.DARK_RED, Formatting.ITALIC), false);
        });
    }

    /** Whoever these rules are for, which isn't always whoever made the wish. */
    private static java.util.Set<UUID> touched(MinecraftServer server, List<String> rules, UUID wisher, List<ServerPlayerEntity> named, ServerPlayerEntity victim) {
        java.util.Set<UUID> all = new java.util.HashSet<>();
        for (String rule : rules) {
            String who = rule.split(" ")[1];
            if (who.equals("T")) {
                if (named.isEmpty()) all.add(victim.getUuid());
                else named.forEach(p -> all.add(p.getUuid()));
            } else for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
                if (who.equals("E") || who.equals("W") == p.getUuid().equals(wisher)) all.add(p.getUuid());
        }
        return all;
    }

    /** Whether anyone this wish wants cured has what it names. */
    private static boolean curable(MinecraftServer server, Wish wish, UUID wisher, ServerPlayerEntity named) {
        for (String rule : wish.rules()) {
            String[] w = rule.split(" ");
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                boolean meant = switch (w[1]) {
                    case "W" -> p.getUuid().equals(wisher);
                    case "F" -> !p.getUuid().equals(wisher);
                    case "T" -> p == named;
                    default -> true;
                };
                if (meant && Happenings.canCure(p, w[3])) return true;
            }
        }
        return false;
    }

    private static void apply(MinecraftServer server, WishState state, int id, List<String> rules, java.util.function.UnaryOperator<String> who,
                              ServerPlayerEntity wisher, Wish wish, List<Rule> taken) {
        for (String text : rules) {
            Rule rule = Rule.parse(id, text, who);
            if (rule.act().equals("copy")) {
                // The wisher gets the same thing they wished on somebody else.
                String self = who.apply("W");
                for (String g : grant(wish)) {
                    Rule same = Rule.parse(id, g, w -> self);
                    if (!same.when().equals("now")) state.rules.add(same);
                    else if (wisher != null) Happenings.run(same, wisher, wisher, wish, null);
                }
            } else if (rule.act().equals("also")) {
                // The same change for another kind of mob.
                for (String g : grant(wish)) {
                    Rule same = Rule.parse(id, g, who);
                    if (same.when().equals("always") && !same.into().equals(rule.thing())) state.rules.add(new Rule(id, "always", same.target(), same.act(), rule.thing(), same.into(), same.amount()));
                }
            } else if (rule.act().equals("pass_on")) {
                // What the undone wish did to a player lands on someone else. What it did to the world is simply over.
                for (Rule r : taken) if (!isWorld(r)) state.rules.add(new Rule(id, r.when(), rule.target(), r.act(), r.thing(), r.into(), r.amount()));
            } else if (!rule.when().equals("now")) {
                if (rule.act().equals("world_spawn") && rule.thing().equals("here")) {
                    if (wisher == null) continue;
                    net.minecraft.util.math.BlockPos at = wisher.getBlockPos();
                    rule = new Rule(id, rule.when(), rule.target(), rule.act(), "at:" + at.getX() + "," + at.getY() + "," + at.getZ(), wisher.getEntityWorld().getRegistryKey().getValue().toString(), rule.amount());
                }
                boolean mobs = rule.act().startsWith("mob_") || rule.act().equals("mobs_ignore");
                for (String relative : mobs ? Things.family(rule.thing(), wish.text()) : List.of(rule.thing()))
                    state.rules.add(new Rule(id, rule.when(), rule.target(), rule.act(), relative, rule.into(), rule.amount()));
            } else {
                for (ServerPlayerEntity p : List.copyOf(server.getPlayerManager().getPlayerList())) {
                    if (rule.hits(p.getUuid())) Happenings.run(rule, p, wisher, wish, null);
                }
            }
        }
    }

    private static final java.util.Set<String> WORLD = java.util.Set.of("block_becomes", "time_day", "time_night", "clear", "raining_now", "thunder", "place_gone", "structure_gone", "biome_gone", "tick_rate", "tick_freeze", "random_ticks", "infested", "block_drops");

    /** Whether a rule changes the world rather than a player. */
    static boolean isWorld(Rule r) {
        return r.act().startsWith("mob_") || Dragon.isDragon(r) || WORLD.contains(r.act());
    }
}
