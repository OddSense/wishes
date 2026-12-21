package com.studiobing.wishes.body.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.studiobing.wishes.body.client.Figure;
import com.studiobing.wishes.body.client.Shaped;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * The game swaps in another model for baby animals while it draws them, and this does the same for a body shape. Held
 * items, capes and armor all ask the renderer for its model, so they follow by themselves.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingFigureMixin<S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
    @Shadow
    protected M model;

    @SuppressWarnings("unchecked")
    @WrapMethod(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V")
    private void wishbody$wearFigure(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, Operation<Void> original) {
        String look = this instanceof Shaped ? state.getData(Figure.LOOK) : null;
        if (look == null) {
            original.call(state, matrices, queue, camera);
            return;
        }
        M own = model;
        model = (M) ((Shaped) this).wishbody$models().of(look);
        try {
            original.call(state, matrices, queue, camera);
        } finally {
            model = own;
        }
    }
}
