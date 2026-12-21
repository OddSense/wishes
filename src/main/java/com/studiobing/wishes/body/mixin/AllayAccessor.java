package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.passive.AllayEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How far the allay has raised its arms, so a hand-driven one can still hold something. */
@Mixin(AllayEntity.class)
public interface AllayAccessor {
    @Accessor("itemHoldAnimationTicks") void wishbody$setItemHold(float value);
    @Accessor("lastItemHoldAnimationTicks") void wishbody$setLastItemHold(float value);
    @Accessor("itemHoldAnimationTicks") float wishbody$getItemHold();
}
