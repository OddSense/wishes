package com.studiobing.wishes.body.client;

import com.studiobing.wishes.Wishes;
import com.studiobing.wishes.body.mixin.ModelPartAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import org.joml.Vector3fc;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Your first-person hand is whatever this body has instead of a hand. The limb is found by
 * NAME on the mob's own model, walking down the usual candidates — an arm, then a front leg,
 * then a wing, then anything else that sticks out. A tadpole has none of those, so nothing is
 * drawn, which is the honest answer rather than a fallback stump.
 *
 * Everything is measured against the player's OWN arm rather than against a hard-coded size,
 * so the sizing is correct whatever units the model happens to be in.
 */
public final class Limb {
    private Limb() {}

    private static final List<String> RIGHT = List.of(
            "right_arm", "right_front_leg", "right_wing", "right_leg", "right_hind_leg",
            "right_middle_front_leg", "right_middle_hind_leg", "right_flipper", "right_fin",
            "right_hand", "right_claw", "right_ear", "arm", "tentacle0", "tentacle");
    private static final List<String> LEFT = List.of(
            "left_arm", "left_front_leg", "left_wing", "left_leg", "left_hind_leg",
            "left_middle_front_leg", "left_middle_hind_leg", "left_flipper", "left_fin",
            "left_hand", "left_claw", "left_ear", "arm", "tentacle0", "tentacle");

    /** One line per body, so a body that draws nothing says WHY rather than failing quietly. */
    private static final Set<String> reported = new HashSet<>();

    /**
     * @return true if this body handled the hand — including deciding it has no hand at all.
     *         False means "draw the ordinary player arm", used when not wearing anything and
     *         when something is wrong enough that a Steve arm beats an empty screen.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean render(MatrixStack matrices, OrderedRenderCommandQueue queue,
                                 int light, Arm arm) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return false;
        LivingEntity dummy = ClientBodies.dummyFor(client.player.getUuid());
        if (dummy == null) return false;

        String name = dummy.getType().toString();
        EntityRenderer<?, ?> renderer = client.getEntityRenderDispatcher().getRenderer(dummy);
        if (!(renderer instanceof LivingEntityRenderer<?, ?, ?>)) {
            report(name, "renderer is not a LivingEntityRenderer");
            return false;
        }

        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        EntityRenderState state =
                client.getEntityRenderDispatcher().getAndUpdateRenderState(dummy, tickDelta);
        if (!(state instanceof LivingEntityRenderState livingState)) {
            report(name, "render state is not a LivingEntityRenderState");
            return false;
        }

        Identifier texture = ((LivingEntityRenderer) renderer).getTexture(livingState);
        if (texture == null) {
            report(name, "no texture");
            return false;
        }

        ModelPart root = ((LivingEntityRenderer) renderer).getModel().getRootPart();
        ModelPart part = find(root, arm == Arm.RIGHT ? RIGHT : LEFT);
        if (part == null) {
            report(name, "model has no limb part - drawing no hand");
            return true;
        }

        part.resetTransform();
        part.visible = true;
        part.hidden = false;

        // The player's own arm is the yardstick: same measurement, so the units cancel out.
        float[] limb = span(part);
        float[] reference = playerArm(client);
        float scale = 1.0f;
        if (reference != null && longest(reference) > 0 && longest(limb) > longest(reference)) {
            scale = longest(reference) / longest(limb);
        }

        matrices.push();
        if (reference != null) {
            // Land the limb where the player's arm sat, instead of at the mob's shoulder.
            matrices.translate(reference[0] - limb[0] * scale,
                    reference[1] - limb[1] * scale,
                    reference[2] - limb[2] * scale);
        }
        matrices.scale(scale, scale, scale);
        queue.submitModelPart(part, matrices, RenderLayers.entityTranslucent(texture),
                light, OverlayTexture.DEFAULT_UV, null);
        matrices.pop();
        report(name, "drawing limb, scale " + scale);
        return true;
    }

    /** The yardstick, measured once. */
    private static float[] reference;

    /**
     * The player's arm is measured in its DEFAULT pose and then kept.
     *
     * Measuring it live took it in whatever pose the last world render left it — and that pose
     * moves with the camera, because the arm swings with body yaw. The yardstick was therefore
     * changing every frame, and the limb scaled against it grew and shrank as you looked around.
     * A model's resting arm is a constant, so it is only ever measured once.
     */
    private static float[] playerArm(MinecraftClient client) {
        if (reference != null) return reference;
        var renderer = client.getEntityRenderDispatcher().getPlayerRenderer(client.player);
        ModelPart arm = search(renderer.getModel().getRootPart(), "right_arm");
        if (arm == null) return null;

        ModelTransform pose = arm.getTransform();
        arm.resetTransform();
        reference = span(arm);
        arm.setTransform(pose);
        return reference;
    }

    private static void report(String body, String what) {
        if (reported.add(body + "|" + what)) {
            Wishes.LOG.info("first-person hand for {}: {}", body, what);
        }
    }

    /** Depth-first by name, because models nest parts under root/body before reaching a limb. */
    private static ModelPart find(ModelPart root, List<String> names) {
        for (String name : names) {
            ModelPart hit = search(root, name);
            if (hit != null) return hit;
        }
        return null;
    }

    private static ModelPart search(ModelPart part, String name) {
        Map<String, ModelPart> children = ((ModelPartAccessor) (Object) part).wishbody$children();
        ModelPart direct = children.get(name);
        if (direct != null) return direct;
        for (ModelPart child : children.values()) {
            ModelPart hit = search(child, name);
            if (hit != null) return hit;
        }
        return null;
    }

    private static float longest(float[] box) {
        return Math.max(box[3], Math.max(box[4], box[5]));
    }

    /** {centreX, centreY, centreZ, sizeX, sizeY, sizeZ} of the part, in whatever units it uses. */
    private static float[] span(ModelPart part) {
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE,
                -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        part.collectVertices(new MatrixStack(), (Vector3fc v) -> {
            box[0] = Math.min(box[0], v.x());
            box[1] = Math.min(box[1], v.y());
            box[2] = Math.min(box[2], v.z());
            box[3] = Math.max(box[3], v.x());
            box[4] = Math.max(box[4], v.y());
            box[5] = Math.max(box[5], v.z());
        });
        if (box[0] > box[3]) return new float[]{0, 0, 0, 0, 0, 0};
        return new float[]{
                (box[0] + box[3]) / 2f, (box[1] + box[4]) / 2f, (box[2] + box[5]) / 2f,
                box[3] - box[0], box[4] - box[1], box[5] - box[2]};
    }
}
