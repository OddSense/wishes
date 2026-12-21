package com.studiobing.wishes.body;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Side-agnostic "what is this player wearing". The server keeps the truth; the client keeps a
 * copy. Everything that has to agree across the wire — eye height, how mobs read you — asks here
 * rather than caring which side it is on.
 */
public final class Wearing {
    private Wearing() {}

    /** Set by the client initialiser. Left null on a dedicated server. */
    public interface ClientLookup { Body get(PlayerEntity player); }
    public static ClientLookup clientLookup = null;

    public static Body of(PlayerEntity player) {
        if (player instanceof ServerPlayerEntity server) return Bodies.get(server);
        return clientLookup == null ? null : clientLookup.get(player);
    }

    public static EntityType<?> typeOf(PlayerEntity player) {
        Body body = of(player);
        return body == null ? null : Registries.ENTITY_TYPE.get(body.type());
    }
}
