package com.studiobing.wishes;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * "I wish every block was infested". Works like the Infested World mod: whatever gets mined lets a silverfish out and
 * still drops, and hurting one makes a few more burst out of the blocks around it. Any other mob can live in there too,
 * and it can be any one kind of block ("all spruce logs"), several of them, or a single block somewhere.
 */
final class Infest {
    private static final String TAG = "wishes_infested";

    private Infest() {}

    static void mined(ServerPlayerEntity p, BlockPos pos, BlockState was) {
        if (Rules.rules("infested").isEmpty() || was.isAir() || !(p.getEntityWorld() instanceof ServerWorld world)) return;
        Set<String> came = new HashSet<>();
        // Newest first. Two wishes about the same block and mob still let out one.
        for (Rule r : Rules.rules("infested").reversed()) {
            if (r.hits(p.getUuid()) && livesIn(r, world, pos, was) && came.add(r.thing())) out(world, pos, r.thing(), r.wish());
        }
    }

    private static boolean livesIn(Rule r, ServerWorld world, BlockPos pos, BlockState s) {
        // Grass and flowers have nowhere to hide in, unless somebody wished for exactly that.
        if (r.into().isEmpty()) return !s.getCollisionShape(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN).isEmpty();
        return r.into().startsWith("@") ? r.into().equals(spot(world, pos)) : Things.sameBlock(r.into(), Registries.BLOCK.getId(s.getBlock()).getPath());
    }

    /** One single block, written so that it fits in a rule. */
    private static String spot(ServerWorld world, BlockPos pos) {
        return "@" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "," + world.getRegistryKey().getValue();
    }

    /** "This block": the one they look at, or else the one they stand on. */
    static String spot(ServerPlayerEntity p, boolean look) {
        HitResult seen = look ? p.raycast(20, 0, false) : null;
        return spot(p.getEntityWorld(), seen instanceof BlockHitResult b && seen.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : p.getSteppingPos());
    }

    private static void out(ServerWorld world, BlockPos pos, String mob, int wish) {
        Entity e = Things.type(mob).create(world, SpawnReason.TRIGGERED);
        if (e == null) return;
        e.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, world.random.nextFloat() * 360, 0);
        Happenings.mark(e, wish);
        e.addCommandTag(TAG);
        world.spawnEntity(e);
        if (e instanceof MobEntity m) m.playSpawnEffects();
    }

    /** One of them got hurt and lived: its friends come to help, right through the walls. */
    static void hurt(LivingEntity e) {
        if (!e.isAlive() || !e.getCommandTags().contains(TAG) || !(e.getEntityWorld() instanceof ServerWorld world)) return;
        int wish = Happenings.madeBy(e);
        if (!Rules.live(wish) || world.getServer().getAverageTickTime() > 60) return;
        String mob = Registries.ENTITY_TYPE.getId(e.getType()).getPath();
        // Only out of the blocks they live in.
        List<Rule> homes = Rules.rules("infested").stream().filter(r -> r.wish() == wish && r.thing().equals(mob)).toList();
        var random = world.random;
        int more = 1 + random.nextInt(3);
        for (int tries = 0; tries < 80 && more > 0; tries++) {
            BlockPos at = e.getBlockPos().add(random.nextInt(11) - 5, random.nextInt(7) - 3, random.nextInt(11) - 5);
            BlockState s = world.getBlockState(at);
            if (s.isAir() || s.hasBlockEntity() || s.getHardness(world, at) < 0 || !s.isSolidBlock(world, at) || homes.stream().noneMatch(r -> livesIn(r, world, at, s))) continue;
            Kept.note(world, at, s, Blocks.AIR.getDefaultState(), wish);
            world.breakBlock(at, false);
            out(world, at, mob, wish);
            more--;
        }
    }
}
