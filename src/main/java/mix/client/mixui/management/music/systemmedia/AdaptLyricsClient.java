package mix.client.mixui.management.music.systemmedia;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class AdaptLyricsClient {
    private static final Pattern LRC_LINE = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)]\\s*(.*)");
    private static final long RETRY_MS = 15000L;

    private final ThreadFactory threadFactory = runnable -> {
        Thread thread = new Thread(runnable, "Mix Spotify lyrics");
        thread.setDaemon(true);
        return thread;
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor(threadFactory);

    private volatile String key = "";
    private volatile Lyrics lyrics;
    private volatile boolean loading;
    private volatile long retryAt;

    public void update(SpotifyMediaSession media) {
        if (media == null || !media.hasTrack()) {
            return;
        }
        String nextKey = media.title() + "\u0000" + media.artist() + "\u0000"
                + media.album() + "\u0000" + media.durationSeconds();
        if (!nextKey.equals(key)) {
            key = nextKey;
            lyrics = null;
            loading = false;
            retryAt = 0L;
            fetch(media);
            return;
        }
        if (!loading && (lyrics == null || lyrics.times.length == 0)
                && System.currentTimeMillis() >= retryAt) {
            fetch(media);
        }
    }

    private void fetch(SpotifyMediaSession media) {
        loading = true;
        String title = media.title();
        String artist = media.artist();
        String album = media.album();
        double duration = media.durationSeconds();
        String requestedKey = key;
        executor.execute(() -> {
            try {
                String query = "track_name=" + encode(title) + "&artist_name=" + encode(artist)
                        + "&album_name=" + encode(album) + "&duration=" + Math.round(duration);
                String body = get("https://lrclib.net/api/get?" + query);
                String synced = synced(body);
                if (synced == null) {
                    String search = get("https://lrclib.net/api/search?track_name=" + encode(title)
                            + "&artist_name=" + encode(artist));
                    JsonElement parsed = new JsonParser().parse(search);
                    if (parsed != null && parsed.isJsonArray()) {
                        JsonArray results = parsed.getAsJsonArray();
                        for (JsonElement result : results) {
                            synced = synced(result);
                            if (synced != null) {
                                break;
                            }
                        }
                    }
                }
                if (requestedKey.equals(key)) {
                    Lyrics parsed = parse(synced);
                    lyrics = parsed;
                    if (parsed.times.length == 0) {
                        retryAt = System.currentTimeMillis() + RETRY_MS;
                    }
                }
            } catch (Exception ignored) {
                if (requestedKey.equals(key)) {
                    retryAt = System.currentTimeMillis() + RETRY_MS;
                }
            } finally {
                if (requestedKey.equals(key)) {
                    loading = false;
                }
            }
        });
    }

    public List<Line> lines(double positionSeconds) {
        Lyrics current = lyrics;
        if (current == null || current.times.length == 0) {
            return new ArrayList<>();
        }
        int index = index(current.times, positionSeconds);
        List<Line> out = new ArrayList<>(3);
        if (index < 0) {
            add(out, current, 0, 1);
            add(out, current, 1, 2);
        } else {
            add(out, current, index, 0);
            add(out, current, index + 1, 1);
            add(out, current, index + 2, 2);
        }
        return out;
    }

    /**
     * Returns the currently active lyric cue with progress through it, or
     * {@link LyricCue#EMPTY} when no timed lyrics are loaded.  The progress
     * value (0.0–1.0) is used by the Island Lyrics renderer for the
     * letter-by-letter reveal animation.
     */
    public LyricCue currentCue(double positionSeconds) {
        Lyrics current = lyrics;
        if (current == null || current.times.length == 0) {
            return LyricCue.EMPTY;
        }
        int index = index(current.times, positionSeconds);
        if (index < 0 || index >= current.lines.length) {
            return LyricCue.EMPTY;
        }
        String text = current.lines[index];
        if (text == null) {
            return LyricCue.EMPTY;
        }
        double lineStart = current.times[index];
        double lineEnd = index + 1 < current.times.length
                ? current.times[index + 1]
                : lineStart + 18.0;
        double sinceStart = Math.max(0.0, positionSeconds - lineStart);
        double duration = Math.max(0.2, Math.min(18.0, lineEnd - lineStart));
        double progress = Math.max(0.0, Math.min(1.0, sinceStart / duration));
        return new LyricCue(text, progress, sinceStart, index, text.isEmpty());
    }

    private static void add(List<Line> out, Lyrics lyrics, int index, int depth) {
        if (index >= 0 && index < lyrics.lines.length) {
            String text = lyrics.lines[index];
            out.add(new Line(text.isEmpty() ? "• • •" : text, depth));
        }
    }

    private static int index(double[] times, double position) {
        int found = -1;
        for (int i = 0; i < times.length && times[i] <= position; i++) {
            found = i;
        }
        return found;
    }

    private static Lyrics parse(String text) {
        List<Double> times = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        if (text != null) {
            for (String raw : text.split("\n")) {
                Matcher matcher = LRC_LINE.matcher(raw.trim());
                if (!matcher.matches()) {
                    continue;
                }
                try {
                    times.add(Double.parseDouble(matcher.group(1)) * 60.0D
                            + Double.parseDouble(matcher.group(2)));
                    lines.add(matcher.group(3).trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        double[] stamps = new double[times.size()];
        for (int i = 0; i < stamps.length; i++) {
            stamps[i] = times.get(i);
        }
        return new Lyrics(stamps, lines.toArray(new String[0]));
    }

    private static String synced(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject object = element.getAsJsonObject();
        JsonElement value = object.get("syncedLyrics");
        return value == null || value.isJsonNull() || !value.isJsonPrimitive()
                ? null : value.getAsString();
    }

    private static String synced(String body) throws Exception {
        return body == null ? null : synced(new JsonParser().parse(body));
    }

    private static String get(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        try {
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("User-Agent", "MixClient/1.8 (Minecraft HUD)");
            int code = connection.getResponseCode();
            if (code != 200) {
                return null;
            }
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    output.write(buffer, 0, read);
                }
                return new String(output.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String encode(String value) throws Exception {
        return URLEncoder.encode(value == null ? "" : value, "UTF-8");
    }

    public static final class Line {
        public final String text;
        public final int depth;

        private Line(String text, int depth) {
            this.text = text;
            this.depth = depth;
        }
    }

    public static final class LyricCue {
        public static final LyricCue EMPTY = new LyricCue("", 0.0, 0.0, -1, true);
        public final String text;
        public final double progress;
        /** Seconds of playback since this cue started, so a reveal can be timed. */
        public final double elapsed;
        public final int index;
        /**
         * True when the LRC entry at {@link #index} is blank (an instrumental
         * gap).  Callers still get the cue so they can hold position and show
         * the gap marker instead of falling back to the song title, which is what
         * the Adapt panel does.
         */
        public final boolean gap;

        private LyricCue(String text, double progress, double elapsed, int index, boolean gap) {
            this.text = text;
            this.progress = progress;
            this.elapsed = elapsed;
            this.index = index;
            this.gap = gap;
        }
    }

    private static final class Lyrics {
        final double[] times;
        final String[] lines;

        private Lyrics(double[] times, String[] lines) {
            this.times = times;
            this.lines = lines;
        }
    }
}
