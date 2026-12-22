package com.studiobing.wishes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

/**
 * Being a woman: a body shape around everyone's own skin. Asking to be a man is asking for the ordinary body back.
 * The rules decide every tick, so undoing the wish undoes the shape.
 */
public final class Look {
    /** The whole shape, for whoever wished it for themselves. */
    public static final String FULL = "full";
    /** Only the figure and the arms, for whoever somebody else wished it on. They never asked, and they could be a kid. */
    public static final String FIGURE = "figure";
    public static final AttachmentType<String> LOOK = AttachmentRegistry.create(Wishes.id("look"), b -> b.syncWith(PacketCodecs.STRING, AttachmentSyncPredicate.all()));

    private Look() {}

    /** Attachments have to exist before anybody joins. */
    static void register() {}

    static void tick(MinecraftServer server) {
        WishState state = WishState.of(server);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            String wanted = shape(state, p), is = p.getAttached(LOOK);
            if (wanted == null && is != null) p.removeAttached(LOOK);
            else if (wanted != null && !wanted.equals(is)) p.setAttached(LOOK, wanted);
        }
    }

    /** The newest wish about it wins. */
    static Rule rule(ServerPlayerEntity p) {
        List<Rule> all = Rules.rules("look").stream().filter(r -> r.hits(p.getUuid())).toList();
        return all.isEmpty() || all.getLast().thing().equals("man") ? null : all.getLast();
    }

    /** Everything that makes them something other than themselves: a body shape, or a mob they wished to be. */
    static List<Rule> changes(ServerPlayerEntity p) {
        List<Rule> all = new java.util.ArrayList<>(rule(p) == null ? List.of() : Rules.rules("look").stream().filter(r -> r.hits(p.getUuid()) && !r.thing().equals("man")).toList());
        // Being a mob as the price of some other wish isn't taken back this easily.
        Rules.rules("disguise").stream().filter(r -> r.hits(p.getUuid()) && (r.wish() & Rules.PRICE) == 0).forEach(all::add);
        return all;
    }

    /** Whether the wishes behind {@code changes} change nobody except {@code them}. */
    static boolean isOnlyFor(List<Rule> rules, List<Rule> changes, java.util.Set<String> them) {
        List<Integer> wishes = changes.stream().map(r -> Rules.base(r.wish())).toList();
        return rules.stream().filter(r -> (r.act().equals("look") || r.act().equals("disguise")) && (r.wish() & Rules.PRICE) == 0 && wishes.contains(Rules.base(r.wish()))).allMatch(r -> them.contains(r.target()));
    }

    private static String shape(WishState state, ServerPlayerEntity p) {
        Rule r = rule(p);
        if (r == null) return null;
        if (!isGrown(r.thing(), p.getScale())) return FIGURE;
        // Their own wish counts even with somebody else's on top of it, until they ask to be a man again.
        List<Rule> all = Rules.rules("look").stream().filter(x -> x.hits(p.getUuid())).toList();
        int since = 0;
        for (int i = 0; i < all.size(); i++) if (all.get(i).thing().equals("man")) since = i + 1;
        return all.subList(since, all.size()).stream().anyMatch(x -> x.thing().equals("woman") && isOwn(state, x, p.getUuidAsString(), p.getGameProfile().name())) ? FULL : FIGURE;
    }

    /** The whole shape is a woman's: never a girl's, and never on somebody as small as a kid. */
    static boolean isGrown(String thing, float scale) {
        return thing.equals("woman") && scale >= 0.75F;
    }

    /** Whether they asked for it themselves: their own wish, by name and not as one of everybody, and not as its price. */
    static boolean isOwn(WishState state, Rule r, String id, String name) {
        return (r.wish() & Rules.PRICE) == 0 && r.target().equals(id) && state.wishes.stream().anyMatch(w -> w.id() == r.wish() && w.player().equals(name));
    }
}
