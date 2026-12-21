package com.studiobing.wishes.body;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.conversion.EntityConversionContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Difficulty;

import java.util.Map;
import java.util.Set;

/**
 * The other half of wearing something. A body is not a costume you pick for its perks — a
 * skeleton is safe from skeletons and on fire at dawn, and an enderman is powerful and cannot
 * cross a river. These are the reasons a body stops being the right one.
 */
public final class Drawbacks {
    private Drawbacks() {}

    /** Burns in daylight. Husks, wither skeletons and zombified piglins do not, and are absent. */
    private static final Set<EntityType<?>> SUNLIGHT_BURNS = Set.of(
            EntityType.ZOMBIE, EntityType.ZOMBIE_VILLAGER, EntityType.SKELETON, EntityType.STRAY,
            EntityType.BOGGED, EntityType.DROWNED, EntityType.PHANTOM);

    /** Hurt by water, and by rain, the way the mob itself is. */
    private static final Set<EntityType<?>> HURT_BY_WATER = Set.of(
            EntityType.ENDERMAN, EntityType.BLAZE, EntityType.SNOW_GOLEM, EntityType.STRIDER,
            EntityType.BEE);

    /** How far a body throws what it hits, upward, on top of the ordinary knockback. */
    private static final Map<EntityType<?>, Double> LAUNCHES = Map.of(
            EntityType.IRON_GOLEM, 0.55,
            EntityType.RAVAGER, 0.45,
            EntityType.WARDEN, 0.6,
            EntityType.HOGLIN, 0.5,
            EntityType.ZOGLIN, 0.5,
            EntityType.GOAT, 0.4);

    /** Bodies that turn a villager rather than killing it. */
    private static final Set<EntityType<?>> ZOMBIFIES_VILLAGERS = Set.of(
            EntityType.ZOMBIE, EntityType.ZOMBIE_VILLAGER, EntityType.HUSK, EntityType.DROWNED);

    private static final float SHULKER_ESCAPE_CHANCE = 0.5f;
    private static final float SNOW_MELTS_ABOVE = 1.0f;
    private static final float WATER_DAMAGE = 1.0f;
    private static final int BURN_SECONDS = 8;

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            // Taking a hit as a shulker sometimes bounces you elsewhere, as it does for them.
            if (taken > 0.0f && entity instanceof ServerPlayerEntity hurt
                    && Wearing.typeOf(hurt) == EntityType.SHULKER
                    && hurt.getRandom().nextFloat() < SHULKER_ESCAPE_CHANCE) {
                teleportRandomly(hurt, hurt.getEntityWorld());
            }

            if (blocked || taken <= 0.0f) return;
            if (!(source.getAttacker() instanceof ServerPlayerEntity player)) return;

            EntityType<?> body = Wearing.typeOf(player);
            // Everybody who isn't a mob right now. Asking the map below for nobody's launch is an error, and it would end the hit halfway.
            if (body == null) return;
            venom(player, entity, body);
            // A ravager throws its head forward when it connects.
            if (body == EntityType.RAVAGER) Net.animate(player, Net.AnimateS2C.RAVAGER_ROAR);

            Double lift = LAUNCHES.get(body);
            if (lift == null) return;
            Push.add(entity, new net.minecraft.util.math.Vec3d(0.0, lift, 0.0));
        });

        // A zombie does not kill a villager, it makes another zombie. Cancelling the death and
        // converting is exactly how vanilla does it, which is why the villager keeps its trades.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, damage) -> {
            if (!(entity instanceof VillagerEntity villager)) return true;
            if (!(source.getAttacker() instanceof ServerPlayerEntity player)) return true;
            EntityType<?> killerBody = Wearing.typeOf(player);
            if (killerBody == null || !ZOMBIFIES_VILLAGERS.contains(killerBody)) return true;

            if (!(villager.getEntityWorld() instanceof ServerWorld world)) return true;
            if (!convertsAt(world.getDifficulty(), villager)) return true;

            villager.convertTo(EntityType.ZOMBIE_VILLAGER,
                    EntityConversionContext.create(villager, true, true),
                    converted -> {
                        converted.initialize(world, world.getLocalDifficulty(converted.getBlockPos()),
                                SpawnReason.CONVERSION, null);
                        converted.setVillagerData(villager.getVillagerData());
                        converted.setOfferData(villager.getOffers().copy());
                        converted.setExperience(villager.getExperience());
                        world.syncWorldEvent(null, 1026, converted.getBlockPos(), 0);
                    });
            return false;
        });
    }

    /** Vanilla's odds: never on easy, half the time on normal, always on hard. */
    private static boolean convertsAt(Difficulty difficulty, VillagerEntity villager) {
        return switch (difficulty) {
            case PEACEFUL, EASY -> false;
            case NORMAL -> villager.getRandom().nextBoolean();
            case HARD -> true;
        };
    }

    /** Some bodies leave something behind in whatever they hit. */
    private static void venom(ServerPlayerEntity player, LivingEntity victim, EntityType<?> body) {
        if (!(victim instanceof LivingEntity target)) return;
        ServerWorld world = player.getEntityWorld();

        if (body == EntityType.CAVE_SPIDER) {
            // A cave spider's own numbers: nothing on easy, 7 seconds normal, 15 on hard.
            int seconds = switch (world.getDifficulty()) {
                case PEACEFUL, EASY -> 0;
                case NORMAL -> 7;
                case HARD -> 15;
            };
            if (seconds > 0) {
                target.addStatusEffect(
                        new StatusEffectInstance(StatusEffects.POISON, seconds * 20, 0), player);
            }
        } else if (body == EntityType.WITHER_SKELETON) {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 200, 0), player);
        }
    }

    /**
     * A snow golem freezes the ground under itself. Same conditions vanilla uses: somewhere cold
     * enough, on ground snow can actually sit on, and only where there is nothing already.
     */
    public static void trail(ServerPlayerEntity player, EntityType<?> body) {
        if (body != EntityType.SNOW_GOLEM || !player.isOnGround()) return;
        ServerWorld world = player.getEntityWorld();
        BlockPos pos = player.getBlockPos();
        // Only genuinely hot biomes melt it. Vanilla's own threshold is "below 0.8", but plains
        // is EXACTLY 0.8 — so the faithful number silently means no trail in the commonest
        // biome there is, which is why nothing was appearing.
        if (world.getBiome(pos).value().getTemperature() >= SNOW_MELTS_ABOVE) return;
        if (!world.getBlockState(pos).isAir()) return;
        BlockState snow = Blocks.SNOW.getDefaultState();
        if (!snow.canPlaceAt(world, pos)) return;
        world.setBlockState(pos, snow);
    }

    /** Run on a cadence rather than every tick — often enough to feel immediate, cheap enough. */
    public static void tick(ServerPlayerEntity player) {
        EntityType<?> body = Wearing.typeOf(player);
        if (body == null) return;
        ServerWorld world = player.getEntityWorld();

        if (HURT_BY_WATER.contains(body) && player.isTouchingWaterOrRain()) {
            player.damage(world, world.getDamageSources().drown(), WATER_DAMAGE);
            // An enderman does not stand there and take it — it panics somewhere else.
            if (body == EntityType.ENDERMAN) teleportRandomly(player, world);
        }

        // A shulker in water shuts itself away somewhere else.
        if (body == EntityType.SHULKER && player.isTouchingWater()) {
            teleportRandomly(player, world);
        }

        if (SUNLIGHT_BURNS.contains(body) && burning(player, world)) {
            player.setOnFireFor(BURN_SECONDS);
        }
    }

    /**
     * The enderman's own escape: somewhere within 64 blocks horizontally and 32 vertically,
     * landing on the first solid ground under the chosen spot. Sixteen attempts, then it gives
     * up and stays wet — the same shape as vanilla's, which can also fail.
     */
    public static void teleportRandomly(ServerPlayerEntity player, ServerWorld world) {
        for (int attempt = 0; attempt < 16; attempt++) {
            double x = player.getX() + (world.random.nextDouble() - 0.5) * 64.0;
            double z = player.getZ() + (world.random.nextDouble() - 0.5) * 64.0;
            int y = (int) player.getY() + world.random.nextInt(64) - 32;

            BlockPos.Mutable pos = new BlockPos.Mutable(MathHelper.floor(x), y, MathHelper.floor(z));
            while (pos.getY() > world.getBottomY() && !world.getBlockState(pos).blocksMovement()) {
                pos.move(0, -1, 0);
            }
            if (pos.getY() <= world.getBottomY()) continue;

            BlockPos landing = pos.up();
            if (!world.getBlockState(landing).isAir()) continue;
            if (!world.getBlockState(landing.up()).isAir()) continue;
            if (!world.getFluidState(landing).isEmpty()) continue;

            world.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1.0f, 1.0f);
            player.teleport(world, landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5,
                    java.util.Set.of(), player.getYaw(), player.getPitch(), false);
            world.playSound(null, landing.getX(), landing.getY(), landing.getZ(),
                    SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1.0f, 1.0f);
            return;
        }
    }

    /** Vanilla's own rule: daylight, open sky, dry, and no helmet to hide under. */
    private static boolean burning(ServerPlayerEntity player, ServerWorld world) {
        if (!world.isDay() || world.isRaining()) return false;
        if (player.isTouchingWaterOrRain()) return false;
        if (!player.getEquippedStack(EquipmentSlot.HEAD).isEmpty()) return false;
        return world.isSkyVisible(player.getBlockPos());
    }

}
