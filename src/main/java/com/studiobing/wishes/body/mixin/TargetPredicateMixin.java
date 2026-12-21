package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Relations;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.TargetPredicate;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The funnel almost every "is that worth attacking" question goes through. Vetoing here stops
 * a mob picking you in the first place, rather than letting it walk over and change its mind.
 */
@Mixin(TargetPredicate.class)
public abstract class TargetPredicateMixin {

    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void wishbody$readTheBody(ServerWorld world, LivingEntity tester, LivingEntity target,
                                    CallbackInfoReturnable<Boolean> cir) {
        if (tester == null) return;
        if (!(target instanceof PlayerEntity player)) return;
        if (!Relations.canAttack(tester, player)) cir.setReturnValue(false);
    }
}
