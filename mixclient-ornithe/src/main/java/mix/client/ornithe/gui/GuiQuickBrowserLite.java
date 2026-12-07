package mix.client.ornithe.gui;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.ToastManager;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Lightweight zero-native in-game Quick Browser overlay for Mix Client (Ornithe Fabric).
 */
public class GuiQuickBrowserLite extends GuiScreen {

    private static final String[][] BOOKMARKS = {
            { "YouTube", "https://www.youtube.com" },
            { "Spotify", "https://open.spotify.com" },
            { "NameMC", "https://namemc.com" },
            { "Hypixel", "https://hypixel.net" },
            { "Google", "https://www.google.com" }
    };
    private static final Pattern TITLE_RE = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final UiRenderer ui = new GlCompatUiRenderer();
    private String currentUrl = "https://namemc.com";
    private volatile String pageTitle = "Mix Quick Browser";
    private volatile List<String> previewLines = new ArrayList<>();
    private volatile boolean loading;
    private float px, py, pw, ph;

    @Override
    public void initGui() {
        fetchUrl(currentUrl);
    }

    private void fetchUrl(String urlStr) {
        currentUrl = urlStr;
        loading = true;
        pageTitle = "Loading " + urlStr + "...";
        previewLines = new ArrayList<>();
        Thread t = new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null && sb.length() < 48000) {
                        sb.append(line).append(' ');
                    }
                }
                String html = sb.toString();
                Matcher m = TITLE_RE.matcher(html);
                String title = m.find() ? m.group(1).replaceAll("\\s+", " ").trim() : urlStr;
                String plain = html
                        .replaceAll("(?is)<script.*?</script>", " ")
                        .replaceAll("(?is)<style.*?</style>", " ")
                        .replaceAll("<[^>]+>", " ")
                        .replaceAll("&nbsp;", " ")
                        .replaceAll("&amp;", "&")
                        .replaceAll("\\s+", " ").trim();
                List<String> lines = new ArrayList<>();
                int maxChars = 66;
                for (int i = 0; i < Math.min(plain.length(), 720); i += maxChars) {
                    lines.add(plain.substring(i, Math.min(plain.length(), i + maxChars)).trim());
                }
                pageTitle = title;
                previewLines = lines;
            } catch (Throwable err) {
                pageTitle = "Could not preview (" + err.getClass().getSimpleName() + ")";
                List<String> errLines = new ArrayList<>();
                errLines.add("Click 'Open External' to launch this page in your system browser.");
                previewLines = errLines;
            } finally {
                loading = false;
            }
        }, "MixClient-QuickBrowser");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ui.setScissorTransform(0, 0, 1);
        ui.rect(0, 0, width, height, 0x55080B12);

        pw = Math.min(410, width - 24);
        ph = Math.min(240, height - 28);
        px = (width - pw) * 0.5f;
        py = (height - ph) * 0.5f;

        ui.dropShadow(px, py, pw, ph, 10, 12, 4, 0x77000000);
        ui.glassCard(px, py, pw, ph, 10, false, false, 0.96f);

        ui.titleText("Quick Browser", px + 14, py + 10, UiTheme.TEXT, false);
        float extW = 84f;
        float extX = px + pw - extW - 12f;
        float extY = py + 9f;
        boolean extHov = mouseX >= extX && mouseX <= extX + extW && mouseY >= extY && mouseY <= extY + 18f;
        ui.roundedHGradient(extX, extY, extW, 18f, 5f,
                extHov ? UiTheme.blend(UiTheme.accent(), 0xFFFFFFFF, 0.14f) : UiTheme.accent(),
                UiTheme.accentSecondary());
        ui.smallCentered("Open External", extX + extW * 0.5f, extY + 5f, UiTheme.onAccent(), false);

        /* Bookmark pills */
        float bx = px + 14f;
        float by = py + 32f;
        for (String[] bm : BOOKMARKS) {
            float bw = ui.smallWidth(bm[0]) + 14f;
            boolean active = bm[1].equals(currentUrl);
            boolean hov = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + 16f;
            ui.roundedRect(bx, by, bw, 16f, 4f, active ? UiTheme.accentSoft() : (hov ? 0x28FFFFFF : 0x16FFFFFF));
            if (active) ui.roundedOutline(bx, by, bw, 16f, 4f, UiTheme.accent());
            ui.smallCentered(bm[0], bx + bw * 0.5f, by + 4f, active ? UiTheme.accent() : UiTheme.TEXT, false);
            bx += bw + 5f;
        }

        /* URL & Content Card */
        float cy = py + 54f;
        float ch = ph - 66f;
        ui.roundedRect(px + 14f, cy, pw - 28f, ch, 6f, 0xAA0D1018);
        ui.roundedOutline(px + 14f, cy, pw - 28f, ch, 6f, 0x2AFFFFFF);

        ui.text(UiTheme.fit(ui, pageTitle, Math.round(pw - 44f), false), px + 22f, cy + 8f, UiTheme.accent(), false);
        ui.smallText(UiTheme.fit(ui, currentUrl, Math.round(pw - 44f), true), px + 22f, cy + 21f, UiTheme.TEXT_MUTED, false);

        float ly = cy + 36f;
        List<String> lines = previewLines;
        if (loading) {
            ui.smallText("Fetching page...", px + 22f, ly, UiTheme.TEXT_MUTED, false);
        } else {
            for (String line : lines) {
                if (ly > cy + ch - 14f) break;
                ui.smallText(UiTheme.fit(ui, line, Math.round(pw - 44f), true), px + 22f, ly, UiTheme.TEXT, false);
                ly += 11f;
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) return;
        float extW = 84f;
        float extX = px + pw - extW - 12f;
        float extY = py + 9f;
        if (mouseX >= extX && mouseX <= extX + extW && mouseY >= extY && mouseY <= extY + 18f) {
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(new URI(currentUrl));
                    ToastManager.push(ToastManager.Type.INFO, "Web Browser", "Opened " + currentUrl);
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        float bx = px + 14f;
        float by = py + 32f;
        for (String[] bm : BOOKMARKS) {
            float bw = ui.smallWidth(bm[0]) + 14f;
            if (mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + 16f) {
                fetchUrl(bm[1]);
                return;
            }
            bx += bw + 5f;
        }
        if (mouseX < px || mouseX > px + pw || mouseY < py || mouseY > py + ph) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
