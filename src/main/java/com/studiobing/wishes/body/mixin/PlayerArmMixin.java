package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.client.Limb;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Both first-person hand paths — empty hand and hand holding something — come through these
 * two methods, so replacing them here covers everything without touching item rendering.
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerArmMixin {

    @Inject(method = "renderRightArm", at = @At("HEAD"), cancellable = true)
    private void wishbody$rightLimb(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                  Identifier texture, boolean sleeve, CallbackInfo ci) {
        if (Limb.render(matrices, queue, light, Arm.RIGHT)) ci.cancel();
    }

    @Inject(method = "renderLeftArm", at = @At("HEAD"), cancellable = true)
    private void wishbody$leftLimb(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                 Identifier texture, boolean sleeve, CallbackInfo ci) {
        if (Limb.render(matrices, queue, light, Arm.LEFT)) ci.cancel();
    }
}
