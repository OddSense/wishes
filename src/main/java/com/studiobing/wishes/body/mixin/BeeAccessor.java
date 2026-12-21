package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.passive.BeeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The sting is a ROLL, not a flag: the bee tips over onto its side to drive the stinger in. The
 * angle lives in two private floats its own tick nudges, and a hand-driven bee never ticks.
 */
@Mixin(BeeEntity.class)
public interface BeeAccessor {
    @Accessor("currentPitch") void wishbody$setCurrentPitch(float value);
    @Accessor("lastPitch") void wishbody$setLastPitch(float value);
}
