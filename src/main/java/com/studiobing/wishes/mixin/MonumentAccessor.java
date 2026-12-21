package com.studiobing.wishes.mixin;

import net.minecraft.structure.OceanMonumentGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** A monument's rooms remember their own place, so moving the building alone would leave them behind. */
@Mixin(OceanMonumentGenerator.Base.class)
public interface MonumentAccessor {
    @Accessor("children")
    List<?> wishes$children();
}
