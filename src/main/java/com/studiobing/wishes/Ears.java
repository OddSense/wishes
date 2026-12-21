package com.studiobing.wishes;

import io.github.givimad.whisperjni.WhisperContext;
import io.github.givimad.whisperjni.WhisperContextParams;
import io.github.givimad.whisperjni.WhisperFullParams;
import io.github.givimad.whisperjni.WhisperJNI;
import io.github.givimad.whisperjni.WhisperSamplingStrategy;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns talking into text on the player's own computer. Nothing said is saved or sent anywhere: only a sentence with
 * "I wish" in it ever leaves this class, and that goes to chat, exactly as if it had been typed.
 */
public final class Ears {
    /** What Whisper wants: one channel, 16,000 numbers a second. */
    public static final int RATE = 16000;
    public static final Fetch FILE = new Fetch("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.en-q5_1.bin",
            "4baf70dd0d7c4247ba2b81fafd9c01005ac77c2f9ef064e00dcf195d0e2fdd2f", 59721011L);
    /** Words it should expect. Without them netherite is "another right". It never says "I wish", or it would hear that in plain noise. */
    private static final String HINT = "Playing Minecraft. I put on my elytra and netherite armor, flew over the end stone, and the ender dragon died. Endermen, creepers, piglins and a warden spawned. "
            + "TNT, netherrack, obsidian, a mace with wind burst 3, a sharpness 5 netherite sword.";

    private static WhisperJNI whisper;
    private static WhisperContext model;

    private Ears() {}

    public static synchronized void open(Path file) throws Exception {
        if (model != null) return;
        WhisperJNI.loadLibrary();
        WhisperJNI.setLibraryLogger(null);
        whisper = new WhisperJNI();
        WhisperContextParams how = new WhisperContextParams();
        // The graphics chip. A busy processor makes it ten times slower or worse: hosting a world for friends took 12 to 16
        // seconds a sentence there (2026-12-21). Its sound length has to be a multiple of 8 on the graphics chip, see hear().
        how.useGPU = true;
        model = whisper.init(file, how);
        if (model == null) throw new IllegalStateException("The speech model couldn't be read");
        // Like the brain: let go of it before the game's process ends, or the Mac graphics code crashes on the way out.
        Runtime.getRuntime().addShutdownHook(new Thread(Ears::close, "Wishes earplugs"));
        hear(new float[RATE]);  // the first time is slow
    }

    public static synchronized void close() {
        if (model != null) whisper.free(model);
        model = null;
    }

    public static synchronized String hear(float[] sound) {
        if (model == null) return "";
        // Anything under a second confuses it, and so does a sentence that ends with the sound.
        float[] s = java.util.Arrays.copyOf(sound, Math.max(sound.length + RATE / 4, (int) (RATE * 1.1)));
        WhisperFullParams how = new WhisperFullParams(WhisperSamplingStrategy.GREEDY);
        how.language = "en";
        how.nThreads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        how.initialPrompt = HINT;
        // It would look through half a minute of sound every time, however short the sentence was: twice as slow. With less
        // than this to look through it starts making words up (measured on 780 sentences, 2026-12-21).
        how.audioCtx = Math.min(1500, (s.length / (RATE / 50) + 768 + 63) / 64 * 64);
        how.noTimestamps = how.singleSegment = how.noContext = how.suppressNonSpeechTokens = true;
        how.printProgress = how.printRealtime = how.printTimestamps = how.printSpecial = false;
        if (whisper.full(model, how, s, s.length) != 0) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < whisper.fullNSegments(model); i++) out.append(whisper.fullGetSegmentText(model, i));
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    // --- Finding the wish in what was said ---

    /** Where a wish stops when somebody just keeps talking. */
    private static final Pattern OVER = Pattern.compile("[.!?]+(?=\\s|$)|,?\\s+(?=(?:ok|okay|anyway|anyways|alright|all right|let's|lets|haha|lol|come on|wait|oh my god|oh no)\\b)", Pattern.CASE_INSENSITIVE);
    /** "I wish..." and then thinking about it. "I never made that wish" is finished. */
    private static final Pattern OPEN = Pattern.compile("(?<!\\b(?:that|this|my|a|the|your|last|first|one|any|stupid|dumb|another) )\\bwish(?:\\s+(?:i|we|that|for|there|all|every|the|my|it|a|an|was|were|had|could|would|like|um|uh))*\\W*$", Pattern.CASE_INSENSITIVE);

    private static final Pattern BREATH = Pattern.compile("((?<!\\b(?:that|this|my|a|the|your|last|first|one|any|stupid|dumb|another) )\\bwish(?:\\s+(?:i|we|that|for|there|all|every|the|my|it|a|an|was|were|had|could|would|um|uh))*)\\s*[.,!?…-]+\\s+", Pattern.CASE_INSENSITIVE);

    /** Everybody online, so their names can be told from other words. */
    public static volatile List<String> players = List.of();

    /** The wish in this, cleaned up, or null. */
    public static String wish(String said) {
        // "I wish. I had a horse." was one wish with a breath in it.
        String text = BREATH.matcher(mend(said)).replaceAll("$1 ");
        Matcher m = Wish.SAID.matcher(text);
        String best = null;
        while (m.find()) {
            String rest = text.substring(m.start()).replaceFirst("^\\W+", "");
            Matcher end = OVER.matcher(rest);
            // Not right after "I wish", for "I wish... okay I wish I had a dog".
            if (end.find()) rest = rest.substring(0, end.start());
            rest = rest.replaceAll("[\\s,.!?-]+$", "").trim();
            if (OPEN.matcher(rest).find() || rest.split(" ").length < 3) continue;
            best = rest;
            break;
        }
        if (best == null) return null;
        // Names first, or "odd sense" would be taken for some thing from the game.
        List<String> online = players;
        best = Sounds.mend(online.isEmpty() ? best : Names.find(best, null, online).text());
        return Character.toUpperCase(best.charAt(0)) + best.substring(1);
    }

    /** Whether somebody stopped in the middle of a wish, so the next thing they say belongs to it. */
    public static boolean isOpen(String said) {
        return OPEN.matcher(said).find() && Wish.isIn(said);
    }

    /** Minecraft words it hears as something else, all of them from tests with real speech. */
    private static final String[][] MISHEARD = {
            {"\\be?l[iy]tr[ae]s?\\b|\\ba litra\\b|\\bel?ectra\\b", "elytra"}, {"\\bend them and\\b|\\bend(?:a|er|or) ?m[ae]n\\b|\\bedd?erman+\\b", "endermen"}, {"\\bthe end a dragon\\b|\\bthey end a dragon\\b|\\bend(?:a|or|er) dragon\\b", "the ender dragon"},
            {"\\bnetherite or more\\b", "netherite armor"}, {"\\bdiamond or more\\b", "diamond armor"}, {"\\biron or more\\b", "iron armor"}, {"\\bnetherites? (?:on|saw|sort|soared)\\b", "netherite sword"},
            {"\\ba ?ward(?:en)?s? and spawn(?:ed)?\\b|\\ba ?wardens? ?spawn(?:ed)?\\b|\\baward and spawn(?:ed)?\\b", "a warden spawned"}, {"\\bwindburst\\b", "wind burst"}, {"\\b(?:nether|never|another|ether) ?(?:ite|right|write|wright|ites|light)\\b", "netherite"}, {"\\b(?:pick|pig|big) ?(?:axe|ax|acts|ex|hacks)\\b|(?<=\\w )pick(?:er|ers|ets|et)\\b", "pickaxe"},
            {"\\bchest ?(?:clip|plug|plump|float|plit|plut|plot|played|clothes|plates?|flight|place)\\b", "chestplate"}, {"\\bcreep ahead\\b", "creeper head"}, {"\\bdragon ahead\\b", "dragon head"}, {"\\bfire aspect to\\b", "fire aspect 2"}, {"\\b(?:in|an) chanted\\b", "enchanted"}, {"\\bn[ie]th[yi]?rac+k?s?\\b|\\bnether ?rack?s?\\b", "netherrack"},
            {"\\ba ?ghasts?\\b(?= (?:was|spawn|attack))", "a ghast"}, {"\\bas big as a ?gh?[aue]s?t\\b|\\bas big as a guest\\b|\\bas big as aghast\\b", "as big as a ghast"}, {"\\btime and blocks?\\b", "diamond blocks"}, {"\\bfu?ll damage\\b|\\bfoul damage\\b", "fall damage"}, {"\\bwish (i|we) (?:heard|hat|hand)\\b", "wish $1 had"}, {"(?<!\\bi )(?<!\\bwe )\\b(really|just) wish (i|we)\\b", "I $1 wish $2"},
            {"\\b(?:silt|silk) ?touch\\b", "silk touch"}, {"\\bred ?tide\\b|\\brip tide\\b", "riptide"}, {"\\b(?:eluting|a looting|luting)\\b", "a looting"}, {"\\bamending\\b", "a mending"}, {"\\bthorn'?s\\b", "thorns"}, {"\\barmor ?(?:dillos?|dillows?|delos?|dellos?|dollars?)\\b", "armadillos"}, {"(?<=\\d )with (?:a|or|her) skeleton'?s?\\b", "wither skeletons"}, {"\\bglue ?squids?\\b", "glow squid"}, {"\\b(?:shoulder|shelter|shortcut|soccer|sucker|shocker|sulker) box(es)?\\b", "shulker box$1"}, {"\\bamethyst shar[kp]s?\\b", "amethyst shard"}, {"\\bs(?:word|ole|old) speed\\b", "soul speed"}, {"\\bflame ?(?:bo|beau|bough|bowl)\\b|\\bflambeau\\b", "flame bow"}, {"\\bpepper ?fish\\b", "pufferfish"}, {"\\b(power|lure|sharpness|smite|efficiency) by (?=\\w)", "$1 5 "}, {"\\bax(?:e|o|a)l(?:o|e|a)t(?:le|l|tl)?(s?)\\b", "axolotl$1"}, {"\\bh[uo](?:bb?|gg?)lin(s?)\\b", "hoglin$1"}, {"\\btravel(?= (?:was|were|turned|blocks?)\\b)", "gravel"}, {"\\bpiglin (?:broods?|roots?|fruits?|brews?)\\b", "piglin brutes"},
            {"\\b(?:pepper|perper|per per|purr purr) block\\b", "purpur block"}, {"\\bbrewing (?:stans?|stance)\\b", "brewing stand"}, {"\\b(?:tritons?|try dents?)\\b", "trident"}, {"\\bchannel(?: ?(?:ing|in|ling))? (?=trident)", "channeling "}, {"\\b(?:on|and|an|a) ?breaking (?=\\d|three|tree|free|two|one|netherite|diamond|iron|pickaxe|sword|axe)", "unbreaking "},
            {"\\b(?:a )?dep(?:th|t) strid(?:er?|es) ?(?:or|of|her)? (?=\\d|three|boots|netherite|diamond|iron)", "a depth strider "}, {"\\badept strider\\b", "a depth strider"}, {"\\b(\\d)t (?=\\w)", "$10 "}, {"\\bload ?stone(s?)\\b", "lodestone$1"}, {"\\bthe (?:crowd|crown|cloud|plant) was made (out )?of\\b", "the ground was made of"}, {"\\btee ?n ?tee\\b|\\bt\\.n\\.t\\b|\\bT and T\\b", "TNT"}};

    static String mend(String said) {
        String t = said;
        for (String[] m : MISHEARD) t = t.replaceAll("(?i)" + m[0], m[1]);
        return t.replace("the the ", "the ");
    }

    /** The end of something that can't be the end: "I wish I had 64". */
    private static final Pattern DANGLING = Pattern.compile("\\b(?:was|were|is|be|been|a|an|the|to|into|of|with|had|have|and|or|but|my|your|our|their|his|her|for|in|on|at|from|by|would|could|should|every|all|each|some|any|than|like|as|that|i|we|get|got|turn|turned|made|give|gave|so|very|really|no|not|\\w+n't|didnt|couldnt|wasnt|werent|\\d[\\d,]*|one|two|three|four|five|six|seven|eight|nine|ten|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|thousand|million|billion|stack|stacks)$", Pattern.CASE_INSENSITIVE);
    /** "A netherite sword" is often followed by "with sharpness 5", and "a diamond" by "pickaxe". */
    private static final Pattern GOES_ON = Pattern.compile("(?:sword|axe|pick|shovel|hoe|helmet|chestplate|leggings|boots|armor|bow|trident|mace|spear|book|potion|arrows?|diamonds?|netherite|iron|gold|golden|copper|stone|wood|wooden|leather|chainmail|enchanted|wither|ender|glow|\\w+ing)$", Pattern.CASE_INSENSITIVE);

    /** How many frames of silence it takes to believe this was the whole wish. */
    static int patience(String wish) {
        String t = Names.find(Wish.tidy(wish), null, players).plain();
        if (Exact.knows(t) || Quick.read(t) != null) return GOES_ON.matcher(t).find() ? Cutter.LIKELY : Cutter.SURE;
        return DANGLING.matcher(t).find() ? Cutter.UNFINISHED : Cutter.LIKELY;
    }

    // --- Cutting the sound into sentences ---

    /** What has been said so far. Understanding starts in the first short pause, long before it's clear that nothing follows. */
    public record Sound(float[] data, int sentence, long spoke) {}

    /** What was understood of it. {@code wish} is null if there was none, {@code open} is a wish that has only begun. */
    public record Answer(int sentence, long spoke, String wish, boolean open, int patience) {}

    /** How long the last sentence took to understand, in milliseconds, for the log. */
    public static volatile long took;

    public static Answer understand(Sound sound) {
        long start = System.nanoTime();
        String said = hear(sound.data), wish = wish(said);
        took = (System.nanoTime() - start) / 1_000_000;
        return new Answer(sound.sentence, sound.spoke, wish, wish == null && isOpen(said), wish == null ? 0 : patience(wish));
    }

    /**
     * Feeds on 20 ms of sound at a time and finds out when a wish is over. It asks for what was said so far in every
     * short pause and, where it's never quiet, about once a second; the answer comes back through {@link #heard}, from
     * another thread.
     */
    public static final class Cutter {
        public static final int FRAME = RATE / 50;
        /** Frames of silence: enough to have a first look, for a wish the mod knows, for one it doesn't, for half a one, and for thinking about it. */
        static final int LOOK = 8, SURE = 18, LIKELY = 26, UNFINISHED = 45, THINKING = 6 * 50;
        private static final int BEFORE = 15, PAUSE = 32, LONGEST = 14 * 50, LONG = 6 * 50, KEEP = 3 * 50;

        private final java.util.function.Consumer<Sound> ask;
        private final java.util.function.BiConsumer<String, Integer> wished;
        private final List<float[]> frames = new ArrayList<>();
        private double quiet = -55, top = -90;
        private int loud, still, last, sentence;
        private boolean talking;
        /** In frames since the start: when the last word was, when it last asked, and the last time it was quiet for a moment. */
        private long now, spoke, asked, rested, looked;
        private volatile boolean waiting;
        private volatile Answer answer;
        private Answer seen;
        /** When the wish was first understood the way it is now. */
        private long same;

        /** {@code ask} has to end in {@link #heard}. {@code wished} gets the wish and how many milliseconds ago its last word was. */
        public Cutter(java.util.function.Consumer<Sound> ask, java.util.function.BiConsumer<String, Integer> wished) {
            this.ask = ask;
            this.wished = wished;
        }

        public void reset() {
            frames.clear();
            loud = still = last = 0;
            top = -90;
            talking = false;
            answer = seen = null;
            sentence++;
        }

        /** The answer to the last question, or null if that went wrong. */
        public void heard(Answer a) {
            answer = a;
            waiting = false;
        }

        public void add(float[] frame) {
            now++;
            double sum = 1e-12;
            for (float f : frame) sum += f * f;
            double db = 10 * Math.log10(sum / frame.length);
            // How loud the room is: follows quiet moments right away and noise slowly.
            quiet = Math.max(-75, db < quiet ? quiet * 0.9 + db * 0.1 : Math.min(-30, quiet + 0.03));
            // Someone talking is much louder than the game coming out of the speakers behind them.
            boolean voice = db > Math.max(quiet + 9, Math.max(-58, top - 24));
            frames.add(frame);
            if (!talking) {
                loud = voice ? loud + 1 : Math.max(0, loud - 1);
                if (loud >= 4) {
                    talking = true;
                    still = 0;
                    last = 31;
                    top = db;
                    spoke = asked = rested = now;
                    looked = 0;
                } else if (frames.size() > BEFORE) {
                    frames.removeFirst();
                }
                return;
            }
            top = Math.max(top - 0.1, db);
            // One loud moment is a key or the mouse. Only a few of them together are a word.
            last = last << 1 & 31 | (voice ? 1 : 0);
            if (voice && Integer.bitCount(last) >= 3) {
                still = 0;
                spoke = now;
            } else {
                still++;
            }
            if (still >= LOOK) rested = now;
            Answer a = answer;
            if (a != null && a.sentence == sentence && a != seen) {
                if (seen == null || a.wish == null || !a.wish.equalsIgnoreCase(seen.wish)) same = looked;
                seen = a;
            }
            a = seen;
            if (a != null && !waiting) {
                boolean all = a.spoke == spoke;
                if (a.wish != null) {
                    // Either nothing was said since, or it's never quiet here but no more words come.
                    boolean over = all && still >= a.patience, stuck = !all && looked - same >= Math.max(20, a.patience);
                    if (over || stuck || frames.size() >= LONGEST) {
                        int ago = (int) (stuck ? now - same : still) * 20;
                        reset();
                        wished.accept(a.wish, ago);
                        return;
                    }
                } else if (all && still >= (a.open ? THINKING : PAUSE)) {
                    reset();
                    return;
                } else if (!a.open && frames.size() >= LONG || frames.size() >= LONGEST) {
                    // No wish so far. One that's just starting is in the last few seconds.
                    frames.subList(0, frames.size() - KEEP).clear();
                }
            }
            // Nobody needs to hear a long silence.
            if (still > UNFINISHED) frames.remove(frames.size() - BEFORE - 1);
            boolean wish = a != null && (a.wish != null || a.open);
            boolean due = still >= LOOK ? spoke > looked : now - rested >= 2 * 50 && now - asked >= (wish ? 20 : 50);
            if (due && !waiting) {
                waiting = true;
                asked = looked = now;
                ask.accept(new Sound(join(frames), sentence, spoke));
            }
        }

        private static float[] join(List<float[]> frames) {
            float[] out = new float[frames.size() * FRAME];
            for (int i = 0; i < frames.size(); i++) System.arraycopy(frames.get(i), 0, out, i * FRAME, FRAME);
            return out;
        }
    }

    /** Brings any microphone down to 16,000 a second, without the hiss that skipping samples would add. */
    public static final class Slower {
        private static final int TAPS = 33;
        private final double step;
        private final float[] filter = new float[TAPS];
        private final float[] last = new float[TAPS];
        private int at;
        private double next;
        private float before;
        private final float[] frame = new float[Cutter.FRAME];
        private int filled;

        public Slower(float rate) {
            step = rate / RATE;
            double cut = Math.min(0.5, 7200 / rate), sum = 0;
            for (int i = 0; i < TAPS; i++) {
                double x = i - (TAPS - 1) / 2.0, w = 0.54 - 0.46 * Math.cos(2 * Math.PI * i / (TAPS - 1));
                filter[i] = (float) ((x == 0 ? 2 * cut : Math.sin(2 * Math.PI * cut * x) / (Math.PI * x)) * w);
                sum += filter[i];
            }
            for (int i = 0; i < TAPS; i++) filter[i] /= (float) sum;
        }

        /** Hands over every full frame this sample completes. */
        public void add(float sample, java.util.function.Consumer<float[]> out) {
            float smooth = sample;
            if (step > 1) {
                last[at] = sample;
                at = (at + 1) % TAPS;
                smooth = 0;
                for (int i = 0; i < TAPS; i++) smooth += filter[i] * last[(at + i) % TAPS];
            }
            next -= 1;
            while (next <= 0) {
                frame[filled++] = (float) (smooth + (before - smooth) * -next);
                if (filled == frame.length) {
                    out.accept(frame.clone());
                    filled = 0;
                }
                next += step;
            }
            before = smooth;
        }
    }
}
