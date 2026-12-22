package com.studiobing.wishes.mixin;

import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A dragon that can grow. The game pins its size at 1, and its head, wings and tail are separate hitboxes it places by
 * hand every tick, so a bigger dragon needs both: the size let through, and every part placed that much further out.
 * Runs on both sides, so what players can hit is where the dragon is drawn.
 */
@Mixin(EnderDragonEntity.class)
public abstract class EnderDragonMixin {
    @Inject(method = "clampScale", at = @At("HEAD"), cancellable = true)
    private void wishes$grow(float scale, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(MathHelper.clamp(scale, 0.25F, 8));
    }

    @Inject(method = "movePart", at = @At("HEAD"), cancellable = true)
    private void wishes$spread(EnderDragonPart part, double dx, double dy, double dz, CallbackInfo ci) {
        EnderDragonEntity self = (EnderDragonEntity) (Object) this;
        float size = self.getScale();
        if (size == 1) {
            if (part.getWidth() != part.getDimensions(part.getPose()).width()) part.calculateDimensions();
            return;
        }
        if (part.getWidth() != part.getDimensions(part.getPose()).width()) part.calculateDimensions();
        part.setPosition(self.getX() + dx * size, self.getY() + dy * size, self.getZ() + dz * size);
        ci.cancel();
    }
}
