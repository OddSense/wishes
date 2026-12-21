package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A strider walks on lava, and this is the same switch the strider itself uses — vanilla treats
 * a fluid you can walk on as ground, so the surface becomes solid underfoot with no special
 * movement code at all.
 */
@Mixin(LivingEntity.class)
public abstract class LavaWalkMixin {

    @Inject(method = "canWalkOnFluid", at = @At("HEAD"), cancellable = true)
    private void wishbody$stridersWalkOnLava(FluidState fluid, CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof PlayerEntity player)) return;
        if (Wearing.typeOf(player) != EntityType.STRIDER) return;
        if (fluid.isIn(FluidTags.LAVA)) cir.setReturnValue(true);
    }
}
