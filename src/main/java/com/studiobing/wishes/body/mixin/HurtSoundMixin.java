package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Body;
import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * You sound like what you are. The sound is captured off the mob when you take its body, since
 * a mob's hurt sound cannot be looked up from its type alone — only from an instance.
 */
@Mixin(PlayerEntity.class)
public abstract class HurtSoundMixin {

    @Inject(method = "getHurtSound", at = @At("RETURN"), cancellable = true)
    private void wishbody$soundOfTheBody(DamageSource source,
                                       CallbackInfoReturnable<SoundEvent> cir) {
        Body body = Wearing.of((PlayerEntity) (Object) this);
        if (body == null) return;
        SoundEvent sound = Registries.SOUND_EVENT.get(body.hurtSound());
        if (sound != null) cir.setReturnValue(sound);
    }
}
