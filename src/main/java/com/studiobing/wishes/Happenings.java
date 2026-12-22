package com.studiobing.wishes;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LodestoneTrackerComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.phase.PhaseType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.TeleportTarget;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.Structure;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Things that happen once: right now, or every time a player jumps, eats, sleeps and so on. */
public final class Happenings {
    /** Marks what the mod made, so it can stop before a crowd gets out of hand. */
    public static final String TAG = "wishes";
    private static final String BY = "wishes_by_";
    private static final int CROWD = 40;
    /** One thing setting off another setting off the first would never end. */
    private static boolean busy;
    private static final Map<String, Integer> LAST = new HashMap<>();

    /** The wish behind the explosion going off right now, 0 for ordinary ones. */
    private static int blast;

    private Happenings() {}

    public static void boom(ServerWorld world, Entity at, float power, int wish) {
        blast = wish;
        try {
            world.createExplosion(at instanceof ServerPlayerEntity ? null : at, at.getX(), at.getY(), at.getZ(), power, World.ExplosionSourceType.MOB);
        } finally {
            blast = 0;
        }
    }

    public static int blastWish(net.minecraft.world.explosion.Explosion e) {
        return blast > 0 ? blast : e.getEntity() == null ? 0 : madeBy(e.getEntity());
    }

    /** The wish that called this mob up, or 0. */
    public static int madeBy(Entity e) {
        for (String tag : e.getCommandTags()) if (tag.startsWith(BY)) return Integer.parseInt(tag.substring(BY.length()));
        return 0;
    }

    static void mark(Entity e, int wish) {
        e.addCommandTag(TAG);
        e.addCommandTag(BY + wish);
    }

    /** Something happened to {@code player}: run every rule waiting for it. */
    public static void fire(String when, ServerPlayerEntity player, LivingEntity other, String item) {
        List<Rule> rules = Rules.on(when);
        if (rules.isEmpty() || busy || player.isSpectator()) return;
        int now = player.getEntityWorld().getServer().getTicks();
        for (Rule r : List.copyOf(rules)) {
            if (!r.hits(player.getUuid())) continue;
            if (!about(r, item)) continue;
            String key = r.hashCode() + player.getUuidAsString();
            int gap = when.equals("touch") ? 30 : when.equals("walk") || when.equals("minute") || when.equals("death") ? 0 : 8;
            Integer last = LAST.get(key);
            if (last != null && now >= last && now - last < gap) continue;
            LAST.put(key, now);
            busy = true;
            try {
                run(r, player, player, null, other);
            } finally {
                busy = false;
            }
        }
    }

    /** Whether a rule that waits for one certain thing ("touch W hurt>pink_tulip") got that thing. */
    private static boolean about(Rule r, String what) {
        if (r.into().isEmpty()) return true;
        return switch (r.when()) {
            case "pickup" -> r.into().equals(what);
            case "mine", "touch" -> what != null && Things.sameBlock(r.into(), what);
            case "kill" -> what != null && Things.family(r.into(), "fish").contains(what);
            default -> true;
        };
    }

    public static void run(Rule r, ServerPlayerEntity p, ServerPlayerEntity wisher, Wish wish, LivingEntity other) {
        ServerWorld world = p.getEntityWorld();
        Random random = p.getRandom();
        double n = r.amount();
        switch (r.act()) {
            case "give_wish" -> {
                boolean whole = Belongings.stacks(wish) != null;
                for (ItemStack s : Things.stacks(wish, world.getRegistryManager())) {
                    // Dragon mode: "every item" is every item but the way to the End.
                    if (!whole && Dragon.banned(s)) continue;
                    if (whole) {
                        var inside = s.get(DataComponentTypes.CONTAINER);
                        if (inside != null) for (ItemStack i : inside.iterateNonEmpty()) Kept.gave(p, Traits.id(i), i.getCount(), r.wish());
                        Owed.give(p, s, s.getCount(), r.wish());
                        continue;
                    }
                    long all = Numbers.wanted(wish, s.getMaxCount());
                    // A stack of totems is one pile of 64. Tools can wear out, so those stay apart.
                    if (s.getMaxCount() == 1 && !s.isDamageable() && wish.says("stack")) s.set(DataComponentTypes.MAX_STACK_SIZE, 64);
                    Owed.give(p, s, all == 0 ? 1 : all, r.wish());
                }
            }
            case "give" -> p.getInventory().offerOrDrop(new ItemStack(Things.get(r.thing()), (int) n));
            case "xp" -> {
                p.addExperienceLevels((int) n);
                Kept.gave(p, "xp", (int) n, r.wish());
            }
            case "lose_xp" -> p.addExperienceLevels(-(int) n);
            case "spawn_pet" -> Owed.mobs(p, "pet", r.thing(), (long) n, 0, r.wish());
            case "spawn" -> spawn(p, r.thing(), (int) n, r.wish());
            case "horde" -> Owed.mobs(p, "mob", r.thing(), (long) n, r.into().isEmpty() ? 0 : Integer.parseInt(r.into()), r.wish());
            case "nothing" -> { }
            case "heal" -> {
                Traits.numbers(p, WishState.of(world.getServer()));
                p.setHealth(p.getMaxHealth());
            }
            case "normal_size" -> {
                WishState state = WishState.of(world.getServer());
                state.rules.removeIf(x -> x.act().equals("size") && x.hits(p.getUuid()) || x.act().equals("attribute") && x.thing().equals("scale") && x.hits(p.getUuid()));
                state.grown.keySet().removeIf(k -> k.startsWith(p.getUuidAsString()));
                state.markDirty();
            }
            case "cure" -> cure(p, r.thing());
            case "clear" -> Belongings.clear(p, r.thing(), r.wish());
            case "area" -> Area.start(r, p);
            case "ahead" -> {
                Vec3d to = p.getEntityPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(n));
                arrive(p, world, BlockPos.ofFloored(to), null, r.wish());
            }
            case "ignite" -> p.setOnFireFor((float) n);
            case "pour" -> pour(r, p, wish);
            case "fill" -> {
                // Every empty slot. Undoing the wish takes them all out again.
                var item = Things.get(r.thing());
                for (int i = 0; i < 36; i++) {
                    if (!p.getInventory().getStack(i).isEmpty()) continue;
                    p.getInventory().setStack(i, new ItemStack(item, item.getMaxCount()));
                    Kept.gave(p, r.thing(), item.getMaxCount(), r.wish());
                }
            }
            case "raining" -> {
                if (crowded(p)) return;
                for (int i = 0; i < n; i++) {
                    Entity e = Things.type(r.thing()).create(world, SpawnReason.EVENT);
                    if (e == null) continue;
                    e.refreshPositionAndAngles(p.getX() + random.nextInt(17) - 8, p.getY() + 22, p.getZ() + random.nextInt(17) - 8, 0, 0);
                    mark(e, r.wish());
                    world.spawnEntity(e);
                }
            }
            case "anvil" -> {
                BlockPos up = p.getBlockPos().up(16);
                if (world.getBlockState(up).isAir()) {
                    FallingBlockEntity a = FallingBlockEntity.spawnFromBlock(world, up, Blocks.ANVIL.getDefaultState());
                    a.setHurtEntities(1.0F, 12);
                    // It breaks on the ground: an anvil a minute would be 31 free iron a minute.
                    a.dropItem = false;
                    a.setDestroyedOnLanding();
                }
            }
            case "build" -> { if (r.thing().equals("house")) build(p, r.wish()); else Structures.build(p, r.thing(), r.wish()); }
            case "kill" -> p.kill(world);
            case "clear_ground" -> {
                // Every item lying anywhere loaded, not only around them. Whoever comes second finds nothing left.
                for (ServerWorld w : world.getServer().getWorlds()) {
                    List<net.minecraft.entity.ItemEntity> all = new ArrayList<>();
                    for (Entity e : w.iterateEntities()) if (e instanceof net.minecraft.entity.ItemEntity i && i.isAlive()) all.add(i);
                    for (var i : all) Kept.drop(w, i, r.wish());
                }
            }
            case "forget_bed" -> p.setSpawnPoint(null, false);
            case "leave" -> {
                // A second later, so "Granted" and the price still reach them first. Nothing keeps them out: coming back undoes it.
                String by = wisher == null || wisher == p ? "Wished away" : "Wished away by " + wisher.getGameProfile().name();
                Wishes.later(20, () -> { if (!p.isDisconnected()) p.networkHandler.disconnect(Text.literal(by)); });
            }
            case "kill_friend" -> { ServerPlayerEntity f = friend(p); if (f != null) f.kill(f.getEntityWorld()); }
            case "hurt" -> p.damage(world, world.getDamageSources().magic(), (float) n);
            case "hurt_friend" -> { ServerPlayerEntity f = friend(p); if (f != null) f.damage(f.getEntityWorld(), f.getEntityWorld().getDamageSources().magic(), (float) n); }
            case "explode" -> boom(world, p, (float) n, r.wish());
            case "lightning" -> {
                LightningEntity l = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.EVENT);
                if (l != null) {
                    l.refreshPositionAfterTeleport(p.getEntityPos());
                    // Only for show, since a real one starts fires that never come back. The hit is dealt here instead.
                    l.setCosmetic(true);
                    world.spawnEntity(l);
                    p.damage(world, world.getDamageSources().lightningBolt(), 5);
                    p.setOnFireFor(3);
                }
            }
            case "launch" -> launch(p, n);
            case "launch_friends" -> { for (ServerPlayerEntity f : friends(p)) launch(f, n); }
            case "scatter" -> scatter(p, (int) n);
            case "swap" -> {
                ServerPlayerEntity f = friend(p);
                if (f == null) return;
                ServerWorld w = f.getEntityWorld();
                Vec3d a = p.getEntityPos(), b = f.getEntityPos();
                move(p, w, b);
                move(f, world, a);
            }
            case "summon_friends" -> { for (ServerPlayerEntity f : friends(p)) move(f, world, p.getEntityPos()); }
            case "summon_to_wisher" -> { ServerPlayerEntity f = friend(p); if (f != null) move(p, f.getEntityWorld(), f.getEntityPos()); }
            case "to_spawn" -> goHome(p, true);
            case "go" -> {
                // "Tyler was next to me" brings Tyler to whoever wished it.
                if (!r.thing().equals("wisher")) go(p, r.thing(), r.into(), r.wish(), wish);
                else if (wisher != null && wisher != p) move(p, wisher.getEntityWorld(), wisher.getEntityPos());
            }
            case "find" -> find(p, r.thing());
            case "take" -> {
                ItemStack s = random(p);
                if (s != null) Kept.took(p, s.split(Math.max(1, s.getCount() / 4)), r.wish());
            }
            case "take_best" -> {
                ItemStack best = null;
                for (int i = 0; i < p.getInventory().size(); i++) {
                    ItemStack s = p.getInventory().getStack(i);
                    if (!s.isEmpty() && (best == null || s.getRarity().ordinal() * 100 + s.getMaxDamage() > best.getRarity().ordinal() * 100 + best.getMaxDamage())) best = s;
                }
                if (best != null) Kept.took(p, best.split(best.getCount()), r.wish());
            }
            case "rob" -> {
                ServerPlayerEntity f = friend(p);
                ItemStack s = f == null ? null : random(f);
                if (s != null) {
                    p.sendMessage(Text.literal("Stole " + s.getName().getString()), true);
                    f.sendMessage(Text.literal(p.getGameProfile().name() + " stole " + s.getName().getString()), true);
                    p.getInventory().offerOrDrop(s.split(s.getCount()));
                }
            }
            case "drop_hand" -> {
                ItemStack s = p.getInventory().getSelectedStack();
                if (!s.isEmpty()) p.dropItem(s.split(s.getCount()), false, true);
            }
            case "drop_all" -> p.getInventory().dropAll();
            case "break_armor" -> {
                for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                    ItemStack s = p.getEquippedStack(slot);
                    if (s.isDamageable()) s.damage(Math.max(1, s.getMaxDamage() / 8), p, slot);
                }
            }
            case "grow", "shrink" -> {
                WishState state = WishState.of(world.getServer());
                String key = p.getUuidAsString() + "#" + r.wish();
                state.grown.put(key, Math.max(0.1, Math.min(16, state.grown.getOrDefault(key, 1.0) * n)));
                state.markDirty();
            }
            case "respawn_bigger" -> {
                if (other == null || other instanceof ServerPlayerEntity || crowded(p)) return;
                double was = other.getAttributeValue(EntityAttributes.SCALE);
                // It has to end somewhere: after three times its size, dead means dead.
                if (was >= 3) return;
                Entity e = other.getType().create(world, SpawnReason.EVENT);
                if (!(e instanceof MobEntity m)) return;
                m.refreshPositionAndAngles(other.getX(), other.getY(), other.getZ(), other.getYaw(), 0);
                base(m.getAttributeInstance(EntityAttributes.SCALE), Math.min(3, was * 1.45));
                base(m.getAttributeInstance(EntityAttributes.MAX_HEALTH), m.getMaxHealth() * was * 1.5);
                m.setHealth(m.getMaxHealth());
                mark(m, r.wish());
                world.spawnEntity(m);
            }
            default -> Wishes.LOG.warn("Nothing knows how to {}", r.act());
        }
    }

    /** Things dropping out of the air around a player: lit TNT, anvils, lightning, arrows, fireballs or any item. */
    private static void pour(Rule r, ServerPlayerEntity p, Wish wish) {
        ServerWorld world = p.getEntityWorld();
        ItemStack item = Things.isSpecial(r.thing()) ? ItemStack.EMPTY : r.thing().equals("wish") && wish != null ? Things.stacks(wish, world.getRegistryManager()).stream().filter(x -> !Dragon.banned(x)).findFirst().orElse(ItemStack.EMPTY).copyWithCount(1) : new ItemStack(Things.get(r.thing()));
        long all = (long) r.amount();
        if (!item.isEmpty() && r.when().equals("now")) Kept.gave(p, Traits.id(item), (int) Math.min(Integer.MAX_VALUE, all), r.wish());
        Owed.pour(p, r.thing(), item, all, r.into().isEmpty() ? 12 : Integer.parseInt(r.into()), r.wish());
    }

    /** Lets one of them fall. The first bolt of lightning is the one that hits. */
    static void drop(ServerPlayerEntity p, String what, ItemStack item, int high, double wide, boolean first, int wish) {
        ServerWorld w = p.getEntityWorld();
        Random random = p.getRandom();
        double x = p.getX() + (random.nextDouble() * 2 - 1) * wide, z = p.getZ() + (random.nextDouble() * 2 - 1) * wide, y = p.getY() + high;
        Entity e;
        switch (what) {
            case "tnt" -> {
                var tnt = new net.minecraft.entity.TntEntity(w, x, y + 1, z, null);
                // Lit long enough to reach the ground first, or it would go off as a firework halfway down.
                tnt.setFuse(fall(high) + 30 + random.nextInt(30));
                e = tnt;
            }
            case "lightning" -> {
                LightningEntity l = EntityType.LIGHTNING_BOLT.create(w, SpawnReason.EVENT);
                if (l == null) return;
                l.setCosmetic(true);
                l.refreshPositionAfterTeleport(first ? p.getX() : x, p.getY(), first ? p.getZ() : z);
                if (first) p.damage(w, w.getDamageSources().lightningBolt(), 5);
                e = l;
            }
            case "anvil", "pointed_dripstone" -> {
                BlockPos at = BlockPos.ofFloored(x, y, z);
                if (!w.getBlockState(at).isAir()) return;
                BlockState s = what.equals("anvil") ? Blocks.ANVIL.getDefaultState() : Blocks.POINTED_DRIPSTONE.getDefaultState().with(net.minecraft.block.PointedDripstoneBlock.VERTICAL_DIRECTION, net.minecraft.util.math.Direction.DOWN);
                FallingBlockEntity a = FallingBlockEntity.spawnFromBlock(w, at, s);
                a.setHurtEntities(1.0F, 12);
                a.dropItem = false;
                a.setDestroyedOnLanding();
                return;
            }
            case "arrow" -> {
                var arrow = new net.minecraft.entity.projectile.ArrowEntity(w, x, y, z, new ItemStack(Items.ARROW), null);
                arrow.setVelocity(0, -1.6, 0);
                e = arrow;
            }
            case "fireball" -> {
                var ball = new net.minecraft.entity.projectile.FireballEntity(w, p, new Vec3d(0, -1, 0), 2);
                ball.setPosition(x, y, z);
                e = ball;
            }
            default -> {
                var drop = new net.minecraft.entity.ItemEntity(w, x, y, z, item.copy());
                drop.setPickupDelay(20);
                e = drop;
            }
        }
        mark(e, wish);
        w.spawnEntity(e);
    }

    /** Whether this player has something a cure would help with: a disease, a missing limb, "effect:poison" or "all". */
    static boolean canCure(ServerPlayerEntity p, String what) {
        if (what.startsWith("effect:")) return Effects.entry(what.substring(7)) != null && p.hasStatusEffect(Effects.entry(what.substring(7)));
        return !Ills.curable(p, List.of(what)).isEmpty();
    }

    private static void cure(ServerPlayerEntity p, String what) {
        WishState state = WishState.of(p.getEntityWorld().getServer());
        if (what.startsWith("effect:")) {
            String id = what.substring(7);
            state.rules.removeIf(r -> r.act().equals("effect") && r.thing().equals(id) && r.hits(p.getUuid()));
            if (Effects.entry(id) != null) p.removeStatusEffect(Effects.entry(id));
        } else {
            for (String id : Ills.curable(p, List.of(what))) {
                // The wish that gave it stays, only this part of it is over.
                state.rules.removeIf(r -> (r.act().equals("ill") && r.thing().equals(id) || r.act().equals("limb") && id.equals("limb:" + r.thing())) && r.hits(p.getUuid()));
                Ills.take(p, id);
            }
        }
        state.markDirty();
    }

    /** How many ticks something like TNT takes to fall this far. */
    static int fall(int blocks) {
        double speed = 0, far = 0;
        int ticks = 0;
        while (far < blocks && ticks < 1000) {
            speed += 0.04;
            far += speed;
            speed *= 0.98;
            ticks++;
        }
        return ticks;
    }

    private static void base(EntityAttributeInstance a, double value) {
        if (a != null) a.setBaseValue(value);
    }

    public static void launch(ServerPlayerEntity p, double up) {
        Vec3d v = p.getVelocity();
        p.setVelocity(v.x, up, v.z);
        p.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(p));
    }

    public static List<ServerPlayerEntity> friends(ServerPlayerEntity p) {
        List<ServerPlayerEntity> out = new ArrayList<>(p.getEntityWorld().getServer().getPlayerManager().getPlayerList());
        out.removeIf(f -> f == p || f.isSpectator() || !f.isAlive());
        return out;
    }

    private static ServerPlayerEntity friend(ServerPlayerEntity p) {
        List<ServerPlayerEntity> all = friends(p);
        return all.isEmpty() ? null : all.get(p.getRandom().nextInt(all.size()));
    }

    private static ItemStack random(ServerPlayerEntity p) {
        PlayerInventory inv = p.getInventory();
        List<ItemStack> full = new ArrayList<>();
        for (int i = 0; i < inv.size(); i++) if (!inv.getStack(i).isEmpty()) full.add(inv.getStack(i));
        return full.isEmpty() ? null : full.get(p.getRandom().nextInt(full.size()));
    }

    private static boolean crowded(ServerPlayerEntity p) {
        return p.getEntityWorld().getOtherEntities(p, new Box(p.getBlockPos()).expand(48), e -> e.getCommandTags().contains(TAG) && e.isAlive()).size() >= CROWD;
    }

    private static void spawn(ServerPlayerEntity p, String what, int n, int wish) {
        if (crowded(p)) return;
        boolean angry = what.equals("wolf_angry"), boss = what.equals("ender_dragon") || what.equals("wither");
        EntityType<?> type = Things.type(angry ? "wolf" : what);
        // One warden or boss at a time is plenty.
        if (boss || what.equals("warden")) n = 1;
        for (int i = 0; i < n; i++) {
            Entity e = spawnNear(p, type, boss ? 12 : 2, boss ? 24 : 7, wish);
            if (!(e instanceof WolfEntity) || angry) angry(p, e);
        }
    }

    static void angry(ServerPlayerEntity p, Entity e) {
        if (e instanceof EnderDragonEntity d) {
            d.refreshPositionAndAngles(p.getX(), p.getY() + 25, p.getZ(), 0, 0);
            d.setFightOrigin(p.getBlockPos());
            d.getPhaseManager().setPhase(PhaseType.HOLDING_PATTERN);
        }
        if (e instanceof MobEntity m) m.setTarget(p);
    }

    /** Somewhere to stand between {@code min} and {@code max} blocks from the player, at about their height. */
    public static Entity spawnNear(ServerPlayerEntity p, EntityType<?> type, int min, int max, int wish) {
        ServerWorld world = p.getEntityWorld();
        Random random = p.getRandom();
        BlockPos spot = p.getBlockPos();
        search:
        for (int tries = 0; tries < 24; tries++) {
            double angle = random.nextDouble() * Math.PI * 2, far = min + random.nextDouble() * (max - min);
            BlockPos at = BlockPos.ofFloored(p.getX() + Math.cos(angle) * far, p.getY(), p.getZ() + Math.sin(angle) * far);
            for (int dy = 3; dy >= -4; dy--) {
                BlockPos b = at.up(dy);
                if (world.getBlockState(b).getCollisionShape(world, b).isEmpty() && world.getBlockState(b.up()).getCollisionShape(world, b.up()).isEmpty()
                        && world.getBlockState(b.down()).isSideSolidFullSquare(world, b.down(), net.minecraft.util.math.Direction.UP)) {
                    spot = b;
                    break search;
                }
            }
        }
        Entity e = type.create(world, null, spot, SpawnReason.EVENT, true, false);
        if (e == null) return null;
        mark(e, wish);
        world.spawnEntity(e);
        return e;
    }

    public static void move(ServerPlayerEntity p, ServerWorld world, Vec3d to) {
        p.teleportTo(new TeleportTarget(world, to, Vec3d.ZERO, p.getYaw(), p.getPitch(), TeleportTarget.NO_OP));
        p.fallDistance = 0;
    }

    /** A random dry spot on the surface, or nearby underground where there is no surface. */
    private static void scatter(ServerPlayerEntity p, int far) {
        ServerWorld world = p.getEntityWorld();
        Random random = p.getRandom();
        for (int tries = 0; tries < 12; tries++) {
            int x = p.getBlockX() + random.nextInt(far * 2 + 1) - far, z = p.getBlockZ() + random.nextInt(far * 2 + 1) - far;
            if (world.getDimension().hasCeiling() || world.getRegistryKey() == World.END) {
                if (p.teleport(x, p.getY() + random.nextInt(17) - 8, z, true)) return;
                continue;
            }
            world.getChunk(x >> 4, z >> 4);
            BlockPos top = new BlockPos(x, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (!world.getFluidState(top.down()).isEmpty() && tries < 11) continue;
            move(p, world, Vec3d.ofBottomCenter(top));
            return;
        }
    }

    private static void goHome(ServerPlayerEntity p, boolean worldSpawn) {
        if (!worldSpawn) {
            p.teleportTo(p.getRespawnTarget(true, TeleportTarget.NO_OP));
            return;
        }
        ServerWorld world = p.getEntityWorld().getServer().getOverworld();
        BlockPos at = world.getSpawnPoint().globalPos().pos();
        world.getChunk(at);
        move(p, world, Vec3d.ofBottomCenter(world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at)));
    }

    /** Room for a player with something to stand on. */
    static boolean fits(ServerWorld world, BlockPos at) {
        BlockState feet = world.getBlockState(at), head = world.getBlockState(at.up());
        return feet.getCollisionShape(world, at).isEmpty() && head.getCollisionShape(world, at.up()).isEmpty() && feet.getFluidState().isEmpty() && head.getFluidState().isEmpty()
                && world.getBlockState(at.down()).isSideSolidFullSquare(world, at.down(), net.minecraft.util.math.Direction.UP);
    }

    /** Puts a player exactly here. Where there's only rock, a space their size is dug out first. {@code y} null is the surface. */
    private static void arrive(ServerPlayerEntity p, ServerWorld world, BlockPos to, Integer y, int wish) {
        world.getChunk(to);
        if (y != null) to = to.withY(y);
        for (BlockPos b : List.of(to, to.up())) {
            BlockState s = world.getBlockState(b);
            if (!s.getCollisionShape(world, b).isEmpty() && s.getHardness(world, b) >= 0) Kept.change(world, b, Blocks.AIR.getDefaultState(), wish, 2);
        }
        move(p, world, Vec3d.ofBottomCenter(to));
    }

    private static BlockPos top(ServerWorld world, int x, int z) {
        world.getChunk(x >> 4, z >> 4);
        if (!world.getDimension().hasCeiling()) return world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        for (int y = 118; y > 32; y--) if (fits(world, new BlockPos(x, y, z))) return new BlockPos(x, y, z);
        return new BlockPos(x, 70, z);
    }

    /** The roomiest dark place under the ground nearby. */
    private static BlockPos cave(ServerPlayerEntity p, ServerWorld world) {
        Random random = p.getRandom();
        BlockPos best = null;
        int most = 0;
        for (int far = 24; far <= 200 && most < 90; far += 44) for (int tries = 0; tries < 60; tries++) {
            int x = p.getBlockX() + random.nextInt(far * 2 + 1) - far, z = p.getBlockZ() + random.nextInt(far * 2 + 1) - far;
            world.getChunk(x >> 4, z >> 4);
            int up = Math.min(world.getTopY(Heightmap.Type.OCEAN_FLOOR, x, z) - 10, 100);
            for (int y = up; y > world.getBottomY() + 6; y--) {
                BlockPos at = new BlockPos(x, y, z);
                if (!fits(world, at)) continue;
                int room = 0;
                for (BlockPos b : BlockPos.iterate(at.add(-3, 0, -3), at.add(3, 3, 3))) if (world.getBlockState(b).isAir()) room++;
                if (room > most) {
                    most = room;
                    best = at;
                }
            }
        }
        return best;
    }

    private static void go(ServerPlayerEntity p, String place, String in, int id, Wish wish) {
        var server = p.getEntityWorld().getServer();
        if (place.startsWith("at:") || place.startsWith("by:")) {
            String[] n = place.substring(3).split(",", -1);
            boolean by = place.startsWith("by:");
            ServerWorld world = in.equals("the_nether") ? server.getWorld(World.NETHER) : in.equals("the_end") ? server.getWorld(World.END) : p.getEntityWorld();
            int x = Integer.parseInt(n[0]) + (by ? p.getBlockX() : 0), z = Integer.parseInt(n[2]) + (by ? p.getBlockZ() : 0);
            if (n[1].isEmpty()) move(p, world, Vec3d.ofBottomCenter(top(world, x, z)));
            else arrive(p, world, new BlockPos(x, 0, z), Integer.parseInt(n[1]) + (by ? p.getBlockY() : 0), id);
            return;
        }
        if (place.startsWith("biome:")) {
            String biome = place.substring(6);
            ServerWorld world = switch (Biomes.dimension(biome)) {
                case "nether" -> server.getWorld(World.NETHER);
                case "end" -> server.getWorld(World.END);
                default -> server.getOverworld();
            };
            var hit = world.locateBiome(b -> Biomes.matches(b, biome), p.getEntityWorld() == world ? p.getBlockPos() : BlockPos.ofFloored(p.getX() / 8, 64, p.getZ() / 8), 6400, 32, 64);
            if (hit == null) {
                p.sendMessage(Text.literal("Nothing like that nearby"), true);
                return;
            }
            BlockPos at = hit.getFirst();
            world.getChunk(at);
            if (Biomes.isInside(biome) && !world.getDimension().hasCeiling()) {
                for (int r = 0; r < 24; r++) for (int i = 0; i < 40; i++) {
                    BlockPos b = at.add(p.getRandom().nextInt(r * 2 + 1) - r, p.getRandom().nextInt(33) - 16, p.getRandom().nextInt(r * 2 + 1) - r);
                    if (fits(world, b)) {
                        move(p, world, Vec3d.ofBottomCenter(b));
                        return;
                    }
                }
                arrive(p, world, at, at.getY(), id);
                return;
            }
            move(p, world, Vec3d.ofBottomCenter(top(world, at.getX(), at.getZ())));
            return;
        }
        switch (place) {
            case "cave" -> {
                ServerWorld world = p.getEntityWorld().getRegistryKey() == World.OVERWORLD ? p.getEntityWorld() : server.getOverworld();
                BlockPos at = cave(p, world);
                if (at != null) move(p, world, Vec3d.ofBottomCenter(at));
                else arrive(p, world, p.getBlockPos(), 20, id);
            }
            case "bedrock" -> arrive(p, p.getEntityWorld(), p.getBlockPos(), p.getEntityWorld().getBottomY() + 5, id);
            case "border" -> {
                var edge = p.getEntityWorld().getWorldBorder();
                move(p, p.getEntityWorld(), Vec3d.ofBottomCenter(top(p.getEntityWorld(), (int) Math.floor(Math.min(edge.getBoundEast(), 29999984) - 2), p.getBlockZ())));
            }
            case "home" -> goHome(p, false);
            case "spawn" -> goHome(p, true);
            case "friend" -> {
                ServerPlayerEntity f = friends(p).stream().filter(x -> wish != null && wish.said() != null && wish.said().players().contains(x.getGameProfile().name())).findFirst().orElse(friend(p));
                if (f != null) move(p, f.getEntityWorld(), f.getEntityPos());
            }
            case "end_crystal" -> {
                ServerWorld end = server.getWorld(World.END);
                BlockPos from = p.getEntityWorld() == end ? p.getBlockPos() : BlockPos.ORIGIN;
                // Crystals still standing, as far as they're loaded. Otherwise the pillar one belongs on.
                Entity crystal = end.getEntitiesByType(EntityType.END_CRYSTAL, e -> true).stream().min(java.util.Comparator.comparingDouble(e -> e.squaredDistanceTo(Vec3d.ofCenter(from)))).orElse(null);
                BlockPos top = crystal != null ? crystal.getBlockPos().add(1, -1, 0) : net.minecraft.world.gen.feature.EndSpikeFeature.getSpikes(end).stream()
                        .map(s -> new BlockPos(s.getCenterX() + 1, s.getHeight(), s.getCenterZ())).min(java.util.Comparator.comparingDouble(from::getSquaredDistance)).orElse(new BlockPos(8, 70, 0));
                end.getChunk(top);
                move(p, end, Vec3d.ofBottomCenter(top));
            }
            case "ender_dragon" -> {
                ServerWorld end = server.getWorld(World.END);
                // Under the dragon if it's over land, or else on the main island next to the fountain.
                BlockPos at = end.getAliveEnderDragons().stream().findFirst().map(Entity::getBlockPos).orElse(new BlockPos(8, 0, 0));
                end.getChunk(at);
                if (end.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) < 30) end.getChunk(at = new BlockPos(8, 0, 0));
                move(p, end, Vec3d.ofBottomCenter(end.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at)));
            }
            case "the_end" -> {
                ServerWorld end = server.getWorld(World.END);
                net.minecraft.world.gen.feature.EndPlatformFeature.generate(end, BlockPos.ofFloored(ServerWorld.END_SPAWN_POS.toBottomCenterPos()).down(), true);
                move(p, end, ServerWorld.END_SPAWN_POS.toBottomCenterPos());
            }
            case "the_nether" -> {
                ServerWorld nether = server.getWorld(World.NETHER);
                BlockPos from = BlockPos.ofFloored(p.getX() / 8, 70, p.getZ() / 8);
                nether.getChunk(from);
                // Open air over solid ground, or a small room carved out where there is none.
                for (int y = 32; y < 118; y++) {
                    BlockPos b = from.withY(y);
                    if (nether.getBlockState(b).isAir() && nether.getBlockState(b.up()).isAir() && nether.getBlockState(b.down()).isSolidBlock(nether, b.down())) {
                        move(p, nether, Vec3d.ofBottomCenter(b));
                        return;
                    }
                }
                for (BlockPos b : BlockPos.iterate(from.add(-1, 0, -1), from.add(1, 2, 1))) nether.setBlockState(b, Blocks.AIR.getDefaultState());
                for (BlockPos b : BlockPos.iterate(from.add(-1, -1, -1), from.add(1, -1, 1))) nether.setBlockState(b, Blocks.OBSIDIAN.getDefaultState());
                move(p, nether, Vec3d.ofBottomCenter(from));
            }
            default -> {
                if (Things.mob(place) != null) {
                    ServerWorld here = p.getEntityWorld();
                    Entity near = here.getEntitiesByType(Things.type(place), Entity::isAlive).stream().min(java.util.Comparator.comparingDouble(p::squaredDistanceTo)).orElse(null);
                    // None around: then one comes here, which is the same thing.
                    if (near == null) spawnNear(p, Things.type(place), 2, 5, id);
                    else move(p, here, near.getEntityPos());
                    return;
                }
                Spot s = locate(p, place);
                if (s == null) {
                    scatter(p, 1000);
                    return;
                }
                s.world.getChunk(s.pos);
                BlockPos inside = Structures.inside(s.world, s.pos, place);
                if (inside != null) {
                    move(p, s.world, Vec3d.ofBottomCenter(inside));
                    return;
                }
                BlockPos top = s.world.getDimension().hasCeiling() ? s.pos.withY(70) : s.world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, s.pos);
                move(p, s.world, Vec3d.ofBottomCenter(top));
            }
        }
    }

    private record Spot(ServerWorld world, BlockPos pos) {}

    private static Spot locate(ServerPlayerEntity p, String place) {
        var server = p.getEntityWorld().getServer();
        ServerWorld world = Structures.worldOf(server, place);
        var registry = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE);
        Optional<? extends RegistryEntryList<Structure>> list = place.startsWith("#")
                ? registry.getOptional(TagKey.of(RegistryKeys.STRUCTURE, Identifier.ofVanilla(place.substring(1))))
                : registry.getOptional(RegistryKey.of(RegistryKeys.STRUCTURE, Identifier.ofVanilla(place))).map(e -> RegistryEntryList.of((RegistryEntry<Structure>) e));
        if (list.isEmpty()) return null;
        var hit = world.getChunkManager().getChunkGenerator().locateStructure(world, list.get(), p.getBlockPos(), 60, false);
        return hit == null ? null : new Spot(world, hit.getFirst());
    }

    /** The nearest block of this kind, or ore of this item, in the chunks around the player that are already loaded. */
    private static BlockPos nearestBlock(ServerPlayerEntity p, String what) {
        String base = what.replace("_ingot", "").replace("raw_", "").replace("lapis_lazuli", "lapis");
        java.util.Set<net.minecraft.block.Block> wanted = new java.util.HashSet<>();
        for (String id : List.of(what, base + "_ore", "deepslate_" + base + "_ore", "nether_" + base + "_ore", base.startsWith("netherite") ? "ancient_debris" : what)) {
            Identifier block = Identifier.ofVanilla(id);
            if (Registries.BLOCK.containsId(block)) wanted.add(Registries.BLOCK.get(block));
        }
        if (wanted.isEmpty()) return null;
        ServerWorld world = p.getEntityWorld();
        BlockPos best = null;
        for (int cx = -6; cx <= 6; cx++) for (int cz = -6; cz <= 6; cz++) {
            var chunk = world.getChunkManager().getWorldChunk(p.getChunkPos().x + cx, p.getChunkPos().z + cz);
            if (chunk == null) continue;
            var sections = chunk.getSectionArray();
            for (int i = 0; i < sections.length; i++) {
                if (sections[i].isEmpty() || !sections[i].hasAny(s -> wanted.contains(s.getBlock()))) continue;
                int floor = net.minecraft.util.math.ChunkSectionPos.getBlockCoord(chunk.sectionIndexToCoord(i));
                for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                    if (!wanted.contains(sections[i].getBlockState(x, y, z).getBlock())) continue;
                    BlockPos at = new BlockPos(chunk.getPos().getStartX() + x, floor + y, chunk.getPos().getStartZ() + z);
                    if (best == null || at.getSquaredDistance(p.getBlockPos()) < best.getSquaredDistance(p.getBlockPos())) best = at;
                }
            }
        }
        return best;
    }

    /** A compass that points at the place, plus its coordinates. */
    private static void find(ServerPlayerEntity p, String place) {
        if (place.startsWith("biome:")) {
            var hit = p.getEntityWorld().locateBiome(b -> Biomes.matches(b, place.substring(6)), p.getBlockPos(), 6400, 32, 64);
            point(p, Things.title(Things.words(place.substring(6))), hit == null ? null : new Spot(p.getEntityWorld(), hit.getFirst()), false);
            return;
        }
        BlockPos block = place.startsWith("#") ? null : nearestBlock(p, place);
        Spot s = block != null ? new Spot(p.getEntityWorld(), block) : place.equals("home") || place.equals("spawn") ? new Spot(p.getEntityWorld().getServer().getOverworld(), p.getEntityWorld().getServer().getOverworld().getSpawnPoint().globalPos().pos())
                : locate(p, place.equals("the_nether") ? "#ruined_portal" : place.equals("the_end") ? "stronghold" : place);
        point(p, Things.title(Things.words(place)), s, block != null);
    }

    private static void point(ServerPlayerEntity p, String name, Spot s, boolean exact) {
        if (s == null) {
            p.sendMessage(Text.literal("Nothing like that nearby"), true);
            return;
        }
        ItemStack compass = new ItemStack(Items.COMPASS);
        compass.set(DataComponentTypes.LODESTONE_TRACKER, new LodestoneTrackerComponent(Optional.of(GlobalPos.create(s.world.getRegistryKey(), s.pos)), false));
        compass.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name).setStyle(Style.EMPTY.withItalic(false)));
        p.sendMessage(Text.literal(name + ": " + s.pos.getX() + ", " + (exact ? s.pos.getY() + ", " : "") + s.pos.getZ()));
        p.getInventory().offerOrDrop(compass);
    }

    private static final List<String> HOUSES = List.of("plains/houses/plains_big_house_1", "plains/houses/plains_medium_house_1", "taiga/houses/taiga_medium_house_1",
            "savanna/houses/savanna_medium_house_1", "desert/houses/desert_medium_house_1", "snowy/houses/snowy_medium_house_1");

    private static void build(ServerPlayerEntity p, int wish) {
        ServerWorld world = p.getEntityWorld();
        var manager = world.getStructureTemplateManager();
        var house = manager.getTemplate(Identifier.ofVanilla("village/" + HOUSES.get(p.getRandom().nextInt(HOUSES.size())))).orElse(null);
        if (house == null) return;
        BlockPos at = p.getBlockPos().add(4, -1, -house.getSize().getZ() / 2);
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (BlockPos b : BlockPos.iterate(at, at.add(house.getSize()))) before.put(b.toImmutable(), world.getBlockState(b));
        for (BlockPos b : BlockPos.iterate(at.up(), at.add(house.getSize()))) world.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        house.place(world, at, at, new StructurePlacementData(), p.getRandom(), 2);
        // Village houses are made of puzzle pieces; the joints would show as jigsaw blocks.
        for (BlockPos b : BlockPos.iterate(at, at.add(house.getSize()))) {
            BlockState s = world.getBlockState(b);
            if (s.isOf(Blocks.JIGSAW)) world.setBlockState(b, b.getY() == at.getY() ? Blocks.OAK_PLANKS.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        }
        before.forEach((b, was) -> {
            if (world.getBlockState(b) != was && !was.hasBlockEntity()) Kept.note(world, b, was, world.getBlockState(b), wish);
        });
    }
}
