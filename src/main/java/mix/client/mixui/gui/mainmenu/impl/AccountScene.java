package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.lwjgl.input.Keyboard;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.AcrylicGlass;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.injection.interfaces.IMixinMinecraft;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AccountManager;
import mix.client.mixui.management.account.AccountType;
import mix.client.mixui.management.account.AvatarManager;
import mix.client.mixui.management.account.microsoft.MicrosoftAuthentication;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Font;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.mcef.Mcef;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.animation.Spring;
import mix.client.mixui.utils.mouse.MouseUtils;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Session;

/**
 * Accounts panel, ported one to one from Adapt+ 3.1's {@code AccountsScreen}.
 *
 * <p>Every measurement below is copied from that class rather than measured off a
 * screenshot: 18 px page margin, 26 px top bar, 62x26 Back pill at radius 13,
 * 118x26 Add account button, search field clamped between 90 and 200 px, the
 * current-account column at {@code clamp(170, 222, width * 0.24)}, 10 px panel
 * gap, 50 px account cards in a 166 px grid with 58 px row pitch, 8 px card
 * radius, and the same spring values (enter 140/24, snappy hover, scroll
 * 220/22, modal 340/37).</p>
 *
 * <p>What could not be carried over from the source: Adapt renders the panel
 * backdrop with its 26.3 blur pipeline and draws each card's own backdrop blur;
 * here the two big panels reuse Mix's cached blurred wallpaper (AcrylicGlass)
 * and the small cards use the same 20% tint without a per-card blur pass. The
 * Microsoft flow opens Mix's own browser scene instead of Adapt's link modal,
 * because Mix's MicrosoftAuthentication has no URL future to attach one to.
 * Accounts have no "added" timestamp or last-used time in Mix, so those two
 * fields show the same fallbacks Adapt uses when the data is absent.</p>
 */
public class AccountScene extends MainMenuScene {

    /* --- AccountsScreen constants, verbatim --- */
    private static final float MARGIN = 18.0F;
    private static final float TOP_BAR_HEIGHT = 26.0F;
    private static final float PANEL_GAP = 10.0F;
    private static final float CARD_HEIGHT = 50.0F;
    private static final float CARD_ROW_PITCH = 58.0F;
    private static final float CARD_GAP = 8.0F;
    private static final float MIN_CARD_WIDTH = 158.0F;
    private static final float GRID_STEP = 166.0F;
    private static final float CARD_PAD = 10.0F;
    private static final float DRAG_THRESHOLD = 4.0F;

    /* Adapt font point sizes used by the panel. */
    private static final float TITLE_SIZE = 12.0F;   // Fonts.TITLE
    private static final float BODY_SIZE = 9.0F;     // Fonts.REGULAR / MEDIUM
    private static final float SMALL_SIZE = 7.5F;    // Fonts.SMALL
    private static final float ICON_SIZE = 10.0F;    // Fonts.ICONS
    private static final float ICON_LG_SIZE = 15.0F; // Fonts.ICONS_LG

    /* Material Symbols codepoints (same table Adapt's Icons.java uses). */
    private static final String ICON_BACK = "\ue5cb";        // arrow_back
    private static final String ICON_ADD = "\ue145";        // add
    private static final String ICON_SEARCH = "\ue8b6";     // search
    private static final String ICON_COPY = "\ue14d";       // content_copy
    private static final String ICON_TYPE = "\ue9e0";       // badge
    private static final String ICON_ADDED = "\ue8b5";      // timeline
    private static final String ICON_GROUP = "\ue7ef";      // group
    private static final String ICON_DELETE = "\ue872";     // delete
    private static final String ICON_KEY = "\ue0da";        // key (token accounts)
    private static final String ICON_FORWARD = "\ue5cc";    // arrow_forward
    private static final String ICON_CHECK = "\ue5ca";      // check
    private static final String ICON_OPEN = "\ue89e";       // open_in_new
    private static final String ICON_PASTE = "\ue14f";      // content_paste
    private static final String ICON_CLOSE = "\ue5cd";      // close
    private static final String ICON_ERROR = "\ue000";      // error
    private static final String ICON_PUBLIC = "\ue80b";     // public (Microsoft)
    private static final String ICON_PERSON = "\ue7fd";     // person (offline)
    private static final String ICON_IDENTITY = "\ue30a";   // launcher session chip

    /* Colours straight out of AccountsScreen / Glass / Widgets. */
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color DANGER = new Color(240, 82, 106);        // 0xFFF0526A
    private static final Color DANGER_TEXT = new Color(245, 139, 91);   // 0xFFF58B5B
    private static final Color ACTIVE = new Color(34, 197, 139);        // 0xFF22C58B
    private static final Color SIGNING_TEXT = new Color(91, 227, 168);  // 0xFF5BE3A8
    private static final Color DARK_BADGE = new Color(42, 42, 48);      // 0xFF2A2A30

    private final AccountManager accountManager = Mix.getInstance().getAccountManager();

    /* --- springs, same numbers as AccountsScreen --- */
    private final Spring enterSpring = new Spring(0.0F, 140.0F, 24.0F);
    private final Spring scrollSpring = Spring.smooth(0.0F);
    private final Spring modalSpring = new Spring(0.0F, 340.0F, 37.0F);
    private final Spring searchFocusSpring = new Spring(0.0F, 300.0F, 35.0F);
    private final Spring modalWidthSpring = new Spring(0.0F, 400.0F, 40.0F);
    private final Spring modalHeightSpring = new Spring(0.0F, 400.0F, 40.0F);
    private final Spring modalContentAlphaSpring = new Spring(1.0F, 400.0F, 40.0F);
    private final Spring autoLoginSpring;
    private final Spring dragLiftSpring = Spring.snappy(0.0F);

    private final Map<String, Spring> hoverSprings = new HashMap<String, Spring>();
    private final Map<String, Spring> snappySprings = new HashMap<String, Spring>();
    private final Map<String, Spring> switchedPulseSprings = new HashMap<String, Spring>();
    private final Map<String, Spring> signingInSprings = new HashMap<String, Spring>();
    private final Map<String, Spring> cardXSprings = new HashMap<String, Spring>();
    private final Map<String, Spring> cardYSprings = new HashMap<String, Spring>();
    private final Map<String, Spring> cardPresenceSprings = new HashMap<String, Spring>();
    private final Map<String, Rect> renderedCardRects = new HashMap<String, Rect>();
    private final List<Slot> slots = new ArrayList<Slot>();

    private final StringBuilder searchQuery = new StringBuilder();
    private boolean searchFocused;

    private float scrollTarget;
    private float contentHeight;
    private float viewportHeight;
    private boolean initialLayoutDone;
    private float lastScrollY;

    private Rect backButtonRect = Rect.NONE;
    private Rect searchBarRect = Rect.NONE;
    private Rect addButtonRect = Rect.NONE;
    private Rect listViewportRect = Rect.NONE;
    private Rect uuidCopyRect = Rect.NONE;
    private Rect removeCurrentRect = Rect.NONE;
    private Rect autoLoginToggleRect = Rect.NONE;
    private Rect modalCardRect = Rect.NONE;
    private Rect modalPrimaryLeftRect = Rect.NONE;
    private Rect modalPrimaryRightRect = Rect.NONE;
    private Rect modalThirdRect = Rect.NONE;
    private Rect modalAuxButtonRect = Rect.NONE;

    private Modal activeModal = Modal.NONE;
    private Modal renderedModal = Modal.NONE;
    private boolean snapModalSize;
    private Account accountToRemove;

    private final StringBuilder offlineName = new StringBuilder();
    private volatile String offlineError;

    /* Key of the card whose Microsoft refresh is in flight, exactly like
       AccountsScreen.signingInKey. */
    private String signingInKey;

    private String pressedSlotKey;
    private String draggedKey;
    private double pressMouseX;
    private double pressMouseY;
    private boolean draggingCard;
    private float dragOffsetX;
    private float dragOffsetY;
    private float dragCardWidth;
    private Account draggedAccount;
    private double lastMouseX;
    private double lastMouseY;

    public AccountScene(GuiMixMainMenu parent) {
        super(parent);
        this.autoLoginSpring = Spring.snappy(accountManager.isAutoLogin() ? 1.0F : 0.0F);
    }

    @Override
    public void initScene() {
        /* The Microsoft option opens Mix's browser scene, which needs MCEF ready;
           the old account scene warmed it up here for the same reason. */
        if (!Mcef.isInitialized()) {
            Mcef.getClient();
        }
        resetScene();
    }

    @Override
    public void initGui() {
        resetScene();
    }

    private void resetScene() {
        enterSpring.snap(0.0F);
        enterSpring.target(1.0F);
        autoLoginSpring.snap(accountManager.isAutoLogin() ? 1.0F : 0.0F);
        scrollTarget = 0.0F;
        scrollSpring.snap(0.0F);
        searchQuery.setLength(0);
        searchFocused = false;
        activeModal = Modal.NONE;
        renderedModal = Modal.NONE;
        modalSpring.snap(0.0F);
        modalSpring.target(0.0F);
        accountToRemove = null;
        offlineName.setLength(0);
        offlineError = null;
        signingInKey = null;
        slots.clear();
        pressedSlotKey = null;
        draggedKey = null;
        draggingCard = false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ScaledResolution sr = new ScaledResolution(mc);
        Mix instance = Mix.getInstance();
        NanoVGManager nvg = instance.getNanoVGManager();
        nvg.setupAndDraw(new Runnable() {
            @Override
            public void run() {
                drawNanoVG(mouseX, mouseY, partialTicks, sr, instance, nvg);
            }
        });
    }

    public void drawNanoVG(int mouseX, int mouseY, float partialTicks, ScaledResolution sr,
                           Mix instance, NanoVGManager nvg) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
        float width = sr.getScaledWidth();
        float height = sr.getScaledHeight();
        float enter = clamp(enterSpring.update());
        boolean modal = activeModal != Modal.NONE;
        int hitX = modal ? -1000 : mouseX;
        int hitY = modal ? -1000 : mouseY;

        renderTopBar(nvg, width, hitX, hitY, enter);

        float top = 58.0F;
        float bottom = height - 18.0F - 14.0F;
        float currentWidth = Math.max(170.0F, Math.min(222.0F, width * 0.24F));
        renderCurrentAccountPanel(nvg, MARGIN, top, currentWidth, bottom - top, hitX, hitY,
                staggerAlpha(enter, 1.0F));
        float savedX = MARGIN + currentWidth + PANEL_GAP;
        renderSavedAccountsPanel(nvg, savedX, top, width - savedX - MARGIN, bottom - top,
                hitX, hitY, enter);

        text(nvg, "Saved accounts are stored only on this device", MARGIN, height - 16.0F,
                scaleAlpha(argb(0x4DFFFFFF), enter), SMALL_SIZE, Fonts.REGULAR);
        int saved = accountManager.getAccounts().size();
        String count = saved + (saved == 1 ? " saved account" : " saved accounts");
        text(nvg, count, width - MARGIN - nvg.getTextWidth(count, SMALL_SIZE, Fonts.REGULAR),
                height - 16.0F, scaleAlpha(argb(0x4DFFFFFF), enter), SMALL_SIZE, Fonts.REGULAR);

        renderModalOverlay(nvg, width, height, mouseX, mouseY, enter);
    }

    // ------------------------------------------------------------------ top bar

    protected boolean showBackButton() {
        return true;
    }

    private void renderTopBar(NanoVGManager nvg, float width, int mouseX, int mouseY, float alpha) {
        float slide = MARGIN - (1.0F - alpha) * 6.0F;
        if (showBackButton()) {
            backButtonRect = new Rect(MARGIN, MARGIN, 62.0F, TOP_BAR_HEIGHT);
            float backHover = clamp(getSnappySpring("back")
                    .target(backButtonRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());

            nvg.save();
            nvg.setAlpha(alpha);
            AcrylicGlass.draw(nvg, backButtonRect.x, slide, backButtonRect.w, backButtonRect.h,
                    13.0F, 0.0F, 0.0F);
            nvg.restore();
            nvg.drawRoundedRect(backButtonRect.x, slide, backButtonRect.w, backButtonRect.h, 13.0F,
                    scaleAlpha(argb(0x1AFFFFFF), alpha * backHover));

            float centerY = slide + 13.0F;
            nvg.save();
            nvg.translate(-backHover * 1.5F, 0.0F);
            iconCentered(nvg, ICON_BACK, 32.0F, centerY, ICON_SIZE,
                    scaleAlpha(blend(argb(0xCCFFFFFF), WHITE, backHover), alpha));
            nvg.restore();
            text(nvg, "Back", 41.0F, centerY, scaleAlpha(argb(0xE6FFFFFF), alpha), BODY_SIZE,
                    Fonts.REGULAR);
        } else {
            backButtonRect = Rect.NONE;
        }

        addButtonRect = new Rect(width - MARGIN - 118.0F, MARGIN, 118.0F, TOP_BAR_HEIGHT);
        float addHover = clamp(getHoverSpring("addBtn")
                .target(addButtonRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        float addY = Math.round(slide - addHover * 1.5F);
        nvg.save();
        nvg.setAlpha(alpha);
        AcrylicGlass.draw(nvg, addButtonRect.x, addY, addButtonRect.w, addButtonRect.h, 13.0F,
                0.0F, 0.0F);
        nvg.restore();
        nvg.drawRoundedRect(addButtonRect.x, addY, addButtonRect.w, addButtonRect.h, 13.0F,
                scaleAlpha(blend(argb(0x0AFFFFFF), argb(0x14FFFFFF), addHover), alpha));
        nvg.drawRoundedRect(addButtonRect.x, addY, addButtonRect.w, addButtonRect.h, 13.0F,
                scaleAlpha(withAlpha(accent(), 71 + (int) (40.0F * addHover)), alpha));

        String addLabel = "Add account";
        float groupWidth = nvg.getTextWidth(addLabel, BODY_SIZE, Fonts.MEDIUM) + 16.0F;
        float groupX = addButtonRect.x + 59.0F - groupWidth / 2.0F;
        iconCentered(nvg, ICON_ADD, groupX + 5.0F, addY + 13.0F, ICON_SIZE,
                scaleAlpha(WHITE, alpha));
        text(nvg, addLabel, groupX + 16.0F, addY + 13.0F, scaleAlpha(WHITE, alpha), BODY_SIZE,
                Fonts.MEDIUM);

        float titleWidth = nvg.getTextWidth("Accounts", TITLE_SIZE, Fonts.DEMIBOLD);
        float searchWidth = Math.max(90.0F, Math.min(Math.min(200.0F,
                Math.max(120.0F, width * 0.18F)),
                addButtonRect.x - 8.0F - (94.0F + titleWidth + 14.0F)));
        searchBarRect = new Rect(addButtonRect.x - 8.0F - searchWidth, MARGIN, searchWidth,
                TOP_BAR_HEIGHT);
        String subtitle = "Click an account to switch to it";
        boolean showSubtitle = searchBarRect.x - 10.0F > 94.0F
                + nvg.getTextWidth(subtitle, SMALL_SIZE, Fonts.REGULAR);

        text(nvg, "Accounts", 94.0F, slide + 13.0F - (showSubtitle ? 5.0F : 0.0F),
                scaleAlpha(WHITE, alpha), TITLE_SIZE, Fonts.DEMIBOLD);
        if (showSubtitle) {
            text(nvg, subtitle, 94.0F, slide + 20.0F, scaleAlpha(argb(0x73FFFFFF), alpha),
                    SMALL_SIZE, Fonts.REGULAR);
        }

        float focus = clamp(searchFocusSpring
                .target(!searchFocused && searchQuery.length() <= 0 ? 0.0F : 1.0F).update());
        float hover = clamp(getHoverSpring("searchHover")
                .target(searchBarRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        float barCenterY = slide + 13.0F;

        nvg.save();
        nvg.setAlpha(alpha);
        AcrylicGlass.draw(nvg, searchBarRect.x, slide, searchBarRect.w, searchBarRect.h, 13.0F,
                0.0F, 0.0F);
        nvg.restore();
        nvg.drawRoundedRect(searchBarRect.x, slide, searchBarRect.w, searchBarRect.h, 13.0F,
                scaleAlpha(argb(0x0FFFFFFF), alpha * Math.max(hover, focus)));
        if (focus > 0.01F) {
            nvg.drawOutlineRoundedRect(searchBarRect.x, slide, searchBarRect.w, searchBarRect.h,
                    13.0F, 1.0F, scaleAlpha(withAlpha(accent(), (int) (150.0F * focus)), alpha));
        }

        iconCentered(nvg, ICON_SEARCH, searchBarRect.x + 14.0F, barCenterY, ICON_SIZE,
                scaleAlpha(blend(argb(0x80FFFFFF), accent(), focus), alpha));

        String query = searchQuery.toString();
        float textX = searchBarRect.x + 26.0F;
        if (query.isEmpty()) {
            text(nvg, "Search accounts", textX + focus * 4.0F, barCenterY,
                    scaleAlpha(blend(argb(0x66FFFFFF), argb(0x4DFFFFFF), focus), alpha),
                    BODY_SIZE, Fonts.REGULAR);
        }

        float queryWidth = nvg.getTextWidth(query, BODY_SIZE, Fonts.REGULAR);
        float limit = searchBarRect.w - 40.0F;
        float scroll = Math.max(0.0F, queryWidth - limit);
        nvg.save();
        nvg.scissor(textX - 2.0F, slide, searchBarRect.w - 38.0F, TOP_BAR_HEIGHT);
        text(nvg, query, textX - scroll, barCenterY, scaleAlpha(WHITE, alpha), BODY_SIZE,
                Fonts.REGULAR);
        nvg.restore();

        if (focus > 0.01F && searchFocused) {
            long blinkTime = System.currentTimeMillis() % 1060L;
            float caret = blinkTime < 500L ? 1.0F
                    : Math.max(0.0F, Math.min(1.0F,
                            0.5F + 1.4F * (float) Math.cos((blinkTime - 500L) / 1060.0 * Math.PI * 2.0)));
            float caretX = textX - scroll + (query.isEmpty() ? 0.0F : queryWidth) + 1.0F;
            nvg.drawRect(caretX, barCenterY - 5.0F, 0.75F, 10.0F,
                    scaleAlpha(accent(), alpha * focus * caret));
        }
    }

    // ------------------------------------------------------- current account

    private void renderCurrentAccountPanel(NanoVGManager nvg, float x, float y, float width,
                                           float height, int mouseX, int mouseY, float alpha) {
        float slide = y + (1.0F - alpha) * 10.0F;
        nvg.save();
        nvg.setAlpha(alpha);
        AcrylicGlass.draw(nvg, x, slide, width, height, 10.0F, 0.0F, 0.0F);
        nvg.restore();

        Account account = accountManager.getCurrentAccount();
        boolean launcherSession = account == null;
        String name = launcherSession ? mc.getSession().getUsername() : account.getName();
        float centerX = x + width / 2.0F;
        float seconds = (float) System.currentTimeMillis() / 1000.0F;
        float wobble = (float) Math.sin(seconds * 1.6F) * 1.6F;
        float headSize = Math.max(26.0F, Math.min(52.0F, (height - 120.0F) * 0.45F));
        float pad = headSize >= 40.0F ? 20.0F : 12.0F;
        float headCenter = slide + pad + headSize / 2.0F;

        drawBlob(nvg, centerX - headSize * 1.5F, headCenter - headSize * 1.2F,
                headSize * 3.0F, headSize * 2.4F, scaleAlpha(argb(0x73000000), alpha));
        drawBlob(nvg, centerX - headSize * 0.7F, headCenter + headSize * 0.35F,
                headSize * 1.4F, headSize * 0.5F, scaleAlpha(argb(0x66000000), alpha));

        float headX = Math.round(centerX - headSize / 2.0F);
        float headY = Math.round(headCenter - headSize / 2.0F + wobble);
        float headRadius = Math.max(1.5F, headSize * 0.1F);
        drawHead(nvg, account, headX, headY, headSize, alpha);
        nvg.drawOutlineRoundedRect(headX - 1.0F, headY - 1.0F, headSize + 2.0F,
                headSize + 2.0F, headRadius + 1.0F, 1.0F,
                scaleAlpha(argb(0x26FFFFFF), alpha));

        float cursor = slide + pad + headSize + 17.0F;
        textCentered(nvg, fit(nvg, name, TITLE_SIZE, Fonts.DEMIBOLD, width - 20.0F), centerX,
                cursor, scaleAlpha(WHITE, alpha), TITLE_SIZE, Fonts.DEMIBOLD);
        cursor += 17.0F;

        String badge = launcherSession ? "Launcher session" : typeLabel(account) + " account";
        float badgeWidth = nvg.getTextWidth(badge, SMALL_SIZE, Fonts.REGULAR) + 20.0F;
        nvg.drawRoundedRect(centerX - badgeWidth / 2.0F, cursor - 6.5F, badgeWidth, 13.0F, 6.5F,
                scaleAlpha(launcherSession ? argb(0x1AFFFFFF) : withAlpha(accent(), 40), alpha));
        float pulse = 0.6F + 0.4F * Math.abs((float) Math.sin(seconds * 2.0F));
        nvg.drawCircle(centerX - badgeWidth / 2.0F + 8.0F, cursor, 2.2F,
                scaleAlpha(launcherSession ? argb(0xB4FFFFFF) : ACTIVE, alpha * pulse));
        text(nvg, badge, centerX - badgeWidth / 2.0F + 13.0F, cursor,
                scaleAlpha(argb(0xD9FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        cursor += 16.0F;

        String rawUuid = launcherSession ? mc.getSession().getPlayerID() : account.getUuid();
        if (rawUuid == null) {
            rawUuid = "";
        }
        String uuid = rawUuid.length() > 12
                ? rawUuid.substring(0, 8) + "…" + rawUuid.substring(rawUuid.length() - 4)
                : rawUuid;
        float uuidWidth = nvg.getTextWidth(uuid, SMALL_SIZE, Fonts.REGULAR) + 16.0F;
        uuidCopyRect = new Rect(centerX - uuidWidth / 2.0F, cursor - 6.0F, uuidWidth, 12.0F);
        float uuidHover = clamp(getSnappySpring("uuid")
                .target(uuidCopyRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        text(nvg, uuid, uuidCopyRect.x, cursor,
                scaleAlpha(blend(argb(0x59FFFFFF), argb(0xCCFFFFFF), uuidHover), alpha),
                SMALL_SIZE, Fonts.REGULAR);
        iconCentered(nvg, ICON_COPY, uuidCopyRect.x + uuidWidth - 5.0F, cursor, 7.0F,
                scaleAlpha(blend(argb(0x59FFFFFF), accent(), uuidHover), alpha));
        cursor += 12.0F;

        float panelBottom = slide + height - 10.0F;
        float toggleHeight = 32.0F;
        float space = panelBottom - cursor;
        boolean hasToggle = space >= 36.0F;
        if (hasToggle) {
            space -= 40.0F;
        }
        boolean hasRemove = !launcherSession && space >= 28.0F;
        if (hasRemove) {
            space -= 28.0F;
        }
        int rows = (int) Math.max(0.0F, Math.min(3.0F, (space - 8.0F) / 18.0F));
        if (rows > 0) {
            nvg.drawRect(x + 14.0F, cursor, width - 28.0F, 0.5F,
                    scaleAlpha(argb(0x1AFFFFFF), alpha));
            cursor += 6.0F;
            renderInfoRow(nvg, x, width, cursor, ICON_TYPE, "Type",
                    launcherSession ? "Launcher" : typeLabel(account), alpha);
            cursor += 18.0F;
            if (rows > 1) {
                renderInfoRow(nvg, x, width, cursor, ICON_ADDED, "Added", "—", alpha);
                cursor += 18.0F;
            }
            if (rows > 2) {
                renderInfoRow(nvg, x, width, cursor, ICON_GROUP, "Saved",
                        String.valueOf(accountManager.getAccounts().size()), alpha);
                cursor += 18.0F;
            }
            cursor += 4.0F;
        }

        removeCurrentRect = Rect.NONE;
        if (hasRemove) {
            removeCurrentRect = new Rect(x + 12.0F, cursor, width - 24.0F, 22.0F);
            float hover = clamp(getSnappySpring("removeCurrent")
                    .target(removeCurrentRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
            nvg.drawRoundedRect(removeCurrentRect.x, cursor, removeCurrentRect.w, 22.0F, 7.0F,
                    scaleAlpha(withAlpha(DANGER, (int) (22.0F + 38.0F * hover)), alpha));
            String label = "Remove account";
            float groupWidth = nvg.getTextWidth(label, SMALL_SIZE, Fonts.REGULAR) + 14.0F;
            float groupX = centerX - groupWidth / 2.0F;
            Color ink = blend(DANGER_TEXT, WHITE, hover);
            iconCentered(nvg, ICON_DELETE, groupX + 4.0F, cursor + 11.0F, 8.0F,
                    scaleAlpha(ink, alpha));
            text(nvg, label, groupX + 14.0F, cursor + 11.0F, scaleAlpha(ink, alpha),
                    SMALL_SIZE, Fonts.REGULAR);
        }

        if (hasToggle) {
            float toggleY = panelBottom - 32.0F;
            autoLoginToggleRect = new Rect(x + 10.0F, toggleY, width - 20.0F, toggleHeight);
            float hover = clamp(getSnappySpring("toggle")
                    .target(autoLoginToggleRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
            nvg.drawRoundedRect(autoLoginToggleRect.x, toggleY, autoLoginToggleRect.w, 32.0F,
                    8.0F, scaleAlpha(blend(argb(0x0E000000), argb(0x1B000000), hover), alpha));
            text(nvg, "Sign in on launch", autoLoginToggleRect.x + 10.0F, toggleY + 11.0F,
                    scaleAlpha(argb(0xE6FFFFFF), alpha), BODY_SIZE, Fonts.REGULAR);
            text(nvg, "Restores your last account", autoLoginToggleRect.x + 10.0F,
                    toggleY + 22.0F, scaleAlpha(argb(0x66FFFFFF), alpha), SMALL_SIZE,
                    Fonts.REGULAR);
            drawSwitch(nvg, autoLoginToggleRect.x + autoLoginToggleRect.w - 10.0F - 18.0F,
                    toggleY + 11.0F, clamp(autoLoginSpring
                            .target(accountManager.isAutoLogin() ? 1.0F : 0.0F).update()), alpha);
        } else {
            autoLoginToggleRect = Rect.NONE;
        }
    }

    private void renderInfoRow(NanoVGManager nvg, float x, float width, float centerY,
                               String glyph, String label, String value, float alpha) {
        iconCentered(nvg, glyph, x + 22.0F, centerY, ICON_SIZE * 0.85F,
                scaleAlpha(accent(), alpha));
        text(nvg, label, x + 32.0F, centerY, scaleAlpha(argb(0x80FFFFFF), alpha), SMALL_SIZE,
                Fonts.REGULAR);
        text(nvg, value, x + width - 14.0F - nvg.getTextWidth(value, SMALL_SIZE, Fonts.REGULAR),
                centerY, scaleAlpha(argb(0xE6FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
    }

    private void drawSwitch(NanoVGManager nvg, float x, float y, float progress, float alpha) {
        Color track = blend(argb(0x2EFFFFFF), accent(), progress);
        nvg.drawRoundedRect(x, y, 18.0F, 10.0F, 5.0F, scaleAlpha(track, alpha));
        if (progress > 0.01F) {
            nvg.drawRoundedRect(x, y, 18.0F, 10.0F, 5.0F,
                    scaleAlpha(argb(0x40FFFFFF), alpha * progress));
        }
        nvg.drawCircle(x + 1.5F + 8.0F * progress, y + 5.0F, 3.5F, scaleAlpha(WHITE, alpha));
    }

    // -------------------------------------------------------- saved accounts

    private void renderSavedAccountsPanel(NanoVGManager nvg, float x, float y, float width,
                                          float height, int mouseX, int mouseY, float enter) {
        float alpha = staggerAlpha(enter, 2.0F);
        float top = y + (1.0F - alpha) * 10.0F;
        nvg.save();
        nvg.setAlpha(alpha);
        AcrylicGlass.draw(nvg, x, top, width, height, 10.0F, 0.0F, 0.0F);
        nvg.restore();

        text(nvg, "Saved accounts", x + 14.0F, top + 16.0F, scaleAlpha(argb(0xF2FFFFFF), alpha),
                BODY_SIZE, Fonts.MEDIUM);
        String hint = "Click to switch · drag to reorder · right-click to remove";
        if (searchQuery.length() == 0
                && width > nvg.getTextWidth("Saved accounts", BODY_SIZE, Fonts.MEDIUM)
                        + nvg.getTextWidth(hint, SMALL_SIZE, Fonts.REGULAR) + 50.0F) {
            text(nvg, hint, x + width - 14.0F - nvg.getTextWidth(hint, SMALL_SIZE, Fonts.REGULAR),
                    top + 16.0F, scaleAlpha(argb(0x59FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        }

        List<String> keys = getFilteredKeys();
        int matches = 0;
        for (int i = 0; i < keys.size(); i++) {
            if (!keys.get(i).equals("add")) {
                matches++;
            }
        }
        if (searchQuery.length() > 0) {
            String count = matches + (matches == 1 ? " match" : " matches");
            text(nvg, count, x + 18.0F + nvg.getTextWidth("Saved accounts", BODY_SIZE, Fonts.MEDIUM),
                    top + 16.0F, scaleAlpha(argb(0x66FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        }

        nvg.drawRect(x + 12.0F, top + 30.0F, width - 24.0F, 0.5F,
                scaleAlpha(argb(0x1AFFFFFF), alpha));
        float inner = width - 24.0F;
        int columns = Math.max(1, (int) ((inner + CARD_GAP) / GRID_STEP));
        float cardWidth = (inner - CARD_GAP * (columns - 1)) / columns;
        float listTop = y + 40.0F;
        viewportHeight = height - 50.0F;
        listViewportRect = new Rect(x, listTop, width, viewportHeight);
        int rows = (keys.size() + columns - 1) / columns;
        contentHeight = rows * CARD_ROW_PITCH - CARD_GAP;
        scrollTarget = Math.max(0.0F,
                Math.min(Math.max(0.0F, contentHeight - viewportHeight), scrollTarget));
        float scroll = scrollSpring.target(scrollTarget).update();
        slots.clear();

        if (keys.isEmpty()) {
            iconCentered(nvg, ICON_SEARCH, x + width / 2.0F, listTop + 40.0F, ICON_LG_SIZE,
                    scaleAlpha(argb(0x40FFFFFF), alpha));
            textCentered(nvg, "No accounts match \"" + searchQuery + "\"", x + width / 2.0F,
                    listTop + 62.0F, scaleAlpha(argb(0x80FFFFFF), alpha), BODY_SIZE,
                    Fonts.REGULAR);
            return;
        }

        nvg.save();
        nvg.scissor(x, top + 31.0F, width, height - 35.0F);
        boolean firstLayout = !initialLayoutDone;
        initialLayoutDone = true;

        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            int column = i % columns;
            int row = i / columns;
            float cellX = x + 12.0F + column * (cardWidth + CARD_GAP);
            float cellY = listTop + row * CARD_ROW_PITCH;
            Rect slotRect = new Rect(cellX, cellY - scroll, cardWidth, CARD_HEIGHT);
            Rect trashRect = new Rect(cellX + cardWidth - 22.0F, cellY - scroll + 6.0F,
                    16.0F, 16.0F);
            Account account = key.equals("add") ? null : findAccount(key);
            slots.add(new Slot(key, account, slotRect, trashRect));

            Spring xSpring = cardXSprings.computeIfAbsent(key, k -> new Spring(cellX, 420.0F, 41.0F));
            Spring ySpring = cardYSprings.computeIfAbsent(key, k -> new Spring(cellY, 420.0F, 41.0F));
            Spring presence = cardPresenceSprings.computeIfAbsent(key,
                    k -> new Spring(firstLayout ? 1.0F : 0.0F, 220.0F, 30.0F));
            float px = xSpring.target(cellX).update();
            float py = ySpring.target(cellY).update() - scroll;
            float cardAlpha = clamp(presence.target(1.0F).update());
            Rect rect = new Rect(px, py, cardWidth, CARD_HEIGHT);
            renderedCardRects.put(key, rect);

            if (draggingCard && key.equals(draggedKey)) {
                draggedAccount = account;
                dragCardWidth = cardWidth;
            } else if (py <= top + height && py + CARD_HEIGHT >= listTop - 10.0F) {
                float value = alpha * staggerAlpha(enter, 3 + i) * cardAlpha;
                boolean hovered = rect.contains(mouseX, mouseY)
                        && listViewportRect.contains(mouseX, mouseY);
                if (key.equals("add")) {
                    renderAddAccountTile(nvg, rect, hovered, value);
                } else {
                    renderAccountCard(nvg, key, account, rect,
                            new Rect(px + cardWidth - 22.0F, py + 6.0F, 16.0F, 16.0F),
                            hovered, mouseX, mouseY, value);
                }
            }
        }
        nvg.restore();

        lastScrollY = scroll;
        if (draggingCard && draggedAccount != null) {
            float lift = clamp(dragLiftSpring.target(1.0F).update());
            float ghostX = (float) lastMouseX - dragOffsetX;
            float ghostY = (float) lastMouseY - dragOffsetY;
            if (lift > 0.01F) {
                nvg.drawShadow(ghostX, ghostY + 6.0F, dragCardWidth, CARD_HEIGHT, 8.0F, 8);
            }
            renderAccountCard(nvg, draggedKey, draggedAccount,
                    new Rect(ghostX, ghostY, dragCardWidth, CARD_HEIGHT),
                    new Rect(ghostX + dragCardWidth - 22.0F, ghostY + 6.0F, 16.0F, 16.0F),
                    true, -1000, -1000, alpha);
        }

        if (keys.size() == 1 && keys.get(0).equals("add")) {
            float emptyY = listTop + CARD_HEIGHT + 26.0F;
            if (emptyY + 20.0F < top + height) {
                textCentered(nvg, "No saved accounts yet", x + width / 2.0F, emptyY,
                        scaleAlpha(argb(0x99FFFFFF), alpha), BODY_SIZE, Fonts.REGULAR);
                textCentered(nvg, "Accounts you add show up here, ready to switch to in one click.",
                        x + width / 2.0F, emptyY + 13.0F, scaleAlpha(argb(0x59FFFFFF), alpha),
                        SMALL_SIZE, Fonts.REGULAR);
            }
        }

        if (contentHeight > viewportHeight) {
            float trackHeight = viewportHeight - 6.0F;
            float thumbHeight = Math.max(16.0F, trackHeight * viewportHeight / contentHeight);
            float thumbY = listTop + 3.0F + (trackHeight - thumbHeight)
                    * (scroll / (contentHeight - viewportHeight));
            nvg.drawRoundedRect(x + width - 5.0F, thumbY, 2.0F, thumbHeight, 1.0F,
                    scaleAlpha(argb(0x34FFFFFF), alpha));
        }
    }

    private void renderAccountCard(NanoVGManager nvg, String key, Account account, Rect rect,
                                   Rect trashRect, boolean hovered, int mouseX, int mouseY,
                                   float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        boolean active = isActive(account);
        float hover = clamp(getHoverSpring(key)
                .target(hovered ? 1.0F : 0.0F).update());
        float x = Math.round(rect.x);
        float y = Math.round(rect.y - hover * 2.0F + (1.0F - alpha) * 6.0F);
        float width = rect.w;

        if (hover > 0.01F && !active) {
            nvg.drawShadow(x, y + 3.0F, width, CARD_HEIGHT, 8.0F, 6);
        }
        drawCardGlass(nvg, x, y, width, alpha);

        Color fill = active
                ? blend(withAlpha(ACTIVE, 24), withAlpha(ACTIVE, 30), hover)
                : blend(argb(0x0FFFFFFF), argb(0x1FFFFFFF), hover);
        nvg.drawRoundedRect(x, y, width, CARD_HEIGHT, 8.0F, scaleAlpha(fill, alpha));
        if (active && hover > 0.01F) {
            nvg.drawRoundedRect(x, y, width, CARD_HEIGHT, 8.0F,
                    scaleAlpha(argb(0x12FFFFFF), alpha * hover));
        }

        boolean signingIn = key.equals(signingInKey);
        float signing = clamp(getSigningInSpring(key).target(signingIn ? 1.0F : 0.0F).update());
        float pulse = Math.max(signing * 0.6F,
                clamp(getSwitchedPulseSpring(key).target(0.0F).update()));
        if (pulse > 0.01F) {
            nvg.drawRoundedRect(x, y, width, CARD_HEIGHT, 8.0F,
                    scaleAlpha(withAlpha(ACTIVE, (int) (34.0F * pulse)), alpha));
        }

        Color border = active ? withAlpha(ACTIVE, 70)
                : blend(argb(0x0FFFFFFF), argb(0x26FFFFFF), hover);
        if (pulse > 0.01F) {
            border = blend(border, withAlpha(accent(), 190), pulse);
        }
        nvg.drawOutlineRoundedRect(x, y, width, CARD_HEIGHT, 8.0F, 1.0F,
                scaleAlpha(border, alpha));

        float headX = x + CARD_PAD;
        float headY = y + CARD_PAD;
        drawHead(nvg, account, headX, headY, 30.0F, alpha);
        if (account != null && account.getType() == AccountType.TOKEN) {
            nvg.drawCircle(headX + 30.0F, headY + 30.0F, 6.0F, scaleAlpha(DARK_BADGE, alpha));
            iconCentered(nvg, ICON_KEY, headX + 30.0F, headY + 30.0F, 6.0F,
                    scaleAlpha(argb(0xD9FFFFFF), alpha));
        } else if (account == null) {
            nvg.drawCircle(headX + 30.0F, headY + 30.0F, 6.0F, scaleAlpha(DARK_BADGE, alpha));
            iconCentered(nvg, ICON_IDENTITY, headX + 30.0F, headY + 30.0F, 6.0F,
                    scaleAlpha(argb(0xD9FFFFFF), alpha));
        }

        float textX = headX + 40.0F;
        String name = account == null ? mc.getSession().getUsername() : account.getName();
        float limit = width - (textX - x) - 28.0F;
        text(nvg, fit(nvg, name, BODY_SIZE, Fonts.MEDIUM, limit), textX, y + 19.0F,
                scaleAlpha(WHITE, alpha), BODY_SIZE, Fonts.MEDIUM);
        if (signingIn) {
            int dots = (int) (System.currentTimeMillis() / 300L % 4L);
            String label = "Signing in";
            for (int i = 0; i < dots; i++) {
                label += ".";
            }
            text(nvg, label, textX, y + 32.0F, scaleAlpha(SIGNING_TEXT, alpha), SMALL_SIZE,
                    Fonts.REGULAR);
        } else if (active) {
            nvg.drawCircle(textX + 2.5F, y + 32.0F, 2.2F, scaleAlpha(ACTIVE, alpha));
            text(nvg, "Active", textX + 8.0F, y + 32.0F, scaleAlpha(ACTIVE, alpha), SMALL_SIZE,
                    Fonts.REGULAR);
        } else {
            String subtitle = account == null ? "Launcher" : typeLabel(account);
            text(nvg, fit(nvg, subtitle, SMALL_SIZE, Fonts.REGULAR, limit), textX, y + 32.0F,
                    scaleAlpha(argb(0x80FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        }

        /* Adapt hides the remove and switch affordances while a card is signing in. */
        if (!signingIn) {
            float trashHover = clamp(getHoverSpring("trash:" + key)
                    .target(trashRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
            float trashX = x + width - 14.0F;
            float trashY = y + 14.0F;
            if (trashHover > 0.01F) {
                nvg.drawCircle(trashX, trashY, 8.0F,
                        scaleAlpha(withAlpha(DANGER, 46), alpha * trashHover));
            }
            Color trashInk = blend(blend(argb(0x40FFFFFF), argb(0x99FFFFFF), hover), DANGER,
                    trashHover);
            iconCentered(nvg, ICON_DELETE, trashX, trashY, 8.5F, scaleAlpha(trashInk, alpha));

            if (!active && hover > 0.01F) {
                nvg.save();
                nvg.translate((1.0F - hover) * -4.0F, 0.0F);
                iconCentered(nvg, ICON_FORWARD, x + width - 12.0F, y + CARD_HEIGHT - 13.0F, 9.0F,
                        scaleAlpha(accent(), alpha * hover));
                nvg.restore();
            }
        }
    }

    private void renderAddAccountTile(NanoVGManager nvg, Rect rect, boolean hovered, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        float hover = clamp(getHoverSpring("add").target(hovered ? 1.0F : 0.0F).update());
        float x = Math.round(rect.x);
        float y = Math.round(rect.y - hover * 2.0F + (1.0F - alpha) * 6.0F);
        float width = rect.w;

        drawCardGlass(nvg, x, y, width, alpha);
        nvg.drawRoundedRect(x, y, width, CARD_HEIGHT, 8.0F,
                scaleAlpha(blend(argb(0x05FFFFFF), withAlpha(accent(), 22), hover), alpha));
        nvg.drawOutlineRoundedRect(x, y, width, CARD_HEIGHT, 8.0F, 1.0F,
                scaleAlpha(blend(argb(0x1AFFFFFF), withAlpha(accent(), 150), hover), alpha));

        float circleX = x + CARD_PAD + 15.0F;
        float circleY = y + 25.0F;
        nvg.drawCircle(circleX, circleY, 15.0F,
                scaleAlpha(blend(argb(0x14FFFFFF), accent(), hover), alpha));
        nvg.save();
        nvg.scale(circleX, circleY, 0.9F + hover * 0.1F);
        iconCentered(nvg, ICON_ADD, circleX, circleY, ICON_LG_SIZE,
                scaleAlpha(blend(argb(0x80FFFFFF), onAccent(), hover), alpha));
        nvg.restore();

        text(nvg, "Add account", x + 50.0F, circleY - 6.0F, scaleAlpha(argb(0xF2FFFFFF), alpha),
                BODY_SIZE, Fonts.MEDIUM);
        text(nvg, fit(nvg, "Microsoft or offline", SMALL_SIZE, Fonts.REGULAR,
                        rect.w - 58.0F), x + 50.0F, circleY + 7.0F,
                scaleAlpha(argb(0x80FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
    }

    private void drawCardGlass(NanoVGManager nvg, float x, float y, float width, float alpha) {
        nvg.save();
        nvg.setAlpha(alpha);
        nvg.drawRoundedRect(x, y, width, CARD_HEIGHT, 8.0F, argb(0x330C0C10));
        nvg.drawVerticalGradientRoundedRect(x, y, width, CARD_HEIGHT, 8.0F,
                argb(0x08FFFFFF), argb(0x00FFFFFF));
        nvg.restore();
    }

    // --------------------------------------------------------------- modals

    private void renderModalOverlay(NanoVGManager nvg, float width, float height, int mouseX,
                                    int mouseY, float enter) {
        float open = clamp(modalSpring
                .target(activeModal != Modal.NONE ? 1.0F : 0.0F).update());
        if (activeModal != Modal.NONE) {
            renderedModal = activeModal;
        }
        if (open <= 0.01F) {
            renderedModal = Modal.NONE;
            modalCardRect = modalPrimaryLeftRect = modalPrimaryRightRect = modalThirdRect
                    = modalAuxButtonRect = Rect.NONE;
            return;
        }

        nvg.drawRect(0.0F, 0.0F, width, height, scaleAlpha(argb(0x8C000000), open * enter));

        float targetWidth = renderedModal == Modal.CHOOSE || renderedModal == Modal.OFFLINE
                ? 276.0F : 236.0F;
        float targetHeight = renderedModal == Modal.CHOOSE ? 198.0F
                : renderedModal == Modal.OFFLINE ? 178.0F : 150.0F;
        if (snapModalSize) {
            modalWidthSpring.snap(targetWidth);
            modalHeightSpring.snap(targetHeight);
            snapModalSize = false;
        }
        float modalWidth = Math.round(modalWidthSpring.target(targetWidth).update());
        float modalHeight = Math.round(modalHeightSpring.target(targetHeight).update());
        float modalX = Math.round(width / 2.0F - modalWidth / 2.0F);
        float modalY = Math.round(height / 2.0F - modalHeight / 2.0F);
        modalCardRect = new Rect(modalX, modalY, modalWidth, modalHeight);
        float content = clamp(modalContentAlphaSpring.target(1.0F).update());
        float alpha = open * enter * content;

        nvg.save();
        nvg.translate(0.0F, Math.round((1.0F - open) * 12.0F));
        nvg.save();
        nvg.setAlpha(open * enter);
        AcrylicGlass.draw(nvg, modalX, modalY, modalWidth, modalHeight, 12.0F, 0.0F, 0.0F);
        nvg.restore();
        nvg.translate(0.0F, Math.round((1.0F - content) * 5.0F));
        nvg.scissor(modalX, modalY, modalWidth, modalHeight);
        if (renderedModal == Modal.REMOVE) {
            renderRemoveModal(nvg, modalX, modalY, modalWidth, modalHeight, mouseX, mouseY, alpha);
        } else if (renderedModal == Modal.CHOOSE) {
            renderChooseModal(nvg, modalX, modalY, modalWidth, modalHeight, mouseX, mouseY, alpha);
        } else if (renderedModal == Modal.OFFLINE) {
            renderOfflineModal(nvg, modalX, modalY, modalWidth, modalHeight, mouseX, mouseY, alpha);
        }
        nvg.restore();
    }

    private void renderChooseModal(NanoVGManager nvg, float x, float y, float width, float height,
                                  int mouseX, int mouseY, float alpha) {
        float centerX = x + width / 2.0F;
        textCentered(nvg, "Add an account", centerX, y + 24.0F, scaleAlpha(WHITE, alpha),
                TITLE_SIZE, Fonts.DEMIBOLD);
        textCentered(nvg, "Choose how you'd like to sign in", centerX, y + 38.0F,
                scaleAlpha(argb(0x80FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);

        float optionX = x + 14.0F;
        float optionWidth = width - 28.0F;
        modalPrimaryLeftRect = new Rect(optionX, y + 54.0F, optionWidth, 46.0F);
        modalPrimaryRightRect = new Rect(optionX, y + 54.0F + 46.0F + 8.0F, optionWidth, 46.0F);
        modalThirdRect = Rect.NONE;
        renderChooseOption(nvg, modalPrimaryLeftRect, "opt:ms", ICON_PUBLIC,
                "Microsoft account", "Sign in through your browser · stays signed in",
                "Recommended", mouseX, mouseY, alpha);
        renderChooseOption(nvg, modalPrimaryRightRect, "opt:offline", ICON_PERSON,
                "Offline account", "Play without signing in · stored on this device", null,
                mouseX, mouseY, alpha);

        String cancel = "Cancel";
        float cancelWidth = nvg.getTextWidth(cancel, SMALL_SIZE, Fonts.REGULAR) + 16.0F;
        modalAuxButtonRect = new Rect(centerX - cancelWidth / 2.0F, y + height - 22.0F,
                cancelWidth, 14.0F);
        float hover = clamp(getSnappySpring("m:cancelChoose")
                .target(modalAuxButtonRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        textCentered(nvg, cancel, centerX, modalAuxButtonRect.y + 7.0F,
                scaleAlpha(blend(argb(0x66FFFFFF), argb(0xE6FFFFFF), hover), alpha), SMALL_SIZE,
                Fonts.REGULAR);
    }

    private void renderChooseOption(NanoVGManager nvg, Rect rect, String key, String glyph,
                                    String title, String subtitle, String badge, int mouseX,
                                    int mouseY, float alpha) {
        float hover = clamp(getSnappySpring(key)
                .target(rect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        nvg.drawRoundedRect(rect.x, rect.y, rect.w, rect.h, 9.0F,
                scaleAlpha(blend(argb(0x0FFFFFFF), withAlpha(accent(), 34), hover), alpha));
        nvg.drawOutlineRoundedRect(rect.x, rect.y, rect.w, rect.h, 9.0F, 1.0F,
                scaleAlpha(blend(argb(0x14FFFFFF), withAlpha(accent(), 150), hover), alpha));

        float circleX = rect.x + 22.0F;
        float centerY = rect.y + rect.h / 2.0F;
        nvg.drawCircle(circleX, centerY, 13.0F,
                scaleAlpha(blend(withAlpha(accent(), 46), accent(), hover), alpha));
        iconCentered(nvg, glyph, circleX, centerY, ICON_LG_SIZE * 0.85F,
                scaleAlpha(blend(accent(), onAccent(), hover), alpha));

        float textX = rect.x + 44.0F;
        nvg.save();
        nvg.translate(hover * 1.5F, 0.0F);
        text(nvg, title, textX, centerY - 6.0F, scaleAlpha(WHITE, alpha), BODY_SIZE,
                Fonts.MEDIUM);
        text(nvg, fit(nvg, subtitle, SMALL_SIZE, Fonts.REGULAR, rect.w - 70.0F), textX,
                centerY + 7.0F, scaleAlpha(argb(0x80FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        nvg.restore();
        if (badge != null) {
            drawBadge(nvg, badge, textX + nvg.getTextWidth(title, BODY_SIZE, Fonts.MEDIUM) + 8.0F,
                    centerY - 11.0F, withAlpha(accent(), 60), WHITE, alpha);
        }

        nvg.save();
        nvg.translate(hover * 2.0F, 0.0F);
        iconCentered(nvg, ICON_FORWARD, rect.x + rect.w - 14.0F, centerY, ICON_SIZE,
                scaleAlpha(blend(argb(0x40FFFFFF), accent(), hover), alpha));
        nvg.restore();
    }

    private void renderOfflineModal(NanoVGManager nvg, float x, float y, float width, float height,
                                    int mouseX, int mouseY, float alpha) {
        float centerX = x + width / 2.0F;
        float seconds = (float) System.currentTimeMillis() / 1000.0F;
        float iconY = y + 28.0F;
        Color tone = offlineError != null ? DANGER : accent();
        nvg.drawCircle(centerX, iconY, 15.0F, scaleAlpha(withAlpha(tone, 30), alpha));
        nvg.drawCircle(centerX, iconY, 13.0F, scaleAlpha(withAlpha(tone, 56), alpha));
        iconCentered(nvg, ICON_PERSON, centerX, iconY, ICON_LG_SIZE, scaleAlpha(tone, alpha));
        textCentered(nvg, "Add an offline account", centerX, iconY + 27.0F,
                scaleAlpha(WHITE, alpha), TITLE_SIZE, Fonts.DEMIBOLD);
        textCentered(nvg, "Pick a username · plays without signing in", centerX,
                iconY + 41.0F, scaleAlpha(argb(0x80FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);

        float fieldX = x + 14.0F;
        float fieldWidth = width - 28.0F;
        float fieldY = iconY + 54.0F;
        nvg.drawRoundedRect(fieldX, fieldY, fieldWidth, 26.0F, 8.0F,
                scaleAlpha(argb(0x1A000000), alpha));
        nvg.drawRoundedRect(fieldX, fieldY, fieldWidth, 26.0F, 8.0F,
                scaleAlpha(argb(0x0E000000), alpha));
        nvg.drawOutlineRoundedRect(fieldX, fieldY, fieldWidth, 26.0F, 8.0F, 1.0F,
                scaleAlpha(offlineError != null ? withAlpha(DANGER, 170)
                        : withAlpha(accent(), 150), alpha));

        String name = offlineName.toString();
        float textX = fieldX + 10.0F;
        float centerY = fieldY + 13.0F;
        if (name.isEmpty()) {
            text(nvg, "Username (Ctrl+V to paste)", textX, centerY,
                    scaleAlpha(argb(0x59FFFFFF), alpha), BODY_SIZE, Fonts.REGULAR);
        } else {
            text(nvg, fit(nvg, name, BODY_SIZE, Fonts.REGULAR, fieldWidth - 122.0F), textX,
                    centerY, scaleAlpha(argb(0xE6FFFFFF), alpha), BODY_SIZE, Fonts.REGULAR);
            String chars = name.length() + "/16";
            text(nvg, chars, fieldX + fieldWidth - 52.0F - 8.0F
                            - nvg.getTextWidth(chars, SMALL_SIZE, Fonts.REGULAR),
                    centerY, scaleAlpha(argb(0x4DFFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        }

        if (seconds % 1.06F < 0.53F) {
            float caretX = textX + (name.isEmpty() ? 0.0F : Math.min(
                    nvg.getTextWidth(name, BODY_SIZE, Fonts.REGULAR), fieldWidth - 122.0F)) + 1.0F;
            nvg.drawRect(caretX, centerY - 5.0F, 0.75F, 10.0F, scaleAlpha(accent(), alpha));
        }

        modalAuxButtonRect = new Rect(fieldX + fieldWidth - 52.0F - 4.0F, fieldY + 4.0F, 52.0F,
                18.0F);
        float pasteHover = clamp(getSnappySpring("m:pasteName")
                .target(modalAuxButtonRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        nvg.drawRoundedRect(modalAuxButtonRect.x, modalAuxButtonRect.y, modalAuxButtonRect.w,
                modalAuxButtonRect.h, 5.0F,
                scaleAlpha(blend(argb(0x14FFFFFF), argb(0x2EFFFFFF), pasteHover), alpha));
        boolean empty = name.isEmpty();
        String pasteLabel = empty ? "Paste" : "Clear";
        float groupWidth = nvg.getTextWidth(pasteLabel, SMALL_SIZE, Fonts.REGULAR) + 11.0F;
        float groupX = modalAuxButtonRect.x + 26.0F - groupWidth / 2.0F;
        iconCentered(nvg, empty ? ICON_PASTE : ICON_CLOSE, groupX + 4.0F, centerY, 7.0F,
                scaleAlpha(argb(0xCCFFFFFF), alpha));
        text(nvg, pasteLabel, groupX + 11.0F, centerY, scaleAlpha(argb(0xCCFFFFFF), alpha),
                SMALL_SIZE, Fonts.REGULAR);

        float statusY = fieldY + 26.0F + 11.0F;
        if (offlineError != null) {
            String message = fit(nvg, offlineError, SMALL_SIZE, Fonts.REGULAR, width - 40.0F);
            float groupWidthError = nvg.getTextWidth(message, SMALL_SIZE, Fonts.REGULAR) + 12.0F;
            iconCentered(nvg, ICON_ERROR, centerX - groupWidthError / 2.0F + 4.0F, statusY, 7.5F,
                    scaleAlpha(DANGER, alpha));
            text(nvg, message, centerX - groupWidthError / 2.0F + 12.0F, statusY,
                    scaleAlpha(DANGER_TEXT, alpha), SMALL_SIZE, Fonts.REGULAR);
        } else {
            textCentered(nvg, "Stored only on this device · Enter to add", centerX, statusY,
                    scaleAlpha(argb(0x4DFFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        }

        float buttonWidth = (width - 36.0F) / 2.0F;
        float buttonY = y + height - 34.0F;
        modalPrimaryLeftRect = new Rect(x + 14.0F, buttonY, buttonWidth, 22.0F);
        modalPrimaryRightRect = new Rect(x + 22.0F + buttonWidth, buttonY, buttonWidth, 22.0F);
        renderModalButton(nvg, modalPrimaryLeftRect, "Back", ICON_BACK, false, false, mouseX,
                mouseY, alpha);
        renderModalButton(nvg, modalPrimaryRightRect, "Add account", ICON_CHECK, true, false,
                mouseX, mouseY, alpha);
    }

    private void renderRemoveModal(NanoVGManager nvg, float x, float y, float width, float height,
                                   int mouseX, int mouseY, float alpha) {
        if (accountToRemove == null) {
            return;
        }
        float centerX = x + width / 2.0F;
        float headSize = 34.0F;
        float headX = centerX - headSize / 2.0F;
        float headY = y + 18.0F;
        drawHead(nvg, accountToRemove, headX, headY, headSize, alpha);
        nvg.drawCircle(headX + headSize, headY + headSize, 7.0F, scaleAlpha(DANGER, alpha));
        nvg.drawRect(headX + headSize - 3.5F, headY + headSize - 0.6F, 7.0F, 1.2F,
                scaleAlpha(WHITE, alpha));
        textCentered(nvg, "Remove account?", centerX, headY + headSize + 18.0F,
                scaleAlpha(WHITE, alpha), TITLE_SIZE, Fonts.DEMIBOLD);
        textCentered(nvg, accountToRemove.getName() + " will be removed from this device.",
                centerX, headY + headSize + 32.0F, scaleAlpha(argb(0x99FFFFFF), alpha),
                SMALL_SIZE, Fonts.REGULAR);
        textCentered(nvg, isActive(accountToRemove)
                        ? "You'll stay signed in until you switch or restart."
                        : "You can add it again any time.",
                centerX, headY + headSize + 42.0F, scaleAlpha(argb(0x66FFFFFF), alpha),
                SMALL_SIZE, Fonts.REGULAR);

        float buttonWidth = (width - 36.0F) / 2.0F;
        float buttonY = y + height - 34.0F;
        modalPrimaryLeftRect = new Rect(x + 14.0F, buttonY, buttonWidth, 22.0F);
        modalPrimaryRightRect = new Rect(x + 22.0F + buttonWidth, buttonY, buttonWidth, 22.0F);
        modalAuxButtonRect = Rect.NONE;
        renderModalButton(nvg, modalPrimaryLeftRect, "Cancel", null, false, false, mouseX,
                mouseY, alpha);
        renderModalButton(nvg, modalPrimaryRightRect, "Remove", ICON_DELETE, false, true,
                mouseX, mouseY, alpha);
    }

    private void renderModalButton(NanoVGManager nvg, Rect rect, String label, String glyph,
                                   boolean primary, boolean danger, int mouseX, int mouseY,
                                   float alpha) {
        float hover = clamp(getSnappySpring("m:" + label)
                .target(rect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        Color fill = primary ? accent() : blend(argb(0x14FFFFFF), argb(0x26FFFFFF), hover);
        if (primary) {
            fill = lighten(fill, 0.08F * hover);
        }
        if (danger) {
            fill = blend(withAlpha(DANGER, 40), withAlpha(DANGER, 80), hover);
        }
        nvg.drawRoundedRect(rect.x, rect.y, rect.w, rect.h, 7.0F, scaleAlpha(fill, alpha));

        Color ink = primary ? onAccent()
                : danger ? blend(DANGER_TEXT, WHITE, hover) : blend(argb(0xCCFFFFFF), WHITE, hover);
        float groupWidth = nvg.getTextWidth(label, SMALL_SIZE, Fonts.REGULAR)
                + (glyph != null ? 12.0F : 0.0F);
        float groupX = rect.x + rect.w / 2.0F - groupWidth / 2.0F;
        if (glyph != null) {
            iconCentered(nvg, glyph, groupX + 4.0F, rect.y + rect.h / 2.0F, 7.5F,
                    scaleAlpha(ink, alpha));
            groupX += 12.0F;
        }
        text(nvg, label, groupX, rect.y + rect.h / 2.0F, scaleAlpha(ink, alpha), SMALL_SIZE,
                Fonts.REGULAR);
    }

    private void drawBadge(NanoVGManager nvg, String label, float x, float y, Color fill,
                           Color ink, float alpha) {
        float width = nvg.getTextWidth(label, SMALL_SIZE, Fonts.REGULAR) + 8.0F;
        nvg.drawRoundedRect(x, y, width, 10.0F, 3.0F, scaleAlpha(fill, alpha));
        text(nvg, label, x + 4.0F, y + 5.0F, scaleAlpha(ink, alpha), SMALL_SIZE, Fonts.REGULAR);
    }

    // ------------------------------------------------------------ interaction

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (activeModal != Modal.NONE) {
            handleModalClick(mouseX, mouseY, mouseButton);
            return;
        }

        searchFocused = searchBarRect.contains(mouseX, mouseY);
        if (searchFocused) {
            return;
        }

        if (backButtonRect.contains(mouseX, mouseY)) {
            setCurrentScene(getSceneByClass(MainScene.class));
            return;
        }
        if (addButtonRect.contains(mouseX, mouseY)) {
            openModal(Modal.CHOOSE);
            return;
        }
        if (uuidCopyRect.contains(mouseX, mouseY)) {
            String uuid = accountManager.getCurrentAccount() == null
                    ? mc.getSession().getPlayerID() : accountManager.getCurrentAccount().getUuid();
            GuiScreen.setClipboardString(uuid == null ? "" : uuid);
            return;
        }
        if (removeCurrentRect.contains(mouseX, mouseY)) {
            Account current = accountManager.getCurrentAccount();
            if (current != null) {
                promptRemoveAccount(current);
            }
            return;
        }
        if (autoLoginToggleRect.contains(mouseX, mouseY)) {
            accountManager.setAutoLogin(!accountManager.isAutoLogin());
            return;
        }
        if (listViewportRect.contains(mouseX, mouseY)) {
            for (int i = 0; i < slots.size(); i++) {
                Slot slot = slots.get(i);
                Rect hitRect = renderedCardRects.get(slot.key);
                if (hitRect == null) {
                    hitRect = slot.rect;
                }
                if (!hitRect.contains(mouseX, mouseY)) {
                    continue;
                }
                Rect trashRect = new Rect(hitRect.x + hitRect.w - 22.0F, hitRect.y + 6.0F,
                        16.0F, 16.0F);
                if (slot.key.equals("add")) {
                    openModal(Modal.CHOOSE);
                } else if (mouseButton == 1 || trashRect.contains(mouseX, mouseY)) {
                    /* Adapt hides the trash while a card is signing in, so a
                       right-click there must not remove it mid-refresh either. */
                    if (slot.account != null && !slot.key.equals(signingInKey)) {
                        promptRemoveAccount(slot.account);
                    }
                } else if (mouseButton == 0) {
                    pressedSlotKey = slot.key;
                    pressMouseX = mouseX;
                    pressMouseY = mouseY;
                }
                return;
            }
        }
    }

    private void handleModalClick(int mouseX, int mouseY, int mouseButton) {
        if (activeModal == Modal.CHOOSE) {
            if (modalPrimaryLeftRect.contains(mouseX, mouseY)) {
                closeModal();
                setCurrentScene(getSceneByClass(MicrosoftLoginScene.class));
            } else if (modalPrimaryRightRect.contains(mouseX, mouseY)) {
                openModal(Modal.OFFLINE);
            } else if (modalAuxButtonRect.contains(mouseX, mouseY)
                    || !modalCardRect.contains(mouseX, mouseY)) {
                closeModal();
            }
        } else if (activeModal == Modal.OFFLINE) {
            if (modalPrimaryLeftRect.contains(mouseX, mouseY)) {
                openModal(Modal.CHOOSE);
            } else if (modalPrimaryRightRect.contains(mouseX, mouseY)) {
                submitOfflineAccount();
            } else if (modalAuxButtonRect.contains(mouseX, mouseY)) {
                if (offlineName.length() == 0) {
                    pasteOfflineName();
                } else {
                    offlineName.setLength(0);
                    offlineError = null;
                }
            }
        } else if (activeModal == Modal.REMOVE) {
            if (modalPrimaryLeftRect.contains(mouseX, mouseY)) {
                closeModal();
            } else if (modalPrimaryRightRect.contains(mouseX, mouseY) && accountToRemove != null) {
                removeAccount(accountToRemove);
                closeModal();
            } else if (!modalCardRect.contains(mouseX, mouseY)) {
                closeModal();
            }
        }
    }

    @Override
    public void mouseDragged(int mouseX, int mouseY, int mouseButton) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (pressedSlotKey == null || activeModal != Modal.NONE) {
            return;
        }
        if (!draggingCard) {
            if (searchQuery.length() > 0 || Math.hypot(mouseX - pressMouseX,
                    mouseY - pressMouseY) < DRAG_THRESHOLD) {
                return;
            }
            Rect rect = renderedCardRects.get(pressedSlotKey);
            Account account = findAccount(pressedSlotKey);
            if (rect == null || account == null) {
                return;
            }
            draggingCard = true;
            draggedKey = pressedSlotKey;
            draggedAccount = account;
            dragCardWidth = rect.w;
            dragOffsetX = (float) (pressMouseX - rect.x);
            dragOffsetY = (float) (pressMouseY - rect.y);
            dragLiftSpring.snap(0.0F);
        }

        double centerX = mouseX - dragOffsetX + dragCardWidth / 2.0F;
        double centerY = mouseY - dragOffsetY + 25.0F;
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.account != null && !slot.key.equals(draggedKey)
                    && slot.rect.contains(centerX, centerY)) {
                int index = accountManager.getAccounts().indexOf(slot.account);
                if (index >= 0 && draggedAccount != null) {
                    accountManager.moveAccount(draggedAccount, index);
                }
                break;
            }
        }
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
        String pressed = pressedSlotKey;
        pressedSlotKey = null;
        if (draggingCard) {
            Spring xSpring = cardXSprings.get(draggedKey);
            Spring ySpring = cardYSprings.get(draggedKey);
            if (xSpring != null) {
                xSpring.snap(mouseX - dragOffsetX);
            }
            if (ySpring != null) {
                ySpring.snap(mouseY - dragOffsetY + lastScrollY);
            }
            draggingCard = false;
            draggedKey = null;
            draggedAccount = null;
            accountManager.save();
            return;
        }
        if (pressed != null && activeModal == Modal.NONE) {
            for (int i = 0; i < slots.size(); i++) {
                Slot slot = slots.get(i);
                if (slot.key.equals(pressed) && slot.rect.contains(mouseX, mouseY)) {
                    activate(slot);
                    break;
                }
            }
        }
    }

    @Override
    public void mouseScrolled(int wheel) {
        if (activeModal != Modal.NONE) {
            return;
        }
        scrollTarget -= wheel * CARD_ROW_PITCH;
        scrollTarget = Math.max(0.0F,
                Math.min(Math.max(0.0F, contentHeight - viewportHeight), scrollTarget));
    }

    @Override
    public void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (activeModal != Modal.NONE) {
                closeModal();
            } else if (searchFocused || searchQuery.length() > 0) {
                searchFocused = false;
                clearSearch();
            } else {
                setCurrentScene(getSceneByClass(MainScene.class));
            }
            return;
        }

        if (activeModal == Modal.OFFLINE) {
            if (keyCode == Keyboard.KEY_V && GuiScreen.isCtrlKeyDown()) {
                pasteOfflineName();
            } else if (keyCode == Keyboard.KEY_RETURN) {
                submitOfflineAccount();
            } else if (keyCode == Keyboard.KEY_BACK && offlineName.length() > 0) {
                if (GuiScreen.isCtrlKeyDown()) {
                    offlineName.setLength(0);
                } else {
                    offlineName.setLength(offlineName.length() - 1);
                }
                offlineError = null;
            } else if (typedChar >= 32 && typedChar != 127 && offlineName.length() < 16
                    && !Character.isWhitespace(typedChar)) {
                offlineName.append(typedChar);
                offlineError = null;
            }
            return;
        }
        if (activeModal != Modal.NONE) {
            return;
        }

        if (keyCode == Keyboard.KEY_BACK) {
            if (searchQuery.length() > 0) {
                searchQuery.setLength(searchQuery.length() - 1);
            }
            return;
        }
        if (typedChar >= 32 && typedChar != 127 && searchQuery.length() < 24) {
            searchFocused = true;
            searchQuery.append(typedChar);
            scrollTarget = 0.0F;
        }
    }

    private void activate(Slot slot) {
        if (signingInKey != null || slot.account == null) {
            return;
        }
        final Account account = slot.account;
        if (isActive(account)) {
            getSwitchedPulseSpring(slot.key).snap(1.0F);
            return;
        }
        if (account.getType() != AccountType.OFFLINE && account.getRefreshToken().isEmpty()) {
            Mix.getInstance().getNotificationManager().post("Sign in again",
                    "This account's saved session is unavailable on this device. Add the account again.",
                    NotificationType.ERROR);
            return;
        }
        if (account.getType() == AccountType.MICROSOFT) {
            final String key = slot.key;
            signingInKey = key;
            Multithreading.runAsync(new Runnable() {
                @Override
                public void run() {
                    Mix.getInstance().getAccountManager().getAuthenticator()
                            .loginWithRefreshToken(account.getRefreshToken(),
                                    new MicrosoftAuthentication.Callback() {
                                        @Override
                                        public void onResult(Account refreshed, String error) {
                                            signingInKey = null;
                                            if (error != null) {
                                                Mix.getInstance().getNotificationManager().post(
                                                        "Couldn't sign in to " + account.getName(),
                                                        error, NotificationType.ERROR);
                                            } else {
                                                getSwitchedPulseSpring(key).snap(1.0F);
                                                String name = refreshed == null
                                                        ? account.getName() : refreshed.getName();
                                                Mix.getInstance().getNotificationManager().post(
                                                        "Account switched", "Signed in as " + name,
                                                        NotificationType.SUCCESS);
                                            }
                                        }
                                    });
                }
            });
            return;
        }
        ((IMixinMinecraft) mc).setSession(new Session(account.getName(), account.getUuid(),
                account.getRefreshToken(), "mojang"));
        accountManager.setCurrentAccount(account);
        accountManager.save();
        getSwitchedPulseSpring(slot.key).snap(1.0F);
    }

    private void removeAccount(Account account) {
        if (account.getName().equals(signingInKey)) {
            signingInKey = null;
        }
        boolean active = isActive(account);
        accountManager.getAccounts().remove(account);
        if (active) {
            accountManager.setCurrentAccount(null);
        }
        cardXSprings.remove(account.getName());
        cardYSprings.remove(account.getName());
        cardPresenceSprings.remove(account.getName());
        renderedCardRects.remove(account.getName());
        accountManager.save();
    }

    private void promptRemoveAccount(Account account) {
        accountToRemove = account;
        openModal(Modal.REMOVE);
    }

    private void openModal(Modal modal) {
        if (activeModal != Modal.NONE && activeModal != modal) {
            modalContentAlphaSpring.snap(0.0F);
        } else if (activeModal == Modal.NONE && modalSpring.get() < 0.05F) {
            snapModalSize = true;
            modalContentAlphaSpring.snap(1.0F);
        }
        if (modal == Modal.OFFLINE) {
            offlineError = null;
        }
        activeModal = modal;
    }

    private void closeModal() {
        activeModal = Modal.NONE;
        accountToRemove = null;
    }

    private void pasteOfflineName() {
        String clipboard = GuiScreen.getClipboardString();
        if (clipboard == null || clipboard.trim().isEmpty()) {
            offlineError = "Your clipboard is empty";
            return;
        }
        String name = clipboard.trim().replaceAll("\\s", "");
        offlineName.setLength(0);
        offlineName.append(name, 0, Math.min(16, name.length()));
        offlineError = null;
    }

    private void submitOfflineAccount() {
        String name = offlineName.toString().trim();
        if (name.isEmpty()) {
            offlineError = "Enter a username first";
            return;
        }
        if (name.length() > 16) {
            offlineError = "Usernames are at most 16 characters";
            return;
        }
        Account account = accountManager.getAccountByName(name);
        if (account != null && account.getType() != AccountType.OFFLINE) {
            offlineError = "This name is already used by another account.";
            return;
        }
        if (account == null) {
            account = new Account(name, "0", "0", AccountType.OFFLINE);
            accountManager.getAccounts().add(account);
        }
        ((IMixinMinecraft) mc).setSession(new Session(name, "0", "0", "mojang"));
        accountManager.setCurrentAccount(account);
        accountManager.save();
        getSwitchedPulseSpring(account.getName()).snap(1.0F);
        Mix.getInstance().getNotificationManager().post("Offline account",
                "Signed in as " + name, NotificationType.SUCCESS);
        offlineName.setLength(0);
        offlineError = null;
        closeModal();
    }

    // ----------------------------------------------------------------- helpers

    private List<String> getFilteredKeys() {
        List<String> keys = new ArrayList<String>();
        String query = searchQuery.toString().toLowerCase(Locale.ROOT).trim();
        List<Account> accounts = accountManager.getAccounts();
        for (int i = 0; i < accounts.size(); i++) {
            Account account = accounts.get(i);
            if (query.isEmpty() || account.getName().toLowerCase(Locale.ROOT).contains(query)) {
                keys.add(account.getName());
            }
        }
        if (query.isEmpty()) {
            keys.add("add");
        }
        return keys;
    }

    private Account findAccount(String key) {
        return accountManager.getAccountByName(key);
    }

    private boolean isActive(Account account) {
        if (account == null) {
            return false;
        }
        Account current = accountManager.getCurrentAccount();
        return current != null && current.getName().equals(account.getName());
    }

    private void clearSearch() {
        searchQuery.setLength(0);
    }

    private Spring getHoverSpring(String key) {
        Spring spring = hoverSprings.get(key);
        if (spring == null) {
            spring = new Spring(0.0F, 750.0F, 55.0F);
            hoverSprings.put(key, spring);
        }
        return spring;
    }

    private Spring getSnappySpring(String key) {
        Spring spring = snappySprings.get(key);
        if (spring == null) {
            spring = Spring.snappy(0.0F);
            snappySprings.put(key, spring);
        }
        return spring;
    }

    private Spring getSwitchedPulseSpring(String key) {
        Spring spring = switchedPulseSprings.get(key);
        if (spring == null) {
            spring = new Spring(0.0F, 30.0F, 11.0F);
            switchedPulseSprings.put(key, spring);
        }
        return spring;
    }

    private Spring getSigningInSpring(String key) {
        Spring spring = signingInSprings.get(key);
        if (spring == null) {
            spring = new Spring(0.0F, 120.0F, 22.0F);
            signingInSprings.put(key, spring);
        }
        return spring;
    }

    private void drawHead(NanoVGManager nvg, Account account, float x, float y, float size,
                          float alpha) {
        float radius = Math.max(1.5F, size * 0.1F);
        File avatar = AvatarManager.getInstance().getAvatarFile(account);
        if (avatar != null && avatar.isFile()) {
            nvg.drawRoundedImage(avatar, x, y, size, size, radius, alpha);
        } else {
            nvg.drawPlayerHead(new ResourceLocation("textures/entity/steve.png"), x, y, size, size,
                    radius, alpha);
        }
    }

    private void text(NanoVGManager nvg, String value, float x, float centerY, Color color,
                      float size, Font font) {
        nvg.drawText(value, x, centerY - size / 2.0F, color, size, font);
    }

    private void textCentered(NanoVGManager nvg, String value, float centerX, float centerY,
                              Color color, float size, Font font) {
        nvg.drawText(value, centerX - nvg.getTextWidth(value, size, font) / 2.0F,
                centerY - size / 2.0F, color, size, font);
    }

    private void iconCentered(NanoVGManager nvg, String glyph, float centerX, float centerY,
                              float size, Color color) {
        nvg.drawCenteredTextMid(glyph, centerX, centerY, color, size, Fonts.MATERIAL);
    }

    private String fit(NanoVGManager nvg, String value, float size, Font font, float maxWidth) {
        if (value == null) {
            return "";
        }
        if (nvg.getTextWidth(value, size, font) <= maxWidth) {
            return value;
        }
        String text = value;
        while (!text.isEmpty() && nvg.getTextWidth(text + "…", size, font) > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "…";
    }

    /** Render2D.drawBlob as a two-stop radial gradient, same as MainScene's helper. */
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
        org.lwjgl.nanovg.NVGPaint paint = org.lwjgl.nanovg.NVGPaint.calloc();
        org.lwjgl.nanovg.NVGColor centre = org.lwjgl.nanovg.NVGColor.calloc();
        org.lwjgl.nanovg.NVGColor edge = org.lwjgl.nanovg.NVGColor.calloc();
        try {
            org.lwjgl.nanovg.NanoVG.nvgRGBA((byte) color.getRed(), (byte) color.getGreen(),
                    (byte) color.getBlue(), (byte) color.getAlpha(), centre);
            org.lwjgl.nanovg.NanoVG.nvgRGBA((byte) color.getRed(), (byte) color.getGreen(),
                    (byte) color.getBlue(), (byte) 0, edge);
            org.lwjgl.nanovg.NanoVG.nvgBeginPath(context);
            org.lwjgl.nanovg.NanoVG.nvgRoundedRect(context, centerX - outer,
                    centerY - outer, outer * 2.0F, outer * 2.0F, outer);
            org.lwjgl.nanovg.NanoVG.nvgFillPaint(context,
                    org.lwjgl.nanovg.NanoVG.nvgRadialGradient(context, centerX, centerY,
                            inner, outer, centre, edge, paint));
            org.lwjgl.nanovg.NanoVG.nvgFill(context);
        } finally {
            paint.free();
            centre.free();
            edge.free();
        }
    }

    private static String typeLabel(Account account) {
        if (account == null) {
            return "Launcher";
        }
        AccountType type = account.getType();
        if (type == AccountType.MICROSOFT) {
            return "Microsoft";
        }
        if (type == AccountType.TOKEN) {
            return "Token";
        }
        if (type == AccountType.LAUNCHER) {
            return "Launcher";
        }
        return "Offline";
    }

    private static Color accent() {
        return ModMenuTheme.primary();
    }

    private static Color onAccent() {
        Color accent = accent();
        return ((accent.getRed() * 299 + accent.getGreen() * 587 + accent.getBlue() * 114) / 1000) > 150
                ? new Color(18, 18, 18) : Color.WHITE;
    }

    private static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, alpha)));
    }

    private static Color argb(int value) {
        return new Color((value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF,
                (value >>> 24) & 0xFF);
    }

    private static Color scaleAlpha(Color color, float factor) {
        return withAlpha(color, Math.round(color.getAlpha() * clamp(factor)));
    }

    private static Color blend(Color from, Color to, float amount) {
        float t = clamp(amount);
        return new Color(
                Math.round(from.getRed() + (to.getRed() - from.getRed()) * t),
                Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * t),
                Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * t),
                Math.round(from.getAlpha() + (to.getAlpha() - from.getAlpha()) * t));
    }

    private static Color lighten(Color color, float amount) {
        return blend(color, WHITE, amount);
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static float staggerAlpha(float alpha, float index) {
        return clamp(alpha * 1.7F - index * 0.07F);
    }

    private enum Modal {
        NONE,
        CHOOSE,
        OFFLINE,
        REMOVE
    }

    private static final class Rect {
        private static final Rect NONE = new Rect(0.0F, 0.0F, 0.0F, 0.0F);

        private final float x;
        private final float y;
        private final float w;
        private final float h;

        private Rect(float x, float y, float w, float h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        private boolean contains(double px, double py) {
            return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
        }
    }

    private static final class Slot {
        private final String key;
        private final Account account;
        private final Rect rect;
        private final Rect trash;

        private Slot(String key, Account account, Rect rect, Rect trash) {
            this.key = key;
            this.account = account;
            this.rect = rect;
            this.trash = trash;
        }
    }
}
