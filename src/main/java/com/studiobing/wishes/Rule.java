package com.studiobing.wishes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.UUID;

/**
 * One lasting change the mod made: when something happens, do this to these players. Grants and twists are both made
 * of these, so a wish can be saved with the world, listed and undone without any code of its own.
 *
 * @param wish   which wish made it, so undoing that wish finds all of its rules
 * @param target a player's id, "not:" and an id for everyone else, or "all"
 */
public record Rule(int wish, String when, String target, String act, String thing, String into, double amount) {
    public static final Codec<Rule> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("wish").forGetter(Rule::wish),
            Codec.STRING.fieldOf("when").forGetter(Rule::when),
            Codec.STRING.fieldOf("target").forGetter(Rule::target),
            Codec.STRING.fieldOf("act").forGetter(Rule::act),
            Codec.STRING.optionalFieldOf("thing", "").forGetter(Rule::thing),
            Codec.STRING.optionalFieldOf("into", "").forGetter(Rule::into),
            Codec.DOUBLE.optionalFieldOf("amount", 1.0).forGetter(Rule::amount)
    ).apply(i, Rule::new));

    public boolean hits(UUID player) {
        if (target.equals("all")) return true;
        String id = player.toString();
        return target.startsWith("not:") ? !target.endsWith(id) : target.equals(id);
    }

    /** Reads "when who act thing>into xamount"; {@code target} is who that word stands for in this wish. */
    public static Rule parse(int wish, String text, java.util.function.UnaryOperator<String> target) {
        String[] w = text.trim().split("\\s+");
        String thing = "", into = "";
        double amount = 1;
        for (int i = 3; i < w.length; i++) {
            if (w[i].matches("x-?[0-9.]+")) {
                amount = Double.parseDouble(w[i].substring(1));
            } else {
                int cut = w[i].indexOf('>');
                thing = cut < 0 ? w[i] : w[i].substring(0, cut);
                into = cut < 0 ? "" : w[i].substring(cut + 1);
            }
        }
        return new Rule(wish, w[0], target.apply(w[1]), w[2], thing, into, amount);
    }

    public Rule withTarget(String newTarget) {
        return new Rule(wish, when, newTarget, act, thing, into, amount);
    }
}
