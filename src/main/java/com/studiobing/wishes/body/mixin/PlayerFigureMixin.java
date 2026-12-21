package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.Look;
import com.studiobing.wishes.body.client.Figure;
import com.studiobing.wishes.body.client.Shaped;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Makes the other body shapes along with the ordinary model, and notes on every player which one they have. */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerFigureMixin implements Shaped {
    @Unique
    private Figure.Models wishbody$models;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void wishbody$makeModels(EntityRendererFactory.Context context, boolean slim, CallbackInfo ci) {
        wishbody$models = Figure.make(context, slim);
    }

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/PlayerLikeEntity;Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;F)V", at = @At("TAIL"))
    private void wishbody$noteLook(PlayerLikeEntity entity, PlayerEntityRenderState state, float tickDelta, CallbackInfo ci) {
        // States are used again for the next player, so having none has to be noted too.
        state.setData(Figure.LOOK, entity instanceof PlayerEntity p ? p.getAttached(Look.LOOK) : null);
    }

    @Override
    public Figure.Models wishbody$models() {
        return wishbody$models;
    }
}
