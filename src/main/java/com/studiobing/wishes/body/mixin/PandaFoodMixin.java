package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bamboo and cake are not food to anything with hands, so a panda body has to be told they are:
 * a length of time to chew and a right-click that starts chewing rather than placing. What they
 * are worth is settled in EatingMixin when the chewing finishes.
 *
 * There is deliberately NO eating animation — it was dropped rather than kept half-working.
 */
@Mixin(ItemStack.class)
public abstract class PandaFoodMixin {

    private static boolean wishbody$isPandaFood(ItemStack stack, LivingEntity user) {
        if (!(user instanceof PlayerEntity player)) return false;
        if (Wearing.typeOf(player) != EntityType.PANDA) return false;
        return stack.isOf(Items.BAMBOO) || stack.isOf(Items.CAKE);
    }

    @Inject(method = "getUseAction", at = @At("HEAD"), cancellable = true)
    private void wishbody$pandaChews(CallbackInfoReturnable<UseAction> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isOf(Items.BAMBOO) || self.isOf(Items.CAKE)) {
            // No user is passed here, so this only decides the POSE; starting to eat is gated
            // on actually wearing a panda, in use() below.
            cir.setReturnValue(UseAction.EAT);
        }
    }

    @Inject(method = "getMaxUseTime", at = @At("HEAD"), cancellable = true)
    private void wishbody$pandaChewsSlowly(LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (wishbody$isPandaFood(self, user)) cir.setReturnValue(32);
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void wishbody$pandaStartsEating(World world, PlayerEntity player, Hand hand,
                                          CallbackInfoReturnable<ActionResult> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!wishbody$isPandaFood(self, player)) return;
        if (!player.getHungerManager().isNotFull()) return;
        player.setCurrentHand(hand);
        cir.setReturnValue(ActionResult.CONSUME);
    }
}
