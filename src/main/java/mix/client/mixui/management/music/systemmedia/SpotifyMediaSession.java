package mix.client.mixui.management.music.systemmedia;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

import mix.client.mixui.Mix;
import mix.client.mixui.management.nanovg.NanoVGManager;

public final class SpotifyMediaSession {

    private static final int FALLBACK_ACCENT = 0xFFF97D01;

    /**
     * How long a lower reading is ignored while playing.  Spotify pushes a new
     * timeline every few seconds; the position derived from a fresh push can sit
     * 0.3-0.5 s behind what the previous push had already reached, which made the
     * playhead step back and the lyric drop to the previous line.  Within this
     * window the highest value wins; after it, a lower value is a real seek and
     * is accepted.
     */
    private static final long PLAYHEAD_WINDOW_MS = 1200L;

    /**
     * A drop larger than this is a seek (or the same track restarted) rather than
     * the few hundred milliseconds of jitter the window is there to hide, so it
     * is accepted immediately even inside the window.
     */
    private static final double PLAYHEAD_SEEK_JUMP = 3.0D;

    private String title = "";
    private String artist = "";
    private String album = "";
    private double duration;
    private double position;
    private boolean playing;
    private boolean present;
    private String playheadTrack = "";
    private double playhead;
    private long playheadAt;
    private int artHandle;
    private int accent = FALLBACK_ACCENT;
    private String artKey = "";

    public void update() {
        SystemMediaBridge bridge = Mix.getInstance().getSystemMediaBridge();
        if (bridge == null) {
            clear();
            return;
        }

        SystemMediaBridge.Snapshot snapshot = bridge.getSnapshot();
        if (!snapshot.present || snapshot.app == null
                || !snapshot.app.toLowerCase(java.util.Locale.ROOT).contains("spotify")
                || snapshot.title == null || snapshot.title.isEmpty()) {
            clear();
            return;
        }

        title = snapshot.title;
        artist = snapshot.artist == null ? "" : snapshot.artist;
        album = snapshot.album == null ? "" : snapshot.album;
        duration = Math.max(0.0D, snapshot.duration);
        double sampledPosition = Math.max(0.0D, snapshot.position());
        position = duration > 0.0D ? Math.min(duration, sampledPosition) : sampledPosition;
        playing = snapshot.playing;
        present = true;
        position = advancePlayhead(position, title + "\u0000" + artist + "\u0000" + duration);

        File cover = bridge.getCoverFile();
        String key = title + "\u0000" + artist + "\u0000" + coverKey(cover);
        if (!key.equals(artKey)) {
            artKey = key;
            refreshArt(cover);
        }
    }

    private double advancePlayhead(double sampled, String trackKey) {
        long now = System.currentTimeMillis();
        if (!trackKey.equals(playheadTrack)) {
            playheadTrack = trackKey;
            playhead = sampled;
            playheadAt = now;
            return sampled;
        }
        if (playing && sampled < playhead && now - playheadAt < PLAYHEAD_WINDOW_MS
                && playhead - sampled < PLAYHEAD_SEEK_JUMP) {
            return playhead;
        }
        playhead = sampled;
        playheadAt = now;
        return sampled;
    }

    private static String coverKey(File cover) {
        if (cover == null || !cover.isFile()) {
            return "missing";
        }
        return cover.getAbsolutePath() + ":" + cover.length() + ":" + cover.lastModified();
    }

    private void refreshArt(File cover) {
        artHandle = 0;
        accent = FALLBACK_ACCENT;
        if (cover == null || !cover.isFile()) {
            return;
        }

        try {
            BufferedImage image = ImageIO.read(cover);
            if (image == null) {
                return;
            }
            accent = dominant(round(image));
            NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
            nvg.loadImage(cover);
            artHandle = nvg.getAssetManager().getImage(cover);
        } catch (Throwable ignored) {
            artHandle = 0;
        }
    }

    private static BufferedImage round(BufferedImage source) {
        BufferedImage scaled = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.drawImage(source, 0, 0, 128, 128, null);
        graphics.dispose();

        BufferedImage mask = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D maskGraphics = mask.createGraphics();
        maskGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        maskGraphics.setColor(Color.WHITE);
        maskGraphics.fill(new RoundRectangle2D.Float(0, 0, 128, 128, 22, 22));
        maskGraphics.dispose();

        Graphics2D out = scaled.createGraphics();
        out.setComposite(AlphaComposite.DstIn);
        out.drawImage(mask, 0, 0, null);
        out.dispose();
        return scaled;
    }

    private static int dominant(BufferedImage image) {
        long r = 0, g = 0, b = 0;
        long count = 0;
        for (int y = 0; y < image.getHeight(); y += 4) {
            for (int x = 0; x < image.getWidth(); x += 4) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) < 128) {
                    continue;
                }
                int rr = (argb >> 16) & 0xFF;
                int gg = (argb >> 8) & 0xFF;
                int bb = argb & 0xFF;
                int max = Math.max(rr, Math.max(gg, bb));
                int min = Math.min(rr, Math.min(gg, bb));
                int weight = 1 + max - min;
                r += (long) rr * weight;
                g += (long) gg * weight;
                b += (long) bb * weight;
                count += weight;
            }
        }
        if (count == 0) {
            return FALLBACK_ACCENT;
        }

        int rr = (int) (r / count);
        int gg = (int) (g / count);
        int bb = (int) (b / count);
        int max = Math.max(rr, Math.max(gg, bb));
        if (max < 70) {
            float boost = 70.0F / Math.max(1, max);
            rr = Math.min(255, (int) (rr * boost));
            gg = Math.min(255, (int) (gg * boost));
            bb = Math.min(255, (int) (bb * boost));
        }
        return 0xFF000000 | (rr << 16) | (gg << 8) | bb;
    }

    private void clear() {
        title = "";
        artist = "";
        album = "";
        duration = 0.0D;
        position = 0.0D;
        playing = false;
        present = false;
        playheadTrack = "";
        playhead = 0.0D;
        playheadAt = 0L;
        artHandle = 0;
        accent = FALLBACK_ACCENT;
        artKey = "";
    }

    public boolean hasTrack() {
        return present;
    }

    public String title() {
        return title;
    }

    public String artist() {
        return artist;
    }

    public String album() {
        return album;
    }

    public double durationSeconds() {
        return duration;
    }

    public double positionSeconds() {
        return position;
    }

    public float progress() {
        return duration > 0.0D ? (float) Math.max(0.0D, Math.min(1.0D, position / duration)) : 0.0F;
    }

    public boolean playing() {
        return playing;
    }

    public int artHandle() {
        return artHandle;
    }

    public int accentColour() {
        return accent;
    }
}
