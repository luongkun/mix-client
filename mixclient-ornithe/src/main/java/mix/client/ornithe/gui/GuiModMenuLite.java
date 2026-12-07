package mix.client.ornithe.gui;

import java.awt.Desktop;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.Spring;
import mix.client.ornithe.ui.ToastManager;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Compact, crisp Dark Matte Mod Menu designed specifically for Ornithe/Fabric + Argentum/OpenGL.
 * Sized to a clean ~76% floating window (760x468 design space), solid matte dark surfaces,
 * crisp 1px borders (no fake glass blur/sheen), slim 68px icon rail, flat segmented
 * category tabs, and compact 4-column module cards.
 */
public class GuiModMenuLite extends GuiScreen {

    private static final Logger LOGGER = LogManager.getLogger("MixClient");
    private static final SimpleDateFormat SHOT_DATE = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);

    /* Compact floating panel dimensions (~76% of screen) */
    private static final int DESIGN_W = 760;
    private static final int DESIGN_H = 468;
    private static final int RAIL_W = 68;
    private static final int HEADER_H = 50;
    private static final int PAD = 18;
    private static final int SEARCH_W = 204;

    /* Compact 4-column matte cards */
    private static final int CARD_COLS = 4;
    private static final int CARD_HEIGHT = 104;
    private static final int CARD_FOOTER = 28;
    private static final int CARD_GAP = 12;
    private static final int CHIP_HEIGHT = 24;

    /* Silent-style Light/Dark Palette (Light Mode default matching screenshot, 1-click toggle) */
    private static boolean lightMode = true;
    public static boolean isLightMode() { return lightMode; }
    private static int shellBg() { return lightMode ? 0xFFFFFFFF : 0xFF12141C; }
    private static int railBg() { return lightMode ? 0xFFFAFAFB : 0xFF0E1017; }
    private static int railPillBg() { return lightMode ? 0xFFF2F2F5 : 0xFF181C26; }
    private static int cardBg() { return lightMode ? 0xFFF4F4F6 : 0xFF191D28; }
    private static int cardHoverBg() { return lightMode ? 0xFFEBEBEF : 0xFF212636; }
    private static int searchBg() { return lightMode ? 0xFFECECEF : 0xFF1A1E2B; }
    private static int btnEnabledBg() { return lightMode ? 0xFF141417 : 0xFFF4F5F7; }
    private static int btnEnabledText() { return lightMode ? 0xFFFFFFFF : 0xFF111318; }
    private static int btnDisabledBg() { return lightMode ? 0xFFE8E8EC : 0xFF242938; }
    private static int btnDisabledText() { return lightMode ? 0xFF7B7F8B : 0xFF8C92A4; }
    private static int textPrimary() { return lightMode ? 0xFF14151A : 0xFFF1F3F9; }
    private static int textMuted() { return lightMode ? 0xFF6E727D : 0xFF8E95A8; }
    private static int borderCol() { return lightMode ? 0xFFE4E4E8 : 0xFF262B3A; }
    private static int hudBtnBg() { return lightMode ? 0xFF141417 : UiTheme.accent(); }
    private static int hudBtnIcon() { return lightMode ? 0xFFFFFFFF : UiTheme.onAccent(); }

    /* Dynamic theme colors synced every frame from lightMode (covers Home/Profiles/Wardrobe/Screenshots/Settings) */
    private int BG_SHELL = 0xFFFFFFFF;
    private int BG_RAIL = 0xFFFAFAFB;
    private int BG_CARD = 0xFFF4F4F6;
    private int BG_CARD_HOVER = 0xFFEBEBEF;
    private int BG_FOOTER = 0xFFECECEF;
    private int BG_TILE = 0xFFE8E8EC;
    private int BORDER_SUBTLE = 0xFFE4E4E8;
    private int BORDER_TOP = 0xFFDCDCE2;
    private int BORDER_HOVER = 0xFFC4C4CE;

    private void syncThemeColors() {
        BG_SHELL = shellBg();
        BG_RAIL = railBg();
        BG_CARD = cardBg();
        BG_CARD_HOVER = cardHoverBg();
        BG_FOOTER = searchBg();
        BG_TILE = btnDisabledBg();
        BORDER_SUBTLE = borderCol();
        BORDER_TOP = lightMode ? 0xFFDCDCE2 : 0x3DFFFFFF;
        BORDER_HOVER = lightMode ? 0xFFB8B8C4 : 0x58FFFFFF;
    }

    private static final String[] ACCENT_IDS = {
            "pearl", "adapt", "azure", "violet", "mint", "rose",
            "amber", "graphite", "spectrum", "glacier", "lavender", "ocean_breeze",
            "arctic_ice", "white_peach", "royal_midnight", "crimson_ash", "neon", "citrus"
    };
    private static final String[] ACCENT_LABELS = {
            "Pearl", "Adapt", "Azure", "Violet", "Mint", "Rose",
            "Amber", "Graphite", "Spectrum", "Glacier", "Lavender", "Ocean",
            "Arctic", "Peach", "Midnight", "Crimson", "Neon", "Citrus"
    };
    private static final int[] ACCENT_SWATCHES = {
            0xFFF0E1FF, 0xFF750891, 0xFF4C8EFF, 0xFF8B6CDF, 0xFF18C49C, 0xFFFF5F8F,
            0xFFFFA23A, 0xFF8B95A6, 0xFF4C8EFF, 0xFFA079F1, 0xFF9873FD, 0xFF007867,
            0xFF69B9A1, 0xFFE44A73, 0xFF8A2BE2, 0xFFDC143C, 0xFF39FF14, 0xFFB7F700
    };
    private static final int[] ACCENT_SWATCHES_2 = {
            0xFFB1A5BD, 0xFFAA25D0, 0xFF2B6EF2, 0xFF5D3FD3, 0xFF0E8F72, 0xFFD92B4B,
            0xFFE07A16, 0xFF565E6B, 0xFFFF5F8F, 0xFF474E71, 0xFFDCB1F3, 0xFF00B1B8,
            0xFFE0FFFF, 0xFFF8D3E0, 0xFF191970, 0xFF4A4A42, 0xFFFF00FF, 0xFF35D067
    };

    private static final String[] WARDROBE_TABS = { "Featured", "Wings", "Outfits", "Skins", "Emotes", "Cosmetics" };
    private static final String[] WARDROBE_EMOTE_SLOTS = { "Wave", "Clap", "Salute", "Bow", "Dance", "GG" };
    private static final class WardrobeItem {
        final String name;
        final String subtitle;
        final String icon;
        final int swatchA;
        final int swatchB;
        final boolean isNew;

        WardrobeItem(String name, String subtitle, String icon, int swatchA, int swatchB, boolean isNew) {
            this.name = name;
            this.subtitle = subtitle;
            this.icon = icon;
            this.swatchA = swatchA;
            this.swatchB = swatchB;
            this.isNew = isNew;
        }
    }

    private static final WardrobeItem[][] WARDROBE_CATALOG = {
            { // Featured
                    new WardrobeItem("Mix Founder (Gold Slash)", "FREE · HD Cape", "cosmetics", 0xFFF5D061, 0xFFB8860B, true),
                    new WardrobeItem("Mix Founder Wings", "FREE · 3D Blades", "spark", 0xFFF5D061, 0xFF1A1E2A, true),
                    new WardrobeItem("Dragon Wings", "FREE · 3D Crimson", "fire", 0xFFDC143C, 0xFF281218, true),
                    new WardrobeItem("Crystal Wings", "FREE · 3D Arctic", "spark", 0xFF67E8F9, 0xFFE0FFFF, false),
                    new WardrobeItem("Cyber Accent Wings", "FREE · Accent Sync", "spark", 0xFF9873FD, 0xFF38BDF8, true),
                    new WardrobeItem("No Cape", "FREE · Unequip", "hide", 0xFF4A4E5C, 0xFF282C36, false)
            },
            { // Wings
                    new WardrobeItem("Mix Founder Wings", "FREE · 3D Gold Blades", "spark", 0xFFF5D061, 0xFF1A1E2A, true),
                    new WardrobeItem("Dragon Wings", "FREE · 3D Crimson", "fire", 0xFFDC143C, 0xFF281218, true),
                    new WardrobeItem("Crystal Wings", "FREE · 3D Arctic", "spark", 0xFF67E8F9, 0xFFE0FFFF, false),
                    new WardrobeItem("Seraph Angel Wings", "FREE · 3D Plumes", "sun", 0xFFFFFFFF, 0xFFFCE7A2, true),
                    new WardrobeItem("Cyber Accent Wings", "FREE · 3D Accent Sync", "spark", 0xFF9873FD, 0xFF38BDF8, true),
                    new WardrobeItem("Void Butterfly Wings", "FREE · 3D Amethyst", "spark", 0xFF7C3AED, 0xFFE879F9, true),
                    new WardrobeItem("No Wings", "FREE · Unequip", "hide", 0xFF4A4E5C, 0xFF282C36, false)
            },
            { // Outfits
                    new WardrobeItem("Default Loadout", "FREE · Outfit", "profile", 0xFF8B95A6, 0xFF565E6B, false),
                    new WardrobeItem("PvP Carbon Set", "FREE · Outfit", "sword", 0xFF750891, 0xFFAA25D0, true),
                    new WardrobeItem("Arctic Frost Set", "FREE · Outfit", "spark", 0xFF69B9A1, 0xFFE0FFFF, false),
                    new WardrobeItem("Crimson Night", "FREE · Outfit", "shield", 0xFFDC143C, 0xFF4A4A42, false)
            },
            { // Skins
                    new WardrobeItem("Account Skin", "FREE · Active", "profile", 0xFF4C8EFF, 0xFF2B6EF2, false),
                    new WardrobeItem("Slim (Alex)", "FREE · Model", "profile", 0xFF18C49C, 0xFF0E8F72, false),
                    new WardrobeItem("Classic (Steve)", "FREE · Model", "profile", 0xFFA079F1, 0xFF474E71, false)
            },
            { // Emotes
                    new WardrobeItem("Wave Emote", "FREE · Emote", "profile", 0xFF18C49C, 0xFF0E8F72, true),
                    new WardrobeItem("Clap Emote", "FREE · Emote", "spark", 0xFFFF5F8F, 0xFFD92B4B, true),
                    new WardrobeItem("Salute Emote", "FREE · Emote", "shield", 0xFF4C8EFF, 0xFF2B6EF2, false),
                    new WardrobeItem("Victory Bow", "FREE · Emote", "spark", 0xFFFFC845, 0xFFE07A16, false),
                    new WardrobeItem("Hype Dance", "FREE · Emote", "spark", 0xFF9873FD, 0xFFDCB1F3, true),
                    new WardrobeItem("GG Salute", "FREE · Emote", "chat", 0xFF39FF14, 0xFF0E8F72, false)
            },
            { // Cosmetics
                    new WardrobeItem("Mix Founder (Gold Slash)", "FREE · HD Cape", "cosmetics", 0xFFF5D061, 0xFFB8860B, true),
                    new WardrobeItem("No Cape", "FREE · Unequip", "hide", 0xFF4A4E5C, 0xFF282C36, false),
                    new WardrobeItem("Crystal Wings", "FREE · Wings", "spark", 0xFF69B9A1, 0xFFE0FFFF, false),
                    new WardrobeItem("Dragon Wings", "FREE · Wings", "spark", 0xFFDC143C, 0xFF4A4A42, true),
                    new WardrobeItem("Accent Bandana", "FREE · Head", "shield", 0xFFF0E1FF, 0xFFB1A5BD, false),
                    new WardrobeItem("Halo Ring", "FREE · Hat", "sun", 0xFFFFC845, 0xFFE07A16, true)
            }
    };

    public enum Tab {
        HOME("Home", "home"),
        MODULES("Modules", "modules"),
        PROFILES("Profiles", "profile"),
        WARDROBE("Wardrobe", "cosmetics"),
        SCREENSHOTS("Screenshots", "camera"),
        SETTINGS("Settings", "sliders");

        public final String label;
        public final String icon;

        Tab(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private static final class CardSlot {
        final LiteBackend.ModuleEntry entry;
        final int col;
        final int row;

        CardSlot(LiteBackend.ModuleEntry entry, int col, int row) {
            this.entry = entry;
            this.col = col;
            this.row = row;
        }
    }

    private final LiteBackend bridge;
    private final UiRenderer ui = new GlCompatUiRenderer();
    private final List<CardSlot> cards = new ArrayList<>();
    private final List<LiteBackend.ModGroup> activeGroups = new ArrayList<>();
    private final List<File> screenshots = new ArrayList<>();
    private final Map<String, Spring> cardHoverSprings = new HashMap<>();
    private final Map<String, Spring> cardToggleSprings = new HashMap<>();
    private final Map<String, Spring> uiSprings = new HashMap<>();
    private final int[] selectedWardrobe = { 0, 0, 0, 0, 0, 0 };

    private Tab activeTab;
    private LiteBackend.ModGroup selectedGroup = LiteBackend.ModGroup.ALL;
    private LiteBackend.ModuleEntry settingsMod;
    private String settingsSubTab = "";
    private String modFilterQuery = "";
    private boolean modFilterFocused;
    private String searchQuery = "";
    private boolean searchFocused;
    private int wardrobeSubTab;
    private boolean wardrobeNewOnly;
    private int wardrobePreviewMode; // 0 = Character, 1 = Emote Wheel
    private int selectedEmoteSlot;
    private float wardrobeYawTarget = 22.0F;
    private final Spring wardrobeYawSpring = new Spring(22.0F, 180.0F, 24.0F);
    private final Spring tabGlideSpring = new Spring(1.0F, 380.0F, 32.0F);
    private boolean closing;
    /* The frosted shell only needs the scene behind it once per opening; copying the
       framebuffer and running the blur pyramid every frame is pure GPU cost. */
    private boolean backdropCaptured;
    private String lastViewKey = "";
    private boolean draggingWardrobePreview;
    private float wardrobeDragStartX;
    private float wardrobeDragStartYaw;

    private float designScale = 1f;
    private float offsetX = 0f;
    private float offsetY = 0f;

    private final int contentX = RAIL_W;
    private final int contentY = HEADER_H;
    private final int contentW = DESIGN_W - RAIL_W;
    private final int contentH = DESIGN_H - HEADER_H;
    private final int searchX = DESIGN_W - PAD - SEARCH_W;
    private final int searchY = 12;
    private final int chipY = contentY + 12;
    private final int listTop = contentY + 46;
    private final int listH = contentH - 58;

    private float scrollTarget, currentScroll;
    private int maxScroll;
    private boolean draggingScrollbar;
    private float scrollbarTrackX = DESIGN_W - 8;
    private float scrollbarTrackTop = listTop;
    private float scrollbarTrackH = listH;
    private float scrollbarGrabOffset;
    private LiteBackend.SettingEntry draggingSlider;
    private int draggingSliderX, draggingSliderW;
    private LiteBackend.SettingEntry listeningKeybind;

    private final Spring railHighlightSpring = new Spring(70.0F, 420.0F, 36.0F);
    private final Spring scrollSpring = new Spring(0.0F, 180.0F, 26.8F);
    private final Spring scrollbarHoverSpring = new Spring(0.0F, 340.0F, 32.0F);
    private final Spring openSpring = new Spring(0.0F, 320.0F, 32.0F);
    private final Spring chipSlideXSpring = new Spring(0.0F, 420.0F, 36.0F);
    private final Spring chipSlideWSpring = new Spring(60.0F, 420.0F, 36.0F);
    private boolean chipAnimInit;
    private boolean animInit;
    private long lastNs;

    private float animSpring(String key, float target) {
        Spring sp = uiSprings.computeIfAbsent(key, k -> new Spring(target, 320.0F, 30.0F));
        return Math.max(0.0F, Math.min(1.0F, sp.target(target).update()));
    }

    public GuiModMenuLite() {
        this(OrnitheClientBridge.get(), Tab.MODULES);
    }

    public GuiModMenuLite(LiteBackend bridge) {
        this(bridge, Tab.MODULES);
    }

    public GuiModMenuLite(LiteBackend bridge, Tab initialTab) {
        this.bridge = bridge;
        this.activeTab = initialTab == null ? Tab.MODULES : initialTab;
    }

    @Override
    public void initGui() {
        MixLite.get().init();
        computeTransform();
        rebuildGroups();
        rebuildCards();
        refreshScreenshots();
        openSpring.snap(0.0F);
        openSpring.target(1.0F);
        tabGlideSpring.snap(0.0F);
        tabGlideSpring.target(1.0F);
        closing = false;
        lastViewKey = "";
        backdropCaptured = false;

        LOGGER.info("[MixClient] mod menu opened ({}) {}x{} — tab={} modules={}",
                bridge.loaderTag(), width, height, activeTab.label, bridge.modules().size());
    }

    private void resetScroll() {
        scrollTarget = 0.0F;
        currentScroll = 0.0F;
        scrollSpring.snap(0.0F);
        draggingScrollbar = false;
    }

    private static final float[] MENU_SCALE_PRESETS = { 0.75f, 0.85f, 1.00f, 1.15f, 1.30f };
    private static final String[] MENU_SCALE_LABELS = { "75%", "85%", "100%", "115%", "130%" };
    private static final String[] FONT_PILL_LABELS = { "Grim Rnd", "Pixel" };
    private static final int[] FONT_PILL_VALUES = { UiTheme.FONT_GRIM_ROUNDED, UiTheme.FONT_MINECRAFT };
    private final Spring menuScaleSpring = new Spring(1.0F, 320.0F, 30.0F);
    private boolean menuScaleInit = false;

    private void computeTransform() {
        /* Grim-style animated Menu Scale: 100% = comfortable 72% fit, scales proportionally 65%..135% */
        float fitW = width / (float) DESIGN_W;
        float fitH = height / (float) DESIGN_H;
        float fit = Math.min(fitW, fitH);
        float baseScale = fit * 0.72f;
        float fitMax = fit * 0.98f;
        float userScale = MixLite.get().menuScale();
        float target = Math.max(0.28f, Math.min(fitMax, baseScale * userScale));
        if (!menuScaleInit) {
            menuScaleSpring.snap(target);
            menuScaleInit = true;
        }
        designScale = Math.max(0.28f, Math.min(fitMax, menuScaleSpring.target(target).update()));
        offsetX = (width - DESIGN_W * designScale) * 0.5f;
        offsetY = (height - DESIGN_H * designScale) * 0.5f;
    }

    private float toDesignXF(int mouseX) {
        return (mouseX - offsetX) / designScale;
    }

    private float toDesignYF(int mouseY) {
        return (mouseY - offsetY) / designScale;
    }

    private int toDesignX(int mouseX) {
        return Math.round(toDesignXF(mouseX));
    }

    private int toDesignY(int mouseY) {
        return Math.round(toDesignYF(mouseY));
    }

    private static final int[] QUICK_COLOR_SWATCHES = {
            0xFFEF4444, 0xFFFF5F8F, 0xFFF97316, 0xFFF5D061,
            0xFF22C55E, 0xFF06B6D4, 0xFF3B82F6, 0xFFA855F7
    };

    private void rebuildGroups() {
        activeGroups.clear();
        activeGroups.add(LiteBackend.ModGroup.ALL);
        activeGroups.add(LiteBackend.ModGroup.FAVORITES);
        activeGroups.add(LiteBackend.ModGroup.ENABLED);
        for (LiteBackend.ModGroup g : LiteBackend.ModGroup.values()) {
            if (g == LiteBackend.ModGroup.ALL || g == LiteBackend.ModGroup.FAVORITES || g == LiteBackend.ModGroup.ENABLED) continue;
            for (LiteBackend.ModuleEntry m : bridge.modules()) {
                if (m.group() == g) {
                    activeGroups.add(g);
                    break;
                }
            }
        }
    }

    private void rebuildCards() {
        cards.clear();
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        int idx = 0;
        for (LiteBackend.ModuleEntry mod : bridge.modules()) {
            if (selectedGroup == LiteBackend.ModGroup.FAVORITES && !mod.isFavorite()) continue;
            if (selectedGroup == LiteBackend.ModGroup.ENABLED && !mod.isEnabled()) continue;
            if (selectedGroup != LiteBackend.ModGroup.ALL
                    && selectedGroup != LiteBackend.ModGroup.FAVORITES
                    && selectedGroup != LiteBackend.ModGroup.ENABLED
                    && mod.group() != selectedGroup) continue;
            if (!q.isEmpty()) {
                String hay = (mod.name() + " " + mod.description() + " " + mod.group().label).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            cards.add(new CardSlot(mod, idx % CARD_COLS, idx / CARD_COLS));
            cardToggleSprings.putIfAbsent(mod.id(), new Spring(mod.isEnabled() ? 1.0F : 0.0F, 360.0F, 32.0F));
            cardHoverSprings.putIfAbsent(mod.id(), new Spring(0.0F, 320.0F, 30.0F));
            idx++;
        }
        int totalRows = (cards.size() + CARD_COLS - 1) / CARD_COLS;
        int bodyH = totalRows == 0 ? 0 : totalRows * (CARD_HEIGHT + CARD_GAP) - CARD_GAP + 8;
        maxScroll = Math.max(0, bodyH - listH);
        scrollTarget = Math.max(0.0F, Math.min(maxScroll, scrollTarget));
    }

    private void refreshScreenshots() {
        screenshots.clear();
        File dir = bridge.screenshotsDir();
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        for (int i = 0; i < Math.min(files.length, 40); i++) {
            screenshots.add(files[i]);
        }
    }

    private float cardWidth() {
        return (contentW - PAD * 2f - CARD_GAP * (CARD_COLS - 1)) / (float) CARD_COLS;
    }

    @Override
    public void handleMouseInput() {
        try {
            super.handleMouseInput();
        } catch (Exception ignored) {
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && maxScroll > 0) {
            /* Proportional real-time gesture delta + instant velocity impulse for silky continuous glide */
            float delta = -(wheel / 120.0F) * 48.0F;
            float prevTarget = scrollTarget;
            scrollTarget = Math.max(0.0F, Math.min((float) maxScroll, scrollTarget + delta));
            float applied = scrollTarget - prevTarget;
            if (Math.abs(applied) > 0.01F) {
                scrollSpring.impulse(applied * 4.2F);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        computeTransform();
        float mxf = toDesignXF(mouseX);
        float myf = toDesignYF(mouseY);
        int mx = Math.round(mxf);
        int my = Math.round(myf);
        updateActiveSlider(mxf);
        updateScrollbarDrag(myf);
        if (draggingWardrobePreview) {
            wardrobeYawTarget = wardrobeDragStartYaw + (mxf - wardrobeDragStartX) * 1.4F;
        }

        long now = System.nanoTime();
        float dt = !animInit ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - lastNs) / 1_000_000_000f));
        lastNs = now;

        if (maxScroll <= 0) {
            scrollTarget = 0.0F;
            scrollSpring.snap(0.0F);
            currentScroll = 0.0F;
        } else {
            scrollTarget = Math.max(0.0F, Math.min((float) maxScroll, scrollTarget));
            currentScroll = draggingScrollbar ? scrollTarget : scrollSpring.target(scrollTarget).update();
            currentScroll = Math.max(0.0F, Math.min((float) maxScroll, currentScroll));
        }

        float openAnim = Math.max(0.0F, Math.min(1.0F, openSpring.target(closing ? 0.0F : 1.0F).update()));
        if (closing && openAnim <= 0.06F) {
            closing = false;
            mc.displayGuiScreen(null);
            return;
        }
        float panelScale = designScale * (0.945F + 0.055F * openAnim);
        float panelOffX = (width - DESIGN_W * panelScale) * 0.5F;
        float panelOffY = (height - DESIGN_H * panelScale) * 0.5F + (1.0F - openAnim) * 9.0F;

        /* When opened from Main Menu (no world), draw flat dark matte background (no heavy nebula) */
        ui.setScissorTransform(0f, 0f, 1f);
        if (mc == null || mc.theWorld == null) {
            ui.rect(0, 0, width, height, 0xFF0E1016);
        } else {
            ui.rect(0, 0, width, height, UiTheme.withAlpha(0xFF06080D, Math.round(0x48 * openAnim)));
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(panelOffX, panelOffY, 0f);
        GlStateManager.scale(panelScale, panelScale, 1.0f);
        ui.setScissorTransform(panelOffX, panelOffY, panelScale);

        /* 1. Silent-style Clean Floating Shell (Light or Dark) */
        syncThemeColors();
        ui.roundedRect(0, 0, DESIGN_W, DESIGN_H, 12f, shellBg());

        /* Left Slim Rail background strip */
        ui.roundedRectCorners(1, 1, RAIL_W - 1, DESIGN_H - 2, 11f, 0f, 0f, 11f, railBg());
        ui.rect(RAIL_W, 0, 1f, DESIGN_H, borderCol());

        /* Outer crisp 1px border */
        ui.roundedOutline(0, 0, DESIGN_W, DESIGN_H, 12f, borderCol());

        /* 2. Slim 68px Icon Rail */
        drawIconRail(mx, my, dt);

        /* 3. Top Header Bar (50px tall) */
        drawHeader(mx, my);
        ui.rect(RAIL_W, HEADER_H - 1, contentW, 1f, borderCol());

        /* 4. Active Tab Body with smooth Spring Glide on tab/inspector/category switch */
        String viewKey = activeTab.name() + "|" + (settingsMod != null ? settingsMod.id() : "") + "|" + selectedGroup.name();
        if (!viewKey.equals(lastViewKey)) {
            if (!lastViewKey.isEmpty()) tabGlideSpring.snap(0.0F);
            lastViewKey = viewKey;
        }
        float glide = Math.max(0.0F, Math.min(1.0F, tabGlideSpring.target(1.0F).update()));
        float glideY = (1.0F - glide) * 8.0F;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, glideY, 0.0F);
        ui.setScissorTransform(panelOffX, panelOffY + glideY * panelScale, panelScale);
        if (activeTab == Tab.MODULES && settingsMod != null) {
            drawModuleSettingsPage(settingsMod, contentX + PAD, contentY + 8,
                    contentW - PAD * 2, contentH - 20, mx, my);
        } else {
            switch (activeTab) {
                case HOME: drawHomeTab(mx, my); break;
                case MODULES: drawModulesTab(mx, my, dt); break;
                case PROFILES: drawProfilesTab(mx, my); break;
                case WARDROBE: drawWardrobeTab(mx, my); break;
                case SCREENSHOTS: drawScreenshotsTab(mx, my); break;
                case SETTINGS: drawSettingsTab(mx, my); break;
            }
        }
        GlStateManager.popMatrix();
        ui.setScissorTransform(panelOffX, panelOffY, panelScale);

        animInit = true;
        ui.setScissorTransform(0f, 0f, 1f);
        GlStateManager.popMatrix();

        ToastManager.render(ui);
    }

    private void drawIconRail(int mx, int my, float dt) {
        /* Official Mix Client Brand App Icon Tile (32x32) */
        int logoX = (RAIL_W - 32) / 2;
        int logoY = 12;
        ui.brandAppIcon(logoX, logoY, 32f, 1.0f);

        /* Silent-style vertical soft-pill container for icon buttons */
        int btnSize = 36;
        int btnX = (RAIL_W - btnSize) / 2;
        int tabTop = 70;
        int tabStep = 44;
        Tab[] tabs = Tab.values();
        ui.roundedRect(btnX - 4, tabTop - 6, btnSize + 8, tabs.length * tabStep + 4, 10f, railPillBg());

        float targetY = tabTop + activeTab.ordinal() * tabStep;
        if (!animInit) {
            railHighlightSpring.snap(targetY);
        }
        float railHighlightY = railHighlightSpring.target(targetY).update();

        ui.roundedRect(btnX, railHighlightY, btnSize, btnSize, 8f, lightMode ? 0xFFFFFFFF : 0xFF262C3C);
        ui.roundedOutline(btnX, railHighlightY, btnSize, btnSize, 8f, borderCol());

        for (int i = 0; i < tabs.length; i++) {
            int ty = tabTop + i * tabStep;
            boolean selected = tabs[i] == activeTab;
            boolean hov = inRect(mx, my, btnX, ty, btnSize, btnSize);
            if (!selected && hov) {
                ui.roundedRect(btnX, ty, btnSize, btnSize, 8f, cardHoverBg());
            }
            int iconColor = selected ? textPrimary() : (hov ? textPrimary() : textMuted());
            ui.icon(tabs[i].icon, btnX + 10, ty + 10, 16f, iconColor);
        }

        /* Bottom Edit HUD solid square button (Silent pencil/hud style) */
        int hudY = DESIGN_H - 50;
        boolean hudHov = inRect(mx, my, btnX, hudY, btnSize, btnSize);
        ui.roundedRect(btnX, hudY, btnSize, btnSize, 9f,
                hudHov ? (lightMode ? 0xFF2A2A30 : UiTheme.accentSecondary()) : hudBtnBg());
        ui.icon("hud", btnX + 10, hudY + 10, 16f, hudBtnIcon());
    }

    private void drawHeader(int mx, int my) {
        int closeBtnX = DESIGN_W - PAD - 26;
        int themeBtnX = closeBtnX - 6 - 26;
        int hdrBtnY = 12;

        /* Top-right Light/Dark Theme toggle & Close buttons (Silent style) */
        boolean thHov = inRect(mx, my, themeBtnX, hdrBtnY, 26, 26);
        ui.roundedRect(themeBtnX, hdrBtnY, 26, 26, 7f, thHov ? cardHoverBg() : cardBg());
        ui.icon("sun", themeBtnX + 6, hdrBtnY + 6, 14f, textPrimary());

        boolean clHov = inRect(mx, my, closeBtnX, hdrBtnY, 26, 26);
        ui.roundedRect(closeBtnX, hdrBtnY, 26, 26, 7f, clHov ? cardHoverBg() : cardBg());
        ui.icon("close", closeBtnX + 6, hdrBtnY + 6, 14f, textPrimary());

        if (activeTab == Tab.MODULES && settingsMod != null) {
            boolean backHov = inRect(mx, my, contentX + PAD, 12, 72, 26);
            ui.roundedRect(contentX + PAD, 12, 72, 26, 7f, backHov ? cardHoverBg() : cardBg());
            ui.roundedOutline(contentX + PAD, 12, 72, 26, 7f, borderCol());
            ui.icon("back", contentX + PAD + 8, 19, 12f, textPrimary());
            ui.smallText("Back", contentX + PAD + 25, 20, textPrimary(), false);
            ui.titleText(settingsMod.name(), contentX + PAD + 84, 17, textPrimary(), false);

            int fSearchX = contentX + (contentW - SEARCH_W) / 2;
            boolean fHov = inRect(mx, my, fSearchX, searchY, SEARCH_W, 26);
            ui.roundedRect(fSearchX, searchY, SEARCH_W, 26, 8f, fHov ? cardHoverBg() : searchBg());
            if (modFilterFocused) ui.roundedOutline(fSearchX, searchY, SEARCH_W, 26, 8f, textPrimary());
            ui.icon("search", fSearchX + 9f, searchY + 7f, 12f, textMuted());
            String fDisp = modFilterQuery.isEmpty()
                    ? (modFilterFocused ? "|" : "Filter this mod...")
                    : (modFilterQuery + (modFilterFocused && (System.currentTimeMillis() / 500L) % 2 == 0 ? "|" : ""));
            ui.smallText(fDisp, fSearchX + 27f, searchY + 8f, modFilterQuery.isEmpty() ? textMuted() : textPrimary(), false);
            return;
        }

        ui.titleText(activeTab.label, contentX + PAD, 17, textPrimary(), false);

        if (activeTab == Tab.MODULES && settingsMod == null) {
            int cSearchX = contentX + (contentW - SEARCH_W) / 2;
            boolean sHov = inRect(mx, my, cSearchX, searchY, SEARCH_W, 26);
            ui.roundedRect(cSearchX, searchY, SEARCH_W, 26, 8f, sHov ? cardHoverBg() : searchBg());
            if (searchFocused) ui.roundedOutline(cSearchX, searchY, SEARCH_W, 26, 8f, textPrimary());
            ui.icon("search", cSearchX + 9f, searchY + 7f, 12f, textMuted());
            String disp = searchQuery.isEmpty()
                    ? (searchFocused ? "|" : "Search modules...")
                    : (searchQuery + (searchFocused && (System.currentTimeMillis() / 500L) % 2 == 0 ? "|" : ""));
            ui.smallText(disp, cSearchX + 27f, searchY + 8f, searchQuery.isEmpty() ? textMuted() : textPrimary(), false);
            if (!searchQuery.isEmpty()) {
                ui.icon("close", cSearchX + SEARCH_W - 20f, searchY + 7f, 12f, textMuted());
            }
        }
    }

    private String groupChipLabel(LiteBackend.ModGroup g) {
        if (g == LiteBackend.ModGroup.ALL) {
            return g.label + " " + bridge.modules().size();
        }
        int c = 0;
        for (LiteBackend.ModuleEntry m : bridge.modules()) {
            if (g == LiteBackend.ModGroup.FAVORITES) { if (m.isFavorite()) c++; }
            else if (g == LiteBackend.ModGroup.ENABLED) { if (m.isEnabled()) c++; }
            else if (m.group() == g) c++;
        }
        return g.label + " " + c;
    }

    private void drawModulesTab(int mx, int my, float dt) {
        /* Smooth sliding Spring category pills with live module counts */
        int cx = contentX + PAD;
        float selX = cx, selW = 60f;
        int[] chipXs = new int[activeGroups.size()];
        int[] chipWs = new int[activeGroups.size()];
        String[] chipLabels = new String[activeGroups.size()];
        for (int i = 0; i < activeGroups.size(); i++) {
            LiteBackend.ModGroup g = activeGroups.get(i);
            chipLabels[i] = groupChipLabel(g);
            chipWs[i] = Math.max(54, ui.smallWidth(chipLabels[i]) + 20);
            chipXs[i] = cx;
            if (g == selectedGroup) {
                selX = cx;
                selW = chipWs[i];
            }
            cx += chipWs[i] + 6;
        }
        if (!chipAnimInit) {
            chipSlideXSpring.snap(selX);
            chipSlideWSpring.snap(selW);
            chipAnimInit = true;
        }
        float curSelX = chipSlideXSpring.target(selX).update();
        float curSelW = chipSlideWSpring.target(selW).update();

        /* Draw unselected pill backgrounds */
        for (int i = 0; i < activeGroups.size(); i++) {
            LiteBackend.ModGroup g = activeGroups.get(i);
            boolean sel = g == selectedGroup;
            boolean hov = inRect(mx, my, chipXs[i], chipY, chipWs[i], CHIP_HEIGHT);
            if (!sel) {
                ui.roundedRect(chipXs[i], chipY, chipWs[i], CHIP_HEIGHT, 6f, hov ? cardHoverBg() : cardBg());
            }
        }
        /* Active Silent pill (solid dark in Light Mode, solid white in Dark Mode) */
        ui.roundedRect(curSelX, chipY, curSelW, CHIP_HEIGHT, 6f, btnEnabledBg());
        /* Draw labels on top */
        for (int i = 0; i < activeGroups.size(); i++) {
            LiteBackend.ModGroup g = activeGroups.get(i);
            boolean sel = g == selectedGroup;
            int textCol = sel ? btnEnabledText() : textMuted();
            ui.smallCentered(chipLabels[i], chipXs[i] + chipWs[i] / 2f, chipY + 8f, textCol, false);
        }

        /* Compact 4-Column Matte Module Cards with OpenAdapt Spring Scroll + Spring Hover/Toggle */
        float cw = cardWidth();
        boolean inList = !draggingScrollbar && inRect(mx, my, contentX + PAD - 4, listTop, contentW - PAD * 2 + 8, listH);
        float smoothScroll = currentScroll;

        ui.pushScissor(contentX + PAD - 4, listTop, contentW - PAD * 2 + 8, listH);
        if (cards.isEmpty()) {
            ui.textCentered("No modules match \"" + searchQuery + "\"",
                    contentX + contentW / 2f, listTop + 56, UiTheme.TEXT_MUTED, false);
        } else {
            for (CardSlot slot : cards) {
                float x = contentX + PAD + slot.col * (cw + CARD_GAP);
                float y = listTop + 2 + slot.row * (CARD_HEIGHT + CARD_GAP) - smoothScroll;
                if (y + CARD_HEIGHT < listTop - 6 || y > listTop + listH + 6) continue;

                LiteBackend.ModuleEntry mod = slot.entry;
                boolean hov = inList && inRect(mx, my, x, y, cw, CARD_HEIGHT);
                boolean on = mod.isEnabled();

                Spring hs = cardHoverSprings.computeIfAbsent(mod.id(), k -> new Spring(0.0F, 320.0F, 30.0F));
                Spring ts = cardToggleSprings.computeIfAbsent(mod.id(), k -> new Spring(on ? 1.0F : 0.0F, 360.0F, 32.0F));
                float hAnim = Math.max(0.0F, Math.min(1.0F, hs.target(hov ? 1.0F : 0.0F).update()));
                float tAnim = Math.max(0.0F, Math.min(1.0F, ts.target(on ? 1.0F : 0.0F).update()));

                drawMatteCard(mod, x, y - hAnim * 1.5F, cw, hAnim, tAnim, mx, my);
            }
        }
        ui.popScissor();
        drawScrollbar(DESIGN_W - 8, listTop, listH, mx, my);
    }

    private void drawMatteCard(LiteBackend.ModuleEntry mod, float x, float y, float w,
                               float hover, float toggle, int mx, int my) {
        boolean on = mod.isEnabled();
        /* Silent Client 1:1 4-column card: clean soft surface, centered large icon, centered title, full-width Enabled/Disabled pill */
        int bg = hover > 0.3f ? cardHoverBg() : cardBg();
        ui.roundedRect(x, y, w, CARD_HEIGHT, 10f, bg);

        /* Top-right Favorite ★ Pin button (only visible if pinned or hovered) */
        boolean fav = mod.isFavorite();
        float fx = x + w - 20f;
        float fy = y + 6f;
        if (fav || hover > 0.1f) {
            int starCol = fav ? 0xFFF5A623 : textMuted();
            ui.smallCentered(fav ? "\u2605" : "\u2606", fx + 7f, fy + 2f, starCol, false);
        }

        /* Centered bold icon (24x24) */
        float iconSz = 24f;
        ui.icon(iconForMod(mod), x + (w - iconSz) * 0.5f, y + 15f, iconSz, textPrimary());

        /* Centered Module Name */
        ui.smallCentered(trimSmall(mod.name(), (int) (w - 14f)), x + w * 0.5f, y + 48f, textPrimary(), false);

        /* Full-width bottom Enabled / Disabled pill button */
        float btnX = x + 10f;
        float btnY = y + CARD_HEIGHT - 30f;
        float btnW = w - 20f;
        float btnH = 22f;
        ui.roundedRect(btnX, btnY, btnW, btnH, 6f, on ? btnEnabledBg() : btnDisabledBg());
        ui.smallCentered(on ? "Enabled" : "Disabled", btnX + btnW * 0.5f, btnY + 7f,
                on ? btnEnabledText() : btnDisabledText(), false);
    }

    private static String iconForMod(LiteBackend.ModuleEntry mod) {
        String icon = mod.icon();
        if (icon != null && !icon.isEmpty()) return icon;
        return mod.isHud() ? "hud" : "modules";
    }

    private void drawHomeTab(int mx, int my) {
        maxScroll = 0;
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 14;

        ui.roundedRect(x, y, w, 68, 9f, BG_CARD);
        ui.roundedOutline(x, y, w, 68, 9f, BORDER_SUBTLE);
        ui.titleText("Welcome back, " + bridge.playerName(), x + 16, y + 14, textPrimary(), false);
        ui.smallText("Profile: " + bridge.profileName() + "  |  " + bridge.loaderTag()
                + "  |  " + countEnabled() + "/" + bridge.modules().size() + " modules active",
                x + 16, y + 38, textMuted(), false);

        y += 80;
        int qw = (w - 20) / 3;
        drawQuickAction(x, y, qw, 52, "hud", "Edit HUD", "Arrange widgets", mx, my);
        drawQuickAction(x + qw + 10, y, qw, 52, "profile", "Save Profile", bridge.profileName(), mx, my);
        drawQuickAction(x + (qw + 10) * 2, y, qw, 52, "camera", "Screenshots", screenshots.size() + " saved", mx, my);

        y += 66;
        ui.smallText("QUICK TOGGLES", x + 2, y, textMuted(), false);
        y += 16;
        List<LiteBackend.ModuleEntry> mods = bridge.modules();
        int cardW = (w - 12) / 2;
        for (int i = 0; i < Math.min(6, mods.size()); i++) {
            LiteBackend.ModuleEntry m = mods.get(i);
            int cx = x + (i % 2) * (cardW + 12);
            int cy = y + (i / 2) * 44;
            boolean hov = inRect(mx, my, cx, cy, cardW, 36);
            float hs = animSpring("home_qt_" + i, hov ? 1.0F : 0.0F);
            ui.roundedRect(cx, cy - hs * 0.8f, cardW, 36, 8f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
            ui.roundedOutline(cx, cy - hs * 0.8f, cardW, 36, 8f, BORDER_SUBTLE);
            ui.smallText(trimSmall(m.name(), cardW - 60), cx + 14 + hs * 1.2f, cy + 13 - hs * 0.8f,
                    m.isEnabled() ? textPrimary() : textMuted(), false);
            drawMiniSwitch("home_" + m.id(), cx + cardW - 42, cy + 10 - hs * 0.8f, m.isEnabled());
        }
    }

    private void drawQuickAction(int x, int y, int w, int h, String icon, String title, String sub, int mx, int my) {
        boolean hov = inRect(mx, my, x, y, w, h);
        float hs = animSpring("qa_" + title, hov ? 1.0F : 0.0F);
        float yy = y - hs * 1.2f;
        ui.roundedRect(x, yy, w, h, 8f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
        ui.roundedOutline(x, yy, w, h, 8f, UiTheme.blend(BORDER_SUBTLE, BORDER_HOVER, hs));
        ui.icon(icon, x + 14, yy + 18, 16f, textPrimary());
        ui.smallText(title, x + 38, yy + 13, textPrimary(), false);
        ui.smallText(sub, x + 38, yy + 29, textMuted(), false);
    }

    private void drawProfilesTab(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 14;

        ui.roundedRect(x, y, w, 48, 8f, BG_CARD);
        ui.roundedOutline(x, y, w, 48, 8f, BORDER_SUBTLE);
        ui.text("Active Profile: " + bridge.profileName(), x + 16, y + 17, textPrimary(), false);
        boolean saveHov = inRect(mx, my, x + w - 102, y + 11, 88, 26);
        ui.roundedRect(x + w - 102, y + 11, 88, 26, 6f, saveHov ? cardHoverBg() : btnEnabledBg());
        ui.smallCentered("Save Now", x + w - 58, y + 19, saveHov ? textPrimary() : btnEnabledText(), false);

        y += 60;
        List<String> profiles = bridge.profiles();
        int availH = contentH - 88;
        maxScroll = Math.max(0, profiles.size() * 44 - availH);
        ui.pushScissor(x - 2, y, w + 4, availH);
        for (int i = 0; i < profiles.size(); i++) {
            String p = profiles.get(i);
            float ry = y + i * 44.0f - currentScroll;
            if (ry + 36 < y - 6 || ry > y + availH + 6) continue;
            boolean active = p.equalsIgnoreCase(bridge.profileName());
            boolean hov = !draggingScrollbar && inRect(mx, my, x, ry, w, 36);
            float hs = animSpring("prof_" + i, hov ? 1.0F : 0.0F);
            ui.roundedRect(x, ry, w, 36, 8f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
            ui.roundedOutline(x, ry, w, 36, 8f, active ? textPrimary() : BORDER_SUBTLE);
            ui.icon("profile", x + 12, ry + 11, 14f, active ? textPrimary() : textMuted());
            ui.smallText(p, x + 34 + hs * 1.5f, ry + 13, active ? textPrimary() : textMuted(), false);
            String tag = active ? "ACTIVE" : "Click to load";
            ui.smallText(tag, x + w - 14 - ui.smallWidth(tag), ry + 13, active ? textPrimary() : textMuted(), false);
        }
        ui.popScissor();
        drawScrollbar(DESIGN_W - 8, y, availH, mx, my);
    }

    private void drawWardrobeTab(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 12;

        int rightW = 224;
        int gap = 12;
        int leftW = w - rightW - gap;
        int rightX = x + leftW + gap;

        /* Left top bar: OneClient Wardrobe Category Pills (Featured / Outfits / Skins / Emotes / Cosmetics) */
        int tx = x;
        for (int i = 0; i < WARDROBE_TABS.length; i++) {
            int tw = Math.max(58, ui.smallWidth(WARDROBE_TABS[i]) + 18);
            boolean sel = i == wardrobeSubTab;
            boolean hov = inRect(mx, my, tx, y, tw, 24);
            float hs = animSpring("wd_tab_" + i, (!sel && hov) ? 1.0F : 0.0F);
            if (sel) {
                ui.roundedHGradient(tx, y, tw, 24, 6f, UiTheme.accent(), UiTheme.accentSecondary());
            } else {
                ui.roundedRect(tx, y, tw, 24, 6f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
                ui.roundedOutline3D(tx, y, tw, 24, 6f, UiTheme.blend(BORDER_TOP, BORDER_HOVER, hs), BORDER_SUBTLE);
            }
            ui.smallCentered(WARDROBE_TABS[i], tx + tw / 2f, y + 7,
                    sel ? UiTheme.onAccent() : UiTheme.blend(UiTheme.TEXT_MUTED, UiTheme.TEXT, hs), false);
            tx += tw + 5;
        }

        /* Right top bar: Character / Emote Wheel Mode Switcher */
        int modeW = (rightW - 6) / 2;
        String[] modes = { "Character", "Emote Wheel" };
        for (int i = 0; i < 2; i++) {
            int bx = rightX + i * (modeW + 6);
            boolean sel = wardrobePreviewMode == i;
            boolean hov = inRect(mx, my, bx, y, modeW, 24);
            float hs = animSpring("wd_mode_" + i, (!sel && hov) ? 1.0F : 0.0F);
            if (sel) {
                ui.roundedHGradient(bx, y, modeW, 24, 6f, UiTheme.accent(), UiTheme.accentSecondary());
            } else {
                ui.roundedRect(bx, y, modeW, 24, 6f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
                ui.roundedOutline(bx, y, modeW, 24, 6f, UiTheme.blend(BORDER_SUBTLE, BORDER_HOVER, hs));
            }
            ui.smallCentered(modes[i], bx + modeW / 2f, y + 7,
                    sel ? UiTheme.onAccent() : UiTheme.blend(UiTheme.TEXT_MUTED, UiTheme.TEXT, hs), false);
        }

        /* Sub-filter row (Popular / New + section divider) */
        int subY = y + 32;
        boolean popHov = inRect(mx, my, x, subY, 54, 18);
        boolean newHov = inRect(mx, my, x + 58, subY, 42, 18);
        ui.smallText("Popular", x + 2, subY + 4, !wardrobeNewOnly ? UiTheme.TEXT : (popHov ? UiTheme.TEXT : UiTheme.TEXT_FAINT), false);
        ui.smallText("New", x + 58, subY + 4, wardrobeNewOnly ? UiTheme.accent() : (newHov ? UiTheme.TEXT : UiTheme.TEXT_FAINT), false);
        String secTitle = wardrobeNewOnly ? "NEW ARRIVALS" : WARDROBE_TABS[wardrobeSubTab].toUpperCase(Locale.ROOT);
        ui.smallCentered(secTitle, x + leftW * 0.5f, subY + 4, UiTheme.TEXT_FAINT, false);
        ui.rect(x, subY + 18, leftW, 1f, BORDER_SUBTLE);

        /* Left Catalog Grid (3-Column Smooth Scrollable Cards) */
        List<WardrobeItem> visible = getVisibleWardrobeItems();
        int gridTop = subY + 24;
        int gridH = contentH - 74;
        int cols = 3;
        int cardGap = 8;
        int cardH = 122;
        float cw = (leftW - cardGap * (cols - 1)) / (float) cols;
        int rows = (visible.size() + cols - 1) / cols;
        int totalH = rows == 0 ? 0 : rows * (cardH + cardGap) - cardGap + 6;
        maxScroll = Math.max(0, totalH - gridH);

        ui.pushScissor(x - 2, gridTop, leftW + 4, gridH);
        if (visible.isEmpty()) {
            ui.textCentered("No items in this filter", x + leftW * 0.5f, gridTop + 44, UiTheme.TEXT_FAINT, false);
        } else {
            for (int i = 0; i < visible.size(); i++) {
                WardrobeItem item = visible.get(i);
                int col = i % cols;
                int row = i / cols;
                float cx = x + col * (cw + cardGap);
                float cy = gridTop + row * (cardH + cardGap) - currentScroll;
                if (cy + cardH < gridTop - 6 || cy > gridTop + gridH + 6) continue;

                boolean eq = selectedWardrobe[wardrobeSubTab] == i;
                boolean hov = !draggingScrollbar && inRect(mx, my, cx, cy, cw, cardH);
                float hs = animSpring("wd_card_" + wardrobeSubTab + "_" + i, hov ? 1.0F : 0.0F);
                float yy = cy - hs * 1.2F;

                ui.roundedRect(cx, yy, cw, cardH, 8f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
                ui.roundedOutline3D(cx, yy, cw, cardH, 8f,
                        eq ? UiTheme.accent() : UiTheme.blend(BORDER_TOP, BORDER_HOVER, hs),
                        eq ? UiTheme.accentSecondary() : BORDER_SUBTLE);

                /* Preview Thumbnail Box */
                float prevH = 58f;
                ui.roundedRect(cx + 6, yy + 6, cw - 12, prevH, 6f, 0xCC111520);
                ui.roundedHGradient(cx + 6, yy + 6, cw - 12, prevH, 6f,
                        UiTheme.withAlpha(item.swatchA, 0x3A), UiTheme.withAlpha(item.swatchB, 0x26));
                ui.icon(item.icon, cx + cw * 0.5f - 10f, yy + 24f, 20f,
                        eq ? UiTheme.accent() : UiTheme.blend(0xFFDCE4F2, item.swatchA, 0.55f));
                if (item.isNew) {
                    ui.roundedRect(cx + cw * 0.5f - 16f, yy + 3f, 32f, 11f, 3f, 0xFF18C49C);
                    ui.smallCentered("NEW", cx + cw * 0.5f, yy + 4.5f, 0xFF0A1210, false);
                }

                /* Name + Subtitle */
                ui.smallText(trimSmall(item.name, (int) (cw - 12)), cx + 7, yy + 69, UiTheme.TEXT, false);
                ui.smallText(item.subtitle, cx + 7, yy + 81, 0xFF4ADE80, false);

                /* Bottom Equip Button */
                float btnY = yy + 96f;
                if (eq) {
                    ui.roundedHGradient(cx + 6, btnY, cw - 12, 20f, 5f, UiTheme.accent(), UiTheme.accentSecondary());
                    ui.smallCentered("Equipped", cx + cw * 0.5f, btnY + 5.5f, UiTheme.onAccent(), false);
                } else {
                    ui.roundedRect(cx + 6, btnY, cw - 12, 20f, 5f, UiTheme.blend(BG_TILE, BG_CARD_HOVER, hs));
                    ui.roundedOutline(cx + 6, btnY, cw - 12, 20f, 5f, UiTheme.blend(BORDER_SUBTLE, BORDER_HOVER, hs));
                    ui.smallCentered("+ Equip", cx + cw * 0.5f, btnY + 5.5f, UiTheme.TEXT, false);
                }
            }
        }
        ui.popScissor();
        drawScrollbar(x + leftW + 3, gridTop, gridH, mx, my);

        /* Right Panel: Interactive 3D Character Preview / Emote Wheel */
        int stageY = subY;
        int stageH = contentH - 50;
        ui.roundedRect(rightX, stageY, rightW, stageH, 9f, 0xCC11141E);
        ui.roundedOutline3D(rightX, stageY, rightW, stageH, 9f, BORDER_TOP, BORDER_SUBTLE);

        if (wardrobePreviewMode == 0) {
            /* Reset View Button */
            boolean rstHov = inRect(mx, my, rightX + rightW - 76, stageY + 8, 68, 20);
            float rh = animSpring("wd_reset", rstHov ? 1.0F : 0.0F);
            ui.roundedRect(rightX + rightW - 76, stageY + 8, 68, 20, 5f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, rh));
            ui.roundedOutline(rightX + rightW - 76, stageY + 8, 68, 20, 5f, UiTheme.blend(BORDER_SUBTLE, BORDER_HOVER, rh));
            ui.smallCentered("Reset view", rightX + rightW - 42, stageY + 13,
                    UiTheme.blend(UiTheme.TEXT_MUTED, UiTheme.TEXT, rh), false);

            ui.smallText("Drag to rotate 360\u00B0", rightX + 10, stageY + 13, UiTheme.TEXT_FAINT, false);

            float curYaw = wardrobeYawSpring.target(wardrobeYawTarget).update();
            int centerX = rightX + rightW / 2;
            int pedY = stageY + stageH - 72;

            /* Subtle stage floor pedestal glow */
            ui.radialGlow(centerX, pedY - 12, 68f, UiTheme.withAlpha(UiTheme.accent(), 0x2A));
            ui.roundedRect(centerX - 44, pedY - 4, 88, 6, 3f, 0x44FFFFFF);

            if (mc != null && mc.thePlayer != null) {
                /* Live 3D Player Model rendered via GuiInventory with smooth drag rotation */
                GlStateManager.pushMatrix();
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                float lookX = (float) Math.sin(Math.toRadians(curYaw)) * 80.0F;
                float prevYaw = mc.thePlayer.rotationYaw;
                float prevBody = mc.thePlayer.renderYawOffset;
                float prevHead = mc.thePlayer.rotationYawHead;
                mc.thePlayer.renderYawOffset = curYaw;
                mc.thePlayer.rotationYaw = curYaw;
                mc.thePlayer.rotationYawHead = curYaw;
                GuiInventory.drawEntityOnScreen(centerX, pedY - 4, 66, lookX * 0.25F, 0.0F, mc.thePlayer);
                mc.thePlayer.renderYawOffset = prevBody;
                mc.thePlayer.rotationYaw = prevYaw;
                mc.thePlayer.rotationYawHead = prevHead;
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                GlStateManager.enableBlend();
                GlStateManager.popMatrix();
            } else {
                /* Main-Menu fallback: crisp Player Skin Avatar Card + active username */
                ui.roundedRect(centerX - 30, stageY + 86, 60, 60, 10f, BG_TILE);
                ui.roundedOutline3D(centerX - 30, stageY + 86, 60, 60, 10f, UiTheme.accent(), BORDER_SUBTLE);
                ui.playerHead(bridge.playerName(), centerX - 24, stageY + 92, 48f, 1.0f);
                ui.titleCentered(bridge.playerName(), centerX, stageY + 158, UiTheme.TEXT, false);
                ui.smallCentered("Join a world for live 3D preview", centerX, stageY + 178, UiTheme.TEXT_FAINT, false);
            }

            /* Active Loadout Summary Footer inside Preview Panel */
            WardrobeItem curItem = WARDROBE_CATALOG[wardrobeSubTab][Math.min(selectedWardrobe[wardrobeSubTab], WARDROBE_CATALOG[wardrobeSubTab].length - 1)];
            ui.roundedRect(rightX + 8, stageY + stageH - 54, rightW - 16, 46, 7f, BG_CARD);
            ui.roundedOutline(rightX + 8, stageY + stageH - 54, rightW - 16, 46, 7f, BORDER_SUBTLE);
            ui.smallText("EQUIPPED (" + WARDROBE_TABS[wardrobeSubTab].toUpperCase(Locale.ROOT) + ")", rightX + 16, stageY + stageH - 46, UiTheme.TEXT_FAINT, false);
            ui.smallText(trimSmall(curItem.name, rightW - 34), rightX + 16, stageY + stageH - 30, UiTheme.accent(), false);
        } else {
            /* Emote Wheel Mode (6-Slot Quick Emote Wheel Framework) */
            ui.smallCentered("EMOTE WHEEL SLOTS", rightX + rightW * 0.5f, stageY + 14, UiTheme.TEXT_FAINT, false);
            int slotW = (rightW - 24) / 2;
            for (int i = 0; i < WARDROBE_EMOTE_SLOTS.length; i++) {
                int col = i % 2;
                int row = i / 2;
                int sx = rightX + 8 + col * (slotW + 8);
                int sy = stageY + 38 + row * 52;
                boolean sel = selectedEmoteSlot == i;
                boolean hov = inRect(mx, my, sx, sy, slotW, 44);
                float hs = animSpring("wd_emote_" + i, hov ? 1.0F : 0.0F);
                ui.roundedRect(sx, sy - hs, slotW, 44, 7f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
                ui.roundedOutline3D(sx, sy - hs, slotW, 44, 7f,
                        sel ? UiTheme.accent() : UiTheme.blend(BORDER_TOP, BORDER_HOVER, hs), BORDER_SUBTLE);
                ui.smallText("Slot " + (i + 1), sx + 8, sy + 7 - hs, UiTheme.TEXT_FAINT, false);
                ui.smallText(WARDROBE_EMOTE_SLOTS[i], sx + 8, sy + 22 - hs, sel ? UiTheme.accent() : UiTheme.TEXT, false);
            }
            ui.smallCentered("Bind emote wheel in Controls", rightX + rightW * 0.5f, stageY + stageH - 22, UiTheme.TEXT_FAINT, false);
        }
    }

    private List<WardrobeItem> getVisibleWardrobeItems() {
        List<WardrobeItem> out = new ArrayList<>();
        for (WardrobeItem item : WARDROBE_CATALOG[wardrobeSubTab]) {
            if (!wardrobeNewOnly || item.isNew) {
                out.add(item);
            }
        }
        return out;
    }

    private void drawScreenshotsTab(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 12;

        ui.smallText(screenshots.size() + " screenshot(s) in .minecraft/screenshots", x + 2, y + 7, textMuted(), false);
        boolean openHov = inRect(mx, my, x + w - 96, y, 96, 24);
        float oh = animSpring("shot_open", openHov ? 1.0F : 0.0F);
        ui.roundedRect(x + w - 96, y, 96, 24, 6f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, oh));
        ui.roundedOutline(x + w - 96, y, 96, 24, 6f, UiTheme.blend(BORDER_SUBTLE, BORDER_HOVER, oh));
        ui.smallCentered("Open Folder", x + w - 48, y + 7, textPrimary(), false);

        y += 34;
        int availH = contentH - 58;
        maxScroll = Math.max(0, screenshots.size() * 40 - availH);
        ui.pushScissor(x - 2, y, w + 4, availH);
        if (screenshots.isEmpty()) {
            ui.textCentered("No screenshots yet (press F2 in-game)", x + w / 2f, y + 48, textMuted(), false);
        } else {
            for (int i = 0; i < screenshots.size(); i++) {
                File f = screenshots.get(i);
                float ry = y + i * 40.0f - currentScroll;
                if (ry + 34 < y - 6 || ry > y + availH + 6) continue;
                boolean hov = !draggingScrollbar && inRect(mx, my, x, ry, w, 34);
                float hs = animSpring("shot_" + i, hov ? 1.0F : 0.0F);
                ui.roundedRect(x, ry, w, 34, 7f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
                ui.roundedOutline(x, ry, w, 34, 7f, UiTheme.blend(BORDER_SUBTLE, BORDER_HOVER, hs));
                ui.icon("camera", x + 12, ry + 10, 14f, textPrimary());
                ui.smallText(trimSmall(f.getName(), w - 200), x + 34 + hs * 1.5f, ry + 12, textPrimary(), false);
                String meta = SHOT_DATE.format(new Date(f.lastModified())) + " \u00B7 " + Math.max(1L, f.length() / 1024L) + " KB";
                ui.smallText(meta, x + w - 12 - ui.smallWidth(meta), ry + 12, textMuted(), false);
            }
        }
        ui.popScissor();
        drawScrollbar(DESIGN_W - 8, y, availH, mx, my);
    }

    private void drawSettingsTab(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 12;

        ui.smallText("ADAPT MODERN THEMES (" + ACCENT_IDS.length + ")", x + 2, y, textMuted(), false);
        y += 14;
        int cols = 6;
        int sw = (w - (cols - 1) * 6) / cols;
        String activeAccent = bridge.activeAccentId();
        for (int i = 0; i < ACCENT_IDS.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int sx = x + col * (sw + 6);
            int sy = y + row * 28;
            boolean sel = ACCENT_IDS[i].equalsIgnoreCase(activeAccent);
            boolean hov = inRect(mx, my, sx, sy, sw, 24);
            float hs = animSpring("theme_" + i, hov ? 1.0F : 0.0F);
            ui.roundedRect(sx, sy, sw, 24, 6f, UiTheme.blend(BG_CARD, BG_CARD_HOVER, hs));
            ui.roundedOutline(sx, sy, sw, 24, 6f, sel ? textPrimary() : BORDER_SUBTLE);
            ui.roundedHGradient(sx + 6, sy + 6, 12, 12, 6f, ACCENT_SWATCHES[i], ACCENT_SWATCHES_2[i]);
            ui.smallText(ACCENT_LABELS[i], sx + 22, sy + 7, sel ? textPrimary() : textMuted(), false);
        }

        y += 92;

        /* Menu Scale + Font Style Dual Control Strip */
        int halfW = (w - 10) / 2;
        int panelH = 48;
        MixLite mix = MixLite.get();

        /* Left Card: Menu Scale Presets */
        ui.roundedRect(x, y, halfW, panelH, 8f, BG_CARD);
        ui.roundedOutline(x, y, halfW, panelH, 8f, BORDER_SUBTLE);
        ui.smallText("MENU SCALE", x + 10, y + 6, textMuted(), false);
        String scaleVal = Math.round(mix.menuScale() * 100.0f) + "%";
        ui.smallText(scaleVal, x + halfW - 10 - ui.smallWidth(scaleVal), y + 6, textPrimary(), false);
        int pillGap = 4;
        int pillW = (halfW - 20 - pillGap * (MENU_SCALE_PRESETS.length - 1)) / MENU_SCALE_PRESETS.length;
        for (int i = 0; i < MENU_SCALE_PRESETS.length; i++) {
            int px = x + 10 + i * (pillW + pillGap);
            int py = y + 20;
            boolean sel = Math.abs(mix.menuScale() - MENU_SCALE_PRESETS[i]) < 0.03f;
            boolean hov = inRect(mx, my, px, py, pillW, 20);
            ui.roundedRect(px, py, pillW, 20, 5f, sel ? btnEnabledBg() : (hov ? BG_CARD_HOVER : BG_TILE));
            ui.smallCentered(MENU_SCALE_LABELS[i], px + pillW * 0.5f, py + 6,
                    sel ? btnEnabledText() : textMuted(), false);
        }

        /* Right Card: Font Style Presets */
        int rx = x + halfW + 10;
        ui.roundedRect(rx, y, halfW, panelH, 8f, BG_CARD);
        ui.roundedOutline(rx, y, halfW, panelH, 8f, BORDER_SUBTLE);
        ui.smallText("FONT STYLE", rx + 10, y + 6, textMuted(), false);
        String fontLbl = mix.uiFontStyleLabel();
        ui.smallText(fontLbl, rx + halfW - 10 - ui.smallWidth(fontLbl), y + 6, textPrimary(), false);
        int fpW = (halfW - 20 - pillGap * (FONT_PILL_LABELS.length - 1)) / FONT_PILL_LABELS.length;
        for (int i = 0; i < FONT_PILL_LABELS.length; i++) {
            int px = rx + 10 + i * (fpW + pillGap);
            int py = y + 20;
            boolean sel = mix.uiFontStyle() == FONT_PILL_VALUES[i];
            boolean hov = inRect(mx, my, px, py, fpW, 20);
            ui.roundedRect(px, py, fpW, 20, 5f, sel ? btnEnabledBg() : (hov ? BG_CARD_HOVER : BG_TILE));
            ui.smallCentered(FONT_PILL_LABELS[i], px + fpW * 0.5f, py + 6,
                    sel ? btnEnabledText() : textMuted(), false);
        }

        y += panelH + 10;
        drawSettingsList(bridge.globalSettings(), x, y, w, contentH - 188, mx, my);
    }

    private List<String> collectSettingTabs(List<LiteBackend.SettingEntry> all) {
        List<String> tabs = new ArrayList<>();
        for (LiteBackend.SettingEntry s : all) {
            String t = (s.tab() == null || s.tab().isEmpty()) ? "General" : s.tab();
            if (!tabs.contains(t)) tabs.add(t);
        }
        return tabs;
    }

    private List<LiteBackend.SettingEntry> filterModuleSettings(List<LiteBackend.SettingEntry> all, List<String> tabs) {
        String activeSub = settingsSubTab;
        if (tabs.size() > 1 && (activeSub == null || !tabs.contains(activeSub))) {
            activeSub = tabs.get(0);
            settingsSubTab = activeSub;
        }
        String q = modFilterQuery.trim().toLowerCase(Locale.ROOT);
        List<LiteBackend.SettingEntry> out = new ArrayList<>();
        for (LiteBackend.SettingEntry s : all) {
            if (tabs.size() > 1 && q.isEmpty()) {
                String t = (s.tab() == null || s.tab().isEmpty()) ? "General" : s.tab();
                if (!t.equals(activeSub)) continue;
            }
            if (!q.isEmpty()) {
                String hay = (s.name() + " " + s.description() + " " + s.section() + " " + s.tab()).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            out.add(s);
        }
        return out;
    }

    private void drawModuleSettingsPage(LiteBackend.ModuleEntry mod, int x, int y, int w, int h, int mx, int my) {
        List<LiteBackend.SettingEntry> all = mod.settings();
        List<String> tabs = collectSettingTabs(all);
        int listY = y + 4;
        int listHeight = h - 4;

        /* OneClient-style Sub-Category Tabs with crisp Accent underline */
        if (tabs.size() > 1) {
            int tx = x;
            for (int i = 0; i < tabs.size(); i++) {
                String tabName = tabs.get(i);
                int tw = Math.max(46, ui.smallWidth(tabName) + 18);
                boolean sel = tabName.equals(settingsSubTab) && modFilterQuery.isEmpty();
                boolean hov = inRect(mx, my, tx, y, tw, 24);
                float hs = animSpring("mod_subtab_" + i, (!sel && hov) ? 1.0F : 0.0F);
                ui.smallCentered(tabName, tx + tw * 0.5f, y + 6,
                        sel ? textPrimary() : textMuted(), false);
                if (sel) {
                    ui.roundedRect(tx + 4, y + 21, tw - 8, 2.5f, 1.25f, btnEnabledBg());
                }
                tx += tw + 8;
            }
            ui.rect(x, y + 24, w, 1f, borderCol());
            listY = y + 30;
            listHeight = h - 30;
        }
        drawSettingsList(filterModuleSettings(all, tabs), x, listY, w, listHeight, mx, my);
    }

    private float[] computeSettingsRowOffsets(List<LiteBackend.SettingEntry> list, boolean showSections) {
        float[] ys = new float[list.size() + 1];
        float cur = 0f;
        String lastSec = null;
        for (int i = 0; i < list.size(); i++) {
            String sec = list.get(i).section();
            if (showSections && sec != null && !sec.isEmpty() && !sec.equals(lastSec)) {
                cur += (i == 0 ? 22f : 28f);
                lastSec = sec;
            }
            ys[i] = cur;
            cur += (list.get(i).kind() == LiteBackend.SettingKind.COLOR ? 76f : 52f);
        }
        ys[list.size()] = cur;
        return ys;
    }

    private void drawSettingsList(List<LiteBackend.SettingEntry> list, int x, int y, int w, int h, int mx, int my) {
        boolean showSections = (activeTab == Tab.MODULES && settingsMod != null);
        float[] offsets = computeSettingsRowOffsets(list, showSections);
        float totalH = offsets[list.size()];
        maxScroll = Math.max(0, Math.round(totalH - h));
        ui.pushScissor(x - 2, y, w + 4, h);
        if (list.isEmpty()) {
            ui.textCentered("No matching settings", x + w / 2f, y + 40, UiTheme.TEXT_FAINT, false);
        } else {
            String lastSec = null;
            for (int i = 0; i < list.size(); i++) {
                LiteBackend.SettingEntry s = list.get(i);
                float ry = y + offsets[i] - currentScroll;
                String sec = s.section();
                if (showSections && sec != null && !sec.isEmpty() && !sec.equals(lastSec)) {
                    lastSec = sec;
                    float hy = ry - 18f;
                    if (hy + 18f >= y - 6 && hy <= y + h + 6) {
                        ui.smallText(sec, x + 2, hy + 2, textMuted(), false);
                        int secW = ui.smallWidth(sec);
                        ui.rect(x + secW + 10, hy + 7, Math.max(0, w - secW - 12), 1f, borderCol());
                    }
                }
                if (ry + 46 < y - 6 || ry > y + h + 6) continue;
                boolean hov = !draggingScrollbar && inRect(mx, my, x, ry, w, 46);
                switch (s.kind()) {
                    case TOGGLE:
                        ui.roundedRect(x, ry, w, 44, 8f, hov ? cardHoverBg() : cardBg());
                        ui.roundedOutline(x, ry, w, 44, 8f, borderCol());
                        ui.smallText(s.name(), x + 14, ry + 9, textPrimary(), false);
                        ui.smallText(s.description(), x + 14, ry + 24, textMuted(), false);
                        drawMiniSwitch(s.id(), x + w - 44, ry + 14, s.boolValue());
                        break;
                    case SLIDER: {
                        boolean drag = (draggingSlider == s);
                        ui.roundedRect(x, ry, w, 46, 8f, (hov || drag) ? cardHoverBg() : cardBg());
                        ui.roundedOutline(x, ry, w, 46, 8f, drag ? textPrimary() : borderCol());
                        ui.smallText(s.name(), x + 14, ry + 8, textPrimary(), false);
                        String val = s.sliderText();
                        ui.smallText(val, x + w - 14 - ui.smallWidth(val), ry + 8, textPrimary(), false);
                        float tx = x + 14, ty = ry + 30, tw = w - 28;
                        float span = Math.max(0.0001f, s.sliderMax() - s.sliderMin());
                        float ratio = Math.max(0f, Math.min(1f, (s.sliderValue() - s.sliderMin()) / span));
                        ui.roundedRect(tx, ty, tw, 5, 2.5f, btnDisabledBg());
                        float fw = Math.max(6f, tw * ratio);
                        ui.roundedRect(tx, ty, fw, 5, 2.5f, btnEnabledBg());
                        float knobR = 6.0f;
                        ui.roundedRect(tx + fw - knobR, ty + 2.5f - knobR, knobR * 2f, knobR * 2f, knobR, btnEnabledBg());
                        break;
                    }
                    case CHOICE: {
                        ui.roundedRect(x, ry, w, 44, 8f, hov ? cardHoverBg() : cardBg());
                        ui.roundedOutline(x, ry, w, 44, 8f, borderCol());
                        ui.smallText(s.name(), x + 14, ry + 9, textPrimary(), false);
                        ui.smallText(s.description(), x + 14, ry + 24, textMuted(), false);
                        String val = s.choiceLabel();
                        int pw = Math.max(76, ui.smallWidth(val) + 22);
                        int px = x + w - 14 - pw;
                        int pillFill = btnEnabledBg();
                        int pillText = btnEnabledText();
                        if (val != null && val.length() == 7 && val.charAt(0) == '#') {
                            try {
                                int parsed = Integer.parseInt(val.substring(1), 16);
                                pillFill = 0xFF000000 | parsed;
                                int lum = ((parsed >> 16) & 0xFF) * 299 + ((parsed >> 8) & 0xFF) * 587 + (parsed & 0xFF) * 114;
                                pillText = lum > 145000 ? 0xFF0A0C12 : 0xFFFFFFFF;
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        ui.roundedRect(px, ry + 11, pw, 22, 6f, pillFill);
                        ui.smallCentered(val, px + pw / 2f, ry + 17, pillText, false);
                        break;
                    }
                    case KEYBIND: {
                        boolean listening = (listeningKeybind == s);
                        ui.roundedRect(x, ry, w, 44, 8f, hov ? cardHoverBg() : cardBg());
                        ui.roundedOutline(x, ry, w, 44, 8f, listening ? textPrimary() : borderCol());
                        ui.icon("keybind", x + 14, ry + 15, 14f, textPrimary());
                        ui.smallText(s.name(), x + 36, ry + 17, textPrimary(), false);
                        String val = listening ? "Press key..." : s.keyName();
                        int pw = Math.max(76, ui.smallWidth(val) + 22);
                        int px = x + w - 14 - pw;
                        ui.roundedRect(px, ry + 11, pw, 22, 6f, listening ? btnEnabledBg() : btnDisabledBg());
                        ui.smallCentered(val, px + pw / 2f, ry + 17, listening ? btnEnabledText() : textPrimary(), false);
                        break;
                    }
                    case COLOR: {
                        int curRgb = s.colorRgb();
                        int opaque = 0xFF000000 | (curRgb & 0x00FFFFFF);
                        String hex = String.format(Locale.ROOT, "#%06X", curRgb & 0x00FFFFFF);
                        ui.roundedRect(x, ry, w, 70, 8f, hov ? cardHoverBg() : cardBg());
                        ui.roundedOutline(x, ry, w, 70, 8f, borderCol());
                        ui.smallText(s.name(), x + 14, ry + 8, textPrimary(), false);
                        /* Live color swatch + Hex pill on top right */
                        int hexW = ui.smallWidth(hex) + 26;
                        int hexX = x + w - 14 - hexW;
                        ui.roundedRect(hexX, ry + 6, hexW, 15, 4f, btnDisabledBg());
                        ui.roundedRect(hexX + 4, ry + 8.5f, 10, 10, 3f, opaque);
                        ui.roundedOutline(hexX + 4, ry + 8.5f, 10, 10, 3f, borderCol());
                        ui.smallText(hex, hexX + 18, ry + 9.5f, textPrimary(), false);

                        /* 8 Quick Color Swatches */
                        float swX = x + 14f;
                        float swY = ry + 26f;
                        for (int si = 0; si < QUICK_COLOR_SWATCHES.length; si++) {
                            int sc = QUICK_COLOR_SWATCHES[si];
                            boolean sel = (sc & 0x00FFFFFF) == (curRgb & 0x00FFFFFF);
                            ui.roundedRect(swX + si * 20f, swY, 16f, 14f, 4f, sc);
                            ui.roundedOutline(swX + si * 20f, swY, 16f, 14f, 4f, sel ? 0xFFFFFFFF : 0x44FFFFFF);
                        }

                        /* Full 6-segment Rainbow Hue Spectrum Bar */
                        float hx = x + 14f;
                        float hy = ry + 48f;
                        float hw = w - 28f;
                        int[] stops = { 0xFFFF2020, 0xFFFFFF20, 0xFF20FF20, 0xFF20FFFF, 0xFF2020FF, 0xFFFF20FF, 0xFFFF2020 };
                        float segW = hw / 6.0f;
                        for (int seg = 0; seg < 6; seg++) {
                            ui.hGradient(hx + seg * segW, hy, segW + 0.5f, 10f, stops[seg], stops[seg + 1]);
                        }
                        ui.roundedOutline(hx, hy, hw, 10f, 3f, 0x55FFFFFF);
                        float[] hsb = java.awt.Color.RGBtoHSB((curRgb >>> 16) & 0xFF, (curRgb >>> 8) & 0xFF, curRgb & 0xFF, null);
                        float knobX = hx + hsb[0] * hw;
                        ui.roundedRect(knobX - 3f, hy - 2f, 6f, 14f, 3f, 0xFFFFFFFF);
                        ui.roundedOutline(knobX - 3f, hy - 2f, 6f, 14f, 3f, 0xAA000000);
                        break;
                    }
                }
            }
        }
        ui.popScissor();
        drawScrollbar(DESIGN_W - 8, y, h, mx, my);
    }

    private void drawMiniSwitch(String key, float x, float y, boolean on) {
        float t = animSpring("sw_" + key, on ? 1.0F : 0.0F);
        int trackL = UiTheme.blend(0xFF282D3D, UiTheme.accent(), t);
        int trackR = UiTheme.blend(0xFF222736, UiTheme.accentSecondary(), t);
        ui.roundedHGradient(x, y, 30, 16, 8f, trackL, trackR);
        float kx = x + 2.0f + 14.0f * t;
        ui.roundedRect(kx, y + 2, 12, 12, 6f, UiTheme.blend(0xFFE0E5F2, UiTheme.onAccent(), t));
    }

    private float scrollbarThumbH(float height) {
        return Math.max(26.0F, height * (height / (height + (float) maxScroll)));
    }

    private void drawScrollbar(float trackX, float top, float height, int mx, int my) {
        scrollbarTrackX = trackX;
        scrollbarTrackTop = top;
        scrollbarTrackH = height;
        if (maxScroll <= 0) return;
        float thumbH = scrollbarThumbH(height);
        float ratio = Math.max(0.0F, Math.min(1.0F, currentScroll / (float) maxScroll));
        float thumbY = top + (height - thumbH) * ratio;
        boolean hov = draggingScrollbar || inRect(mx, my, trackX - 6.0F, top, 14.0F, height);
        float hs = Math.max(0.0F, Math.min(1.0F, scrollbarHoverSpring.target(hov ? 1.0F : 0.0F).update()));
        float barW = 3.0F + hs * 2.0F;
        float drawX = trackX + (3.0F - barW) * 0.5F;
        ui.roundedRect(drawX, top, barW, height, barW * 0.5F, UiTheme.blend(0x881A1E2A, 0xCC242A3A, hs));
        ui.roundedRect(drawX, thumbY, barW, thumbH, barW * 0.5F,
                UiTheme.blend(UiTheme.accentDim(), UiTheme.accent(), hs));
    }

    private void updateScrollbarDrag(float myf) {
        if (!draggingScrollbar || maxScroll <= 0) return;
        float thumbH = scrollbarThumbH(scrollbarTrackH);
        float travel = Math.max(1.0F, scrollbarTrackH - thumbH);
        float rel = (myf - scrollbarTrackTop - scrollbarGrabOffset) / travel;
        scrollTarget = Math.max(0.0F, Math.min((float) maxScroll, rel * maxScroll));
        scrollSpring.snap(scrollTarget);
        currentScroll = scrollTarget;
    }

    private boolean tryBeginScrollbarDrag(float mxf, float myf) {
        if (maxScroll <= 0) return false;
        if (!inRect(mxf, myf, scrollbarTrackX - 6.0F, scrollbarTrackTop, 14.0F, scrollbarTrackH)) {
            return false;
        }
        float thumbH = scrollbarThumbH(scrollbarTrackH);
        float ratio = Math.max(0.0F, Math.min(1.0F, currentScroll / (float) maxScroll));
        float thumbY = scrollbarTrackTop + (scrollbarTrackH - thumbH) * ratio;
        if (myf >= thumbY && myf <= thumbY + thumbH) {
            scrollbarGrabOffset = myf - thumbY;
        } else {
            scrollbarGrabOffset = thumbH * 0.5F;
        }
        draggingScrollbar = true;
        updateScrollbarDrag(myf);
        return true;
    }

    private void updateActiveSlider(float mx) {
        if (draggingSlider == null) return;
        float t = Math.max(0f, Math.min(1f, (mx - draggingSliderX) / (float) Math.max(40, draggingSliderW)));
        float val = draggingSlider.sliderMin() + t * (draggingSlider.sliderMax() - draggingSlider.sliderMin());
        draggingSlider.setSlider(val);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        float mxf = toDesignXF(mouseX);
        float myf = toDesignYF(mouseY);
        int mx = Math.round(mxf);
        int my = Math.round(myf);

        if (mouseButton == 0 && tryBeginScrollbarDrag(mxf, myf)) {
            return;
        }

        /* Top-right Light/Dark Theme toggle & Close buttons */
        int closeBtnX = DESIGN_W - PAD - 26;
        int themeBtnX = closeBtnX - 6 - 26;
        if (mouseButton == 0 && inRect(mx, my, themeBtnX, 12, 26, 26)) {
            lightMode = !lightMode;
            ToastManager.push(ToastManager.Type.INFO, "Menu Theme", lightMode ? "Light Mode" : "Dark Mode", 1400L);
            return;
        }
        if (mouseButton == 0 && inRect(mx, my, closeBtnX, 12, 26, 26)) {
            closing = true;
            return;
        }

        /* Slim 68px Icon Rail clicks */
        int btnSize = 36;
        int btnX = (RAIL_W - btnSize) / 2;
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            int ty = 70 + i * 44;
            if (mouseButton == 0 && inRect(mx, my, btnX, ty, btnSize, btnSize)) {
                activeTab = tabs[i];
                settingsMod = null;
                listeningKeybind = null;
                searchFocused = false;
                resetScroll();
                if (activeTab == Tab.SCREENSHOTS) refreshScreenshots();
                if (activeTab == Tab.MODULES) rebuildCards();
                return;
            }
        }
        if (mouseButton == 0 && inRect(mx, my, btnX, DESIGN_H - 96, btnSize, btnSize)) {
            activeTab = Tab.PROFILES;
            settingsMod = null;
            listeningKeybind = null;
            searchFocused = false;
            resetScroll();
            return;
        }
        if (mouseButton == 0 && inRect(mx, my, btnX, DESIGN_H - 50, btnSize, btnSize)) {
            bridge.openEditHud(this);
            return;
        }

        /* Per-mod settings Back button, Filter box & Sub-tabs */
        if (activeTab == Tab.MODULES && settingsMod != null) {
            if (mouseButton == 0 && inRect(mx, my, contentX + PAD, 12, 72, 26)) {
                settingsMod = null;
                listeningKeybind = null;
                modFilterQuery = "";
                modFilterFocused = false;
                settingsSubTab = "";
                resetScroll();
                rebuildCards();
                return;
            }
            int fSearchX = contentX + (contentW - SEARCH_W) / 2;
            if (mouseButton == 0 && inRect(mx, my, fSearchX, searchY, SEARCH_W, 26)) {
                if (!modFilterQuery.isEmpty() && mx >= fSearchX + SEARCH_W - 24) {
                    modFilterQuery = "";
                    resetScroll();
                }
                modFilterFocused = true;
                return;
            }
            modFilterFocused = false;

            if (mouseButton == 0) {
                int x = contentX + PAD;
                int y = contentY + 8;
                int w = contentW - PAD * 2;
                int h = contentH - 20;
                List<LiteBackend.SettingEntry> all = settingsMod.settings();
                List<String> subTabs = collectSettingTabs(all);
                int listY = y + 4;
                int listHeight = h - 4;
                if (subTabs.size() > 1) {
                    int tx = x;
                    for (String tabName : subTabs) {
                        int tw = Math.max(46, ui.smallWidth(tabName) + 18);
                        if (inRect(mx, my, tx, y, tw, 24)) {
                            settingsSubTab = tabName;
                            modFilterQuery = "";
                            resetScroll();
                            return;
                        }
                        tx += tw + 8;
                    }
                    listY = y + 30;
                    listHeight = h - 30;
                }
                handleSettingsListClick(filterModuleSettings(all, subTabs), x, listY, w, listHeight, mx, my);
            }
            return;
        }

        switch (activeTab) {
            case HOME: if (mouseButton == 0) handleHomeClick(mx, my); break;
            case MODULES: handleModulesClick(mx, my, mouseButton); break;
            case PROFILES: if (mouseButton == 0) handleProfilesClick(mx, my); break;
            case WARDROBE: if (mouseButton == 0) handleWardrobeClick(mx, my); break;
            case SCREENSHOTS: if (mouseButton == 0) handleScreenshotsClick(mx, my); break;
            case SETTINGS: if (mouseButton == 0) handleSettingsTabClick(mx, my); break;
        }
    }

    private void handleModulesClick(int mx, int my, int btn) {
        int cSearchX = contentX + (contentW - SEARCH_W) / 2;
        if (btn == 0 && inRect(mx, my, cSearchX, searchY, SEARCH_W, 26)) {
            if (!searchQuery.isEmpty() && mx >= cSearchX + SEARCH_W - 24) {
                searchQuery = "";
                resetScroll();
                rebuildCards();
            }
            searchFocused = true;
            return;
        }
        searchFocused = false;

        /* Category pills */
        int cx = contentX + PAD;
        for (LiteBackend.ModGroup g : activeGroups) {
            int cw = Math.max(54, ui.smallWidth(groupChipLabel(g)) + 20);
            if (btn == 0 && inRect(mx, my, cx, chipY, cw, CHIP_HEIGHT)) {
                selectedGroup = g;
                resetScroll();
                rebuildCards();
                return;
            }
            cx += cw + 6;
        }

        /* 4-Column Compact Matte Card clicks */
        if (my < listTop || my > listTop + listH) return;
        float cw = cardWidth();
        float bodyH = CARD_HEIGHT - CARD_FOOTER;
        for (CardSlot slot : cards) {
            float x = contentX + PAD + slot.col * (cw + CARD_GAP);
            float y = listTop + 2 + slot.row * (CARD_HEIGHT + CARD_GAP) - currentScroll;
            if (!inRect(mx, my, x, y, cw, CARD_HEIGHT)) continue;

            LiteBackend.ModuleEntry mod = slot.entry;
            /* Favorite ★ Pin click in top-right corner */
            float fx = x + cw - 22f;
            float fy = y + 4f;
            if (btn == 0 && inRect(mx, my, fx, fy, 18f, 18f)) {
                mod.toggleFavorite();
                ToastManager.push(ToastManager.Type.INFO, mod.isFavorite() ? "Pinned Favorite" : "Removed Favorite", mod.name(), 1400L);
                if (selectedGroup == LiteBackend.ModGroup.FAVORITES) rebuildCards();
                return;
            }
            /* Bottom Enabled/Disabled button toggles module; clicking upper card body or right-click opens Settings */
            float btnY = y + CARD_HEIGHT - 30f;
            boolean onToggleBtn = inRect(mx, my, x + 10f, btnY, cw - 20f, 22f);
            if (mod.hasSettings() && (btn == 1 || (btn == 0 && !onToggleBtn))) {
                settingsMod = mod;
                settingsSubTab = "";
                modFilterQuery = "";
                modFilterFocused = false;
                resetScroll();
                listeningKeybind = null;
                searchFocused = false;
                return;
            }
            if (btn == 0) {
                mod.toggle();
                return;
            }
        }
    }

    private void handleHomeClick(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 94;
        int qw = (w - 20) / 3;
        if (inRect(mx, my, x, y, qw, 52)) { bridge.openEditHud(this); return; }
        if (inRect(mx, my, x + qw + 10, y, qw, 52)) { bridge.saveProfile(); return; }
        if (inRect(mx, my, x + (qw + 10) * 2, y, qw, 52)) {
            activeTab = Tab.SCREENSHOTS;
            refreshScreenshots();
            return;
        }
        int qy = y + 82;
        List<LiteBackend.ModuleEntry> mods = bridge.modules();
        int cardW = (w - 12) / 2;
        for (int i = 0; i < Math.min(6, mods.size()); i++) {
            int cx = x + (i % 2) * (cardW + 12);
            int cy = qy + (i / 2) * 44;
            if (inRect(mx, my, cx, cy, cardW, 36)) {
                mods.get(i).toggle();
                return;
            }
        }
    }

    private void handleProfilesClick(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 14;
        if (inRect(mx, my, x + w - 102, y + 11, 88, 26)) {
            bridge.saveProfile();
            return;
        }
        y += 60;
        List<String> profiles = bridge.profiles();
        for (int i = 0; i < profiles.size(); i++) {
            float ry = y + i * 44.0f - currentScroll;
            if (inRect(mx, my, x, ry, w, 36)) {
                bridge.selectProfile(profiles.get(i));
                rebuildCards();
                return;
            }
        }
    }

    private void handleWardrobeClick(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 12;
        int rightW = 224;
        int gap = 12;
        int leftW = w - rightW - gap;
        int rightX = x + leftW + gap;

        /* Category pills */
        int tx = x;
        for (int i = 0; i < WARDROBE_TABS.length; i++) {
            int tw = Math.max(58, ui.smallWidth(WARDROBE_TABS[i]) + 18);
            if (inRect(mx, my, tx, y, tw, 24)) {
                wardrobeSubTab = i;
                wardrobeNewOnly = false;
                resetScroll();
                return;
            }
            tx += tw + 5;
        }

        /* Character / Emote Wheel switcher */
        int modeW = (rightW - 6) / 2;
        for (int i = 0; i < 2; i++) {
            int bx = rightX + i * (modeW + 6);
            if (inRect(mx, my, bx, y, modeW, 24)) {
                wardrobePreviewMode = i;
                return;
            }
        }

        /* Popular / New filter */
        int subY = y + 32;
        if (inRect(mx, my, x, subY, 54, 18)) {
            wardrobeNewOnly = false;
            resetScroll();
            return;
        }
        if (inRect(mx, my, x + 58, subY, 42, 18)) {
            wardrobeNewOnly = true;
            resetScroll();
            return;
        }

        /* Right Preview Stage clicks (Reset view / drag-rotate / Emote Wheel slots) */
        int stageY = subY;
        int stageH = contentH - 50;
        if (wardrobePreviewMode == 0) {
            if (inRect(mx, my, rightX + rightW - 76, stageY + 8, 68, 20)) {
                wardrobeYawTarget = 22.0F;
                return;
            }
            if (inRect(mx, my, rightX, stageY, rightW, stageH)) {
                draggingWardrobePreview = true;
                wardrobeDragStartX = mx;
                wardrobeDragStartYaw = wardrobeYawTarget;
                return;
            }
        } else {
            int slotW = (rightW - 24) / 2;
            for (int i = 0; i < WARDROBE_EMOTE_SLOTS.length; i++) {
                int col = i % 2;
                int row = i / 2;
                int sx = rightX + 8 + col * (slotW + 8);
                int sy = stageY + 38 + row * 52;
                if (inRect(mx, my, sx, sy, slotW, 44)) {
                    selectedEmoteSlot = i;
                    ToastManager.push(ToastManager.Type.INFO, "Emote Wheel", "Selected Slot " + (i + 1) + ": " + WARDROBE_EMOTE_SLOTS[i], 1500L);
                    return;
                }
            }
        }

        /* Left 3-Column Catalog Card clicks */
        int gridTop = subY + 24;
        int gridH = contentH - 74;
        if (!inRect(mx, my, x, gridTop, leftW, gridH)) return;
        List<WardrobeItem> visible = getVisibleWardrobeItems();
        int cols = 3;
        int cardGap = 8;
        int cardH = 122;
        float cw = (leftW - cardGap * (cols - 1)) / (float) cols;
        for (int i = 0; i < visible.size(); i++) {
            int col = i % cols;
            int row = i / cols;
            float cx = x + col * (cw + cardGap);
            float cy = gridTop + row * (cardH + cardGap) - currentScroll;
            if (inRect(mx, my, cx, cy, cw, cardH)) {
                selectedWardrobe[wardrobeSubTab] = i;
                WardrobeItem chosen = visible.get(i);
                if (chosen.name.equals("Mix Founder (Gold Slash)")) {
                    MixLite.get().setEquippedCapeId("founder_gold");
                } else if (chosen.name.equals("No Cape")) {
                    MixLite.get().setEquippedCapeId("none");
                } else if (chosen.name.equals("Mix Founder Wings")) {
                    MixLite.get().setEquippedWingsId(mix.client.ornithe.cosmetics.WingsRenderer.FOUNDER_GOLD);
                } else if (chosen.name.equals("Dragon Wings")) {
                    MixLite.get().setEquippedWingsId(mix.client.ornithe.cosmetics.WingsRenderer.DRAGON_CRIMSON);
                } else if (chosen.name.equals("Crystal Wings")) {
                    MixLite.get().setEquippedWingsId(mix.client.ornithe.cosmetics.WingsRenderer.CRYSTAL_FROST);
                } else if (chosen.name.equals("Seraph Angel Wings")) {
                    MixLite.get().setEquippedWingsId(mix.client.ornithe.cosmetics.WingsRenderer.ANGEL_SERAPH);
                } else if (chosen.name.equals("Cyber Accent Wings")) {
                    MixLite.get().setEquippedWingsId(mix.client.ornithe.cosmetics.WingsRenderer.NEON_CYBER);
                } else if (chosen.name.equals("Void Butterfly Wings")) {
                    MixLite.get().setEquippedWingsId(mix.client.ornithe.cosmetics.WingsRenderer.VOID_AMETHYST);
                } else if (chosen.name.equals("No Wings")) {
                    MixLite.get().setEquippedWingsId(mix.client.ornithe.cosmetics.WingsRenderer.NONE);
                }
                ToastManager.push(ToastManager.Type.SUCCESS, "Wardrobe Equipped", chosen.name, 1600L);
                return;
            }
        }
    }

    private void handleScreenshotsClick(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 12;
        if (inRect(mx, my, x + w - 96, y, 96, 24)) {
            openFileDesktop(bridge.screenshotsDir());
            return;
        }
        y += 34;
        for (int i = 0; i < screenshots.size(); i++) {
            float ry = y + i * 40.0f - currentScroll;
            if (inRect(mx, my, x, ry, w, 34)) {
                openFileDesktop(screenshots.get(i));
                return;
            }
        }
    }

    private void handleSettingsTabClick(int mx, int my) {
        int x = contentX + PAD;
        int w = contentW - PAD * 2;
        int y = contentY + 26;
        int cols = 6;
        int sw = (w - (cols - 1) * 6) / cols;
        for (int i = 0; i < ACCENT_IDS.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int sx = x + col * (sw + 6);
            int sy = y + row * 28;
            if (inRect(mx, my, sx, sy, sw, 24)) {
                bridge.applyAccent(ACCENT_IDS[i]);
                ToastManager.push(ToastManager.Type.INFO, "Theme Applied", ACCENT_LABELS[i], 1600L);
                return;
            }
        }
        int panelY = y + 92;
        int halfW = (w - 10) / 2;
        int pillGap = 4;
        int pillW = (halfW - 20 - pillGap * (MENU_SCALE_PRESETS.length - 1)) / MENU_SCALE_PRESETS.length;
        for (int i = 0; i < MENU_SCALE_PRESETS.length; i++) {
            int px = x + 10 + i * (pillW + pillGap);
            int py = panelY + 20;
            if (inRect(mx, my, px, py, pillW, 20)) {
                MixLite.get().setMenuScale(MENU_SCALE_PRESETS[i]);
                ToastManager.push(ToastManager.Type.INFO, "Menu Scale", MENU_SCALE_LABELS[i], 1400L);
                return;
            }
        }
        int rx = x + halfW + 10;
        int fpW = (halfW - 20 - pillGap * (FONT_PILL_LABELS.length - 1)) / FONT_PILL_LABELS.length;
        for (int i = 0; i < FONT_PILL_LABELS.length; i++) {
            int px = rx + 10 + i * (fpW + pillGap);
            int py = panelY + 20;
            if (inRect(mx, my, px, py, fpW, 20)) {
                MixLite.get().setUiFontStyle(FONT_PILL_VALUES[i]);
                ToastManager.push(ToastManager.Type.INFO, "Font Style", MixLite.get().uiFontStyleLabel(), 1500L);
                return;
            }
        }
        handleSettingsListClick(bridge.globalSettings(), x, panelY + 58, w, contentH - 188, mx, my);
    }

    private void handleSettingsListClick(List<LiteBackend.SettingEntry> list,
                                         int x, int y, int w, int h, int mx, int my) {
        if (my < y || my > y + h) return;
        boolean showSections = (activeTab == Tab.MODULES && settingsMod != null);
        float[] offsets = computeSettingsRowOffsets(list, showSections);
        for (int i = 0; i < list.size(); i++) {
            LiteBackend.SettingEntry s = list.get(i);
            float ry = y + offsets[i] - currentScroll;
            float rowH = (s.kind() == LiteBackend.SettingKind.COLOR ? 70f : 46f);
            if (!inRect(mx, my, x, ry, w, rowH)) continue;
            switch (s.kind()) {
                case COLOR: {
                    /* 8 Quick Swatches */
                    float swX = x + 14f;
                    float swY = ry + 26f;
                    for (int si = 0; si < QUICK_COLOR_SWATCHES.length; si++) {
                        if (inRect(mx, my, swX + si * 20f, swY, 16f, 14f)) {
                            s.setColorRgb(QUICK_COLOR_SWATCHES[si]);
                            bridge.saveProfile();
                            return;
                        }
                    }
                    /* Hue Spectrum Bar */
                    float hx = x + 14f;
                    float hy = ry + 48f;
                    float hw = w - 28f;
                    if (inRect(mx, my, hx, hy - 3f, hw, 16f)) {
                        float hue = Math.max(0.0f, Math.min(1.0f, (mx - hx) / Math.max(1.0f, hw)));
                        int rgb = 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.88f, 1.0f) & 0x00FFFFFF);
                        s.setColorRgb(rgb);
                        bridge.saveProfile();
                        return;
                    }
                    return;
                }
                case TOGGLE:
                    s.setBool(!s.boolValue());
                    bridge.saveProfile();
                    return;
                case SLIDER:
                    draggingSlider = s;
                    draggingSliderX = x + 14;
                    draggingSliderW = w - 28;
                    updateActiveSlider(mx);
                    return;
                case CHOICE:
                    s.cycleChoice();
                    bridge.saveProfile();
                    return;
                case KEYBIND:
                    listeningKeybind = s;
                    return;
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        draggingScrollbar = false;
        draggingWardrobePreview = false;
        if (draggingSlider != null) {
            draggingSlider = null;
            bridge.saveProfile();
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (listeningKeybind != null) {
            if (keyCode != Keyboard.KEY_ESCAPE && keyCode > 0) {
                listeningKeybind.setKeyCode(keyCode);
                bridge.saveProfile();
            }
            listeningKeybind = null;
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (settingsMod != null) {
                settingsMod = null;
                settingsSubTab = "";
                modFilterQuery = "";
                modFilterFocused = false;
                resetScroll();
                rebuildCards();
                return;
            }
            closing = true;
            openSpring.target(0.0F);
            return;
        }
        if (keyCode == bridge.modMenuKeyCode() && !searchFocused && !modFilterFocused) {
            closing = true;
            openSpring.target(0.0F);
            return;
        }
        if (activeTab == Tab.MODULES && settingsMod != null) {
            if (keyCode == Keyboard.KEY_BACK && !modFilterQuery.isEmpty()) {
                modFilterQuery = modFilterQuery.substring(0, modFilterQuery.length() - 1);
                resetScroll();
                return;
            }
            if (typedChar >= 32 && typedChar != 127 && modFilterQuery.length() < 28) {
                modFilterFocused = true;
                modFilterQuery += typedChar;
                resetScroll();
                return;
            }
        }
        if (activeTab == Tab.MODULES && settingsMod == null) {
            if (keyCode == Keyboard.KEY_BACK && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                resetScroll();
                rebuildCards();
                return;
            }
            if (typedChar >= 32 && typedChar != 127 && searchQuery.length() < 28) {
                searchFocused = true;
                searchQuery += typedChar;
                resetScroll();
                rebuildCards();
            }
        }
    }

    private int countEnabled() {
        int c = 0;
        for (LiteBackend.ModuleEntry m : bridge.modules()) {
            if (m.isEnabled()) c++;
        }
        return c;
    }

    private String trimSmall(String text, int maxW) {
        if (text == null) return "";
        if (ui.smallWidth(text) <= maxW) return text;
        int end = text.length();
        while (end > 1 && ui.smallWidth(text.substring(0, end) + "..") > maxW) end--;
        return text.substring(0, Math.max(1, end)) + "..";
    }

    private static void openFileDesktop(File target) {
        if (target == null || !target.exists()) return;
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(target);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
