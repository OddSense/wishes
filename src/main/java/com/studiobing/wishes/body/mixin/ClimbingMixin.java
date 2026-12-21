package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Passives;
import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Spiders climb. Vanilla does this by treating the spider as being on a ladder whenever it is
 * pressed against a wall, so that is exactly what a spider body does.
 */
@Mixin(LivingEntity.class)
public abstract class ClimbingMixin {

    @Inject(method = "isClimbing", at = @At("RETURN"), cancellable = true)
    private void wishbody$spidersClimb(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) return;
        if (!((Object) this instanceof PlayerEntity player)) return;
        EntityType<?> body = Wearing.typeOf(player);
        if (body != null && Passives.CLIMBERS.contains(body) && player.horizontalCollision) {
            cir.setReturnValue(true);
        }
    }
}
