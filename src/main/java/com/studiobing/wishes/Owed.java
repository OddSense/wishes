package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything a wish still has to hand over. What doesn't fit in anyone's pockets lands on the ground. Three million
 * golden apples and a thousand creepers can't all appear in one moment, so the mod keeps count and brings the rest as
 * soon as it can, down to the very last one. Saved with the world, so quitting doesn't lose any.
 */
public final class Owed {
    /** @param what "item", "mob", "pet" or "pour"; {@code left} is -1 for something that never runs out */
    public record Debt(int wish, String player, String what, String thing, ItemStack stack, long left, int high, long all) {
        static final Codec<Debt> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("wish").forGetter(Debt::wish),
                Codec.STRING.fieldOf("player").forGetter(Debt::player),
                Codec.STRING.fieldOf("what").forGetter(Debt::what),
                Codec.STRING.optionalFieldOf("thing", "").forGetter(Debt::thing),
                ItemStack.OPTIONAL_CODEC.optionalFieldOf("stack", ItemStack.EMPTY).forGetter(Debt::stack),
                Codec.LONG.fieldOf("left").forGetter(Debt::left),
                Codec.INT.optionalFieldOf("high", 0).forGetter(Debt::high),
                Codec.LONG.optionalFieldOf("all", 0L).forGetter(Debt::all)
        ).apply(i, Debt::new));

        Debt with(long left) {
            return new Debt(wish, player, what, thing, stack, left, high, all);
        }
    }

    /** More than this many of one wish's mobs around at once and the game would stand still. The rest wait their turn. */
    private static final int ALIVE = 1000;
    /** How long a tick may take before the mod lets the game catch its breath. */
    private static final float SLOW = 60;
    /** How many mobs of each wish are around, counted once a second. */
    private static final Map<Integer, Integer> AROUND = new HashMap<>();
    /** This many piles of one wish's items on the ground is plenty. The rest come as they get picked up. */
    private static final int PILES = 1500;
    private static final Map<Integer, Integer> LYING = new HashMap<>();
    private static final List<Entity> CHECK = new ArrayList<>();
    /** On items that didn't fit. They wait for as long as it takes, and only count as given once somebody has them. */
    private static final String GIFT = "wishes_gift";

    private Owed() {}

    static void forget() {
        AROUND.clear();
        LYING.clear();
        CHECK.clear();
    }

    private static void add(ServerPlayerEntity p, Debt d) {
        WishState state = WishState.of(p.getEntityWorld().getServer());
        state.owed.add(d);
        state.markDirty();
    }

    /** Hands over this many: as much as fits in their pockets, the rest on the ground. */
    static void give(ServerPlayerEntity p, ItemStack one, long n, int wish) {
        Debt d = new Debt(wish, p.getUuidAsString(), "item", "", one.copyWithCount(1), n, 0, n);
        long left = hand(p, d);
        if (left > 0) left = drop(p, d.with(left), 40);
        if (left != 0) add(p, d.with(left));
    }

    /** Drops up to {@code most} piles at their feet and says how many items are still to come. */
    private static long drop(ServerPlayerEntity p, Debt d, int most) {
        int lying = LYING.getOrDefault(d.wish(), 0), piles = Math.min(most, PILES - lying);
        if (piles <= 0 || lying > 60 && p.getEntityWorld().getServer().getAverageTickTime() > SLOW) return d.left();
        long left = d.left();
        for (int i = 0; i < piles && left > 0; i++) {
            int n = (int) Math.min(left, d.stack().getMaxCount());
            ItemEntity e = p.dropItem(d.stack().copyWithCount(n), true, false);
            if (e != null) {
                e.setNeverDespawn();
                e.addCommandTag(GIFT);
                Happenings.mark(e, d.wish());
            }
            LYING.merge(d.wish(), 1, Integer::sum);
            left -= n;
        }
        String id = Registries.ITEM.getId(d.stack().getItem()).getPath();
        if (left > 0) p.sendMessage(Text.literal(Numbers.commas(left) + " " + (left == 1 ? Things.words(id) : Things.plural(id)) + " to go"), true);
        return left;
    }

    /** Somebody picked something up. If a wish dropped it, it's given now, and undoing the wish takes it back. */
    public static void pickedUp(ServerPlayerEntity p, ItemEntity e, String item, int count) {
        if (count > 0 && e.getCommandTags().contains(GIFT)) Kept.gave(p, item, count, Happenings.madeBy(e));
    }

    /** Looked at on the next tick, because a starting world loads its things before its wishes. */
    static void appeared(Entity e) {
        if (e instanceof ItemEntity && e.getCommandTags().contains(GIFT)) CHECK.add(e);
    }

    static void recheckAll(MinecraftServer server) {
        for (var w : server.getWorlds()) for (Entity e : w.iterateEntities()) appeared(e);
    }

    static void mobs(ServerPlayerEntity p, String what, String type, long n, int high, int wish) {
        add(p, new Debt(wish, p.getUuidAsString(), what, type, ItemStack.EMPTY, n, high, n));
    }

    static void pour(ServerPlayerEntity p, String thing, ItemStack stack, long n, int high, int wish) {
        add(p, new Debt(wish, p.getUuidAsString(), "pour", thing, stack, n, high, n));
    }

    static void tick(MinecraftServer server) {
        // What still lies around from a wish that's been undone goes.
        for (Entity e : List.copyOf(CHECK)) if (!Rules.live(Happenings.madeBy(e))) e.discard();
        CHECK.clear();
        WishState state = WishState.of(server);
        if (state.owed.isEmpty()) return;
        int now = server.getTicks();
        if (now % 20 == 0) {
            AROUND.clear();
            LYING.clear();
            for (var w : server.getWorlds()) for (Entity e : w.iterateEntities()) {
                boolean mob = e instanceof MobEntity;
                if (!e.isAlive() || !mob && !e.getCommandTags().contains(GIFT)) continue;
                int by = Happenings.madeBy(e);
                if (by > 0) (mob ? AROUND : LYING).merge(by, 1, Integer::sum);
            }
        }
        for (Debt d : List.copyOf(state.owed)) {
            if (!Rules.live(d.wish())) {
                state.owed.remove(d);
                state.markDirty();
                continue;
            }
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(java.util.UUID.fromString(d.player()));
            if (p == null || !p.isAlive() || p.isSpectator()) continue;
            long left = switch (d.what()) {
                case "item" -> d.left() > 0 ? drop(p, d, 20) : now % 10 == 0 ? hand(p, d) : d.left();
                case "pour" -> pour(p, d, server);
                default -> spawn(p, d, server);
            };
            if (left == d.left()) continue;
            int at = state.owed.indexOf(d);
            if (left == 0) state.owed.remove(at);
            else state.owed.set(at, d.with(left));
            state.markDirty();
        }
    }

    private static int perTick(Debt d) {
        return (int) Math.max(1, Math.min(8, d.all() / 100));
    }

    private static long spawn(ServerPlayerEntity p, Debt d, MinecraftServer server) {
        int around = AROUND.getOrDefault(d.wish(), 0);
        if (around >= ALIVE || around > 60 && server.getAverageTickTime() > SLOW) return d.left();
        boolean pet = d.what().equals("pet"), boss = d.thing().equals("ender_dragon") || d.thing().equals("wither");
        if (boss && around >= 100) return d.left();
        int n = (int) Math.min(d.left(), perTick(d));
        // The bigger the crowd, the more room it needs, or they'd crush each other.
        int wide = (int) Math.min(40, (pet ? d.all() > 4 ? 7 : 3 : 9) + Math.sqrt(d.all()) / 2);
        for (int i = 0; i < n; i++) {
            Entity e = Happenings.spawnNear(p, Things.type(d.thing()), boss ? 12 : 1, boss ? 24 + wide : wide, d.wish());
            AROUND.merge(d.wish(), 1, Integer::sum);
            if (pet) {
                if (e instanceof TameableEntity t) t.setTamedBy(p);
                if (e instanceof AbstractHorseEntity h) h.setTame(true);
                if (e instanceof MobEntity m) m.setPersistent();
                continue;
            }
            if (e != null && d.high() > 0) e.refreshPositionAndAngles(e.getX(), p.getY() + d.high(), e.getZ(), e.getYaw(), 0);
            Happenings.angry(p, e);
        }
        return d.left() - n;
    }

    private static long perPour(Debt d) {
        return Math.max(1, Math.min(12, d.all() / 60));
    }

    private static long pour(ServerPlayerEntity p, Debt d, MinecraftServer server) {
        if (server.getAverageTickTime() > SLOW && server.getTicks() % 10 != 0) return d.left();
        // Items can fall in bunches, but every single one falls.
        int each = d.stack().isEmpty() ? 1 : (int) Math.max(1, Math.min(d.stack().getMaxCount(), d.all() / 200)), left = (int) Math.min(d.left(), perPour(d) * each);
        long after = d.left() - left;
        while (left > 0) {
            int n = Math.min(left, each);
            Happenings.drop(p, d.thing(), d.stack().copyWithCount(n), d.high(), d.all() > 30 ? Math.min(30, 9 + Math.sqrt(d.all()) / 4) : 5, d.left() == d.all() && left == Math.min(d.left(), each * perPour(d)), d.wish());
            left -= n;
        }
        return after;
    }

    /** Puts as many as possible in a player's inventory and says how many are left. */
    private static long hand(ServerPlayerEntity p, Debt d) {
        var inventory = p.getInventory();
        ItemStack one = d.stack();
        int max = one.getMaxCount();
        String id = Registries.ITEM.getId(one.getItem()).getPath();
        if (d.left() < 0) {
            // Never more than one stack at a time, and never less.
            int has = 0;
            for (int i = 0; i < 36; i++) if (ItemStack.areItemsAndComponentsEqual(inventory.getStack(i), one)) has += inventory.getStack(i).getCount();
            if (has < max && (has > 0 || inventory.getEmptySlot() >= 0)) {
                Kept.gave(p, id, max - has, d.wish());
                inventory.insertStack(one.copyWithCount(max - has));
            }
            return -1;
        }
        long left = d.left();
        for (int i = 0; i < 36 && left > 0; i++) {
            ItemStack s = inventory.getStack(i);
            int n = (int) Math.min(left, s.isEmpty() ? max : ItemStack.areItemsAndComponentsEqual(s, one) ? max - s.getCount() : 0);
            if (n <= 0) continue;
            if (s.isEmpty()) inventory.setStack(i, one.copyWithCount(n));
            else s.increment(n);
            left -= n;
        }
        if (left < d.left()) Kept.gave(p, id, (int) (d.left() - left), d.wish());
        return left;
    }
}
