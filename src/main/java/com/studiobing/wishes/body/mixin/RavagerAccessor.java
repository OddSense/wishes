package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.mob.RavagerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The attack tick IS the head jut — setting it directly is steadier than an entity status. */
@Mixin(RavagerEntity.class)
public interface RavagerAccessor {
    @Accessor("attackTick") void wishbody$setAttackTick(int ticks);
}
