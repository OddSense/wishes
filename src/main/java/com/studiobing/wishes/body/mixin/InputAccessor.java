package com.studiobing.wishes.body.mixin;

import net.minecraft.client.input.Input;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The resolved movement vector is protected, and clearing the keys alone does not clear it. */
@Mixin(Input.class)
public interface InputAccessor {
    @Accessor("movementVector") void wishbody$setMovementVector(Vec2f value);
}
