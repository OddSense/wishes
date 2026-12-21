package com.studiobing.wishes.body.mixin;

import net.minecraft.client.model.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.Map;

/** Part names are only reachable through the private child map, and models nest parts deeply. */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {
    @Accessor("children") Map<String, ModelPart> wishbody$children();

    /** Gives a part another shape while everything that moves it stays as it is. */
    @Mutable @Accessor("cuboids") void wishbody$setCuboids(List<ModelPart.Cuboid> cuboids);
}
