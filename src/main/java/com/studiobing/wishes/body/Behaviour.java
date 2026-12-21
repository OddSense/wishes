package com.studiobing.wishes.body;

import com.studiobing.wishes.body.mixin.MobEntityAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.FleeEntityGoal;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Suppressing hostility only needs a veto, but CREATING it needs the mob to go looking. An
 * iron golem's target goal hunts monsters, and you are not one — you only look like one — so
 * it never considers you. This bolts on a goal that does, gated by the same table.
 */
public final class Behaviour {
    private Behaviour() {}

    private static final float FLEE_RANGE = 12.0f;
    private static final double WALK = 1.0;
    private static final double RUN = 1.35;

    private static final int BRAIN_SCAN_RADIUS = 20;

    /**
     * Brain-driven mobs never see the goal we bolt on — piglins, hoglins, wardens and the rest
     * decide who to fight from a MEMORY, not a goal list. So for those the memory is written
     * directly: given, when the body you wear is prey to them, and taken away when it is not.
     *
     * This is the other half of Relations. Suppression already worked on them, because that runs
     * through TargetPredicate; only newly EARNED hostility was missing.
     */
    public static void hunt(ServerPlayerEntity player) {
        EntityType<?> body = Wearing.typeOf(player);
        if (body == null) return;
        ServerWorld world = player.getEntityWorld();
        Box near = player.getBoundingBox().expand(BRAIN_SCAN_RADIUS);

        for (Entity entity : world.getOtherEntities(player, near, e -> e instanceof MobEntity)) {
            MobEntity mob = (MobEntity) entity;
            if (!Relations.BRAIN_DRIVEN.contains(mob.getType())) continue;

            Brain<?> brain = mob.getBrain();
            if (!brain.hasMemoryModule(MemoryModuleType.ATTACK_TARGET)) continue;

            if (Relations.attacks(mob.getType(), body)) {
                if (mob.canSee(player)) {
                    brain.remember(MemoryModuleType.ATTACK_TARGET, player);
                }
            } else if (brain.getOptionalRegisteredMemory(MemoryModuleType.ATTACK_TARGET)
                    .filter(target -> target == player).isPresent()) {
                brain.forget(MemoryModuleType.ATTACK_TARGET);
            }
        }
    }

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof MobEntity mob)) return;
            if (!Relations.hunts(mob.getType())) return;
            // Brain-driven mobs ignore the goal system for targeting; adding one does nothing.
            if (Relations.BRAIN_DRIVEN.contains(mob.getType())) return;

            ((MobEntityAccessor) mob).wishbody$targetSelector().add(3,
                    new ActiveTargetGoal<>(mob, PlayerEntity.class, 10, true, false,
                            (candidate, serverWorld) -> candidate instanceof PlayerEntity player
                                    && Relations.attacks(mob.getType(), Wearing.typeOf(player))) {
                        @Override
                        public boolean canStart() {
                            return Bodies.anyone() && super.canStart();
                        }
                    });
        });

        // Prey runs. Same table read the other way round: a sheep flees you because a WOLF
        // eats sheep, so wearing a wolf is what sends it running.
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof PathAwareEntity prey)) return;
            if (prey.getType().getSpawnGroup() == SpawnGroup.MONSTER) return;

            ((MobEntityAccessor) prey).wishbody$goalSelector().add(3,
                    new FleeEntityGoal<>(prey, PlayerEntity.class, FLEE_RANGE, WALK, RUN,
                            candidate -> candidate instanceof PlayerEntity player
                                    && Relations.attacks(Wearing.typeOf(player), prey.getType())) {
                        @Override
                        public boolean canStart() {
                            return Bodies.anyone() && super.canStart();
                        }
                    });
        });
    }
}
