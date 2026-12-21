package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A mob's hurt sound is protected, and it is the only way to ask a mob how it sounds. */
@Mixin(LivingEntity.class)
public interface LivingEntityInvoker {
    @Invoker("getHurtSound") SoundEvent wishbody$getHurtSound(DamageSource source);
}
