package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Passives;
import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A fish body breathes the wrong way round: water fills the bar, air empties it. Inverting the
 * two air methods is enough to get the vanilla bubble bar behaving on its own, because the HUD
 * draws bubbles off the same air value whatever is draining it.
 */
@Mixin(LivingEntity.class)
public abstract class WaterBreathingMixin {

    /**
     * Hands the air back UNTOUCHED. This only has to stop the refill — the draining is done once,
     * in Passives.suffocateOutOfWater, at vanilla's own rate. Returning air - 1 here as well meant
     * both ran every tick below a full bar, which is why the bubbles and the damage went twice as
     * fast as they should.
     */
    @Inject(method = "getNextAirOnLand", at = @At("HEAD"), cancellable = true)
    private void wishbody$doesNotCatchItsBreath(int air, CallbackInfoReturnable<Integer> cir) {
        if (!((Object) this instanceof PlayerEntity player)) return;
        if (!Passives.needsWater(Wearing.typeOf(player))) return;
        cir.setReturnValue(air);
    }

    @Inject(method = "getNextAirUnderwater", at = @At("HEAD"), cancellable = true)
    private void wishbody$breathingWater(int air, CallbackInfoReturnable<Integer> cir) {
        if (!((Object) this instanceof PlayerEntity player)) return;
        if (!Passives.needsWater(Wearing.typeOf(player))) return;
        cir.setReturnValue(player.getMaxAir());
    }
}
