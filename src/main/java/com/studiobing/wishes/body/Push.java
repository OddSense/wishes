package com.studiobing.wishes.body;

import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Moving a player from the server is not the same as moving a mob. A mob's velocity is sent out
 * by its entity tracker, so setting it and flagging it dirty is enough. A PLAYER simulates its
 * own movement on the client and will simply carry on as if nothing happened — the impulse only
 * lands if the server posts it as a packet to that client.
 *
 * Everything in this mod that throws something goes through here, so nothing has to remember.
 */
public final class Push {
    private Push() {}

    /** Replace what the entity was doing with this velocity. */
    public static void set(Entity entity, Vec3d velocity) {
        entity.setVelocity(velocity);
        deliver(entity);
    }

    /** Add to whatever the entity was already doing. */
    public static void add(Entity entity, Vec3d velocity) {
        entity.addVelocity(velocity.x, velocity.y, velocity.z);
        deliver(entity);
    }

    private static void deliver(Entity entity) {
        entity.velocityDirty = true;
        if (entity instanceof ServerPlayerEntity player) {
            player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
        }
    }
}
