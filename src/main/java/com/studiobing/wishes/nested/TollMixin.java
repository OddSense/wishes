package com.studiobing.wishes.nested;

import com.studiobing.wishes.Ills;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lost Limbs takes a limb for every trip to another dimension. Inside the mod only a wish does. */
@Mixin(targets = "com.studiobing.lostlimbs.Toll", remap = false)
public class TollMixin {
    @Inject(method = "checkArrival", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wishes$noToll(ServerPlayerEntity player, CallbackInfo ci) {
        if (Ills.isOurs("lostlimbs")) ci.cancel();
    }
}
