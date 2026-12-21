package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The one that actually let a vex through a WALL.
 *
 * ClientPlayerEntity.tickMovement carries its own shove-out, separate from anything to do with
 * collision or with the server:
 *
 *     if (!this.noClip) {
 *         pushOutOfBlocks(x +- width * 0.35, z +- width * 0.35);   // four corners
 *     }
 *
 * That overload takes X AND Z ONLY. It is a purely horizontal nudge, which is the whole reason
 * dropping through a floor and rising through a ceiling always worked while flying into the side
 * of a block never did — nothing was stopping the vertical entry, and this was undoing the
 * horizontal one every tick.
 *
 * It reads the flag DURING the tick: after PlayerEntity.tick has blanked it at the head, and long
 * before the move() hook or the tail hook set it again. Setting it here, at the head of the same
 * method, is ahead of the only read that mattered — and it stands for the rest of the tick, so
 * the collision in move() is covered by it too.
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPhasingMixin {

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void wishbody$phaseBeforeTheShove(CallbackInfo ci) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        if (self.isSpectator()) return;
        if (Wearing.typeOf(self) == EntityType.VEX && self.getAbilities().flying) {
            self.noClip = true;
        }
    }
}
