package com.studiobing.wishes.body;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.storage.ReadView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.world.World;

/**
 * A body is taken whole, not as a type name. Snapshotting the entity keeps its equipment —
 * a skeleton's bow, a wither skeleton's sword — and everything else that makes it that
 * particular mob: wool colour, horse markings, villager profession, baby-ness, name tag.
 * Rebuilding from the snapshot is what puts the body back the way you found it.
 */
public final class Snapshot {
    private Snapshot() {}

    public static NbtCompound of(Entity entity) {
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY,
                entity.getEntityWorld().getRegistryManager());
        entity.saveSelfData(view);
        NbtCompound nbt = view.getNbt();
        // Position, motion and identity are re-decided on the way out; only the body matters.
        nbt.remove("UUID");
        nbt.remove("Pos");
        nbt.remove("Motion");
        nbt.remove("Rotation");
        return nbt;
    }

    public static Entity rebuild(NbtCompound nbt, World world) {
        if (nbt == null || nbt.isEmpty()) return null;
        ReadView view = NbtReadView.create(ErrorReporter.EMPTY, world.getRegistryManager(), nbt);
        return EntityType.getEntityFromData(view, world, SpawnReason.MOB_SUMMONED).orElse(null);
    }
}
