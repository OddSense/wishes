package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Kept;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootWorldContext;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** A block the mod turned into something else drops what it really was, however it's broken. */
@Mixin(AbstractBlock.AbstractBlockState.class)
public class AbstractBlockStateMixin {
    @Inject(method = "getDroppedStacks", at = @At("HEAD"), cancellable = true)
    private void wishes$really(LootWorldContext.Builder builder, CallbackInfoReturnable<List<ItemStack>> cir) {
        var origin = builder.getOptional(LootContextParameters.ORIGIN);
        if (origin == null) return;
        BlockState was = Kept.original(builder.getWorld(), BlockPos.ofFloored(origin), (BlockState) (Object) this);
        if (was != null) cir.setReturnValue(was.isAir() ? List.of() : was.getDroppedStacks(builder));
    }
}
