package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wishes about a piece of the world instead of a kind of block: "the chunk I am standing in disappeared", "everything
 * around me was lava", "there was a hole under me", "the pale garden didn't exist". Everything goes through Kept, so
 * wishing it back really brings it back. Chests stay (they'd take their contents with them), and so does bedrock,
 * or whatever fell down there would be gone for good.
 */
public final class Area {
    /** Which piece: "chunk", "around", "below", "block" (underfoot) or "look" (looked at), how big, and around whom ("" is the wisher). */
    public record Where(String shape, int size, String who) {}

    private static final String NAME = "(me|us|here|myself|my feet|my friends?|everyone|everybody|(?!the\\b|this\\b|that\\b|my\\b|it\\b|was\\b|were\\b)[a-z0-9_]{3,16})";
    private static final String STUFF = "(?:everything|every block|all (?:of )?(?:the )?(?:blocks|ground|land|terrain|stuff)|(?:the|this|that) (?:whole |entire )?(?:blocks?|ground|floor|land|terrain|area|world|place|dirt|stone|earth)|blocks|ground)";
    private static final Pattern CHUNK = Pattern.compile("\\b(?:(\\d{1,3}|two|three|four|five|six|seven|eight|nine|every|all|both)\\s+)?(?:of\\s+)?(?:the\\s+|my\\s+|this\\s+|that\\s+|these\\s+|[a-z0-9_]+'s\\s+)?(?:(?!was|were|slime)[a-z]+\\s+)?(chunks?)\\b(?!\\s+(?:of\\s+(?!(?:the |this )?(?:land|world|earth|ground|map))|load|border|error))");
    private static final Pattern GRID = Pattern.compile("\\b(\\d{1,2})\\s*(?:x|by)\\s*(\\d{1,2})\\s+(?:area of |square of )?chunks?\\b");
    private static final Pattern IN_CHUNK = Pattern.compile("\\bchunks?\\s+(?:that\\s+|where\\s+|which\\s+)?" + NAME + "\\s+(?:is|was|are|were)\\s+(?:standing\\s+|sitting\\s+)?(?:in|on|at|standing)\\b|\\b([a-z0-9_]{3,16})'s\\s+(?:whole\\s+)?chunk\\b");
    private static final Pattern AROUND = Pattern.compile("\\b" + STUFF + "\\s+(?:[a-z]+\\s+){0,3}?(?:around|near|surrounding|close to|next to)\\s+" + NAME);
    private static final Pattern RADIUS = Pattern.compile("\\b(\\d{1,3})[\\s-]*(?:blocks?|meters?|m)\\b");
    private static final Pattern WITHIN = Pattern.compile("\\b(?:everything|every block|all (?:of )?(?:the )?blocks|the (?:ground|land|terrain|world))\\b.*\\b(?:within|in a|for|radius)\\b");
    private static final Pattern THIS = Pattern.compile("\\b(?:this|that|the whole|the entire)\\s+(?:whole\\s+|entire\\s+|giant\\s+|big\\s+|huge\\s+|stupid\\s+|ugly\\s+)?(area|spot|place|mountain|hill|island|cave|house|building|field|valley|cliff|tower|wall|room|land|ravine)\\b");
    private static final Pattern BELOW = Pattern.compile("\\b(?:" + STUFF + "|(?:hole|pit))\\s+(?:[a-z]+\\s+){0,3}?(?:under|below|beneath|underneath)\\s+" + NAME
            + "|\\b(?:ground|floor|land)\\s+(?:that\\s+)?(?:i am|i'm|im|i was|we are|we're)\\s+(?:standing\\s+|walking\\s+)?on\\b");
    private static final Pattern BLOCK = Pattern.compile("\\bblock\\s+(?:that\\s+)?(?:i am|i'm|im|i was)\\s+(?:standing\\s+|walking\\s+)?on\\b|\\bblock\\s+(?:right\\s+|directly\\s+)?(?:under|below|beneath|underneath)\\s+(?:me|my feet)\\b");
    private static final Pattern LOOK = Pattern.compile("\\b(?:block|thing|what|whatever)\\s+(?:that\\s+)?(?:i am|i'm|im|i was)\\s+(?:looking|staring|pointing)\\s+at\\b");
    private static final Pattern GONE = Pattern.compile("\\b(?:gone|dis+ap+[ea]+r\\w*|vanish\\w*|delet\\w*|remov\\w*|eras\\w*|wiped|destroy\\w*|obliterated|nuked|explod\\w*|blew up|blow up|blown up|collapsed?|caved in|void|empty|didn'?t exist\\w*|did not exist\\w*|doesn'?t exist|never existed|not exist|"
            + "went away|broke|broken|shattered|hole|pit|sank|wasn'?t (?:here|there|real)|extinct)\\b");
    private static final Pattern BACK = Pattern.compile("\\b(?:back|again|return(?:ed)?|restored|fixed|filled(?: in)?(?! with)|closed|normal|(?:didn'?t|wouldn'?t|never|not|stop(?:ped)?)\\s+(?:dis+ap+\\w*|vanish\\w*|explod\\w*|delet\\w*))\\b");
    private static final Pattern INTO = Pattern.compile("\\b(?:was|were|turned?|turns|became|become|into|made (?:out )?of|full of|filled (?:up )?with|covered (?:in|with)|replaced (?:with|by)|be|to)\\b");
    private static final List<String> NUMBERS = List.of("two", "three", "four", "five", "six", "seven", "eight", "nine");

    private Area() {}

    /** The piece of the world a wish is about, or null. */
    public static Where in(String text) {
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\'');
        // Slimes come from those. Nobody wants one filled with slime.
        if (t.contains("slime chunk")) return null;
        Matcher m = CHUNK.matcher(t);
        if (m.find()) {
            Matcher grid = GRID.matcher(t), in = IN_CHUNK.matcher(t);
            String n = m.group(1);
            int size = grid.find() ? Integer.parseInt(grid.group(1)) * Integer.parseInt(grid.group(2)) : n == null ? m.group(2).equals("chunks") ? 9 : 1 : n.matches("\\d+") ? Integer.parseInt(n) : NUMBERS.contains(n) ? NUMBERS.indexOf(n) + 2 : n.equals("both") ? 2 : 25;
            return new Where("chunk", Math.max(1, Math.min(25, size)), in.find() ? who(in.group(1) != null ? in.group(1) : in.group(2)) : "");
        }
        if (LOOK.matcher(t).find()) return new Where("look", 1, "");
        if (BLOCK.matcher(t).find()) return new Where("block", 1, "");
        if ((m = BELOW.matcher(t)).find()) return new Where("below", 2, who(m.group(1)));
        Matcher r = RADIUS.matcher(t);
        int size = r.find() ? Math.max(1, Math.min(32, Integer.parseInt(r.group(1)))) : 0;
        if ((m = AROUND.matcher(t)).find()) return new Where("around", size > 0 ? size : 12, who(m.group(1)));
        if (size > 0 && WITHIN.matcher(t).find()) return new Where("around", size, "");
        if ((m = THIS.matcher(t)).find()) return new Where("around", Set.of("mountain", "island", "field", "valley", "ravine", "hill", "land").contains(m.group(1)) ? 24 : 12, "");
        return null;
    }

    private static String who(String said) {
        if (said == null || Set.of("me", "us", "here", "myself", "my feet", "i'm", "i am").contains(said)) return "";
        return said.startsWith("my friend") ? said : said.startsWith("every") ? "everyone" : said;
    }

    public static boolean isGone(String text) {
        return Things.isNothing(text) || GONE.matcher(text.toLowerCase(Locale.ROOT).replace('’', '\'')).find();
    }

    /** "The chunk came back" and "the hole was filled". */
    public static boolean isBack(String text) {
        return BACK.matcher(text.toLowerCase(Locale.ROOT).replace('’', '\'')).find();
    }

    /** What it should be made of from now on: a block, "air", or null if the wish doesn't say. */
    static String into(String text, String closest) {
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\''), side = null;
        Matcher m = INTO.matcher(t);
        while (m.find()) side = t.substring(m.end());
        if (side != null && !Things.isNothing(text)) {
            String s = side.replaceAll("[^a-z0-9_ ]", " ").trim();
            List<String> blocks = s.isEmpty() || s.split("\\s+").length > 5 ? List.of() : Things.blocks(s, false, "", "");
            if (!blocks.isEmpty() && !blocks.getFirst().equals(Things.GROUND)) return Things.one(blocks.getFirst());
            if (blocks.isEmpty() && !s.isEmpty() && s.split("\\s+").length <= 3 && !GONE.matcher(t).find() && !closest.isBlank() && Things.solid(closest) != null) return Things.solid(closest);
        }
        return isGone(text) ? "air" : null;
    }

    // --- Doing it ---

    private static final class Job {
        ServerWorld world;
        int wish, chunk, section = -1;
        BlockState into;
        String shape;
        int size;
        BlockPos at;
        List<ChunkPos> chunks;
    }

    /** How many blocks change per tick. A whole chunk takes about a third of a second. */
    private static final int PACE = 6000;
    /** How deep a biome is dug up. Enough to see where it was, not enough to die from the fall. */
    private static final int DEPTH = 8;
    private static final ArrayDeque<Job> JOBS = new ArrayDeque<>();

    /** Which biome wishes already dug here. */
    private static final AttachmentType<List<Integer>> DUG = AttachmentRegistry.createPersistent(Wishes.id("dug"), Codec.INT.listOf());

    private record Looked(int wish, String world, long chunk) {}

    private static final Set<Looked> LOOKED = new HashSet<>();

    /** Makes sure the saved data is registered before any world loads. */
    public static void init() {}

    public static void forget() {
        JOBS.clear();
        LOOKED.clear();
    }

    public static void start(Rule r, ServerPlayerEntity p) {
        Job j = new Job();
        j.world = p.getEntityWorld();
        j.wish = r.wish();
        j.into = r.thing().equals("air") ? Blocks.AIR.getDefaultState() : Registries.BLOCK.get(Identifier.ofVanilla(r.thing())).getDefaultState();
        j.shape = r.into();
        j.size = (int) r.amount();
        j.at = p.getBlockPos();
        if (j.shape.equals("look")) {
            if (!(p.raycast(80, 1, false) instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) return;
            j.at = hit.getBlockPos();
        } else if (j.shape.equals("block")) {
            j.at = p.getSteppingPos();
        }
        ChunkPos here = new ChunkPos(j.at);
        int wide = j.shape.equals("chunk") ? 3 : (j.size + 15) / 16 + 1;
        List<ChunkPos> all = new ArrayList<>();
        for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) all.add(new ChunkPos(here.x + x, here.z + z));
        BlockPos from = j.at;
        all.sort(Comparator.comparingDouble(c -> Math.hypot(c.getCenterX() - from.getX(), c.getCenterZ() - from.getZ()) - (c.equals(here) ? 1000 : 0)));
        j.chunks = j.shape.equals("chunk") ? all.subList(0, Math.min(j.size, all.size())) : all;
        JOBS.add(j);
    }

    private static boolean inside(Job j, int x, int y, int z) {
        int dx = x - j.at.getX(), dy = y - j.at.getY(), dz = z - j.at.getZ();
        return switch (j.shape) {
            case "chunk" -> true;
            case "around" -> dx * dx + dz * dz + dy * dy <= j.size * j.size;
            case "below" -> dy < 0 && dx * dx + dz * dz <= j.size * j.size + j.size;
            default -> dx == 0 && dy == 0 && dz == 0;
        };
    }

    public static void tick(MinecraftServer server) {
        int left = PACE;
        while (left > 0 && !JOBS.isEmpty()) {
            Job j = JOBS.peek();
            if (!Rules.live(j.wish) || j.chunk >= j.chunks.size()) {
                JOBS.poll();
                continue;
            }
            left -= step(j);
        }
        if (JOBS.isEmpty()) biomes(server);
    }

    /** One piece of 16 by 16 by 16, from the top down. */
    private static int step(Job j) {
        ChunkPos c = j.chunks.get(j.chunk);
        WorldChunk chunk = j.world.getChunk(c.x, c.z);
        if (j.section < 0) j.section = chunk.getSectionArray().length - 1;
        var section = chunk.getSection(j.section);
        int floor = ChunkSectionPos.getBlockCoord(chunk.sectionIndexToCoord(j.section)), done = 20;
        if (!section.isEmpty()) {
            done += 60;
            for (int y = 15; y >= 0; y--) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                BlockState s = section.getBlockState(x, y, z);
                if (s.isAir() || !inside(j, c.getStartX() + x, floor + y, c.getStartZ() + z)) continue;
                if (turn(j.world, new BlockPos(c.getStartX() + x, floor + y, c.getStartZ() + z), s, j.into, j.wish)) done++;
            }
        }
        if (--j.section < 0) j.chunk++;
        return done;
    }

    private static boolean turn(ServerWorld world, BlockPos at, BlockState was, BlockState into, int wish) {
        if (was.getHardness(world, at) < 0) return false;
        // Grass and flowers don't turn into blocks of their own, or the ground would be covered in bumps.
        if (!into.isAir() && was.getFluidState().isEmpty() && was.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN).isEmpty()) into = Blocks.AIR.getDefaultState();
        // Thousands of chests in one spot would stop the game. The ones in sight are enough.
        if (into.hasBlockEntity() && !exposed(world, at)) return false;
        return Kept.change(world, at, into, wish, 2);
    }

    private static boolean exposed(ServerWorld world, BlockPos at) {
        for (Direction d : Direction.values()) if (world.getBlockState(at.offset(d)).isAir()) return true;
        return false;
    }

    /** Digs up a biome or takes a structure down wherever players come near it, one chunk a tick. */
    private static void biomes(MinecraftServer server) {
        List<Rule> rules = new ArrayList<>(Rules.rules("biome_gone"));
        rules.addAll(Rules.rules("structure_gone"));
        if (rules.isEmpty()) {
            LOOKED.clear();
            return;
        }
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ServerWorld world = p.getEntityWorld();
            String name = world.getRegistryKey().getValue().toString();
            for (int ring = 0; ring <= 6; ring++) for (int x = -ring; x <= ring; x++) for (int z = -ring; z <= ring; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
                ChunkPos at = new ChunkPos(p.getChunkPos().x + x, p.getChunkPos().z + z);
                for (Rule r : rules) {
                    Looked key = new Looked(r.wish(), name, at.toLong());
                    if (LOOKED.contains(key)) continue;
                    WorldChunk chunk = world.getChunkManager().getWorldChunk(at.x, at.z);
                    if (chunk == null) continue;
                    LOOKED.add(key);
                    List<Integer> dug = chunk.getAttachedOrElse(DUG, List.of());
                    boolean built = r.act().equals("structure_gone");
                    if (dug.contains(r.wish()) || !(built ? Structures.isIn(world, at, r.thing()) : has(chunk, r.thing()))) continue;
                    List<Integer> now = new ArrayList<>(dug);
                    now.add(r.wish());
                    chunk.setAttached(DUG, now);
                    if (built) Structures.raze(world, at, r.thing(), r.wish());
                    else dig(world, chunk, r);
                    return;
                }
            }
        }
    }

    private static boolean has(WorldChunk chunk, String biome) {
        for (var s : chunk.getSectionArray()) if (s.getBiomeContainer().hasAny(b -> Biomes.matches(b, biome))) return true;
        return false;
    }

    private static void dig(ServerWorld world, WorldChunk chunk, Rule r) {
        BlockState air = Blocks.AIR.getDefaultState();
        int x0 = chunk.getPos().getStartX(), z0 = chunk.getPos().getStartZ();
        List<BlockPos> seen = new ArrayList<>();
        for (int i = 0; i < chunk.getSectionArray().length; i++) {
            var s = chunk.getSection(i);
            if (s.isEmpty() || !s.getBiomeContainer().hasAny(b -> Biomes.isInside(Biomes.id(b)) && Biomes.matches(b, r.thing()))) continue;
            int floor = ChunkSectionPos.getBlockCoord(chunk.sectionIndexToCoord(i));
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                if (s.getBlockState(x, y, z).isAir() || !Biomes.matches(s.getBiome(x >> 2, y >> 2, z >> 2), r.thing())) continue;
                BlockPos at = new BlockPos(x0 + x, floor + y, z0 + z);
                if (exposed(world, at)) seen.add(at);
            }
        }
        // Found first and taken after, or every block would uncover the next one.
        for (BlockPos at : seen) turn(world, at, world.getBlockState(at), air, r.wish());
        int top = ChunkSectionPos.getBlockCoord(chunk.sectionIndexToCoord(Math.max(0, chunk.getHighestNonEmptySection()))) + 15;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int solid = 0;
            boolean first = true;
            for (int y = top; y >= world.getBottomY() && solid < DEPTH; y--) {
                BlockPos at = new BlockPos(x0 + x, y, z0 + z);
                BlockState s = chunk.getBlockState(at);
                if (s.isAir()) continue;
                if (first) {
                    var biome = world.getBiome(at);
                    if (Biomes.isInside(Biomes.id(biome)) || !Biomes.matches(biome, r.thing())) break;
                    first = false;
                }
                // Trees and water go completely, the ground only for a few blocks.
                if (!s.isIn(BlockTags.LOGS) && !s.isIn(BlockTags.LEAVES) && s.isSolidBlock(world, at)) solid++;
                turn(world, at, s, air, r.wish());
            }
        }
    }
}
