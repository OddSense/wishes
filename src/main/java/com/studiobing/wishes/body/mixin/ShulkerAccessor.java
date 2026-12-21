package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.mob.ShulkerEntity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * A shulker is drawn at an offset from the BLOCK it remembers being attached to, not at its own
 * position — so a stand-in that never attaches anywhere gets left behind when the player moves.
 * Clearing the remembered block drops the offset and lets it sit where it actually is.
 */
@Mixin(ShulkerEntity.class)
public interface ShulkerAccessor {
    @Accessor("lastAttachedBlock") void wishbody$setLastAttachedBlock(BlockPos pos);
}
