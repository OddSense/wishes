package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.block.BlockState;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The full-screen block texture you get for having your head in a wall, dropped for the two
 * bodies that are supposed to be in one.
 *
 * This is the ONLY thing standing between you and seeing out of a block: the world already draws
 * that way, because a block's faces are culled from within. It is drawn from
 * InGameOverlayRenderer and NOT from InGameHud.renderMiscOverlays, which is what an earlier
 * attempt cancelled — that method does the vignette, the spyglass, the pumpkin and the frost, and
 * nothing whatever to do with walls, so cancelling it changed nothing a vex could see.
 *
 * getInWallBlockState samples eight points around the eye and hands back the first block that
 * blocks vision, or null when none does. It has no spectator or noClip guard of its own, so
 * returning null here is exactly the "there is nothing in my face" answer it already understands.
 */
@Mixin(InGameOverlayRenderer.class)
public abstract class InWallOverlayMixin {

    @Inject(method = "getInWallBlockState", at = @At("HEAD"), cancellable = true)
    private static void wishbody$seeOutOfTheBlock(PlayerEntity player,
                                                CallbackInfoReturnable<BlockState> cir) {
        if (Wearing.typeOf(player) == EntityType.VEX) {
            cir.setReturnValue(null);
        }
    }
}
