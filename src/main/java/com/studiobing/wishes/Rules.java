package com.studiobing.wishes;

import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.rule.GameRules;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What is in force right now. Hooks ask this many times a tick, so the saved rules are sorted by what they do once
 * per change instead of being searched every time.
 */
public final class Rules {
    private static Map<String, List<Rule>> byAct = Map.of();
    private static Map<String, List<Rule>> byWhen = Map.of();
    private static java.util.Set<Integer> live = java.util.Set.of();
    /** Marks everything that belongs to a wish's price instead of the wish itself, so the price can be switched off alone. */
    public static final int PRICE = 0x8000;
    private static boolean downsides = true;
    /** Dragon mode: the dragon gets every wish too, and wishes that skip the game are refused. */
    private static boolean dragon;
    /** Whether the mod is what set the game's speed, so it knows to set it back. */
    private static boolean timed;

    private Rules() {}

    /** The wish something belongs to, whether it's what was wished for or what it cost. */
    static int base(int wish) {
        return wish & PRICE - 1;
    }

    public static void load(MinecraftServer server) {
        WishState state = WishState.of(server);
        state.markPrices();
        changed(server, state);
    }

    public static void unload() {
        dragon = false;
        byAct = Map.of();
        byWhen = Map.of();
        live = java.util.Set.of();
        timed = false;
    }

    public static boolean dragon() {
        return dragon;
    }

    /** Whether a wish still counts. Once it doesn't, everything it changed goes back. */
    public static boolean live(int wish) {
        return live.contains(base(wish)) && (downsides || (wish & PRICE) == 0);
    }

    public static void changed(MinecraftServer server, WishState state) {
        state.markDirty();
        Map<String, List<Rule>> acts = new HashMap<>(), whens = new HashMap<>();
        downsides = state.downsides;
        dragon = state.dragon;
        for (Rule r : state.rules) {
            if (!downsides && (r.wish() & PRICE) != 0) continue;
            if (!dragon && Dragon.isDragon(r)) continue;
            if (r.when().equals("always")) acts.computeIfAbsent(r.act(), k -> new java.util.ArrayList<>()).add(r);
            else whens.computeIfAbsent(r.when(), k -> new java.util.ArrayList<>()).add(r);
        }
        java.util.Set<Integer> on = new java.util.HashSet<>();
        for (WishState.Past w : state.wishes) if (!w.undone()) on.add(w.id());
        live = on;
        byAct = acts;
        byWhen = whens;
        Dragon.changed();
        boolean locked = acts.containsKey("time_day") || acts.containsKey("time_night");
        var rules = server.getOverworld().getGameRules();
        WorldRules.apply(server, state, rules, locked);
        time(server, state, rules);
        Mobs.recheckAll(server);
        Owed.recheckAll(server);
        Kept.recheck();
    }

    /** How fast the game and the plants in it go. The newest wish wins, and with none left everything is as it was. */
    private static void time(MinecraftServer server, WishState state, GameRules rules) {
        Rule rate = last("tick_rate"), stop = last("tick_freeze"), plants = last("random_ticks");
        // "Time stopped" and then "the tick rate was 100": the later one counts.
        if (rate != null && stop != null && base(rate.wish()) > base(stop.wish())) stop = null;
        var ticks = server.getTickManager();
        if (rate != null || stop != null || timed) {
            ticks.setTickRate(rate == null ? 20 : (float) Math.max(1, Math.min(10000, rate.amount())));
            if (ticks.isFrozen() != (stop != null)) ticks.setFrozen(stop != null);
            timed = rate != null || stop != null;
        }
        if (plants != null) {
            if (state.randomTicks < 0) state.randomTicks = rules.getValue(GameRules.RANDOM_TICK_SPEED);
            rules.setValue(GameRules.RANDOM_TICK_SPEED, (int) plants.amount(), server);
        } else if (state.randomTicks >= 0) {
            rules.setValue(GameRules.RANDOM_TICK_SPEED, state.randomTicks, server);
            state.randomTicks = -1;
        }
    }

    private static Rule last(String act) {
        List<Rule> all = rules(act);
        return all.isEmpty() ? null : all.getLast();
    }

    /** This many normal ticks at whatever speed the game runs now, so the same wait stays the same wait. */
    static int ticks(MinecraftServer server, int normal) {
        return Math.max(1, Math.round(normal * server.getTickManager().getTickRate() / 20));
    }

    /** Rules that are always on and do {@code act}. */
    public static List<Rule> rules(String act) {
        return byAct.getOrDefault(act, List.of());
    }

    public static List<Rule> on(String when) {
        return byWhen.getOrDefault(when, List.of());
    }

    public static boolean has(Entity player, String act) {
        return rule(player.getUuid(), act, r -> true) != null;
    }

    public static Rule rule(UUID player, String act, Predicate<Rule> test) {
        for (Rule r : rules(act)) if (r.hits(player) && test.test(r)) return r;
        return null;
    }

    /** All matching amounts multiplied together, 1 when there are none. */
    public static double times(Entity player, String act) {
        double n = 1;
        for (Rule r : rules(act)) if (r.hits(player.getUuid())) n *= r.amount();
        return n;
    }

    /** The rule doing {@code act} to this kind of mob, whether it names the mob or says "all". Never the dragon in dragon mode. */
    public static Rule mob(Entity mob, String act) {
        List<Rule> rules = rules(act);
        if (rules.isEmpty() || Dragon.exempt(mob)) return null;
        String id = Registries.ENTITY_TYPE.getId(mob.getType()).getPath();
        for (Rule r : rules) if (r.thing().equals(id) || r.thing().equals("all")) return r;
        return null;
    }
}
