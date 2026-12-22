package com.studiobing.wishes;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.WorldProperties;
import net.minecraft.world.rule.GameRule;
import net.minecraft.world.rule.GameRules;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Map.entry;

/**
 * Wishes about the game's own settings: every game rule there is, and where the world spawn is. The mod writes down
 * what each one was before it first changed it, and puts that back once no wish wants it any more, so undoing works the
 * same as for everything else.
 */
public final class WorldRules {
    private WorldRules() {}

    /** Kept in {@link WishState#settings} next to the game rules, for where the world spawn was. */
    static final String SPAWN = "#spawn";

    /**
     * What players call the rules: the old names from before 1.21.11 and plain words. "!" in front means the old name
     * meant the opposite: disableRaids on is raids off.
     */
    private static final Map<String, String> NICKNAMES = Map.ofEntries(
            entry("do daylight cycle", "advance_time"), entry("daylight cycle", "advance_time"), entry("day night cycle", "advance_time"), entry("day and night cycle", "advance_time"), entry("time cycle", "advance_time"),
            entry("do weather cycle", "advance_weather"), entry("weather cycle", "advance_weather"),
            entry("do tile drops", "block_drops"), entry("tile drops", "block_drops"), entry("do entity drops", "entity_drops"), entry("do mob loot", "mob_drops"), entry("mob loot", "mob_drops"),
            entry("do mob spawning", "spawn_mobs"), entry("mob spawning", "spawn_mobs"), entry("mobs spawning", "spawn_mobs"), entry("natural mob spawning", "spawn_mobs"),
            entry("monster spawning", "spawn_monsters"), entry("monsters spawning", "spawn_monsters"), entry("do patrol spawning", "spawn_patrols"), entry("patrol spawning", "spawn_patrols"),
            entry("do insomnia", "spawn_phantoms"), entry("phantom spawning", "spawn_phantoms"), entry("phantoms spawning", "spawn_phantoms"),
            entry("do trader spawning", "spawn_wandering_traders"), entry("trader spawning", "spawn_wandering_traders"), entry("wandering trader spawning", "spawn_wandering_traders"),
            entry("do warden spawning", "spawn_wardens"), entry("warden spawning", "spawn_wardens"),
            entry("do fire tick", "fire_spread_radius_around_player"), entry("fire tick", "fire_spread_radius_around_player"), entry("fire spread", "fire_spread_radius_around_player"), entry("fire spreading", "fire_spread_radius_around_player"),
            entry("do immediate respawn", "immediate_respawn"), entry("instant respawn", "immediate_respawn"),
            entry("natural regeneration", "natural_health_regeneration"), entry("natural regen", "natural_health_regeneration"), entry("health regeneration", "natural_health_regeneration"), entry("health regen", "natural_health_regeneration"),
            entry("announce advancements", "show_advancement_messages"), entry("advancement messages", "show_advancement_messages"), entry("death messages", "show_death_messages"),
            entry("sleeping percentage", "players_sleeping_percentage"), entry("spawn radius", "respawn_radius"),
            entry("disable raids", "!raids"), entry("disable elytra movement check", "!elytra_movement_check"), entry("disable player movement check", "!player_movement_check"),
            entry("do limited crafting", "limited_crafting"), entry("entity cramming", "max_entity_cramming"), entry("do vines spread", "spread_vines"), entry("vines spreading", "spread_vines"), entry("vine spreading", "spread_vines"),
            entry("snow accumulation height", "max_snow_accumulation_height"), entry("command modification block limit", "max_block_modifications"), entry("max command chain length", "max_command_sequence_length"),
            entry("minecart max speed", "max_minecart_speed"), entry("show coordinates", "!reduced_debug_info"));

    /** Tick speed has a wish of its own ({@link Exact}), and the clock and the weather have theirs. */
    private static final java.util.Set<String> OWN_WISH = java.util.Set.of("random_tick_speed");

    private static final Pattern OFF = Pattern.compile("\\b(?:off|false|disabled?|deactivated?|gone|removed|stopped|over|turned off|switched off|zero|0)\\b");
    /** All the words after a rule that only say what it should be: "was always turned off", "didn't exist anymore". */
    private static final String SAYS = "(?:was|were|is|are|be|been|got|get|would|could|to|set|stayed|stays|stay|kept|turned|switched|always|forever|permanently|again|back|now|on|off|true|false|enabled?|disabled?|activated?|deactivated?"
            + "|gone|removed|stopped|over|a|thing|exist(?:ed|s)?|didn'?t|did|not|never|wasn'?t|weren'?t|isn'?t|for|everyone|everybody|all|of|us|in|this|the|world|game|server|please|real|instead|by|default|mode|rule|gamerule|anymore|any|more|zero|0|1"
            + "|equal|equals|changed|up|down|at|=|percent|%|blocks?|value|number)";
    private static final Pattern ONLY_SAYS = Pattern.compile("(?:\\s*\\b" + SAYS + "\\b)*\\s*|(?:\\s*\\b" + SAYS + "\\b)*\\s*-?\\d[\\d,]*(?:\\s*\\b" + SAYS + "\\b|\\s*%)*\\s*");
    private static final Pattern ON = Pattern.compile("\\b(?:on|true|enabled?|activated?|turned on|switched on|back|a thing|1)\\b");
    private static final Pattern NOT = Pattern.compile("\\b(?:not|no|never|without)\\b|n'?t\\b");
    private static final Pattern NUMBER = Pattern.compile("(?<![a-z0-9.])(-?\\d[\\d,]*)(?![a-z0-9])");

    private static volatile Map<String, String> names;

    /** Every way of saying each rule, without spaces: "keepinventory", "domobspawning", "mobspawning". */
    private static Map<String, String> names() {
        if (names != null) return names;
        Map<String, String> out = new LinkedHashMap<>();
        for (Identifier id : Registries.GAME_RULE.getIds()) {
            if (!id.getNamespace().equals("minecraft") || OWN_WISH.contains(id.getPath())) continue;
            out.put(squash(id.getPath()), id.getPath());
        }
        NICKNAMES.forEach((said, id) -> out.putIfAbsent(squash(said), id));
        return names = out;
    }

    private static String squash(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9!]", "");
    }

    static GameRule<?> rule(String id) {
        Identifier key = Identifier.tryParse(id);
        return key != null && Registries.GAME_RULE.containsId(key) ? Registries.GAME_RULE.get(key) : null;
    }

    /** The rule named in these words and the words after it, or null. The longest name wins: "mob spawning" over "spawning". */
    static String[] named(String t) {
        String[] w = t.split(" ");
        for (int len = Math.min(6, w.length); len > 0; len--) {
            for (int i = 0; i + len <= w.length; i++) {
                String id = names().get(squash(String.join("", java.util.Arrays.copyOfRange(w, i, i + len))).replaceFirst("^(?:the|gamerules?)+", ""));
                if (id == null) continue;
                return new String[]{id, String.join(" ", java.util.Arrays.copyOfRange(w, 0, i)), String.join(" ", java.util.Arrays.copyOfRange(w, i + len, w.length))};
            }
        }
        return null;
    }

    /** "always E game_rule keep_inventory>true", or null if these words don't set a game rule. */
    static String read(String t) {
        String[] n = named(t);
        if (n == null) return null;
        boolean flip = n[0].startsWith("!");
        String id = flip ? n[0].substring(1) : n[0];
        GameRule<?> rule = rule(id);
        if (rule == null) return null;
        String before = n[1], after = n[2];
        // The rule has to be what the wish is about: "keep inventory was on", "there was no mob griefing", "I had keep inventory".
        boolean about = before.matches("(?:i|we|everyone|everybody)?\\s*(?:could |would )?(?:had|have|got|turn(?:ed)?(?: on| off)?|set|change[d]?|(?:turn|set|switch)(?:ed)?(?: on| off)?)?\\s*(?:the )?(?:game ?rules? )?")
                || before.matches("(?:you|someone|somebody) (?:had |would |could )?(?:turn(?:ed)?|set|switch(?:ed)?)(?: on| off)?(?: the)?(?: game ?rules?)?") || before.matches("there (?:was|were|is|would be)(?: no)?(?: more)?") || before.matches("no(?: more)?") || before.isEmpty();
        // Anything else after it is a different wish: "mob drops were diamonds" is about what mobs drop.
        if (!about || !ONLY_SAYS.matcher(after).matches()) return null;
        String both = before + " " + after;
        boolean not = NOT.matcher(both).find();
        String value;
        if (rule.getValueClass() == Boolean.class) {
            boolean on = !(OFF.matcher(both).find() && !ON.matcher(both.replaceAll("\\b(?:turned|switched) off\\b", "")).find());
            if (not) on = !on;
            if (flip) on = !on;
            value = String.valueOf(on);
        } else {
            Matcher m = NUMBER.matcher(after);
            int lowest = rule.getArgumentType() instanceof IntegerArgumentType a ? a.getMinimum() : 0, highest = rule.getArgumentType() instanceof IntegerArgumentType a ? a.getMaximum() : Integer.MAX_VALUE;
            long v;
            if (m.find()) {
                // "A billion billion" is simply the most it can be.
                String d = m.group(1).replace(",", "");
                v = d.replace("-", "").length() > 12 ? (d.startsWith("-") ? Integer.MIN_VALUE : Integer.MAX_VALUE) : Long.parseLong(d);
            }
            else if (OFF.matcher(both).find() || not) v = Math.max(0, lowest);
            else if (ON.matcher(after).find() || after.isBlank()) v = (Integer) rule.getDefaultValue();
            else {
                double words = Numbers.value(after.replaceFirst("^(?:was|were|is|be|to|at|of|set to|=)\\s+", "").trim());
                if (!(words > 0)) return null;
                v = (long) words;
            }
            value = String.valueOf(Math.max(lowest, Math.min(highest, v)));
        }
        return "always E game_rule " + id + ">" + value;
    }

    // --- Making them so ---

    /** Sets every rule and the spawn the way the wishes want, and puts back the ones no wish wants any more. */
    static void apply(MinecraftServer server, WishState state, GameRules rules, boolean timeLocked) {
        Map<String, String> want = new LinkedHashMap<>();
        // Oldest first, so the newest wish about a rule wins.
        for (Rule r : Rules.rules("game_rule")) want.put(r.thing(), r.into());
        if (timeLocked) {
            // Worlds from before 0.12.0 stopped the clock without writing down that it ran before.
            if (!state.settings.containsKey("advance_time") && !rules.getValue(GameRules.ADVANCE_TIME)) state.settings.put("advance_time", "true");
            want.put("advance_time", "false");
        }
        for (var e : want.entrySet()) {
            GameRule<?> rule = rule(e.getKey());
            if (rule == null) continue;
            state.settings.putIfAbsent(e.getKey(), rules.getRuleValueName(rule));
            set(server, rules, rule, e.getValue());
        }
        for (var i = state.settings.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            if (e.getKey().equals(SPAWN) || want.containsKey(e.getKey())) continue;
            GameRule<?> rule = rule(e.getKey());
            if (rule != null) set(server, rules, rule, e.getValue());
            i.remove();
        }
        spawn(server, state);
    }

    private static <T> void set(MinecraftServer server, GameRules rules, GameRule<T> rule, String value) {
        try {
            rule.deserialize(value).ifSuccess(v -> {
                if (!v.equals(rules.getValue(rule))) rules.setValue(rule, v, server);
            });
        } catch (RuntimeException e) {
            // A rule from a feature this world doesn't have.
            Wishes.LOG.warn("Couldn't set {} to {}: {}", rule, value, e.toString());
        }
    }

    /** The newest spawn wish, or the spawn from before them all. */
    private static void spawn(MinecraftServer server, WishState state) {
        List<Rule> all = Rules.rules("world_spawn");
        WorldProperties.SpawnPoint now = server.getSaveProperties().getMainWorldProperties().getSpawnPoint();
        if (all.isEmpty()) {
            String was = state.settings.remove(SPAWN);
            WorldProperties.SpawnPoint back = was == null ? null : point(was);
            if (back != null) server.setSpawnPoint(back);
            return;
        }
        state.settings.putIfAbsent(SPAWN, write(now));
        Rule r = all.getLast();
        if (!r.thing().startsWith("at:")) return;
        RegistryKey<World> dimension = RegistryKey.of(RegistryKeys.WORLD, r.into().isEmpty() ? World.OVERWORLD.getValue() : Identifier.of(r.into()));
        var world = server.getWorld(dimension);
        if (world == null) return;
        String[] xyz = r.thing().substring(3).split(",", -1);
        int x = Integer.parseInt(xyz[0]), z = Integer.parseInt(xyz[2]);
        // Coordinates without a height mean the ground there.
        int y = xyz[1].isEmpty() ? world.getChunk(x >> 4, z >> 4).sampleHeightmap(Heightmap.Type.MOTION_BLOCKING, x & 15, z & 15) + 1 : Integer.parseInt(xyz[1]);
        WorldProperties.SpawnPoint want = WorldProperties.SpawnPoint.create(dimension, new BlockPos(x, y, z), now.yaw(), now.pitch());
        if (!want.equals(now)) server.setSpawnPoint(want);
    }

    private static String write(WorldProperties.SpawnPoint p) {
        BlockPos at = p.getPos();
        return p.getDimension().getValue() + " " + at.getX() + " " + at.getY() + " " + at.getZ() + " " + p.yaw() + " " + p.pitch();
    }

    private static WorldProperties.SpawnPoint point(String s) {
        String[] w = s.split(" ");
        if (w.length < 6) return null;
        return WorldProperties.SpawnPoint.create(RegistryKey.of(RegistryKeys.WORLD, Identifier.of(w[0])), new BlockPos(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3])), Float.parseFloat(w[4]), Float.parseFloat(w[5]));
    }
}
