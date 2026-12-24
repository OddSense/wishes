package com.studiobing.wishes;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Mobs that changed: turned into something else, grown, turned angry, or taken over another mob's job. Animals have
 * no way to attack in the normal game, so the mod steers them itself: walk to a player, then bite or blow up.
 */
public final class Mobs {
    /** What 0.5.0 put on the mobs players were hidden in. A few may be left in older worlds. */
    private static final String OLD = "wishes_disguise";
    /** Mobs about to blow up, and when. */
    private static final Map<UUID, Integer> FUSES = new HashMap<>();
    private static final Map<UUID, Integer> BITES = new HashMap<>();
    private static final Set<UUID> CHECK = new HashSet<>();

    private Mobs() {}

    public static void forget() {
        FUSES.clear();
        BITES.clear();
        CHECK.clear();
    }

    /** A mob appeared. It's looked at next tick, since swapping it while the game is still adding it goes wrong. */
    public static void appeared(Entity e) {
        if (e instanceof MobEntity) CHECK.add(e.getUuid());
    }

    public static void recheckAll(MinecraftServer server) {
        for (ServerWorld w : server.getWorlds()) for (Entity e : w.iterateEntities()) appeared(e);
    }

    public static void tick(MinecraftServer server) {
        if (!CHECK.isEmpty()) {
            Set<UUID> check = Set.copyOf(CHECK);
            CHECK.clear();
            for (ServerWorld w : server.getWorlds()) for (UUID id : check) if (w.getEntity(id) instanceof MobEntity m && m.isAlive()) change(w, m);
        }
        if (server.getTicks() % 5 == 0) {
            Set<UUID> done = new HashSet<>();
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (!p.isAlive() || p.isSpectator()) continue;
                for (MobEntity m : p.getEntityWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(32, 16, 32), LivingEntity::isAlive)) {
                    if (done.add(m.getUuid())) steer(p.getEntityWorld(), m, server.getTicks());
                }
            }
        }
    }

    /** Turns a mob into what it should be now. */
    private static void change(ServerWorld world, MobEntity m) {
        if (m.getCommandTags().contains(OLD)) {
            m.discard();
            return;
        }
        if (m instanceof EnderDragonEntity d) undoDragonMode(d);
        if (Kept.turnBack(world, m)) return;
        // Called up by a wish that has been taken back. A named or tamed one has become somebody's.
        int from = Happenings.madeBy(m);
        if (from > 0 && !Rules.live(from) && !m.hasCustomName() && !(m instanceof net.minecraft.entity.passive.TameableEntity t && t.isTamed())) {
            m.discard();
            return;
        }
        Rule swap = Rules.mob(m, "mob_becomes");
        if (swap != null && !swap.thing().equals("all") && !Kept.isSwapped(m)) {  // once only, or "pigs become foxes" and "foxes become pigs" would swap forever
            Entity now = Things.type(swap.into()).create(world, SpawnReason.CONVERSION);
            if (now != null) {
                now.refreshPositionAndAngles(m.getX(), m.getY(), m.getZ(), m.getYaw(), m.getPitch());
                Kept.swapped(m, now, swap.wish());
                if (m.hasCustomName()) now.setCustomName(m.getCustomName());
                if (now instanceof MobEntity n) n.initialize(world, world.getLocalDifficulty(m.getBlockPos()), SpawnReason.CONVERSION, null);
                m.discard();
                world.spawnEntity(now);
                return;
            }
        }
        Rule block = Rules.mob(m, "mob_block");
        if (block != null) {
            var pos = m.getBlockPos();
            var id = net.minecraft.util.Identifier.ofVanilla(block.into());
            var blocks = net.minecraft.registry.Registries.BLOCK;
            Kept.remove(world, m, block.wish());
            if (blocks.containsId(id)) {
                if (world.getBlockState(pos).isReplaceable()) Kept.change(world, pos, blocks.get(id).getDefaultState(), block.wish(), 2 | 16);
            } else {
                var item = new net.minecraft.entity.ItemEntity(world, m.getX(), m.getY(), m.getZ(), new ItemStack(Things.get(block.into())));
                Happenings.mark(item, block.wish());
                world.spawnEntity(item);
            }
            return;
        }
        Rule gone = Rules.mob(m, "mob_gone"), hidden = Rules.mob(m, "mob_invisible");
        // "Nobody will ever see one again" is a price instead of the wish: then they're still there.
        if (gone != null && (hidden == null || Rules.base(hidden.wish()) != Rules.base(gone.wish()))) {
            Kept.remove(world, m, gone.wish());
            return;
        }
        // Dying the normal way, so beating the dragon like this still counts. The ones the mod brings itself stay.
        if (from <= 0 && Rules.mob(m, "mob_slain") != null) {
            if (m instanceof EnderDragonEntity) m.setHealth(0);
            else m.kill(world);
            return;
        }
        double size = 1, speed = 1, health = 1;
        String id = net.minecraft.registry.Registries.ENTITY_TYPE.getId(m.getType()).getPath();
        for (Rule r : Rules.rules("mob_size")) if (r.thing().equals(id) || r.thing().equals("all")) size *= r.amount();
        for (Rule r : Rules.rules("mob_speed")) if (r.thing().equals(id) || r.thing().equals("all")) speed *= r.amount();
        for (Rule r : Rules.rules("mob_health")) if (r.thing().equals(id) || r.thing().equals("all")) health *= r.amount();
        flag(m, "mob_baby", () -> m.setBaby(true), () -> m.setBaby(false));
        flag(m, "mob_grown", () -> m.setBaby(false), () -> { });
        flag(m, "mob_glows", () -> m.setGlowing(true), () -> m.setGlowing(false));
        flag(m, "mob_silent", () -> m.setSilent(true), () -> m.setSilent(false));
        flag(m, "mob_frozen", () -> m.setAiDisabled(true), () -> m.setAiDisabled(false));
        flag(m, "mob_flipped", () -> { if (!m.hasCustomName()) m.setCustomName(net.minecraft.text.Text.literal("Dinnerbone")); }, () -> { if (m.hasCustomName() && m.getCustomName().getString().equals("Dinnerbone")) m.setCustomName(null); });
        color(m);
        // There's no such thing as a baby creeper, so it's a small one.
        if (Rules.mob(m, "mob_baby") != null && !m.isBaby()) size *= 0.5;
        Traits.set(m, EntityAttributes.SCALE, "mob_size", Math.max(0.0625, Math.min(size, 16)));
        Attributes.apply(m, Rules.rules("mob_attribute").stream().filter(r -> r.thing().equals(id) || r.thing().equals("all")).toList(), true);
        Map<String, Integer> effects = new java.util.LinkedHashMap<>();
        for (Rule r : Rules.rules("mob_effect")) if (r.thing().equals(id) || r.thing().equals("all")) effects.put(r.into(), (int) r.amount());
        Effects.apply(m, effects);
        Traits.set(m, EntityAttributes.MOVEMENT_SPEED, "mob_speed", speed);
        float was = m.getMaxHealth();
        Traits.set(m, EntityAttributes.MAX_HEALTH, "mob_health", health);
        if (m.getMaxHealth() > was) m.setHealth(m.getHealth() + m.getMaxHealth() - was);
        else if (m.getHealth() > m.getMaxHealth()) m.setHealth(m.getMaxHealth());
        if (Rules.mob(m, "mob_invisible") != null) {
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, StatusEffectInstance.INFINITE, 0, true, false, false));
        } else if (m.hasStatusEffect(StatusEffects.INVISIBILITY) && m.getStatusEffect(StatusEffects.INVISIBILITY).isInfinite()) {
            m.removeStatusEffect(StatusEffects.INVISIBILITY);
        }
    }

    /** What 0.13.0's dragon mode left on a dragon: more health, another size, invisible. */
    private static void undoDragonMode(EnderDragonEntity d) {
        float was = d.getMaxHealth();
        Traits.set(d, EntityAttributes.MAX_HEALTH, "dragon_health", 1);
        Traits.set(d, EntityAttributes.SCALE, "dragon_size", 1);
        if (d.getMaxHealth() != was && was > 0) d.setHealth(Math.max(1, d.getHealth() * d.getMaxHealth() / was));
        if (d.removeCommandTag("wishes_dragon_hidden")) d.setInvisible(false);
    }

    /** Changes something that stays with the mob, and changes it back once the wish is over. */
    private static void flag(MobEntity m, String act, Runnable on, Runnable off) {
        String tag = "wishes_" + act;
        boolean want = Rules.mob(m, act) != null;
        if (want == m.getCommandTags().contains(tag)) return;
        if (want) {
            on.run();
            m.addCommandTag(tag);
        } else {
            off.run();
            m.removeCommandTag(tag);
        }
    }

    private static final String COLOR = "wishes_color_";

    private static void color(MobEntity m) {
        if (!(m instanceof net.minecraft.entity.passive.SheepEntity) && !(m instanceof net.minecraft.entity.mob.ShulkerEntity)) return;
        List<Rule> rules = Rules.rules("mob_color").stream().filter(r -> r.thing().equals(Traits.kind(m))).toList();
        String was = m.getCommandTags().stream().filter(t -> t.startsWith(COLOR)).findFirst().orElse(null);
        if (rules.isEmpty()) {
            if (was == null) return;
            m.removeCommandTag(was);
            paint(m, net.minecraft.util.DyeColor.byId(was.substring(COLOR.length()), null));
            return;
        }
        net.minecraft.util.DyeColor now = m instanceof net.minecraft.entity.passive.SheepEntity s ? s.getColor() : ((net.minecraft.entity.mob.ShulkerEntity) m).getColor();
        if (was == null) m.addCommandTag(COLOR + (now == null ? "none" : now.getId()));
        String into = rules.getLast().into();
        var all = net.minecraft.util.DyeColor.values();
        paint(m, into.equals("rainbow") ? all[Math.floorMod(m.getUuid().hashCode(), all.length)] : net.minecraft.util.DyeColor.byId(into, null));
    }

    private static void paint(MobEntity m, net.minecraft.util.DyeColor color) {
        if (m instanceof net.minecraft.entity.passive.SheepEntity s && color != null) s.setColor(color);
        if (m instanceof net.minecraft.entity.mob.ShulkerEntity s) ((com.studiobing.wishes.mixin.ShulkerInvoker) s).wishes$setColor(java.util.Optional.ofNullable(color));
    }

    /** What every one of these leaves behind when it dies, on top of what it always does. */
    static void died(ServerWorld world, MobEntity m) {
        for (Rule r : Rules.rules("mob_drops")) if (r.thing().equals("all") || r.thing().equals(Traits.kind(m))) pile(world, m, r);
    }

    private static void pile(ServerWorld world, MobEntity m, Rule r) {
        ItemStack one = new ItemStack(Things.get(r.into()));
        for (int left = (int) r.amount(); left > 0; left -= one.getMaxCount()) m.dropStack(world, one.copyWithCount(Math.min(left, one.getMaxCount())));
    }

    private static void steer(ServerWorld world, MobEntity m, int now) {
        // Babies grow up, unless somebody wished they didn't.
        if (Rules.mob(m, "mob_baby") != null && m instanceof net.minecraft.entity.passive.PassiveEntity && !m.isBaby()) m.setBaby(true);
        if (Rules.mob(m, "mob_burns") != null) m.setOnFireFor(3);
        if (m instanceof net.minecraft.entity.passive.ChickenEntity c && !c.isBaby()) {
            double eggs = 1;
            for (Rule r : Rules.rules("mob_eggs")) if (r.thing().equals("chicken") || r.thing().equals("all")) eggs *= r.amount();
            if (eggs != 1) c.eggLayTime = (int) Math.max(1, c.eggLayTime - 5 * (eggs - 1));
        }
        Rule lays = Rules.mob(m, "mob_lays");
        if (lays != null) {
            // Chickens keep their own time. Everybody else just starts.
            boolean due = m instanceof net.minecraft.entity.passive.ChickenEntity c ? c.eggLayTime <= 6 : m.getRandom().nextInt(600) == 0;
            if (due) {
                if (m instanceof net.minecraft.entity.passive.ChickenEntity c) c.eggLayTime = 6000 + m.getRandom().nextInt(6000);
                pile(world, m, lays);
                world.playSound(null, m.getBlockPos(), SoundEvents.ENTITY_CHICKEN_EGG, SoundCategory.NEUTRAL, 1, 1);
            }
        }
        Rule job = Rules.mob(m, "mob_acts_like");
        Rule bomb = Rules.mob(m, "mob_explodes") != null ? Rules.mob(m, "mob_explodes") : job != null && job.into().equals("creeper") ? job : null;
        boolean boom = bomb != null;
        boolean bites = job != null && !boom;
        Rule angry = Rules.mob(m, "mob_hostile"), thief = Rules.mob(m, "mob_steals");
        ServerPlayerEntity near = nearest(world, m, p -> !friendly(m, p) && !p.isCreative());
        if (Rules.mob(m, "mob_sunproof") != null && m.isOnFire() && Traits.inSun(m)) m.extinguish();
        if (m instanceof Monster) {
            ServerPlayerEntity prey = nearest(world, m, p -> !p.isCreative() && !friendly(m, p) && (Rules.has(p, "hunted") || covets(p)));
            if (prey != null && m.getTarget() != prey) m.setTarget(prey);
            if (m.getTarget() instanceof ServerPlayerEntity t && friendly(m, t)) m.setTarget(null);
        }
        if (near != null) {
            double reach = 1.4 + m.getWidth() / 2 + near.getWidth() / 2, far = m.distanceTo(near);
            if (boom) {
                Integer fuse = FUSES.get(m.getUuid());
                if (fuse != null && now >= fuse) {
                    FUSES.remove(m.getUuid());
                    if (far < 6) {
                        Happenings.boom(world, m, 3, bomb.wish());
                        m.discard();
                        return;
                    }
                } else if (fuse == null && far < 3 + m.getWidth() / 2) {
                    FUSES.put(m.getUuid(), now + 30);
                    world.playSound(null, m.getBlockPos(), SoundEvents.ENTITY_CREEPER_PRIMED, SoundCategory.HOSTILE, 1, 0.5F);
                }
                if (far < 16) m.getNavigation().startMovingTo(near, 1.5);
            }
            if (bites || angry != null) {
                ServerPlayerEntity prey = angry == null ? near : nearest(world, m, p -> angry.hits(p.getUuid()) && !p.isCreative());
                if (prey != null && m.distanceTo(prey) < 20) {
                    m.getNavigation().startMovingTo(prey, 1.6);
                    if (m.distanceTo(prey) < reach && now >= BITES.getOrDefault(m.getUuid(), 0)) {
                        BITES.put(m.getUuid(), now + 20);
                        m.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                        m.playAmbientSound();
                        prey.damage(world, world.getDamageSources().mobAttack(m), 3);
                    }
                }
            }
            if (thief != null && far < 14) {
                m.getNavigation().startMovingTo(near, 1.5);
                if (far < reach && now >= BITES.getOrDefault(m.getUuid(), 0) && m.getMainHandStack().isEmpty()) {
                    ItemStack held = near.getInventory().getSelectedStack();
                    if (!held.isEmpty()) {
                        m.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, held.split(held.getCount()));
                        m.setEquipmentDropChance(net.minecraft.entity.EquipmentSlot.MAINHAND, 2);
                        m.setPersistent();
                        world.playSound(null, m.getBlockPos(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.NEUTRAL, 1, 1);
                    }
                    BITES.put(m.getUuid(), now + 60);
                }
            }
        }
        for (Rule r : Rules.rules("mob_follows")) {
            if (!r.thing().equals(net.minecraft.registry.Registries.ENTITY_TYPE.getId(m.getType()).getPath())) continue;
            ServerPlayerEntity to = nearest(world, m, p -> r.hits(p.getUuid()));
            if (to != null && m.distanceTo(to) > 2 + m.getWidth()) m.getNavigation().startMovingTo(to, 1.3);
        }
    }

    private static boolean covets(ServerPlayerEntity p) {
        for (Rule r : Rules.rules("coveted")) {
            if (!r.hits(p.getUuid())) continue;
            for (int i = 0; i < p.getInventory().size(); i++) if (Traits.id(p.getInventory().getStack(i)).equals(r.thing())) return true;
        }
        return false;
    }

    /** Whether this mob promised to leave this player alone. */
    public static boolean friendly(Entity mob, Entity player) {
        String id = net.minecraft.registry.Registries.ENTITY_TYPE.getId(mob.getType()).getPath();
        return Rules.rule(player.getUuid(), "mobs_ignore", r -> r.thing().equals("all") || r.thing().equals(id)) != null;
    }

    private static ServerPlayerEntity nearest(ServerWorld world, Entity m, java.util.function.Predicate<ServerPlayerEntity> ok) {
        ServerPlayerEntity best = null;
        double d = 40 * 40;
        for (ServerPlayerEntity p : world.getPlayers()) {
            double at = p.squaredDistanceTo(m);
            if (at < d && p.isAlive() && !p.isSpectator() && ok.test(p)) {
                d = at;
                best = p;
            }
        }
        return best;
    }

    /** Stops a mob that can't die at its last bit of health. The dragon has a death of its own, so it's caught before the hit. */
    public static boolean survives(LivingEntity e, float amount) {
        if (Rules.rules("mob_immortal").isEmpty() || !(e instanceof MobEntity) || Rules.mob(e, "mob_immortal") == null) return false;
        return !(e instanceof EnderDragonEntity) || e.getHealth() - amount <= 1;
    }
}
