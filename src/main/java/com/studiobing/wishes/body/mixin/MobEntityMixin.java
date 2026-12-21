package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Relations;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A second gate, for the goals that set a target without going through TargetPredicate. */
@Mixin(MobEntity.class)
public abstract class MobEntityMixin {

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void wishbody$readTheBody(LivingEntity target, CallbackInfo ci) {
        if (!(target instanceof PlayerEntity player)) return;
        MobEntity self = (MobEntity) (Object) this;
        if (!Relations.canAttack(self, player)) ci.cancel();
    }
}
