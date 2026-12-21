package com.studiobing.wishes.body.mixin;

import com.studiobing.wishes.body.Wearing;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.boss.dragon.EnderDragonFight;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * One dragon bar, not two.
 *
 * In the End the fight keeps a boss bar of its own and hands it to everyone in the dimension, so
 * a player wearing a dragon got that one AND the one BossBars gives them for their own health.
 * The fight's is dropped for those players; ours stays, because ours is the one that is actually
 * about them.
 *
 * Done at the TAIL of updatePlayers — the method that adds and removes the fight's viewers — so
 * the removal lands after the add that would otherwise put them straight back.
 */
@Mixin(EnderDragonFight.class)
public abstract class DragonBarMixin {

    @Shadow @Final private ServerBossBar bossBar;

    @Inject(method = "updatePlayers", at = @At("TAIL"))
    private void wishbody$oneBarOnly(CallbackInfo ci) {
        for (ServerPlayerEntity viewer : java.util.List.copyOf(bossBar.getPlayers())) {
            if (Wearing.typeOf(viewer) == EntityType.ENDER_DRAGON) bossBar.removePlayer(viewer);
        }
    }
}
