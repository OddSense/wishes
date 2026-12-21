package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Happenings;
import com.studiobing.wishes.Owed;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

/** Notices something being picked up. */
@Mixin(ItemEntity.class)
public class ItemEntityMixin {
    @Inject(method = "onPlayerCollision", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;sendPickup(Lnet/minecraft/entity/Entity;I)V"))
    private void wishes$pickedUp(PlayerEntity player, CallbackInfo ci, @Local Item item, @Local int before) {
        if (!(player instanceof ServerPlayerEntity p)) return;
        ItemEntity self = (ItemEntity) (Object) this;
        String id = Registries.ITEM.getId(item).getPath();
        // Only part of a pile may have fit.
        Owed.pickedUp(p, self, id, before - self.getStack().getCount());
        Happenings.fire("pickup", p, null, id);
    }
}
