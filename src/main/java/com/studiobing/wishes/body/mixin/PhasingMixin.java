package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Two bodies live inside blocks quite happily: a vex passes through them, and a silverfish hides
 * in one. Neither should be crushed by the stone they are standing in.
 */
@Mixin(Entity.class)
public abstract class PhasingMixin {

    /**
     * PlayerEntity.tick opens with `this.noClip = this.isSpectator()`, every tick, before it
     * moves. Setting the flag from a tick handler was therefore always wiped before the movement
     * that needed it — which is why a vex bounced off walls no matter who set the flag. Setting
     * it at the head of move() puts it back the instant before collisions are resolved, which is
     * the only moment it is actually read.
     */
    @Inject(method = "move", at = @At("HEAD"))
    private void wishbody$phaseThroughWalls(net.minecraft.entity.MovementType type,
                                          net.minecraft.util.math.Vec3d movement,
                                          org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!((Object) this instanceof PlayerEntity player) || player.isSpectator()) return;
        if (wishbody$phases(player)) player.noClip = true;
    }

    /**
     * The two bodies that belong inside blocks.
     *
     * A VEX only while it is FLYING — phasing is what its flight does, not what its body is, so
     * one that has settled onto something stands on it like anything else. A hidden SILVERFISH
     * always, for as long as it is tucked in there.
     *
     * Nothing has to clear the flag afterwards: PlayerEntity.tick blanks it at the top of every
     * tick, so simply not answering true is enough to start colliding again.
     */
    @org.spongepowered.asm.mixin.Unique
    private static boolean wishbody$phases(PlayerEntity player) {
        return Wearing.typeOf(player) == EntityType.VEX && player.getAbilities().flying;
    }

    @Inject(method = "isInsideWall", at = @At("HEAD"), cancellable = true)
    private void wishbody$notCrushed(CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof PlayerEntity player)) return;
        if (Wearing.typeOf(player) == EntityType.VEX) {
            cir.setReturnValue(false);
            return;
        }
    }
}
