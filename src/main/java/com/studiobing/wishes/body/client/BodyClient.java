package com.studiobing.wishes.body.client;

import com.studiobing.wishes.body.Net;
import com.studiobing.wishes.body.Passives;
import com.studiobing.wishes.body.Wearing;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Draws players as the mob they are, and flies the ones that fly. */
public final class BodyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Wearing.clientLookup = player -> ClientBodies.bodyOf(player.getUuid());
        ClientPlayNetworking.registerGlobalReceiver(Net.BodyS2C.ID, (payload, context) -> context.client().execute(() -> ClientBodies.set(payload.player(), payload.body())));
        ClientPlayNetworking.registerGlobalReceiver(Net.PersonS2C.ID, (payload, context) -> context.client().execute(() -> ClientBodies.clear(payload.player())));
        ClientPlayNetworking.registerGlobalReceiver(Net.AnimateS2C.ID, (payload, context) -> context.client().execute(() -> ClientBodies.animate(payload.player(), payload.animation())));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(Net.ReadyC2S.ID)) ClientPlayNetworking.send(new Net.ReadyC2S());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientBodies.clearAll());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientBodies.tickAll();
            if (client.player == null || !client.player.getAbilities().flying) return;
            var body = Wearing.typeOf(client.player);
            if (body == null || !Passives.FLIERS.contains(body)) return;
            // Climbing as fast as cruising reads as a lift, not as flying.
            var v = client.player.getVelocity();
            client.player.setVelocity(v.x * Passives.CRUISE_FACTOR, v.y > 0 ? v.y * Passives.CLIMB_FACTOR : v.y, v.z * Passives.CRUISE_FACTOR);
        });
    }
}
