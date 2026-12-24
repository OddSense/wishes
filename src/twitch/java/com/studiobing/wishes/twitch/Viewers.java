package com.studiobing.wishes.twitch;

import com.mojang.serialization.Codec;
import com.studiobing.wishes.Wishes;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

import java.util.HashMap;
import java.util.Map;

/** How many wishes each viewer has had in this world, so a new world is a new start. Undoing every wish starts over too. */
final class Viewers extends PersistentState {
    private static final Codec<Viewers> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(Viewers::new, v -> v.used);
    /** Borrowed upgrader, like the wishes' own saved data: the game insists on one. */
    private static final PersistentStateType<Viewers> TYPE = new PersistentStateType<>(Wishes.ID + "_twitch", Viewers::new, CODEC, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);

    private final Map<String, Integer> used;

    Viewers() {
        this(Map.of());
    }

    private Viewers(Map<String, Integer> used) {
        this.used = new HashMap<>(used);
    }

    static Viewers of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    private static String key(Twitch.Said said) {
        return said.channel() + "/" + said.viewer();
    }

    /** Whether this viewer has a wish left. Below zero is infinite. */
    boolean mayWish(Twitch.Said said, int each) {
        return each < 0 || used.getOrDefault(key(said), 0) < each;
    }

    void used(Twitch.Said said) {
        used.merge(key(said), 1, Integer::sum);
        markDirty();
    }

    void clear() {
        used.clear();
        markDirty();
    }
}
