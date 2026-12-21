package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.passive.PandaEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * A panda's poses are smoothed floats its own tick nudges up and down. Setting the boolean and
 * hoping the tick agrees never held — so the progress is written directly instead.
 */
@Mixin(PandaEntity.class)
public interface PandaAccessor {
    @Accessor("rollOverAnimationProgress") void wishbody$setRollOver(float value);
    @Accessor("lastRollOverAnimationProgress") void wishbody$setLastRollOver(float value);
    @Accessor("lieOnBackAnimationProgress") void wishbody$setLieOnBack(float value);
    @Accessor("lastLieOnBackAnimationProgress") void wishbody$setLastLieOnBack(float value);
    @Accessor("sittingAnimationProgress") void wishbody$setSitting(float value);
    @Accessor("lastSittingAnimationProgress") void wishbody$setLastSitting(float value);
}
