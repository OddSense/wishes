package com.studiobing.wishes;

import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.phase.PhaseType;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Dragon mode: the Ender Dragon gets every wish too, so the greedier the players are, the harder the fight at the end.
 * Every wish makes it a bit stronger and a strong one more so. A wish it can use itself, like more hearts, more damage,
 * speed, size, armor, invisibility or regeneration, it also gets for real. Wishes that would skip the way to the End
 * or the fight itself are refused, because then there would be no game left to beat.
 *
 * <p>The dragon's share is saved as rules of the wish, aimed at "dragon", so undoing a wish takes the dragon's share
 * back too and turning the mode off and on again keeps count. The dragon ignores every other wish about mobs while
 * this is on: "all mobs died" can't be a way around it.
 */
public final class Dragon {
    public static final String TARGET = "dragon";
    /** How much one wish feeds it, and how much a strong one does. */
    private static final double STRONG = 3;
    /** Per point of greed: a fifth more health, a tenth more damage. */
    private static final double HEALTH_PER = 0.2, DAMAGE_PER = 0.1;
    /** Where it tops out, so it stays a fight that can be won. */
    private static final double MAX_HEALTH = 50, MAX_DAMAGE = 20, MAX_SPEED = 2.5, MIN_TAKEN = 0.2, MIN_SIZE = 0.5, MAX_SIZE = 5;

    /** Things that would get players to the End without the trip. */
    static final Set<String> ITEMS = Set.of("ender_pearl", "ender_eye", "blaze_rod", "blaze_powder", "obsidian", "end_portal_frame", "end_portal", "nether_portal",
            "dragon_egg", "blaze_spawn_egg", "enderman_spawn_egg", "ender_dragon_spawn_egg");
    /** Mobs that drop them, and the dragon itself. */
    static final Set<String> MOBS = Set.of("blaze", "enderman", "ender_dragon", "end_crystal");
    /** Places on the way, by every name the readers give them. */
    static final Set<String> PLACES = Set.of("the_nether", "the_end", "end_crystal", "ender_dragon", "stronghold", "fortress", "bastion_remnant", "end_city", "nether_fossil",
            "ruined_portal_nether", "#ruined_portal", "end_portal", "nether_portal", "end_gateway");

    private static double health = 1, dealt = 1, speed = 1, size = 1, taken = 1;
    private static int regen;
    private static boolean hidden;
    /** Ticks it still owes for being fast. */
    private static final Map<UUID, Double> AHEAD = new HashMap<>();

    private Dragon() {}

    public static boolean on() {
        return Rules.dragon();
    }

    /** The dragon, while dragon mode is on: no other wish about mobs touches it. */
    public static boolean exempt(Entity e) {
        return e instanceof EnderDragonEntity && on();
    }

    public static boolean isDragon(Rule r) {
        return r.act().startsWith("dragon_");
    }

    public static void forget() {
        AHEAD.clear();
    }

    // --- Wishes that skip the game ---

    /** Why this wish can't be granted while the dragon is in it, or null if it can. */
    public static String refused(Wish wish, List<String> rules) {
        for (String text : rules) {
            String[] w = text.trim().split("\\s+");
            if (w.length < 3) continue;
            Rule r = Rule.parse(0, text, x -> x);
            String act = r.act(), thing = r.thing(), into = r.into();
            String why = switch (act) {
                case "immortal" -> "immortal";
                case "damage_taken" -> r.amount() <= 0.05 ? "no damage" : null;
                case "effect" -> thing.equals("resistance") && r.amount() >= 5 ? "no damage" : null;
                case "tick_freeze" -> "time stopped";
                case "go", "find", "build", "structure_gone", "place_gone" -> isPlace(thing, into) || ITEMS.contains(thing) ? thing : null;
                case "biome_gone" -> !Biomes.dimension(thing).equals("overworld") ? thing : null;
                case "world_spawn" -> into.equals("the_nether") || into.equals("the_end") || into.endsWith(":the_nether") || into.endsWith(":the_end") ? into : null;
                case "give", "fill", "drops_only" -> ITEMS.contains(thing) ? thing : null;
                case "give_wish" -> allBanned(wish) ? "items" : null;
                case "pour" -> thing.equals("wish") ? allBanned(wish) ? "items" : null : ITEMS.contains(thing) ? thing : null;
                case "horde", "spawn_pet", "spawn", "infested", "raining" -> MOBS.contains(thing) ? thing : null;
                case "mob_becomes" -> MOBS.contains(into) ? into : null;
                case "item_becomes", "block_becomes", "mob_drops", "block_drops", "mob_lays", "mob_block" -> ITEMS.contains(into) ? into : null;
                default -> null;
            };
            // Anything done to the dragon or its crystals. Turning into a dragon is fine: that's a body, not the fight.
            if (why == null && !act.equals("disguise") && (act.startsWith("mob_") || act.equals("mobs_ignore") || act.equals("kill"))
                    && (thing.equals("ender_dragon") || thing.equals("end_crystal"))) why = thing;
            if (why != null) return why;
        }
        return null;
    }

    static boolean isPlace(String place, String in) {
        if (PLACES.contains(place) || MOBS.contains(place) || place.startsWith("ruined_portal")) return true;
        if (place.startsWith("biome:")) return !Biomes.dimension(place.substring(6)).equals("overworld");
        if (place.startsWith("at:") || place.startsWith("by:")) return in.equals("the_nether") || in.equals("the_end");
        return false;
    }

    /** Whether nothing the wish hands over is allowed. With some of it allowed, the rest is simply left out. */
    private static boolean allBanned(Wish wish) {
        if (Belongings.stacks(wish) != null) return false;
        List<ItemStack> all = Things.stacks(wish);
        return !all.isEmpty() && all.stream().allMatch(s -> ITEMS.contains(Traits.id(s)));
    }

    /** What a wish leaves out of what it hands over in dragon mode. */
    public static boolean banned(ItemStack s) {
        return on() && ITEMS.contains(Traits.id(s));
    }

    // --- The dragon's share ---

    /** What the dragon gets out of a wish: a bit of strength always, and whatever of the wish it can use itself. */
    public static List<Rule> share(int id, Wish wish, List<String> rules) {
        List<Rule> out = new ArrayList<>();
        for (String text : rules) {
            if (text.trim().split("\\s+").length < 3) continue;
            Rule r = Rule.parse(id, text, x -> x);
            if (!r.when().equals("always") || !Set.of("W", "F", "E", "T", "R").contains(r.target())) continue;
            double n = r.amount();
            switch (r.act()) {
                case "hearts" -> more(out, id, "dragon_health", n);
                case "damage" -> more(out, id, "dragon_damage", n);
                case "speed" -> more(out, id, "dragon_speed", n);
                case "size" -> { if (n > 0 && n != 1) out.add(rule(id, "dragon_size", n)); }
                case "damage_taken" -> { if (n > 0 && n < 1) out.add(rule(id, "dragon_armor", n)); }
                case "invisible" -> out.add(rule(id, "dragon_invisible", 1));
                case "effect" -> effect(out, id, r.thing(), (int) n);
                case "attribute" -> attribute(out, id, r.thing(), r.into().equals("times"), n);
                default -> { }
            }
        }
        // Night vision or one heart is no big wish, even though most potion and health wishes are.
        boolean strong = Granter.isStrong(wish) && !(out.isEmpty() && Set.of("more_health", "get_attribute", "get_effect").contains(wish.kind()));
        out.addFirst(rule(id, "dragon_greed", strong ? STRONG : 1));
        return out;
    }

    private static void effect(List<Rule> out, int id, String effect, int level) {
        switch (effect) {
            case "strength" -> more(out, id, "dragon_damage", 1 + 0.3 * level);
            case "resistance" -> out.add(rule(id, "dragon_armor", Math.max(MIN_TAKEN, 1 - 0.2 * level)));
            case "speed" -> more(out, id, "dragon_speed", 1 + 0.2 * level);
            case "health_boost", "absorption" -> more(out, id, "dragon_health", 1 + 0.2 * level);
            case "regeneration" -> out.add(rule(id, "dragon_regen", level));
            case "invisibility" -> out.add(rule(id, "dragon_invisible", 1));
            default -> { }
        }
    }

    /** A player's attribute as the dragon's: "100 max health" is five times a player's 20. */
    private static void attribute(List<Rule> out, int id, String attribute, boolean times, double n) {
        switch (attribute) {
            case "max_health" -> more(out, id, "dragon_health", times ? n : n / 20);
            case "attack_damage" -> more(out, id, "dragon_damage", n);
            case "movement_speed" -> more(out, id, "dragon_speed", times ? n : n / 0.1);
            case "scale" -> { if (n > 0 && n != 1) out.add(rule(id, "dragon_size", n)); }
            case "armor" -> { if (!times && n > 0) out.add(rule(id, "dragon_armor", 1 - Math.min(20, n) / 25)); }
            default -> { }
        }
    }

    /** Only ever stronger: a player who wished for one heart doesn't hand the dragon one heart. */
    private static void more(List<Rule> out, int id, String act, double n) {
        if (n > 1) out.add(rule(id, act, n));
    }

    private static Rule rule(int id, String act, double n) {
        return new Rule(id, "always", TARGET, act, "", "", n);
    }

    /** Whether the dragon got any of the wish itself, not only the strength every wish gives. */
    public static boolean gotItToo(List<Rule> share) {
        return share.stream().anyMatch(r -> !r.act().equals("dragon_greed"));
    }

    // --- Being that dragon ---

    /** Adds everything up after the rules change. */
    static void changed() {
        double greed = 0, h = 1, d = 1, s = 1, z = 1, t = 1;
        int heal = 0;
        for (Rule r : Rules.rules("dragon_greed")) greed += r.amount();
        for (Rule r : Rules.rules("dragon_health")) h *= r.amount();
        for (Rule r : Rules.rules("dragon_damage")) d *= r.amount();
        for (Rule r : Rules.rules("dragon_speed")) s *= r.amount();
        for (Rule r : Rules.rules("dragon_size")) z *= r.amount();
        for (Rule r : Rules.rules("dragon_armor")) t *= r.amount();
        for (Rule r : Rules.rules("dragon_regen")) heal = Math.max(heal, (int) r.amount());
        health = clamp((1 + HEALTH_PER * greed) * h, 1, MAX_HEALTH);
        dealt = clamp((1 + DAMAGE_PER * greed) * d, 1, MAX_DAMAGE);
        speed = clamp(s, 1, MAX_SPEED);
        size = clamp(z, MIN_SIZE, MAX_SIZE);
        taken = clamp(t, MIN_TAKEN, 1);
        regen = heal;
        hidden = !Rules.rules("dragon_invisible").isEmpty();
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** How much harder it hits, and how much of a hit it feels. */
    public static float dealt() {
        return (float) dealt;
    }

    public static float taken() {
        return (float) taken;
    }

    private static final String HIDDEN = "wishes_dragon_hidden";

    /** Makes a dragon what the wishes made it. Off, it goes back to a plain dragon. */
    static void apply(EnderDragonEntity d) {
        boolean dying = d.getPhaseManager().getCurrent().getType() == PhaseType.DYING;
        float was = d.getMaxHealth();
        if (!dying) {
            Traits.set(d, EntityAttributes.MAX_HEALTH, "dragon_health", health);
            if (d.getMaxHealth() != was && was > 0) d.setHealth(Math.max(1, d.getHealth() * d.getMaxHealth() / was));
        }
        Traits.set(d, EntityAttributes.SCALE, "dragon_size", size);
        if (on()) {
            // What other wishes about mobs left on it from before dragon mode.
            Traits.set(d, EntityAttributes.SCALE, "mob_size", 1);
            Traits.set(d, EntityAttributes.MAX_HEALTH, "mob_health", 1);
            Attributes.apply(d, List.of(), true);
        }
        // It shows itself to die.
        boolean hide = hidden && !dying;
        if (hide != d.getCommandTags().contains(HIDDEN)) {
            d.setInvisible(hide);
            if (hide) d.addCommandTag(HIDDEN);
            else d.removeCommandTag(HIDDEN);
        }
    }

    public static void tick(MinecraftServer server) {
        ServerWorld end = server.getWorld(net.minecraft.world.World.END);
        if (end == null) return;
        boolean second = server.getTicks() % 20 == 0;
        for (EnderDragonEntity d : List.copyOf(end.getAliveEnderDragons())) {
            if (second) {
                apply(d);
                // A quarter of a percent of its health a second for each level, at most one percent.
                if (regen > 0 && d.getHealth() < d.getMaxHealth() && d.getPhaseManager().getCurrent().getType() != PhaseType.DYING)
                    d.heal(d.getMaxHealth() * (float) Math.min(0.01, 0.0025 * regen));
            }
            fast(end, d);
        }
    }

    /** A fast dragon lives faster: extra turns of its own, so it flies, turns and breathes fire as it would, only sooner. */
    private static void fast(ServerWorld world, EnderDragonEntity d) {
        // Only where the game itself would move it this tick.
        if (speed <= 1 || d.isAiDisabled() || d.getPhaseManager().getCurrent().getType() == PhaseType.DYING || !world.shouldTickEntityAt(d.getBlockPos())) {
            AHEAD.remove(d.getUuid());
            return;
        }
        double owed = AHEAD.getOrDefault(d.getUuid(), 0.0) + speed - 1;
        while (owed >= 1 && d.isAlive() && !d.isRemoved()) {
            world.tickEntity(d);
            owed--;
        }
        AHEAD.put(d.getUuid(), owed);
    }

    /** "Dragon: 6x health, 3x damage, invisible", or null while it's still a plain dragon. */
    public static String summary() {
        List<String> parts = new ArrayList<>();
        if (health > 1) parts.add(times(health) + " health");
        if (dealt > 1) parts.add(times(dealt) + " damage");
        if (taken < 1) parts.add(times(1 / taken) + " armor");
        if (speed > 1) parts.add(times(speed) + " speed");
        if (size != 1) parts.add(times(size) + " size");
        if (regen > 0) parts.add("heals");
        if (hidden) parts.add("invisible");
        return parts.isEmpty() ? null : "Dragon: " + String.join(", ", parts);
    }

    private static String times(double v) {
        double r = Math.round(v * 10) / 10.0;
        return (r == Math.floor(r) ? String.valueOf((long) r) : String.format(Locale.ROOT, "%.1f", r)) + "x";
    }

    /** Tells everyone what the dragon took from a wish. */
    static void tell(MinecraftServer server, List<Rule> share) {
        Text line = Text.literal(gotItToo(share) ? "The dragon got it too" : "The dragon got stronger").formatted(Formatting.DARK_PURPLE, Formatting.ITALIC);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) p.sendMessage(line, false);
    }
}
