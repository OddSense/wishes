package com.studiobing.wishes;

import com.studiobing.wishes.body.Bodies;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Anyone who says "I wish" in chat gets it (in the Twitch version, anyone in the stream's chat). Everything is decided on the host's side. Friends need the mod too: the
 * diseases, disabilities and phobias inside it bring things of their own that a normal game can't show.
 */
public final class Wishes implements ModInitializer {
    public static final String ID = "wishes";
    public static final Logger LOG = LoggerFactory.getLogger("Wishes");
    /** How long the mod rests between two wishes of one player, in milliseconds: with one tick a second, 100 ticks are forever. */
    private static final long REST = 2000;

    private record Later(int at, Runnable what) {}

    private static final List<Later> LATER = new ArrayList<>();
    private static final Map<UUID, Long> RESTED = new HashMap<>();
    /** Where players died, for the ones who have to wake up there again. */
    private static final Map<UUID, GlobalPos> GRAVES = new HashMap<>();
    private static int now;
    private static boolean sharing;

    public static Identifier id(String path) {
        return Identifier.of(ID, path);
    }

    /** False in the Twitch version: there only the chat on the stream makes wishes. */
    public static boolean playersWish = true;
    /** Things to clear when every wish is undone, like how many wishes each viewer has used. */
    public static final List<java.util.function.Consumer<MinecraftServer>> RESETS = new ArrayList<>();

    /** Whether a player made a wish a moment ago, so one that was also heard isn't made twice. */
    static boolean resting(ServerPlayerEntity p) {
        return RESTED.getOrDefault(p.getUuid(), 0L) > System.currentTimeMillis();
    }

    /** Runs something on the server thread in this many ticks. */
    public static void later(int ticks, Runnable what) {
        LATER.add(new Later(now + ticks, what));
    }

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> WishCommand.register(dispatcher));
        Kept.init();
        Area.init();
        Effects.init();
        Attributes.init();
        Ills.init();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register(Kept::loaded);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> Kept.unloaded(chunk));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Rules.load(server);
            Ills.quiet(server);
            Brain.wake();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Mobs.forget();
            Traits.forget();
            Bodies.forget();
            Area.forget();
            Structures.forget();
            Owed.forget();
            LATER.clear();
            RESTED.clear();
            GRAVES.clear();
            Rules.unload();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Kept.forget());
        ServerTickEvents.END_SERVER_TICK.register(Wishes::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            // Villagers of a wished-up village belong to that wish.
            if (Structures.placing() > 0 && entity instanceof MobEntity && Happenings.madeBy(entity) == 0) Happenings.mark(entity, Structures.placing());
            Mobs.appeared(entity);
            Owed.appeared(entity);
        });

        // --- Listening ---
        // Spoken wishes come in through Voice, which only the normal version has.
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
            String text = message.getContent().getString();
            boolean muted = Rules.has(sender, "muted");
            // A muted player can still wish. The mod hears everything.
            if (muted) heard(sender, text);
            return !muted;
        });
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> heard(sender, message.getContent().getString()));

        // --- Things players do ---
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> {
            if (!(player instanceof ServerPlayerEntity p)) return;
            Happenings.fire("mine", p, null, net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).getPath());
            Infest.mined(p, pos, state);
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayerEntity p)) return ActionResult.PASS;
            if (entity instanceof PlayerEntity && Rules.has(p, "no_pvp")) return ActionResult.FAIL;
            Happenings.fire("attack", p, null, null);
            return ActionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayerEntity p) || p.isSpectator()) return ActionResult.PASS;
            var state = world.getBlockState(hit.getBlockPos());
            boolean opens = world.getBlockEntity(hit.getBlockPos()) instanceof NamedScreenHandlerFactory || state.createScreenHandlerFactory(world, hit.getBlockPos()) != null;
            if (opens && !p.isSneaking()) {
                if (Rules.has(p, "no_containers")) return ActionResult.FAIL;
                Happenings.fire("open", p, null, null);
            }
            boolean handled = opens || state.isIn(net.minecraft.registry.tag.BlockTags.DOORS) || state.isIn(net.minecraft.registry.tag.BlockTags.TRAPDOORS) || state.isIn(net.minecraft.registry.tag.BlockTags.FENCE_GATES)
                    || state.isIn(net.minecraft.registry.tag.BlockTags.BUTTONS) || state.isIn(net.minecraft.registry.tag.BlockTags.BEDS) || state.isOf(net.minecraft.block.Blocks.LEVER);
            if (handled && Rules.has(p, "breaks_used") && state.getHardness(world, hit.getBlockPos()) >= 0) {
                world.breakBlock(hit.getBlockPos(), true, p);
                return ActionResult.SUCCESS;
            }
            return ActionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack s = player.getStackInHand(hand);
            if (world.isClient() || !s.contains(DataComponentTypes.FOOD)) return ActionResult.PASS;
            if (Rules.has(player, "cant_eat")) return ActionResult.FAIL;
            Rule only = Rules.rule(player.getUuid(), "only_eat", r -> true);
            return only != null && !Traits.id(s).equals(only.thing()) ? ActionResult.FAIL : ActionResult.PASS;
        });
        EntitySleepEvents.ALLOW_SLEEPING.register((player, pos) -> Rules.has(player, "no_sleep") ? new PlayerEntity.SleepFailureReason(Text.literal("Can't sleep")) : null);
        EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayerEntity p) later(1, () -> Happenings.fire("sleep", p, null, null));
        });
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, killer, killed, source) -> {
            if (killer instanceof ServerPlayerEntity p) Happenings.fire("kill", p, killed, net.minecraft.registry.Registries.ENTITY_TYPE.getId(killed.getType()).getPath());
        });

        // --- Getting hurt and dying ---
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity p) return !(source.isIn(DamageTypeTags.IS_FALL) && Rules.has(p, "no_fall"));
            if (Mobs.survives(entity, amount) && entity instanceof EnderDragonEntity) return false;
            if (source.getAttacker() instanceof PlayerEntity && entity instanceof MobEntity && Rules.mob(entity, "mob_weak") != null) entity.setHealth(1);
            return true;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (taken > 0) Infest.hurt(entity);
            if (!(entity instanceof ServerPlayerEntity p) || taken <= 0) return;
            Happenings.fire("hurt", p, null, null);
            if (!sharing && !Rules.rules("link_damage").isEmpty()) {
                sharing = true;
                try {
                    for (ServerPlayerEntity f : Happenings.friends(p)) f.damage(f.getEntityWorld(), f.getEntityWorld().getDamageSources().magic(), taken);
                } finally {
                    sharing = false;
                }
            }
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            // The void and /kill always work, or a stuck player could never get out.
            boolean final_ = source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY);
            if (entity instanceof ServerPlayerEntity p) {
                if (!Rules.has(p, "immortal")) return true;
                if (source.isOf(DamageTypes.OUT_OF_WORLD)) {
                    Happenings.move(p, p.getEntityWorld().getServer().getOverworld(), Vec3d.ofBottomCenter(p.getEntityWorld().getServer().getOverworld().getSpawnPoint().globalPos().pos().up()));
                } else if (final_) {
                    return true;
                }
                p.setHealth(Math.max(2, p.getMaxHealth() / 4));
                p.timeUntilRegen = 40;
                Happenings.fire("death", p, null, null);
                return false;
            }
            if (!final_ && Mobs.survives(entity, amount)) {
                entity.setHealth(1);
                return false;
            }
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof MobEntity m && m.getEntityWorld() instanceof net.minecraft.server.world.ServerWorld w) Mobs.died(w, m);
            if (entity instanceof ServerPlayerEntity p) GRAVES.put(p.getUuid(), GlobalPos.create(p.getEntityWorld().getRegistryKey(), p.getBlockPos()));
        });
        ServerPlayerEvents.COPY_FROM.register((old, fresh, alive) -> {
            if (alive || !Rules.has(old, "keep_items")) return;
            fresh.getInventory().clone(old.getInventory());
            fresh.experienceLevel = old.experienceLevel;
            fresh.experienceProgress = old.experienceProgress;
            fresh.totalExperience = old.totalExperience;
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, fresh, alive) -> {
            GlobalPos grave = GRAVES.get(fresh.getUuid());
            if (alive || grave == null || !Rules.has(fresh, "respawn_here")) return;
            var world = fresh.getEntityWorld().getServer().getWorld(grave.dimension());
            // Dying in the void there would never stop.
            if (world != null && grave.pos().getY() > world.getBottomY()) Happenings.move(fresh, world, Vec3d.ofBottomCenter(grave.pos()));
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
            for (Rule r : Rules.rules("place_gone")) {
                boolean there = r.thing().equals("the_nether") && to.getRegistryKey() == World.NETHER || r.thing().equals("the_end") && to.getRegistryKey() == World.END;
                if (there) later(1, () -> Happenings.move(player, from, Vec3d.ofBottomCenter(from.getSpawnPoint().globalPos().pos().up())));
            }
        });
        // After "immortal" above, or a slime who can't die would burst anyway.
        Bodies.register();
        Look.register();
    }

    private static void tick(MinecraftServer server) {
        now = server.getTicks();
        for (Later l : List.copyOf(LATER)) {
            if (l.at > now) continue;
            LATER.remove(l);
            l.what.run();
        }
        Traits.tick(server);
        Traits.dissolve(server);
        Traits.vanish(server);
        Mobs.tick(server);
        Bodies.tick(server);
        Look.tick(server);
        Structures.tick();
        Area.tick(server);
        Owed.tick(server);
        Kept.tick(server);
        if (now % 20 == 0) Ills.quiet(server);
        if (now % 40 == 0) {
            sky(server);
            String status = Brain.status();
            if (status != null) for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) p.sendMessage(Text.literal(status), true);
        }
    }

    private static void sky(MinecraftServer server) {
        var world = server.getOverworld();
        if (!Rules.rules("time_day").isEmpty() && world.getTimeOfDay() % 24000 != 6000) world.setTimeOfDay(6000);
        else if (!Rules.rules("time_night").isEmpty() && world.getTimeOfDay() % 24000 != 18000) world.setTimeOfDay(18000);
        if (!Rules.rules("clear").isEmpty()) {
            if (world.getLevelProperties().isRaining()) world.setWeather(12000, 0, false, false);
        } else if (!Rules.rules("thunder").isEmpty()) {
            if (!world.getLevelProperties().isThundering()) world.setWeather(0, 12000, true, true);
        } else if (!Rules.rules("raining_now").isEmpty()) {
            if (!world.getLevelProperties().isRaining()) world.setWeather(0, 12000, true, false);
        }
    }

    /**
     * A wish somebody else made for this player, like a viewer in the Twitch version: "I" is the player. Read and
     * granted like their own, and {@code done} hears whether it was granted. False if it needs the AI and the AI isn't
     * ready yet, so it can wait its turn.
     */
    public static boolean wishFor(ServerPlayerEntity p, String text, String by, java.util.function.Consumer<Boolean> done) {
        MinecraftServer server = p.getEntityWorld().getServer();
        Names.Said said = Names.find(Wish.tidy(text), p.getGameProfile().name(), server.getPlayerManager().getPlayerList().stream().filter(o -> o != p).map(o -> o.getGameProfile().name()).toList());
        String clean = said.plain();
        Wish plain = Wish.plain(clean);
        if (plain == null && !Brain.ready()) return false;
        UUID who = p.getUuid();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
            o.getEntityWorld().playSound(null, o.getBlockPos(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.PLAYERS, 1.5F, 0.6F);
        }
        if (plain != null) {
            later(1, () -> done.accept(Granter.fulfil(server, who, plain.naming(said), by)));
            return true;
        }
        Brain.read(clean).whenComplete((wish, failed) -> server.execute(() -> done.accept(wish != null && Granter.fulfil(server, who, wish.naming(said), by))));
        return true;
    }

    /** Someone said something. If it's a wish, the mod takes it. */
    public static void heard(ServerPlayerEntity p, String text) {
        Happenings.fire("chat", p, null, null);
        MobEntity voice = Bodies.voice(p);
        if (voice != null) voice.playAmbientSound();
        if (!playersWish || !Wish.isIn(text) && !Rules.has(p, "all_wishes") || Wish.isSerious(text)) return;
        if (Rules.has(p, "no_wishes")) {
            p.sendMessage(Text.literal("Can't wish"), true);
            return;
        }
        // A plain wish leaves nothing for the AI to do, and no reason to wait for it.
        Names.Said said = Names.find(Wish.tidy(text), p.getGameProfile().name(), p.getEntityWorld().getServer().getPlayerManager().getPlayerList().stream().filter(o -> o != p).map(o -> o.getGameProfile().name()).toList());
        String clean = said.plain();
        Wish plain = Wish.plain(clean);
        if (plain == null && !Brain.ready()) {
            p.sendMessage(Text.literal("Wishes still loading"), true);
            return;
        }
        long time = System.currentTimeMillis();
        if (RESTED.getOrDefault(p.getUuid(), 0L) > time) return;
        RESTED.put(p.getUuid(), time + REST);
        MinecraftServer server = p.getEntityWorld().getServer();
        UUID who = p.getUuid();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
            o.getEntityWorld().playSound(null, o.getBlockPos(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.PLAYERS, 1.5F, 0.6F);
        }
        if (plain != null) {
            later(1, () -> Granter.fulfil(server, who, plain.naming(said)));
            return;
        }
        Brain.read(clean).thenAccept(wish -> server.execute(() -> Granter.fulfil(server, who, wish.naming(said))));
    }
}
