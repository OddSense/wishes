package com.studiobing.wishes.body.client;

import com.studiobing.wishes.Look;
import com.studiobing.wishes.body.mixin.ModelPartAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.EquipmentModelData;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.TreeSet;

/**
 * The female body shape: an hourglass, slim arms and one flat piece across the chest. It's the ordinary player model
 * with a few of its boxes swapped for tapered ones that show the same part of the skin, so every pose, item and lost
 * limb keeps working. One size, and it doesn't move by itself.
 *
 * All numbers are skin pixels the way models count them: down from the shoulders, and the front is negative.
 */
public final class Figure {
    public static final RenderStateDataKey<String> LOOK = RenderStateDataKey.create(() -> "wishes look");

    /** How far down, how wide and how deep, from the shoulders to the hips. */
    private static final float[][] BODY = {{0, 7.4F, 3.9F}, {3.5F, 7.2F, 3.9F}, {7.2F, 5.7F, 3.4F}, {10.6F, 7.7F, 4}, {12, 8, 4}};
    /** How far down and how far out. */
    private static final float[][] CHEST = {{1.6F, 0}, {5.1F, 1.9F}, {6.7F, 0.05F}};
    private static final float CHEST_WIDTH = 6.6F;
    /** The shoulders are narrower, so the arms move in. */
    private static final float ARMS_IN = 0.3F;

    /** Everything one kind of player renderer needs. */
    public record Models(PlayerEntityModel full, PlayerEntityModel figure) {
        public PlayerEntityModel of(String look) {
            return look.equals(Look.FULL) ? full : figure;
        }
    }

    private static EquipmentModelData<BipedEntityModel<PlayerEntityRenderState>> fullArmor, figureArmor;

    private Figure() {}

    /** Models are made again whenever resource packs change, so this happens along with the ordinary ones. */
    public static Models make(EntityRendererFactory.Context context, boolean slim) {
        fullArmor = armor(context, true);
        figureArmor = armor(context, false);
        return new Models(player(context, slim, true), player(context, slim, false));
    }

    public static BipedEntityModel<PlayerEntityRenderState> armor(String look, net.minecraft.entity.EquipmentSlot slot) {
        EquipmentModelData<BipedEntityModel<PlayerEntityRenderState>> all = look.equals(Look.FULL) ? fullArmor : figureArmor;
        return all == null ? null : all.getModelData(slot);
    }

    private static PlayerEntityModel player(EntityRendererFactory.Context context, boolean slim, boolean chest) {
        PlayerEntityModel m = new PlayerEntityModel(context.getPart(slim ? slim("main") : EntityModelLayers.PLAYER), true);
        int arm = slim ? 3 : 4;
        swap(m.body, body(16, 16, 64, 0, chest));
        swap(m.jacket, body(16, 32, 64, 0.25F, chest));
        swap(m.rightArm, arm(40, 16, arm, 0, true));
        swap(m.rightSleeve, arm(40, 32, arm, 0.25F, true));
        swap(m.leftArm, arm(32, 48, arm, 0, false));
        swap(m.leftSleeve, arm(48, 48, arm, 0.25F, false));
        return m;
    }

    private static EquipmentModelData<BipedEntityModel<PlayerEntityRenderState>> armor(EntityRendererFactory.Context context, boolean chest) {
        EquipmentModelData<BipedEntityModel<PlayerEntityRenderState>> all = EquipmentModelData.mapToEntityModel(new EquipmentModelData<>(slim("helmet"), slim("chestplate"), slim("leggings"), slim("boots")), context.getEntityModels(), part -> new BipedEntityModel<>(part));
        // A chestplate is one pixel bigger all around, leggings half of that. What's over the chest keeps its distance too.
        swap(all.chest().body, body(16, 16, 32, 1, chest));
        swap(all.legs().body, body(16, 16, 32, 0.5F, chest));
        return all;
    }

    /** Two fields share the name PLAYER_SLIM in these mappings, and code can't tell them apart. */
    private static EntityModelLayer slim(String part) {
        return new EntityModelLayer(Identifier.ofVanilla("player_slim"), part);
    }

    private static void swap(ModelPart part, Shape shape) {
        ((ModelPartAccessor) (Object) part).wishbody$setCuboids(List.of(shape));
    }

    // --- The shapes ---

    /** A box in name only: what it draws are its own faces. */
    public static final class Shape extends ModelPart.Cuboid {
        public final List<ModelPart.Quad> faces;

        private Shape(List<ModelPart.Quad> faces, float x, float y, float z, float w, float h, float d) {
            super(0, 0, x, y, z, w, h, d, 0, 0, 0, false, 64, 64, EnumSet.noneOf(net.minecraft.util.math.Direction.class));
            this.faces = List.copyOf(faces);
        }

        @Override
        public void renderCuboid(MatrixStack.Entry entry, VertexConsumer vertices, int light, int overlay, int color) {
            Vector3f to = new Vector3f();
            for (ModelPart.Quad face : faces) {
                entry.transformNormal(face.direction(), to);
                float nx = to.x, ny = to.y, nz = to.z;
                for (ModelPart.Vertex v : face.vertices()) {
                    entry.getPositionMatrix().transformPosition(v.worldX(), v.worldY(), v.worldZ(), to);
                    vertices.vertex(to.x, to.y, to.z, color, v.u(), v.v(), overlay, light, nx, ny, nz);
                }
            }
        }
    }

    private record Point(float x, float y, float z) {}

    private static final class Faces {
        final List<ModelPart.Quad> all = new ArrayList<>();
        final float tall;

        Faces(float tall) {
            this.tall = tall;
        }

        /** Corners as seen from outside, and the piece of the skin that goes there. */
        void add(Point topLeft, Point topRight, Point bottomRight, Point bottomLeft, float u1, float v1, float u2, float v2, Vector3f facing) {
            all.add(new ModelPart.Quad(new ModelPart.Vertex[]{corner(topRight, u2, v1), corner(topLeft, u1, v1), corner(bottomLeft, u1, v2), corner(bottomRight, u2, v2)}, facing.normalize()));
        }

        private ModelPart.Vertex corner(Point p, float u, float v) {
            return new ModelPart.Vertex(p.x, p.y, p.z, u / 64, v / tall);
        }
    }

    /** Half the width and half the depth of the body this far down. */
    private static float[] at(float down) {
        for (int i = 1; i < BODY.length; i++) {
            float[] a = BODY[i - 1], b = BODY[i];
            if (down > b[0] && i < BODY.length - 1) continue;
            float t = Math.clamp((down - a[0]) / (b[0] - a[0]), 0, 1);
            return new float[]{(a[1] + (b[1] - a[1]) * t) / 2, (a[2] + (b[2] - a[2]) * t) / 2};
        }
        throw new IllegalStateException();
    }

    public static Shape body(int u, int v, float tall, float more, boolean chest) {
        Faces f = new Faces(tall);
        int side = v + 4;
        // One row of pixels at a time: a skin stretched over a whole slanted side would bend.
        TreeSet<Float> rows = new TreeSet<>();
        for (int i = 0; i <= 12; i++) rows.add((float) i);
        for (float[] b : BODY) rows.add(b[0]);
        float under = CHEST[CHEST.length - 1][0];
        if (chest) {
            rows.add(under);
            rows.add(under + 1);
        }
        Float last = null;
        for (float down : rows) {
            if (last != null) {
                float[] a = at(last), b = at(down);
                // Bigger layers reach past both ends, like the game's own.
                float y1 = last == 0 ? -more : last, y2 = down == 12 ? 12 + more : down, xa = a[0] + more, xb = b[0] + more, za = a[1] + more, zb = b[1] + more, high = y2 - y1;
                float v1 = side + last, v2 = side + down;
                // Right under the chest it's a little darker, as if it's in the shade.
                boolean shade = chest && last >= under && down <= under + 1;
                Vector3f front = shade ? new Vector3f(0, 1, -0.75F) : new Vector3f(0, zb - za, -high);
                f.add(new Point(-xa, y1, -za), new Point(xa, y1, -za), new Point(xb, y2, -zb), new Point(-xb, y2, -zb), u + 4, v1, u + 12, v2, front);
                f.add(new Point(xa, y1, za), new Point(-xa, y1, za), new Point(-xb, y2, zb), new Point(xb, y2, zb), u + 16, v1, u + 24, v2, new Vector3f(0, za - zb, high));
                f.add(new Point(-xa, y1, za), new Point(-xa, y1, -za), new Point(-xb, y2, -zb), new Point(-xb, y2, zb), u, v1, u + 4, v2, new Vector3f(-high, xa - xb, 0));
                f.add(new Point(xa, y1, -za), new Point(xa, y1, za), new Point(xb, y2, zb), new Point(xb, y2, -zb), u + 12, v1, u + 16, v2, new Vector3f(high, xa - xb, 0));
            }
            last = down;
        }
        float[] a = at(0), b = at(12);
        float x = a[0] + more, z = a[1] + more;
        f.add(new Point(-x, -more, z), new Point(x, -more, z), new Point(x, -more, -z), new Point(-x, -more, -z), u + 4, v, u + 12, v + 4, new Vector3f(0, -1, 0));
        x = b[0] + more;
        z = b[1] + more;
        f.add(new Point(-x, 12 + more, -z), new Point(x, 12 + more, -z), new Point(x, 12 + more, z), new Point(-x, 12 + more, z), u + 12, v + 4, u + 20, v, new Vector3f(0, 1, 0));
        if (chest) chest(f, u, side, more);
        return new Shape(f.all, -4 - more, -more, -4 - more, 8 + 2 * more, 12 + 2 * more, 6 + 2 * more);
    }

    /** One piece from side to side, showing the part of the skin it's in front of. */
    private static void chest(Faces f, int u, int side, float more) {
        for (int i = 1; i < CHEST.length; i++) {
            float y1 = CHEST[i - 1][0], y2 = CHEST[i][0], back1 = -at(y1)[1] - more, back2 = -at(y2)[1] - more, z1 = back1 - CHEST[i - 1][1], z2 = back2 - CHEST[i][1];
            float x1 = CHEST_WIDTH / 2 + more, x2 = i == CHEST.length - 1 ? Math.min(x1, at(y2)[0] + more) : x1;
            f.add(new Point(-x1, y1, z1), new Point(x1, y1, z1), new Point(x2, y2, z2), new Point(-x2, y2, z2), u + 4, side + y1, u + 12, side + y2, new Vector3f(0, z2 - z1, y1 - y2));
            f.add(new Point(-x1, y1, back1 + 0.2F), new Point(-x1, y1, z1), new Point(-x2, y2, z2), new Point(-x2, y2, back2 + 0.2F), u + 3, side + y1, u + 4, side + y2, new Vector3f(-1, 0, 0));
            f.add(new Point(x1, y1, z1), new Point(x1, y1, back1 + 0.2F), new Point(x2, y2, back2 + 0.2F), new Point(x2, y2, z2), u + 12, side + y1, u + 13, side + y2, new Vector3f(1, 0, 0));
        }
    }

    /** Three pixels wide, whatever the skin was made for. */
    public static Shape arm(int u, int v, int wide, float more, boolean right) {
        Faces f = new Faces(64);
        float x1 = (right ? -2 + ARMS_IN : -1 - ARMS_IN) - more, x2 = x1 + 3 + 2 * more, y1 = -2 - more, y2 = 10 + more, z = 2 + more;
        int side = v + 4;
        f.add(new Point(x1, y1, -z), new Point(x2, y1, -z), new Point(x2, y2, -z), new Point(x1, y2, -z), u + 4, side, u + 4 + wide, side + 12, new Vector3f(0, 0, -1));
        f.add(new Point(x2, y1, z), new Point(x1, y1, z), new Point(x1, y2, z), new Point(x2, y2, z), u + 8 + wide, side, u + 8 + 2 * wide, side + 12, new Vector3f(0, 0, 1));
        f.add(new Point(x1, y1, z), new Point(x1, y1, -z), new Point(x1, y2, -z), new Point(x1, y2, z), u, side, u + 4, side + 12, new Vector3f(-1, 0, 0));
        f.add(new Point(x2, y1, -z), new Point(x2, y1, z), new Point(x2, y2, z), new Point(x2, y2, -z), u + 4 + wide, side, u + 8 + wide, side + 12, new Vector3f(1, 0, 0));
        f.add(new Point(x1, y1, z), new Point(x2, y1, z), new Point(x2, y1, -z), new Point(x1, y1, -z), u + 4, v, u + 4 + wide, v + 4, new Vector3f(0, -1, 0));
        f.add(new Point(x1, y2, -z), new Point(x2, y2, -z), new Point(x2, y2, z), new Point(x1, y2, z), u + 4 + wide, v + 4, u + 4 + 2 * wide, v, new Vector3f(0, 1, 0));
        return new Shape(f.all, x1, y1, -z, x2 - x1, y2 - y1, 2 * z);
    }
}
