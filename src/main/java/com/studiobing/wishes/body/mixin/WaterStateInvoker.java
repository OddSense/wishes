package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Whether an entity is in water is worked out during its TICK — so a hand-driven stand-in never
 * knows it is wet, and everything downstream of that (a fish's orientation, an axolotl's
 * flip-flops) behaves as though it were on dry land.
 */
@Mixin(Entity.class)
public interface WaterStateInvoker {
    @Invoker("updateWaterState") boolean wishbody$updateWaterState();
}
