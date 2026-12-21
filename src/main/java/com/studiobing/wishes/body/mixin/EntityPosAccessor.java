package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The raw position field. Every public setter routes through the virtual setPosition, which is
 * exactly the thing a shulker overrides to snap itself onto the block grid — so placing one
 * anywhere else means writing the field underneath it.
 */
@Mixin(Entity.class)
public interface EntityPosAccessor {
    @Accessor("pos") void wishbody$setPos(Vec3d pos);
}
