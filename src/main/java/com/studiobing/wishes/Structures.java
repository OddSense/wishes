package com.studiobing.wishes;

import com.studiobing.wishes.mixin.MonumentAccessor;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.block.NetherPortalBlock;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.OceanMonumentGenerator;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePiecesList;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.Structure;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the game's own structures, any of them, right in front of a player: "I wish there was an ancient city here".
 * The ones that belong deep underground or in another dimension are lifted up to where the player stands.
 */
public final class Structures {
    /** These find the ground by themselves. */
    private static final Set<String> ON_GROUND = Set.of("village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga", "pillager_outpost", "igloo", "desert_pyramid", "jungle_pyramid", "swamp_hut", "mansion",
            "shipwreck", "shipwreck_beached", "ocean_ruin_cold", "ocean_ruin_warm", "buried_treasure", "end_city");
    /** These only build where there's ground already, so their first room opens up under the player's feet instead. */
    private static final Set<String> IN_GROUND = Set.of("stronghold", "mineshaft", "mineshaft_mesa");

    /** What people call them, the longest and most special names first. "#village" is any of the five. */
    private static final Map<String, String> NAMES = new LinkedHashMap<>();
    static {
        name("ancient_city", "ancient cit(?:y|ies)|deep dark cit(?:y|ies)|warden cit(?:y|ies)");
        name("end_city", "end(?:er)? (?:cit(?:y|ies)|ships?)|elytra ships?");
        name("bastion_remnant", "(?:nether )?bastions?(?: remnants?)?|piglin (?:castle|bastion|fort)s?");
        name("fortress", "nether (?:fortress(?:es)?|forts?|castles?)|fortress(?:es)?");
        name("stronghold", "strongholds?|end portal rooms?");
        name("mineshaft_mesa", "(?:mesa|badlands?) mine ?shafts?");
        name("mineshaft", "(?:abandoned )?mine ?shafts?");
        name("monument", "(?:ocean |underwater |guardian |water )(?:monuments?|temples?)|monuments?");
        name("mansion", "(?:wood ?land |illager )?mansions?|castles?|palaces?");
        name("igloo", "igloos?|eagloos?");
        name("jungle_pyramid", "jungle (?:temples?|pyramids?)");
        name("desert_pyramid", "(?:desert )?(?:pyramids?|temples?)");
        name("swamp_hut", "(?:witch(?:'?s|es)?|swamp) (?:huts?|houses?|homes?)");
        name("pillager_outpost", "(?:pillager |illager )?out ?posts?|pillager towers?|watch ?towers?");
        name("trial_chambers", "tr(?:ia|ai)l (?:chambers?|dungeons?|spawner rooms?)|dungeons?");
        name("trail_ruins", "tr(?:ai|ia)l ruins?");
        name("ocean_ruin_warm", "warm (?:ocean |underwater )?ruins?");
        name("ocean_ruin_cold", "(?:cold )?(?:ocean|underwater) ruins?");
        name("shipwreck_beached", "beached ship ?wrecks?");
        name("shipwreck", "ship ?wreck(?:s|ed ships?)?|(?:sunken|pirate|wrecked) ships?");
        name("nether_portal", "(?:working |lit |active )?nether portals?");
        name("end_portal", "(?:working |lit |active )?end portals?(?! frames?)");
        name("#ruined_portal", "(?:ruined|broken|destroyed) (?:nether )?portals?");
        name("nether_fossil", "(?:nether )?fossils?");
        name("buried_treasure", "buried treasures?");
        name("village_plains", "plains villages?");
        name("village_desert", "desert villages?");
        name("village_savanna", "savannah? villages?");
        name("village_snowy", "(?:snow|snowy|ice) villages?");
        name("village_taiga", "(?:taiga|spruce) villages?");
        name("#village", "(?:abandoned |zombie |villager )?villages?");
    }
    private static final Pattern ANY = Pattern.compile("(?<![a-z])(?<!hero of |hero of the )(?:" + String.join("|", NAMES.keySet()) + ")(?![a-z])(?!\\s+(?:trades?|maps?|bricks?|people|chickens?|music|discs?|keys?|loot|blocks?))");

    private static void name(String id, String ways) {
        NAMES.put(ways, id);
    }

    static Matcher said(String text) {
        return ANY.matcher(text.toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    /** The structure a wish names, or null. */
    static String in(String text) {
        Matcher m = said(text);
        if (!m.find()) return null;
        for (var e : NAMES.entrySet()) if (m.group().matches(e.getKey())) return e.getValue();
        return null;
    }

    static java.util.Collection<String> all() {
        return NAMES.values();
    }

    private record Job(ServerWorld world, StructureStart start, List<ChunkPos> chunks, int wish) {}

    private static final ArrayDeque<Job> JOBS = new ArrayDeque<>();
    /** The wish whose structure is going up right now, so everyone living in it leaves with it again. */
    private static int placing;

    private Structures() {}

    static void forget() {
        JOBS.clear();
    }

    static int placing() {
        return placing;
    }

    static ServerWorld worldOf(MinecraftServer server, String id) {
        return server.getWorld(switch (id) {
            case "fortress", "bastion_remnant", "nether_fossil", "ruined_portal_nether" -> World.NETHER;
            case "end_city" -> World.END;
            default -> World.OVERWORLD;
        });
    }

    /** Every structure a name stands for: "#village" is all five kinds. */
    static List<RegistryEntry<Structure>> find(ServerWorld world, String name) {
        var registry = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE);
        if (name.startsWith("#")) return registry.getOptional(TagKey.of(RegistryKeys.STRUCTURE, Identifier.ofVanilla(name.substring(1)))).map(l -> l.stream().toList()).orElse(List.of());
        return registry.getOptional(RegistryKey.of(RegistryKeys.STRUCTURE, Identifier.ofVanilla(name))).map(e -> List.of((RegistryEntry<Structure>) e)).orElse(List.of());
    }

    private static String id(RegistryEntry<Structure> s) {
        return s.getKey().map(k -> k.getValue().getPath()).orElse("");
    }

    private static StructureStart create(ServerWorld world, RegistryEntry<Structure> s, ChunkPos at, long seed) {
        var manager = world.getChunkManager();
        return s.value().createStructureStart(s, world.getRegistryKey(), world.getRegistryManager(), manager.getChunkGenerator(), manager.getChunkGenerator().getBiomeSource(), manager.getNoiseConfig(),
                world.getStructureTemplateManager(), seed, at, 0, world, b -> true);
    }

    public static void build(ServerPlayerEntity p, String name, int wish) {
        ServerWorld world = p.getEntityWorld();
        if (name.endsWith("_portal") && !name.startsWith("#")) {
            portal(p, name.equals("end_portal"), wish);
            return;
        }
        List<RegistryEntry<Structure>> kinds = find(world, name);
        if (kinds.isEmpty()) {
            Wishes.LOG.warn("No structure called {}", name);
            return;
        }
        RegistryEntry<Structure> kind = kinds.get(p.getRandom().nextInt(kinds.size()));
        // A village in the style of where it stands looks right.
        for (var k : kinds) if (k.value().getValidBiomes().contains(world.getBiome(p.getBlockPos()))) kind = k;
        String id = id(kind);
        long seed = world.getSeed() ^ wish * 0x9E3779B97F4A7C15L;
        Direction ahead = p.getHorizontalFacing();
        ChunkPos here = p.getChunkPos();
        StructureStart start = null;
        boolean lifted = !ON_GROUND.contains(id);
        if (!id.equals("monument")) {
            start = create(world, kind, here, seed);
            if (start.hasChildren() && !lifted) {
                // Far enough ahead that no wall ends up around the player.
                BlockBox box = start.getBoundingBox();
                int back = ahead.getAxis() == Direction.Axis.X ? box.getBlockCountX() : box.getBlockCountZ();
                ChunkPos front = new ChunkPos(here.x + ahead.getOffsetX() * (back / 32 + 1), here.z + ahead.getOffsetZ() * (back / 32 + 1));
                StructureStart there = create(world, kind, front, seed);
                if (there.hasChildren()) start = there;
            }
            if (!start.hasChildren()) start = fromHome(p, kind, id, seed);
        }
        List<StructurePiece> pieces = new ArrayList<>();
        if (id.equals("monument")) {
            // It only comes in deep oceans, so it's put together by hand.
            var base = new OceanMonumentGenerator.Base(Random.create(seed), p.getBlockX(), p.getBlockZ(), Direction.Type.HORIZONTAL.random(p.getRandom()));
            pieces.add(base);
        } else if (start != null && start.hasChildren()) {
            pieces.addAll(start.getChildren());
            lifted |= start.getReferences() < 0;
        }
        if (pieces.isEmpty()) {
            Wishes.LOG.warn("{} doesn't fit anywhere near {}", id, p.getBlockPos());
            return;
        }
        if (lifted) {
            BlockBox box = new StructurePiecesList(pieces).getBoundingBox();
            boolean sunk = IN_GROUND.contains(id);
            if (sunk) box = pieces.getFirst().getBoundingBox();
            int half = (ahead.getAxis() == Direction.Axis.X ? box.getBlockCountX() : box.getBlockCountZ()) / 2 + 4;
            BlockPos middle = new BlockPos((box.getMinX() + box.getMaxX()) / 2, 0, (box.getMinZ() + box.getMaxZ()) / 2), to = p.getBlockPos().offset(ahead, half);
            int dx = to.getX() - middle.getX(), dz = to.getZ() - middle.getZ(), dy = sunk ? p.getBlockY() - 1 - box.getMaxY() : p.getBlockY() - 1 - box.getMinY();
            for (StructurePiece piece : pieces) {
                piece.translate(dx, dy, dz);
                if (piece instanceof MonumentAccessor m) for (Object room : m.wishes$children()) ((StructurePiece) room).translate(dx, dy, dz);
            }
        }
        StructureStart ready = new StructureStart(kind.value(), here, 0, new StructurePiecesList(pieces));
        BlockBox box = ready.getBoundingBox();
        List<ChunkPos> chunks = new ArrayList<>();
        for (int x = box.getMinX() >> 4; x <= box.getMaxX() >> 4; x++) for (int z = box.getMinZ() >> 4; z <= box.getMaxZ() >> 4; z++) chunks.add(new ChunkPos(x, z));
        chunks.sort(Comparator.comparingInt(c -> c.getChebyshevDistance(here)));
        JOBS.add(new Job(world, ready, chunks, wish));
    }

    /** Not structures in the game's eyes, but in everybody else's. */
    private static void portal(ServerPlayerEntity p, boolean end, int wish) {
        ServerWorld world = p.getEntityWorld();
        Direction ahead = p.getHorizontalFacing(), side = ahead.rotateYClockwise();
        BlockPos at = p.getBlockPos().offset(ahead, 4);
        if (end) {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                boolean edge = Math.abs(x) == 2 || Math.abs(z) == 2;
                if (Math.abs(x) == 2 && Math.abs(z) == 2) continue;
                BlockState s = !edge ? Blocks.END_PORTAL.getDefaultState() : Blocks.END_PORTAL_FRAME.getDefaultState().with(EndPortalFrameBlock.EYE, true)
                        .with(EndPortalFrameBlock.FACING, x == 2 ? Direction.WEST : x == -2 ? Direction.EAST : z == 2 ? Direction.NORTH : Direction.SOUTH);
                put(world, at.add(x, 0, z), s, wish);
            }
            return;
        }
        for (int x = -1; x <= 2; x++) for (int y = -1; y <= 3; y++) {
            boolean edge = x == -1 || x == 2 || y == -1 || y == 3;
            if (edge) put(world, at.offset(side, x).up(y), Blocks.OBSIDIAN.getDefaultState(), wish);
        }
        for (int x = 0; x <= 1; x++) for (int y = 0; y <= 2; y++) put(world, at.offset(side, x).up(y), Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS, side.getAxis()), wish);
    }

    private static void put(ServerWorld world, BlockPos at, BlockState s, int wish) {
        BlockState was = world.getBlockState(at);
        if (was.hasBlockEntity()) return;
        Kept.note(world, at, was, s, wish);
        // Quietly, or half a portal would go out before the other half is there.
        world.setBlockState(at, s, 2 | 16);
    }

    /** Somewhere to stand inside the structure at this place, or null. An ancient city is no use from up on the grass. */
    static BlockPos inside(ServerWorld world, BlockPos found, String name) {
        List<RegistryEntry<Structure>> kinds = find(world, name);
        for (StructureStart s : world.getStructureAccessor().getStructureStarts(new ChunkPos(found), x -> kinds.stream().anyMatch(k -> k.value() == x))) {
            if (kinds.stream().anyMatch(k -> ON_GROUND.contains(id(k)))) return null;
            for (StructurePiece piece : s.getChildren()) {
                BlockBox box = piece.getBoundingBox();
                BlockPos middle = box.getCenter();
                world.getChunk(middle);
                for (int r = 0; r <= 6; r++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
                    for (int y = box.getMinY() + 1; y < box.getMaxY(); y++) {
                        BlockPos at = new BlockPos(middle.getX() + x, y, middle.getZ() + z);
                        if (box.contains(at) && Happenings.fits(world, at)) return at;
                    }
                }
            }
        }
        return null;
    }

    /** What belongs to the land rather than the building standing on it. */
    private static final Set<String> LAND = Set.of("dirt", "grass_block", "coarse_dirt", "podzol", "stone", "deepslate", "sand", "red_sand", "gravel", "granite", "diorite", "andesite", "tuff", "snow", "snow_block", "netherrack", "water", "lava", "end_stone", "clay", "ice", "short_grass", "tall_grass",
            "sculk", "calcite", "dripstone_block", "basalt", "blackstone", "soul_sand", "soul_soil", "magma_block");

    static boolean isIn(ServerWorld world, ChunkPos chunk, String name) {
        List<RegistryEntry<Structure>> kinds = find(world, name);
        return !world.getStructureAccessor().getStructureStarts(chunk, x -> kinds.stream().anyMatch(k -> k.value() == x)).isEmpty();
    }

    /** Takes a structure's part of this chunk away. Chests stay where they are, with everything in them. */
    static void raze(ServerWorld world, ChunkPos chunk, String name, int wish) {
        List<RegistryEntry<Structure>> kinds = find(world, name);
        for (StructureStart s : world.getStructureAccessor().getStructureStarts(chunk, x -> kinds.stream().anyMatch(k -> k.value() == x))) for (StructurePiece piece : s.getChildren()) {
            BlockBox b = piece.getBoundingBox();
            for (int x = Math.max(b.getMinX(), chunk.getStartX()); x <= Math.min(b.getMaxX(), chunk.getEndX()); x++) for (int z = Math.max(b.getMinZ(), chunk.getStartZ()); z <= Math.min(b.getMaxZ(), chunk.getEndZ()); z++) for (int y = b.getMaxY(); y >= b.getMinY(); y--) {
                BlockPos at = new BlockPos(x, y, z);
                BlockState was = world.getBlockState(at);
                if (was.isAir() || was.getHardness(world, at) < 0 || LAND.contains(net.minecraft.registry.Registries.BLOCK.getId(was.getBlock()).getPath())) continue;
                Kept.change(world, at, Blocks.AIR.getDefaultState(), wish, 2 | 16);
            }
        }
    }

    /** Some are picky about where they stand. Then the nearest real one is copied over from the dimension it belongs in. */
    private static StructureStart fromHome(ServerPlayerEntity p, RegistryEntry<Structure> kind, String id, long seed) {
        ServerWorld home = worldOf(p.getEntityWorld().getServer(), id);
        var hit = home.getChunkManager().getChunkGenerator().locateStructure(home, RegistryEntryList.of(kind), p.getBlockPos(), 60, false);
        if (hit == null) return null;
        StructureStart real = create(home, kind, new ChunkPos(hit.getFirst()), home.getSeed());
        return real.hasChildren() ? new StructureStart(kind.value(), real.getPos(), -1, new StructurePiecesList(real.getChildren())) : null;
    }

    /** A few chunks per tick, nearest first, so it rises in front of the player instead of freezing the game. */
    static void tick() {
        long until = System.nanoTime() + 15_000_000;
        while (!JOBS.isEmpty() && System.nanoTime() < until) {
            Job j = JOBS.peek();
            if (j.chunks.isEmpty() || !Rules.live(j.wish)) {
                JOBS.poll();
                continue;
            }
            place(j, j.chunks.removeFirst());
        }
    }

    private static void place(Job j, ChunkPos c) {
        ServerWorld world = j.world;
        var chunk = world.getChunk(c.x, c.z);
        BlockBox all = j.start.getBoundingBox(), slice = new BlockBox(c.getStartX(), world.getBottomY(), c.getStartZ(), c.getEndX(), world.getTopYInclusive(), c.getEndZ());
        if (j.start.getChildren().stream().noneMatch(p -> p.getBoundingBox().intersects(slice))) return;
        // Pillars reach down to the ground, so what's below counts too.
        int low = Math.max(world.getBottomY(), all.getMinY() - 64), high = Math.min(world.getTopYInclusive(), all.getMaxY() + 8);
        BlockState[] before = new BlockState[(high - low + 1) * 256];
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int y = low, i = 0; y <= high; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) before[i++] = chunk.getBlockState(at.set(c.getStartX() + x, y, c.getStartZ() + z));
        placing = j.wish;
        try {
            j.start.place(world, world.getStructureAccessor(), world.getChunkManager().getChunkGenerator(), world.getRandom(), slice, c);
        } catch (RuntimeException e) {
            Wishes.LOG.warn("Part of a structure didn't fit", e);
        } finally {
            placing = 0;
        }
        for (int y = low, i = 0; y <= high; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            BlockState was = before[i++], now = chunk.getBlockState(at.set(c.getStartX() + x, y, c.getStartZ() + z));
            if (was != now && !was.hasBlockEntity()) Kept.note(world, at.toImmutable(), was, now, j.wish);
        }
    }
}
