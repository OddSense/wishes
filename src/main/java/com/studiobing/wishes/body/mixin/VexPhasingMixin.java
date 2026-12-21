package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds noClip up BETWEEN ticks — why a vex could not fly sideways into a wall, and why a
 * hidden silverfish was pushed back out of one.
 *
 * PhasingMixin sets the flag at the head of move(), which is enough for the collision itself —
 * and that is why dropping through a floor worked. But the server checks the flag again somewhere
 * else entirely: ServerPlayNetworkHandler, handling the movement packet, refuses a position
 * inside a block and teleports you back unless `player.noClip` is true AT THAT MOMENT. Packets
 * are handled outside the entity tick, when the flag PlayerEntity.tick blanks at its head has
 * long since been cleared — so the client walked into the wall and the server pulled it straight
 * back out.
 *
 * Injected at the TAIL, so the flag stands from the end of one tick until the head of the next,
 * which is exactly the window the movement packet arrives in.
 */
@Mixin(PlayerEntity.class)
public abstract class VexPhasingMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void wishbody$holdPhasing(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.isSpectator()) return;
        // Same two as the collision hook: a flying vex, and a silverfish tucked into a block.
        // The silverfish had the same fault for the same reason — Hiding held the flag from its
        // own tick and the client from END_CLIENT_TICK, both of which are undone at the head of
        // the next PlayerEntity.tick, before the movement that would have used it.
        if (Wearing.typeOf(self) == EntityType.VEX && self.getAbilities().flying) {
            self.noClip = true;
        }
    }
}
