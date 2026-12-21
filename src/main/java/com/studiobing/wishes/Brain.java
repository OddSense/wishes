package com.studiobing.wishes;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.ladenthin.llama.LlamaModel;
import net.ladenthin.llama.parameters.ModelParameters;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The small AI that reads wishes, running inside the game on the host's own computer. The model is a 1.28 GB file
 * fetched once; after that nothing here ever goes online.
 *
 * It only sorts a wish into one of the kinds the mod knows. Asked to invent the punishment too, a model this size
 * grants the wrong thing about half the time (measured 2026-12-20), so the cruelty lives in twists.json instead.
 */
public final class Brain {
    private static final Fetch FILE = new Fetch("https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/main/Qwen3.5-2B-Q4_K_M.gguf",
            "aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223", 1280835840L);

    /** One thread: the model answers one wish at a time, and nothing here may ever hold up the game. */
    private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Wishes brain");
        t.setDaemon(true);
        return t;
    });

    private static LlamaModel model;
    private static JsonObject question;
    private static volatile boolean started, ready;
    private static volatile String problem;

    private Brain() {}

    public static boolean ready() {
        return ready;
    }

    /** How far the download is, or -1 when there is none. */
    public static int downloading() {
        return FILE.percent();
    }

    /** What to show while it isn't ready, or null once it is. */
    public static String status() {
        if (ready) return null;
        if (problem != null) return "Wishes can't load. Check the log.";
        return FILE.percent() >= 0 ? "Downloading wishes: " + FILE.percent() + "%" : "Loading wishes";
    }

    /** Safe to call on every world load; the model is loaded once and kept until the game closes. */
    public static void wake() {
        if (started && problem == null) return;
        started = true;
        problem = null;
        THREAD.execute(() -> {
            try {
                Path file = locate();
                try (InputStream in = Brain.class.getResourceAsStream("/wishes/brain.json")) {
                    question = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                }
                int threads = Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() / 2));
                model = new LlamaModel(new ModelParameters().setModel(file.toString()).setCtxSize(4096).setParallel(1)
                        .setGpuLayers(99).setThreads(threads).setOffline(true).setLogVerbosity(1));
                // The model has to be let go before the game's process ends, or its Mac graphics code crashes on the way out.
                Runtime.getRuntime().addShutdownHook(new Thread(Brain::sleep, "Wishes goodnight"));
                ask("I wish I had a cookie");  // the first question is slow (it reads all the instructions), so spend it now
                ready = true;
                Wishes.LOG.info("The AI is ready ({} threads)", threads);
            } catch (Throwable t) {
                problem = String.valueOf(t);
                Wishes.LOG.error("The AI couldn't start", t);
            }
        });
    }

    private static synchronized void sleep() {
        ready = false;
        if (model != null) model.close();
        model = null;
    }

    /** Reads a wish. If the AI fails, the wish still counts, just without being understood. */
    public static CompletableFuture<Wish> read(String text) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                long start = System.nanoTime();
                JsonArray answer = ask(text);
                Wishes.LOG.info("Read \"{}\" in {} ms: {}", text, (System.nanoTime() - start) / 1_000_000, answer);
                return Wish.read(text, answer);
            } catch (Throwable t) {
                Wishes.LOG.error("Couldn't read the wish \"{}\"", text, t);
                return Wish.unread(text);
            }
        }, THREAD);
    }

    private static synchronized JsonArray ask(String text) {
        JsonObject q = question.deepCopy();
        JsonObject said = new JsonObject();
        said.addProperty("role", "user");
        said.addProperty("content", text.length() > 300 ? text.substring(0, 300) : text);
        q.getAsJsonArray("messages").add(said);
        JsonObject reply = JsonParser.parseString(model.handleChatCompletions(q.toString())).getAsJsonObject();
        return JsonParser.parseString(reply.getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString()).getAsJsonArray();
    }

    private static Path locate() throws Exception {
        String given = System.getProperty("wishes.model");
        return given != null ? Path.of(given) : FILE.get();
    }
}
