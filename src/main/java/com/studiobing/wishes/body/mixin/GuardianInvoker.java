package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.mob.GuardianEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The beam target is package-private, and it is what makes the guardian renderer draw a beam. */
@Mixin(GuardianEntity.class)
public interface GuardianInvoker {
    @Invoker("setBeamTarget") void wishbody$setBeamTarget(int entityId);
}
