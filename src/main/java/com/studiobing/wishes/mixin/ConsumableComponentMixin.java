package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Happenings;
import net.minecraft.component.type.ConsumableComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notices a finished meal or drink. */
@Mixin(ConsumableComponent.class)
public class ConsumableComponentMixin {
    @Inject(method = "finishConsumption", at = @At("RETURN"))
    private void wishes$ate(World world, LivingEntity user, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        if (user instanceof ServerPlayerEntity p) Happenings.fire("eat", p, null, null);
    }
}
