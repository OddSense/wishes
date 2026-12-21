package com.studiobing.wishes.body;

import net.minecraft.entity.Entity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.network.packet.s2c.play.EntityTrackerUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

/**
 * Making something glow for ONE player and nobody else.
 *
 * The flag normally lives on the entity, so setting it lights the mob up for everyone looking.
 * Instead the entity's flag byte is read, a COPY of it is doctored, and that copy is sent down a
 * single connection as a tracker update. The server's own value is never touched — so no one else
 * sees anything, and if this goes wrong there is nothing left stuck on the mob to clean up.
 */
public final class Glow {
    private Glow() {}

    /** Entity.GLOWING_FLAG_INDEX, which is a compile-time constant and so cannot be read out. */
    private static final int GLOWING_BIT = 6;

    public static void show(ServerPlayerEntity viewer, Entity target) {
        var flags = com.studiobing.wishes.body.mixin.EntityFlagsAccessor.wishbody$flags();
        byte real = target.getDataTracker().get(flags);
        send(viewer, target, (byte) (real | (1 << GLOWING_BIT)));
    }

    /**
     * Hands back the entity's flags EXACTLY as they stand NOW, rather than a copy taken when the
     * glow started — so anything that caught fire or crouched in the meantime keeps it, and a mob
     * that has genuinely started glowing on its own stays glowing.
     */
    public static void restore(ServerPlayerEntity viewer, Entity target) {
        if (target.isRemoved()) return;
        var flags = com.studiobing.wishes.body.mixin.EntityFlagsAccessor.wishbody$flags();
        send(viewer, target, target.getDataTracker().get(flags));
    }

    private static void send(ServerPlayerEntity viewer, Entity target, byte value) {
        viewer.networkHandler.sendPacket(new EntityTrackerUpdateS2CPacket(target.getId(),
                List.of(DataTracker.SerializedEntry.of(
                        com.studiobing.wishes.body.mixin.EntityFlagsAccessor.wishbody$flags(), value))));
    }
}
