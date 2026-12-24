package com.studiobing.wishes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * Spoken wishes: a player's own game hears them ({@link com.studiobing.wishes.client.Mic}) and sends the words here.
 * Only the normal version has this. The Twitch version leaves voice out, and the speech model with it.
 */
public final class Voice implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Heard.ID, Heard.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Heard.ID, (heard, context) -> {
            ServerPlayerEntity p = context.player();
            String text = net.minecraft.util.StringHelper.stripInvalidChars(heard.text()).strip();
            if (!Wish.isIn(text) || Wishes.resting(p)) return;
            // It looks like their chat but goes out as a server message. Player chat has to be signed by the player's own
            // game, and everybody else's game shows "Chat validation error" for one that isn't.
            if (heard.show() && !Rules.has(p, "muted")) context.server().getPlayerManager().broadcast(Text.translatable("chat.type.text", p.getDisplayName(), Text.literal(text)), false);
            Wishes.heard(p, text);
        });
    }
}
