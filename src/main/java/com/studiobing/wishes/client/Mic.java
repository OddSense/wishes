package com.studiobing.wishes.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.studiobing.wishes.Brain;
import com.studiobing.wishes.Ears;
import com.studiobing.wishes.Heard;
import com.studiobing.wishes.Wishes;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The microphone. It's only open while playing somewhere that has the mod too, and a wish it hears is sent to that
 * server as chat. On any other server the mod keeps quiet, or "I wish" would end up in a stranger's chat.
 */
public final class Mic implements ClientModInitializer {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String DEFAULT = "Default";

    /** Kept in config/wishes.json. */
    private static final class Settings {
        boolean listen = true;
        String microphone = DEFAULT;
        /** Whether wishes said out loud show up in chat. */
        boolean chat = true;
    }

    private static Settings settings = new Settings();
    /** Goes up whenever the microphone should be opened again or closed. */
    private static volatile int turn;
    private static volatile boolean wanted, ready, warned;
    private static Thread capture;

    /** Understanding speech takes a moment, and the microphone can't wait for it. */
    private static final ExecutorService THINK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Wishes ears");
        t.setDaemon(true);
        return t;
    });

    @Override
    public void onInitializeClient() {
        load();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(ClientCommandManager.literal("wishmic").executes(c -> list(c.getSource()))
                .then(ClientCommandManager.literal("chat").executes(c -> {
                    settings.chat = !settings.chat;
                    save();
                    c.getSource().sendFeedback(chat());
                    return 1;
                }))
                .then(ClientCommandManager.argument("microphone", StringArgumentType.greedyString()).suggests((c, b) -> {
                    for (String s : choices()) if (s.toLowerCase().startsWith(b.getRemainingLowerCase())) b.suggest(s);
                    return b.buildFuture();
                }).executes(c -> choose(c.getSource(), StringArgumentType.getString(c, "microphone"))))));
        ClientTickEvents.END_CLIENT_TICK.register(Mic::tick);
    }

    private static void tick(MinecraftClient client) {
        boolean want = settings.listen && client.player != null && client.getNetworkHandler() != null && ClientPlayNetworking.canSend(Heard.ID);
        if (want != wanted) {
            wanted = want;
            turn++;
            if (want) start();
        }
        if (want && client.player.age % 20 == 0) Ears.players = client.getNetworkHandler().getPlayerList().stream().map(e -> e.getProfile().name()).toList();
        // The brain's own download is shown by the server, in the same place.
        if (want && !ready && client.player.age % 40 == 0 && Ears.FILE.percent() >= 0 && Brain.downloading() < 0) say("Downloading voice: " + Ears.FILE.percent() + "%");
    }

    private static void start() {
        int mine = turn;
        capture = new Thread(() -> {
            try {
                Ears.open(Ears.FILE.get());
            } catch (Throwable t) {
                Wishes.LOG.error("Can't listen", t);
                say("Microphone can't start. Check the log.");
                return;
            }
            if (!ready) {
                ready = true;
                Wishes.LOG.info("Listening for wishes");
            }
            while (turn == mine) {
                try {
                    listen(mine);
                } catch (Throwable t) {
                    Wishes.LOG.warn("The microphone stopped: {}", String.valueOf(t));
                    warn();
                }
                // Headphones came off, or it isn't allowed yet: look again in a moment.
                pause(mine);
            }
        }, "Wishes microphone");
        capture.setDaemon(true);
        capture.start();
    }

    private static void pause(int mine) {
        for (int i = 0; i < 20 && turn == mine; i++) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Reads the microphone until it's closed, breaks, or gives nothing but silence. */
    private static void listen(int mine) throws Exception {
        try (TargetDataLine line = open()) {
            AudioFormat f = line.getFormat();
            int channels = f.getChannels(), size = channels * 2;
            byte[] buffer = new byte[(int) (f.getSampleRate() / 50) * size];
            line.start();
            Wishes.LOG.info("Listening to {} at {} Hz", settings.microphone, (int) f.getSampleRate());
            Ears.Slower slower = new Ears.Slower(f.getSampleRate());
            Ears.Cutter[] ears = {null};
            Ears.Cutter cutter = ears[0] = new Ears.Cutter(sound -> THINK.execute(() -> ears[0].heard(understand(mine, sound))), Mic::send);
            long nothing = 0;
            boolean greeted = false;
            while (turn == mine) {
                int n = line.read(buffer, 0, buffer.length);
                if (n <= 0) throw new IllegalStateException("no sound");
                boolean any = false;
                boolean paused = MinecraftClient.getInstance().isPaused();
                if (paused) cutter.reset();
                for (int i = 0; i + size <= n; i += size) {
                    float s = 0;
                    for (int c = 0; c < channels; c++) s += (short) (buffer[i + c * 2] & 255 | buffer[i + c * 2 + 1] << 8) / 32768F;
                    any |= s != 0;
                    if (!paused) slower.add(s / channels, cutter::add);
                }
                if (any) {
                    nothing = 0;
                    if (!greeted) say("Listening for wishes");
                    greeted = true;
                    // Exactly nothing for this long is no quiet room. The computer is keeping the sound back.
                } else if ((nothing += n / size) > f.getSampleRate() * 6) {
                    throw new IllegalStateException("only silence");
                }
            }
        }
    }

    private static Ears.Answer understand(int mine, Ears.Sound sound) {
        if (turn != mine) return null;
        try {
            return Ears.understand(sound);
        } catch (Throwable t) {
            Wishes.LOG.error("Couldn't understand that", t);
            return null;
        }
    }

    private static void send(String wish, int ago) {
        Wishes.LOG.info("Heard \"{}\", {} ms after the last word (understood in {} ms)", wish, ago, Ears.took);
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            if (client.player != null && ClientPlayNetworking.canSend(Heard.ID)) ClientPlayNetworking.send(new Heard(wish.length() > 256 ? wish.substring(0, 256) : wish, settings.chat));
        });
    }

    // --- Which microphone ---

    private static final AudioFormat[] FORMATS = {new AudioFormat(48000, 16, 1, true, false), new AudioFormat(44100, 16, 1, true, false), new AudioFormat(16000, 16, 1, true, false),
            new AudioFormat(48000, 16, 2, true, false), new AudioFormat(44100, 16, 2, true, false)};

    private static List<Mixer.Info> microphones() {
        List<Mixer.Info> out = new ArrayList<>();
        for (Mixer.Info i : AudioSystem.getMixerInfo()) {
            Mixer m = AudioSystem.getMixer(i);
            for (AudioFormat f : FORMATS) if (m.isLineSupported(new DataLine.Info(TargetDataLine.class, f))) {
                out.add(i);
                break;
            }
        }
        return out;
    }

    private static List<String> choices() {
        List<String> out = new ArrayList<>(List.of("Off", DEFAULT));
        for (Mixer.Info i : microphones()) if (!i.getName().equals("Default Audio Device") && !out.contains(i.getName())) out.add(i.getName());
        return out;
    }

    private static TargetDataLine open() throws Exception {
        Exception why = new IllegalStateException("no microphone");
        Mixer.Info chosen = settings.microphone.equals(DEFAULT) ? null : microphones().stream().filter(i -> i.getName().equals(settings.microphone)).findFirst().orElse(null);
        for (AudioFormat f : FORMATS) {
            try {
                DataLine.Info info = new DataLine.Info(TargetDataLine.class, f);
                TargetDataLine line = (TargetDataLine) (chosen != null ? AudioSystem.getMixer(chosen).getLine(info) : AudioSystem.getLine(info));
                line.open(f, (int) (f.getSampleRate() / 5) * f.getFrameSize());
                return line;
            } catch (Exception e) {
                why = e;
            }
        }
        throw why;
    }

    private static int list(FabricClientCommandSource source) {
        String now = settings.listen ? settings.microphone : "Off";
        for (String s : choices()) {
            MutableText line = Text.literal(s);
            source.sendFeedback(s.equals(now) ? line.formatted(Formatting.GOLD) : line.styled(x -> x.withClickEvent(new ClickEvent.RunCommand("/wishmic " + s)).withFormatting(Formatting.GRAY)));
        }
        source.sendFeedback(chat().styled(x -> x.withClickEvent(new ClickEvent.RunCommand("/wishmic chat")).withFormatting(Formatting.GRAY)));
        return 1;
    }

    private static MutableText chat() {
        return Text.literal(settings.chat ? "Spoken wishes in chat: On" : "Spoken wishes in chat: Off");
    }

    private static int choose(FabricClientCommandSource source, String name) {
        String found = choices().stream().filter(s -> s.equalsIgnoreCase(name.trim())).findFirst().orElse(name.equalsIgnoreCase("on") ? settings.microphone : null);
        if (found == null) {
            source.sendError(Text.literal("No such microphone"));
            return 0;
        }
        settings.listen = !found.equals("Off");
        if (settings.listen) settings.microphone = found;
        save();
        // The next tick opens it again.
        wanted = false;
        warned = false;
        turn++;
        source.sendFeedback(Text.literal(settings.listen ? "Microphone: " + found : "Microphone off"));
        return 1;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("wishes.json");
    }

    private static void load() {
        try {
            if (Files.exists(file())) settings = GSON.fromJson(Files.readString(file()), Settings.class);
        } catch (Exception e) {
            Wishes.LOG.warn("Couldn't read the settings", e);
        }
        if (settings == null || settings.microphone == null) settings = new Settings();
    }

    private static void save() {
        try {
            Files.writeString(file(), GSON.toJson(settings));
        } catch (Exception e) {
            Wishes.LOG.warn("Couldn't save the settings", e);
        }
    }

    private static void warn() {
        if (warned) return;
        warned = true;
        say("No sound from the microphone");
    }

    private static void say(String text) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            if (client.player != null) client.player.sendMessage(Text.literal(text), true);
        });
    }
}
