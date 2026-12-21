package com.studiobing.wishes.body;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;

/**
 * What the player currently IS. There is no "self" underneath — the body is the whole
 * identity. Current health lives on the player entity, because vanilla already persists that;
 * {@code data} is the mob as it was found, so it can be put back exactly.
 */
public record Body(Identifier type, float maxHealth, float attackDamage, float movementSpeed,
                   float width, float height, float eyeHeight, Identifier hurtSound,
                   NbtCompound data) {

    public static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("type").forGetter(Body::type),
            Codec.FLOAT.fieldOf("max_health").forGetter(Body::maxHealth),
            Codec.FLOAT.fieldOf("attack_damage").forGetter(Body::attackDamage),
            Codec.FLOAT.fieldOf("movement_speed").forGetter(Body::movementSpeed),
            Codec.FLOAT.fieldOf("width").forGetter(Body::width),
            Codec.FLOAT.fieldOf("height").forGetter(Body::height),
            Codec.FLOAT.fieldOf("eye_height").forGetter(Body::eyeHeight),
            Identifier.CODEC.fieldOf("hurt_sound").forGetter(Body::hurtSound),
            NbtCompound.CODEC.fieldOf("data").forGetter(Body::data)
    ).apply(i, Body::new));

    public EntityDimensions dimensions() {
        return EntityDimensions.changing(width, height).withEyeHeight(eyeHeight);
    }
}
