package com.studiobing.wishes;

import com.studiobing.wishes.body.client.Figure;
import net.minecraft.client.model.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The body shape, without a screen to draw it on. */
class FigureTest {
    @BeforeAll
    static void wake() {
        ExactTest.wakeTheGame();
    }

    private static Vector3f at(ModelPart.Vertex v) {
        return new Vector3f(v.x(), v.y(), v.z());
    }

    /** Every face looks outward, uses only its own part of the skin and turns the way the game expects. */
    @Test
    void isMadeRight() throws Exception {
        Object[][] all = {{"body", Figure.body(16, 16, 64, 0, true), 16, 16, 64}, {"jacket", Figure.body(16, 32, 64, 0.25F, true), 16, 32, 64}, {"plain", Figure.body(16, 16, 64, 0, false), 16, 16, 64}, {"armor", Figure.body(16, 16, 32, 1, true), 16, 16, 32}, {"plainarmor", Figure.body(16, 16, 32, 1, false), 16, 16, 32}, {"leggings", Figure.body(16, 16, 32, 0.5F, true), 16, 16, 32}, {"plainjacket", Figure.body(16, 32, 64, 0.25F, false), 16, 32, 64},
                {"rightarm", Figure.arm(40, 16, 4, 0, true), 40, 16, 64}, {"leftarm", Figure.arm(32, 48, 4, 0, false), 32, 48, 64}, {"rightsleeve", Figure.arm(40, 32, 4, 0.25F, true), 40, 32, 64}, {"leftsleeve", Figure.arm(48, 48, 4, 0.25F, false), 48, 48, 64}, {"slimarm", Figure.arm(40, 16, 3, 0, true), 40, 16, 64}};
        List<String> bad = new ArrayList<>();
        Path out = Path.of("figure.txt");
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out))) {
            for (Object[] a : all) {
                int u0 = (int) a[2], v0 = (int) a[3], tall = (int) a[4];
                for (ModelPart.Quad q : ((Figure.Shape) a[1]).faces) {
                    ModelPart.Vertex[] v = q.vertices();
                    Vector3f n = new Vector3f(q.direction());
                    // Two sides of the face, whichever pair doesn't come to a point.
                    Vector3f across = at(v[0]).sub(at(v[2])), other = at(v[1]).sub(at(v[3])), turn = across.cross(other);
                    if (turn.length() < 1e-4) bad.add(a[0] + " has a flat face");
                    if (turn.normalize().dot(n) < 0.3) bad.add(a[0] + " is inside out: " + turn + " but " + n);
                    if (Math.abs(n.length() - 1) > 1e-3) bad.add(a[0] + " light");
                    StringBuilder line = new StringBuilder(a[0].toString());
                    for (ModelPart.Vertex x : v) {
                        float u = x.u() * 64, t = x.v() * tall;
                        if (u < u0 - 1e-3 || u > u0 + 24 + 1e-3 || t < v0 - 1e-3 || t > v0 + 16 + 1e-3) bad.add(a[0] + " uses somebody else's pixels at " + u + ", " + t);
                        line.append(' ').append(x.x()).append(' ').append(x.y()).append(' ').append(x.z()).append(' ').append(u).append(' ').append(t);
                    }
                    w.println(line + " " + n.x + " " + n.y + " " + n.z);
                }
            }
        }
        System.out.println("@@ FIGURE: " + Files.readAllLines(out).size() + " faces, " + bad.size() + " wrong");
        bad.stream().limit(20).forEach(b -> System.out.println("@@ X " + b));
        assertEquals(List.of(), bad);
    }

    /** Armor goes over the shape everywhere, by at least what the outer skin layer needs. */
    @Test
    void armorFits() {
        for (boolean chest : new boolean[]{true, false}) {
            List<ModelPart.Quad> skin = Figure.body(16, 32, 64, 0.25F, chest).faces, armor = Figure.body(16, 16, 32, 1, chest).faces;
            assertEquals(skin.size(), armor.size());
            for (int i = 0; i < skin.size(); i++) for (int k = 0; k < 4; k++) {
                Vector3f in = at(skin.get(i).vertices()[k]), over = at(armor.get(i).vertices()[k]);
                float inner = Math.max(Math.abs(in.x), Math.abs(in.z)), outer = Math.max(Math.abs(over.x), Math.abs(over.z));
                assertTrue(outer - inner > 0.5F, "armor is too tight at " + in);
            }
        }
    }

    /** Only somebody who asked for it themselves gets the whole shape. */
    @Test
    void askedForItThemselves() {
        WishState state = new WishState();
        String me = UUID.randomUUID().toString(), friend = UUID.randomUUID().toString();
        state.wishes.add(new WishState.Past(1, "OddSense_", "I wish I was a woman", "", "new_look", false));
        assertTrue(Look.isOwn(state, new Rule(1, "always", me, "look", "woman", "", 1), me, "OddSense_"));
        // Wished on somebody, wished on everybody, and what a wish cost.
        assertFalse(Look.isOwn(state, new Rule(1, "always", friend, "look", "woman", "", 1), friend, "t_0xin"));
        assertFalse(Look.isOwn(state, new Rule(1, "always", "all", "look", "woman", "", 1), me, "OddSense_"));
        assertFalse(Look.isOwn(state, new Rule(1 | Rules.PRICE, "always", me, "look", "woman", "", 1), me, "OddSense_"));
        assertFalse(Look.isOwn(state, new Rule(1 | Rules.PRICE, "always", "not:" + me, "look", "woman", "", 1), friend, "t_0xin"));

        // And never a girl or somebody tiny.
        assertTrue(Look.isGrown("woman", 1));
        assertTrue(Look.isGrown("woman", 4));
        assertFalse(Look.isGrown("girl", 1));
        assertFalse(Look.isGrown("woman", 0.6F));

        // Taking it back: the wish goes if it was only about them, and stays for whoever else it was about.
        Rule mine = new Rule(1, "always", me, "look", "woman", "", 1), price = new Rule(1 | Rules.PRICE, "always", "not:" + me, "look", "woman", "", 1), theirs = new Rule(2, "always", "all", "look", "woman", "", 1), chicken = new Rule(3, "always", me, "disguise", "chicken", "", 1);
        List<Rule> all = List.of(mine, price, theirs, chicken);
        assertTrue(Look.isOnlyFor(all, List.of(mine, chicken), java.util.Set.of(me)));
        assertFalse(Look.isOnlyFor(all, List.of(price), java.util.Set.of(friend)));
        assertFalse(Look.isOnlyFor(all, List.of(mine, theirs), java.util.Set.of(me)));
    }
}
