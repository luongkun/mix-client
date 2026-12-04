package mix.client.ornithe;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

import mix.client.ornithe.debug.SelfCheck;
import mix.client.ornithe.gui.GuiEditHudLite;
import mix.client.ornithe.gui.GuiModMenuLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import mix.client.shared.ProfileNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Shared Mix Client runtime for Ornithe Fabric + Vulkan (Phase 2.2 / 2.3):
 * per-profile persistence, Launcher Accent Theme sync, draggable Liquid Glass HUD
 * widgets, live CPS/Ping/Keystrokes, ToggleSprint, Fullbright, Zoom, NoHurtCam,
 * TimeChanger, and Scoreboard toggle — all painted through {@link UiRenderer}.
 */
public final class MixLite {

    public static final String NAME = "Mix Client";
    public static final String VERSION = "2.0.0-ornithe";

    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String[] CARDINALS = { "S", "SW", "W", "NW", "N", "NE", "E", "SE" };

    public enum Category {
        ALL("All"),
        HUD("HUD"),
        PVP("PvP");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    public enum Module {
        WATERMARK("Watermark", "Client & Vulkan badge", Category.HUD, true, true, 6, 6),
        FPS("FPS Counter", "Live frames per second", Category.HUD, true, true, 6, 26),
        COORDINATES("Coordinates", "XYZ position & direction", Category.HUD, true, true, 6, 44),
        CPS("CPS Counter", "Left & right clicks per sec", Category.HUD, true, true, 6, 62),
        PING("Ping Display", "Server latency in ms", Category.HUD, true, true, 6, 80),
        CLOCK("Clock", "Local 24-hour clock", Category.HUD, true, false, 6, 98),
        KEYSTROKES("Keystrokes", "WASD, LMB, RMB & Space", Category.HUD, true, true, 6, 118),
        SPRINT_HUD("Sprint Status", "ToggleSprint indicator", Category.HUD, true, true, 6, 198),
        TOGGLE_SPRINT("ToggleSprint", "Auto-sprint while moving", Category.PVP, false, true, 0, 0),
        FULLBRIGHT("Fullbright", "Max brightness in dark areas", Category.PVP, false, true, 0, 0),
        ZOOM("Zoom (Hold C)", "Smooth 4x optical zoom", Category.PVP, false, true, 0, 0),
        NO_HURT_CAM("NoHurtCam", "Remove damage screen shake", Category.PVP, false, true, 0, 0),
        TIME_CHANGER("Daylight Lock", "Lock visual world time to noon", Category.PVP, false, false, 0, 0),
        HIDE_SCOREBOARD("Hide Scoreboard", "Hide sidebar scoreboard", Category.PVP, false, false, 0, 0);

        public final String label;
        public final String description;
        public final Category category;
        public final boolean hudWidget;
        public final boolean defaultEnabled;
        public final int defaultX;
        public final int defaultY;

        Module(String label, String description, Category category, boolean hudWidget,
               boolean defaultEnabled, int defaultX, int defaultY) {
            this.label = label;
            this.description = description;
            this.category = category;
            this.hudWidget = hudWidget;
            this.defaultEnabled = defaultEnabled;
            this.defaultX = defaultX;
            this.defaultY = defaultY;
        }
    }

    private static final MixLite INSTANCE = new MixLite();

    private final Map<Module, Boolean> modules = new LinkedHashMap<>();
    private final Map<Module, Integer> hudX = new EnumMap<>(Module.class);
    private final Map<Module, Integer> hudY = new EnumMap<>(Module.class);
    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private final UiRenderer renderer = new GlCompatUiRenderer();

    private boolean initialised;
    private String profileName = "Default";
    private File config;
    private boolean modMenuKeyDown;
    private boolean zoomActive;
    private boolean savedSmoothCamera;
    private float zoomFactor = 1.0f;
    private Float savedGamma;
    private int ticks;

    private MixLite() {
        for (Module module : Module.values()) {
            modules.put(module, module.defaultEnabled);
            if (module.hudWidget) {
                hudX.put(module, module.defaultX);
                hudY.put(module, module.defaultY);
            }
        }
    }

    public static MixLite get() {
        return INSTANCE;
    }

    public synchronized void init() {
        if (initialised) return;
        initialised = true;
        UiTheme.applyAccent(System.getProperty("mixclient.accent"));
        profileName = ProfileNames.normalize(System.getProperty("mixclient.profile", "Default"));
        Minecraft mc = Minecraft.getMinecraft();
        File profilesDir = new File(mc.mcDataDir, "mixclient/ornithe/profiles");
        config = new File(profilesDir, profileName + ".properties");
        File legacy = new File(mc.mcDataDir, "mixclient/ornithe/lite.properties");
        if (!config.isFile() && "Default".equals(profileName) && legacy.isFile()) {
            loadFrom(legacy);
            save();
        } else {
            loadFrom(config);
        }
        MixClientOrnithe.LOGGER.info("[MixClient] MixLite ready (Ornithe) — profile={} accent={} modules={}",
                profileName, UiTheme.accentId(), enabledSummary());
    }

    public String profileName() {
        return profileName;
    }

    public boolean isEnabled(Module module) {
        return Boolean.TRUE.equals(modules.get(module));
    }

    public void toggle(Module module) {
        boolean next = !isEnabled(module);
        modules.put(module, next);
        if (module == Module.FULLBRIGHT && !next) {
            restoreGamma(Minecraft.getMinecraft());
        }
        if (module == Module.ZOOM && !next) {
            releaseZoom(Minecraft.getMinecraft());
        }
        save();
        MixClientOrnithe.LOGGER.info("[MixClient] module {} -> {}", module.label, next ? "on" : "off");
    }

    public int widgetX(Module module) {
        Integer value = hudX.get(module);
        return value != null ? value : module.defaultX;
    }

    public int widgetY(Module module) {
        Integer value = hudY.get(module);
        return value != null ? value : module.defaultY;
    }

    public void setWidgetPos(Module module, int x, int y) {
        if (!module.hudWidget) return;
        hudX.put(module, Math.max(2, x));
        hudY.put(module, Math.max(2, y));
    }

    public void resetHudLayout() {
        for (Module module : Module.values()) {
            if (module.hudWidget) {
                hudX.put(module, module.defaultX);
                hudY.put(module, module.defaultY);
            }
        }
        save();
    }

    public void saveConfig() {
        save();
    }

    public void recordLeftClick() {
        long now = System.currentTimeMillis();
        leftClicks.addLast(now);
        pruneClicks(leftClicks, now);
    }

    public void recordRightClick() {
        long now = System.currentTimeMillis();
        rightClicks.addLast(now);
        pruneClicks(rightClicks, now);
    }

    public int leftCps() {
        long now = System.currentTimeMillis();
        pruneClicks(leftClicks, now);
        return leftClicks.size();
    }

    public int rightCps() {
        long now = System.currentTimeMillis();
        pruneClicks(rightClicks, now);
        return rightClicks.size();
    }

    private static void pruneClicks(Deque<Long> queue, long now) {
        while (!queue.isEmpty() && now - queue.peekFirst() > 1000L) {
            queue.pollFirst();
        }
    }

    public float zoomFovMultiplier() {
        float target = zoomActive ? 0.25f : 1.0f;
        zoomFactor += (target - zoomFactor) * 0.28f;
        if (Math.abs(target - zoomFactor) < 0.002f) {
            zoomFactor = target;
        }
        return zoomFactor;
    }

    public String enabledSummary() {
        StringBuilder out = new StringBuilder();
        for (Module module : Module.values()) {
            if (isEnabled(module)) {
                if (out.length() > 0) out.append(", ");
                out.append(module.label);
            }
        }
        return out.length() == 0 ? "none" : out.toString();
    }

    /** Called once per client tick from the Minecraft mixin. */
    public void tick() {
        init();
        ticks++;
        Minecraft mc = Minecraft.getMinecraft();

        /* RShift opens Mod Menu in world */
        boolean down = Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        if (down && !modMenuKeyDown && mc.currentScreen == null && mc.theWorld != null) {
            mc.displayGuiScreen(new GuiModMenuLite());
        }
        modMenuKeyDown = down;

        /* ToggleSprint */
        if (mc.thePlayer != null && mc.currentScreen == null && isEnabled(Module.TOGGLE_SPRINT)) {
            GameSettings gs = mc.gameSettings;
            if (gs != null && gs.keyBindSprint != null) {
                KeyBinding.setKeyBindState(gs.keyBindSprint.getKeyCode(), true);
            }
        }

        /* Fullbright */
        if (mc.gameSettings != null) {
            if (isEnabled(Module.FULLBRIGHT)) {
                if (savedGamma == null) {
                    savedGamma = mc.gameSettings.gammaSetting;
                }
                if (mc.gameSettings.gammaSetting < 99.0f) {
                    mc.gameSettings.gammaSetting = 100.0f;
                }
            } else if (savedGamma != null) {
                restoreGamma(mc);
            }
        }

        /* Zoom (hold C in-game) */
        boolean wantZoom = isEnabled(Module.ZOOM) && mc.theWorld != null
                && mc.currentScreen == null && Keyboard.isKeyDown(Keyboard.KEY_C);
        if (wantZoom && !zoomActive) {
            zoomActive = true;
            if (mc.gameSettings != null) {
                savedSmoothCamera = mc.gameSettings.smoothCamera;
                mc.gameSettings.smoothCamera = true;
            }
        } else if (!wantZoom && zoomActive) {
            releaseZoom(mc);
        }
    }

    private void restoreGamma(Minecraft mc) {
        if (savedGamma != null && mc != null && mc.gameSettings != null) {
            mc.gameSettings.gammaSetting = savedGamma;
        }
        savedGamma = null;
    }

    private void releaseZoom(Minecraft mc) {
        if (zoomActive && mc != null && mc.gameSettings != null) {
            mc.gameSettings.smoothCamera = savedSmoothCamera;
        }
        zoomActive = false;
    }

    public int ticks() {
        return ticks;
    }

    /** HUD pass, called at the tail of {@code GuiIngame.renderGameOverlay}. */
    public void drawHud(Minecraft mc) {
        if (mc.thePlayer == null || mc.fontRendererObj == null) return;
        init();
        /* When Edit HUD screen is open, it renders interactive widgets itself. */
        if (mc.currentScreen instanceof GuiEditHudLite) return;
        if (mc.gameSettings != null && mc.gameSettings.showDebugInfo) return;

        for (Module module : Module.values()) {
            if (module.hudWidget && isEnabled(module)) {
                drawWidget(mc, module, false, false);
            }
        }
        SelfCheck.noteHudDrawn();
    }

    /** Measure [width, height] of a HUD widget in GUI pixels. */
    public int[] measureWidget(Minecraft mc, Module module) {
        UiRenderer r = renderer;
        switch (module) {
            case WATERMARK: {
                String badge = "VULKAN";
                int w = r.textWidth(NAME) + r.textWidth(badge) + 22;
                return new int[] { w, 16 };
            }
            case FPS: {
                String text = "FPS " + Minecraft.getDebugFPS();
                return new int[] { r.textWidth(text) + 12, 14 };
            }
            case COORDINATES: {
                String text = formatCoords(mc);
                return new int[] { r.textWidth(text) + 12, 14 };
            }
            case CPS: {
                String text = "CPS " + leftCps() + " | " + rightCps();
                return new int[] { r.textWidth(text) + 12, 14 };
            }
            case PING: {
                String text = formatPing(mc);
                return new int[] { r.textWidth(text) + 12, 14 };
            }
            case CLOCK: {
                String text = LocalTime.now().format(CLOCK_FMT);
                return new int[] { r.textWidth(text) + 12, 14 };
            }
            case KEYSTROKES:
                return new int[] { 70, 74 };
            case SPRINT_HUD: {
                String text = formatSprint(mc);
                return new int[] { r.textWidth(text) + 12, 14 };
            }
            default:
                return new int[] { 0, 0 };
        }
    }

    /** Draws a single HUD widget at its clamped position; used by both HUD and Edit HUD. */
    public void drawWidget(Minecraft mc, Module module, boolean selected, boolean hovered) {
        UiRenderer r = renderer;
        int[] size = measureWidget(mc, module);
        int w = size[0];
        int h = size[1];
        if (w <= 0 || h <= 0) return;

        int screenW = Math.max(w + 4, r.width());
        int screenH = Math.max(h + 4, r.height());
        int x = Math.max(2, Math.min(screenW - w - 2, widgetX(module)));
        int y = Math.max(2, Math.min(screenH - h - 2, widgetY(module)));

        if (module == Module.WATERMARK) {
            r.glassCard(x, y, w, h, 4f, hovered, selected);
            r.roundedRect(x + 2, y + 3, 2, h - 6, 1f, UiTheme.accent());
            r.text(NAME, x + 7, y + 4, UiTheme.TEXT, false);
            int badgeX = x + 11 + r.textWidth(NAME);
            int badgeW = r.textWidth("VULKAN") + 6;
            r.roundedRect(badgeX, y + 3, badgeW, h - 6, 2f, UiTheme.accentSoft());
            r.text("VULKAN", badgeX + 3, y + 4, UiTheme.accent(), false);
            return;
        }

        if (module == Module.KEYSTROKES) {
            drawKeystrokes(mc, r, x, y, selected, hovered);
            return;
        }

        String text;
        int textColor = UiTheme.TEXT;
        switch (module) {
            case FPS:
                text = "FPS " + Minecraft.getDebugFPS();
                break;
            case COORDINATES:
                text = formatCoords(mc);
                break;
            case CPS:
                text = "CPS " + leftCps() + " | " + rightCps();
                break;
            case PING:
                text = formatPing(mc);
                break;
            case CLOCK:
                text = LocalTime.now().format(CLOCK_FMT);
                break;
            case SPRINT_HUD:
                text = formatSprint(mc);
                textColor = isEnabled(Module.TOGGLE_SPRINT) ? UiTheme.accent() : UiTheme.TEXT_MUTED;
                break;
            default:
                return;
        }

        r.glassCard(x, y, w, h, 4f, hovered, selected);
        r.text(text, x + 6, y + 3, textColor, false);
    }

    private void drawKeystrokes(Minecraft mc, UiRenderer r, int x, int y, boolean selected, boolean hovered) {
        GameSettings gs = mc.gameSettings;
        int key = 22;
        int gap = 2;
        boolean wDown = gs != null && gs.keyBindForward.isKeyDown();
        boolean aDown = gs != null && gs.keyBindLeft.isKeyDown();
        boolean sDown = gs != null && gs.keyBindBack.isKeyDown();
        boolean dDown = gs != null && gs.keyBindRight.isKeyDown();
        boolean jumpDown = gs != null && gs.keyBindJump.isKeyDown();
        boolean lmbDown = Mouse.isButtonDown(0);
        boolean rmbDown = Mouse.isButtonDown(1);

        drawKeyCap(r, x + key + gap, y, key, key, "W", wDown);
        drawKeyCap(r, x, y + key + gap, key, key, "A", aDown);
        drawKeyCap(r, x + key + gap, y + key + gap, key, key, "S", sDown);
        drawKeyCap(r, x + (key + gap) * 2, y + key + gap, key, key, "D", dDown);

        int mouseY = y + (key + gap) * 2;
        int mouseW = (key * 3 + gap * 2 - gap) / 2;
        drawKeyCap(r, x, mouseY, mouseW, 14, "LMB", lmbDown);
        drawKeyCap(r, x + mouseW + gap, mouseY, mouseW, 14, "RMB", rmbDown);

        int spaceY = mouseY + 14 + gap;
        int totalW = key * 3 + gap * 2;
        drawKeyCap(r, x, spaceY, totalW, 10, "SPACE", jumpDown);

        if (selected || hovered) {
            r.roundedOutline(x - 1, y - 1, totalW + 2, 76, 4f, selected ? UiTheme.accent() : 0x66FFFFFF);
        }
    }

    private static void drawKeyCap(UiRenderer r, int x, int y, int w, int h, String label, boolean pressed) {
        if (pressed) {
            r.roundedRect(x, y, w, h, 3f, UiTheme.accent());
            r.textCentered(label, x + w / 2f, y + (h - r.fontHeight()) / 2f + 1, UiTheme.onAccent(), false);
        } else {
            r.glassCard(x, y, w, h, 3f, false, false);
            r.textCentered(label, x + w / 2f, y + (h - r.fontHeight()) / 2f + 1, UiTheme.TEXT_MUTED, false);
        }
    }

    private static String formatCoords(Minecraft mc) {
        if (mc.thePlayer == null) return "XYZ 0 64 0 · N";
        EntityPlayer player = mc.thePlayer;
        BlockPos pos = player.getPosition();
        int idx = MathHelper.floor_double((player.rotationYaw * 8.0F / 360.0F) + 0.5D) & 7;
        return "XYZ " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " · " + CARDINALS[idx];
    }

    private static String formatPing(Minecraft mc) {
        if (mc.isSingleplayer() || mc.thePlayer == null) return "Ping Local";
        NetHandlerPlayClient net = mc.getNetHandler();
        if (net == null) return "Ping --";
        NetworkPlayerInfo info = net.getPlayerInfo(mc.thePlayer.getUniqueID());
        if (info == null) return "Ping --";
        return "Ping " + info.getResponseTime() + " ms";
    }

    private String formatSprint(Minecraft mc) {
        if (isEnabled(Module.TOGGLE_SPRINT)) return "[Sprinting (Toggled)]";
        if (mc.thePlayer != null && mc.thePlayer.isSprinting()) return "[Sprinting]";
        return "[Standing]";
    }

    /** Right side of the mod menu header, e.g. "11/14 modules". */
    public String moduleCountLabel() {
        int on = 0;
        for (Module module : Module.values()) if (isEnabled(module)) on++;
        return on + "/" + Module.values().length + " modules";
    }

    public UiRenderer renderer() {
        return renderer;
    }

    private void loadFrom(File file) {
        if (file == null || !file.isFile()) return;
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            props.load(in);
        } catch (Exception error) {
            MixClientOrnithe.LOGGER.warn("[MixClient] could not read {}", file, error);
            return;
        }
        for (Module module : Module.values()) {
            String value = props.getProperty("module." + module.name());
            if (value != null) modules.put(module, Boolean.parseBoolean(value));
            if (module.hudWidget) {
                String sx = props.getProperty("hud." + module.name() + ".x");
                String sy = props.getProperty("hud." + module.name() + ".y");
                if (sx != null && sy != null) {
                    try {
                        hudX.put(module, Math.max(2, Integer.parseInt(sx.trim())));
                        hudY.put(module, Math.max(2, Integer.parseInt(sy.trim())));
                    } catch (NumberFormatException ignored) {
                        /* keep defaults */
                    }
                }
            }
        }
    }

    private void save() {
        if (config == null) return;
        Properties props = new Properties();
        for (Module module : Module.values()) {
            props.setProperty("module." + module.name(), Boolean.toString(isEnabled(module)));
            if (module.hudWidget) {
                props.setProperty("hud." + module.name() + ".x", Integer.toString(widgetX(module)));
                props.setProperty("hud." + module.name() + ".y", Integer.toString(widgetY(module)));
            }
        }
        try {
            File parent = config.getParentFile();
            if (parent != null) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(config)) {
                props.store(out, "Mix Client (Ornithe) — Profile: " + profileName);
            }
        } catch (Exception error) {
            MixClientOrnithe.LOGGER.warn("[MixClient] could not write {}", config, error);
        }
    }

    public int scaleFactor() {
        return new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
    }
}
