package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Mobs;
import com.studiobing.wishes.Rules;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mobs that promised to leave someone alone, and players who take more or less damage. */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @Inject(method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void wishes$friendly(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (target instanceof ServerPlayerEntity p && Mobs.friendly((LivingEntity) (Object) this, p)) cir.setReturnValue(false);
    }

    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float wishes$amount(float amount, ServerWorld world, DamageSource source) {
        return (Object) this instanceof ServerPlayerEntity p ? (float) (amount * Rules.times(p, "damage_taken")) : amount;
    }
}
