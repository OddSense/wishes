package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Traits;
import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * What a body makes of what you swallow. A wolf gets more out of meat than a person does, and a
 * parrot gets a cookie — which is fatal to a parrot, has always been fatal to a parrot, and is
 * not the sort of death a totem has any say in.
 */
@Mixin(ItemStack.class)
public abstract class EatingMixin {

    @Inject(method = "finishUsing", at = @At("HEAD"))
    private void wishbody$bodyEats(World world, LivingEntity user,
                                 CallbackInfoReturnable<ItemStack> cir) {
        if (world.isClient() || !(user instanceof ServerPlayerEntity player)) return;
        ItemStack self = (ItemStack) (Object) this;

        if (self.isOf(Items.COOKIE) && Wearing.typeOf(player) == EntityType.PARROT) {
            player.kill(player.getEntityWorld());
            return;
        }
        if (Traits.eatAsPanda(player, self)) return;
        Traits.eatAsWolf(player, self);
    }
}
