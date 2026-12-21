package com.studiobing.wishes.body;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.conversion.EntityConversionContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.ZombifiedPiglinEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The things a particular body does that are not a stat, an effect or a button — the small
 * behaviours that make a body feel like that mob rather than a skin with numbers attached.
 */
public final class Traits {
    private Traits() {}

    /** Vanilla's own: hoglins and piglins both convert after 300 ticks out of the Nether. */
    private static final int SHIVER_TICKS = 300;
    private static final float WOLF_MEAT_HEAL = 4.0f;
    private static final float GOLEM_REPAIR_HEAL = 25.0f;
    private static final int PIGLIN_CALL_RADIUS = 16;
    private static final int BASTION_RADIUS = 32;

    private static final Map<UUID, Integer> shivering = new HashMap<>();

    public static void register() {
        // Below half health a wither raises its shield, and nothing thrown at it lands.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (Wearing.typeOf(player) != EntityType.WITHER) return true;
            if (player.getHealth() > player.getMaxHealth() / 2.0f) return true;
            return source.getSource() == null || !source.isIn(DamageTypeTags.IS_PROJECTILE);
        });

        // Kin do not hurt kin: a slime bounces off other slimes, a magma cube off other magma
        // cubes. Compared by TYPE rather than by class on purpose — MagmaCubeEntity extends
        // SlimeEntity, so an instanceof check would have had magma cubes counting as slimes and
        // shielding you from them too.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            EntityType<?> body = Wearing.typeOf(player);
            if (body != EntityType.SLIME && body != EntityType.MAGMA_CUBE) return true;
            return attackerCountsAs(source.getAttacker()) != body;
        });

        // A dragon is not hurt by dragon's breath — its own, or another's. The lingering cloud
        // an ender dragon leaves behind is the one thing in the End it should be able to sit in.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (Wearing.typeOf(player) != EntityType.ENDER_DRAGON) return true;
            return !source.isOf(net.minecraft.entity.damage.DamageTypes.DRAGON_BREATH);
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (taken <= 0.0f) return;

            // Being hurt as a guardian hurts whatever did it — their spikes are always out.
            if (entity instanceof ServerPlayerEntity hurt
                    && source.getAttacker() instanceof LivingEntity attacker) {
                EntityType<?> hurtBody = Wearing.typeOf(hurt);
                if (hurtBody == EntityType.GUARDIAN || hurtBody == EntityType.ELDER_GUARDIAN) {
                    ServerWorld world = hurt.getEntityWorld();
                    float thorns = hurtBody == EntityType.ELDER_GUARDIAN ? 4.0f : 2.0f;
                    attacker.damage(world, world.getDamageSources().thorns(hurt), thorns);
                }
                // A struck zombified piglin does not fight alone.
                if (hurtBody == EntityType.ZOMBIFIED_PIGLIN) callTheHerd(hurt, attacker);
            }

            if (blocked) return;
            if (!(source.getAttacker() instanceof ServerPlayerEntity player)) return;
            if (!(entity instanceof LivingEntity victim)) return;
            EntityType<?> body = Wearing.typeOf(player);

            if (body == EntityType.HUSK) {
                victim.addStatusEffect(new StatusEffectInstance(StatusEffects.HUNGER, 400, 0), player);
            } else if (body == EntityType.POLAR_BEAR) {
                Net.animate(player, Net.AnimateS2C.POLAR_BEAR_SWIPE);
            }
        });

        /**
         * Piglins guard their own. Opening one of their chests turns the whole bastion on you,
         * whatever you are wearing — unless what you are wearing is one of them.
         */
        UseBlockCallback.EVENT.register((opener, world, hand, hit) -> {
            if (world.isClient() || !(opener instanceof ServerPlayerEntity player)) return ActionResult.PASS;
            if (!(world.getBlockState(hit.getBlockPos()).getBlock() instanceof net.minecraft.block.ChestBlock)
                    && !(world.getBlockState(hit.getBlockPos()).getBlock() instanceof net.minecraft.block.BarrelBlock)
                    && !(world.getBlockState(hit.getBlockPos()).getBlock() instanceof net.minecraft.block.ShulkerBoxBlock)) {
                return ActionResult.PASS;
            }
            EntityType<?> body = Wearing.typeOf(player);
            // Players who are still people are the piglins' own business.
            if (body == null || body == EntityType.PIGLIN || body == EntityType.PIGLIN_BRUTE) return ActionResult.PASS;
            angerTheBastion(player);
            return ActionResult.PASS;
        });

        // Iron golems are mended with iron, by anyone holding an ingot.
        UseEntityCallback.EVENT.register((user, world, hand, target, hit) -> {
            if (world.isClient() || hand != Hand.MAIN_HAND) return ActionResult.PASS;
            if (!(target instanceof ServerPlayerEntity wearer)) return ActionResult.PASS;
            if (Wearing.typeOf(wearer) != EntityType.IRON_GOLEM) return ActionResult.PASS;

            ItemStack held = user.getStackInHand(hand);
            if (!held.isOf(Items.IRON_INGOT)) return ActionResult.PASS;
            if (wearer.getHealth() >= wearer.getMaxHealth()) return ActionResult.PASS;

            held.decrementUnlessCreative(1, user);
            wearer.heal(GOLEM_REPAIR_HEAL);
            world.playSound(null, wearer.getX(), wearer.getY(), wearer.getZ(),
                    SoundEvents.ENTITY_IRON_GOLEM_REPAIR, SoundCategory.NEUTRAL, 1.0f, 1.0f);
            return ActionResult.SUCCESS;
        });
    }

    /**
     * What an attacker counts AS. A mob is simply its own type; a player is whatever body they
     * are wearing, which is the same rule Relations reads everyone by — so another player in a
     * slime is a slime here too.
     */
    private static EntityType<?> attackerCountsAs(Entity attacker) {
        if (attacker == null) return null;
        if (attacker instanceof net.minecraft.entity.player.PlayerEntity player) {
            return Wearing.typeOf(player);
        }
        return attacker.getType();
    }

    /** How far a warden feels, and how often it sweeps. */
    private static final double WARDEN_SENSE_RANGE = 48.0;
    private static final int WARDEN_SENSE_EVERY = 10;
    private static final Map<UUID, java.util.Set<Entity>> sensed = new HashMap<>();

    /**
     * A warden is blind — the mod gives it permanent Blindness — and feels everything instead.
     * Every living thing in range is lit up, for THIS PLAYER ONLY, by handing their client a
     * doctored copy of each mob's flag byte. Nobody else sees a thing.
     *
     * The outline is drawn in its own pass, over the top of the world and after the fog, which is
     * why it reads straight through the blindness and through walls. That is the whole point:
     * blind, and yet nothing can hide from you.
     *
     * Re-swept twice a second, because the glow is only a packet — anything that wanders into
     * range, or that the server re-syncs for its own reasons, needs telling again.
     */
    private static void wardenSense(ServerPlayerEntity player, EntityType<?> body, UUID id) {
        java.util.Set<Entity> lit = sensed.get(id);

        if (body != EntityType.WARDEN) {
            if (lit == null) return;
            sensed.remove(id);
            for (Entity was : lit) Glow.restore(player, was);
            return;
        }
        if (player.getEntityWorld().getServer().getTicks() % WARDEN_SENSE_EVERY != 0) return;

        ServerWorld world = player.getEntityWorld();
        Box range = player.getBoundingBox().expand(WARDEN_SENSE_RANGE);
        java.util.Set<Entity> now = new java.util.HashSet<>();
        for (Entity felt : world.getOtherEntities(player, range,
                e -> e instanceof LivingEntity && e.isAlive())) {
            Glow.show(player, felt);
            now.add(felt);
        }
        // Anything that has left range gets its own flags back rather than staying lit for ever.
        if (lit != null) {
            for (Entity gone : lit) {
                if (!now.contains(gone)) Glow.restore(player, gone);
            }
        }
        sensed.put(id, now);
    }

    /** Two seconds between blinks, so crouching is a move rather than a way to vibrate. */
    private static final int SHULKER_BLINK_COOLDOWN = 40;
    private static final Map<UUID, Integer> blinkReady = new HashMap<>();

    /**
     * A shulker cannot walk, so crouching is how it gets anywhere: it shuts itself away and opens
     * somewhere else nearby. The cooldown is counted down here rather than held in Cooldowns,
     * because that is the ability slot's clock and the shulker's ability is its bullet — this is
     * a separate move on a separate timer, and putting it on the HUD would say the bullet was
     * unavailable when it is not.
     */
    private static void shulkerBlink(ServerPlayerEntity player, UUID id) {
        int left = blinkReady.getOrDefault(id, 0);
        if (left > 0) {
            blinkReady.put(id, left - 1);
            return;
        }
        if (!player.isSneaking()) return;
        blinkReady.put(id, SHULKER_BLINK_COOLDOWN);
        Drawbacks.teleportRandomly(player, player.getEntityWorld());
    }

    /** Every piglin that can hear the lid come off. Brain-driven, so the memory is set directly. */
    private static void angerTheBastion(ServerPlayerEntity thief) {
        ServerWorld world = thief.getEntityWorld();
        Box bastion = thief.getBoundingBox().expand(BASTION_RADIUS);
        for (Entity nearby : world.getOtherEntities(thief, bastion,
                e -> e.getType() == EntityType.PIGLIN || e.getType() == EntityType.PIGLIN_BRUTE)) {
            MobEntity piglin = (MobEntity) nearby;
            piglin.getBrain().remember(
                    net.minecraft.entity.ai.brain.MemoryModuleType.ATTACK_TARGET, thief);
            piglin.setTarget(thief);
        }
    }

    /** Every zombified piglin in earshot takes it personally. */
    private static void callTheHerd(ServerPlayerEntity struck, LivingEntity attacker) {
        ServerWorld world = struck.getEntityWorld();
        Box earshot = struck.getBoundingBox().expand(PIGLIN_CALL_RADIUS);
        for (Entity nearby : world.getOtherEntities(struck, earshot,
                e -> e instanceof ZombifiedPiglinEntity)) {
            ((MobEntity) nearby).setTarget(attacker);
        }
    }

    public static void tick(ServerPlayerEntity player) {
        EntityType<?> body = Wearing.typeOf(player);
        UUID id = player.getUuid();

        if (body == null) {
            shivering.remove(id);
            wardenSense(player, null, id);
            return;
        }

        if (Passives.FLOPS_ON_LAND.contains(body)) flop(player);
        if (body == EntityType.SHULKER) shulkerBlink(player, id);
        wardenSense(player, body, id);
        if (body == EntityType.DOLPHIN) drownSlowly(player);
        // shiver() clears its own timer for any body it does not apply to, so the old
        // else-branch that did it here is gone.
        shiver(player, body, id);
    }

    /**
     * A fish out of water does not walk, it flails. Every half second it throws itself somewhere
     * it did not intend to go, which is what makes land so hard to cross.
     */
    private static void flop(ServerPlayerEntity player) {
        if (player.isTouchingWater() || !player.isOnGround()) return;
        if (player.age % 4 != 0) return;
        var random = player.getRandom();
        Push.set(player, new net.minecraft.util.math.Vec3d(
                (random.nextDouble() - 0.5) * 0.9, 0.45, (random.nextDouble() - 0.5) * 0.9));
        ServerWorld world = player.getEntityWorld();
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENTITY_COD_FLOP, SoundCategory.PLAYERS, 0.6f, 1.0f);
    }

    /** A dolphin has to surface, and the game gives a player no reason to — so it just runs out. */
    private static void drownSlowly(ServerPlayerEntity player) {
        if (player.getAir() > 0) {
            player.setAir(player.getAir() - 1);
            return;
        }
        ServerWorld world = player.getEntityWorld();
        player.damage(world, world.getDamageSources().drown(), 1.0f);
    }

    /** What each Nether body turns into once the overworld has had long enough with it. */
    private static EntityType<?> overworldRuinOf(EntityType<?> body) {
        if (body == EntityType.HOGLIN) return EntityType.ZOGLIN;
        if (body == EntityType.PIGLIN || body == EntityType.PIGLIN_BRUTE) {
            return EntityType.ZOMBIFIED_PIGLIN;
        }
        return null;
    }

    /**
     * A Nether body out of the Nether shakes itself apart. Hoglins become zoglins, piglins and
     * brutes become zombified piglins — each to its own vanilla counterpart, on vanilla's own
     * 300-tick clock.
     *
     * The nausea runs for exactly that long, so the sickness IS the countdown: it starts when the
     * overworld does and empties as the body gives out. No particles — the ash cloud read as
     * something being on fire rather than something going wrong.
     */
    private static void shiver(ServerPlayerEntity player, EntityType<?> body, UUID id) {
        EntityType<?> ruin = overworldRuinOf(body);
        ServerWorld world = player.getEntityWorld();
        if (ruin == null || world.getRegistryKey() == World.NETHER) {
            shivering.remove(id);
            return;
        }

        int elapsed = shivering.merge(id, 1, Integer::sum);
        // Re-asserted only when it has run low, rather than every tick: re-adding an effect the
        // client is already fading is what made the vex's blindness flash.
        var sick = player.getStatusEffect(StatusEffects.NAUSEA);
        if (sick == null || sick.getDuration() < 40) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA,
                    SHIVER_TICKS - elapsed + 40, 0, false, false, true));
        }
        if (elapsed < SHIVER_TICKS) return;

        shivering.remove(id);
        player.removeStatusEffect(StatusEffects.NAUSEA);
        Body current = Bodies.get(player);
        if (current == null) return;
        // The body itself changes: same health, same everything, different animal.
        Bodies.convertTo(player, ruin);
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENTITY_HOGLIN_CONVERTED_TO_ZOMBIFIED, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    /** Meat is meat to a wolf, rot included. */
    public static boolean eatAsWolf(ServerPlayerEntity player, ItemStack stack) {
        if (Wearing.typeOf(player) != EntityType.WOLF) return false;
        if (!stack.isIn(ItemTags.WOLF_FOOD) && !stack.isOf(Items.ROTTEN_FLESH)) return false;
        player.heal(WOLF_MEAT_HEAL);
        return true;
    }

    /**
     * Bamboo is a mouthful, cake is a meal. Set directly rather than through HungerManager.add,
     * whose saturation is a MULTIPLIER of the food value — the numbers asked for here are flat.
     */
    public static boolean eatAsPanda(ServerPlayerEntity player, ItemStack stack) {
        if (Wearing.typeOf(player) != EntityType.PANDA) return false;
        int food;
        if (stack.isOf(Items.BAMBOO)) food = 2;
        else if (stack.isOf(Items.CAKE)) food = 10;
        else return false;

        var hunger = player.getHungerManager();
        hunger.setFoodLevel(Math.min(20, hunger.getFoodLevel() + food));
        hunger.setSaturationLevel(Math.min(hunger.getFoodLevel(), hunger.getSaturationLevel() + 2.0f));
        stack.decrementUnlessCreative(1, player);
        return true;
    }

    /** A breeze does not run, it launches. Sprinting off the ground throws it forward. */
    public static void breezeLeap(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        boolean grounded = player.isOnGround();
        boolean wasGrounded = onGround.getOrDefault(id, true);
        onGround.put(id, grounded);

        if (Wearing.typeOf(player) != EntityType.BREEZE) return;
        // Only on the tick you actually LEAVE the ground. Checking "sprinting and on the ground"
        // is true every tick you run, which launched you continuously instead of once.
        if (grounded || !wasGrounded || !player.isSprinting()) return;
        var look = player.getRotationVec(1.0f);
        Push.add(player, new net.minecraft.util.math.Vec3d(look.x * 0.8, 0.25, look.z * 0.8));
    }

    private static final Map<UUID, Boolean> onGround = new HashMap<>();


    public static void forget(ServerPlayerEntity player) {
        blinkReady.remove(player.getUuid());
        sensed.remove(player.getUuid());
        onGround.remove(player.getUuid());
        shivering.remove(player.getUuid());
    }
}
