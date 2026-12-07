package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Color;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.AcrylicGlass;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.modmenu.GuiModMenu;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AccountManager;
import mix.client.mixui.management.account.AccountType;
import mix.client.mixui.management.account.AvatarManager;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.utils.animation.Spring;
import mix.client.mixui.utils.mouse.MouseUtils;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;

/**
 * Main menu, ported one to one from Adapt+ 3.1's {@code AdaptMainMenuScreen}.
 *
 * <p>Every geometry constant, colour, spring and stagger step below is copied
 * from that class (and from its {@code Glass}/{@code Icons} helpers) rather than
 * measured off a screenshot: card 214x151 at radius 10, rows of 26 with a 9 px
 * gap before Quit, wordmark block of DISPLAY(34) + 12, greeting at (14, 13),
 * account pill 30 high at y 12 with a 9 radius, footer 7.5 at height - 11.</p>
 *
 * <p>What could not be carried over from the source: Adapt draws its background
 * nebula and the loading-screen logo reveal with 26.3 render pipelines (GLSL),
 * so this menu uses Mix's own background image and skips the logo-reveal fade
 * of the "M" glyph. Everything else is the same code path.</p>
 */
public class MainScene extends MainMenuScene {

    /* --- AdaptMainMenuScreen constants, verbatim --- */
    private static final float CARD_WIDTH = 214.0F;
    private static final float ROW_HEIGHT = 26.0F;
    private static final float CARD_PAD = 6.0F;
    private static final float QUIT_DIVIDER_GAP = 9.0F;
    private static final float CARD_RADIUS = 10.0F;
    private static final float WORDMARK_GAP = 12.0F;
    private static final float TAG_HEIGHT = 13.0F;
    private static final float TAG_PAD_X = 6.0F;
    private static final float TAG_GAP = 6.0F;
    private static final float TAG_RADIUS = 4.0F;
    private static final float GREETING_X = 14.0F;
    private static final float GREETING_Y = 13.0F;
    private static final float GREETING_GAP = 3.0F;
    private static final float ACCOUNT_PILL_HEIGHT = 30.0F;
    private static final float ACCOUNT_HEAD_SIZE = 20.0F;
    private static final float ACCOUNT_PILL_RADIUS = 9.0F;

    /* --- Adapt Fonts point sizes for the pieces this menu draws --- */
    private static final float DISPLAY_SIZE = 34.0F;    // Fonts.DISPLAY
    private static final float SEMIBOLD_SIZE = 9.0F;    // Fonts.SEMIBOLD
    private static final float REGULAR_SIZE = 9.0F;     // Fonts.REGULAR
    private static final float MEDIUM_SIZE = 9.0F;      // Fonts.MEDIUM
    private static final float SMALL_SIZE = 7.5F;       // Fonts.SMALL
    private static final float GREETING_SIZE = 15.0F;   // Fonts.GREETING
    private static final float GREETING_SUB_SIZE = 9.0F;
    private static final float ICON_SIZE = 10.0F;       // Fonts.ICONS

    /* Adapt Icons.java codepoints (Material Symbols in the same font Mix ships). */
    private static final String ICON_PERSON = "\ue7fd";   // Icons.PERSON
    private static final String ICON_PUBLIC = "\ue80b";   // Icons.PUBLIC
    private static final String ICON_GROUP = "\ue7ef";    // Accounts row
    private static final String ICON_SETTINGS = "\ue8b8"; // Icons.SETTINGS
    private static final String ICON_POWER = "\ue8ac";    // Icons.POWER
    private static final String ICON_MORE = "\ue8d4";     // Icons.SWAP_HORIZ
    /* Same Material Symbols set, the glyph Mix already ships for the wardrobe row. */
    private static final String ICON_CHECKROOM = "\uf19e"; // checkroom (wardrobe)
    private static final String ICON_WALLPAPER = "\ue3f4"; // image / wallpaper

    /* Colours straight out of AdaptMainMenuScreen / Glass. */
    private static final Color ROW_ICON = new Color(255, 255, 255, 153);        // 0x99FFFFFF
    private static final Color ROW_LABEL = new Color(255, 255, 255, 217);       // 0xD9FFFFFF
    private static final Color ROW_HINT = new Color(255, 255, 255, 90);         // 0x5AFFFFFF
    private static final Color QUIT_HOVER = new Color(240, 82, 106);            // 0xFFF0526A
    private static final Color ROW_DIVIDER = new Color(255, 255, 255, 26);      // 0x1AFFFFFF
    private static final Color ROW_HIGHLIGHT = new Color(255, 255, 255, 31);    // 0x1FFFFFFF
    private static final Color TAG_START = new Color(180, 167, 198, 102);       // 0x66B4A7C6
    private static final Color TAG_END = new Color(143, 130, 166, 89);          // 0x598F82A6
    private static final Color TAG_TEXT = new Color(242, 255, 255, 255);        // 0xF2FFFFFF
    private static final Color WORDMARK_BLOB = new Color(0, 0, 0, 85);          // 0x55000000
    private static final Color GREETING_BLOB = new Color(0, 0, 0, 64);          // 0x40000000
    private static final Color GREETING_SUB = new Color(255, 255, 255, 140);    // 0x8CFFFFFF
    private static final Color FOOTER = new Color(255, 255, 255, 116);          // 0x74FFFFFF
    private static final Color PILL_NAME = new Color(255, 255, 255, 230);       // 0xE6FFFFFF
    private static final Color PILL_DOT_ONLINE = new Color(34, 197, 139);       // 0xFF22C58B
    private static final Color PILL_DOT_OFFLINE = new Color(255, 255, 255, 128);
    private static final Color PILL_ICON_REST = new Color(255, 255, 255, 65);   // 0x41FFFFFF

    private final List<MenuItem> items = new ArrayList<MenuItem>();
    private final List<Spring> itemHoverSprings = new ArrayList<Spring>();

    /* AdaptMainMenuScreen springs, same values. */
    private final Spring enterSpring = new Spring(0.0F, 140.0F, 24.0F);
    private final Spring highlightYSpring = new Spring(0.0F, 6400.0F, 160.0F);
    private final Spring highlightAlphaSpring = Spring.snappy(0.0F);
    private final Spring accountPillHoverSpring = new Spring(0.0F, 500.0F, 45.0F);
    private final Spring wallpaperHoverSpring = new Spring(0.0F, 500.0F, 45.0F);

    private int lastHoveredIndex = -1;
    /** Card slide used by the last frame, so clicks hit what is on screen. */
    private float cardOffsetY;
    private float accountPillX;
    private float accountPillY;
    private float accountPillWidth;
    private float wallpaperBtnX;
    private float wallpaperBtnY;
    private float lastScaledHeight = 360.0F;

    public MainScene(GuiMixMainMenu parent) {
        super(parent);
        buildItems();
        resetSprings();
    }

    /**
     * Rows of the card. Adapt's own five stay in their order; Wardrobe is the
     * one entry point the old card/dock used to own that comes back as a row,
     * with the same 26 px height, icon column, label and right-hand hint.
     */
    private static final float BTN_FULL_W = 200.0F;
    private static final float BTN_HALF_W = 97.5F;
    private static final float BTN_H = 22.0F;
    private static final float BTN_GAP = 5.0F;
    private static final Color SILENT_BTN_BG = new Color(242, 242, 245, 242);
    private static final Color SILENT_BTN_HOVER = new Color(255, 255, 255, 255);
    private static final Color SILENT_BTN_BORDER = new Color(220, 220, 226, 255);
    private static final Color SILENT_BTN_BORDER_HOVER = new Color(184, 184, 196, 255);
    private static final Color SILENT_BTN_TEXT = new Color(24, 25, 31, 255);
    private static final Color SILENT_QUIT_BG = new Color(232, 168, 174, 242);
    private static final Color SILENT_QUIT_HOVER = new Color(242, 182, 188, 255);
    private static final Color SILENT_QUIT_BORDER = new Color(217, 149, 156, 255);
    private static final Color SILENT_QUIT_TEXT = new Color(107, 21, 32, 255);

    private static final class SilentBtn {
        final String label;
        final int row;
        final int col; // 0 = full, 1 = left half, 2 = right half
        final boolean danger;
        final Runnable action;

        SilentBtn(String label, int row, int col, boolean danger, Runnable action) {
            this.label = label;
            this.row = row;
            this.col = col;
            this.danger = danger;
            this.action = action;
        }

        float x(float centerX) {
            if (col == 2) return centerX + BTN_GAP * 0.5F;
            return centerX - BTN_FULL_W * 0.5F;
        }

        float w() {
            return col == 0 ? BTN_FULL_W : BTN_HALF_W;
        }

        float y(float stackTopY) {
            return stackTopY + row * (BTN_H + BTN_GAP);
        }
    }

    private final List<SilentBtn> silentButtons = new ArrayList<SilentBtn>();

    private void buildItems() {
        items.clear();
        silentButtons.clear();

        silentButtons.add(new SilentBtn("SINGLEPLAYER", 0, 0, false, new Runnable() {
            @Override public void run() { mc.displayGuiScreen(new GuiSelectWorld(getParent())); }
        }));
        silentButtons.add(new SilentBtn("MULTIPLAYER", 1, 0, false, new Runnable() {
            @Override public void run() { mc.displayGuiScreen(new GuiMultiplayer(getParent())); }
        }));
        silentButtons.add(new SilentBtn("MOD MENU", 2, 1, false, new Runnable() {
            @Override public void run() { mc.displayGuiScreen(new GuiModMenu()); }
        }));
        silentButtons.add(new SilentBtn("WARDROBE", 2, 2, false, new Runnable() {
            @Override public void run() { setCurrentScene(getSceneByClass(WardrobeScene.class)); }
        }));
        silentButtons.add(new SilentBtn("OPTIONS...", 3, 1, false, new Runnable() {
            @Override public void run() { mc.displayGuiScreen(new GuiOptions(getParent(), mc.gameSettings)); }
        }));
        silentButtons.add(new SilentBtn("QUIT GAME", 3, 2, true, new Runnable() {
            @Override public void run() { mc.shutdown(); }
        }));

        itemHoverSprings.clear();
    }

    @Override
    public void initScene() {
        resetSprings();
    }

    @Override
    public void initGui() {
        buildItems();
        resetSprings();
    }

    private void resetSprings() {
        enterSpring.snap(0.0F);
        enterSpring.target(1.0F);
        highlightAlphaSpring.snap(0.0F);
        highlightAlphaSpring.target(0.0F);
        lastHoveredIndex = -1;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        nvg.setupAndDraw(new Runnable() {
            @Override
            public void run() {
                drawMenu(nvg, mouseX, mouseY);
            }
        });
    }

    private void drawMenu(NanoVGManager nvg, int mouseX, int mouseY) {
        ScaledResolution sr = new ScaledResolution(mc);
        float width = sr.getScaledWidth();
        float height = sr.getScaledHeight();
        lastScaledHeight = height;
        float enter = Math.max(0.0F, Math.min(1.0F, enterSpring.update()));

        drawWordmark(nvg, width, enter, sr);

        float centerX = width * 0.5F;
        float stackTopY = contentTopY(sr) + wordmarkBlockHeight();
        cardOffsetY = 0.0F;

        for (SilentBtn btn : silentButtons) {
            float bx = btn.x(centerX);
            float by = btn.y(stackTopY);
            float bw = btn.w();
            boolean hovered = MouseUtils.isInside(mouseX, mouseY, bx, by, bw, BTN_H);

            Color bg = btn.danger
                    ? (hovered ? SILENT_QUIT_HOVER : SILENT_QUIT_BG)
                    : (hovered ? SILENT_BTN_HOVER : SILENT_BTN_BG);
            Color border = btn.danger
                    ? SILENT_QUIT_BORDER
                    : (hovered ? SILENT_BTN_BORDER_HOVER : SILENT_BTN_BORDER);
            Color textCol = btn.danger ? SILENT_QUIT_TEXT : SILENT_BTN_TEXT;

            nvg.drawRoundedRect(bx, by, bw, BTN_H, 5.0F, bg);
            nvg.drawOutlineRoundedRect(bx, by, bw, BTN_H, 5.0F, 1.0F, border);
            nvg.drawCenteredTextMid(btn.label, bx + bw * 0.5F, by + BTN_H * 0.5F, textCol, 8.5F, Fonts.DEMIBOLD);
        }

        drawAccountPill(nvg, mouseX, mouseY, width, 1.0F);
        drawGreeting(nvg, 1.0F);
        drawFooter(nvg, width, height, 1.0F);
    }

    private void drawWordmark(NanoVGManager nvg, float width, float enter, ScaledResolution sr) {
        float alpha = staggerAlpha(enter, 0);
        float displaySize = effectiveDisplaySize(sr.getScaledHeight());
        float wordGap = effectiveWordmarkGap(sr.getScaledHeight());
        float cardY = contentTopY(sr) + wordmarkBlockHeight();
        String name = "Mix Client";
        String tag = "v" + Mix.getInstance().getVersion();
        float nameWidth = nvg.getTextWidth(name, displaySize, Fonts.DEMIBOLD);
        float tagWidth = nvg.getTextWidth(tag, SEMIBOLD_SIZE, Fonts.DEMIBOLD) + TAG_PAD_X * 2.0F;
        float groupWidth = nameWidth + TAG_GAP + tagWidth;
        float startX = width / 2.0F - groupWidth / 2.0F;
        float centerY = cardY - wordGap - displaySize / 2.0F + (1.0F - alpha) * 6.0F;
        float wordCenterX = startX + nameWidth / 2.0F;

        drawBlob(nvg, wordCenterX - nameWidth * 0.85F, centerY - displaySize * 0.85F,
                nameWidth * 1.7F, displaySize * 1.7F, scaleAlpha(WORDMARK_BLOB, alpha));
        Color accentGlow = accentSecondary();
        drawBlob(nvg, wordCenterX - nameWidth * 0.65F, centerY - displaySize * 0.65F,
                nameWidth * 1.3F, displaySize * 1.3F,
                scaleAlpha(new Color(accentGlow.getRed(), accentGlow.getGreen(), accentGlow.getBlue(), 42), alpha));

        nvg.save();
        nvg.setAlpha(alpha);
        nvg.drawText(name, startX, centerY - displaySize / 2.0F, Color.WHITE,
                displaySize, Fonts.DEMIBOLD);
        nvg.restore();

        float tagAlpha = staggerAlpha(enter, 1);
        float tagX = wordCenterX + nameWidth / 2.0F + TAG_GAP;
        float tagY = centerY - displaySize * 0.34F - TAG_HEIGHT / 2.0F + (1.0F - tagAlpha) * 3.0F;
        if (tagAlpha <= 0.01F) {
            return;
        }

        Color primary = accent();
        Color secondary = accentSecondary();
        Color tagFrom = new Color(primary.getRed(), primary.getGreen(), primary.getBlue(), 112);
        Color tagTo = new Color(secondary.getRed(), secondary.getGreen(), secondary.getBlue(), 96);
        nvg.save();
        nvg.setAlpha(tagAlpha);
        AcrylicGlass.draw(nvg, tagX, tagY, tagWidth, TAG_HEIGHT, TAG_RADIUS, 0.0F, 0.0F);
        drawHorizontalGradientRoundedRect(nvg, tagX, tagY, tagWidth, TAG_HEIGHT, TAG_RADIUS,
                tagFrom, tagTo);
        nvg.drawOutlineRoundedRect(tagX, tagY, tagWidth, TAG_HEIGHT, TAG_RADIUS, 0.8F,
                new Color(primary.getRed(), primary.getGreen(), primary.getBlue(), 145));
        nvg.drawCenteredText(tag, tagX + tagWidth / 2.0F, tagY + TAG_HEIGHT / 2.0F - SEMIBOLD_SIZE / 2.0F,
                TAG_TEXT, SEMIBOLD_SIZE, Fonts.DEMIBOLD);
        nvg.restore();
    }

    private void drawAccountPill(NanoVGManager nvg, int mouseX, int mouseY, float width, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }

        AccountManager accountManager = Mix.getInstance().getAccountManager();
        Account account = accountManager.getCurrentAccount();
        String name = account != null ? account.getName() : mc.getSession().getUsername();
        String subtitle = subtitle(account);

        float infoWidth = Math.max(nvg.getTextWidth(name, MEDIUM_SIZE, Fonts.MEDIUM),
                nvg.getTextWidth(subtitle, SMALL_SIZE, Fonts.REGULAR) + 8.0F);
        float pillWidth = 33.0F + infoWidth + 12.0F + 12.0F;
        float pillX = width - pillWidth - 12.0F;
        accountPillX = pillX;
        accountPillY = 12.0F;
        accountPillWidth = pillWidth;

        float hover = clamp(accountPillHoverSpring.target(
                MouseUtils.isInside(mouseX, mouseY, pillX, 12.0F, pillWidth, ACCOUNT_PILL_HEIGHT)
                        ? 1.0F : 0.0F).update());

        nvg.save();
        nvg.setAlpha(alpha);
        AcrylicGlass.draw(nvg, pillX, 12.0F, pillWidth, ACCOUNT_PILL_HEIGHT, ACCOUNT_PILL_RADIUS,
                0.0F, 0.0F);
        if (hover > 0.01F) {
            nvg.drawRoundedRect(pillX, 12.0F, pillWidth, ACCOUNT_PILL_HEIGHT, ACCOUNT_PILL_RADIUS,
                    scaleAlpha(ROW_HIGHLIGHT, hover));
        }

        float headX = pillX + 5.0F;
        drawBlob(nvg, headX - 8.0F, 11.0F, 36.0F, 32.0F, new Color(0, 0, 0, 89));
        java.io.File avatar = AvatarManager.getInstance().getAvatarFile(account);
        float headRadius = Math.max(1.5F, ACCOUNT_HEAD_SIZE * 0.1F);
        if (avatar != null && avatar.isFile()) {
            nvg.drawRoundedImage(avatar, headX, 17.0F, ACCOUNT_HEAD_SIZE, ACCOUNT_HEAD_SIZE, headRadius);
        } else {
            nvg.drawPlayerHead(new ResourceLocation("textures/entity/steve.png"), headX, 17.0F,
                    ACCOUNT_HEAD_SIZE, ACCOUNT_HEAD_SIZE, headRadius);
        }

        float textX = headX + ACCOUNT_HEAD_SIZE + 8.0F;
        nvg.drawText(name, textX, 22.0F - MEDIUM_SIZE / 2.0F,
                blend(PILL_NAME, Color.WHITE, hover), MEDIUM_SIZE, Fonts.MEDIUM);
        nvg.drawCircle(textX + 2.0F, 33.0F, 1.8F, account != null ? PILL_DOT_ONLINE : PILL_DOT_OFFLINE);
        nvg.drawText(subtitle, textX + 7.0F, 33.0F - SMALL_SIZE / 2.0F, FOOTER, SMALL_SIZE, Fonts.REGULAR);

        nvg.save();
        nvg.setAlpha(alpha);
        nvg.save();
        NanoVG.nvgTranslate(nvg.getContext(), (1.0F - hover) * -2.5F, 0.0F);
        nvg.drawCenteredTextMid(ICON_MORE, pillX + pillWidth - 13.0F, 27.0F,
                blend(PILL_ICON_REST, accent(), hover), ICON_SIZE * 0.9F, Fonts.MATERIAL);
        nvg.restore();
        nvg.restore();
        nvg.restore();
    }

    private void drawGreeting(NanoVGManager nvg, float enter) {
        float greeting = staggerAlpha(enter, 2);
        if (greeting <= 0.01F) {
            return;
        }

        String name = mc.getSession().getUsername();
        LocalDateTime now = LocalDateTime.now();
        String title = timeOfDayGreeting(now.getHour()) + ", " + name;
        String subtitle = daySubtitle(now.getDayOfWeek());
        float x = GREETING_X - (1.0F - greeting) * 6.0F;
        float titleCenter = GREETING_Y + GREETING_SIZE / 2.0F;
        float subCenter = GREETING_Y + GREETING_SIZE + GREETING_GAP + GREETING_SUB_SIZE / 2.0F;
        float blobWidth = Math.max(nvg.getTextWidth(title, GREETING_SIZE, Fonts.DEMIBOLD),
                nvg.getTextWidth(subtitle, GREETING_SUB_SIZE, Fonts.REGULAR)) + 48.0F;
        float blobHeight = subCenter + GREETING_SUB_SIZE / 2.0F - GREETING_Y + 36.0F;

        drawBlob(nvg, x - 24.0F, -5.0F, blobWidth, blobHeight,
                scaleAlpha(GREETING_BLOB, greeting));

        nvg.save();
        nvg.setAlpha(greeting);
        nvg.drawText(title, x, titleCenter - GREETING_SIZE / 2.0F, Color.WHITE,
                GREETING_SIZE, Fonts.DEMIBOLD);
        nvg.drawText(subtitle, x + 1.0F, subCenter - GREETING_SUB_SIZE / 2.0F, GREETING_SUB,
                GREETING_SUB_SIZE, Fonts.REGULAR);
        nvg.restore();
    }

    private void drawFooter(NanoVGManager nvg, float width, float height, float enter) {
        float entry = staggerAlpha(enter, 2);
        if (entry <= 0.01F) {
            return;
        }

        String left = "\u00a9 2026 Mix Client. All rights reserved.";
        String right = "Minecraft " + mc.getVersion();
        nvg.save();
        nvg.setAlpha(entry);
        nvg.drawText(left, 12.0F, height - 11.0F - SMALL_SIZE / 2.0F, FOOTER,
                SMALL_SIZE, Fonts.REGULAR);
        nvg.drawText(right, width - 12.0F - nvg.getTextWidth(right, SMALL_SIZE, Fonts.REGULAR),
                height - 11.0F - SMALL_SIZE / 2.0F, FOOTER, SMALL_SIZE, Fonts.REGULAR);
        nvg.restore();
    }

    private static float staggerAlpha(float alpha, int index) {
        return Math.max(0.0F, Math.min(1.0F, alpha * 1.6F - index * 0.08F));
    }

    private static float wordmarkBlockHeight() {
        return DISPLAY_SIZE + WORDMARK_GAP;
    }

    private static float effectiveRowHeight(float screenHeight) {
        return screenHeight < 285.0F ? 22.0F : ROW_HEIGHT;
    }

    private static float effectiveQuitGap(float screenHeight) {
        return screenHeight < 285.0F ? 6.0F : QUIT_DIVIDER_GAP;
    }

    private static float effectiveDisplaySize(float screenHeight) {
        if (screenHeight >= 310.0F) {
            return DISPLAY_SIZE;
        }
        float t = clamp((screenHeight - 230.0F) / 80.0F);
        return 20.0F + (DISPLAY_SIZE - 20.0F) * t;
    }

    private static float effectiveWordmarkGap(float screenHeight) {
        return screenHeight < 285.0F ? 8.0F : WORDMARK_GAP;
    }

    private float cardHeight() {
        return 4 * BTN_H + 3 * BTN_GAP;
    }

    private float contentTopY(ScaledResolution sr) {
        float h = sr.getScaledHeight();
        lastScaledHeight = h;
        float displaySize = effectiveDisplaySize(h);
        float wordGap = effectiveWordmarkGap(h);
        float realBlockH = displaySize + wordGap + cardHeight();
        float safeTop = 46.0F;
        float safeBottom = h - 22.0F;
        float centeredTop = safeTop + Math.max(0.0F, (safeBottom - safeTop - realBlockH) / 2.0F);
        float cardY = centeredTop + displaySize + wordGap;
        return cardY - wordmarkBlockHeight();
    }

    private float rowY(float cardY, int index) {
        float y = cardY + CARD_PAD + index * effectiveRowHeight(lastScaledHeight);
        if (index >= items.size() - 1) {
            y += effectiveQuitGap(lastScaledHeight);
        }
        return y;
    }

    private static String subtitle(Account account) {
        if (account == null) {
            return "Launcher session";
        }
        AccountType type = account.getType();
        if (type == AccountType.MICROSOFT) {
            return "Microsoft account";
        }
        if (type == AccountType.TOKEN) {
            return "Token account";
        }
        if (type == AccountType.LAUNCHER) {
            return "Launcher account";
        }
        return "Offline account";
    }

    private static String timeOfDayGreeting(int hour) {
        if (hour >= 5 && hour < 12) {
            return "Good morning";
        }
        if (hour >= 12 && hour < 17) {
            return "Good afternoon";
        }
        return hour >= 17 ? "Good evening" : "Up late";
    }

    private static String daySubtitle(DayOfWeek day) {
        if (day == DayOfWeek.FRIDAY) {
            return "Welcome back. Happy Friday";
        }
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return "Welcome back. Enjoy your weekend";
        }
        return "Welcome back";
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return;
        }

        if (MouseUtils.isInside(mouseX, mouseY, accountPillX, accountPillY, accountPillWidth,
                ACCOUNT_PILL_HEIGHT)) {
            setCurrentScene(getSceneByClass(AccountScene.class));
            return;
        }

        ScaledResolution sr = new ScaledResolution(mc);
        float centerX = sr.getScaledWidth() * 0.5F;
        float stackTopY = contentTopY(sr) + wordmarkBlockHeight();
        for (SilentBtn btn : silentButtons) {
            if (MouseUtils.isInside(mouseX, mouseY, btn.x(centerX), btn.y(stackTopY), btn.w(), BTN_H)) {
                btn.action.run();
                return;
            }
        }
    }

    /* --- small drawing helpers (NanoVG equivalents of Adapt Render2D calls) --- */

    /** Render2D.fillHorizontalRoundedGradient: a left-to-right linear paint. */
    private static void drawHorizontalGradientRoundedRect(NanoVGManager nvg, float x, float y,
                                                          float width, float height, float radius,
                                                          Color from, Color to) {
        long context = nvg.getContext();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGPaint paint = NVGPaint.calloc(stack);
            NVGColor start = NVGColor.calloc(stack);
            NVGColor end = NVGColor.calloc(stack);
            rgba(start, from);
            rgba(end, to);
            NanoVG.nvgBeginPath(context);
            NanoVG.nvgRoundedRect(context, x, y, width, height, radius);
            NanoVG.nvgFillPaint(context,
                    NanoVG.nvgLinearGradient(context, x, y, x + width, y, start, end, paint));
            NanoVG.nvgFill(context);
        }
    }

    /**
     * Render2D.drawBlob: a radial soft blob rendered with stack-allocated NanoVG structs.
     */
    private static void drawBlob(NanoVGManager nvg, float x, float y, float width, float height,
                                 Color color) {
        if (color == null || color.getAlpha() == 0 || width <= 0.0F || height <= 0.0F) {
            return;
        }

        long context = nvg.getContext();
        float centerX = x + width / 2.0F;
        float centerY = y + height / 2.0F;
        float outer = Math.max(width, height) / 2.0F;
        float inner = Math.max(1.0F, Math.min(width, height) * 0.5F * 0.35F);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGPaint paint = NVGPaint.calloc(stack);
            NVGColor centre = NVGColor.calloc(stack);
            NVGColor edge = NVGColor.calloc(stack);
            rgba(centre, color);
            rgba(edge, new Color(color.getRed(), color.getGreen(), color.getBlue(), 0));
            NanoVG.nvgBeginPath(context);
            NanoVG.nvgRoundedRect(context, centerX - outer, centerY - outer,
                    outer * 2.0F, outer * 2.0F, outer);
            NanoVG.nvgFillPaint(context,
                    NanoVG.nvgRadialGradient(context, centerX, centerY, inner, outer,
                            centre, edge, paint));
            NanoVG.nvgFill(context);
        }
    }

    private static void rgba(NVGColor target, Color color) {
        NanoVG.nvgRGBA((byte) color.getRed(), (byte) color.getGreen(),
                (byte) color.getBlue(), (byte) color.getAlpha(), target);
    }

    private static Color accent() {
        return mix.client.mixui.gui.modmenu.ModMenuTheme.primary();
    }

    private static Color accentSecondary() {
        return mix.client.mixui.gui.modmenu.ModMenuTheme.secondary();
    }

    private static Color scaleAlpha(Color color, float factor) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, Math.round(color.getAlpha() * clamp(factor)))));
    }

    private static Color blend(Color from, Color to, float amount) {
        float t = clamp(amount);
        return new Color(
                Math.round(from.getRed() + (to.getRed() - from.getRed()) * t),
                Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * t),
                Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * t),
                Math.round(from.getAlpha() + (to.getAlpha() - from.getAlpha()) * t));
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static final class MenuItem {
        private final String icon;
        private final String label;
        private final String hint;
        private final Runnable action;

        private MenuItem(String icon, String label, String hint, Runnable action) {
            this.icon = icon;
            this.label = label;
            this.hint = hint;
            this.action = action;
        }
    }
}
