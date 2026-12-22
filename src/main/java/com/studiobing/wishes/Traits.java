package com.studiobing.wishes;

import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything about a player that stays changed: size, speed, what hurts, what doesn't, what their feet do to the floor. */
public final class Traits {
    /** What was true last tick, to notice crouching, landing and walking. */
    private static final class Before {
        boolean crouching, inAir, canFly;
        double fall, walked;
        Vec3d pos;
        int air = 300;
    }

    private static final Map<UUID, Before> BEFORE = new HashMap<>();
    private static final Map<String, RegistryEntry<EntityAttribute>> NUMBERS = Map.of(
            "speed", EntityAttributes.MOVEMENT_SPEED, "jump", EntityAttributes.JUMP_STRENGTH, "gravity", EntityAttributes.GRAVITY,
            "damage", EntityAttributes.ATTACK_DAMAGE, "mining", EntityAttributes.BLOCK_BREAK_SPEED, "hearts", EntityAttributes.MAX_HEALTH,
            "falldmg", EntityAttributes.FALL_DAMAGE_MULTIPLIER);

    private Traits() {}

    public static void forget() {
        BEFORE.clear();
    }

    public static void tick(MinecraftServer server) {
        int now = server.getTicks();
        WishState state = WishState.of(server);
        for (ServerPlayerEntity p : List.copyOf(server.getPlayerManager().getPlayerList())) {
            if (!p.isAlive() || p.isSpectator()) continue;
            Before b = BEFORE.computeIfAbsent(p.getUuid(), k -> new Before());
            moves(p, b);
            if (now % 10 == 0) numbers(p, state);
            if (now % 20 == 0) slow(p, b, now);
            body(p, b, now);
        }
    }

    private static void moves(ServerPlayerEntity p, Before b) {
        if (!Rules.on("touch").isEmpty() && p.age % 4 == 0) {
            for (BlockPos at : List.of(p.getBlockPos(), p.getSteppingPos())) {
                BlockState s = p.getEntityWorld().getBlockState(at);
                if (!s.isAir()) Happenings.fire("touch", p, null, Registries.BLOCK.getId(s.getBlock()).getPath());
            }
        }
        Vec3d pos = p.getEntityPos();
        if (p.isSneaking() && !b.crouching) {
            Happenings.fire("crouch", p, null, null);
            Rule creeper = Rules.rule(p.getUuid(), "acts_like", r -> r.thing().equals("creeper"));
            if (creeper != null) Happenings.boom(p.getEntityWorld(), p, 3, creeper.wish());
        }
        if (b.inAir && p.isOnGround() && b.fall > 2.5) {
            Happenings.fire("land", p, null, null);
        }
        if (b.pos != null && p.isOnGround()) {
            double moved = Math.hypot(pos.x - b.pos.x, pos.z - b.pos.z);
            if (moved < 5) b.walked += moved;
            if (b.walked >= 10) {
                b.walked = 0;
                Happenings.fire("walk", p, null, null);
            }
        }
        b.crouching = p.isSneaking();
        b.inAir = !p.isOnGround();
        b.fall = p.isOnGround() ? 0 : Math.max(b.fall, p.fallDistance);
        b.pos = pos;
    }

    static void numbers(ServerPlayerEntity p, WishState state) {
        NUMBERS.forEach((act, attribute) -> set(p, attribute, act, Rules.times(p, act)));
        set(p, EntityAttributes.SCALE, "size", Math.max(0.0625, Math.min(16, Rules.times(p, "size") * state.grown(p.getUuidAsString()))));
        Attributes.apply(p, Rules.rules("attribute").stream().filter(r -> r.hits(p.getUuid())).toList(), false);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    static void set(LivingEntity e, RegistryEntry<EntityAttribute> attribute, String name, double times) {
        EntityAttributeInstance a = e.getAttributeInstance(attribute);
        if (a == null) return;
        var id = Wishes.id(name);
        EntityAttributeModifier had = a.getModifier(id);
        if (Math.abs(times - 1) < 1e-6) {
            if (had != null) a.removeModifier(id);
        } else if (had == null || Math.abs(had.value() - (times - 1)) > 1e-6) {
            a.updateModifier(new EntityAttributeModifier(id, times - 1, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void effect(LivingEntity e, RegistryEntry<StatusEffect> effect) {
        e.addStatusEffect(new StatusEffectInstance(effect, 260, 0, true, false, false));
    }

    static boolean inSun(LivingEntity e) {
        World w = e.getEntityWorld();
        return w.isDay() && !w.isRaining() && w.isSkyVisible(BlockPos.ofFloored(e.getX(), e.getEyeY(), e.getZ()));
    }

    private static boolean actsLike(ServerPlayerEntity p, String... mobs) {
        return Rules.rule(p.getUuid(), "acts_like", r -> List.of(mobs).contains(r.thing())) != null;
    }

    /** Once a second. */
    private static void slow(ServerPlayerEntity p, Before b, int now) {
        Kept.settle(p);
        ServerWorld world = p.getEntityWorld();
        if (Rules.has(p, "no_hunger")) {
            p.getHungerManager().setFoodLevel(20);
            p.getHungerManager().setSaturationLevel(5);
        } else {
            double hungry = Rules.times(p, "hungry");
            if (hungry > 1) p.addExhaustion((float) (0.02 * hungry));
        }
        java.util.Map<String, Integer> effects = new java.util.LinkedHashMap<>();
        for (Rule r : Rules.rules("effect")) if (r.hits(p.getUuid())) effects.put(r.thing(), (int) r.amount());
        Effects.apply(p, effects);
        Ills.apply(p);
        if (Rules.has(p, "invisible")) effect(p, StatusEffects.INVISIBILITY);
        if (Rules.has(p, "night_vision")) effect(p, StatusEffects.NIGHT_VISION);
        if (Rules.has(p, "glowing")) effect(p, StatusEffects.GLOWING);
        if (Rules.has(p, "gills") || Rules.has(p, "fish")) effect(p, StatusEffects.WATER_BREATHING);
        if (Rules.has(p, "fireproof")) effect(p, StatusEffects.FIRE_RESISTANCE);
        boolean dark = world.getLightLevel(p.getBlockPos()) < 6 || world.isNight() && world.isSkyVisible(p.getBlockPos());
        if (Rules.has(p, "blind_dark") && dark || Rules.has(p, "blind_day") && inSun(p)) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0, true, false, false));
        }
        boolean safe = p.isCreative();
        if (!safe && inSun(p) && !Rules.has(p, "fireproof") && (Rules.has(p, "sun_burns")
                || actsLike(p, "zombie", "skeleton", "husk", "stray", "bogged", "phantom", "drowned", "zombie_villager", "witch", "spider", "cave_spider"))) {
            p.setOnFireFor(2);
        }
        if (!safe && p.isTouchingWaterOrRain() && (Rules.has(p, "water_burns") || actsLike(p, "enderman", "blaze", "snow_golem"))) {
            p.damage(world, world.getDamageSources().drown(), 1);
        }
        if (!safe && Rules.has(p, "ground_hurts") && p.isOnGround() && !p.hasVehicle()) p.damage(world, world.getDamageSources().hotFloor(), 1);
        if (Rules.has(p, "fish") && !safe) {
            // Fifteen seconds out of the water, then it starts to hurt.
            b.air = p.isTouchingWaterOrRain() ? 15 : b.air > 15 ? 15 : b.air - 1;
            if (b.air <= 0) p.damage(world, world.getDamageSources().drown(), 2);
            else if (b.air < 15) p.sendMessage(net.minecraft.text.Text.literal("Breath: " + b.air), true);
        }
        Rule rain = Rules.on("rain").isEmpty() ? null : Rules.on("rain").getFirst();
        if (rain != null && now % 300 == 0 && world.isRaining() && world.isSkyVisible(p.getBlockPos())) Happenings.fire("rain", p, null, null);
        if (now % 1200 == 0) Happenings.fire("minute", p, null, null);
        if (world.getRegistryKey() == World.OVERWORLD && world.getTimeOfDay() % 24000 / 20 == 13200 / 20) Happenings.fire("night", p, null, null);
        // A locked night never starts, so it starts again every ten minutes.
        if (!Rules.rules("time_night").isEmpty() && now % 12000 == 0) Happenings.fire("night", p, null, null);
        inventory(p);
        tether(p);
    }

    private static void inventory(ServerPlayerEntity p) {
        List<Rule> swaps = Rules.rules("item_becomes");
        if (swaps.isEmpty()) return;
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (s.isEmpty()) continue;
            for (Rule r : swaps) {
                if (!r.hits(p.getUuid())) continue;
                boolean match = r.thing().equals("#food") ? s.contains(net.minecraft.component.DataComponentTypes.FOOD) : s.isOf(Things.get(r.thing()));
                if (match && !s.isOf(Things.get(r.into()))) {
                    Kept.took(p, s, r.wish());
                    p.getInventory().setStack(i, new ItemStack(Things.get(r.into()), Math.min(s.getCount(), Things.get(r.into()).getMaxCount())));
                    break;
                }
            }
        }
    }

    /** Friends who aren't allowed to leave. */
    private static void tether(ServerPlayerEntity p) {
        for (Rule r : Rules.rules("tether")) {
            if (!r.hits(p.getUuid()) || !r.target().startsWith("not:")) continue;
            ServerPlayerEntity w = p.getEntityWorld().getServer().getPlayerManager().getPlayer(UUID.fromString(r.target().substring(4)));
            if (w == null || !w.isAlive() || w.isSpectator()) continue;
            if (w.getEntityWorld() != p.getEntityWorld() || w.squaredDistanceTo(p) > 24 * 24) Happenings.move(p, w.getEntityWorld(), w.getEntityPos());
        }
    }

    /** Every tick. */
    private static void body(ServerPlayerEntity p, Before b, int now) {
        ServerWorld world = p.getEntityWorld();
        boolean fly = Rules.has(p, "fly");
        if (fly && !p.getAbilities().allowFlying) {
            p.getAbilities().allowFlying = true;
            p.sendAbilitiesUpdate();
        } else if (!fly && b.canFly && !p.isCreative()) {
            p.getAbilities().allowFlying = false;
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
        }
        b.canFly = fly;
        if (!p.isOnGround()) return;
        Rule trail = Rules.rule(p.getUuid(), "trail", r -> true);
        if (now % 3 == 0 && trail != null && !p.isSneaking()) {
            BlockState leaves = Registries.BLOCK.get(net.minecraft.util.Identifier.ofVanilla(trail.thing())).getDefaultState();
            BlockPos under = p.getSteppingPos(), at = p.getBlockPos();
            BlockState floor = world.getBlockState(under);
            // Flowers go on top of the floor, solid blocks replace it.
            if (leaves.isFullCube(world, under)) {
                if (floor.isSolidBlock(world, under) && floor.getHardness(world, under) >= 0 && !floor.isOf(leaves.getBlock())) Kept.change(world, under, leaves, trail.wish(), 2);
            } else if (world.getBlockState(at).isAir() && floor.isSolidBlock(world, under)) {
                Kept.change(world, at, leaves, trail.wish(), 2 | 16);
            }
        }
        Rule weak = Rules.rule(p.getUuid(), "floor_breaks", r -> true);
        if (now % 4 == 0 && weak != null && !p.isSneaking()) {
            BlockPos under = p.getSteppingPos();
            BlockState s = world.getBlockState(under);
            if (!s.isAir() && !s.hasBlockEntity() && s.getHardness(world, under) >= 0 && s.getHardness(world, under) < 50) {
                Kept.note(world, under, s, Blocks.AIR.getDefaultState(), weak.wish());
                world.breakBlock(under, false, p);
            }
        }
        if (now % 6 == 0 && Rules.has(p, "fire_steps") && b.pos != null && p.isSprinting()) {
            BlockPos behind = BlockPos.ofFloored(p.getEntityPos().subtract(p.getRotationVec(1).multiply(1.4, 0, 1.4)));
            if (world.getBlockState(behind).isAir()) {
                BlockState fire = AbstractFireBlock.getState(world, behind);
                if (fire.canPlaceAt(world, behind)) {
                    world.setBlockState(behind, fire);
                    // Out again before it can spread, or one sprint through a village would burn it down for good.
                    Wishes.later(25, () -> {
                        if (world.getBlockState(behind).isIn(net.minecraft.registry.tag.BlockTags.FIRE)) world.removeBlock(behind, false);
                    });
                }
            }
        }
    }

    /**
     * Items that don't exist any more: out of every inventory, ender chest and chest a player has open, and off the
     * ground everywhere. All of it is kept, to come back if the wish is undone. Crafting outputs are only a picture of
     * what would be made, so they're left alone, or the same diamond would be kept again every second.
     */
    public static void vanish(MinecraftServer server) {
        List<Rule> rules = Rules.rules("item_gone");
        if (rules.isEmpty() || server.getTicks() % 20 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            for (var inv : List.of(p.getInventory(), p.getEnderChestInventory())) {
                for (int i = 0; i < inv.size(); i++) {
                    Rule r = gone(rules, inv.getStack(i));
                    if (r != null) Kept.took(p, inv.removeStack(i), r.wish());
                }
            }
            var screen = p.currentScreenHandler;
            for (var slot : screen.slots) {
                if (!(slot.inventory instanceof net.minecraft.block.entity.BlockEntity || slot.inventory instanceof net.minecraft.entity.Entity || slot.inventory instanceof net.minecraft.inventory.DoubleInventory)) continue;
                Rule r = gone(rules, slot.getStack());
                if (r == null) continue;
                ItemStack s = slot.getStack().copy();
                slot.setStack(ItemStack.EMPTY);
                Kept.took(p, s, r.wish());
            }
            Rule held = gone(rules, screen.getCursorStack());
            if (held != null) {
                Kept.took(p, screen.getCursorStack().copy(), held.wish());
                screen.setCursorStack(ItemStack.EMPTY);
            }
        }
        for (ServerWorld world : server.getWorlds()) {
            List<net.minecraft.entity.ItemEntity> all = new java.util.ArrayList<>();
            for (var e : world.iterateEntities()) if (e instanceof net.minecraft.entity.ItemEntity i && i.isAlive() && gone(rules, i.getStack()) != null) all.add(i);
            for (var i : all) Kept.drop(world, i, gone(rules, i.getStack()).wish());
        }
    }

    private static Rule gone(List<Rule> rules, ItemStack s) {
        if (s.isEmpty()) return null;
        String id = Registries.ITEM.getId(s.getItem()).getPath();
        for (Rule r : rules) if (r.thing().equals(id)) return r;
        return null;
    }

    /** Blocks that turn into something else all around the players, a few at a time. */
    public static void dissolve(MinecraftServer server) {
        // Newest first: wishing end stone was water wins over an older wish that it was gone.
        List<Rule> rules = Rules.rules("block_becomes").reversed();
        if (rules.isEmpty()) return;
        boolean air = rules.stream().anyMatch(r -> r.thing().equals(Things.AIR));
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ServerWorld world = p.getEntityWorld();
            var random = p.getRandom();
            for (int i = 0; i < 260; i++) {
                BlockPos at = p.getBlockPos().add(random.nextInt(33) - 16, random.nextInt(21) - 12, random.nextInt(33) - 16);
                BlockState s = world.getBlockState(at);
                if (s.isAir() && !air) continue;
                // Cave air is air too.
                String id = s.isAir() ? Things.AIR : Registries.BLOCK.getId(s.getBlock()).getPath();
                for (Rule r : rules) {
                    if (!Things.sameBlock(r.thing(), id) || r.into().equals(id)) continue;
                    if (r.into().equals("broken")) {
                        // No drops: breaking a whole cave's worth of ore would be a present.
                        if (s.hasBlockEntity()) break;
                        Kept.note(world, at, s, Blocks.AIR.getDefaultState(), r.wish());
                        world.breakBlock(at, false);
                        break;
                    }
                    var into = Registries.BLOCK.get(net.minecraft.util.Identifier.ofVanilla(r.into()));
                    BlockState now = into == null ? Blocks.AIR.getDefaultState() : into.getDefaultState();
                    // All the air turning to stone traps a player where they stand, but never inside it, which would kill them again every time they came back.
                    if (s.getCollisionShape(world, at).isEmpty() && !now.getCollisionShape(world, at).isEmpty() && !world.getEntitiesByClass(ServerPlayerEntity.class, new net.minecraft.util.math.Box(at), o -> !o.isSpectator()).isEmpty()) break;
                    // Flag 2 only: telling the neighbors would let water flow straight back in.
                    Kept.change(world, at, now, r.wish(), 2);
                    break;
                }
            }
        }
    }

    static String kind(net.minecraft.entity.Entity e) {
        return Registries.ENTITY_TYPE.getId(e.getType()).getPath();
    }

    static String id(ItemStack s) {
        return Registries.ITEM.getId(s.getItem()).getPath();
    }
}
