package com.studiobing.wishes.body;

import com.studiobing.wishes.Wishes;
import net.minecraft.entity.EntityStatuses;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a body can do just by being that body. Everything here is passive — no keybind, no
 * choice. Effects are applied infinite, silent and iconless so a body never announces itself;
 * they are stripped again the moment you wear something else.
 */
public final class Passives {
    private Passives() {}

    private record Effect(RegistryEntry<StatusEffect> effect, int amplifier) {}

    /** Bodies that fly. You get flight the way creative does, not elytra. */
    public static final Set<EntityType<?>> FLIERS = Set.of(
            EntityType.BAT, EntityType.PARROT, EntityType.BEE, EntityType.ALLAY, EntityType.VEX,
            EntityType.PHANTOM, EntityType.GHAST, EntityType.HAPPY_GHAST, EntityType.BLAZE,
            EntityType.WITHER, EntityType.ENDER_DRAGON);

    /**
     * Fly speed per body, against creative's 0.05. Flight in vanilla is not driven by the speed
     * attribute at all, so these are matched to how fast each mob actually crosses ground.
     */
    private static final Map<EntityType<?>, Float> FLY_SPEED = Map.ofEntries(
            Map.entry(EntityType.BAT, 0.018f),
            Map.entry(EntityType.PARROT, 0.024f),
            Map.entry(EntityType.BEE, 0.018f),
            Map.entry(EntityType.ALLAY, 0.024f),
            Map.entry(EntityType.VEX, 0.032f),
            Map.entry(EntityType.PHANTOM, 0.038f),
            Map.entry(EntityType.GHAST, 0.014f),
            Map.entry(EntityType.HAPPY_GHAST, 0.016f),
            Map.entry(EntityType.BLAZE, 0.018f),
            Map.entry(EntityType.WITHER, 0.028f),
            Map.entry(EntityType.ENDER_DRAGON, 0.042f));

    /**
     * How much of an upward push survives. Flying mobs labour to gain height — a ghast drifts up,
     * it does not rocket — so climbing is cut far harder than travelling level.
     */
    public static final double CLIMB_FACTOR = 0.35;

    /**
     * And how much of the CRUISE survives, trimmed the same way and in the same place. Fly speed
     * alone scales every direction at once, so cutting it to slow the travel would have dragged
     * climbing down with it -- and climbing is already where it should be. This touches x and z
     * only, which is what makes it a horizontal change rather than a slower everything.
     *
     * 0.7517 is NOT 0.6 x 1.8. This is a per-tick damping, not a speed, so what it does to the
     * final speed is not linear: with flight's own 0.91 drag the steady state is k / (1 - 0.91k),
     * which is 1.322 at 0.6 and 2.379 at 0.7517 -- exactly 1.8x. Raising fly speed instead would
     * have been linear but would have taken climbing up with it, and climbing is meant to stay
     * where it is; changing only this leaves CLIMB_FACTOR and FLY_SPEED untouched, so the
     * vertical is identical to what it was.
     */
    public static final double CRUISE_FACTOR = 0.7517;

    /** Bodies that walk up walls. */
    public static final Set<EntityType<?>> CLIMBERS = Set.of(
            EntityType.SPIDER, EntityType.CAVE_SPIDER);

    /** Bodies that do not care how far they fell. */
    private static final Set<EntityType<?>> NO_FALL_DAMAGE = Set.of(
            EntityType.CHICKEN, EntityType.SLIME, EntityType.MAGMA_CUBE, EntityType.FROG,
            EntityType.CAT, EntityType.OCELOT, EntityType.FOX,
            EntityType.IRON_GOLEM, EntityType.SHULKER, EntityType.BREEZE);

    /**
     * Bodies that breathe water and suffocate in air — the bubble bar runs backwards and they
     * flop on land. Guardians belong here; ELDER guardians do not, they only flop.
     */
    private static final Set<EntityType<?>> NEEDS_WATER = Set.of(
            EntityType.COD, EntityType.SALMON, EntityType.TROPICAL_FISH, EntityType.PUFFERFISH,
            EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.TADPOLE, EntityType.GUARDIAN,
            EntityType.NAUTILUS, EntityType.ZOMBIE_NAUTILUS);

    /** Bodies that helplessly flap about on land, whether or not they are also drowning. */
    public static final Set<EntityType<?>> FLOPS_ON_LAND = Set.of(
            EntityType.COD, EntityType.SALMON, EntityType.TROPICAL_FISH, EntityType.PUFFERFISH,
            EntityType.TADPOLE, EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN);

    /** Bodies with nothing to drown — the dead, the built, and the amphibious. */
    private static final Set<EntityType<?>> NEVER_DROWNS = Set.of(
            EntityType.IRON_GOLEM, EntityType.SNOW_GOLEM, EntityType.TURTLE, EntityType.FROG,
            EntityType.AXOLOTL, EntityType.COPPER_GOLEM);

    /** Everything at home underwater. All get Dolphin's Grace; the dolphin itself gets more. */
    private static final Set<EntityType<?>> AQUATIC = Set.of(
            EntityType.COD, EntityType.SALMON, EntityType.TROPICAL_FISH, EntityType.PUFFERFISH,
            EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.TADPOLE, EntityType.AXOLOTL,
            EntityType.TURTLE, EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN,
            EntityType.NAUTILUS, EntityType.ZOMBIE_NAUTILUS, EntityType.DROWNED);

    /**
     * Bodies whose speed attribute is a SWIM speed, and so says nothing whatever about how fast
     * they get along on land. A squid's 0.7 is what it does through water; read literally on a
     * beach it had one outrunning a person, which is the same mistake the fliers were making.
     * On land they are reduced to GROUNDED_SWIMMER_SPEED; in water the attribute stands and they
     * swim as well as they ever did.
     *
     * The DROWNED is deliberately absent — it is a zombie, and walks like one. So is the FROG,
     * which hops about on land perfectly happily.
     */
    private static final Set<EntityType<?>> SWIMMERS = Set.of(
            EntityType.COD, EntityType.SALMON, EntityType.TROPICAL_FISH, EntityType.PUFFERFISH,
            EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.TADPOLE, EntityType.AXOLOTL,
            EntityType.DOLPHIN, EntityType.TURTLE, EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN,
            EntityType.NAUTILUS, EntityType.ZOMBIE_NAUTILUS);

    public static boolean needsWater(EntityType<?> body) {
        return body != null && NEEDS_WATER.contains(body);
    }

    /** Bodies that do not get pushed around. */
    private static final Set<EntityType<?>> UNSHAKEABLE = Set.of(
            EntityType.IRON_GOLEM, EntityType.RAVAGER, EntityType.WARDEN, EntityType.WITHER);

    /** Bodies tall enough to walk up a full block. */
    private static final Set<EntityType<?>> LONG_LEGGED = Set.of(
            EntityType.HORSE, EntityType.DONKEY, EntityType.MULE, EntityType.SKELETON_HORSE,
            EntityType.ZOMBIE_HORSE, EntityType.CAMEL, EntityType.CAMEL_HUSK, EntityType.LLAMA,
            EntityType.TRADER_LLAMA, EntityType.RAVAGER, EntityType.IRON_GOLEM,
            EntityType.WARDEN, EntityType.HOGLIN, EntityType.ZOGLIN, EntityType.SNIFFER);

    /** The horse family, which jumps far higher than a person and has its own leap animation. */
    public static final Set<EntityType<?>> HORSE_FAMILY = Set.of(
            EntityType.HORSE, EntityType.DONKEY, EntityType.MULE,
            EntityType.SKELETON_HORSE, EntityType.ZOMBIE_HORSE);

    /**
     * Bodies that cannot move. Handled by taking the movement INPUT away on the client, never by
     * zeroing speed — see RootedMixin. An armadillo joins them only while it is balled up.
     */
    private static final Set<EntityType<?>> ROOTED = Set.of(EntityType.SHULKER);

    public static boolean isRooted(PlayerEntity player) {
        EntityType<?> body = Wearing.typeOf(player);
        if (body == null) return false;
        return ROOTED.contains(body) || isBalled(player, body);
    }

    /** An armadillo curls up when you crouch, and cannot go anywhere while it is curled. */
    public static boolean isBalled(PlayerEntity player, EntityType<?> body) {
        return body == EntityType.ARMADILLO && player.isSneaking();
    }

    private static final Map<EntityType<?>, List<Effect>> EFFECTS = new HashMap<>();

    private static void give(EntityType<?> type, RegistryEntry<StatusEffect> effect, int amplifier) {
        EFFECTS.computeIfAbsent(type, t -> new ArrayList<>()).add(new Effect(effect, amplifier));
    }

    static {
        give(EntityType.CHICKEN, StatusEffects.SLOW_FALLING, 0);

        // Rabbits jump well, but only a little — Jump Boost I, not II.
        give(EntityType.RABBIT, StatusEffects.JUMP_BOOST, 0);
        give(EntityType.GOAT, StatusEffects.JUMP_BOOST, 1);
        give(EntityType.FROG, StatusEffects.JUMP_BOOST, 0);
        // A magma cube gets around by bouncing, and is the springier of the two by a long way.
        // The SLIME's jump boost is not here: it depends on how big the slime is, so it is
        // added in wanted() instead. A baby slime has nothing to throw about.
        give(EntityType.MAGMA_CUBE, StatusEffects.JUMP_BOOST, 2);
        for (EntityType<?> horse : HORSE_FAMILY) give(horse, StatusEffects.JUMP_BOOST, 2);

        // The dark is not dark to something that lives in it.
        give(EntityType.BAT, StatusEffects.NIGHT_VISION, 0);
        give(EntityType.PHANTOM, StatusEffects.NIGHT_VISION, 0);

        give(EntityType.VILLAGER, StatusEffects.HERO_OF_THE_VILLAGE, 1);
        give(EntityType.WANDERING_TRADER, StatusEffects.HERO_OF_THE_VILLAGE, 1);

        for (EntityType<?> type : List.of(EntityType.BLAZE, EntityType.MAGMA_CUBE,
                EntityType.STRIDER, EntityType.ZOMBIFIED_PIGLIN, EntityType.WITHER_SKELETON,
                EntityType.ZOGLIN, EntityType.WITHER)) {
            give(type, StatusEffects.FIRE_RESISTANCE, 0);
        }

        // A shell is a shell whether or not it is shut.
        give(EntityType.SHULKER, StatusEffects.RESISTANCE, 0);

        give(EntityType.WARDEN, StatusEffects.RESISTANCE, 0);
        // A warden is blind. It is the price of being the strongest thing in the game.
        give(EntityType.WARDEN, StatusEffects.BLINDNESS, 0);
    }

    private static List<Effect> wanted(PlayerEntity player, EntityType<?> body) {
        List<Effect> list = new ArrayList<>(EFFECTS.getOrDefault(body, List.of()));

        if (NEVER_DROWNS.contains(body) || body.isIn(EntityTypeTags.UNDEAD)) {
            list.add(new Effect(StatusEffects.WATER_BREATHING, 0));
        }
        // Everything aquatic swims like it belongs there; the dolphin, most of all.
        if (body == EntityType.DOLPHIN) {
            list.add(new Effect(StatusEffects.DOLPHINS_GRACE, 1));
        } else if (AQUATIC.contains(body)) {
            list.add(new Effect(StatusEffects.DOLPHINS_GRACE, 0));
        }
        // A slime bounces, but only once there is enough of it to bounce. The smallest size —
        // the baby — is left with nothing, which is also what makes splitting down to one a
        // real loss rather than just a smaller hitbox.
        if (body == EntityType.SLIME && Bodies.slimeSize(Wearing.of(player)) > 1) {
            list.add(new Effect(StatusEffects.JUMP_BOOST, 0));
        }
        // A balled armadillo is a rock. It cannot move, and almost nothing gets through.
        if (isBalled(player, body)) {
            list.add(new Effect(StatusEffects.RESISTANCE, 3));
        }
        return list;
    }

    private static final Identifier FALL_ID = Identifier.of(Wishes.ID, "body_fall");
    private static final Identifier KNOCKBACK_ID = Identifier.of(Wishes.ID, "body_knockback");
    private static final Identifier STEP_ID = Identifier.of(Wishes.ID, "body_step");
    private static final Identifier SPEED_ID = Identifier.of(Wishes.ID, "body_speed");
    private static final Identifier ATTACK_ID = Identifier.of(Wishes.ID, "body_attack");
    private static final Identifier BLOCK_REACH_ID = Identifier.of(Wishes.ID, "body_block_reach");
    private static final Identifier ENTITY_REACH_ID = Identifier.of(Wishes.ID, "body_entity_reach");

    /**
     * Reach grows with the body, because a wide body cannot get its middle near anything.
     *
     * Measured off WIDTH rather than height: reach is a horizontal problem, and it is the width
     * that decides how far your own bulk holds you off whatever you are aiming at. Below the
     * threshold nothing changes at all — an iron golem and a hoglin are both 1.4 wide, which is
     * where Oliver drew the line, so everything person-sized keeps vanilla's numbers exactly.
     *
     * Half a block of reach per block of width past that. It scales the way the request asked:
     * a big slime at 2.04 wide gains about a third of a block, a ghast 1.3, and an ender dragon
     * at 16 wide gains 7.3 — which is the difference between a dragon being able to touch the
     * ground and not.
     */
    private static final double REACH_FROM = 1.4;
    private static final double REACH_PER_BLOCK = 0.5;
    private static final double REACH_CAP = 8.0;

    private static double extraReach(Body worn) {
        if (worn == null) return 0.0;
        return Math.clamp((worn.width() - REACH_FROM) * REACH_PER_BLOCK, 0.0, REACH_CAP);
    }

    /**
     * Mobs and players do not share a movement model — the same speed attribute moves them at
     * very different rates — so a mob's number is scaled into player units rather than copied.
     * 0.43 puts a zombie's 0.23 at roughly a walking pace, which is what a zombie looks like.
     */
    private static final double SPEED_SCALE = 0.43;

    /**
     * Vanilla sprinting adds 30% on top of the walking speed. The mob's number is its TOP speed,
     * so the base is divided by that first — walking a body is now slower than the mob, and
     * sprinting it lands on the mob's real pace instead of overshooting it.
     */
    private static final double SPRINT_BONUS = 1.3;

    /** Mounts move far faster than their attribute implies, because their own code says so. */
    private static final Map<EntityType<?>, Double> SPEED_OVERRIDE = Map.ofEntries(
            Map.entry(EntityType.HORSE, 2.4), Map.entry(EntityType.DONKEY, 2.0),
            Map.entry(EntityType.MULE, 2.0), Map.entry(EntityType.SKELETON_HORSE, 2.4),
            Map.entry(EntityType.ZOMBIE_HORSE, 2.4), Map.entry(EntityType.CAMEL, 2.2),
            Map.entry(EntityType.CAMEL_HUSK, 2.2), Map.entry(EntityType.LLAMA, 1.6),
            Map.entry(EntityType.TRADER_LLAMA, 1.6), Map.entry(EntityType.STRIDER, 1.4),
            // A frog's speed attribute is 1.0 — four times a zombie's — because its own move
            // control hops rather than walks. Taken at face value it sprints. It is a frog.
            Map.entry(EntityType.FROG, 0.12));

    /** Takes everything a body gave a player away again. */
    static void end(ServerPlayerEntity player) {
        applyFlight(player, null);
        applyEffects(player, null);
        applyAttributes(player, null);
        fogInsideBlock(player, null);
    }

    public static void tick(ServerPlayerEntity player) {
        EntityType<?> body = Wearing.typeOf(player);
        applyFlight(player, body);
        fogInsideBlock(player, body);
        blazeBurns(player, body);
        Drawbacks.trail(player, body);
        suffocateOutOfWater(player, body);
        int ticks = player.getEntityWorld().getServer().getTicks();
        if (ticks % 10 == 0) Drawbacks.tick(player);
        // A swimmer's land penalty turns on and off with the water, and the once-a-second
        // attribute pass below is too slow to follow wading in and out. Only swimmers pay for
        // this, and applyMovementSpeed does nothing when the number has not moved.
        if (ticks % 4 == 0 && body != null && SWIMMERS.contains(body)) {
            applyMovementSpeed(player, body);
        }
        if (ticks % 20 != 0) return;
        applyEffects(player, body);
        applyAttributes(player, body);
    }

    /**
     * Vanilla only deals drowning damage on the underwater branch, so a water body that has run
     * its bar down on land needs the damage applied here instead.
     */
    private static void suffocateOutOfWater(ServerPlayerEntity player, EntityType<?> body) {
        if (!needsWater(body)) return;

        // Water refills the bar instantly; air empties it.
        if (player.isTouchingWater()) {
            if (player.getAir() < player.getMaxAir()) player.setAir(player.getMaxAir());
            return;
        }

        // Exactly what vanilla does to a drowning person, one tick at a time: the bar loses
        // one, and the tick it reaches -20 it resets to zero, bursts a ring of bubbles and
        // takes a heart. That is a 15-second bar and one hit a second after it empties.
        //
        // The drain lives HERE rather than in getNextAirOnLand, because vanilla only ever calls
        // that to REFILL — the call is guarded by "air below maximum", so at a full bar it never
        // runs and the bar never starts falling. But the mixin used to return air - 1, so once
        // the bar dropped below full BOTH drains ran and the bar and the damage went at exactly
        // double speed. The mixin now hands the air back untouched: it stops the refill without
        // draining a second time.
        int air = player.getAir() - 1;
        player.setAir(air);
        if (air > -20) return;

        player.setAir(0);
        var world = player.getEntityWorld();
        // The burst of bubbles round your head is a client-side reaction to this status, which
        // is how vanilla does it — the particles are not spawned from the server directly.
        world.sendEntityStatus(player, EntityStatuses.ADD_BUBBLE_PARTICLES);
        player.damage(world, world.getDamageSources().drown(), 2.0f);
    }

    /**
     * Whether this player's head is inside something solid. Asked of the block at eye level with
     * vanilla's own suffocation test, so it agrees with what the game itself calls being in a
     * wall. Side-agnostic: the client asks it too, to decide whether to drop the overlay.
     */
    public static boolean headInsideBlock(PlayerEntity player) {
        var world = player.getEntityWorld();
        var pos = net.minecraft.util.math.BlockPos.ofFloored(player.getEyePos());
        return world.getBlockState(pos).shouldSuffocate(world, pos);
    }

    /**
     * A vex sees straight out of the blocks it passes through — the overlay is dropped client
     * side — so being inside one would otherwise be a free x-ray. Plain Blindness pays for it.
     *
     * Applied ONCE on the way in and removed ONCE on the way out, rather than a short effect
     * re-applied every tick. The re-applying version flashed: each add reset a duration the
     * client was already fading, so the effect pulsed instead of simply being on.
     *
     * Infinite but NOT ambient, which is what keeps applyEffects from mistaking it for one of the
     * mod's own passives and stripping it. Whether it is already on is read from the player
     * rather than tracked here, so there is no state to go stale on a disconnect.
     */
    private static void fogInsideBlock(ServerPlayerEntity player, EntityType<?> body) {
        boolean wanted = body == EntityType.VEX && headInsideBlock(player);
        // Only ever OUR blindness. A warden body carries an infinite AMBIENT one from the effects
        // table, and a potion's is finite — testing for "has blindness at all" would have had a
        // vex body quietly stripping the warden's, and a drunk potion cancelling the fog.
        StatusEffectInstance active = player.getStatusEffect(StatusEffects.BLINDNESS);
        boolean ours = active != null && active.isInfinite() && !active.isAmbient();
        if (wanted == ours) return;
        if (wanted) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS,
                    StatusEffectInstance.INFINITE, 0, false, false, false));
        } else {
            player.removeStatusEffect(StatusEffects.BLINDNESS);
        }
    }

    /**
     * A blaze is alight when it is loaded and dark when it is not, so the fire is the tell: one
     * look says whether the volley is ready without reading the HUD at all.
     *
     * Nothing burns for it — a blaze body carries Fire Resistance — so this is only ever a
     * picture. The ticks are topped up rather than added to, so putting it out is just letting
     * them run down.
     */
    private static void blazeBurns(ServerPlayerEntity player, EntityType<?> body) {
        if (body != EntityType.BLAZE) return;
        if (player.getFireTicks() < 10) player.setFireTicks(20);
    }

    private static void applyFlight(ServerPlayerEntity player, EntityType<?> body) {
        if (player.isCreative() || player.isSpectator()) return;
        boolean shouldFly = body != null && FLIERS.contains(body);
        var abilities = player.getAbilities();
        float speed = shouldFly ? FLY_SPEED.getOrDefault(body, 0.02f) : 0.05f;
        if (abilities.allowFlying == shouldFly && abilities.getFlySpeed() == speed) return;
        abilities.allowFlying = shouldFly;
        abilities.setFlySpeed(speed);
        if (!shouldFly) abilities.flying = false;
        player.sendAbilitiesUpdate();
    }

    private static void applyEffects(ServerPlayerEntity player, EntityType<?> body) {
        List<Effect> wanted = body == null ? List.of() : wanted(player, body);

        // Strip only what WE gave — ours are the infinite ambient ones — so a potion survives.
        for (StatusEffectInstance active : List.copyOf(player.getStatusEffects())) {
            if (!active.isInfinite() || !active.isAmbient()) continue;
            boolean stillWanted = wanted.stream().anyMatch(e -> e.effect().equals(active.getEffectType()));
            if (!stillWanted) player.removeStatusEffect(active.getEffectType());
        }

        for (Effect effect : wanted) {
            StatusEffectInstance existing = player.getStatusEffect(effect.effect());
            if (existing != null && existing.isInfinite() && existing.getAmplifier() >= effect.amplifier()) {
                continue;
            }
            player.addStatusEffect(new StatusEffectInstance(effect.effect(),
                    StatusEffectInstance.INFINITE, effect.amplifier(), true, false, false));
        }
    }

    private static void applyAttributes(ServerPlayerEntity player, EntityType<?> body) {
        set(player, EntityAttributes.FALL_DAMAGE_MULTIPLIER, FALL_ID, -1.0,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                body != null && (NO_FALL_DAMAGE.contains(body) || FLIERS.contains(body)));
        set(player, EntityAttributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, 1.0,
                EntityAttributeModifier.Operation.ADD_VALUE,
                body != null && UNSHAKEABLE.contains(body));
        set(player, EntityAttributes.STEP_HEIGHT, STEP_ID, 0.4,
                EntityAttributeModifier.Operation.ADD_VALUE,
                body != null && LONG_LEGGED.contains(body));

        applyMovementSpeed(player, body);
        applyAttackDamage(player);
        applyReach(player);
    }

    /** Every body moves at its own pace, scaled out of mob units into player ones. */
    private static void applyMovementSpeed(ServerPlayerEntity player, EntityType<?> body) {
        EntityAttributeInstance instance = player.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED);
        if (instance == null) return;
        instance.removeModifier(SPEED_ID);

        Body worn = Wearing.of(player);
        if (worn == null || worn.movementSpeed() <= 0.0f || body == null) return;

        double scaled = worn.movementSpeed() * SPEED_SCALE
                * SPEED_OVERRIDE.getOrDefault(body, 1.0)
                * GROUND_SPEED_OVERRIDE.getOrDefault(body, 1.0);
        // Some mobs carry absurd attribute values their own movement code never takes literally.
        scaled = Math.clamp(scaled, 0.03, 0.30) / SPRINT_BONUS;

        // A body built for the air can barely drag itself along the ground. This REPLACES the
        // number rather than scaling it, so every flier crawls at the same pace whatever its
        // attribute happened to say, and it lands AFTER the clamp on purpose: the clamp exists
        // to tame silly attribute values, and its 0.03 floor would otherwise stop a flier from
        // being as slow as it ought to be. Only walking is touched — flight has its own speed
        // in FLY_SPEED and never reads this.
        if (FLIERS.contains(body)) scaled = GROUNDED_FLIER_SPEED;
        // Out of the water only. In it, the swim speed the attribute actually describes stands.
        if (SWIMMERS.contains(body) && !player.isTouchingWater()) scaled = GROUNDED_SWIMMER_SPEED;
        double delta = scaled - instance.getBaseValue();
        if (Math.abs(delta) < 1.0E-4) return;
        instance.addPersistentModifier(new EntityAttributeModifier(SPEED_ID, delta,
                EntityAttributeModifier.Operation.ADD_VALUE));
    }

    /**
     * You hit as hard as the body hits, but never softer than a person. The mob's own attack
     * damage REPLACES the bare-handed 1 only when it is HIGHER — so an iron golem lands like an
     * iron golem, and a cow, which has no attack attribute at all, still throws an ordinary
     * punch rather than nothing. A weapon adds its own damage on top either way.
     */
    private static void applyAttackDamage(ServerPlayerEntity player) {
        EntityAttributeInstance instance = player.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE);
        if (instance == null) return;
        Body body = Wearing.of(player);
        instance.removeModifier(ATTACK_ID);
        if (body == null) return;
        double bare = instance.getBaseValue();
        EntityType<?> type = Wearing.typeOf(player);

        // A passive animal hits like a person: half a heart, whatever its attribute claims.
        // Vanilla hands every rabbit the Killer Bunny's 3 damage, and cows and pigs carry odd
        // leftovers too — none of them should punch harder than you do.

        if (type != null && isPassive(type)) {
            instance.addPersistentModifier(new EntityAttributeModifier(ATTACK_ID, 0.0,
                    EntityAttributeModifier.Operation.ADD_VALUE));
            return;
        }

        double bodyDamage = Math.max(body.attackDamage(), bare);
        if (bodyDamage <= bare) return;
        instance.addPersistentModifier(new EntityAttributeModifier(ATTACK_ID,
                bodyDamage - bare, EntityAttributeModifier.Operation.ADD_VALUE));
    }

    /** Both reaches move together: what you can hit and what you can place are the same problem. */
    private static void applyReach(ServerPlayerEntity player) {
        double extra = extraReach(Wearing.of(player));
        setReach(player, EntityAttributes.BLOCK_INTERACTION_RANGE, BLOCK_REACH_ID, extra);
        setReach(player, EntityAttributes.ENTITY_INTERACTION_RANGE, ENTITY_REACH_ID, extra);
    }

    private static void setReach(ServerPlayerEntity player,
                                 RegistryEntry<EntityAttribute> attribute,
                                 Identifier id, double extra) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (extra <= 0.0) return;
        instance.addPersistentModifier(new EntityAttributeModifier(id, extra,
                EntityAttributeModifier.Operation.ADD_VALUE));
    }

    private static boolean isPassive(EntityType<?> type) {
        SpawnGroup group = type.getSpawnGroup();
        return group == SpawnGroup.CREATURE || group == SpawnGroup.AMBIENT
                || group == SpawnGroup.WATER_CREATURE || group == SpawnGroup.WATER_AMBIENT
                || group == SpawnGroup.UNDERGROUND_WATER_CREATURE;
    }

    /**
     * Ground pace for bodies whose own attribute lies about how fast they really move. Fliers
     * are NOT in here any more — every one of them is handled together, by GROUNDED_FLIER_SPEED,
     * which is why the phantom's old 0.15 entry is gone.
     *
     * Slimes and magma cubes are here because they were far too FAST. Both take
     * their speed from SlimeEntity.setSize as 0.2 + 0.1 x size, so a big one carries 0.6 — which
     * came out at roughly twice a player's pace, because a slime's own move control hops and
     * never reads that number literally. A quarter of it puts even the biggest slime at about
     * half walking pace while keeping the size gradient, so a big slime is still the faster one.
     */
    private static final Map<EntityType<?>, Double> GROUND_SPEED_OVERRIDE =
            Map.of(EntityType.SLIME, 0.25,
                    EntityType.MAGMA_CUBE, 0.25);

    /**
     * What every flying body walks at, against a player's own base of 0.1 — a fifth of walking
     * pace, which is a crawl. A phantom was already down at "useless on its feet"; now the bat,
     * parrot, bee, allay, vex, both ghasts, blaze, wither and dragon all are too.
     */
    private static final double GROUNDED_FLIER_SPEED = 0.02;

    /** And what a swimmer manages out of the water. The same crawl, for the same reason. */
    private static final double GROUNDED_SWIMMER_SPEED = 0.02;

    private static void set(ServerPlayerEntity player, RegistryEntry<EntityAttribute> attribute,
                            Identifier id, double value,
                            EntityAttributeModifier.Operation operation, boolean wanted) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) return;
        boolean present = instance.getModifier(id) != null;
        if (wanted && !present) {
            instance.addPersistentModifier(new EntityAttributeModifier(id, value, operation));
        } else if (!wanted && present) {
            instance.removeModifier(id);
        }
    }
}
