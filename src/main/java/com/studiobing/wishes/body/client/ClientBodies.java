package com.studiobing.wishes.body.client;

import com.studiobing.wishes.body.Body;
import com.studiobing.wishes.Wishes;
import com.studiobing.wishes.body.Snapshot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side record of what everyone is wearing, plus one stand-in mob per player that the
 * renderer draws in their place. The stand-in is never added to the world — same trick as the
 * ghost in Inside Player — so it costs nothing but a model and never ticks or collides.
 */
public final class ClientBodies {
    private ClientBodies() {}

    private record Entry(Body body, LivingEntity dummy) {}

    private static final Map<UUID, Entry> BODIES = new HashMap<>();

    public static void set(UUID player, Body body) {
        Entry existing = BODIES.get(player);
        if (existing != null && existing.body().equals(body)) return;
        BODIES.put(player, new Entry(body, build(body.type(), body.data())));
        // Dimensions and eye height are cached on the entity, so the shape has to be recomputed
        // on this side too or the camera stays at player height.
        var world = MinecraftClient.getInstance().world;
        if (world != null) {
            var entity = world.getPlayerByUuid(player);
            if (entity != null) entity.calculateDimensions();
        }
    }

    /** What this player is wearing, as far as the client knows. */
    public static Body bodyOf(UUID player) {
        Entry entry = BODIES.get(player);
        return entry == null ? null : entry.body();
    }

    /** Whoever this was is a person again, with a person's eyes. */
    public static void clear(UUID player) {
        BODIES.remove(player);
        var world = MinecraftClient.getInstance().world;
        var entity = world == null ? null : world.getPlayerByUuid(player);
        if (entity != null) entity.calculateDimensions();
    }

    public static void clearAll() {
        BODIES.clear();
    }

    /**
     * A frog's tongue is the frog's own: give it a target and start its tongue animation, and
     * vanilla stretches the tongue out to whatever it is aimed at. Same reason the Immortal Frog
     * mod never had to draw one — the entity IS a frog, so its renderer already knows how.
     */
    public static void tongue(UUID player, int target) {
        LivingEntity dummy = dummyFor(player);
        if (!(dummy instanceof net.minecraft.entity.passive.FrogEntity frog)) return;
        var world = MinecraftClient.getInstance().world;
        if (world == null) return;

        // The tongue always comes out, hit or miss. A target only decides where it reaches.
        frog.usingTongueAnimationState.start(frog.age);
        frog.clearFrogTarget();
        if (target >= 0) {
            var caught = world.getEntityById(target);
            if (caught != null) frog.setFrogTarget(caught);
        }
        // Let go again shortly, or the mouth keeps straining after something that has gone.
        hold(frog, NetAnim.FROG_TONGUE, 12);
    }

    /** Points a guardian body's beam at something, which is what makes the renderer draw it. */
    public static void beam(UUID player, int target) {
        LivingEntity dummy = dummyFor(player);
        if (dummy instanceof net.minecraft.entity.mob.GuardianEntity guardian) {
            ((com.studiobing.wishes.body.mixin.GuardianInvoker) guardian).wishbody$setBeamTarget(target);
        }
    }

    /** Plays an animation on somebody's stand-in — the only way to reach a mob's own poses. */
    public static void animate(UUID player, byte animation) {
        LivingEntity dummy = dummyFor(player);
        if (dummy == null) return;
        if (dummy instanceof net.minecraft.entity.mob.WardenEntity warden) {
            switch (animation) {
                case NetAnim.CHARGE -> warden.chargingSonicBoomAnimationState.start(warden.age);
                case NetAnim.BOOM -> warden.attackingAnimationState.start(warden.age);
                default -> { }
            }
        } else if (animation == NetAnim.BEE_STING
                && dummy instanceof net.minecraft.entity.passive.BeeEntity bee) {
            ((com.studiobing.wishes.body.mixin.BeeInvoker) bee).wishbody$setHasStung(true);
            stung.add(bee);
            hold(bee, NetAnim.BEE_STING, 20);
            report("bee sting arrived");
        } else if (animation == NetAnim.SHEEP_EAT
                && dummy instanceof net.minecraft.entity.passive.SheepEntity sheep) {
            // Vanilla's own grass-eating status: it sets the 40-tick timer the head-lowering is
            // drawn from. No hold needed — a sheep is not hand-driven, so its own tick counts
            // the timer back down and the animation plays itself out.
            sheep.handleStatus(
                    net.minecraft.entity.EntityStatuses.SET_SHEEP_EAT_GRASS_TIMER_OR_PRIME_TNT_MINECART);
        } else if (animation == NetAnim.PUFFERFISH_PUFF
                && dummy instanceof net.minecraft.entity.passive.PufferfishEntity puffer) {
            hold(puffer, NetAnim.PUFFERFISH_PUFF, PUFF_TICKS);
        } else if (animation == NetAnim.PANDA_ROLL
                && dummy instanceof net.minecraft.entity.passive.PandaEntity panda) {
            hold(panda, NetAnim.PANDA_ROLL, ROLL_HOLD_TICKS);
        } else if (animation == NetAnim.RAVAGER_ROAR
                && dummy instanceof net.minecraft.entity.mob.RavagerEntity ravager) {
            ((com.studiobing.wishes.body.mixin.RavagerAccessor) ravager).wishbody$setAttackTick(10);
        } else if (animation == NetAnim.POLAR_BEAR_SWIPE
                && dummy instanceof net.minecraft.entity.passive.PolarBearEntity bear) {
            bear.setWarning(true);
            hold(bear, NetAnim.POLAR_BEAR_SWIPE, 20);
        } else if (animation == NetAnim.GHAST_CHARGE
                && dummy instanceof net.minecraft.entity.mob.GhastEntity ghast) {
            ghast.setShooting(true);
            hold(ghast, NetAnim.GHAST_CHARGE, 20);
        } else if (animation == NetAnim.CREEPER_IGNITE
                && dummy instanceof net.minecraft.entity.mob.CreeperEntity creeper) {
            // Ignited plus the ordinary tick is all the swell needs; the client copy never
            // explodes on its own, because vanilla gates that on the server side.
            creeper.ignite();
        }
    }

    /** Local copy of the packet's constants so the client code reads clearly. */
    private static final class NetAnim {
        static final byte CHARGE = 0;
        static final byte BOOM = 1;
        static final byte CREEPER_IGNITE = 2;
        static final byte PANDA_ROLL = 3;
        static final byte RAVAGER_ROAR = 4;
        static final byte BEE_STING = 5;
        static final byte POLAR_BEAR_SWIPE = 6;
        static final byte GHAST_CHARGE = 7;
        static final byte PANDA_EAT = 8;
        static final byte FROG_TONGUE = 9;
        static final byte PUFFERFISH_PUFF = 10;
        static final byte SHEEP_EAT = 11;
    }

    /**
     * The stand-in has to TICK or nothing about it can animate — a bat never flaps, an allay
     * never raises its arms to hold anything, a fish never notices it is out of water. Ticking
     * is safe for most bodies because it is a client-side entity: mob AI and movement are both
     * gated on the logical server, so all that runs is animation and water bookkeeping.
     *
     * THREE bodies are the exception, and they are hand-driven instead. Their own tick reads AI
     * state a puppet does not have, so it does not merely fail to help — it actively fights us.
     */
    private static final Set<net.minecraft.entity.EntityType<?>> HAND_DRIVEN = Set.of(
            net.minecraft.entity.EntityType.SHULKER,
            net.minecraft.entity.EntityType.BAT,
            net.minecraft.entity.EntityType.AXOLOTL,
            // These all animate procedurally off age and limb swing. Their own tick recomputes
            // limb swing from the stand-in's (nonexistent) movement, fighting the values mirrored
            // from the player — one set of numbers per tick, the other per frame, which reads as
            // jitter. Not ticking them leaves the mirrored values standing.
            net.minecraft.entity.EntityType.BREEZE,
            net.minecraft.entity.EntityType.VEX,
            net.minecraft.entity.EntityType.BLAZE,
            net.minecraft.entity.EntityType.SILVERFISH,
            net.minecraft.entity.EntityType.PHANTOM,
            net.minecraft.entity.EntityType.TURTLE,
            net.minecraft.entity.EntityType.COPPER_GOLEM,
            // The armadillo's tick decides for itself that nothing is frightening it and
            // unrolls again, one tick after crouching rolls it up.
            net.minecraft.entity.EntityType.ARMADILLO,
            net.minecraft.entity.EntityType.GHAST,
            net.minecraft.entity.EntityType.CAMEL,
            net.minecraft.entity.EntityType.CAMEL_HUSK,
            net.minecraft.entity.EntityType.BEE,
            net.minecraft.entity.EntityType.FROG,
            net.minecraft.entity.EntityType.ALLAY,
            // The panda's own tick is a SECOND writer to playingTicks, which is the single value
            // its somersault is drawn from. Ten attempts at out-ordering that writer failed in
            // one way or another; taking the tick away leaves exactly one writer — this file.
            net.minecraft.entity.EntityType.PANDA,
            net.minecraft.entity.EntityType.COD,
            net.minecraft.entity.EntityType.SALMON,
            net.minecraft.entity.EntityType.TROPICAL_FISH,
            net.minecraft.entity.EntityType.PUFFERFISH,
            // The warden's own tick restarts its roar and its sound every tick it is angry.
            net.minecraft.entity.EntityType.WARDEN);

    public static void tickAll() {
        var world = MinecraftClient.getInstance().world;
        if (world == null) return;
        for (var entry : BODIES.entrySet()) {
            LivingEntity dummy = entry.getValue().dummy();
            if (dummy == null || broken.contains(dummy)) continue;
            var owner = world.getPlayerByUuid(entry.getKey());
            if (owner == null) continue;

            // Another player's entity may only have been created AFTER their body arrived —
            // walking into view builds it fresh at player size, and nothing recalculates it.
            // Checking the shape each tick catches that; it is a float compare when correct.
            // Compared against the BOUNDING BOX, not getDimensions. getDimensions runs through
            // our own mixin and so always reports the body's size whether or not the entity has
            // actually been resized — the check agreed with itself and never fired, which is why
            // other players' hitboxes were right only when the sync-time call happened to land.
            var body = entry.getValue().body();
            var box = owner.getBoundingBox();
            if (Math.abs(box.getLengthX() - body.width() * owner.getScale()) > 1.0E-3
                    || Math.abs(box.getLengthY() - body.height() * owner.getScale()) > 1.0E-3) {
                owner.calculateDimensions();
            }

            // Position first, so the tick sees where the body actually is (in water, on fire).
            BodyMirror.mirror(owner, dummy);

            // Age advances for EVERY stand-in, hand-driven or not.
            //
            // It is NOT the entity's own tick that does this in vanilla — Entity.tick and
            // baseTick never touch the field. `entity.age++` lives in ClientWorld.tickEntity, and
            // a stand-in is never added to the world, so calling dummy.tick() below leaves the
            // age at zero for ever. Only the hand-driven branch used to step it, which is why
            // every ticked body had a frozen clock without anything looking obviously broken.
            //
            // That clock is what the wither's shield scrolls on: EntityRenderState.age is
            // entity.age + tickDelta, and the energy swirl takes its texture offsets from it. At
            // a constant age the offsets never move, so the swirl sat motionless on the model —
            // which is the "banding" that has been chased since 2026-08-23.
            dummy.age++;

            if (HAND_DRIVEN.contains(dummy.getType())) {
                // And so does the water check, which is normally part of the tick these bodies
                // never run — without it a fish in the sea still believes it is on land.
                try {
                    ((com.studiobing.wishes.body.mixin.WaterStateInvoker) dummy).wishbody$updateWaterState();
                } catch (Throwable ignored) {
                    // A body that cannot answer simply stays dry; not worth losing the frame over.
                }
                steer(dummy);
                holdPoses(owner, dummy);
                continue;
            }

            try {
                // Before AND after: before so the mob's own tick ADVANCES the animation with the
                // pose already on, after so the same tick cannot clear it again.
                holdPoses(owner, dummy);
                dummy.tick();
                holdPoses(owner, dummy);
            } catch (Throwable failure) {
                broken.add(dummy);
                Wishes.LOG.warn("{} cannot be ticked; it will not animate",
                        dummy.getType(), failure);
            }
        }
    }

    /**
     * Drives the three bodies that cannot drive themselves.
     *
     * A BAT re-decides every tick whether it is roosting. Hanging needs a block above, so as a
     * player the answer flickers, and a flickering roost flag stops and restarts the wing
     * animation every tick — that is the jitter. Letting it tick at all reintroduces the flicker,
     * so it does not tick; the flying animation is simply started and left running.
     *
     * An AXOLOTL's model reads four InterpolatedFlipFlops that only its BRAIN ever steps. A puppet
     * has no brain, so they stay at zero forever and NOTHING moves. They are stepped here instead,
     * from what is actually true of the player.
     *
     * A SHULKER spends its tick dragging itself onto the nearest block face. It gets no tick and
     * no movement at all (see RootedMixin).
     */
    private static void steer(LivingEntity dummy) {
        if (dummy instanceof net.minecraft.entity.passive.BatEntity bat) {
            bat.setRoosting(false);
            bat.roostingAnimationState.stop();
            bat.flyingAnimationState.startIfNotRunning(bat.age);
        } else if (dummy instanceof net.minecraft.entity.mob.BreezeEntity breeze) {
            // The breeze idles with its head and rods always; the sliding pose is its lean, and
            // belongs on only while it is actually going somewhere.
            breeze.idleAnimationState.startIfNotRunning(breeze.age);
            if (breeze.getVelocity().horizontalLengthSquared() > 4.0E-3) {
                breeze.slidingAnimationState.startIfNotRunning(breeze.age);
            } else {
                breeze.slidingAnimationState.stop();
            }
        } else if (dummy instanceof net.minecraft.entity.passive.ArmadilloEntity armadillo) {
            // Hand-driven, so its own updateAnimationStates never runs — and THAT is where the
            // shell animation lives, and where the head gets tucked away. Driven here instead.
            var rolling = armadillo.rollingAnimationState;
            var scared = armadillo.scaredAnimationState;
            var unrolling = armadillo.unrollingAnimationState;
            switch (armadillo.getState()) {
                case ROLLING -> { rolling.startIfNotRunning(armadillo.age); scared.stop(); unrolling.stop(); }
                case SCARED -> { scared.startIfNotRunning(armadillo.age); rolling.stop(); unrolling.stop(); }
                case UNROLLING -> { unrolling.startIfNotRunning(armadillo.age); rolling.stop(); scared.stop(); }
                default -> { rolling.stop(); scared.stop(); unrolling.stop(); }
            }
        } else if (dummy instanceof net.minecraft.entity.mob.ShulkerEntity shulker) {
            // Drop the block it thinks it is stuck to, or it is drawn back at that block.
            ((com.studiobing.wishes.body.mixin.ShulkerAccessor) shulker).wishbody$setLastAttachedBlock(null);
        } else if (dummy instanceof net.minecraft.entity.passive.FrogEntity frog) {
            // A frog's leap is its own animation; run it whenever the player is off the ground.
            if (!frog.isOnGround()) frog.longJumpingAnimationState.startIfNotRunning(frog.age);
            else frog.longJumpingAnimationState.stop();
        } else if (dummy instanceof net.minecraft.entity.mob.PhantomEntity phantom) {
            trail(phantom, net.minecraft.particle.ParticleTypes.MYCELIUM, 0.3);
        } else if (dummy instanceof net.minecraft.entity.mob.BlazeEntity blaze) {
            trail(blaze, net.minecraft.particle.ParticleTypes.LARGE_SMOKE, 0.4);
        } else if (dummy instanceof net.minecraft.entity.passive.PandaEntity panda) {
            // Everything the panda shows is now set here and nowhere else.
            panda.setEating(false);
            panda.setPlaying(false);
            panda.setLyingOnBack(false);

            // Sitting is a smoothed float its tick would have eased; eased here instead.
            var access = (com.studiobing.wishes.body.mixin.PandaAccessor) panda;
            float sit = pandaSit.getOrDefault(panda, 0.0f);
            float target = panda.isSitting() ? 1.0f : 0.0f;
            sit += Math.clamp(target - sit, -0.15f, 0.15f);
            pandaSit.put(panda, sit);
            access.wishbody$setLastSitting(sit);
            access.wishbody$setSitting(sit);
        } else if (dummy instanceof net.minecraft.entity.passive.AllayEntity allay) {
            // An allay raises its arms over several ticks; hand-driven it never would, so the
            // amount is written straight from whether there is anything to hold.
            var access = (com.studiobing.wishes.body.mixin.AllayAccessor) allay;
            float held = access.wishbody$getItemHold();
            float target = allay.getMainHandStack().isEmpty() ? 0.0f : 5.0f;
            float next = held + Math.clamp(target - held, -0.5f, 0.5f);
            access.wishbody$setLastItemHold(held);
            access.wishbody$setItemHold(next);
        } else if (dummy instanceof net.minecraft.entity.passive.AxolotlEntity axolotl) {
            boolean inWater = axolotl.isTouchingWater();
            boolean moving = axolotl.getVelocity().horizontalLengthSquared() > 1.0E-4;
            axolotl.playingDeadFf.tick(false);
            axolotl.inWaterFf.tick(inWater);
            axolotl.onGroundFf.tick(!inWater && axolotl.isOnGround());
            axolotl.isMovingFf.tick(moving);
        }
    }

    /**
     * Momentary poses, and the tick they expire on.
     *
     * These have to be RE-APPLIED every tick, not set once: the mob's own tick clears them again
     * a tick later — a panda stops eating, a horse stops jumping, a ghast shuts its mouth — so a
     * single set is undone before it is ever drawn. Holding them until the window runs out is
     * what actually makes them visible.
     */
    private static final Map<LivingEntity, Integer> holdUntil = new WeakHashMap<>();
    private static final Map<LivingEntity, Byte> holdWhat = new WeakHashMap<>();

    private static final int PANDA_POSE_TICKS = 32;
    /**
     * One full somersault, and it is THIRTY-TWO ticks, not seven.
     *
     * PandaEntityRenderer.setupTransforms turns the panda in four quarters, each 90 degrees:
     * floor(playingTicks) under 8, under 16, under 24, under 32. Seven is only the DIVISOR
     * inside a quarter -- 90 * i / 7 -- so the eighth tick of each quarter lands exactly on the
     * next right angle. Reading that 7 as the whole animation is what made the roll stop dead a
     * quarter of the way round: playingTicks never got past the first branch, and the hold then
     * forced it to 0, snapping the panda upright mid-turn. At 32 the fourth quarter finishes on
     * 270 + 90 = 360 and it comes back up on its feet by itself.
     */
    private static final int ROLL_ANIMATION_TICKS = 32;
    /**
     * How many of those 32 the counter covers per tick. The renderer does not care how fast the
     * number climbs, only what it is, so this is the whole speed control for the somersault:
     * two a tick turns it in half the time, one a tick is vanilla's own pace. Back to 1 -- the
     * doubled spin read as frantic rather than fast.
     */
    private static final int ROLL_SPIN_RATE = 1;
    /** Which makes the roll itself 16 ticks long, and that is what the hold runs for. */
    private static final int ROLL_HOLD_TICKS = ROLL_ANIMATION_TICKS / ROLL_SPIN_RATE;
    private static final int PUFF_TICKS = 40;
    private static final int PANDA_EASE = 6;

    /** Eases 0 to 1 as a pose comes on, holds, then eases back out so nothing snaps. */
    private static float poseAmount(LivingEntity dummy, int until, boolean over) {
        if (over) return 0.0f;
        int total = holdTotal.getOrDefault(dummy, PANDA_POSE_TICKS);
        int left = until - dummy.age;
        float rising = (total - left) / (float) PANDA_EASE;
        float falling = left / (float) PANDA_EASE;
        return Math.clamp(Math.min(rising, falling), 0.0f, 1.0f);
    }

    private static final Map<LivingEntity, Integer> holdTotal = new WeakHashMap<>();
    private static final Map<LivingEntity, Float> pandaSit = new WeakHashMap<>();

    private static void hold(LivingEntity dummy, byte pose, int ticks) {
        holdUntil.put(dummy, dummy.age + ticks);
        holdTotal.put(dummy, ticks);
        holdWhat.put(dummy, pose);
    }

    /**
     * The particles a mob sheds as it moves. A stand-in never ticks far enough into its own
     * movement code to shed them, so they are thrown here instead.
     */
    private static void trail(LivingEntity dummy, net.minecraft.particle.ParticleEffect effect,
                              double spread) {
        var world = MinecraftClient.getInstance().world;
        if (world == null || dummy.age % 2 != 0) return;
        var random = dummy.getRandom();
        world.addParticleClient(effect,
                dummy.getX() + (random.nextDouble() - 0.5) * spread * 2,
                dummy.getY() + dummy.getHeight() * 0.5,
                dummy.getZ() + (random.nextDouble() - 0.5) * spread * 2,
                0.0, 0.0, 0.0);
    }

    /** A handful of lines only, so a stubborn animation says what it actually did. */
    private static final Set<String> reported = new java.util.HashSet<>();

    private static void report(String what) {
        if (reported.size() < 20 && reported.add(what)) {
            Wishes.LOG.info("{}", what);
        }
    }

    /** Once a bee has lost its stinger it never gets it back, so the flag is re-asserted. */
    private static final Set<LivingEntity> stung =
            Collections.newSetFromMap(new WeakHashMap<>());

    private static void holdPoses(net.minecraft.entity.player.PlayerEntity owner,
                                  LivingEntity dummy) {
        if (stung.contains(dummy) && dummy instanceof net.minecraft.entity.passive.BeeEntity bee) {
            ((com.studiobing.wishes.body.mixin.BeeInvoker) bee).wishbody$setHasStung(true);
        }
        // The sting itself: the bee rolls onto its side and back again over the hold.
        Integer stingEnd = holdUntil.get(dummy);
        if (stingEnd != null && holdWhat.getOrDefault(dummy, (byte) -1) == NetAnim.BEE_STING
                && dummy instanceof net.minecraft.entity.passive.BeeEntity stinger) {
            // 0 to 1, NOT degrees: vanilla clamps this to that range and the model turns it
            // into the angle itself. Feeding it 90 asked for ninety tilts instead of one.
            float roll = poseAmount(stinger, stingEnd, stinger.age > stingEnd);
            var access = (com.studiobing.wishes.body.mixin.BeeAccessor) stinger;
            access.wishbody$setLastPitch(roll);
            access.wishbody$setCurrentPitch(roll);
        }
        // Two things a panda does on its own that it should not, both settled every tick rather
        // than only while a pose is held — otherwise they persist once the hold has gone.
        if (dummy instanceof net.minecraft.entity.passive.PandaEntity panda) {
            // A sitting panda holding anything decides to EAT it. The stand-in is holding
            // whatever the player is, so crouching with an item in hand had it chewing a sword.
            panda.setEating(false);

            // And the somersault counter is forced back to zero whenever no roll is running, so
            // a roll cannot leave the panda stuck part-way through its turn.
            boolean rolling = holdWhat.getOrDefault(dummy, (byte) -1) == NetAnim.PANDA_ROLL
                    && holdUntil.containsKey(dummy);
            if (!rolling) panda.playingTicks = 0;
        }

        // A horse rears for exactly as long as the player is off the ground going up.
        if (dummy instanceof net.minecraft.entity.passive.AbstractHorseEntity horse
                && com.studiobing.wishes.body.Passives.HORSE_FAMILY.contains(dummy.getType())) {
            // A horse's leap animation is its ANGRY one — the rear onto the hind legs.
            // startJumping is the charge-up for a RIDDEN horse and draws nothing on its own.
            // Gated on the horse family for the same reason the limb freeze is: a camel is an
            // AbstractHorseEntity and should not be told to rear.
            // Not while swimming: rising through water is not a leap, and rearing on the way up
            // made every swim look like a series of jumps.
            if (!owner.isOnGround() && owner.getVelocity().y > 0.0 && !owner.isTouchingWater()) {
                horse.setAngry(10);
            }
        }

        Integer until = holdUntil.get(dummy);
        if (until == null) return;
        boolean over = dummy.age > until;
        byte pose = holdWhat.getOrDefault(dummy, (byte) -1);

        if (pose == NetAnim.PUFFERFISH_PUFF
                && dummy instanceof net.minecraft.entity.passive.PufferfishEntity puffer) {
            // Swells through the half-puffed stage and settles back down the same way, since
            // that is how a real one does it — and its own tick would deflate it immediately,
            // so the state is re-asserted for the whole hold.
            int left = until - puffer.age;
            int state;
            if (over) state = net.minecraft.entity.passive.PufferfishEntity.NOT_PUFFED;
            else if (left > PUFF_TICKS - 3 || left < 3) {
                state = net.minecraft.entity.passive.PufferfishEntity.SEMI_PUFFED;
            } else {
                state = net.minecraft.entity.passive.PufferfishEntity.FULLY_PUFFED;
            }
            puffer.setPuffState(state);
        } else if (pose == NetAnim.PANDA_ROLL && dummy instanceof net.minecraft.entity.passive.PandaEntity roller) {
            // The somersault is NOT in the model at all — it is in the renderer's setupTransforms,
            // which spins the whole panda off a plain public int, `playingTicks`, one full turn
            // per seven of them. Every earlier attempt wrote the lying-on-back floats instead,
            // which are a different pose and never rotate anything.
            int elapsed = ROLL_HOLD_TICKS - (until - roller.age);
            roller.playingTicks = over ? 0 : Math.max(1, elapsed * ROLL_SPIN_RATE);
        } else if (pose == NetAnim.GHAST_CHARGE && dummy instanceof net.minecraft.entity.mob.GhastEntity ghast) {
            ghast.setShooting(!over);
        } else if (pose == NetAnim.FROG_TONGUE
                && dummy instanceof net.minecraft.entity.passive.FrogEntity frog) {
            if (over) {
                frog.clearFrogTarget();
                frog.usingTongueAnimationState.stop();
            }
        } else if (pose == NetAnim.POLAR_BEAR_SWIPE && dummy instanceof net.minecraft.entity.passive.PolarBearEntity bear) {
            bear.setWarning(!over);
        }

        if (over) {
            holdUntil.remove(dummy);
            holdWhat.remove(dummy);
            holdTotal.remove(dummy);
        }
    }

    /** A body whose tick threw once is never ticked again, rather than spamming every tick. */
    private static final Set<LivingEntity> broken = Collections.newSetFromMap(new WeakHashMap<>());

    /** The stand-in to draw for this player, or null if they are somehow bodiless. */
    public static LivingEntity dummyFor(UUID player) {
        Entry entry = BODIES.get(player);
        if (entry == null) return null;
        if (entry.dummy() != null) return entry.dummy();
        // The world was not ready when the packet landed; try again now.
        LivingEntity rebuilt = build(entry.body().type(), entry.body().data());
        if (rebuilt == null) return null;
        BODIES.put(player, new Entry(entry.body(), rebuilt));
        return rebuilt;
    }

    /**
     * Transient behaviour the mob happened to be mid-way through. The SERVER keeps all of it, so
     * the body you leave goes back exactly as you found it — but the stand-in should not be
     * frozen balled-up or asleep for as long as you wear it.
     */
    private static final List<String> TRANSIENT = List.of(
            "state", "Sitting", "Sleeping", "Crouching", "AngerTime", "AngryAt",
            // A roosting bat hangs upside down; an axolotl fresh from a bucket plays dead.
            "BatFlags", "FromBucket", "HuntingCooldown",
            // A shulker remembers which block face it was stuck to, and will try to get back.
            "AttachFace", "Peek", "APX", "APY", "APZ");

    private static LivingEntity build(Identifier type, NbtCompound data) {
        var world = MinecraftClient.getInstance().world;
        if (world == null) return null;
        NbtCompound clean = data == null ? null : data.copy();
        if (clean != null) for (String key : TRANSIENT) clean.remove(key);
        Entity entity = Snapshot.rebuild(clean, world);
        if (entity == null) {
            EntityType<?> t = Registries.ENTITY_TYPE.get(type);
            if (t == null) return null;
            entity = t.create(world, SpawnReason.MOB_SUMMONED);
        }
        if (!(entity instanceof LivingEntity living)) return null;
        standIns.add(living);
        return living;
    }

    /**
     * Whether this is one of our picture-of-a-player mobs rather than something really in the
     * world. Weak, so a body that goes away takes its entry with it.
     */
    private static final Set<LivingEntity> standIns =
            Collections.newSetFromMap(new WeakHashMap<>());

    public static boolean isStandIn(LivingEntity entity) {
        return standIns.contains(entity);
    }
}
