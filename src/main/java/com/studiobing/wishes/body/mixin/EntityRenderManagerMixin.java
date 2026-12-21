package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.client.BodyMirror;
import com.studiobing.wishes.body.client.ClientBodies;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A player wearing a body is drawn as that body. Swapping the RENDER STATE rather than the
 * renderer means one hook covers every path that draws an entity — world, shadows, whatever
 * else asks for a state — because the renderer is resolved from the state that comes back.
 */
@Mixin(EntityRenderManager.class)
public abstract class EntityRenderManagerMixin {

    @Inject(method = "getAndUpdateRenderState", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void wishbody$wearBody(E entity, float tickDelta,
                                                    CallbackInfoReturnable<EntityRenderState> cir) {
        if (!(entity instanceof PlayerEntity player)) return;
        LivingEntity dummy = ClientBodies.dummyFor(player.getUuid());
        if (dummy == null) return;

        BodyMirror.mirror(player, dummy);
        EntityRenderManager self = (EntityRenderManager) (Object) this;
        cir.setReturnValue(self.getAndUpdateRenderState(dummy, tickDelta));
    }
}
