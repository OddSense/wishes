package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.client.Figure;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Armor is made to fit whoever wears it. */
@Mixin(ArmorFeatureRenderer.class)
public abstract class ArmorFigureMixin {
    @Inject(method = "getModel(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;Lnet/minecraft/entity/EquipmentSlot;)Lnet/minecraft/client/render/entity/model/BipedEntityModel;", at = @At("HEAD"), cancellable = true)
    private void wishbody$fit(BipedEntityRenderState state, EquipmentSlot slot, CallbackInfoReturnable<BipedEntityModel<?>> cir) {
        String look = state instanceof PlayerEntityRenderState p ? p.getData(Figure.LOOK) : null;
        BipedEntityModel<?> fitted = look == null ? null : Figure.armor(look, slot);
        if (fitted != null) cir.setReturnValue(fitted);
    }
}
