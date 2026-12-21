package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Rules;
import com.studiobing.wishes.Rule;
import com.studiobing.wishes.Things;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/** What a player gets out of the blocks they mine. */
@Mixin(Block.class)
public class BlockMixin {
    @Inject(method = "getDroppedStacks(Lnet/minecraft/block/BlockState;Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/entity/BlockEntity;Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true)
    private static void wishes$drops(BlockState state, ServerWorld world, BlockPos pos, BlockEntity blockEntity, Entity entity, ItemStack tool,
                                         CallbackInfoReturnable<List<ItemStack>> cir) {
        if (!(entity instanceof ServerPlayerEntity p)) return;
        if (Rules.has(p, "drops_none")) {
            cir.setReturnValue(List.of());
            return;
        }
        String id = net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).getPath();
        for (Rule r : Rules.rules("block_drops").reversed()) {
            if (!r.thing().equals("all") && !Things.sameBlock(r.thing(), id)) continue;
            ItemStack one = new ItemStack(Things.get(r.into()));
            List<ItemStack> all = new ArrayList<>();
            for (int left = (int) r.amount(); left > 0; left -= one.getMaxCount()) all.add(one.copyWithCount(Math.min(left, one.getMaxCount())));
            cir.setReturnValue(all);
            return;
        }
        Rule only = Rules.rule(p.getUuid(), "drops_only", r -> true);
        if (only != null) {
            cir.setReturnValue(List.of(new ItemStack(Things.get(only.thing()))));
        } else if (Rules.has(p, "double_drops")) {
            List<ItemStack> twice = new ArrayList<>(cir.getReturnValue());
            for (ItemStack s : cir.getReturnValue()) twice.add(s.copy());
            cir.setReturnValue(twice);
        }
    }
}
