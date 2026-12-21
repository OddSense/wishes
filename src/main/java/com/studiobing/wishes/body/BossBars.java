package com.studiobing.wishes.body;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Wearing a boss means being one, bar and all.
 *
 * The bar is shown to the wearer ALONE — it is their own health, not an announcement — and it
 * follows the player's health rather than any mob's, because there is no mob: the stand-in is a
 * picture and the health lives on the player.
 */
public final class BossBars {
    private BossBars() {}

    private record Shown(EntityType<?> body, ServerBossBar bar) {}

    private static final Map<UUID, Shown> shown = new HashMap<>();

    private static boolean isBoss(EntityType<?> body) {
        return body == EntityType.ENDER_DRAGON || body == EntityType.WITHER;
    }

    public static void tick(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        EntityType<?> body = Wearing.typeOf(player);
        Shown current = shown.get(id);

        if (!isBoss(body)) {
            if (current != null) drop(player, current);
            return;
        }
        // Rebuilt when the body changes rather than renamed, so a dragon's pink bar can never be
        // left over a wither.
        if (current != null && current.body() != body) {
            drop(player, current);
            current = null;
        }
        if (current == null) {
            ServerBossBar bar = new ServerBossBar(body.getName(),
                    body == EntityType.WITHER ? BossBar.Color.PURPLE : BossBar.Color.PINK,
                    BossBar.Style.PROGRESS);
            // A wither darkens the sky in vanilla; a dragon does not.
            if (body == EntityType.WITHER) bar.setDarkenSky(true);
            bar.addPlayer(player);
            current = new Shown(body, bar);
            shown.put(id, current);
        }

        float max = player.getMaxHealth();
        current.bar().setPercent(max <= 0.0f ? 0.0f
                : Math.clamp(player.getHealth() / max, 0.0f, 1.0f));
    }

    private static void drop(ServerPlayerEntity player, Shown was) {
        was.bar().removePlayer(player);
        was.bar().clearPlayers();
        shown.remove(player.getUuid());
    }

    public static void forget(ServerPlayerEntity player) {
        Shown was = shown.get(player.getUuid());
        if (was != null) drop(player, was);
    }
}
