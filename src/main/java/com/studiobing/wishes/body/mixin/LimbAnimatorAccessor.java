package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.LimbAnimator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** LimbAnimator keeps its walk cycle private; the stand-in mob needs it copied verbatim. */
@Mixin(LimbAnimator.class)
public interface LimbAnimatorAccessor {
    @Accessor("speed") float wishbody$getSpeed();
    @Accessor("speed") void wishbody$setSpeed(float value);
    @Accessor("lastSpeed") float wishbody$getLastSpeed();
    @Accessor("lastSpeed") void wishbody$setLastSpeed(float value);
    @Accessor("animationProgress") float wishbody$getAnimationProgress();
    @Accessor("animationProgress") void wishbody$setAnimationProgress(float value);
    @Accessor("timeScale") float wishbody$getTimeScale();
    @Accessor("timeScale") void wishbody$setTimeScale(float value);
}
