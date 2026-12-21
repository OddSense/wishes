package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Happenings;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notices a jump. */
@Mixin(ServerPlayerEntity.class)
public class ServerPlayerEntityMixin {
    @Inject(method = "jump", at = @At("TAIL"))
    private void wishes$jumped(CallbackInfo ci) {
        Happenings.fire("jump", (ServerPlayerEntity) (Object) this, null, null);
    }
}
