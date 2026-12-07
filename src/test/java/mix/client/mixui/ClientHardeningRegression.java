package mix.client.mixui;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.badge.BadgeManager;
import mix.client.mixui.management.account.microsoft.MicrosoftAuthentication;
import mix.client.mixui.management.color.ColorManager;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.asset.AssetManager;
import mix.launcher.GameLauncher;

public final class ClientHardeningRegression {
    private static int checks;

    public static void main(String[] args) throws Exception {
        // #4: NanoVG bounded color cache evicts oldest entries without exceeding MAX_COLOR_CACHE
        Map<Integer, Object> cache = NanoVGManager.createBoundedColorCache();
        for (int i = 0; i < NanoVGManager.MAX_COLOR_CACHE + 150; i++) {
            cache.put(i, Integer.valueOf(i));
        }
        check("NanoVG color cache stays bounded at MAX_COLOR_CACHE", cache.size() == NanoVGManager.MAX_COLOR_CACHE);
        check("NanoVG color cache evicts oldest keys", !cache.containsKey(0) && cache.containsKey(NanoVGManager.MAX_COLOR_CACHE + 149));

        // #5: AssetManager rejects non-positive GL texture IDs before touching native NanoVG
        AssetManager assets = new AssetManager();
        check("AssetManager rejects texture ID 0", !assets.loadImage(0L, 0, 64, 64));
        check("AssetManager rejects negative texture ID", !assets.loadImage(0L, -5, 64, 64));

        // #11: MicrosoftAuthentication.extractAuthorizationCode handles multi-param and malformed URLs
        check("extractAuthorizationCode handles single code param",
                "M.C501_ABC".equals(MicrosoftAuthentication.extractAuthorizationCode(
                        new URL("https://login.live.com/oauth20_desktop.srf?code=M.C501_ABC"))));
        check("extractAuthorizationCode handles code surrounded by other params and URL encoding",
                "abc+def/123".equals(MicrosoftAuthentication.extractAuthorizationCode(
                        new URL("https://login.live.com/oauth20_desktop.srf?lc=1033&code=abc%2Bdef%2F123&state=ok"))));
        check("extractAuthorizationCode returns null when code is missing",
                MicrosoftAuthentication.extractAuthorizationCode(
                        new URL("https://login.live.com/oauth20_desktop.srf?error=access_denied")) == null);
        check("extractAuthorizationCode returns null on null or queryless URL",
                MicrosoftAuthentication.extractAuthorizationCode(null) == null
                        && MicrosoftAuthentication.extractAuthorizationCode(new URL("https://login.live.com/oauth20_desktop.srf")) == null);

        // #12: NanoVGManager.limitText guards edge widths and guarantees truncated text fits maxWidth
        check("limitText handles null and empty safely",
                "".equals(NanoVGManager.limitText(null, 100F, s -> s.length() * 10D))
                        && "".equals(NanoVGManager.limitText("", 100F, s -> s.length() * 10D)));
        check("limitText handles non-positive and NaN widths without throwing",
                "".equals(NanoVGManager.limitText("Hello World", 0F, s -> s.length() * 10D))
                        && "".equals(NanoVGManager.limitText("Hello World", -50F, s -> s.length() * 10D))
                        && "".equals(NanoVGManager.limitText("Hello World", Float.NaN, s -> s.length() * 10D)));
        check("limitText preserves text that fits",
                "MixClient".equals(NanoVGManager.limitText("MixClient", 90F, s -> s.length() * 10D)));
        String truncated = NanoVGManager.limitText("MixClientVeryLongTitle", 100F, s -> s.length() * 10D);
        check("limitText appends ellipsis and never exceeds maxWidth",
                "MixClie...".equals(truncated) && truncated.length() * 10D <= 100D);
        check("limitText returns empty when width is smaller than ellipsis",
                "".equals(NanoVGManager.limitText("Hello", 20F, s -> s.length() * 10D)));

        // #13: GameLauncher Zip Slip protection and log rotation
        File tempDir = Files.createTempDirectory("mix-hardening-").toFile();
        try {
            File okEntry = GameLauncher.resolveZipEntryTarget(tempDir, "lwjgl64.dll");
            check("resolveZipEntryTarget accepts safe relative entry",
                    okEntry.getParentFile().getCanonicalFile().equals(tempDir.getCanonicalFile()));
            File nestedEntry = GameLauncher.resolveZipEntryTarget(tempDir, "sub/native.dll");
            check("resolveZipEntryTarget accepts nested relative entry",
                    nestedEntry.getCanonicalPath().startsWith(tempDir.getCanonicalPath() + File.separator));

            for (String bad : new String[] { "../escape.dll", "a/../../escape.dll", "", "bad\0name.dll" }) {
                boolean threw = false;
                try {
                    GameLauncher.resolveZipEntryTarget(tempDir, bad);
                } catch (IOException expected) {
                    threw = true;
                }
                check("resolveZipEntryTarget rejects traversal/invalid entry: " + bad.replace('\0', '?'), threw);
            }

            File log = new File(tempDir, "latest.log");
            Files.write(log.toPath(), "small".getBytes(StandardCharsets.UTF_8));
            check("rotateLogIfNeeded leaves small log intact", !GameLauncher.rotateLogIfNeeded(log, 1024L) && log.isFile());

            byte[] big = new byte[2048];
            Files.write(log.toPath(), big);
            check("rotateLogIfNeeded moves oversized log to previous.log",
                    GameLauncher.rotateLogIfNeeded(log, 1024L)
                            && !log.exists()
                            && new File(tempDir, "previous.log").length() == 2048L);
        } finally {
            deleteRecursively(tempDir);
        }

        // Accent theme sync: launcher whitelist + in-game ColorManager mapping
        check("GameLauncher.normalizeAccentTheme accepts valid themes case-insensitively",
                "cobalt".equals(GameLauncher.normalizeAccentTheme("  Cobalt "))
                        && "silver".equals(GameLauncher.normalizeAccentTheme("silver"))
                        && "amber".equals(GameLauncher.normalizeAccentTheme("AMBER")));
        check("GameLauncher.normalizeAccentTheme rejects unknown or null themes",
                GameLauncher.normalizeAccentTheme(null) == null
                        && GameLauncher.normalizeAccentTheme("") == null
                        && GameLauncher.normalizeAccentTheme("neon;rm") == null);

        ColorManager colorManager = new ColorManager();
        String[][] themePairs = {
                { "silver", "Default" },
                { "cobalt", "Cobalt Pulse" },
                { "emerald", "Emerald Mint" },
                { "amethyst", "Amethyst Glow" },
                { "crimson", "Crimson Pulse" },
                { "amber", "Solar Amber" }
        };
        for (String[] pair : themePairs) {
            check("ColorManager maps launcher theme " + pair[0] + " to " + pair[1],
                    colorManager.applyLauncherAccent(pair[0])
                            && pair[1].equals(colorManager.getCurrentColor().getName()));
        }
        check("ColorManager ignores unknown/null launcher accent without overriding current color",
                !colorManager.applyLauncherAccent("invalid")
                        && !colorManager.applyLauncherAccent(null)
                        && "Solar Amber".equals(colorManager.getCurrentColor().getName()));

        File badgeDir = Files.createTempDirectory("mix-badges-").toFile();
        try {
            File badgeFile = new File(badgeDir, "badge.json");
            BadgeManager badges = new BadgeManager(badgeFile, "founder");
            check("Badge catalogue has nine stable entries", badges.badges().size() == 9);
            check("Launch selection reaches the badge manager", "founder".equals(badges.current().id));
            for (mix.client.mixui.management.badge.Badge badge : badges.badges()) {
                check("Launcher accepts badge " + badge.id,
                        badge.id.equals(GameLauncher.normalizeBadge(badge.id.toUpperCase(java.util.Locale.ROOT))));
            }
            check("Launcher rejects unknown badge ids", GameLauncher.normalizeBadge("unknown") == null
                    && GameLauncher.normalizeBadge(null) == null);
            badges.wear(badges.byId("champion"));
            check("Badge replacement is saved", "champion".equals(new BadgeManager(badgeFile, null).current().id));
            badges.wear(null);
            check("Badge removal survives restart", new BadgeManager(badgeFile, null).current() == null
                    && new String(Files.readAllBytes(badgeFile.toPath()), StandardCharsets.UTF_8).contains("null"));
            new BadgeManager(badgeFile, "beta");
            check("Explicit none overrides a saved selection", new BadgeManager(badgeFile, "none").current() == null);
            check("Unknown badge lookup is empty", badges.byId("unknown") == null);
        } finally {
            deleteRecursively(badgeDir);
        }

        // ModMenuTheme luminance contrast helper picks dark ink on light accents and white on deep accents
        Color darkInk = ModMenuTheme.onColor(new Color(252, 211, 77)); // Solar Amber
        Color lightInk = ModMenuTheme.onColor(new Color(59, 130, 246)); // Deep Cobalt
        check("ModMenuTheme.onColor chooses dark ink for bright accents (Amber/Silver)",
                darkInk.getRed() < 40 && ModMenuTheme.onColor(new Color(210, 221, 232)).getRed() < 40);
        check("ModMenuTheme.onColor chooses white ink for dark/deep accents",
                Color.WHITE.equals(lightInk) && Color.WHITE.equals(ModMenuTheme.onColor(null)));

        System.out.println("CLIENT HARDENING REGRESSION OK: " + checks + " checks");
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }

    private static void check(String label, boolean value) {
        if (!value) throw new AssertionError(label);
        checks++;
        System.out.println("  ok " + label);
    }
}
