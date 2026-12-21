package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Passives;
import net.minecraft.entity.EntityType;
import com.studiobing.wishes.body.Wearing;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A body that cannot move has its INPUT taken away, rather than its speed set to zero. Zero speed
 * still means the player is asking to move — still animating, still shoving against whatever else
 * is positioning it, which is what had the shulker endlessly re-centring on a block. With no
 * input there is nothing being asked for at all.
 *
 * Cleared at HEAD, because tickMovementInput READS the input and writes forwardSpeed,
 * sidewaysSpeed and jumping from it — clearing afterwards would be a tick too late. The outputs
 * are zeroed at TAIL as well, so it holds even if something else fills the input in between.
 */
@Mixin(ClientPlayerEntity.class)
public abstract class RootedMixin {

    private static boolean wishbody$stuck(ClientPlayerEntity player) {
        return Passives.isRooted(player);
    }

    @Inject(method = "tickMovementInput", at = @At("HEAD"))
    private void wishbody$dropInput(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        if (!wishbody$stuck(player)) return;
        // Sneak is kept: it is the only way back out of a block, and clearing it left the
        // server never seeing the crouch that is supposed to end the hide.
        boolean sneaking = player.input.playerInput.sneak();
        player.input.playerInput = new PlayerInput(false, false, false, false, false, sneaking, false);
        ((InputAccessor) player.input).wishbody$setMovementVector(Vec2f.ZERO);
    }

    @Inject(method = "tickMovementInput", at = @At("TAIL"))
    private void wishbody$dropMovement(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        if (!wishbody$stuck(player)) return;
        player.forwardSpeed = 0.0f;
        player.sidewaysSpeed = 0.0f;
        player.upwardSpeed = 0.0f;
        ((JumpingAccessor) player).wishbody$setJumping(false);
    }
}
