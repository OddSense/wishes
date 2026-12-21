package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.data.TrackedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The shared byte every entity keeps its on-fire / sneaking / invisible / GLOWING bits in.
 *
 * Reached for so a glow can be shown to ONE player: the flag is normally set on the entity
 * itself, which everybody then sees. Sending a tracker update carrying a doctored copy of this
 * byte down a single connection lights the mob up for that client alone, and the server's own
 * copy is never touched — so nothing else in the world, and nobody else looking at it, changes.
 */
@Mixin(Entity.class)
public interface EntityFlagsAccessor {
    @Accessor("FLAGS")
    static TrackedData<Byte> wishbody$flags() { throw new AssertionError(); }
}
