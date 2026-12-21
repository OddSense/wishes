package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Levitation does not stick to a shulker.
 *
 * Refused at canHaveStatusEffect, which is vanilla's own way of saying a body is immune to
 * something — the same hook that keeps a wither off Wither and the undead off Regeneration. That
 * means it never lands at all, rather than being stripped a tick later, so there is no moment of
 * drifting upwards before it is taken away.
 */
@Mixin(LivingEntity.class)
public abstract class ShulkerImmunityMixin {

    @Inject(method = "canHaveStatusEffect", at = @At("HEAD"), cancellable = true)
    private void wishbody$shulkersDoNotFloat(StatusEffectInstance effect,
                                           CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof PlayerEntity player)) return;
        if (effect.getEffectType() != StatusEffects.LEVITATION) return;
        if (Wearing.typeOf(player) == EntityType.SHULKER) cir.setReturnValue(false);
    }
}
