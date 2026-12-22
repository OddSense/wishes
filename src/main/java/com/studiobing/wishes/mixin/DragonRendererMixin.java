package com.studiobing.wishes.mixin;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import net.minecraft.client.render.entity.state.EnderDragonEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the dragon as the wishes made it: bigger or smaller, or not at all. The game draws the dragon its own way and
 * ignores both size and invisibility for it. An invisible dragon still shows the beam from the crystal healing it.
 */
@Mixin(EnderDragonEntityRenderer.class)
public abstract class DragonRendererMixin {
    private static final RenderStateDataKey<Float> SIZE = RenderStateDataKey.create(() -> "wishes:dragon_size");

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/boss/dragon/EnderDragonEntity;Lnet/minecraft/client/render/entity/state/EnderDragonEntityRenderState;F)V", at = @At("TAIL"))
    private void wishes$size(EnderDragonEntity dragon, EnderDragonEntityRenderState state, float tickProgress, CallbackInfo ci) {
        state.setData(SIZE, dragon.getScale());
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/EnderDragonEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void wishes$hidden(EnderDragonEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
        if (!state.invisible || state.ticksSinceDeath > 0) return;
        if (state.crystalBeamPos != null) EnderDragonEntityRenderer.renderCrystalBeam((float) state.crystalBeamPos.x, (float) state.crystalBeamPos.y, (float) state.crystalBeamPos.z, state.age, matrices, queue, state.light);
        ci.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/EnderDragonEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", ordinal = 0, shift = At.Shift.AFTER))
    private void wishes$grow(EnderDragonEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
        float size = state.getDataOrDefault(SIZE, 1F);
        if (size != 1) matrices.scale(size, size, size);
    }
}
