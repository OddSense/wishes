package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.client.ClientBodies;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The doll in the inventory should be whatever you are wearing, not the person underneath —
 * there is no person underneath. The stand-in is swapped in for the player at the point the
 * screen hands an entity over to be drawn, so every screen that uses this gets it for free.
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryPortraitMixin {

    @ModifyVariable(method = "drawEntity(Lnet/minecraft/client/gui/DrawContext;IIIIIFFFLnet/minecraft/entity/LivingEntity;)V",
            at = @At("HEAD"), argsOnly = true)
    private static LivingEntity wishbody$showTheBody(LivingEntity shown) {
        if (!(shown instanceof PlayerEntity player)) return shown;
        LivingEntity dummy = ClientBodies.dummyFor(player.getUuid());
        return dummy == null ? shown : dummy;
    }
}
