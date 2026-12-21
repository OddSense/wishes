package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.passive.BeeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Losing the stinger is a private flag, and it is the whole visible cost of stinging. */
@Mixin(BeeEntity.class)
public interface BeeInvoker {
    @Invoker("setHasStung") void wishbody$setHasStung(boolean stung);
}
