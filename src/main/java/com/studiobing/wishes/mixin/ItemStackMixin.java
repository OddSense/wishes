package com.studiobing.wishes.mixin;

import com.studiobing.wishes.Kept;
import com.studiobing.wishes.Rules;
import com.studiobing.wishes.Rule;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/** How fast a player's tools and armor wear out: never, or in a handful of uses. */
@Mixin(ItemStack.class)
public class ItemStackMixin {
    @ModifyVariable(method = "damage(ILnet/minecraft/server/world/ServerWorld;Lnet/minecraft/server/network/ServerPlayerEntity;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private int wishes$wear(int amount, int same, ServerWorld world, ServerPlayerEntity player, Consumer<Item> broke) {
        if (player == null) return amount;
        if (Rules.has(player, "unbreakable")) return 0;
        if (Rules.has(player, "fragile_tools")) return amount * Math.max(1, ((ItemStack) (Object) this).getMaxDamage() / 6);
        return amount;
    }

    /** A tool that breaks because the mod made it fragile is only gone until that wish is. */
    @Inject(method = "onDurabilityChange", at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;decrement(I)V"))
    private void wishes$broke(int damage, ServerPlayerEntity player, Consumer<Item> broke, CallbackInfo ci) {
        Rule fragile = player == null ? null : Rules.rule(player.getUuid(), "fragile_tools", r -> true);
        if (fragile == null) return;
        ItemStack whole = ((ItemStack) (Object) this).copyWithCount(1);
        whole.setDamage(whole.getMaxDamage() / 2);
        Kept.took(player, whole, fragile.wish());
    }
}
