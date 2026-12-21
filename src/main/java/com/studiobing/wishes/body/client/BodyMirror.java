package com.studiobing.wishes.body.client;

import com.studiobing.wishes.body.mixin.LimbAnimatorAccessor;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import com.studiobing.wishes.body.mixin.SnifferInvoker;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.ArmadilloEntity;
import net.minecraft.entity.passive.CamelEntity;
import net.minecraft.entity.passive.PandaEntity;
import net.minecraft.entity.passive.SnifferEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Pours the player's pose into the stand-in mob just before it is drawn. The stand-in never
 * ticks, so everything the renderer reads — position, the two yaws, limb swing, hurt flash —
 * has to be copied across by hand, previous-tick values included or it renders as a slideshow.
 */
public final class BodyMirror {
    private BodyMirror() {}

    public static void mirror(PlayerEntity player, LivingEntity dummy) {
        dummy.setPosition(player.getX(), player.getY(), player.getZ());
        dummy.lastX = player.lastX;
        dummy.lastY = player.lastY;
        dummy.lastZ = player.lastZ;
        dummy.lastRenderX = player.lastRenderX;
        dummy.lastRenderY = player.lastRenderY;
        dummy.lastRenderZ = player.lastRenderZ;
        dummy.setVelocity(player.getVelocity());

        // The ender dragon is HALF A TURN out, not mirrored.
        //
        // Its renderer reads no yaw at all: EnderDragonEntityRenderState has no yaw field, and
        // the body is drawn from an EnderDragonFrameTracker — a rolling history of (y, yRot) its
        // own tick feeds from getY() and getYaw() — through rotationDegrees(-frame.yRot()).
        //
        // Two wrong answers came before this one. NEGATING the yaw (the original) mirrors it, so
        // turning left swung it right and the neck and tail history came out inside out: weird
        // rather than merely wrong. Passing it straight through left it facing exactly backwards.
        // Backwards is a 180, and a 180 is what fixes it — the model simply faces the other way
        // down its own axis.
        float turn = dummy.getType() == net.minecraft.entity.EntityType.ENDER_DRAGON ? 180.0f : 0.0f;
        dummy.setYaw(player.getYaw() + turn);
        // A phantom's model is built nose-down, so its pitch reads backwards against a player's.
        boolean invertedPitch = dummy.getType() == net.minecraft.entity.EntityType.PHANTOM;
        dummy.setPitch(invertedPitch ? -player.getPitch() : player.getPitch());
        dummy.lastYaw = player.lastYaw + turn;
        dummy.lastPitch = invertedPitch ? -player.lastPitch : player.lastPitch;
        dummy.bodyYaw = player.bodyYaw + turn;
        dummy.lastBodyYaw = player.lastBodyYaw + turn;
        dummy.headYaw = player.headYaw + turn;
        dummy.lastHeadYaw = player.lastHeadYaw + turn;

        // A shulker's shell does not turn. The camera still does — that is the player's own
        // yaw and pitch and is untouched here — but the BODY is a box bolted to a surface, and
        // spinning it with the view was the tell that it was a person in there.
        if (dummy instanceof net.minecraft.entity.mob.ShulkerEntity) {
            dummy.setYaw(0.0f);
            dummy.lastYaw = 0.0f;
            dummy.bodyYaw = 0.0f;
            dummy.lastBodyYaw = 0.0f;
            dummy.headYaw = 0.0f;
            dummy.lastHeadYaw = 0.0f;
            dummy.setPitch(0.0f);
            dummy.lastPitch = 0.0f;
        }

        // Inside the shell there is no head to point anywhere. Left pointing, it pokes out.
        if (dummy instanceof ArmadilloEntity && player.isSneaking()) {
            dummy.headYaw = dummy.bodyYaw;
            dummy.lastHeadYaw = dummy.lastBodyYaw;
            dummy.setPitch(0.0f);
            dummy.lastPitch = 0.0f;
        }

        // Copied wholesale so the walk cycle matches the player's, rather than drifting.
        LimbAnimatorAccessor from = (LimbAnimatorAccessor) player.limbAnimator;
        LimbAnimatorAccessor to = (LimbAnimatorAccessor) dummy.limbAnimator;
        // Some bodies move their limbs far slower than a person does. Handing a turtle the
        // player's limb speed unchanged is what made its legs flail.
        float limbScale = LIMB_SCALE.getOrDefault(dummy.getType(), 1.0f);
        // Nothing freezes its legs in mid-air any more. Holding a horse's limbs still through a
        // jump was meant to stop them scissoring under the rear, but stopping dead and starting
        // again on landing read as a jitter — worse than the scissoring it was avoiding.
        to.wishbody$setSpeed(from.wishbody$getSpeed() * limbScale);
        to.wishbody$setLastSpeed(from.wishbody$getLastSpeed() * limbScale);
        to.wishbody$setAnimationProgress(from.wishbody$getAnimationProgress() * limbScale);
        to.wishbody$setTimeScale(from.wishbody$getTimeScale());

        dummy.handSwinging = player.handSwinging;
        dummy.handSwingTicks = player.handSwingTicks;
        dummy.handSwingProgress = player.handSwingProgress;
        dummy.lastHandSwingProgress = player.lastHandSwingProgress;
        dummy.hurtTime = player.hurtTime;

        dummy.setOnGround(player.isOnGround());
        dummy.setSneaking(player.isSneaking());
        dummy.setSprinting(player.isSprinting());
        dummy.setSwimming(player.isSwimming());
        dummy.setPose(player.getPose());
        // You never see your own invisibility, so hiding has to blank the STAND-IN directly
        // rather than relying on the player's invisible flag carrying across.
        dummy.setInvisible(player.isInvisible());
        // "I wish I was a giant cow": the wish that grew the player grows the cow.
        var scale = dummy.getAttributeInstance(EntityAttributes.SCALE);
        if (scale != null && scale.getBaseValue() != player.getScale()) scale.setBaseValue(player.getScale());
        dummy.setFireTicks(player.getFireTicks());
        // Health is mirrored as a FRACTION, never as a number. Several models read health
        // against their OWN max: a wither raises its shield at half (WitherEntity.isArmored is
        // health <= maxHealth / 2), an iron golem cracks, a wolf's tail drops. The stand-in is
        // built fresh, so its max is the mob's full one -- 300 on a wither -- while the player's
        // max shrinks as the body decays. Copying the number across put the two on different
        // scales: at 120 health the player was above half by the mod's own rule (Traits reads
        // half of the PLAYER's max) while the stand-in read 120 out of 300 and switched the
        // forcefield on. A real wither at that health has no shield, which is exactly what
        // Oliver saw. Same fraction, same reading, on every body that draws itself from health.
        float ownMax = player.getMaxHealth();
        float fraction = ownMax > 0.0f
                ? Math.clamp(player.getHealth() / ownMax, 0.0f, 1.0f)
                : 1.0f;
        dummy.setHealth(fraction * dummy.getMaxHealth());

        wearYourGear(player, dummy);
        carryYourBlock(player, dummy);
        crouchPose(player, dummy);
    }


    /**
     * Crouching means something different in every body. A wolf sits, a panda sits, an armadillo
     * balls up, a camel folds its legs, a sniffer splays out low to the ground. The pose is a
     * property of the stand-in, so it is set here rather than sent.
     */
    private static void crouchPose(PlayerEntity player, LivingEntity dummy) {
        boolean crouching = player.isSneaking();

        if (dummy instanceof WolfEntity wolf) {
            wolf.setInSittingPose(crouching);
        } else if (dummy instanceof PandaEntity panda) {
            panda.setSitting(crouching);
        } else if (dummy instanceof ArmadilloEntity armadillo) {
            armadilloBall(armadillo, crouching);
        } else if (dummy instanceof CamelEntity camel) {
            if (crouching) camel.sittingAnimationState.startIfNotRunning(camel.age);
            else camel.sittingAnimationState.stop();
        } else if (dummy instanceof SnifferEntity sniffer) {
            ((SnifferInvoker) sniffer).wishbody$setState(
                    crouching ? SnifferEntity.State.DIGGING : SnifferEntity.State.IDLING);
        }
    }

    /**
     * An enderman holds a block in front of itself rather than in a hand, so an ordinary held
     * item would not show at all. Whatever block you are holding becomes the block it carries.
     */
    /** How long the roll-up and unroll transitions run before settling. */
    private static final int SHELL_TRANSITION = 11;
    private static final java.util.Map<ArmadilloEntity, Integer> shellSince = new java.util.WeakHashMap<>();
    private static final java.util.Map<ArmadilloEntity, Boolean> shellWas = new java.util.WeakHashMap<>();

    /**
     * An armadillo does not snap into a ball, it rolls into one and unrolls out again — so the
     * transition states have to be held for their length before settling on the resting one.
     */
    private static void armadilloBall(ArmadilloEntity armadillo, boolean crouching) {
        boolean was = shellWas.getOrDefault(armadillo, false);
        if (was != crouching) {
            shellWas.put(armadillo, crouching);
            shellSince.put(armadillo, armadillo.age);
        }
        int since = armadillo.age - shellSince.getOrDefault(armadillo, armadillo.age - SHELL_TRANSITION);
        boolean settling = since < SHELL_TRANSITION;

        if (crouching) {
            armadillo.setState(settling ? ArmadilloEntity.State.ROLLING : ArmadilloEntity.State.SCARED);
        } else {
            armadillo.setState(settling ? ArmadilloEntity.State.UNROLLING : ArmadilloEntity.State.IDLE);
        }
    }

    private static void carryYourBlock(PlayerEntity player, LivingEntity dummy) {
        if (!(dummy instanceof EndermanEntity enderman)) return;
        ItemStack held = player.getMainHandStack();
        BlockState carried = held.getItem() instanceof BlockItem block
                ? block.getBlock().getDefaultState()
                : null;
        if (enderman.getCarriedBlock() != carried) enderman.setCarriedBlock(carried);
    }

    /**
     * Your armour, held item and offhand show on the body. Mobs whose renderers have no armour
     * or held-item layer — a cow, a squid — simply draw nothing extra, so this needs no list of
     * which mobs can wear what; vanilla's own feature renderers decide.
     *
     * BODY and SADDLE are deliberately left alone: those are the mob's own (a horse's armour, a
     * pig's saddle), the player has nothing to put in them, and copying would strip them.
     *
     * Nothing here touches the server's snapshot, so the body still gets its ORIGINAL gear back
     * when you leave it — a skeleton you borrowed hands its bow back and takes your helmet off.
     */
    private static void wearYourGear(PlayerEntity player, LivingEntity dummy) {
        for (EquipmentSlot slot : WORN) {
            ItemStack yours = player.getEquippedStack(slot);
            // Only on change: equipping every frame churns and can retrigger equip behaviour.
            if (!ItemStack.areEqual(dummy.getEquippedStack(slot), yours)) {
                dummy.equipStack(slot, yours.copy());
            }
        }
    }

    /** How fast a body swings its limbs against a walking player's. */
    private static final java.util.Map<net.minecraft.entity.EntityType<?>, Float> LIMB_SCALE =
            java.util.Map.of(
                    net.minecraft.entity.EntityType.TURTLE, 0.3f,
                    net.minecraft.entity.EntityType.SNIFFER, 0.5f,
                    net.minecraft.entity.EntityType.RAVAGER, 0.6f,
                    net.minecraft.entity.EntityType.IRON_GOLEM, 0.6f);

    private static final List<EquipmentSlot> WORN = List.of(
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
}
