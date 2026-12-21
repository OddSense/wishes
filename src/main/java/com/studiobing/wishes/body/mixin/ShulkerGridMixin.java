package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.client.ClientBodies;
import net.minecraft.entity.mob.ShulkerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Takes the block-grid snap off a shulker STAND-IN.
 *
 * Vanilla's ShulkerEntity.setPosition does not put the shulker where it is told:
 *
 *     super.setPosition(floor(x) + 0.5, floor(y), floor(z) + 0.5);
 *
 * A real shulker is a block-dweller and that is correct for it. A stand-in is not — it is a
 * picture of the player, and the player moves smoothly — so the snap had it jumping from block
 * centre to block centre while the player walked, and dragged everything measured from its
 * position along with it.
 *
 * Only stand-ins are affected; a real shulker in the world still snaps exactly as it always did.
 * The position is written straight to the field, because every public setter comes back through
 * the very method being cancelled.
 */
@Mixin(ShulkerEntity.class)
public abstract class ShulkerGridMixin {

    @Inject(method = "setPosition(DDD)V", at = @At("HEAD"), cancellable = true)
    private void wishbody$noGridSnap(double x, double y, double z, CallbackInfo ci) {
        ShulkerEntity self = (ShulkerEntity) (Object) this;
        if (!ClientBodies.isStandIn(self)) return;
        ((EntityPosAccessor) self).wishbody$setPos(new Vec3d(x, y, z));
        self.setBoundingBox(self.getDimensions(self.getPose()).getBoxAt(x, y, z));
        ci.cancel();
    }
}
