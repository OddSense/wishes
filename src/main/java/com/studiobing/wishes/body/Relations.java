package com.studiobing.wishes.body;

import com.studiobing.wishes.Rules;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.EntityTypeTags;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * One question drives everything: would a mob of type A attack a mob of type B?
 *
 * Asked one way it silences hostility — a skeleton has no quarrel with a skeleton, so wearing
 * one makes the night quiet. Asked the other way it creates hostility — an iron golem hunts
 * monsters, and a zombie is a monster, so wearing one gets you hunted. Both fall out of the
 * same table, which is why there is only one.
 *
 * A mob not listed here attacks nothing but a bodiless player, so any body hides you from it.
 */
public final class Relations {
    private Relations() {}

    private static final Map<EntityType<?>, Predicate<EntityType<?>>> TARGETS = new HashMap<>();

    private static Predicate<EntityType<?>> only(EntityType<?>... types) {
        Set<EntityType<?>> set = Set.of(types);
        return set::contains;
    }

    private static void put(Predicate<EntityType<?>> targets, EntityType<?>... attackers) {
        for (EntityType<?> attacker : attackers) TARGETS.put(attacker, targets);
    }

    private static boolean isMonster(EntityType<?> type) {
        return type.getSpawnGroup() == SpawnGroup.MONSTER;
    }

    static {
        // Undead that go for villages.
        put(only(EntityType.VILLAGER, EntityType.WANDERING_TRADER, EntityType.IRON_GOLEM,
                        EntityType.SNOW_GOLEM, EntityType.TURTLE),
                EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER);

        // Shooters and biters: they bother players and golems, and leave livestock alone.
        put(only(EntityType.IRON_GOLEM, EntityType.SNOW_GOLEM),
                EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED, EntityType.WITHER_SKELETON,
                EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.WITCH, EntityType.BREEZE);

        put(only(EntityType.ENDERMITE), EntityType.ENDERMAN);
        put(only(EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.AXOLOTL),
                EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN);
        put(only(EntityType.WITHER_SKELETON, EntityType.HOGLIN, EntityType.ZOGLIN),
                EntityType.PIGLIN, EntityType.PIGLIN_BRUTE);
        put(only(EntityType.SLIME, EntityType.MAGMA_CUBE), EntityType.FROG);
        put(only(EntityType.WOLF), EntityType.LLAMA, EntityType.TRADER_LLAMA);
        put(only(EntityType.FOX), EntityType.POLAR_BEAR);
        put(only(EntityType.RABBIT, EntityType.TURTLE), EntityType.CAT);
        put(only(EntityType.CHICKEN, EntityType.TURTLE), EntityType.OCELOT);
        put(only(EntityType.CHICKEN, EntityType.RABBIT, EntityType.TURTLE, EntityType.COD,
                        EntityType.SALMON, EntityType.TROPICAL_FISH),
                EntityType.FOX);
        put(only(EntityType.SHEEP, EntityType.RABBIT, EntityType.FOX, EntityType.ARMADILLO,
                        EntityType.TURTLE, EntityType.SKELETON, EntityType.STRAY,
                        EntityType.BOGGED, EntityType.WITHER_SKELETON),
                EntityType.WOLF);
        put(only(EntityType.COD, EntityType.SALMON, EntityType.TROPICAL_FISH, EntityType.PUFFERFISH,
                        EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.TADPOLE,
                        EntityType.DROWNED, EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN),
                EntityType.AXOLOTL);

        // The raid crowd: villages and everything defending them.
        put(only(EntityType.VILLAGER, EntityType.WANDERING_TRADER, EntityType.IRON_GOLEM,
                        EntityType.SNOW_GOLEM, EntityType.ALLAY),
                EntityType.PILLAGER, EntityType.VINDICATOR, EntityType.EVOKER,
                EntityType.ILLUSIONER, EntityType.VEX, EntityType.RAVAGER);

        // Golems hunt monsters. Iron golems famously leave creepers alone.
        put(type -> isMonster(type) && type != EntityType.CREEPER, EntityType.IRON_GOLEM);
        put(Relations::isMonster, EntityType.SNOW_GOLEM);

        // A wither will kill anything that is not already dead.
        put(type -> !type.isIn(EntityTypeTags.UNDEAD), EntityType.WITHER);

        // A zoglin has no friends except other zoglins, and won't touch a creeper.
        put(type -> type != EntityType.ZOGLIN && type != EntityType.CREEPER, EntityType.ZOGLIN);

        // The warden does not care what you are.
        put(type -> true, EntityType.WARDEN);
    }

    /** Would a mob of type {@code attacker} pick a fight with a mob of type {@code body}? */
    public static boolean attacks(EntityType<?> attacker, EntityType<?> body) {
        if (attacker == null || body == null) return false;
        if (attacker == body) return false;
        Predicate<EntityType<?>> targets = TARGETS.get(attacker);
        return targets != null && targets.test(body);
    }

    /**
     * The live check. A bodiless player is treated normally, and hitting something always
     * earns retaliation no matter what you are wearing — otherwise you could punch a skeleton
     * while wearing a skeleton and it could never fight back.
     */
    public static boolean canAttack(LivingEntity attacker, PlayerEntity player) {
        // In dragon mode a mob body is no place to hide from the dragon.
        if (com.studiobing.wishes.Dragon.exempt(attacker)) return true;
        EntityType<?> body = Wearing.typeOf(player);
        if (body == null || Rules.has(player, "hunted")) return true;
        if (attacker.getAttacker() == player) return true;
        return attacks(attacker.getType(), body);
    }

    /** Whether this mob type hunts anything at all, so we only add a goal where it can matter. */
    public static boolean hunts(EntityType<?> attacker) {
        return TARGETS.containsKey(attacker);
    }

    /** Types whose hostility is driven by a Brain rather than goals — a goal would not take. */
    public static final List<EntityType<?>> BRAIN_DRIVEN = List.of(
            EntityType.PIGLIN, EntityType.PIGLIN_BRUTE, EntityType.HOGLIN, EntityType.ZOGLIN,
            EntityType.WARDEN, EntityType.FROG, EntityType.AXOLOTL, EntityType.ALLAY,
            EntityType.GOAT, EntityType.CAMEL, EntityType.SNIFFER, EntityType.BREEZE);
}
