package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

/**
 * What everything was before the mod touched it. Every block it turns into something else, mob it removes or swaps and
 * item it takes is written down with the wish that did it, so undoing a wish really puts the world back. Blocks and
 * mobs are saved inside their own chunk: places nobody is near come back the next time somebody visits.
 */
public final class Kept {
    /** A mob as it was, and the wish that changed it. */
    public record Mob(int wish, NbtCompound data) {
        static final Codec<Mob> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("wish").forGetter(Mob::wish),
                NbtCompound.CODEC.fieldOf("data").forGetter(Mob::data)
        ).apply(i, Mob::new));
    }

    /** One chunk's originals. A block is one number: 20 bits of place, 14 of what it was, 14 of what the mod made it, 16 of wish. */
    public static final class Chunkful {
        static final Codec<Chunkful> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.listOf().fieldOf("states").forGetter(c -> c.states),
                Codec.LONG_STREAM.fieldOf("blocks").forGetter(c -> LongStream.of(c.blocks.values().toLongArray())),
                Mob.CODEC.listOf().fieldOf("mobs").forGetter(c -> c.mobs)
        ).apply(i, Chunkful::new));

        final List<BlockState> states;
        final Int2LongOpenHashMap blocks = new Int2LongOpenHashMap();
        final List<Mob> mobs;

        Chunkful() {
            this(List.of(), LongStream.empty(), List.of());
        }

        private Chunkful(List<BlockState> states, LongStream blocks, List<Mob> mobs) {
            this.states = new ArrayList<>(states);
            this.mobs = new ArrayList<>(mobs);
            blocks.forEach(b -> this.blocks.put((int) (b >>> 44), b));
        }

        private int index(BlockState s) {
            int i = states.indexOf(s);
            if (i < 0 && states.size() < 1 << 14) {
                states.add(s);
                i = states.size() - 1;
            }
            return i;
        }

        BlockState was(long b) {
            return states.get((int) (b >>> 30) & 0x3FFF);
        }

        BlockState now(long b) {
            return states.get((int) (b >>> 16) & 0x3FFF);
        }

        static int wish(long b) {
            return (int) b & 0xFFFF;
        }

        void put(int place, BlockState was, BlockState now, int wish) {
            long old = blocks.get(place);
            // Changed twice by the mod: what it was in the beginning is what counts.
            if (blocks.containsKey(place) && now(old).isOf(was.getBlock())) was = was(old);
            int a = index(was), b = index(now);
            if (a >= 0 && b >= 0) blocks.put(place, (long) place << 44 | (long) a << 30 | (long) b << 16 | wish & 0xFFFF);
        }
    }

    private static final AttachmentType<Chunkful> CHUNK = AttachmentRegistry.createPersistent(Wishes.id("kept"), Chunkful.CODEC);
    private static final AttachmentType<Mob> WAS = AttachmentRegistry.createPersistent(Wishes.id("was"), Mob.CODEC);
    /** How many blocks come back per tick. */
    private static final int PACE = 1500;

    /** Loaded chunks holding originals. */
    private static final Map<WorldChunk, ServerWorld> HOLDING = new LinkedHashMap<>();
    /** The ones that may have something to put back. */
    private static final Map<WorldChunk, ServerWorld> CHECK = new LinkedHashMap<>();

    private Kept() {}

    /** Makes sure the saved data is registered before any world loads. */
    public static void init() {}

    public static void forget() {
        HOLDING.clear();
        CHECK.clear();
    }

    public static void loaded(ServerWorld world, WorldChunk chunk) {
        if (!chunk.hasAttached(CHUNK)) return;
        HOLDING.put(chunk, world);
        CHECK.put(chunk, world);
    }

    public static void unloaded(WorldChunk chunk) {
        HOLDING.remove(chunk);
        CHECK.remove(chunk);
    }

    /** A wish was undone: look everywhere for what it left behind. */
    public static void recheck() {
        CHECK.putAll(HOLDING);
    }

    static int place(BlockPos pos) {
        return (pos.getX() & 15) << 16 | (pos.getZ() & 15) << 12 | pos.getY() + 2048 & 0xFFF;
    }

    static BlockPos at(int place, int startX, int startZ) {
        return new BlockPos(startX + (place >> 16 & 15), (place & 0xFFF) - 2048, startZ + (place >> 12 & 15));
    }

    private static Chunkful of(ServerWorld world, WorldChunk chunk) {
        HOLDING.put(chunk, world);
        chunk.markNeedsSaving();
        return chunk.getAttachedOrCreate(CHUNK, Chunkful::new);
    }

    /** Writes down a block that's about to become {@code now}. */
    public static void note(ServerWorld world, BlockPos pos, BlockState was, BlockState now, int wish) {
        // Running water comes back by itself once its source does.
        if (was.getBlock() instanceof net.minecraft.block.FluidBlock && !was.getFluidState().isStill()) was = Blocks.AIR.getDefaultState();
        of(world, world.getWorldChunk(pos)).put(place(pos), was, now, wish);
    }

    /** Changes a block and remembers it. Chests and other blocks with something inside are left alone. */
    public static boolean change(ServerWorld world, BlockPos pos, BlockState now, int wish, int flags) {
        BlockState was = world.getBlockState(pos);
        if (was.hasBlockEntity() || was == now) return false;
        note(world, pos, was, now, wish);
        return world.setBlockState(pos, now, flags);
    }

    /** What the mod's block really is underneath, or null for a normal block. Mining a fake diamond block gives the dirt it was. */
    public static BlockState original(ServerWorld world, BlockPos pos, BlockState state) {
        if (HOLDING.isEmpty() || !(world.getChunk(pos) instanceof WorldChunk chunk)) return null;
        Chunkful c = chunk.getAttached(CHUNK);
        if (c == null || !c.blocks.containsKey(place(pos))) return null;
        long b = c.blocks.get(place(pos));
        return c.now(b).isOf(state.getBlock()) && !c.was(b).isOf(state.getBlock()) ? c.was(b) : null;
    }

    private static NbtCompound save(Entity e) {
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, e.getRegistryManager());
        return e.saveSelfData(view) ? view.getNbt() : null;
    }

    /** Takes a mob out of the world. Monsters come back on their own, so only the others are written down. */
    public static void remove(ServerWorld world, MobEntity m, int wish) {
        Mob was = m.getAttached(WAS);
        boolean matters = was != null || !(m instanceof net.minecraft.entity.mob.Monster) || m.isPersistent() || m.hasCustomName();
        if (matters) {
            NbtCompound data = was != null ? was.data() : save(m);
            Chunkful c = of(world, world.getWorldChunk(m.getBlockPos()));
            if (data != null && c.mobs.size() < 64) c.mobs.add(new Mob(wish, data));
        }
        m.discard();
    }

    /** Takes an item off the ground until the wish is undone. */
    public static void drop(ServerWorld world, net.minecraft.entity.ItemEntity e, int wish) {
        NbtCompound data = save(e);
        Chunkful c = of(world, world.getWorldChunk(e.getBlockPos()));
        if (data != null && c.mobs.size() < 512) c.mobs.add(new Mob(wish, data));
        e.discard();
    }

    /** Remembers on the new mob what it used to be. */
    public static void swapped(MobEntity was, Entity now, int wish) {
        Mob first = was.getAttached(WAS);
        NbtCompound data = first != null ? first.data() : save(was);
        if (data != null) now.setAttached(WAS, new Mob(wish, data));
    }

    public static boolean isSwapped(Entity e) {
        return e.hasAttached(WAS);
    }

    /** Turns a mob back if the wish that swapped it is over. */
    public static boolean turnBack(ServerWorld world, MobEntity m) {
        Mob was = m.getAttached(WAS);
        if (was == null || Rules.live(was.wish())) return false;
        Entity e = load(world, was.data());
        if (e == null) return false;
        e.refreshPositionAndAngles(m.getX(), m.getY(), m.getZ(), m.getYaw(), m.getPitch());
        m.discard();
        world.spawnEntity(e);
        return true;
    }

    private static Entity load(ServerWorld world, NbtCompound data) {
        return EntityType.loadEntityWithPassengers(data, world, SpawnReason.LOAD, e -> e);
    }

    // --- Items ---

    /** Takes items off a player for as long as the wish lasts. */
    public static void took(ServerPlayerEntity p, ItemStack stack, int wish) {
        if (stack.isEmpty()) return;
        WishState state = WishState.of(p.getEntityWorld().getServer());
        for (int i = 0; i < state.taken.size(); i++) {
            WishState.Taken t = state.taken.get(i);
            if (t.wish() == wish && t.player().equals(p.getUuidAsString()) && ItemStack.areItemsAndComponentsEqual(t.stack(), stack)
                    && t.stack().getCount() + stack.getCount() <= Math.min(99, stack.getMaxCount())) {
                t.stack().increment(stack.getCount());
                state.markDirty();
                return;
            }
        }
        if (state.taken.size() < 2000) state.taken.add(new WishState.Taken(wish, p.getUuidAsString(), stack.copy()));
        state.markDirty();
    }

    public static void gave(ServerPlayerEntity p, String item, int count, int wish) {
        WishState state = WishState.of(p.getEntityWorld().getServer());
        state.markDirty();
        for (int i = 0; i < state.given.size(); i++) {
            WishState.Given g = state.given.get(i);
            if (g.wish() != wish || !g.player().equals(p.getUuidAsString()) || !g.item().equals(item)) continue;
            state.given.set(i, new WishState.Given(wish, g.player(), item, (int) Math.min(Integer.MAX_VALUE, (long) g.count() + count)));
            return;
        }
        state.given.add(new WishState.Given(wish, p.getUuidAsString(), item, count));
    }

    /** Settles up with a player once a wish is over: their things come back, and what the wish gave goes. */
    public static void settle(ServerPlayerEntity p) {
        WishState state = WishState.of(p.getEntityWorld().getServer());
        if (state.taken.isEmpty() && state.given.isEmpty()) return;
        String me = p.getUuidAsString();
        List<WishState.Given> all = new ArrayList<>(state.given);
        // The boxes last, once what was in them is gone.
        all.sort(java.util.Comparator.comparing(g -> g.item().equals("shulker_box")));
        for (WishState.Given g : all) {
            if (!g.player().equals(me) || Rules.live(g.wish())) continue;
            state.given.remove(g);
            state.markDirty();
            if (g.item().equals("xp")) {
                p.addExperienceLevels(-g.count());
                continue;
            }
            int left = g.count();
            for (int i = 0; i < p.getInventory().size() && left > 0; i++) {
                ItemStack s = p.getInventory().getStack(i);
                var inside = s.get(net.minecraft.component.DataComponentTypes.CONTAINER);
                if (inside != null && !g.item().equals(Traits.id(s))) {
                    List<ItemStack> stay = new ArrayList<>();
                    int before = left;
                    for (ItemStack in : inside.stream().toList()) {
                        ItemStack copy = in.copy();
                        if (Traits.id(copy).equals(g.item())) {
                            int n = Math.min(left, copy.getCount());
                            copy.decrement(n);
                            left -= n;
                        }
                        stay.add(copy);
                    }
                    if (left < before) s.set(net.minecraft.component.DataComponentTypes.CONTAINER, net.minecraft.component.type.ContainerComponent.fromStacks(stay));
                    continue;
                }
                if (!Traits.id(s).equals(g.item())) continue;
                // Somebody else's things may be in there by now.
                if (inside != null && inside.iterateNonEmpty().iterator().hasNext()) continue;
                int n = Math.min(left, s.getCount());
                s.decrement(n);
                left -= n;
            }
        }
        for (WishState.Taken t : List.copyOf(state.taken)) {
            if (!t.player().equals(me) || Rules.live(t.wish())) continue;
            state.taken.remove(t);
            state.markDirty();
            p.getInventory().offerOrDrop(t.stack().copy());
        }
    }

    // --- Putting it back ---

    public static void tick(MinecraftServer server) {
        if (CHECK.isEmpty()) return;
        int left = PACE;
        for (var e : List.copyOf(CHECK.entrySet())) {
            Chunkful c = e.getKey().getAttached(CHUNK);
            if (c == null) {
                CHECK.remove(e.getKey());
                continue;
            }
            int waiting = 0;
            // Nearly always there's nothing to do here, and then none of it has to be sorted.
            boolean over = c.mobs.stream().anyMatch(m -> !Rules.live(m.wish()));
            for (var i = c.blocks.values().iterator(); !over && i.hasNext(); ) over = !Rules.live(Chunkful.wish(i.nextLong()));
            if (!over) {
                CHECK.remove(e.getKey());
                continue;
            }
            long[] all = c.blocks.values().toLongArray();
            Arrays.sort(all);
            for (long b : all) {
                if (left <= 0) return;
                if (Rules.live(Chunkful.wish(b))) continue;
                int place = (int) (b >>> 44);
                if (restore(e.getValue(), at(place, e.getKey().getPos().getStartX(), e.getKey().getPos().getStartZ()), c.was(b), c.now(b))) {
                    c.blocks.remove(place);
                    e.getKey().markNeedsSaving();
                    left--;
                } else {
                    waiting++;
                }
            }
            for (Mob m : List.copyOf(c.mobs)) {
                if (Rules.live(m.wish())) continue;
                c.mobs.remove(m);
                e.getKey().markNeedsSaving();
                Entity back = load(e.getValue(), m.data());
                if (back != null) e.getValue().spawnEntity(back);
            }
            // Somebody is standing where a block belongs: try again in a moment.
            if (waiting == 0) CHECK.remove(e.getKey());
            if (c.blocks.isEmpty() && c.mobs.isEmpty()) {
                e.getKey().removeAttached(CHUNK);
                HOLDING.remove(e.getKey());
            }
        }
    }

    /** False if it has to wait. Anything a player has built there since is left alone. */
    private static boolean restore(ServerWorld world, BlockPos pos, BlockState was, BlockState now) {
        BlockState is = world.getBlockState(pos);
        boolean untouched = is.isOf(now.getBlock()) || now.isAir() && (is.isAir() || is.getBlock() instanceof net.minecraft.block.FluidBlock || is.isOf(Blocks.FIRE));
        if (!untouched || is == was) return true;
        if (!was.getCollisionShape(world, pos).isEmpty() && !world.getEntitiesByClass(ServerPlayerEntity.class, new Box(pos), p -> !p.isSpectator()).isEmpty()) return false;
        // Without telling the neighbors, or half a flower would pop off before its other half is back.
        world.setBlockState(pos, was, net.minecraft.block.Block.NOTIFY_LISTENERS | net.minecraft.block.Block.FORCE_STATE);
        flow(world, pos);
        for (Direction d : Direction.values()) flow(world, pos.offset(d));
        return true;
    }

    private static void flow(ServerWorld world, BlockPos pos) {
        FluidState f = world.getFluidState(pos);
        if (!f.isEmpty()) world.scheduleFluidTick(pos, f.getFluid(), f.getFluid().getTickRate(world));
    }
}
