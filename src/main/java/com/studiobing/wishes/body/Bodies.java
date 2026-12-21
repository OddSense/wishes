package com.studiobing.wishes.body;

import com.studiobing.wishes.Wishes;
import com.studiobing.wishes.Rules;
import com.studiobing.wishes.Rule;
import com.studiobing.wishes.Things;
import com.studiobing.wishes.body.mixin.LivingEntityInvoker;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Being a mob, the way No Self does it: its look, size, health, speed and everything it can and can't do. What No Self
 * builds around that (jumping from body to body, abilities, bodies that wear out and never heal) stays out. Here a
 * player is one mob for as long as the wish lasts, through death and all.
 */
public final class Bodies {
    private static final Identifier HEALTH = Wishes.id("body_health");

    public static final AttachmentType<Body> BODY = AttachmentRegistry.<Body>builder().persistent(Body.CODEC).buildAndRegister(Wishes.id("body"));
    /** What was wished for. The body itself can turn into something else: a piglin in the overworld doesn't stay one. */
    private static final AttachmentType<String> WISHED = AttachmentRegistry.<String>builder().persistent(com.mojang.serialization.Codec.STRING).buildAndRegister(Wishes.id("body_wished"));
    /** Everyone who is something right now, so the mobs around players don't have to look for them all the time. */
    private static final Set<UUID> WEARING = new HashSet<>();

    private Bodies() {}

    public static void register() {
        Net.register();
        Behaviour.register();
        Drawbacks.register();
        Traits.register();
        // A slime doesn't die when it's killed, it bursts: the player goes on as one of the smaller ones.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> !(entity instanceof ServerPlayerEntity p) || !burst(p));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Body body = get(handler.getPlayer());
            if (body == null) return;
            applyMaxHealth(handler.getPlayer(), body.maxHealth());
            refreshShape(handler.getPlayer());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            WEARING.remove(handler.getPlayer().getUuid());
            Traits.forget(handler.getPlayer());
            BossBars.forget(handler.getPlayer());
        });
    }

    public static void forget() {
        WEARING.clear();
    }

    public static boolean anyone() {
        return !WEARING.isEmpty();
    }

    public static Body get(ServerPlayerEntity player) {
        return player.getAttachedOrElse(BODY, null);
    }

    /** Every tick: everyone is what the wishes in force say they are. */
    public static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            List<Rule> rules = Rules.rules("disguise").stream().filter(r -> r.hits(p.getUuid())).toList();
            Rule rule = rules.isEmpty() ? null : rules.getLast();
            String wanted = rule == null ? null : rule.wish() + ":" + rule.thing(), is = p.getAttachedOrElse(WISHED, null);
            if (wanted == null ? is != null : !wanted.equals(is) && p.isAlive()) {
                if (wanted == null) leave(p);
                else become(p, rule, wanted);
            }
            Body body = get(p);
            if (body == null) {
                if (WEARING.remove(p.getUuid())) leave(p);
                continue;
            }
            WEARING.add(p.getUuid());
            if (p.isSpectator()) continue;
            Passives.tick(p);
            Traits.tick(p);
            Traits.breezeLeap(p);
            BossBars.tick(p);
            if (server.getTicks() % 20 == 0) Behaviour.hunt(p);
        }
    }

    private static void become(ServerPlayerEntity p, Rule rule, String wanted) {
        Entity made = Things.type(rule.thing()).create(p.getEntityWorld(), SpawnReason.EVENT);
        p.setAttached(WISHED, wanted);
        if (!(made instanceof LivingEntity mob)) return;
        // Made in thin air a slime is always the smallest one, with half a heart.
        if (mob instanceof SlimeEntity s) s.setSize(4, true);
        if (rule.into().equals("baby") && mob instanceof MobEntity m) m.setBaby(true);
        BossBars.forget(p);
        enter(p, mob);
    }

    /** Back to being a person. */
    private static void leave(ServerPlayerEntity p) {
        p.removeAttached(WISHED);
        p.removeAttached(BODY);
        WEARING.remove(p.getUuid());
        EntityAttributeInstance health = p.getAttributeInstance(EntityAttributes.MAX_HEALTH);
        if (health != null) health.removeModifier(HEALTH);
        Passives.end(p);
        Traits.tick(p);
        Traits.forget(p);
        BossBars.forget(p);
        refreshShape(p);
        Net.syncBody(p, null);
    }

    public static Body of(LivingEntity mob) {
        var dims = mob.getDimensions(mob.getPose());
        // Passive mobs have no attack attribute at all; those bodies punch for nothing.
        var attack = mob.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE);
        var speed = mob.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED);
        return new Body(Registries.ENTITY_TYPE.getId(mob.getType()), mob.getMaxHealth(), attack == null ? 0 : (float) attack.getValue(), speed == null ? 0 : (float) speed.getValue(),
                dims.width(), dims.height(), dims.eyeHeight(), hurtSoundOf(mob), Snapshot.of(mob));
    }

    private static void enter(ServerPlayerEntity player, LivingEntity mob) {
        setBody(player, of(mob));
        player.setHealth(player.getMaxHealth());
        mob.discard();
    }

    /** Asked once, while the mob still exists: a hurt sound can't be found from a type alone. */
    private static Identifier hurtSoundOf(LivingEntity target) {
        var sound = ((LivingEntityInvoker) target).wishbody$getHurtSound(target.getEntityWorld().getDamageSources().generic());
        Identifier id = sound == null ? null : Registries.SOUND_EVENT.getId(sound);
        return id == null ? Registries.SOUND_EVENT.getId(SoundEvents.ENTITY_PLAYER_HURT) : id;
    }

    /** Apply a body's max health to the player and tell everyone. */
    public static void setBody(ServerPlayerEntity player, Body body) {
        player.setAttached(BODY, body);
        applyMaxHealth(player, body.maxHealth());
        refreshShape(player);
        Net.syncBody(player, body);
    }

    /** The game writes a slime's size as one less than it is and adds it back when reading. */
    public static int slimeSize(Body body) {
        return body == null ? 0 : body.data().getInt("Size", 0) + 1;
    }

    /**
     * What a slime does when it's killed: it comes apart into two to four children of half its size. The player goes on
     * as one of them, and the others are ordinary slimes in the world.
     */
    private static boolean burst(ServerPlayerEntity player) {
        Body body = get(player);
        if (body == null || player.getEntityWorld().getServer() == null) return false;
        EntityType<?> kind = Registries.ENTITY_TYPE.get(body.type());
        if (kind != EntityType.SLIME && kind != EntityType.MAGMA_CUBE) return false;
        int size = slimeSize(body);
        if (size <= 1) return false;
        ServerWorld world = player.getEntityWorld();
        var random = player.getRandom();
        int count = 2 + random.nextInt(3);
        float apart = body.width() / 2;
        for (int i = 0; i < count; i++) {
            if (!(kind.create(world, SpawnReason.TRIGGERED) instanceof SlimeEntity child)) continue;
            child.setSize(size / 2, true);
            child.refreshPositionAndAngles(player.getX() + (i % 2 - 0.5F) * apart, player.getY() + 0.5, player.getZ() + (i / 2 - 0.5F) * apart, random.nextFloat() * 360, 0);
            if (i == 0) enter(player, child);
            else world.spawnEntity(child);
        }
        world.playSound(null, player.getX(), player.getY(), player.getZ(), kind == EntityType.MAGMA_CUBE ? SoundEvents.ENTITY_MAGMA_CUBE_SQUISH : SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.PLAYERS, 1, 1);
        Push.set(player, new Vec3d((random.nextDouble() - 0.5) * 0.4, 0.42, (random.nextDouble() - 0.5) * 0.4));
        return true;
    }

    /** Turn the worn body into something else in place, keeping the health it had. */
    public static void convertTo(ServerPlayerEntity player, EntityType<?> into) {
        if (!(into.create(player.getEntityWorld(), SpawnReason.CONVERSION) instanceof LivingEntity mob)) return;
        float health = player.getHealth();
        setBody(player, of(mob));
        player.setHealth(Math.min(health, player.getMaxHealth()));
    }

    /** What this player says when they talk, or null. */
    public static MobEntity voice(ServerPlayerEntity p) {
        Body body = get(p);
        if (body == null || !(Registries.ENTITY_TYPE.get(body.type()).create(p.getEntityWorld(), SpawnReason.EVENT) instanceof MobEntity m)) return null;
        m.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), 0, 0);
        return m;
    }

    /** An entity keeps its size and eye height in fields, so changing the body alone changes nothing until this runs. */
    public static void refreshShape(Entity entity) {
        entity.calculateDimensions();
    }

    private static void applyMaxHealth(ServerPlayerEntity player, float maxHealth) {
        EntityAttributeInstance attr = player.getAttributeInstance(EntityAttributes.MAX_HEALTH);
        if (attr == null) return;
        attr.removeModifier(HEALTH);
        attr.addPersistentModifier(new EntityAttributeModifier(HEALTH, maxHealth - attr.getBaseValue(), EntityAttributeModifier.Operation.ADD_VALUE));
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }
}
