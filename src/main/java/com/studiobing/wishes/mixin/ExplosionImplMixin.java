package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Happenings;
import com.studiobing.wishes.Kept;
import com.studiobing.wishes.Things;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.explosion.ExplosionImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Writes down what the mod's explosions break, so it can come back. Chests and valuable blocks survive them. */
@Mixin(ExplosionImpl.class)
public class ExplosionImplMixin {
    @Shadow @Final private ServerWorld world;

    /** No fire from the mod's fireballs: fire spreads, and what it burns is gone for good. */
    @Inject(method = "createFire", at = @At("HEAD"), cancellable = true)
    private void wishes$noFire(List<BlockPos> positions, CallbackInfo ci) {
        if (Happenings.blastWish((ExplosionImpl) (Object) this) > 0) ci.cancel();
    }

    @Inject(method = "destroyBlocks", at = @At("HEAD"))
    private void wishes$remember(List<BlockPos> positions, CallbackInfo ci) {
        int wish = Happenings.blastWish((ExplosionImpl) (Object) this);
        if (wish <= 0) return;
        positions.removeIf(pos -> world.getBlockState(pos).hasBlockEntity() || Things.valuable(world.getBlockState(pos).getBlock().asItem()));
        for (BlockPos pos : positions) {
            BlockState s = world.getBlockState(pos);
            if (!s.isAir() && !s.isOf(Blocks.TNT)) Kept.note(world, pos, s, Blocks.AIR.getDefaultState(), wish);
        }
    }
}
