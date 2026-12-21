package com.studiobing.wishes.nested;

import com.studiobing.wishes.Ills;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Its timer never runs inside the mod, so its list would only say "Timer off" all game long. */
@Mixin(targets = "com.studiobing.diseases.client.DiseaseHud", remap = false)
public class DiseaseHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wishes$quiet(DrawContext context, int mouseX, int mouseY, CallbackInfo ci) {
        if (Ills.isOurs("diseases")) ci.cancel();
    }
}
