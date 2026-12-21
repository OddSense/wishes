package com.studiobing.wishes.body.mixin;

import net.minecraft.entity.ai.goal.GoalSelector;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Goals are added to a mob after it exists, and the selector is protected. */
@Mixin(MobEntity.class)
public interface MobEntityAccessor {
    @Accessor("targetSelector") GoalSelector wishbody$targetSelector();
    @Accessor("goalSelector") GoalSelector wishbody$goalSelector();
}
