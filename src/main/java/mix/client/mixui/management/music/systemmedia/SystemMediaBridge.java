package mix.client.mixui.management.music.systemmedia;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * What the computer is playing right now, seen through Windows' System Media
 * Transport Controls: Spotify, Chrome, Firefox, any player that shows up in
 * the taskbar's media flyout.
 *
 * <p>A single PowerShell child process (the bundled {@code smtc-bridge.ps1})
 * emits one JSON line per second and takes play/pause/next/prev commands on
 * its stdin. This class reads that stream on its own thread and keeps the
 * latest snapshot; a dead process is restarted with a backoff so closing a
 * console window cannot take the feature away for good.</p>
 */
public final class SystemMediaBridge {

    /** One reading of the system media session; immutable once published. */
    public static final class Snapshot {

        public final boolean present;
        public final String app;
        public final String title;
        public final String artist;
        public final String album;
        /** playing / paused / stopped / changing, lower case as the bridge sends it */
        public final String status;
        public final boolean playing;
        public final boolean canPlayPause;
        public final boolean canNext;
        public final boolean canPrev;
        public final double duration;
        /* milliseconds on the clock when position was sampled */
        final long sampledAt;
        final double position;
        /* epoch millis of the player's timeline update, 0 when not reported */
        final long updatedAtMs;

        Snapshot() {
            present = false;
            app = "";
            title = "";
            artist = "";
            album = "";
            status = "";
            playing = false;
            canPlayPause = false;
            canNext = false;
            canPrev = false;
            duration = 0D;
            sampledAt = 0L;
            position = 0D;
            updatedAtMs = 0L;
        }

        Snapshot(JsonObject json, long now) {
            present = true;
            app = sanitize(str(json, "app"));
            title = sanitize(str(json, "title"));
            artist = sanitize(str(json, "artist"));
            album = sanitize(str(json, "album"));
            status = sanitize(str(json, "status"));
            playing = "playing".equals(status);
            canPlayPause = json.has("play") && json.has("pause")
                    && (json.get("play").getAsBoolean() || json.get("pause").getAsBoolean());
            canNext = bool(json, "next");
            canPrev = bool(json, "prev");
            duration = num(json, "duration");
            sampledAt = now;
            position = num(json, "position");
            updatedAtMs = json.has("updated") && json.get("updated").isJsonPrimitive()
                    ? json.get("updated").getAsLong() : 0L;
        }

        /** Milliseconds on the clock when the bridge sampled this snapshot. */
        public long sampledAtMs() {
            return sampledAt;
        }

        /*
         * Stream titles carry emoji and variation selectors the bundled fonts
         * have no glyphs for; they would render as boxes. Everything outside
         * the Basic Multilingual Plane (emoji blocks), zero-width joiners and
         * variation selectors, and the BMP symbol blocks is dropped; CJK and
         * Vietnamese text is untouched.
         */
        static String sanitize(String text) {
            if (text == null || text.isEmpty()) {
                return "";
            }
            StringBuilder out = new StringBuilder(text.length());
            for (int i = 0; i < text.length(); i += 1) {
                char c = text.charAt(i);
                if (Character.isSurrogate(c)) {
                    continue;
                }
                if (c == 0x200B || c == 0x200D || c == 0x20E3 || c == 0xFE0E || c == 0xFE0F) {
                    continue;
                }
                if ((c >= 0x2600 && c <= 0x27BF) || (c >= 0x2B00 && c <= 0x2BFF)
                        || c == 0x2934 || c == 0x2935 || c == 0x3030 || c == 0x303D
                        || c == 0x3297 || c == 0x3299) {
                    continue;
                }
                out.append(c);
            }
            String clean = out.toString().replaceAll("  +", " ").trim();
            return clean;
        }

        /**
         * The playhead now.  This is the single place that turns a reading into
         * "now": players only push a new timeline every few seconds (Spotify:
         * measured ~5 s) and the bridge emits one line per ~900 ms, so the raw
         * position is advanced by the age of the player's own timeline timestamp
         * (reported as {@code updated}), not by any compensation on the bridge
         * side as well.  Readings from an older bridge without that field fall
         * back to the arrival time of the line.
         */
        public double position() {
            if (!present) {
                return 0D;
            }
            if (!playing) {
                return position;
            }
            long reference = updatedAtMs > 0L ? updatedAtMs : sampledAt;
            double elapsed = (System.currentTimeMillis() - reference) / 1000.0;
            if (elapsed <= 0D) {
                return position;
            }
            // A player that stops refreshing the timeline would otherwise run the
            // lyric away from the audio; past this the reading is abandoned.
            return position + Math.min(elapsed, MAX_EXTRAPOLATION_SECONDS);
        }

        /** 0..1, or 0 when the source does not report a length. */
        public float progress() {
            if (!present || duration <= 0D) {
                return 0F;
            }
            return (float) Math.max(0D, Math.min(1D, position() / duration));
        }

        /** A short readable name for the source app: Chrome, Spotify.exe, ... */
        public String appLabel() {
            if (app == null || app.isEmpty()) {
                return "";
            }
            String label = app;
            int slash = Math.max(label.lastIndexOf('/'), label.lastIndexOf('\\'));
            if (slash >= 0) {
                label = label.substring(slash + 1);
            }
            int dot = label.indexOf('.');
            if (dot > 0) {
                label = label.substring(0, dot);
            }
            return label;
        }

        @Override
        public String toString() {
            return present ? title + " — " + artist + " [" + status + "]" : "nothing playing";
        }

        private static String str(JsonObject json, String key) {
            return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : "";
        }

        private static boolean bool(JsonObject json, String key) {
            return json.has(key) && json.get(key).getAsBoolean();
        }

        private static double num(JsonObject json, String key) {
            return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsDouble() : 0D;
        }
    }

    private static final long RESTART_DELAY_MS = 3000L;
    /**
     * How long a reading stays usable after the last "something is playing"
     * line.
     *
     * <p>The bridge emits one line per second, so a single dropped tick (a
     * session vanishing mid-read, a WinRT hiccup, the process being replaced)
     * used to blank the song card instantly. A paused or closed player should
     * still clear the card, just not within the same frame: three seconds is
     * long enough to cover a stutter and short enough that closing Spotify
     * still feels immediate.</p>
     */
    private static final long PRESENT_GRACE_MS = 3000L;

    /** Furthest a reading is advanced past its player timestamp, in seconds. */
    private static final double MAX_EXTRAPOLATION_SECONDS = 10.0D;

    /** What getSnapshot() answers once nothing has arrived for a while. */
    private static final Snapshot EMPTY = new Snapshot();

    private final File script;
    /* the cover the bridge rewrites in place; drawn from this path so the
       renderer re-uploads it whenever it changes */
    private final File cover;

    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Snapshot snapshot = EMPTY;
    private volatile long lastPresentAt;
    private volatile Process process;
    private volatile long lastStartMs;

    public SystemMediaBridge(File script, File cover) {
        this.script = script;
        this.cover = cover;
    }

    /**
     * The latest reading; never null.
     *
     * <p>A reading older than {@link #PRESENT_GRACE_MS} is reported as empty, so
     * a bridge that stopped reporting (dead process, restart window) cannot keep
     * a stale track on screen forever.</p>
     */
    public Snapshot getSnapshot() {
        Snapshot current = snapshot;
        if (current.present && System.currentTimeMillis() - lastPresentAt > PRESENT_GRACE_MS) {
            return EMPTY;
        }
        return current;
    }

    public File getCoverFile() {
        return cover;
    }

    public boolean isAlive() {
        Process current = process;
        return current != null && current.isAlive();
    }

    public synchronized void start() {
        /* SMTC and its PowerShell bridge exist only on Windows. Elsewhere the
           bridge object still exists (the media card reads it as an empty
           snapshot, and smoke fixtures install a fake one), it just never
           spawns a process. */
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            return;
        }
        if (running.get() || isAlive()) {
            return;
        }
        running.set(true);
        Thread worker = new Thread(this::run, "MixClient-SystemMedia");
        worker.setDaemon(true);
        worker.start();
    }

    public synchronized void stop() {
        running.set(false);
        Process current = process;
        process = null;
        if (current != null) {
            current.destroy();
        }
        snapshot = EMPTY;
        lastPresentAt = 0L;
    }

    public void togglePlayPause() {
        send("playpause");
    }

    public void next() {
        send("next");
    }

    public void previous() {
        send("prev");
    }

    private void send(String command) {
        Process current = process;
        if (current == null) {
            return;
        }
        try {
            OutputStream input = current.getOutputStream();
            input.write((command + "\n").getBytes(StandardCharsets.US_ASCII));
            input.flush();
        } catch (Exception ignored) {
            /* the process is gone; the reader will restart it */
        }
    }

    private void run() {
        while (running.get()) {
            long sinceStart = System.currentTimeMillis() - lastStartMs;
            if (sinceStart < RESTART_DELAY_MS) {
                try {
                    Thread.sleep(RESTART_DELAY_MS - sinceStart);
                } catch (InterruptedException interrupted) {
                    return;
                }
            }
            if (!running.get()) {
                return;
            }
            lastStartMs = System.currentTimeMillis();
            ProcessBuilder builder = new ProcessBuilder("powershell", "-NoProfile", "-MTA", "-ExecutionPolicy", "Bypass",
                    "-File", script.getAbsolutePath(), "-CoverPath", cover.getAbsolutePath());
            builder.redirectErrorStream(false);
            Process current;
            try {
                current = builder.start();
            } catch (Exception noPowershell) {
                /* Windows without PowerShell: the module simply stays empty */
                return;
            }
            process = current;
            read(current);
            current.destroy();
            process = null;
            /* Nothing is cleared here on purpose: the last reading keeps being
               served for PRESENT_GRACE_MS, which covers the restart below. */
        }
    }

    private void read(Process current) {
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(current.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (!running.get()) {
                    return;
                }
                line = line.trim();
                if (line.isEmpty() || line.charAt(0) != '{') {
                    continue;
                }
                try {
                    JsonObject json = new JsonParser().parse(line).getAsJsonObject();
                    if (json.has("present") && json.get("present").getAsBoolean()) {
                        long now = System.currentTimeMillis();
                        snapshot = new Snapshot(json, now);
                        lastPresentAt = now;
                    }
                    /* A "present":false line no longer blanks the reading right
                       away; getSnapshot() retires it once it is a few seconds
                       old, so one dropped tick does not hide the card. */
                } catch (Exception ignored) {
                    /* a torn line: wait for the next one */
                }
            }
        } catch (Exception ignored) {
            /* the process died under us; the loop restarts it */
        }
    }

    /** Copies the bundled script and cover helper out of the jar so PowerShell can run them. */
    public static SystemMediaBridge fromResources(InputStream scriptResource, InputStream helperResource, File cacheDir) {
        try {
            File dir = new File(cacheDir, "smtc");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                return null;
            }
            File script = new File(dir, "smtc-bridge.ps1");
            File helper = new File(dir, "ThumbHelper.dll");
            File cover = new File(dir, "cover.bin");
            copyIfChanged(scriptResource, script);
            copyIfChanged(helperResource, helper);
            return new SystemMediaBridge(script, cover);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void copyIfChanged(InputStream resource, File target) throws Exception {
        byte[] bytes = readAll(resource);
        if (!target.isFile() || target.length() != bytes.length) {
            write(target, bytes);
        } else {
            closeQuietly(resource);
        }
    }

    private static byte[] readAll(InputStream stream) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) != -1) {
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }

    private static void write(File target, byte[] bytes) throws Exception {
        try (FileOutputStream out = new FileOutputStream(target)) {
            out.write(bytes);
        }
    }

    private static void closeQuietly(InputStream stream) {
        try {
            stream.close();
        } catch (Exception ignored) {
            /* already gone */
        }
    }
}
