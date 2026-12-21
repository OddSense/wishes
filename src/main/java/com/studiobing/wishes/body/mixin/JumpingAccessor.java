package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The jump flag is protected, and a rooted body must not be able to hop either. */
@Mixin(LivingEntity.class)
public interface JumpingAccessor {
    @Accessor("jumping") void wishbody$setJumping(boolean value);
}
