package com.studiobing.wishes.mixin;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Each hitbox of a grown dragon grows with it. */
@Mixin(EnderDragonPart.class)
public abstract class EnderDragonPartMixin {
    @Shadow @Final private EntityDimensions partDimensions;
    @Shadow @Final public EnderDragonEntity owner;

    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void wishes$grow(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        // Asked once before the owner is even set.
        if (owner == null) return;
        float size = owner.getScale();
        if (size != 1) cir.setReturnValue(partDimensions.scaled(size));
    }
}
