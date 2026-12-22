package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every wish made in this world and everything it changed, saved with the world (data/wishes.dat). */
public final class WishState extends PersistentState {
    /** @param undone taken back, so nothing it did counts anymore */
    public record Past(int id, String player, String text, String line, String kind, boolean undone) {
        static final Codec<Past> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Past::id),
                Codec.STRING.fieldOf("player").forGetter(Past::player),
                Codec.STRING.fieldOf("text").forGetter(Past::text),
                Codec.STRING.fieldOf("line").forGetter(Past::line),
                Codec.STRING.optionalFieldOf("kind", "").forGetter(Past::kind),
                Codec.BOOL.optionalFieldOf("undone", false).forGetter(Past::undone)
        ).apply(i, Past::new));
    }

    /** Something the mod took off a player. */
    public record Taken(int wish, String player, ItemStack stack) {
        static final Codec<Taken> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("wish").forGetter(Taken::wish),
                Codec.STRING.fieldOf("player").forGetter(Taken::player),
                ItemStack.CODEC.fieldOf("stack").forGetter(Taken::stack)
        ).apply(i, Taken::new));
    }

    /** Something a wish handed over ("xp" for levels). */
    public record Given(int wish, String player, String item, int count) {
        static final Codec<Given> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("wish").forGetter(Given::wish),
                Codec.STRING.fieldOf("player").forGetter(Given::player),
                Codec.STRING.fieldOf("item").forGetter(Given::item),
                Codec.INT.fieldOf("count").forGetter(Given::count)
        ).apply(i, Given::new));
    }

    static final Codec<WishState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Rule.CODEC.listOf().fieldOf("rules").forGetter(s -> s.rules),
            Past.CODEC.listOf().fieldOf("wishes").forGetter(s -> s.wishes),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("grown").forGetter(s -> s.grown),
            Codec.STRING.listOf().fieldOf("used").forGetter(s -> s.used),
            Codec.INT.fieldOf("next").forGetter(s -> s.next),
            Taken.CODEC.listOf().optionalFieldOf("taken", List.of()).forGetter(s -> s.taken),
            Given.CODEC.listOf().optionalFieldOf("given", List.of()).forGetter(s -> s.given),
            Owed.Debt.CODEC.listOf().optionalFieldOf("owed", List.of()).forGetter(s -> s.owed),
            Codec.BOOL.optionalFieldOf("downsides", true).forGetter(s -> s.downsides),
            Codec.INT.optionalFieldOf("random_ticks", -1).forGetter(s -> s.randomTicks),
            Codec.INT.optionalFieldOf("format", 0).forGetter(s -> s.format),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("settings", Map.of()).forGetter(s -> s.settings),
            Codec.BOOL.optionalFieldOf("dragon", true).forGetter(s -> s.dragon)
    ).apply(i, WishState::new));

    /** A saved-data type needs an upgrader or the game crashes reading it; borrowing one is safe within 1.21.11. */
    public static final PersistentStateType<WishState> TYPE = new PersistentStateType<>(
            Wishes.ID, WishState::new, CODEC, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);

    public final List<Rule> rules;
    public final List<Past> wishes;
    /** How much each player has grown or shrunk so far (1 is normal), by player and wish: "uuid#12". */
    public final Map<String, Double> grown;
    /** Twists already seen in this world, so the mod never repeats itself. */
    public final List<String> used;
    public int next;
    public final List<Taken> taken;
    public final List<Given> given;
    /** What wishes still have to hand over. */
    public final List<Owed.Debt> owed;
    /** Whether wishes cost anything. */
    public boolean downsides;
    /** How fast plants grew before the mod changed it, -1 while it hasn't. */
    public int randomTicks;
    /** 0 in worlds from before 0.6.0, where prices weren't kept apart from the wishes yet. */
    int format;
    /** Game rules and the world spawn as they were before a wish changed them, to put back once no wish wants them. */
    public final Map<String, String> settings;
    /** Dragon mode: the dragon gets every wish too, and wishes that skip the game are refused. */
    public boolean dragon;

    public WishState() {
        this(List.of(), List.of(), Map.of(), List.of(), 1, List.of(), List.of(), List.of(), true, -1, 1, Map.of(), true);
    }

    private WishState(List<Rule> rules, List<Past> wishes, Map<String, Double> grown, List<String> used, int next, List<Taken> taken, List<Given> given, List<Owed.Debt> owed, boolean downsides, int randomTicks, int format, Map<String, String> settings, boolean dragon) {
        this.rules = new ArrayList<>(rules);
        this.wishes = new ArrayList<>(wishes);
        this.grown = new HashMap<>(grown);
        this.used = new ArrayList<>(used);
        this.next = next;
        this.taken = new ArrayList<>(taken);
        this.given = new ArrayList<>(given);
        this.owed = new ArrayList<>(owed);
        this.downsides = downsides;
        this.randomTicks = randomTicks;
        this.format = format;
        this.settings = new java.util.LinkedHashMap<>(settings);
        this.dragon = dragon;
    }

    /**
     * Marks the prices in an older world, so switching the downsides off works on wishes from before too. Every wish
     * wrote down its price twice in {@link #used}: once as it was said and once with its rules behind it.
     */
    void markPrices() {
        if (format > 0) return;
        format = 1;
        markDirty();
        if (used.size() != wishes.size() * 2) return;
        for (int i = 0; i < wishes.size(); i++) {
            String key = used.get(i * 2), all = used.get(i * 2 + 1);
            int id = wishes.get(i).id();
            if (!all.startsWith(key + "[") || !all.endsWith("]")) continue;
            for (String text : all.substring(key.length() + 1, all.length() - 1).split(", ")) {
                if (text.split(" ").length < 3) continue;
                Rule price = Rule.parse(id, text, w -> w);
                rules.replaceAll(r -> r.wish() == id && r.when().equals(price.when()) && r.act().equals(price.act()) && r.into().equals(price.into()) && r.amount() == price.amount()
                        ? new Rule(id | Rules.PRICE, r.when(), r.target(), r.act(), r.thing(), r.into(), r.amount()) : r);
            }
        }
    }

    /** Everything a player has grown or shrunk, all wishes together. */
    public double grown(String player) {
        double n = 1;
        for (var e : grown.entrySet()) if (e.getKey().startsWith(player)) n *= e.getValue();
        return n;
    }

    public static WishState of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }
}
