package com.studiobing.wishes;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** A wish somebody said out loud, already turned into text on their own computer. {@code show} puts it in chat too. */
public record Heard(String text, boolean show) implements CustomPayload {
    public static final Id<Heard> ID = new Id<>(Wishes.id("said"));
    public static final PacketCodec<RegistryByteBuf, Heard> CODEC = PacketCodec.tuple(PacketCodecs.string(256), Heard::text, PacketCodecs.BOOLEAN, Heard::show, Heard::new);

    @Override
    public Id<Heard> getId() {
        return ID;
    }
}
