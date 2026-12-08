package mix.client.mixui.gui.mainmenu.impl;

import mix.client.mixui.management.badge.Badge;
import mix.client.mixui.management.badge.BadgeRenderer;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import org.lwjgl.input.Keyboard;
import org.lwjgl.BufferUtils;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

import mix.client.mixui.Mix;
import mix.client.mixui.MixHandler;
import mix.client.mixui.debug.UiCapture;
import mix.client.mixui.gui.mainmenu.AcrylicGlass;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AccountType;
import mix.client.mixui.management.cape.impl.Cape;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Font;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.MaterialIcons;
import mix.client.mixui.gui.mainmenu.impl.WardrobeInventory.Entry;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.utils.IOUtils;
import mix.client.mixui.utils.animation.Spring;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

/**
 * Wardrobe panel, the Accounts panel ported one to one onto the body.
 *
 * <p>Same chrome as {@link AccountScene}: 18 px page margin, 26 px top bar,
 * 62x26 Back pill at radius 13, the left column at
 * {@code clamp(170, 222, width * 0.24)}, 10 px panel gap, the same enter and
 * snappy hover springs and the same stagger. The left card is the skin
 * preview, the right card is the cosmetics inventory: a category rail on the
 * left and a scrollable grid of cards on the right. Every card is one thing
 * the client can wear (a local skin, a cape, or one of the effect styles
 * listed by {@link WardrobeItems}); clicking wears it, clicking again takes
 * it off.</p>
 *
 * <p>The preview is the game's own {@link ModelPlayer}, drawn over the card
 * with the GUI projection, so it is real 3D: drag it with the mouse to turn
 * it, or leave Rotate on and it turns by itself. Classic and Slim pick which
 * of the two player models it uses (the launcher wardrobe's segmented
 * control). The texture is the account's skin PNG, wrapped to 64x64 the same
 * way the game does for legacy 64x32 skins.</p>
 */
public class WardrobeScene extends MainMenuScene {

    /* --- AccountsScreen constants, verbatim --- */
    private static final float MARGIN = 18.0F;
    private static final float TOP_BAR_HEIGHT = 26.0F;
    private static final float PANEL_GAP = 10.0F;

    /* Adapt font point sizes used by the panel. */
    private static final float TITLE_SIZE = 12.0F;
    private static final float BODY_SIZE = 9.0F;
    private static final float SMALL_SIZE = 7.5F;
    private static final float ICON_SIZE = 10.0F;
    private static final float ICON_LG_SIZE = 15.0F;

    /* Material Symbols codepoints already shipped by Mix. */
    private static final String ICON_BACK = "\ue5cb";        // arrow_back
    private static final String ICON_ROTATE = "\ue41a";      // rotate_right
    private static final String ICON_TYPE = "\ue9e0";        // badge
    private static final String ICON_CHECKROOM = "\uf19e";   // checkroom (cosmetics)
    private static final String ICON_ADD = "\ue147";        // add (upload a skin)
    private static final String ICON_CHECK = "\ue5ca";      // check (worn)
    private static final String ICON_SEARCH = "\ue8b6";     // search

    /* Colours straight out of AccountsScreen / Glass. */
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color ACTIVE = new Color(34, 197, 139);

    /* Degrees per second of the idle turn, the launcher's 0.6 rad/s. */
    private static final float SPIN_SPEED = 34.0F;
    /* Drag sensitivity in degrees per scaled pixel. */
    private static final float DRAG_SPEED = 0.9F;

    /* --- inventory geometry --- */
    private static final String CATEGORY_ALL = WardrobeInventory.ALL;
    private static final String CATEGORY_CAPES = WardrobeInventory.CAPES;
    private static final float RAIL_WIDTH = 116.0F;
    private static final float RAIL_ROW = 21.0F;
    private static final float SEARCH_HEIGHT = 22.0F;
    /* Four cards a row on a normal window; a card grows with the panel. */
    private static final int COLUMNS_MAX = 4;
    private static final float CARD_MIN_WIDTH = 96.0F;
    private static final float CARD_MAX_WIDTH = 190.0F;
    private static final float CARD_LABEL_H = 30.0F;
    private static final float GRID_GAP = 12.0F;
    private static final float ROW_GAP = 16.0F;
    private static final float CAPTION_H = 18.0F;
    private static final float SECTION_GAP = 14.0F;
    private static final float SCROLL_STEP = 90.0F;
    /* Right-edge space kept free for the scrollbar so cards never sit under it. */
    private static final float SCROLL_RESERVE = 12.0F;

    private final Spring enterSpring = new Spring(0.0F, 140.0F, 24.0F);
    private final Spring backHoverSpring = Spring.snappy(0.0F);
    private final Spring classicHoverSpring = Spring.snappy(0.0F);
    private final Spring slimHoverSpring = Spring.snappy(0.0F);
    private final Spring rotateHoverSpring = Spring.snappy(0.0F);

    private final ModelPlayer classicModel = new ModelPlayer(0.0F, false);
    private final ModelPlayer slimModel = new ModelPlayer(0.0F, true);
    /* vanilla ModelPlayer anchors the right arm overlay 10 px behind the arm */
    private final ModelPlayer[] models = {classicModel, slimModel};
    private static final Entity PREVIEW_ENTITY = new PreviewEntity();

    /* Preview state, kept for as long as the menu lives. */
    private boolean slim;
    private boolean spin = false;
    private float yaw = 22.0F;
    private long frameNanos;
    private boolean dragging;
    private int dragStartX;
    private float dragStartYaw;

    private File skinFile;
    private File cachedDefaultSkin;
    private ResourceLocation skinTexture;
    private ResourceLocation capeTexture;
    private String skinTextureKey;
    private long skinResolvedAt;
    private final Map<String, int[]> imageSizeCache = new HashMap<String, int[]>();
    private boolean legacySkin;
    private boolean skinFaceHasColor;
    private boolean previewReady;
    private int previewProbeCount;
    private Account account;
    private String displayName = "";

    private Rect backButtonRect = Rect.NONE;
    private Rect classicRect = Rect.NONE;
    private Rect slimRect = Rect.NONE;
    private Rect rotateRect = Rect.NONE;
    private Rect modelRect = Rect.NONE;

    /* --- inventory state --- */
    private final WardrobeInventory inventory = new WardrobeInventory();
    private final List<Hit> hits = new ArrayList<Hit>();
    private String hoveredName;
    private String hoveredDescription;
    private boolean searchFocused;
    private Rect wornFilterRect = Rect.NONE;
    private Rect searchRect = Rect.NONE;
    private Rect inventoryRect = Rect.NONE;
    private int mouseX;
    private int mouseY;
    private final Spring searchFocusSpring = new Spring(0.0F, 300.0F, 35.0F);
    private float scrollTarget;
    private float scrollValue;
    private float scrollMax;
    private int focusIndex = -1;
    private String focusKey;
    private Grid lastGrid;
    private float gridTop;
    private float gridHeight;
    private boolean scrollDrag;
    private float scrollDragStartMouseY;
    private float scrollDragStartTarget;
    private float scrollbarTrackY;
    private float scrollbarTrackH;
    private float scrollbarThumbH;
    private Rect scrollbarTrackRect = Rect.NONE;
    private Rect scrollbarThumbRect = Rect.NONE;
    private long lastScrollNanos;

    public WardrobeScene(GuiMixMainMenu parent) {
        super(parent);
        for (ModelPlayer model : models) {
            model.bipedRightArmwear.setRotationPoint(-5.0F, 2.0F, 0.0F);
        }
        inventory.onCapeChanged(new Runnable() {
            @Override
            public void run() {
                /* The preview reads the cape lazily; drop the throttle so it shows now. */
                skinResolvedAt = 0L;
            }
        });
    }

    @Override
    public void initScene() {
        enterSpring.snap(0.0F);
        enterSpring.target(1.0F);
        inventory.clearSearch();
        searchFocused = false;
        if (UiCapture.isEnabled()) {
        spin = false;
        yaw = 0.0F;
 }
    }

    @Override
    public void initGui() {
        enterSpring.snap(0.0F);
        enterSpring.target(1.0F);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        ScaledResolution sr = new ScaledResolution(mc);
        Mix instance = Mix.getInstance();
        NanoVGManager nvg = instance.getNanoVGManager();

        tickYaw();
        resolveSkin();

        nvg.setupAndDraw(new Runnable() {
            @Override
            public void run() {
                drawNanoVG(mouseX, mouseY, sr, nvg);
            }
        });

        drawSkinModel(sr);
    }

    /** Idle turn, paused while the player is dragging the model. */
    private void tickYaw() {
        long now = System.nanoTime();
        if (frameNanos != 0L && spin && !dragging) {
            yaw += (now - frameNanos) / 1.0E9F * SPIN_SPEED;
        }
        frameNanos = now;
        yaw = yaw % 360.0F;
        if (yaw < 0.0F) {
            yaw += 360.0F;
        }
    }

    private void drawNanoVG(int mouseX, int mouseY, ScaledResolution sr, NanoVGManager nvg) {
        float width = sr.getScaledWidth();
        float height = sr.getScaledHeight();
        float enter = clamp(enterSpring.update());

        renderTopBar(nvg, width, mouseX, mouseY, enter);

        float top = 58.0F;
        float bottom = height - 18.0F - 14.0F;
        float currentWidth = Math.max(width < 600F ? 140F : 190F, Math.min(288.0F, width * 0.29F));
        renderSkinPanel(nvg, MARGIN, top, currentWidth, bottom - top, mouseX, mouseY,
                staggerAlpha(enter, 1.0F));
        float cosmeticsX = MARGIN + currentWidth + PANEL_GAP;
        renderCosmeticsPanel(nvg, cosmeticsX, top, width - cosmeticsX - MARGIN, bottom - top,
                mouseX, mouseY, enter);

        textCentered(nvg, TranslateText.WARDROBE_LOCAL_ONLY.getText(),
                MARGIN + currentWidth / 2.0F, height - 16.0F,
                scaleAlpha(argb(0x4DFFFFFF), enter), SMALL_SIZE, Fonts.REGULAR);
    }

    // ------------------------------------------------------------------ top bar

    private void renderTopBar(NanoVGManager nvg, float width, int mouseX, int mouseY, float alpha) {
        float slide = MARGIN - (1.0F - alpha) * 6.0F;
        backButtonRect = new Rect(MARGIN, slide, 62.0F, TOP_BAR_HEIGHT);
        float backHover = clamp(backHoverSpring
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
        text(nvg, TranslateText.WARDROBE_BACK.getText(), 41.0F, centerY, scaleAlpha(argb(0xE6FFFFFF), alpha), BODY_SIZE,
                Fonts.REGULAR);

        String title = TranslateText.WARDROBE.getText();
        String subtitle = TranslateText.WARDROBE_SUBTITLE.getText();
        boolean showSubtitle = width - MARGIN > 94.0F + nvg.getTextWidth(title, TITLE_SIZE,
                Fonts.DEMIBOLD) + 14.0F + nvg.getTextWidth(subtitle, SMALL_SIZE, Fonts.REGULAR);

        text(nvg, title, 94.0F, slide + 13.0F - (showSubtitle ? 5.0F : 0.0F),
                scaleAlpha(WHITE, alpha), TITLE_SIZE, Fonts.DEMIBOLD);
        if (showSubtitle) {
            text(nvg, subtitle, 94.0F, slide + 20.0F, scaleAlpha(argb(0x73FFFFFF), alpha),
                    SMALL_SIZE, Fonts.REGULAR);
        }
    }

    // ------------------------------------------------------------- skin preview

    private void renderSkinPanel(NanoVGManager nvg, float x, float y, float width, float height,
                                 int mouseX, int mouseY, float alpha) {
        float slide = y + (1.0F - alpha) * 10.0F;
        nvg.save();
        nvg.setAlpha(alpha);
        AcrylicGlass.draw(nvg, x, slide, width, height, 10.0F, 0.0F, 0.0F);
        nvg.restore();

        float pad = 16.0F;
        float centerX = x + width / 2.0F;
        float seconds = (float) System.currentTimeMillis() / 1000.0F;

        /* --- Classic / Slim, the launcher's segmented control --- */
        float controlsTop = slide + pad;
        float controlsHeight = 22.0F;
        float labelWidth = Math.max(
                nvg.getTextWidth(TranslateText.WARDROBE_CLASSIC.getText(), BODY_SIZE, Fonts.MEDIUM),
                nvg.getTextWidth(TranslateText.WARDROBE_SLIM.getText(), BODY_SIZE, Fonts.MEDIUM));
        float segmentWidth = Math.max(38.0F, labelWidth + 18.0F);
        float containerWidth = segmentWidth * 2.0F + 4.0F;

        classicRect = new Rect(x + pad + 2.0F, controlsTop + 2.0F, segmentWidth,
                controlsHeight - 4.0F);
        slimRect = new Rect(x + pad + 2.0F + segmentWidth, controlsTop + 2.0F, segmentWidth,
                controlsHeight - 4.0F);

        nvg.drawRoundedRect(x + pad, controlsTop, containerWidth, controlsHeight, 8.0F,
                scaleAlpha(argb(0x0DFFFFFF), alpha));
        nvg.drawOutlineRoundedRect(x + pad, controlsTop, containerWidth, controlsHeight, 8.0F,
                0.5F, scaleAlpha(argb(0x1AFFFFFF), alpha));

        boolean slimActive = slim && !legacySkin;
        float classicHover = clamp(classicHoverSpring
                .target(classicRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        float slimHover = clamp(slimHoverSpring
                .target(slimRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        drawSegment(nvg, classicRect, !slimActive, classicHover,
                TranslateText.WARDROBE_CLASSIC.getText(), alpha);
        drawSegment(nvg, slimRect, slimActive, legacySkin ? 0.0F : slimHover,
                TranslateText.WARDROBE_SLIM.getText(), legacySkin ? alpha * 0.45F : alpha);

        /* --- Rotate, the launcher's spin toggle --- */
        float rotateTextWidth = nvg.getTextWidth(TranslateText.WARDROBE_ROTATE.getText(),
                BODY_SIZE, Fonts.MEDIUM);
        float rotateWidth = rotateTextWidth + 26.0F;
        boolean rotateLabelled = x + pad + containerWidth + 10.0F + rotateWidth
                <= x + width - pad;
        if (!rotateLabelled) {
            rotateWidth = 22.0F;
        }
        rotateRect = new Rect(x + width - pad - rotateWidth, controlsTop, rotateWidth,
                controlsHeight);
        float rotateHover = clamp(rotateHoverSpring
                .target(rotateRect.contains(mouseX, mouseY) ? 1.0F : 0.0F).update());
        if (rotateHover > 0.01F) {
            nvg.drawRoundedRect(rotateRect.x, rotateRect.y, rotateRect.w, rotateRect.h, 8.0F,
                    scaleAlpha(argb(0x14FFFFFF), alpha * rotateHover));
        }
        Color rotateColor = spin ? WHITE : blend(argb(0x73FFFFFF), argb(0xE6FFFFFF), rotateHover);
        iconCentered(nvg, ICON_ROTATE,
                rotateLabelled ? rotateRect.x + 9.0F : rotateRect.x + rotateRect.w / 2.0F,
                rotateRect.y + rotateRect.h / 2.0F, ICON_SIZE,
                scaleAlpha(rotateColor, alpha));
        if (rotateLabelled) {
            text(nvg, TranslateText.WARDROBE_ROTATE.getText(), rotateRect.x + 17.0F,
                    rotateRect.y + rotateRect.h / 2.0F,
                    scaleAlpha(rotateColor, alpha), BODY_SIZE, Fonts.MEDIUM);
        }

        /* --- name over the head, then the account badge --- */
        float nameY = controlsTop + controlsHeight + 15.0F;
        textCentered(nvg, fit(nvg, displayName, TITLE_SIZE, Fonts.DEMIBOLD, width - pad * 2.0F),
                centerX, nameY, scaleAlpha(WHITE, alpha), TITLE_SIZE, Fonts.DEMIBOLD);

        String badge = account == null ? TranslateText.WARDROBE_LAUNCHER_SESSION.getText()
                : String.format(TranslateText.WARDROBE_ACCOUNT.getText(), typeLabel(account));
        float badgeY = nameY + 14.0F;
        float badgeTextWidth = nvg.getTextWidth(badge, SMALL_SIZE, Fonts.REGULAR);
        if (badgeTextWidth + 20.0F <= width - pad * 2.0F) {
            float badgeWidth = badgeTextWidth + 20.0F;
            nvg.drawRoundedRect(centerX - badgeWidth / 2.0F, badgeY - 6.5F, badgeWidth, 13.0F,
                    6.5F, scaleAlpha(account == null ? argb(0x1AFFFFFF)
                            : withAlpha(accent(), 40), alpha));
            float pulse = 0.6F + 0.4F * Math.abs((float) Math.sin(seconds * 2.0F));
            nvg.drawCircle(centerX - badgeWidth / 2.0F + 8.0F, badgeY, 2.2F,
                    scaleAlpha(account == null ? argb(0xB4FFFFFF) : ACTIVE, alpha * pulse));
            text(nvg, badge, centerX - badgeWidth / 2.0F + 13.0F, badgeY,
                    scaleAlpha(argb(0xD9FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        } else {
            textCentered(nvg, badge, centerX, badgeY, scaleAlpha(argb(0x99FFFFFF), alpha),
                    SMALL_SIZE, Fonts.REGULAR);
        }

        /* --- the 3D model stands here; the ground shadow goes under it now --- */
        float infoBottom = slide + height - 6.0F;
        float modelTop = badgeY + 14.0F;
        boolean badgePreview = WardrobeInventory.BADGES.equals(inventory.category());
        float modelBottom = infoBottom - 36.0F;
        float previewTop = modelTop + (badgePreview ? 24F : 0F);
        modelRect = new Rect(x + 8.0F, previewTop, width - 16.0F,
                Math.max(20.0F, modelBottom - previewTop));

        float unit = modelUnit();
        float feetY = modelRect.y + modelRect.h - 3.0F;
        /* A soft accent halo behind the model so a white/light skin does not float
           on the dark card without any separation. */
        nvg.drawGradientCircle(centerX, feetY - 16.0F * unit, 24.0F * unit,
                scaleAlpha(withAlpha(accent(), 24), alpha),
                scaleAlpha(withAlpha(accent(), 0), alpha));
        if (skinTexture != null) {
            drawBlob(nvg, centerX - 9.5F * unit, feetY - 2.5F, 19.0F * unit,
                    4.0F + 2.0F * unit, scaleAlpha(argb(0x59000000), alpha));
        } else {
            float headSize = 8.0F * unit;
            nvg.drawPlayerHead(new ResourceLocation("textures/entity/steve.png"),
                    centerX - headSize / 2.0F, feetY - 32.0F * unit, headSize, headSize, 2.0F,
                    alpha);
        }

        if (badgePreview) {
            Badge equippedBadge = Mix.getInstance().getBadgeManager().current();
            float nameSize = 9F;
            String name = fit(nvg, displayName, nameSize, Fonts.MEDIUM, width - 56F);
            float nameWidth = nvg.getTextWidth(name, nameSize, Fonts.MEDIUM);
            float extra = equippedBadge == null ? 0F : 18F;
            float tagWidth = nameWidth + extra + 16F;
            float tagX = centerX - tagWidth / 2F;
            float tagY = Math.max(modelTop - 2F, feetY - 32F * unit - 22F);
            nvg.save();
            nvg.setAlpha(alpha);
            nvg.drawRoundedRect(tagX, tagY, tagWidth, 18F, 4F, new Color(8, 12, 18, 190));
            if (equippedBadge != null) {
                BadgeRenderer.draw(nvg, equippedBadge, tagX + 3F, tagY + 2F, 14F);
                nvg.drawRect(tagX + 20F, tagY + 4F, 0.5F, 10F, new Color(255, 255, 255, 50));
            }
            text(nvg, name, tagX + extra + 8F, tagY + 9F, WHITE, nameSize, Fonts.MEDIUM);
            nvg.restore();
        }

        /* --- info rows, the same 18 px rhythm as the accounts card --- */
        if (skinTexture != null) {
            nvg.drawRect(x + 12.0F, infoBottom - 27.0F, width - 24.0F, 0.5F,
                    scaleAlpha(argb(0x1AFFFFFF), alpha));
        }
        renderInfoRow(nvg, x, width, infoBottom - 15.0F, ICON_TYPE, TranslateText.TYPE.getText(),
                typeLabel(account), alpha);
        renderInfoRow(nvg, x, width, infoBottom - 3.0F, ICON_CHECKROOM,
                TranslateText.COSMETICS.getText(),
                String.format(TranslateText.WARDROBE_EQUIPPED.getText(), inventory.wornTotal()),
                alpha);
    }

    /** One half of the Classic/Slim pill: filled when it is the active model. */
    private void drawSegment(NanoVGManager nvg, Rect rect, boolean active, float hover,
                             String label, float alpha) {
        if (active) {
            nvg.drawRoundedRect(rect.x, rect.y, rect.w, rect.h, 6.0F,
                    scaleAlpha(argb(0x26FFFFFF), alpha));
        } else if (hover > 0.01F) {
            nvg.drawRoundedRect(rect.x, rect.y, rect.w, rect.h, 6.0F,
                    scaleAlpha(argb(0x12FFFFFF), alpha * hover));
        }
        Color color = active ? WHITE : blend(argb(0x99FFFFFF), argb(0xE6FFFFFF), hover);
        String text = fit(nvg, label, BODY_SIZE, active ? Fonts.MEDIUM : Fonts.REGULAR,
                rect.w - 8.0F);
        textCentered(nvg, text, rect.x + rect.w / 2.0F, rect.y + rect.h / 2.0F,
                scaleAlpha(color, alpha), BODY_SIZE, active ? Fonts.MEDIUM : Fonts.REGULAR);
    }

    /** Model units -> scaled pixels, 32 units tall and 16 wide. */
    private float modelUnit() {
        Rect rect = modelRect;
        if (rect.w <= 1.0F || rect.h <= 1.0F) {
            return 4.0F;
        }
        return Math.min(Math.min((rect.w - 8.0F) / 16.0F, (rect.h - 6.0F) / 32.0F), 12.0F);
    }

    /**
     * The player model itself, drawn with the GUI projection into the preview
     * rect. Everything here is the vanilla inventory preview order: scissor to
     * the card, a clean depth region, GUI item lighting, then the model.
     */
    private void drawSkinModel(ScaledResolution sr) {
        ResourceLocation texture = skinTexture;
        Rect rect = modelRect;
        if (texture == null || rect.w <= 2.0F || rect.h <= 2.0F) {
            return;
        }

        float unit = modelUnit();
        float height = 32.0F * unit;
        float modelScale = height / 2.0F;
        float centerX = rect.x + rect.w / 2.0F;
        float feetY = rect.y + rect.h - 3.0F;
        int scaleFactor = sr.getScaleFactor();
        int scissorX = (int) Math.floor(rect.x * scaleFactor);
        int scissorY = (int) Math.floor((sr.getScaledHeight() - rect.y - rect.h) * scaleFactor);
        scissorWidth = Math.max(1, (int) Math.ceil(rect.w * scaleFactor));
        scissorHeight = Math.max(1, (int) Math.ceil(rect.h * scaleFactor));
        /* glReadPixels shares the glScissor coordinate space (origin bottom-left). */
        scissorCentreX = scissorX + scissorWidth / 2;
        scissorCentreY = scissorY + scissorHeight / 2;
        ModelPlayer model = slim && !legacySkin ? slimModel : classicModel;
        boolean blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depthEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean alphaEnabled = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        boolean cullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean colorMaterialEnabled = GL11.glIsEnabled(GL11.GL_COLOR_MATERIAL);
        boolean rescaleNormalEnabled = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        /* Shader packs and the sky pass leave GL_GEQUAL or a cleared-with-mask-off
           depth region behind; with a rotating model that makes the far faces win
           and the body reads as transparent. Pin the function and remember it. */
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        int frontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);
        /* Shaders may also compress the depth range or leave polygon offset on;
           either makes front faces lose against the cleared depth and the body
           reads as see-through even with the right depth function. */
        if (depthRangeState == null) {
            depthRangeState = BufferUtils.createFloatBuffer(16);
        }
        GL11.glGetFloat(GL11.GL_DEPTH_RANGE, depthRangeState);
        boolean polygonOffsetEnabled = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        int blendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int blendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int blendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int blendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        boolean textureEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        ByteBuffer beforePreview = UiCapture.isEnabled() && !previewReady && previewProbeCount < 6
                ? readPreviewPixels(scissorX, scissorY, scissorWidth, scissorHeight) : null;

        NanoVGManager.prepareVanillaGui();
        logModelProbe(unit, height, rect);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(scissorX, scissorY, scissorWidth, scissorHeight);
        GlStateManager.pushMatrix();
        try {
            /* Depth mask before the clear: glClear is masked out when the depth
               write mask is off, which left the previous frame's depth in place. */
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(true);
            GlStateManager.disablePolygonOffset();
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            logModelDepthProbe();
            verifyDepthBufferClear();
            GL11.glDepthRange(0.0D, 1.0D);
            /* Cull the interior: drawing both sides let the far faces of the
               head and the cape slab bleed through along the silhouette, which
               read as a see-through skin. The GUI projection flips Y, so the
               cube faces wind counter-clockwise in screen space here. */
            GlStateManager.enableCull();
            GL11.glFrontFace(GL11.GL_CCW);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(516, 0.1F);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            /*
             * model.render(..., 0.0625F) already shrinks the model to world units with Y
             * running down the screen: head top at -0.5, feet at +1.5. Its two-world-unit
             * height needs a scale of half the desired pixel height, anchored at feetY.
             * ModelPlayer's front is already facing the GUI camera at yaw zero.
             */
            GlStateManager.translate(centerX, feetY - 1.5F * modelScale, 50.0F);
            GlStateManager.scale(modelScale, modelScale, modelScale);
            GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);

            GlStateManager.enableColorMaterial();
            GlStateManager.enableRescaleNormal();
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL13.glActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.enableTexture2D();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            mc.getTextureManager().bindTexture(texture);
            /* NanoVG and display lists can bypass Minecraft's cached binding. */
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,
                    mc.getTextureManager().getTexture(texture).getGlTextureId());
            model.isChild = false;
            model.isRiding = false;
            model.isSneak = false;
            model.render(PREVIEW_ENTITY, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F);
            if (capeTexture != null) {
                /* LayerCape's transform, with a slow idle sway instead of the
 walk-driven swing, so a worn cape is visible on the preview.
 The preview skips the 180-degree Y turn the entity renderer
 applies to the model, so the layer transform is conjugated by
 that turn: the X swing flips sign and the cape itself is turned
 so its textured face points away from the viewer at yaw zero. */
 mc.getTextureManager().bindTexture(capeTexture);
 net.minecraft.client.renderer.texture.ITextureObject capeObject =
 mc.getTextureManager().getTexture(capeTexture);
 if (capeObject != null) {
 GL11.glBindTexture(GL11.GL_TEXTURE_2D, capeObject.getGlTextureId());
 }
 GlStateManager.pushMatrix();
 GlStateManager.translate(0.0F, 0.0F, -0.125F);
 float sway = (float) Math.sin(System.currentTimeMillis() / 700.0D) * 3.0F;
 GlStateManager.rotate(-(6.0F + sway), 1.0F, 0.0F, 0.0F);
 GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
 model.renderCape(0.0625F);
                GlStateManager.popMatrix();
            }
            if (beforePreview != null) {
                verifyPreviewPixels(beforePreview,
                        readPreviewPixels(scissorX, scissorY, scissorWidth, scissorHeight));
            }
            verifyDepthAfterModel();
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableColorMaterial();
        } catch (Throwable t) {
            logModelFailure(t);
        } finally {
            RenderHelper.disableStandardItemLighting();
            if (blendEnabled) {
                GlStateManager.enableBlend();
            } else {
                GlStateManager.disableBlend();
            }
            GlStateManager.tryBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
            if (depthEnabled) {
                GlStateManager.enableDepth();
            } else {
                GlStateManager.disableDepth();
            }
            GlStateManager.depthMask(depthMask);
            GlStateManager.depthFunc(depthFunc);
            restoreDepthRange();
            if (polygonOffsetEnabled) {
                GlStateManager.enablePolygonOffset();
            } else {
                GlStateManager.disablePolygonOffset();
            }
            GL11.glFrontFace(frontFace);
            if (alphaEnabled) {
                GlStateManager.enableAlpha();
            } else {
                GlStateManager.disableAlpha();
            }
            if (cullEnabled) {
                GlStateManager.enableCull();
            } else {
                GlStateManager.disableCull();
            }
            if (colorMaterialEnabled) {
                GlStateManager.enableColorMaterial();
            } else {
                GlStateManager.disableColorMaterial();
            }
            if (rescaleNormalEnabled) {
                GlStateManager.enableRescaleNormal();
            } else {
                GlStateManager.disableRescaleNormal();
            }
            GlStateManager.bindTexture(boundTexture);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            if (textureEnabled) {
                GlStateManager.enableTexture2D();
                GL11.glEnable(GL11.GL_TEXTURE_2D);
            } else {
                GlStateManager.disableTexture2D();
                GL11.glDisable(GL11.GL_TEXTURE_2D);
            }
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.popMatrix();
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private static ByteBuffer readPreviewPixels(int x, int y, int width, int height) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadPixels(x, y, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        return pixels;
    }

    private void verifyPreviewPixels(ByteBuffer before, ByteBuffer after) {
        int changed = 0;
        int colored = 0;
        for (int i = 0; i < before.capacity(); i += 4) {
            int red = after.get(i) & 255;
            int green = after.get(i + 1) & 255;
            int blue = after.get(i + 2) & 255;
            int difference = Math.abs(red - (before.get(i) & 255))
                    + Math.abs(green - (before.get(i + 1) & 255))
                    + Math.abs(blue - (before.get(i + 2) & 255));
            if (difference > 30) {
                changed++;
                if (Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue)) > 12) {
                    colored++;
                }
            }
        }
        previewProbeCount++;
        previewReady = changed > 100 && (!skinFaceHasColor || colored > 24);
        mix.client.mixui.logger.MixLogger.info("[wardrobe] preview pixels: changed=" + changed
                + " colored=" + colored + " sourceColored=" + skinFaceHasColor + " ready=" + previewReady);
    }

    public boolean isPreviewReady() {
        return previewReady;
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

    // --------------------------------------------------------------- cosmetics

    private void renderCosmeticsPanel(NanoVGManager nvg, float x, float y, float width,
                                      float height, int mouseX, int mouseY, float enter) {
        float alpha = staggerAlpha(enter, 2.0F);
        float top = y + (1.0F - alpha) * 10.0F;
        nvg.save();
        nvg.setAlpha(alpha);
        AcrylicGlass.draw(nvg, x, top, width, height, 10.0F, 0.0F, 0.0F);
        nvg.restore();

        if (inventory.refresh()) {
            imageSizeCache.clear();
        }
        hits.clear();
        inventoryRect = new Rect(x, top, width, height);

        /* --- header: title and total on the left, search on the right --- */
        String title = TranslateText.COSMETICS.getText();
        float titleWidth = nvg.getTextWidth(title, BODY_SIZE, Fonts.MEDIUM);
        text(nvg, title, x + 14.0F, top + 16.0F, scaleAlpha(argb(0xF2FFFFFF), alpha),
                BODY_SIZE, Fonts.MEDIUM);
        int total = inventory.inventoryTotal();
        String totalLabel = String.format(total == 1 ? TranslateText.WARDROBE_ITEM.getText()
                : TranslateText.WARDROBE_ITEMS.getText(), total);
        float searchWidth = Math.max(120.0F, Math.min(190.0F, width * 0.34F));
        searchRect = new Rect(x + width - 14.0F - searchWidth, top + 5.0F, searchWidth,
                SEARCH_HEIGHT);
        if (x + 14.0F + titleWidth + 10.0F + nvg.getTextWidth(totalLabel, SMALL_SIZE, Fonts.REGULAR)
                < searchRect.x - 10.0F) {
            text(nvg, totalLabel, x + 14.0F + titleWidth + 10.0F, top + 16.0F,
                    scaleAlpha(argb(0x4DFFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        }
        drawSearch(nvg, alpha, mouseX, mouseY);
        drawWornFilter(nvg, alpha, mouseX, mouseY, x, top, titleWidth, totalLabel);

        nvg.drawRect(x + 12.0F, top + 32.0F, width - 24.0F, 0.5F,
                scaleAlpha(argb(0x1AFFFFFF), alpha));

        float bodyTop = top + 44.0F;
        float statusY = top + height - 12.0F;
        float bodyBottom = statusY - 10.0F;
        hoveredName = null;
        hoveredDescription = null;

        /* --- category rail: one active bar, hover only brightens the label --- */
        List<String> names = inventory.categories();
        float railWidth = Math.min(RAIL_WIDTH, Math.max(68F, width * 0.3F));
        float rowHeight = Math.min(RAIL_ROW, (bodyBottom - bodyTop) / names.size());
        rowHeight = Math.max(12.0F, rowHeight);
        float rowY = bodyTop;
        for (String name : names) {
            Rect row = new Rect(x + 10.0F, rowY, railWidth, rowHeight - 3.0F);
            boolean active = name.equals(inventory.category());
            boolean rowHover = row.contains(mouseX, mouseY);
            if (active) {
                nvg.drawRoundedRect(row.x, row.y, row.w, row.h, 6.0F,
                        scaleAlpha(argb(0x1FFFFFFF), alpha));
                nvg.drawRoundedRect(row.x, row.y + row.h * 0.2F, 2.0F, row.h * 0.6F, 1.0F,
                        scaleAlpha(accent(), alpha));
            } else if (rowHover) {
                nvg.drawRoundedRect(row.x, row.y, row.w, row.h, 6.0F,
                        scaleAlpha(argb(0x0FFFFFFF), alpha));
            }
            Color rowColor = active ? WHITE
                    : blend(argb(0xB3FFFFFF), argb(0xE6FFFFFF), rowHover ? 1.0F : 0.0F);
            text(nvg, fit(nvg, familyLabel(name), BODY_SIZE, Fonts.REGULAR, row.w - 40.0F),
                    row.x + 10.0F,
                    row.y + row.h / 2.0F, scaleAlpha(rowColor, alpha), BODY_SIZE,
                    active ? Fonts.MEDIUM : Fonts.REGULAR);
            String count = String.valueOf(inventory.categoryCount(name));
            text(nvg, count, row.x + row.w - 8.0F
                            - nvg.getTextWidth(count, SMALL_SIZE, Fonts.REGULAR),
                    row.y + row.h / 2.0F,
                    scaleAlpha(active ? argb(0x80FFFFFF) : argb(0x40FFFFFF), alpha),
                    SMALL_SIZE, Fonts.REGULAR);
            hits.add(new Hit(row, null, name));
            rowY += rowHeight;
        }

        /* --- grid, clipped and scrolled, with a fade and a scrollbar --- */
        float gridX = x + 10.0F + railWidth + 8.0F;
        float gridW = x + width - 20.0F - gridX;
        float gridH = bodyBottom - bodyTop;
        if (gridW < 48.0F || gridH < 86.0F) {
            return;
        }
        /* The scrollbar sits on the grid's right edge; keep the cards off it. */
        float contentW = Math.max(48.0F, gridW - SCROLL_RESERVE);
        Grid grid = layoutGrid(contentW, gridH);
        lastGrid = grid;
        gridTop = bodyTop;
        gridHeight = gridH;

        List<List<Entry>> sections = inventory.sections();
        float contentHeight = 0.0F;
        int visibleEntries = 0;
        for (List<Entry> section : sections) {
            contentHeight += measureSection(section.size(), grid);
            visibleEntries += section.size();
        }
        scrollMax = Math.max(0.0F, contentHeight - gridH);
        scrollTarget = Math.max(-scrollMax, Math.min(0.0F, scrollTarget));
        long now = System.nanoTime();
        float delta = lastScrollNanos == 0L ? 1.0F / 60.0F
                : Math.min(0.05F, (now - lastScrollNanos) / 1.0E9F);
        lastScrollNanos = now;
        float scrollBlend = 1.0F - (float) Math.exp(-18.0D * delta);
        scrollValue += (scrollTarget - scrollValue) * scrollBlend;
        if (Math.abs(scrollTarget - scrollValue) < 0.25F) {
            scrollValue = scrollTarget;
        }

        if (visibleEntries > 0) {
            nvg.save();
            nvg.setAlpha(alpha);
            nvg.scissor(gridX, bodyTop, gridW, gridH);
            nvg.translate(0.0F, scrollValue);
            float cursorY = bodyTop;
            for (List<Entry> section : sections) {
                cursorY = drawSection(nvg, section, grid, gridX, contentW, cursorY, bodyTop,
                        gridH, mouseX, mouseY);
            }
            nvg.restore();

            if (scrollMax > 1.0F) {
                /* The fade bleeds a little past the clip line and past the grid edges,
                   otherwise its own rectangle shows as a dark band with hard borders. */
                nvg.drawVerticalGradientRect(gridX - 6.0F, bodyBottom - 44.0F, gridW + 12.0F,
                        56.0F, new Color(6, 6, 10, 0), new Color(6, 6, 10, 150));
                drawScrollbar(nvg, gridX + gridW - 4.0F, bodyTop, gridH, alpha);
            }
        } else {
            iconCentered(nvg, ICON_SEARCH, gridX + gridW / 2.0F,
                    bodyTop + gridH / 2.0F - 12.0F, ICON_LG_SIZE,
                    scaleAlpha(argb(0x40FFFFFF), alpha));
            String empty = inventory.search().length() > 0
                    ? String.format(TranslateText.WARDROBE_NO_MATCH.getText(), inventory.search())
                    : inventory.wornOnly() ? TranslateText.WARDROBE_EMPTY_WORN.getText()
                    : TranslateText.WARDROBE_EMPTY.getText();
            textCentered(nvg, fit(nvg, empty, BODY_SIZE, Fonts.REGULAR, gridW - 20.0F),
                    gridX + gridW / 2.0F, bodyTop + gridH / 2.0F + 10.0F,
                    scaleAlpha(argb(0x80FFFFFF), alpha), BODY_SIZE, Fonts.REGULAR);
        }

        String status = hoveredName == null
                ? TranslateText.WARDROBE_WEAR_HINT.getText()
                : hoveredName + (hoveredDescription.isEmpty() ? ""
                : "  \u00b7  " + hoveredDescription);
        status = fit(nvg, status, SMALL_SIZE, Fonts.REGULAR, width - 28.0F);
        text(nvg, status, x + 14.0F, statusY, scaleAlpha(argb(0x59FFFFFF), alpha),
                SMALL_SIZE, Fonts.REGULAR);
    }

    /** Search field in the cosmetics header: click to focus, type to filter the grid. */
    private void drawSearch(NanoVGManager nvg, float alpha, int mouseX, int mouseY) {
        float focus = clamp(searchFocusSpring
                .target(!searchFocused && inventory.search().length() == 0 ? 0.0F : 1.0F).update());
        boolean hover = searchRect.contains(mouseX, mouseY);
        nvg.drawRoundedRect(searchRect.x, searchRect.y, searchRect.w, searchRect.h, 7.0F,
                scaleAlpha(argb(hover || focus > 0.01F ? 0x14FFFFFF : 0x0DFFFFFF), alpha));
        nvg.drawOutlineRoundedRect(searchRect.x, searchRect.y, searchRect.w, searchRect.h, 7.0F,
                0.8F, scaleAlpha(focus > 0.01F
                        ? withAlpha(accent(), (int) (170.0F * focus)) : argb(0x1AFFFFFF), alpha));
        float centerY = searchRect.y + searchRect.h / 2.0F;
        iconCentered(nvg, ICON_SEARCH, searchRect.x + 12.0F, centerY, 9.0F,
                scaleAlpha(blend(argb(0x80FFFFFF), accent(), focus), alpha));
        float textX = searchRect.x + 22.0F;
        float limit = searchRect.w - 32.0F;
        String query = inventory.search().toString();
        if (query.isEmpty()) {
            text(nvg, TranslateText.WARDROBE_SEARCH.getText(), textX, centerY,
                    scaleAlpha(argb(0x59FFFFFF), alpha), SMALL_SIZE, Fonts.REGULAR);
        } else {
            float queryWidth = nvg.getTextWidth(query, SMALL_SIZE, Fonts.REGULAR);
            nvg.save();
            nvg.scissor(textX - 1.0F, searchRect.y + 2.0F, limit + 6.0F, searchRect.h - 4.0F);
            text(nvg, query, textX - Math.max(0.0F, queryWidth - limit), centerY,
                    scaleAlpha(WHITE, alpha), SMALL_SIZE, Fonts.REGULAR);
            nvg.restore();
        }
        if (searchFocused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            float caretX = textX + Math.min(limit,
                    nvg.getTextWidth(query, SMALL_SIZE, Fonts.REGULAR)) + 2.0F;
            nvg.drawRect(caretX, searchRect.y + 6.0F, 1.0F, searchRect.h - 12.0F,
                    scaleAlpha(WHITE, alpha));
        }
    }

    /** Small toggle left of the search field: show only what is currently worn. */
    private void drawWornFilter(NanoVGManager nvg, float alpha, int mouseX, int mouseY,
                                float x, float top, float titleWidth, String totalLabel) {
        float labelWidth = nvg.getTextWidth(TranslateText.WARDROBE_WORN_ONLY.getText(),
                SMALL_SIZE, Fonts.MEDIUM);
        float chipWidth = labelWidth + 20.0F;
        float chipX = searchRect.x - 8.0F - chipWidth;
        /* Only draw it when it fits between the header text and the search box. */
        if (chipX < x + 14.0F + titleWidth + 10.0F + nvg.getTextWidth(totalLabel, SMALL_SIZE,
                Fonts.REGULAR) + 10.0F) {
            wornFilterRect = Rect.NONE;
            return;
        }
        wornFilterRect = new Rect(chipX, top + 5.0F, chipWidth, SEARCH_HEIGHT);
        boolean hover = wornFilterRect.contains(mouseX, mouseY);
        if (inventory.wornOnly()) {
            nvg.drawRoundedRect(chipX, top + 5.0F, chipWidth, SEARCH_HEIGHT, 7.0F,
                    scaleAlpha(withAlpha(accent(), 46), alpha));
            nvg.drawOutlineRoundedRect(chipX, top + 5.0F, chipWidth, SEARCH_HEIGHT, 7.0F, 0.8F,
                    scaleAlpha(withAlpha(accent(), 170), alpha));
        } else {
            nvg.drawRoundedRect(chipX, top + 5.0F, chipWidth, SEARCH_HEIGHT, 7.0F,
                    scaleAlpha(argb(hover ? 0x14FFFFFF : 0x0DFFFFFF), alpha));
            nvg.drawOutlineRoundedRect(chipX, top + 5.0F, chipWidth, SEARCH_HEIGHT, 7.0F, 0.8F,
                    scaleAlpha(argb(0x1AFFFFFF), alpha));
        }
        textCentered(nvg, TranslateText.WARDROBE_WORN_ONLY.getText(), chipX + chipWidth / 2.0F,
                top + 5.0F + SEARCH_HEIGHT / 2.0F,
                scaleAlpha(inventory.wornOnly() ? WHITE : blend(argb(0x80FFFFFF), argb(0xE6FFFFFF),
                        hover ? 1.0F : 0.0F), alpha), SMALL_SIZE, Fonts.MEDIUM);
    }

    /** Thin scrollbar on the grid's right edge, proportional to the content. */
    private void drawScrollbar(NanoVGManager nvg, float x, float y, float height, float alpha) {
        nvg.drawRoundedRect(x, y, 2.0F, height, 1.0F, scaleAlpha(argb(0x14FFFFFF), alpha));
        float thumb = Math.max(28.0F, height * (height / Math.max(height, height + scrollMax)));
        float progress = scrollMax <= 0.0F ? 0.0F : -scrollValue / scrollMax;
        float thumbY = y + (height - thumb) * progress;
        nvg.drawRoundedRect(x, thumbY, 2.0F, thumb, 1.0F,
                scaleAlpha(argb(0x59FFFFFF), alpha));
        scrollbarTrackY = y;
        scrollbarTrackH = height;
        scrollbarThumbH = thumb;
        /* The 2 px bar alone is impossible to grab; the hit area is 12 px wide. */
        scrollbarTrackRect = new Rect(x - 5.0F, y, 12.0F, height);
        scrollbarThumbRect = new Rect(x - 5.0F, thumbY, 12.0F, thumb);
    }

    /** Display label for a rail row or section caption; identity stays the English name. */
    private static String familyLabel(String family) {
        if (CATEGORY_ALL.equals(family)) {
            return TranslateText.ALL.getText();
        }
        if (CATEGORY_CAPES.equals(family)) {
            return TranslateText.CAPES.getText();
        }
        if (WardrobeItems.TRAIL.equals(family)) {
            return TranslateText.COSMETICS_TAB_TRAIL.getText();
        }
        if (WardrobeItems.LANDING.equals(family)) {
            return TranslateText.COSMETICS_TAB_LANDING.getText();
        }
        if (WardrobeItems.AMBIENCE.equals(family)) {
            return TranslateText.COSMETICS_TAB_AMBIENCE.getText();
        }
        if (WardrobeItems.KILL.equals(family)) {
            return TranslateText.COSMETICS_TAB_KILL_EFFECT.getText();
        }
        if (WardrobeItems.HIT.equals(family)) {
            return TranslateText.COSMETICS_TAB_HIT_EFFECT.getText();
        }
        if (WardrobeItems.PARTICLES.equals(family)) {
            return TranslateText.COSMETICS_TAB_PARTICLES.getText();
        }
        if (WardrobeItems.AURA.equals(family)) {
            return TranslateText.COSMETICS_TAB_TARGET_AURA.getText();
        }
        if (WardrobeItems.GLOW.equals(family)) {
            return TranslateText.COSMETICS_TAB_GLOW.getText();
        }
        if (WardrobeItems.WEAPONS.equals(family)) {
            return TranslateText.COSMETICS_TAB_WEAPONS.getText();
        }
        if (WardrobeItems.SKIES.equals(family)) {
            return TranslateText.COSMETICS_TAB_DYNAMIC_SKIES.getText();
        }
        return family;
    }

    /** Card size for a grid width and height, shrinking vertically on small GUI scales. */
    private static Grid layoutGrid(float gridW, float gridH) {
        int columns = (int) ((gridW + GRID_GAP) / (CARD_MIN_WIDTH + GRID_GAP));
        columns = Math.max(1, Math.min(COLUMNS_MAX, columns));
        float widthPerColumn = (gridW - (columns - 1) * GRID_GAP) / columns;
        float maxCardWidth = Math.max(48.0F,
                (gridH - CAPTION_H - CARD_LABEL_H - 4.0F) / 0.72F);
        float cardW = Math.max(40.0F,
                Math.min(CARD_MAX_WIDTH, Math.min(widthPerColumn, maxCardWidth)));
        float tileH = Math.round(cardW * 0.72F);
        return new Grid(columns, cardW, tileH, tileH + CARD_LABEL_H);
    }

    /** Height of one section for a given count of cards: caption + rows + gap. */
    private static float measureSection(int count, Grid grid) {
        if (count == 0) {
            return CAPTION_H + 44.0F + SECTION_GAP;
        }
        int rows = (count + grid.columns - 1) / grid.columns;
        return CAPTION_H + rows * grid.cardH + (rows - 1) * ROW_GAP + SECTION_GAP;
    }

    /** Draws one section and returns where the next one starts. */
    private float drawSection(NanoVGManager nvg, List<Entry> section, Grid grid, float x,
                              float gridW, float y, float clipTop, float clipH,
                              int mouseX, int mouseY) {
        String family = section.isEmpty() ? inventory.category() : section.get(0).family;
        String counter = String.format(section.size() == 1
                ? TranslateText.WARDROBE_ITEM.getText() : TranslateText.WARDROBE_ITEMS.getText(),
                section.size());
        text(nvg, familyLabel(family), x + 2.0F, y + 8.0F, argb(0xB3FFFFFF), SMALL_SIZE,
                Fonts.MEDIUM);
        text(nvg, counter, x + gridW - 12.0F
                        - nvg.getTextWidth(counter, SMALL_SIZE, Fonts.REGULAR),
                y + 8.0F, argb(0x59FFFFFF), SMALL_SIZE, Fonts.REGULAR);
        y += CAPTION_H;

        if (section.isEmpty()) {
            iconCentered(nvg, ICON_CHECKROOM, x + gridW / 2.0F, y + 12.0F, ICON_LG_SIZE,
                    argb(0x40FFFFFF));
            textCentered(nvg, "Nothing here yet", x + gridW / 2.0F, y + 30.0F,
                    argb(0x99FFFFFF), BODY_SIZE, Fonts.REGULAR);
            return y + 44.0F + SECTION_GAP;
        }

        int columns = grid.columns;
        float rowWidth = columns * grid.cardW + (columns - 1) * GRID_GAP;
        float startX = x + Math.max(0.0F, (gridW - rowWidth) / 2.0F);
        float visibleTop = clipTop - scrollValue - grid.cardH;
        float visibleBottom = clipTop + clipH - scrollValue + grid.cardH;
        int index = 0;
        for (Entry entry : section) {
            float cx = startX + (index % columns) * (grid.cardW + GRID_GAP);
            float cy = y + (index / columns) * (grid.cardH + ROW_GAP);
            if (cy >= visibleTop && cy <= visibleBottom) {
                drawEntry(nvg, entry, grid, cx, cy, x, gridW, clipTop, clipH, mouseX, mouseY);
            }
            index++;
        }
        int rows = (section.size() + columns - 1) / columns;
        return y + rows * grid.cardH + (rows - 1) * ROW_GAP + SECTION_GAP;
    }

    /** One inventory card: tile on top, name and description under it, a check badge when worn. */
    private void drawEntry(NanoVGManager nvg, Entry entry, Grid grid, float cx, float cy,
                           float clipX, float clipW, float clipTop, float clipH,
                           int mouseX, int mouseY) {
        float cardW = grid.cardW;
        float tileH = grid.tileH;
        float screenY = cy + scrollValue;
        /* Cards just outside the scissor are still drawn so they slide in, but the
           clipped part must not take clicks. */
        boolean insideClip = mouseX >= clipX && mouseX < clipX + clipW
                && mouseY >= clipTop && mouseY < clipTop + clipH;
        boolean hover = insideClip && mouseX >= cx && mouseX < cx + cardW
                && mouseY >= screenY && mouseY < screenY + grid.cardH;
        boolean worn = entry.isWorn();
        if (hover) {
            hoveredName = entry.name;
            hoveredDescription = entry.description;
            hits.add(new Hit(new Rect(cx, screenY, cardW, grid.cardH), entry, null));
                   }

        nvg.drawRoundedRect(cx, cy, cardW, tileH, 10.0F, argb(0x0DFFFFFF));
        boolean pictured = false;
        if (entry.image instanceof Badge) {
            float size = Math.min(cardW, tileH) * 0.55F;
            BadgeRenderer.draw(nvg, (Badge) entry.image, cx + (cardW - size) / 2F,
                    cy + (tileH - size) / 2F, size);
            pictured = true;
        } else if (entry.image instanceof File && ((File) entry.image).isFile()) {
            drawImageFitted(nvg, (File) entry.image, cx + 8.0F, cy + 6.0F,
                    cardW - 16.0F, tileH - 12.0F);
            pictured = true;
        } else if (entry.image instanceof ResourceLocation) {
            drawImageFitted(nvg, (ResourceLocation) entry.image, cx + 8.0F, cy + 6.0F,
                    cardW - 16.0F, tileH - 12.0F);
            pictured = true;
        }
        if (!pictured) {
            if (entry.color != 0) {
                drawEffectTile(nvg, entry.family, cx, cy, cardW, tileH,
                        new Color(entry.color), hover);
            } else {
                iconCentered(nvg, ICON_CHECKROOM, cx + cardW / 2.0F, cy + tileH / 2.0F,
                        ICON_LG_SIZE + 3.0F, argb(0x40FFFFFF));
            }
        }
        nvg.drawOutlineRoundedRect(cx, cy, cardW, tileH, 10.0F, worn ? 1.5F : 0.5F,
                worn ? accent() : argb(0x1AFFFFFF));

        if (entry.premium) {
            float premiumWidth = nvg.getTextWidth(TranslateText.WARDROBE_PREMIUM.getText(),
                    SMALL_SIZE, Fonts.MEDIUM) + 10.0F;
            nvg.drawRoundedRect(cx + 6.0F, cy + 6.0F, premiumWidth, 12.0F, 6.0F,
                    withAlpha(accent(), 220));
            text(nvg, TranslateText.WARDROBE_PREMIUM.getText(), cx + 11.0F, cy + 12.0F,
                    new Color(8, 10, 14), SMALL_SIZE, Fonts.MEDIUM);
        }

        if (worn) {
            float badgeX = cx + cardW - 9.0F;
            float badgeY = cy + 9.0F;
            nvg.drawCircle(badgeX, badgeY, 7.5F, argb(0xE60C0C10));
            nvg.drawCircle(badgeX, badgeY, 7.0F, accent());
            iconCentered(nvg, ICON_CHECK, badgeX, badgeY, 10.0F, WHITE);
        }
        /* A worn card already carries the accent border on its tile; a second
           ring around the whole card (label included) just doubled it. */
        if (isFocused(entry) && !worn) {
            nvg.drawOutlineRoundedRect(cx - 2.0F, cy - 2.0F, cardW + 4.0F, grid.cardH + 4.0F,
                    12.0F, 1.5F, accent());
        }

        Color nameColor = worn ? WHITE : hover ? argb(0xE6FFFFFF) : argb(0xB3FFFFFF);
        textCentered(nvg, fit(nvg, entry.name, BODY_SIZE, Fonts.REGULAR, cardW - 10.0F),
                cx + cardW / 2.0F, cy + tileH + 11.0F, nameColor, BODY_SIZE,
                worn ? Fonts.MEDIUM : Fonts.REGULAR);
        if (!entry.description.isEmpty()) {
            textCentered(nvg, fit(nvg, entry.description, SMALL_SIZE, Fonts.REGULAR,
                    cardW - 10.0F), cx + cardW / 2.0F, cy + tileH + 22.0F,
                    argb(hover ? 0x8CFFFFFF : 0x59FFFFFF), SMALL_SIZE, Fonts.REGULAR);
        }
    }

    /**
     * A tile for a wearable effect. Every family gets its own motif and glyph so
     * the 60-odd effect cards are told apart at a glance instead of all showing
     * the same dot.
     */
    private void drawEffectTile(NanoVGManager nvg, String family, float cx, float cy,
                                float cardW, float tileH, Color color, boolean hover) {
        nvg.drawRoundedRect(cx + 1.0F, cy + 1.0F, cardW - 2.0F, tileH - 2.0F, 9.0F,
                withAlpha(color, hover ? 92 : 64));
        float midX = cx + cardW / 2.0F;
        float midY = cy + tileH / 2.0F;
        float size = Math.min(cardW, tileH);
        int motif = hover ? 175 : 135;

        if (WardrobeItems.TRAIL.equals(family)) {
            for (int i = 0; i < 3; i++) {
                nvg.drawRoundedRect(midX - size * 0.32F + i * size * 0.08F,
                        midY - size * 0.18F + i * size * 0.16F,
                        size * 0.42F - i * size * 0.04F, Math.max(1.5F, size * 0.045F),
                        size * 0.03F, withAlpha(WHITE, motif - i * 28));
            }
        } else if (WardrobeItems.LANDING.equals(family)) {
            nvg.drawArc(midX, midY + size * 0.08F, size * 0.34F, 0.0F, 360.0F,
                    Math.max(1.2F, size * 0.035F), withAlpha(WHITE, motif));
            nvg.drawArc(midX, midY + size * 0.08F, size * 0.20F, 0.0F, 360.0F,
                    Math.max(1.2F, size * 0.035F), withAlpha(WHITE, (int) (motif * 0.55F)));
        } else if (WardrobeItems.AMBIENCE.equals(family)) {
            float[][] sparkles = {{-0.26F, -0.20F}, {0.24F, -0.12F}, {-0.18F, 0.24F}, {0.28F, 0.26F}};
            for (float[] sparkle : sparkles) {
                nvg.drawCircle(midX + size * sparkle[0], midY + size * sparkle[1],
                        Math.max(1.5F, size * 0.035F), withAlpha(WHITE, motif));
            }
        } else if (WardrobeItems.KILL.equals(family)) {
            for (int i = 0; i < 8; i++) {
                float angle = i * 45.0F;
                nvg.drawArc(midX, midY, size * 0.30F, angle, angle + 13.0F,
                        Math.max(1.4F, size * 0.04F), withAlpha(WHITE, motif));
            }
        } else if (WardrobeItems.HIT.equals(family)) {
            float thickness = Math.max(1.6F, size * 0.05F);
            nvg.drawRect(midX - size * 0.26F, midY - thickness / 2.0F, size * 0.52F,
                    thickness, withAlpha(WHITE, motif));
            nvg.drawRect(midX - thickness / 2.0F, midY - size * 0.26F, thickness,
                    size * 0.52F, withAlpha(WHITE, motif));
        } else if (WardrobeItems.PARTICLES.equals(family)) {
            float[][] dots = {{-0.24F, -0.16F}, {0.02F, -0.26F}, {0.26F, -0.06F},
                    {-0.10F, 0.12F}, {0.16F, 0.22F}, {-0.28F, 0.26F}};
            for (float[] dot : dots) {
                nvg.drawCircle(midX + size * dot[0], midY + size * dot[1],
                        Math.max(1.2F, size * 0.028F), withAlpha(WHITE, motif));
            }
        } else if (WardrobeItems.AURA.equals(family)) {
            nvg.drawArc(midX, midY, size * 0.30F, 0.0F, 360.0F,
                    Math.max(1.6F, size * 0.05F), withAlpha(WHITE, motif));
        } else if (WardrobeItems.GLOW.equals(family)) {
            nvg.drawGradientCircle(midX, midY, size * 0.34F,
                    withAlpha(WHITE, (int) (motif * 0.5F)), withAlpha(WHITE, 0));
        } else if (WardrobeItems.SKIES.equals(family)) {
            nvg.drawVerticalGradientRoundedRect(cx + 1.0F, cy + 1.0F, cardW - 2.0F,
                    (tileH - 2.0F) * 0.62F, 9.0F, withAlpha(WHITE, (int) (motif * 0.35F)),
                    withAlpha(WHITE, 0));
        }

        String icon = familyIcon(family);
        if (icon != null) {
            iconCentered(nvg, icon, midX, midY, Math.max(13.0F, tileH * 0.28F),
                    withAlpha(WHITE, hover ? 235 : 200));
        }
    }

    private static String familyIcon(String family) {
        if (WardrobeItems.TRAIL.equals(family)) {
            return MaterialIcons.AIR;
        }
        if (WardrobeItems.LANDING.equals(family)) {
            return MaterialIcons.ARROW_DOWNWARD;
        }
        if (WardrobeItems.AMBIENCE.equals(family)) {
            return MaterialIcons.NIGHTLIGHT;
        }
        if (WardrobeItems.KILL.equals(family)) {
            return MaterialIcons.BOLT;
        }
        if (WardrobeItems.HIT.equals(family)) {
            return MaterialIcons.FLASH_ON;
        }
        if (WardrobeItems.PARTICLES.equals(family)) {
            return MaterialIcons.SCATTER_PLOT;
        }
        if (WardrobeItems.AURA.equals(family)) {
            return MaterialIcons.CIRCLE;
        }
        if (WardrobeItems.GLOW.equals(family)) {
            return MaterialIcons.FLARE;
        }
        if (WardrobeItems.WEAPONS.equals(family)) {
            return MaterialIcons.HARDWARE;
        }
        if (WardrobeItems.SKIES.equals(family)) {
            return MaterialIcons.CLOUD;
        }
        return null;
    }

    /**
     * Draws an image inside the given box without stretching it: it keeps the
     * image's own aspect ratio and centres it, so capes stay wide and skin
     * heads stay square whatever the card proportions are.
     */
    private void drawImageFitted(NanoVGManager nvg, Object image, float x, float y,
                                 float width, float height) {
        int[] size = imageSize(nvg, image);
        float drawWidth = width;
        float drawHeight = height;
        if (size != null && size[0] > 0 && size[1] > 0) {
            float scale = Math.min(width / size[0], height / size[1]);
            drawWidth = size[0] * scale;
            drawHeight = size[1] * scale;
        }
        float drawX = x + (width - drawWidth) / 2.0F;
        float drawY = y + (height - drawHeight) / 2.0F;
        float radius = Math.min(7.0F, Math.min(drawWidth, drawHeight) / 4.0F);
        if (image instanceof File) {
            nvg.drawRoundedImage((File) image, drawX, drawY, drawWidth, drawHeight, radius);
        } else {
            nvg.drawRoundedImage((ResourceLocation) image, drawX, drawY, drawWidth, drawHeight,
                    radius);
        }
    }

    /** Size of a cached NanoVG image, or null when it cannot be loaded. */
    private int[] imageSize(NanoVGManager nvg, Object image) {
        String cacheKey = image instanceof File
                ? ((File) image).getAbsolutePath() : image.toString();
        int[] cached = imageSizeCache.get(cacheKey);
        if (cached != null) {
            return cached[0] > 0 ? cached : null;
        }
        int[] result = loadImageSize(nvg, image);
        imageSizeCache.put(cacheKey, result == null ? new int[0] : result);
        return result;
    }

    private int[] loadImageSize(NanoVGManager nvg, Object image) {
        try {
            mix.client.mixui.management.nanovg.asset.AssetManager assets = nvg.getAssetManager();
            long context = nvg.getContext();
            int handle;
            if (image instanceof File) {
                if (!assets.loadImage(context, (File) image)) {
                    return null;
                }
                handle = assets.getImage((File) image);
            } else {
                if (!assets.loadImage(context, (ResourceLocation) image)) {
                    return null;
                }
                handle = assets.getImage((ResourceLocation) image);
            }
            if (handle == 0) {
                return null;
            }
            int[] w = new int[1];
            int[] h = new int[1];
            NanoVG.nvgImageSize(context, handle, w, h);
            return new int[]{w[0], h[0]};
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---------------------------------------------------------- capture hooks

    /** UiCapture hook: sets the search text without a real keyboard. */
    public void setSearchForTest(String query) {
        inventory.clearSearch();
        if (query != null && !query.isEmpty()) {
            inventory.search().append(query);
            searchFocused = true;
        } else {
            searchFocused = false;
        }
        scrollTarget = 0.0F;
        scrollValue = 0.0F;
    }

    public void selectFamilyForTest(String family) {
        inventory.category(family);
        inventory.clearSearch();
        inventory.wornOnly(false);
        scrollValue = 0F;
    }

    /** Number of entries the active category and search would draw. */
    public int visibleEntryCount() {
        return inventory.visibleEntryCount();
    }

    /** UiCapture hook: moves the keyboard focus to one visible card. */
    public boolean focusForTest(String family, String name) {
        List<Entry> entries = visibleEntries();
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (entry.family.equals(family) && entry.name.equals(name)) {
                focusEntry(entries, i);
                /* The capture reads the frame right after this call, so skip the
                   smooth scroll and show the focused card in place. */
                scrollValue = scrollTarget;
                return true;
            }
        }
        return false;
    }

    /** UiCapture hook: how many effects and the cape are currently worn. */
    public int wornTotalForTest() {
        return inventory.wornTotal();
    }

    /** UiCapture hook: activates one card by family and name, like a real click. */
    public boolean activateEntryForTest(String family, String name) {
        for (Entry entry : allEntries()) {
            if (entry.family.equals(family) && entry.name.equals(name)) {
                try {
                    entry.activate.run();
                    return true;
                } catch (Throwable ignored) {
                    return false;
                }
            }
        }
        return false;
    }

    /** UiCapture hook: drives one card to a known worn state through its own action. */
    public boolean setEntryWornForTest(String family, String name, boolean worn) {
        for (Entry entry : allEntries()) {
            if (entry.family.equals(family) && entry.name.equals(name)) {
                try {
                    /* One activation flips the card, so at most one is needed. */
                    if (entry.isWorn() != worn) {
                        entry.activate.run();
                    }
                    return entry.isWorn() == worn;
                } catch (Throwable ignored) {
                    return false;
                }
            }
        }
        return false;
    }

    /** UiCapture hook: scrolls the grid a fixed amount and snaps to it. */
    public void scrollForTest(int wheel) {
        scrollTarget = Math.max(-scrollMax, Math.min(0.0F, scrollTarget + wheel * SCROLL_STEP));
        scrollValue = scrollTarget;
    }

    /** UiCapture hook: toggles the Worn-only filter without a real click. */
    public void setWornOnlyForTest(boolean worn) {
        inventory.wornOnly(worn);
        scrollTarget = 0.0F;
        scrollValue = 0.0F;
    }

    // ------------------------------------------------------------- keyboard nav

    private static String entryKey(Entry entry) {
        return entry.family + '\u0000' + entry.name;
    }

    private boolean isFocused(Entry entry) {
        return focusKey != null && focusKey.equals(entryKey(entry));
    }

    private Entry focusedEntry() {
        if (focusKey == null) {
            return null;
        }
        for (Entry entry : allEntries()) {
            if (focusKey.equals(entryKey(entry))) {
                return entry;
            }
        }
        return null;
    }

    /** Every entry the scene knows, regardless of the active filter. */
    private List<Entry> allEntries() {
        return inventory.entries();
    }

    private List<Entry> visibleEntries() {
        return inventory.visibleEntries();
    }

    private void moveFocus(int delta) {
        List<Entry> entries = visibleEntries();
        if (entries.isEmpty()) {
            return;
        }
        if (focusKey == null) {
            focusEntry(entries, 0);
            return;
        }
        int current = -1;
        for (int i = 0; i < entries.size(); i++) {
            if (isFocused(entries.get(i))) {
                current = i;
                break;
            }
        }
        if (current < 0) {
            focusEntry(entries, 0);
            return;
        }
        /* Callers pass +-1 for Left/Right and +-columns for Up/Down. */
        focusEntry(entries, current + delta);
    }

    private void focusEntry(List<Entry> entries, int index) {
        if (entries.isEmpty()) {
            focusIndex = -1;
            focusKey = null;
            return;
        }
        focusIndex = Math.max(0, Math.min(entries.size() - 1, index));
        focusKey = entryKey(entries.get(focusIndex));
        scrollFocusIntoView();
    }

    private void scrollFocusIntoView() {
        if (lastGrid == null || focusKey == null) {
            return;
        }
        int index = 0;
        float y = gridTop;
        for (List<Entry> section : inventory.sections()) {
            if (focusIndex >= index && focusIndex < index + section.size()) {
                int local = focusIndex - index;
                float cy = y + CAPTION_H + (local / lastGrid.columns)
                        * (lastGrid.cardH + ROW_GAP);
                float screenY = cy + scrollValue;
                if (screenY < gridTop) {
                    scrollTarget += gridTop - screenY;
                } else if (screenY + lastGrid.cardH > gridTop + gridHeight) {
                    scrollTarget -= screenY + lastGrid.cardH - (gridTop + gridHeight);
                }
                scrollTarget = Math.max(-scrollMax, Math.min(0.0F, scrollTarget));
                return;
            }
            index += section.size();
            y += measureSection(section.size(), lastGrid);
        }
    }

    private boolean activateFocused() {
        Entry entry = focusedEntry();
        if (entry == null) {
            return false;
        }
        try {
            entry.activate.run();
        } catch (Throwable t) {
            String message = "[wardrobe] action failed: " + entry.name + ": " + t.getMessage();
            if (t instanceof Exception) {
                mix.client.mixui.logger.MixLogger.error(message, (Exception) t);
            } else {
                mix.client.mixui.logger.MixLogger.error(message);
            }
        }
        return true;
    }

    // ------------------------------------------------------------ interaction

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return;
        }
        searchFocused = searchRect.contains(mouseX, mouseY);
        if (searchFocused) {
            return;
        }
        if (wornFilterRect.contains(mouseX, mouseY)) {
            inventory.toggleWornOnly();
            scrollTarget = 0.0F;
            scrollValue = 0.0F;
            return;
        }
        if (backButtonRect.contains(mouseX, mouseY)) {
            setCurrentScene(getSceneByClass(MainScene.class));
            return;
        }
        if (slimRect.contains(mouseX, mouseY)) {
            if (legacySkin) {
                Mix.getInstance().getNotificationManager().post("Wardrobe",
                        TranslateText.WARDROBE_SLIM_LEGACY.getText(), NotificationType.ERROR);
            } else {
                slim = true;
            }
            return;
        }
        if (classicRect.contains(mouseX, mouseY)) {
            slim = false;
            return;
        }
        if (rotateRect.contains(mouseX, mouseY)) {
            spin = !spin;
            return;
        }
        if (scrollMax > 1.0F && scrollbarTrackRect.contains(mouseX, mouseY)) {
            /* A click on the thin bar jumps the thumb under the cursor, then the
               same press keeps dragging it. */
            scrollDrag = true;
            scrollDragStartMouseY = mouseY;
            float travel = Math.max(1.0F, scrollbarTrackH - scrollbarThumbH);
            if (!scrollbarThumbRect.contains(mouseX, mouseY)) {
                float t = Math.max(0.0F, Math.min(1.0F,
                        (mouseY - scrollbarTrackY - scrollbarThumbH / 2.0F) / travel));
                scrollTarget = -scrollMax * t;
            }
            scrollDragStartTarget = scrollTarget;
            return;
        }
        /* inventory: rail rows first, then the cards that were hovered this frame */
        for (Hit hit : hits) {
            if (!hit.rect.contains(mouseX, mouseY)) {
                continue;
            }
            if (hit.entry == null) {
                if (!hit.category.equals(inventory.category())) {
                    inventory.category(hit.category);
                    scrollTarget = 0.0F;
                    scrollValue = 0.0F;
                    focusIndex = -1;
                    focusKey = null;
                }
                return;
            }
            focusIndex = -1;
            focusKey = entryKey(hit.entry);
            try {
                hit.entry.activate.run();
            } catch (Throwable t) {
                String message = "[wardrobe] action failed: " + hit.entry.name
                        + ": " + t.getMessage();
                if (t instanceof Exception) {
                    mix.client.mixui.logger.MixLogger.error(message, (Exception) t);
                } else {
                    mix.client.mixui.logger.MixLogger.error(message);
                }
            }
            return;
        }
        if (modelRect.contains(mouseX, mouseY)) {
            dragging = true;
            dragStartX = mouseX;
            dragStartYaw = yaw;
        }
    }

    @Override
    public void mouseDragged(int mouseX, int mouseY, int mouseButton) {
        if (scrollDrag && mouseButton == 0) {
            float travel = Math.max(1.0F, scrollbarTrackH - scrollbarThumbH);
            float target = scrollDragStartTarget - (mouseY - scrollDragStartMouseY)
                    / travel * scrollMax;
            scrollTarget = Math.max(-scrollMax, Math.min(0.0F, target));
            return;
        }
        if (!dragging || mouseButton != 0) {
            return;
        }
        yaw = dragStartYaw + (mouseX - dragStartX) * DRAG_SPEED;
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
        dragging = false;
        scrollDrag = false;
    }

    @Override
    public void mouseScrolled(int wheel) {
        if (!inventoryRect.contains(mouseX, mouseY)) {
            return;
        }
        /* scrollValue runs from -scrollMax (bottom) to 0 (top), so a wheel-up
           must move the target towards 0. */
        scrollTarget = Math.max(-scrollMax, Math.min(0.0F, scrollTarget + wheel * SCROLL_STEP));
    }

    @Override
    public void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (searchFocused || inventory.search().length() > 0) {
                searchFocused = false;
                inventory.clearSearch();
                scrollTarget = 0.0F;
                scrollValue = 0.0F;
                return;
            }
            setCurrentScene(getSceneByClass(MainScene.class));
            return;
        }
        if (keyCode == Keyboard.KEY_BACK && searchFocused) {
            if (inventory.search().length() > 0) {
                inventory.search().setLength(inventory.search().length() - 1);
                resetFocusAfterFilterChange();
            }
            return;
        }
        if (GuiScreen.isCtrlKeyDown() && keyCode == Keyboard.KEY_F) {
            searchFocused = true;
            return;
        }
        if (GuiScreen.isCtrlKeyDown() && keyCode == Keyboard.KEY_V) {
            if (searchFocused) {
                String clip = IOUtils.getStringFromClipboard();
                if (clip != null) {
                    for (int i = 0; i < clip.length() && inventory.search().length() < 24; i++) {
                        char c = clip.charAt(i);
                        if (c >= 32 && c != 127) {
                            inventory.search().append(c);
                        }
                    }
                    resetFocusAfterFilterChange();
                }
            }
            return;
        }
        if (searchFocused && (keyCode == Keyboard.KEY_LEFT || keyCode == Keyboard.KEY_RIGHT)) {
            /* The search box is single-line; arrows there must not jump cards. */
            return;
        }
        if (keyCode == Keyboard.KEY_LEFT) {
            moveFocus(-1);
            return;
        }
        if (keyCode == Keyboard.KEY_RIGHT) {
            moveFocus(1);
            return;
        }
        if (keyCode == Keyboard.KEY_UP) {
            moveFocus(-Math.max(1, lastGrid == null ? 1 : lastGrid.columns));
            return;
        }
        if (keyCode == Keyboard.KEY_DOWN) {
            moveFocus(Math.max(1, lastGrid == null ? 1 : lastGrid.columns));
            return;
        }
        if (keyCode == Keyboard.KEY_HOME) {
            focusEntry(visibleEntries(), 0);
            return;
        }
        if (keyCode == Keyboard.KEY_END) {
            List<Entry> entries = visibleEntries();
            focusEntry(entries, entries.size() - 1);
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER
                || (keyCode == Keyboard.KEY_SPACE && !searchFocused)) {
            if (activateFocused()) {
                return;
            }
        }
        if (typedChar >= 32 && typedChar != 127 && inventory.search().length() < 24) {
            searchFocused = true;
            inventory.search().append(typedChar);
            resetFocusAfterFilterChange();
        }
    }

    private void resetFocusAfterFilterChange() {
        focusIndex = -1;
        focusKey = null;
        scrollTarget = 0.0F;
        scrollValue = 0.0F;
    }

    @Override
    public void onSceneClosed() {
        dragging = false;
        scrollDrag = false;
    }

    // ----------------------------------------------------------------- helpers

    /** Who the preview shows, and which skin file it reads. */
    private void resolveSkin() {
        Account current = Mix.getInstance().getAccountManager().getCurrentAccount();
        account = current;
        String name = current == null ? mc.getSession().getUsername() : current.getName();
        displayName = name == null || name.length() == 0
                ? TranslateText.WARDROBE_PLAYER.getText() : name;
        /* File resolution and texture rebuild stat the skin a few times; once
           per 400 ms is enough for the picker and the upload card to react. */
        long now = System.currentTimeMillis();
        if (now - skinResolvedAt < 400L && skinTexture != null && !inventory.isDirty()) {
            return;
        }
        skinResolvedAt = now;
        skinFile = resolveSkinFile(current, name);
        ensureTexture(skinFile);
        Cape cape = Mix.getInstance().getCapeManager().getCurrentCape();
        capeTexture = cape == null || "None".equals(cape.getName()) ? null : cape.getCape();
    }

    private File resolveSkinFile(Account account, String name) {
        FileManager fileManager = Mix.getInstance().getFileManager();
        File cacheDir = fileManager.getCacheDir();
        File skin = account == null ? null : account.getSkinFile();
        if (!isSkinFile(skin) && name != null) {
            skin = new File(new File(cacheDir, "skin"), name + ".png");
        }
        if (!isSkinFile(skin) && name != null) {
            skin = launcherSkin(name);
        }
        if (!isSkinFile(skin)) {
            skin = defaultSkin();
        }
        return isSkinFile(skin) ? skin : null;
    }

    /**
     * The skin PNG as a GL texture, rebuilt whenever the file changes. Legacy
     * 64x32 skins are wrapped to 64x64 with their right limbs mirrored, which
     * is what the game's skin loader does for them.
     */
    private void ensureTexture(File file) {
        if (file == null) {
            releaseTexture();
            return;
        }
        String key = file.getPath() + "|" + file.length() + "|" + file.lastModified();
        if (key.equals(skinTextureKey) && skinTexture != null) {
            return;
        }
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null) {
                releaseTexture();
                return;
            }
            legacySkin = image.getHeight() < 64;
            /* Capture faces forward; unused/hidden atlas pixels must not require visible color. */
            skinFaceHasColor = false;
            for (int y = 8; y < Math.min(16, image.getHeight()) && !skinFaceHasColor; y++) {
                for (int x = 8; x < Math.min(16, image.getWidth()); x++) {
                    int pixel = image.getRGB(x, y);
                    int red = pixel >> 16 & 255;
                    int green = pixel >> 8 & 255;
                    int blue = pixel & 255;
                    if ((pixel >>> 24) > 127
                            && Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue)) > 24) {
                        skinFaceHasColor = true;
                        break;
                    }
                }
            }
            BufferedImage wrapped = modernize(image);
            DynamicTexture texture = new DynamicTexture(wrapped);
            GlStateManager.bindTexture(texture.getGlTextureId());
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                    GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER,
                    GL11.GL_NEAREST);
            ResourceLocation location = mc.getTextureManager().getDynamicTextureLocation(
                    "mixclient_wardrobe_" + Integer.toHexString(key.hashCode()), texture);
            releaseTexture();
            skinTexture = location;
            skinTextureKey = key;
            previewReady = false;
            previewProbeCount = 0;
        } catch (Throwable ignored) {
            releaseTexture();
        } finally {
            GlStateManager.bindTexture(0);
        }
    }

    private void releaseTexture() {
        if (skinTexture != null) {
            try {
                mc.getTextureManager().deleteTexture(skinTexture);
            } catch (Throwable ignored) {
            }
            skinTexture = null;
        }
        skinTextureKey = null;
    }

    /** Legacy 64x32 skins -> the 64x64 layout, mirroring the right limbs. */
    private static BufferedImage modernize(BufferedImage source) {
        if (source.getHeight() >= 64) {
            return source;
        }
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = out.createGraphics();
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        mirrorLimb(source, out, 0, 16, 16, 48);    /* right leg -> left leg */
        mirrorLimb(source, out, 40, 16, 32, 48);   /* right arm -> left arm */
        return out;
    }

    /**
     * Mirrors one 16x16 limb unwrap. A mirrored box swaps its left and right
     * sides, and every face is flipped horizontally.
     */
    private static void mirrorLimb(BufferedImage source, BufferedImage target,
                                   int sourceX, int sourceY, int targetX, int targetY) {
        copyFlipped(source, target, sourceX, sourceY + 4, 4, 12, targetX + 8, targetY + 4);
        copyFlipped(source, target, sourceX + 4, sourceY + 4, 4, 12, targetX + 4, targetY + 4);
        copyFlipped(source, target, sourceX + 8, sourceY + 4, 4, 12, targetX, targetY + 4);
        copyFlipped(source, target, sourceX + 12, sourceY + 4, 4, 12, targetX + 12, targetY + 4);
        copyFlipped(source, target, sourceX + 4, sourceY, 4, 4, targetX + 4, targetY);
        copyFlipped(source, target, sourceX + 8, sourceY, 4, 4, targetX + 8, targetY);
    }

    private static void copyFlipped(BufferedImage source, BufferedImage target,
                                    int sourceX, int sourceY, int width, int height,
                                    int targetX, int targetY) {
        for (int y = 0; y < height; y++) {
            int sourceRow = sourceY + y;
            if (sourceRow < 0 || sourceRow >= source.getHeight()) {
                continue;
            }
            for (int x = 0; x < width; x++) {
                int sourceColumn = sourceX + x;
                if (sourceColumn < 0 || sourceColumn >= source.getWidth()) {
                    continue;
                }
                target.setRGB(targetX + width - 1 - x, targetY + y,
                        source.getRGB(sourceColumn, sourceRow));
            }
        }
    }

    private static boolean isSkinFile(File file) {
        return file != null && file.isFile() && file.length() > 0;
    }

    private static File launcherSkin(String name) {
        String override = System.getenv("MIXCLIENT_DATA_HOME");
        File root;
        String launcherData = System.getenv("MIXCLIENT_LAUNCHER_DATA");
        if (launcherData != null && !launcherData.isEmpty()) root = new File(launcherData);
        else if (override != null && !override.isEmpty()) root = new File(override, "launcher");
        else if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux")) {
            String xdg = System.getenv("XDG_CONFIG_HOME");
            if (xdg == null || xdg.isEmpty()) xdg = new File(System.getProperty("user.home"), ".config").getAbsolutePath();
            root = new File(xdg, "mixclient-launcher");
        } else {
            String appData = System.getenv("APPDATA");
            if (appData == null || appData.isEmpty()) return null;
            root = new File(appData, "mixclient-launcher");
        }
        File file = new File(root, "skin-cache/"
                + name.toLowerCase(Locale.ROOT) + ".png");
        return isSkinFile(file) ? file : null;
    }

    /** 1.8's own steve texture as a file, so the preview always has all 32 skin rows. */
    private File defaultSkin() {
        File cached = cachedDefaultSkin;
        if (isSkinFile(cached)) {
            return cached;
        }
        try {
            File dir = new File(Mix.getInstance().getFileManager().getCacheDir(), "wardrobe");
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                return null;
            }
            File out = new File(dir, "default-steve.png");
            if (!isSkinFile(out)) {
                InputStream stream = mc.getResourceManager()
                        .getResource(new ResourceLocation("textures/entity/steve.png"))
                        .getInputStream();
                try {
                    BufferedImage image = ImageIO.read(stream);
                    if (image == null) {
                        return null;
                    }
                    ImageIO.write(image, "png", out);
                } finally {
                    stream.close();
                }
            }
            if (isSkinFile(out)) {
                cachedDefaultSkin = out;
                return out;
            }
        } catch (Throwable ignored) {
        }
        return null;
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
        NVGPaint paint = NVGPaint.calloc();
        org.lwjgl.nanovg.NVGColor centre = org.lwjgl.nanovg.NVGColor.calloc();
        org.lwjgl.nanovg.NVGColor edge = org.lwjgl.nanovg.NVGColor.calloc();
        try {
            NanoVG.nvgRGBA((byte) color.getRed(), (byte) color.getGreen(),
                    (byte) color.getBlue(), (byte) color.getAlpha(), centre);
            NanoVG.nvgRGBA((byte) color.getRed(), (byte) color.getGreen(),
                    (byte) color.getBlue(), (byte) 0, edge);
            NanoVG.nvgBeginPath(context);
            NanoVG.nvgRoundedRect(context, centerX - outer, centerY - outer, outer * 2.0F,
                    outer * 2.0F, outer);
            NanoVG.nvgFillPaint(context, NanoVG.nvgRadialGradient(context, centerX, centerY,
                    inner, outer, centre, edge, paint));
            NanoVG.nvgFill(context);
        } finally {
            paint.free();
            centre.free();
            edge.free();
        }
    }

    private static void logModelFailure(Throwable t) {
        String key = t.getClass().getName() + ": " + t.getMessage();
        if (!key.equals(lastModelFailure)) {
            lastModelFailure = key;
            if (t instanceof Exception) {
                mix.client.mixui.logger.MixLogger.error("[wardrobe] model draw failed: " + key,
                        (Exception) t);
            } else {
                mix.client.mixui.logger.MixLogger.error("[wardrobe] model draw failed: " + key);
            }
        }
    }

    private static String lastModelFailure;

    /**
     * One-shot GL probe written the first time the model is drawn, so a silent
     * black preview can be diagnosed from the game log.
     */
    private void logModelProbe(float unit, float height, Rect rect) {
        if (modelProbed) {
            return;
        }
        modelProbed = true;
        try {
            mix.client.mixui.logger.MixLogger.info("[wardrobe] model probe: unit=" + unit
                    + " height=" + height + " rect=" + rect.w + "x" + rect.h
                    + " depth=" + GL11.glGetInteger(GL11.GL_DEPTH_TEST)
                    + " depthMask=" + GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK)
                    + " scissor=" + GL11.glGetInteger(GL11.GL_SCISSOR_TEST)
                    + " tex=" + GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)
                    + " matrixMode=" + GL11.glGetInteger(GL11.GL_MATRIX_MODE)
                    + " viewport=" + GL11.glGetInteger(GL11.GL_VIEWPORT)
                    + " fbo=" + GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING)
                    + " glError=" + GL11.glGetError());
        } catch (Throwable ignored) {
        }
    }

    private boolean modelProbed;

    /* Logs the depth state before the clear once per session, always on (even
       without UiCapture) so a real launcher session with Forge and external
       mods leaves evidence in latest.log if the preview still reads hollow. */
    /* A healthy-looking GL state can still hide a broken depth buffer
       (e.g. an FBO without a depth attachment, or a depth-clear masked by
       something GlStateManager cannot see). After the clear the scissor
       centre must read exactly 1.0; anything else proves the depth buffer
       is unusable and that every fragment draws in submission order -
       which is what makes the model look see-through. Logged periodically,
       always on, so a real launcher session leaves hard evidence. */
    private void verifyDepthBufferClear() {
        if (drawSkinModelCount++ > 2) {
            return;
        }
        float depth = readDepthPixel(scissorCentreX, scissorCentreY);
        if (depth < 0.99F) {
            mix.client.mixui.logger.MixLogger.warn("[wardrobe] depth clear check failed: depth=" + depth
                    + " at=" + scissorCentreX + "," + scissorCentreY
                    + " fbo=" + GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING)
                    + " draw#=" + drawSkinModelCount);
        }
    }

    private float readDepthPixel(int x, int y) {
        java.nio.FloatBuffer buffer = BufferUtils.createFloatBuffer(1);
        GL11.glReadPixels(x, y, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, buffer);
        return buffer.get(0);
    }

    private int scissorCentreX;
    private int scissorCentreY;
    private int scissorWidth;
    private int scissorHeight;
    private int drawSkinModelCount;

    /* Complement of the clear check: the scissor centre sits on the torso, so
       after the model the depth there must be well below 1.0. Still 1.0 means
       the model never wrote depth (depthMask got disabled under us, or the
       bound FBO lost its depth attachment) and every fragment paints in
       submission order - exactly the see-through and cape-over-body look. */
    private void verifyDepthAfterModel() {
        if (drawSkinModelCount != 2) {
            return;
        }
        float depth = readDepthPixel(scissorCentreX, scissorCentreY);
        float capeDepth = readDepthPixel(scissorCentreX - scissorWidth / 16,
                scissorCentreY - scissorHeight / 10);
        float bgDepth = readDepthPixel(scissorCentreX + scissorWidth / 2 - 3,
                scissorCentreY + scissorHeight / 2 - 3);
        java.nio.FloatBuffer projection = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, projection);
        mix.client.mixui.logger.MixLogger.info("[wardrobe] depth after model: center=" + depth
                + " capeArea=" + capeDepth + " background=" + bgDepth
                + " proj[10,14,11,15]=" + projection.get(10) + "," + projection.get(14)
                + "," + projection.get(11) + "," + projection.get(15)
                + " mask=" + GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK)
                + " fbo=" + GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING)
                + " glError=" + GL11.glGetError());
    }

    /** Puts back the depth range an external mod had before the preview. */
    private void restoreDepthRange() {
        if (depthRangeState != null && depthRangeState.capacity() >= 2) {
            GL11.glDepthRange(depthRangeState.get(0), depthRangeState.get(1));
        }
    }

    private void logModelDepthProbe() {
        if (depthProbeLogged) {
            return;
        }
        depthProbeLogged = true;
        try {
            mix.client.mixui.logger.MixLogger.info("[wardrobe] depth state:"
                    + " savedRange=[" + (depthRangeState == null ? "na" : depthRangeState.get(0) + "," + depthRangeState.get(1)) + "]"
                    + " depthBits=" + GL11.glGetInteger(GL11.GL_DEPTH_BITS)
                    + " range=" + GL11.glGetFloat(GL11.GL_DEPTH_RANGE)
                    + " polyOffset=" + GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL)
                    + " fbo=" + GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING)
                    + " viewport=" + GL11.glGetInteger(GL11.GL_VIEWPORT)
                    + " glError=" + GL11.glGetError());
        } catch (Throwable ignored) {
        }
    }

    private boolean depthProbeLogged;
    private FloatBuffer depthRangeState;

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

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static float staggerAlpha(float alpha, float index) {
        return clamp(alpha * 1.7F - index * 0.07F);
    }

    private static final class PreviewEntity extends Entity {
        private PreviewEntity() {
            super(null);
        }

        @Override
        protected void entityInit() {
        }

        @Override
        protected void readEntityFromNBT(NBTTagCompound tag) {
        }

        @Override
        protected void writeEntityToNBT(NBTTagCompound tag) {
        }
    }

    /** Card geometry for the current grid width and height. */
    private static final class Grid {
        private final int columns;
        private final float cardW;
        private final float tileH;
        private final float cardH;

        private Grid(int columns, float cardW, float tileH, float cardH) {
            this.columns = columns;
            this.cardW = cardW;
            this.tileH = tileH;
            this.cardH = cardH;
        }
    }

    /** Something drawn last frame that a click can land on: a rail row or a card. */
    private static final class Hit {
        private final Rect rect;
        private final Entry entry;
        private final String category;

        private Hit(Rect rect, Entry entry, String category) {
            this.rect = rect;
            this.entry = entry;
            this.category = category;
        }
    }

    /** One thing the wardrobe can list: a skin, a cape or an effect style. */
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
}
