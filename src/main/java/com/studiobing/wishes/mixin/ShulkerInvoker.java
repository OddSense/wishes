package com.studiobing.wishes.mixin;

import net.minecraft.entity.mob.ShulkerEntity;
import net.minecraft.util.DyeColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

@Mixin(ShulkerEntity.class)
public interface ShulkerInvoker {
    @Invoker("setColor")
    void wishes$setColor(Optional<DyeColor> color);
}
