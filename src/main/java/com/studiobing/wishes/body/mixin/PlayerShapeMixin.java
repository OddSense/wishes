package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Body;
import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * You are the size and shape of the body you are wearing — a ravager will not fit through a
 * doorway you walked through as a chicken, and your eyes sit where the body's eyes sit.
 *
 * This MUST hook getBaseDimensions, not getDimensions. LivingEntity declares its own FINAL
 * getDimensions that overrides Entity's, so an injector aimed at Entity.getDimensions binds
 * to a method no player ever calls — it remaps cleanly, loads without complaint, and does
 * nothing at all. getBaseDimensions is what that final override actually delegates to, and
 * hooking it also leaves the scale attribute applying on top the way vanilla intends.
 *
 * Entity also CACHES the result and the eye height in fields, and the camera reads the cached
 * float, so Bodies.refreshShape still has to call calculateDimensions to make the cache catch up.
 */
@Mixin(LivingEntity.class)
public abstract class PlayerShapeMixin {

    /**
     * The outermost point. LivingEntity.getDimensions is FINAL, so nothing can shadow it, and
     * calculateDimensions calls exactly this — which makes it the one place the answer cannot
     * be bypassed. getBaseDimensions below is hooked too so the value is right for anything
     * that asks the inner method directly.
     */
    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void wishbody$finalShape(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (!((Object) this instanceof PlayerEntity player)) return;
        Body body = Wearing.of(player);
        if (body == null || body.height() <= 0.0f || body.width() <= 0.0f) return;
        cir.setReturnValue(body.dimensions().scaled(player.getScale()));
    }

    @Inject(method = "getBaseDimensions", at = @At("RETURN"), cancellable = true)
    private void wishbody$shapeOfTheBody(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (!((Object) this instanceof PlayerEntity player)) return;
        Body body = Wearing.of(player);


        if (body == null || body.height() <= 0.0f || body.width() <= 0.0f) return;
        cir.setReturnValue(body.dimensions());
    }
}
