package mix.client.ornithe.media;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mix.client.ornithe.MixClientOrnithe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Ported core Windows SMTC media detector + {@code lrclib.net} synced lyrics engine
 * from {@code NeonLyrics} ({@code LocalMedia} + {@code LyricsProvider} + {@code LyricTiming}),
 * adapted cleanly for Minecraft 1.8.9 (Java 8 / Gson 2.2.4).
 */
public final class MediaBridge {

    public static final class LyricLine implements Comparable<LyricLine> {
        public final long timeMs;
        public final String text;

        public LyricLine(long timeMs, String text) {
            this.timeMs = timeMs;
            this.text = text;
        }

        @Override
        public int compareTo(LyricLine other) {
            return Long.compare(this.timeMs, other.timeMs);
        }
    }

    public static final class TrackState {
        public final String app;
        public final String title;
        public final String artist;
        public final String album;
        public final long basePosMs;
        public final long durationMs;
        public final boolean playing;
        public final long capturedNanos;
        public final int coverSeq;

        public TrackState(String app, String title, String artist, String album,
                          long basePosMs, long durationMs, boolean playing, int coverSeq) {
            this.app = app == null ? "" : app;
            this.title = title == null ? "" : title;
            this.artist = artist == null ? "" : artist;
            this.album = album == null ? "" : album;
            this.basePosMs = basePosMs;
            this.durationMs = durationMs;
            this.playing = playing;
            this.capturedNanos = System.nanoTime();
            this.coverSeq = coverSeq;
        }

        public String key() {
            return title + "|" + artist;
        }

        public long livePositionMs() {
            if (basePosMs < 0L) return -1L;
            if (!playing) return basePosMs;
            long elapsed = (System.nanoTime() - capturedNanos) / 1_000_000L;
            long pos = basePosMs + Math.max(0L, elapsed);
            return durationMs > 0L ? Math.min(durationMs, pos) : pos;
        }
    }

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    private static final Pattern LRC_PATTERN = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)]");
    private static final Map<String, List<LyricLine>> LYRICS_CACHE = Collections.synchronizedMap(new HashMap<String, List<LyricLine>>());

    private static final String PS_SCRIPT =
            "$ErrorActionPreference = 'SilentlyContinue'\n"
            + "[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false\n"
            + "function Out-Line($l) { try { [Console]::Out.WriteLine($l); [Console]::Out.Flush() } catch { exit } }\n"
            + "$mgr = $null\n"
            + "try {\n"
            + "  Add-Type -AssemblyName System.Runtime.WindowsRuntime\n"
            + "  $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]\n"
            + "  function Await($op, $type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $null = $t.Wait(-1); $t.Result }\n"
            + "  $null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]\n"
            + "  $null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]\n"
            + "  $null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime]\n"
            + "  $asStream = ([System.IO.WindowsRuntimeStreamExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsStreamForRead' -and $_.GetParameters().Count -eq 1 })[0]\n"
            + "  $mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])\n"
            + "} catch {}\n"
            + "$cmdFile = Join-Path $PSScriptRoot 'media-cmd.txt'\n"
            + "$coverFile = Join-Path $PSScriptRoot 'cover.img'\n"
            + "$script:coverKey = ''\n"
            + "$script:coverId = 0\n"
            + "function Pick-Session {\n"
            + "  if ($null -eq $mgr) { return $null }\n"
            + "  $cur = $mgr.GetCurrentSession()\n"
            + "  if ($null -ne $cur) {\n"
            + "    $st = $cur.GetPlaybackInfo().PlaybackStatus.ToString()\n"
            + "    if ($st -eq 'Playing') { return $cur }\n"
            + "  }\n"
            + "  foreach ($s in $mgr.GetSessions()) {\n"
            + "    if ($s.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing') { return $s }\n"
            + "  }\n"
            + "  return $cur\n"
            + "}\n"
            + "function Do-Cmd($c) {\n"
            + "  $s = Pick-Session\n"
            + "  if ($null -eq $s) { return }\n"
            + "  try {\n"
            + "    if ($c -eq 'toggle') { $null = $s.TryTogglePlayPauseAsync() }\n"
            + "    elseif ($c -eq 'next') { $null = $s.TrySkipNextAsync() }\n"
            + "    elseif ($c -eq 'prev') { $null = $s.TrySkipPreviousAsync() }\n"
            + "  } catch {}\n"
            + "}\n"
            + "function Read-Now {\n"
            + "  $s = Pick-Session\n"
            + "  if ($null -ne $s) {\n"
            + "    $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])\n"
            + "    if ($null -ne $p -and -not [string]::IsNullOrEmpty($p.Title)) {\n"
            + "      $tl = $s.GetTimelineProperties()\n"
            + "      $playing = ($s.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing')\n"
            + "      $pos = [long]$tl.Position.TotalMilliseconds\n"
            + "      $dur = [long]$tl.EndTime.TotalMilliseconds\n"
            + "      if ($dur -le 0) { $pos = -1 }\n"
            + "      elseif ($playing) {\n"
            + "        $d = [long]([DateTimeOffset]::Now - $tl.LastUpdatedTime).TotalMilliseconds\n"
            + "        if ($d -gt 0 -and $d -lt $dur) { $pos += $d }\n"
            + "      }\n"
            + "      $key = [string]$p.Title + '|' + [string]$p.Artist\n"
            + "      if ($key -ne $script:coverKey) {\n"
            + "        $script:coverKey = $key\n"
            + "        try {\n"
            + "          if ($null -ne $p.Thumbnail -and $null -ne $asStream) {\n"
            + "            $rs = Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])\n"
            + "            $ns = $asStream.Invoke($null, @($rs))\n"
            + "            $tmp = $coverFile + '.tmp'\n"
            + "            $fs = [System.IO.File]::Create($tmp)\n"
            + "            $ns.CopyTo($fs); $fs.Close(); $ns.Close()\n"
            + "            Move-Item -LiteralPath $tmp -Destination $coverFile -Force\n"
            + "            $script:coverId++\n"
            + "          } else { $script:coverId = -[Math]::Abs($script:coverId) - 1 }\n"
            + "        } catch { $script:coverId = -[Math]::Abs($script:coverId) - 1 }\n"
            + "      }\n"
            + "      return [ordered]@{ app = [string]$s.SourceAppUserModelId; title = [string]$p.Title; artist = [string]$p.Artist; album = [string]$p.AlbumTitle; pos = $pos; dur = $dur; playing = $playing; cover = $script:coverId }\n"
            + "    }\n"
            + "  }\n"
            + "  $proc = Get-Process -Name Spotify -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -like '* - *' } | Select-Object -First 1\n"
            + "  if ($null -ne $proc) {\n"
            + "    $t = $proc.MainWindowTitle; $i = $t.IndexOf(' - ')\n"
            + "    return [ordered]@{ app = 'Spotify.exe'; title = $t.Substring($i + 3); artist = $t.Substring(0, $i); album = ''; pos = -1; dur = 0; playing = $true; cover = -1 }\n"
            + "  }\n"
            + "  return $null\n"
            + "}\n"
            + "while ($true) {\n"
            + "  $o = Read-Now\n"
            + "  if ($null -eq $o) { Out-Line '{}' } else { Out-Line ($o | ConvertTo-Json -Compress) }\n"
            + "  for ($w = 0; $w -lt 5; $w++) {\n"
            + "    if (Test-Path -LiteralPath $cmdFile) {\n"
            + "      $cmd = (Get-Content -LiteralPath $cmdFile -Raw).Trim()\n"
            + "      Remove-Item -LiteralPath $cmdFile -Force\n"
            + "      Do-Cmd $cmd\n"
            + "      break\n"
            + "    }\n"
            + "    Start-Sleep -Milliseconds 100\n"
            + "  }\n"
            + "}\n";

    private static volatile boolean started;
    private static volatile Process psProc;
    private static volatile File workDir;
    private static volatile TrackState currentTrack;
    private static volatile String lastTrackKey = "";
    private static volatile List<LyricLine> currentLyrics = Collections.emptyList();
    private static volatile boolean fetchingLyrics;

    /* Cover texture state (uploaded on render thread) */
    private static volatile int uploadedCoverSeq = -999;
    private static ResourceLocation coverTexLoc;
    private static ResourceLocation coverCircleTexLoc;
    private static int coverDominantRgb = 0xFFE8ECF4;

    public static int coverAccentRgb() {
        return coverDominantRgb;
    }

    private MediaBridge() {
    }

    public static void ensureStarted() {
        if (started || !WINDOWS) return;
        synchronized (MediaBridge.class) {
            if (started) return;
            started = true;
            Thread t = new Thread(MediaBridge::runLoop, "MixClient-MediaBridge");
            t.setDaemon(true);
            t.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                Process p = psProc;
                if (p != null) {
                    try { p.destroyForcibly(); } catch (Throwable ignored) {}
                }
            }));
        }
    }

    public static TrackState current() {
        return currentTrack;
    }

    public static List<LyricLine> lyrics() {
        return currentLyrics;
    }

    public static boolean isFetchingLyrics() {
        return fetchingLyrics;
    }

    public static void sendCommand(String cmd) {
        File dir = workDir;
        if (dir == null || cmd == null) return;
        try {
            File f = new File(dir, "media-cmd.txt");
            Files.write(f.toPath(), cmd.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
        }
    }

    private static void ensureCoverUploaded() {
        TrackState ts = currentTrack;
        if (ts == null || ts.coverSeq <= 0) return;
        if (ts.coverSeq == uploadedCoverSeq) return;
        uploadedCoverSeq = ts.coverSeq;
        coverTexLoc = null;
        coverCircleTexLoc = null;
        File dir = workDir;
        if (dir == null) return;
        File imgFile = new File(dir, "cover.img");
        if (!imgFile.isFile()) return;
        try {
            BufferedImage bi = ImageIO.read(imgFile);
            if (bi == null) return;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.getTextureManager() == null) return;
            coverTexLoc = uploadLinearCover(mc, "mixclient_media_cover", makeRoundedSquareCover(bi));
            coverCircleTexLoc = uploadLinearCover(mc, "mixclient_media_cover_circle", makeCircularCover(bi));
            coverDominantRgb = extractDominantAccent(bi);
        } catch (Throwable ignored) {
        }
    }

    private static BufferedImage makeRoundedSquareCover(BufferedImage src) {
        int sz = 128;
        BufferedImage out = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(java.awt.Color.WHITE);
        g.fill(new java.awt.geom.RoundRectangle2D.Float(0, 0, sz, sz, 28.0f, 28.0f));
        g.setComposite(java.awt.AlphaComposite.SrcIn);
        int sw = src.getWidth(), sh = src.getHeight();
        int side = Math.min(sw, sh);
        int sx = (sw - side) / 2, sy = (sh - side) / 2;
        g.drawImage(src, 0, 0, sz, sz, sx, sy, sx + side, sy + side, null);
        g.dispose();
        return out;
    }

    private static int extractDominantAccent(BufferedImage bi) {
        int w = bi.getWidth(), h = bi.getHeight();
        if (w <= 0 || h <= 0) return 0xFFE8ECF4;
        long sr = 0, sg = 0, sb = 0, count = 0;
        int stepX = Math.max(1, w / 10);
        int stepY = Math.max(1, h / 10);
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int rgb = bi.getRGB(x, y);
                int r = (rgb >>> 16) & 0xFF;
                int g = (rgb >>> 8) & 0xFF;
                int b = rgb & 0xFF;
                int max = Math.max(r, Math.max(g, b));
                int min = Math.min(r, Math.min(g, b));
                int weight = 1 + (max - min) / 24;
                sr += (long) r * weight;
                sg += (long) g * weight;
                sb += (long) b * weight;
                count += weight;
            }
        }
        if (count <= 0) return 0xFFE8ECF4;
        float[] hsb = java.awt.Color.RGBtoHSB(
                (int) Math.min(255, sr / count),
                (int) Math.min(255, sg / count),
                (int) Math.min(255, sb / count), null);
        return 0xFF000000 | (java.awt.Color.HSBtoRGB(hsb[0], Math.max(0.28f, Math.min(0.85f, hsb[1] * 1.25f)), Math.max(0.78f, hsb[2])) & 0x00FFFFFF);
    }

    private static ResourceLocation uploadLinearCover(Minecraft mc, String key, BufferedImage img) {
        DynamicTexture dyn = new DynamicTexture(img);
        ResourceLocation loc = mc.getTextureManager().getDynamicTextureLocation(key, dyn);
        mc.getTextureManager().bindTexture(loc);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return loc;
    }

    private static BufferedImage makeCircularCover(BufferedImage src) {
        int sz = 128;
        BufferedImage out = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setClip(new Ellipse2D.Float(1f, 1f, sz - 2f, sz - 2f));
        int sw = src.getWidth();
        int sh = src.getHeight();
        int crop = Math.min(sw, sh);
        int sx = (sw - crop) / 2;
        int sy = (sh - crop) / 2;
        g.drawImage(src, 0, 0, sz, sz, sx, sy, sx + crop, sy + crop, null);
        g.dispose();
        return out;
    }

    /** Renders the live square album cover (if available) on the OpenGL render thread. */
    public static boolean drawCover(float x, float y, float size) {
        ensureCoverUploaded();
        if (coverTexLoc == null) return false;
        Minecraft.getMinecraft().getTextureManager().bindTexture(coverTexLoc);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + size, 0.0D).tex(0.0D, 1.0D).endVertex();
        wr.pos(x + size, y + size, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(x + size, y, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(x, y, 0.0D).tex(0.0D, 0.0D).endVertex();
        tess.draw();
        return true;
    }

    /** Renders the live anti-aliased circular album cover with optional smooth rotation. */
    public static boolean drawCircularCover(float x, float y, float size, float angleDeg) {
        ensureCoverUploaded();
        if (coverCircleTexLoc == null) return false;
        Minecraft.getMinecraft().getTextureManager().bindTexture(coverCircleTexLoc);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.pushMatrix();
        float half = size * 0.5F;
        GlStateManager.translate(x + half, y + half, 0.0F);
        if (Math.abs(angleDeg) > 0.01F) {
            GlStateManager.rotate(angleDeg, 0.0F, 0.0F, 1.0F);
        }
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(-half, half, 0.0D).tex(0.0D, 1.0D).endVertex();
        wr.pos(half, half, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(half, -half, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(-half, -half, 0.0D).tex(0.0D, 0.0D).endVertex();
        tess.draw();
        GlStateManager.popMatrix();
        GlStateManager.enableAlpha();
        return true;
    }

    private static void runLoop() {
        try {
            File base = new File(System.getProperty("java.io.tmpdir"), "mixclient-media");
            base.mkdirs();
            workDir = base;
            File psFile = new File(base, "media-bridge.ps1");
            Files.write(psFile.toPath(), PS_SCRIPT.getBytes(StandardCharsets.UTF_8));

            ProcessBuilder pb = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-ExecutionPolicy", "Bypass", "-File", psFile.getAbsolutePath());
            pb.redirectErrorStream(false);
            Process p = pb.start();
            psProc = p;

            JsonParser parser = new JsonParser();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || !line.startsWith("{")) continue;
                    try {
                        JsonObject o = parser.parse(line).getAsJsonObject();
                        if (!o.has("title") || o.get("title").isJsonNull()) {
                            currentTrack = null;
                            continue;
                        }
                        String title = getStr(o, "title");
                        if (title.isEmpty()) {
                            currentTrack = null;
                            continue;
                        }
                        String artist = getStr(o, "artist");
                        String album = getStr(o, "album");
                        String app = getStr(o, "app");
                        long pos = o.has("pos") && !o.get("pos").isJsonNull() ? o.get("pos").getAsLong() : -1L;
                        long dur = o.has("dur") && !o.get("dur").isJsonNull() ? o.get("dur").getAsLong() : 0L;
                        boolean playing = o.has("playing") && !o.get("playing").isJsonNull() && o.get("playing").getAsBoolean();
                        int cover = o.has("cover") && !o.get("cover").isJsonNull() ? o.get("cover").getAsInt() : -1;

                        TrackState next = new TrackState(app, title, artist, album, pos, dur, playing, cover);
                        currentTrack = next;
                        String k = next.key();
                        if (!k.equals(lastTrackKey)) {
                            lastTrackKey = k;
                            fetchLyricsAsync(next);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable err) {
            MixClientOrnithe.LOGGER.warn("[MixClient] MediaBridge stopped: {}", err.getMessage());
        }
    }

    private static void fetchLyricsAsync(final TrackState track) {
        final String key = track.key();
        List<LyricLine> cached = LYRICS_CACHE.get(key);
        if (cached != null) {
            currentLyrics = cached;
            fetchingLyrics = false;
            return;
        }
        currentLyrics = Collections.emptyList();
        fetchingLyrics = true;
        Thread worker = new Thread(() -> {
            List<LyricLine> result = Collections.emptyList();
            try {
                result = fetchFromLrclib(track);
            } catch (Throwable ignored) {
            }
            LYRICS_CACHE.put(key, result);
            if (key.equals(lastTrackKey)) {
                currentLyrics = result;
                fetchingLyrics = false;
            }
        }, "MixClient-LyricsFetch");
        worker.setDaemon(true);
        worker.start();
    }

    private static List<LyricLine> fetchFromLrclib(TrackState track) throws Exception {
        String title = track.title.trim();
        String artist = track.artist.trim();
        String synced = null;
        JsonParser parser = new JsonParser();

        StringBuilder u = new StringBuilder("https://lrclib.net/api/get?track_name=");
        u.append(enc(title)).append("&artist_name=").append(enc(artist));
        if (!track.album.isEmpty()) u.append("&album_name=").append(enc(track.album));
        if (track.durationMs > 0L) u.append("&duration=").append(Math.round(track.durationMs / 1000.0D));

        String body = httpGet(u.toString());
        if (body != null) {
            JsonObject o = parser.parse(body).getAsJsonObject();
            synced = getStr(o, "syncedLyrics");
        }
        if (synced == null || synced.isEmpty()) {
            String clean = title.replaceAll("\\s*[-–]\\s.*$", "").replaceAll("\\s*[(\\[].*?[)\\]]", "").trim();
            String sBody = httpGet("https://lrclib.net/api/search?track_name=" + enc(clean) + "&artist_name=" + enc(artist));
            if (sBody != null) {
                JsonArray arr = parser.parse(sBody).getAsJsonArray();
                for (JsonElement el : arr) {
                    if (!el.isJsonObject()) continue;
                    String cand = getStr(el.getAsJsonObject(), "syncedLyrics");
                    if (!cand.isEmpty()) {
                        synced = cand;
                        break;
                    }
                }
            }
        }
        return parseLrc(synced);
    }

    private static List<LyricLine> parseLrc(String raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        List<LyricLine> lines = new ArrayList<>();
        for (String row : raw.split("\n")) {
            Matcher m = LRC_PATTERN.matcher(row);
            List<Long> times = new ArrayList<>();
            int lastEnd = 0;
            while (m.find()) {
                long min = Long.parseLong(m.group(1));
                double sec = Double.parseDouble(m.group(2).replace(':', '.'));
                times.add(min * 60_000L + Math.round(sec * 1000.0D));
                lastEnd = m.end();
            }
            if (times.isEmpty()) continue;
            String text = row.substring(lastEnd).replaceAll("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>", "").trim();
            if (text.isEmpty()) continue;
            for (Long t : times) {
                lines.add(new LyricLine(t, text));
            }
        }
        Collections.sort(lines);
        return lines;
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "MixClient/2.0 (lrclib)");
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) baos.write(buf, 0, n);
                return new String(baos.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s == null ? "" : s, "UTF-8");
    }

    private static String getStr(JsonObject o, String key) {
        return (o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsString() : "";
    }
}
