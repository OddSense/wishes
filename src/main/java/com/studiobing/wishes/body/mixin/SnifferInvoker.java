package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.passive.SnifferEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A sniffer's pose is set through a private method, and crouching needs to reach it. */
@Mixin(SnifferEntity.class)
public interface SnifferInvoker {
    @Invoker("setState") SnifferEntity wishbody$setState(SnifferEntity.State state);
}
