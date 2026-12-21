package com.studiobing.wishes.body;

import com.studiobing.wishes.Wishes;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.util.UUID;

/** What the clients have to know about bodies. No Self's own packets, without the ones for jumping and abilities. */
public final class Net {
    private Net() {}

    /** Which mob a player is, so everyone can draw it. */
    public record BodyS2C(UUID player, Identifier type, float maxHealth, float attackDamage,
                          float movementSpeed, float width, float height, float eyeHeight,
                          Identifier hurtSound, NbtCompound data) implements CustomPayload {
        public static final CustomPayload.Id<BodyS2C> ID = new CustomPayload.Id<>(Wishes.id("body"));
        public static final PacketCodec<RegistryByteBuf, BodyS2C> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, BodyS2C::player,
                Identifier.PACKET_CODEC, BodyS2C::type,
                PacketCodecs.FLOAT, BodyS2C::maxHealth,
                PacketCodecs.FLOAT, BodyS2C::attackDamage,
                PacketCodecs.FLOAT, BodyS2C::movementSpeed,
                PacketCodecs.FLOAT, BodyS2C::width,
                PacketCodecs.FLOAT, BodyS2C::height,
                PacketCodecs.FLOAT, BodyS2C::eyeHeight,
                Identifier.PACKET_CODEC, BodyS2C::hurtSound,
                PacketCodecs.UNLIMITED_NBT_COMPOUND, BodyS2C::data,
                BodyS2C::new);
        @Override public CustomPayload.Id<BodyS2C> getId() { return ID; }

        static BodyS2C of(UUID player, Body body) {
            return new BodyS2C(player, body.type(), body.maxHealth(), body.attackDamage(), body.movementSpeed(), body.width(), body.height(), body.eyeHeight(), body.hurtSound(), body.data());
        }

        public Body body() {
            return new Body(type, maxHealth, attackDamage, movementSpeed, width, height, eyeHeight, hurtSound, data);
        }
    }

    /** A player is a person again. */
    public record PersonS2C(UUID player) implements CustomPayload {
        public static final CustomPayload.Id<PersonS2C> ID = new CustomPayload.Id<>(Wishes.id("person"));
        public static final PacketCodec<RegistryByteBuf, PersonS2C> CODEC = PacketCodec.tuple(Uuids.PACKET_CODEC, PersonS2C::player, PersonS2C::new);
        @Override public CustomPayload.Id<PersonS2C> getId() { return ID; }
    }

    /**
     * Sent by the client once its world actually exists. Bodies pushed during the server-side JOIN event can land
     * before the client has a world to build a stand-in mob in, so the client asks again when it's really ready.
     */
    public record ReadyC2S() implements CustomPayload {
        public static final CustomPayload.Id<ReadyC2S> ID = new CustomPayload.Id<>(Wishes.id("body_ready"));
        public static final PacketCodec<RegistryByteBuf, ReadyC2S> CODEC = PacketCodec.unit(new ReadyC2S());
        @Override public CustomPayload.Id<ReadyC2S> getId() { return ID; }
    }

    /** Tells clients to play an animation on somebody's stand-in, which nothing else can do. */
    public record AnimateS2C(UUID player, byte animation) implements CustomPayload {
        public static final byte RAVAGER_ROAR = 4;
        public static final byte POLAR_BEAR_SWIPE = 6;

        public static final CustomPayload.Id<AnimateS2C> ID = new CustomPayload.Id<>(Wishes.id("body_animate"));
        public static final PacketCodec<RegistryByteBuf, AnimateS2C> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, AnimateS2C::player,
                PacketCodecs.BYTE, AnimateS2C::animation,
                AnimateS2C::new);
        @Override public CustomPayload.Id<AnimateS2C> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(BodyS2C.ID, BodyS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(PersonS2C.ID, PersonS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(AnimateS2C.ID, AnimateS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(ReadyC2S.ID, ReadyC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReadyC2S.ID, (payload, context) -> context.server().execute(() -> sendAllTo(context.player())));
    }

    /** Everyone needs to see everyone's body, not just their own. */
    private static void toAll(ServerPlayerEntity subject, CustomPayload payload) {
        for (ServerPlayerEntity viewer : subject.getEntityWorld().getServer().getPlayerManager().getPlayerList()) {
            if (ServerPlayNetworking.canSend(viewer, payload.getId())) ServerPlayNetworking.send(viewer, payload);
        }
    }

    public static void animate(ServerPlayerEntity subject, byte animation) {
        toAll(subject, new AnimateS2C(subject.getUuid(), animation));
    }

    public static void syncBody(ServerPlayerEntity subject, Body body) {
        toAll(subject, body == null ? new PersonS2C(subject.getUuid()) : BodyS2C.of(subject.getUuid(), body));
    }

    /** Catch a joining player up on everyone who is already something. */
    public static void sendAllTo(ServerPlayerEntity viewer) {
        for (ServerPlayerEntity other : viewer.getEntityWorld().getServer().getPlayerManager().getPlayerList()) {
            Body body = Bodies.get(other);
            if (body != null && ServerPlayNetworking.canSend(viewer, BodyS2C.ID)) ServerPlayNetworking.send(viewer, BodyS2C.of(other.getUuid(), body));
        }
    }
}
