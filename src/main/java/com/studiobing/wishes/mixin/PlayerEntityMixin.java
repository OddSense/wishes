package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Rules;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps everything on the player who wished to keep it. */
@Mixin(PlayerEntity.class)
public class PlayerEntityMixin {
    @Inject(method = "dropInventory", at = @At("HEAD"), cancellable = true)
    private void wishes$keep(ServerWorld world, CallbackInfo ci) {
        if (Rules.has((PlayerEntity) (Object) this, "keep_items")) ci.cancel();
    }
}
