package mix.client.mixui.gui;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.cape.CapeManager;
import mix.client.mixui.management.cape.impl.Cape;
import mix.client.mixui.management.cape.impl.CustomCape;
import mix.client.mixui.management.cape.impl.NormalCape;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.impl.WaveyCapesMod;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager;
import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Cosmetic;
import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Slot;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.mouse.Scroll;
import mix.client.mixui.visuals.furiah.core.FuriahLivePreviewStage;
import mix.client.mixui.visuals.furiah.module.misc.skins.SkinHooks;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;

/**
 * In-game Wardrobe screen (pure player cosmetics — no Furiah visuals):
 * Left side  = Wardrobe Inventory (Capes, Wings, Hats, Halos, Bandanas).
 * Right side = Live 3D Skin + Equipped Cape & 3D Cosmetics Preview (360° orbit).
 */
public class GuiWardrobe extends GuiScreen {

    private static final String CAT_ALL = "All";
    private static final String CAT_EQUIPPED = "Equipped";
    private static final String CAT_CAPES = "Capes";

    private static final int STAGE_TEX_W = 460;
    private static final int STAGE_TEX_H = 620;

    private final GuiScreen parent;
    private final Scroll scroll = new Scroll();
    private final List<String> categories = new ArrayList<String>();
    private final List<Entry> entries = new ArrayList<Entry>();

    private String selectedCategory = CAT_ALL;
    private int wardrobeTexId = -1;

    private float orbitYaw = -24.0F;
    private float orbitPitch = 8.0F;
    private boolean slimModel;
    private boolean walkPose = true;
    private boolean autoSpin = true;
    private boolean draggingStage;
    private int lastDragX, lastDragY;
    private long lastFrameNanos;

    // Layout rects
    private float shellX, shellY, shellW, shellH;
    private float closeX, closeY, closeS;
    private float themeX, themeY, themeS;
    private float invX, invY, invW, invH;
    private float gridTop, gridBottom;
    private float stageX, stageY, stageW, stageH;
    private float btnSlimX, btnSlimY, btnSlimW, btnSlimH;
    private float btnWalkX, btnWalkY, btnWalkW, btnWalkH;
    private float btnSpinX, btnSpinY, btnSpinW, btnSpinH;

    private final List<CatChip> catChips = new ArrayList<CatChip>();

    public GuiWardrobe(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        this.slimModel = SkinHooks.ownSlim();
        this.lastFrameNanos = System.nanoTime();
        this.categories.clear();
        this.categories.add(CAT_ALL);
        this.categories.add(CAT_EQUIPPED);
        this.categories.add(CAT_CAPES);
        for (Slot slot : Slot.values()) {
            this.categories.add(slot.getLabel());
        }
        rebuildEntries();
    }

    private void rebuildEntries() {
        entries.clear();
        WardrobeCosmeticManager wm = WardrobeCosmeticManager.getInstance();

        // 3D Wearable Cosmetics (Wings, Hats, Halos, Bandanas)
        for (Slot slot : Slot.values()) {
            if (CAT_ALL.equals(selectedCategory)
                    || CAT_EQUIPPED.equals(selectedCategory)
                    || slot.getLabel().equals(selectedCategory)) {
                for (Cosmetic c : wm.getBySlot(slot)) {
                    if (CAT_EQUIPPED.equals(selectedCategory) && !wm.isEquipped(c)) {
                        continue;
                    }
                    entries.add(Entry.ofCosmetic(c));
                }
            }
        }

        // Capes
        CapeManager cm = Mix.getInstance().getCapeManager();
        if (cm != null && (CAT_ALL.equals(selectedCategory)
                || CAT_CAPES.equals(selectedCategory)
                || CAT_EQUIPPED.equals(selectedCategory))) {
            Cape current = cm.getCurrentCape();
            for (Cape cape : cm.getCapes()) {
                if (cape == null || "None".equalsIgnoreCase(cape.getName())) {
                    continue;
                }
                boolean worn = cape.equals(current);
                if (CAT_EQUIPPED.equals(selectedCategory) && !worn) {
                    continue;
                }
                entries.add(Entry.ofCape(cape));
            }
        }
        scroll.resetAll();
    }

    private ResourceLocation activeCapeLocation() {
        CapeManager cm = Mix.getInstance().getCapeManager();
        if (cm == null) {
            return null;
        }
        Cape current = cm.getCurrentCape();
        if (current == null || "None".equalsIgnoreCase(current.getName())) {
            return null;
        }
        return current.getCape();
    }

    private String activeCapeName() {
        CapeManager cm = Mix.getInstance().getCapeManager();
        if (cm == null || cm.getCurrentCape() == null) {
            return "None";
        }
        return cm.getCurrentCape().getName();
    }

    private int totalEquippedCount() {
        int count = WardrobeCosmeticManager.getInstance().getEquippedCount();
        if (activeCapeLocation() != null) {
            count++;
        }
        return count;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.min(0.1F, (float) (now - lastFrameNanos) / 1.0E9F);
        lastFrameNanos = now;

        if (draggingStage) {
            if (Mouse.isButtonDown(0)) {
                int dx = mouseX - lastDragX;
                int dy = mouseY - lastDragY;
                if (dx != 0 || dy != 0) {
                    orbitYaw += dx * 0.75F;
                    orbitPitch = Math.max(-35.0F, Math.min(45.0F, orbitPitch + dy * 0.55F));
                    lastDragX = mouseX;
                    lastDragY = mouseY;
                }
            } else {
                draggingStage = false;
            }
        } else if (autoSpin) {
            orbitYaw = (orbitYaw + dt * 26.0F) % 360.0F;
        }

        // Render live 3D skin + cape + equipped 3D cosmetics & progressive 3D card thumbnails BEFORE NanoVG frame begins
        wardrobeTexId = FuriahLivePreviewStage.renderWardrobeSkin(
                STAGE_TEX_W, STAGE_TEX_H, orbitYaw, orbitPitch, slimModel, walkPose, activeCapeLocation());
        FuriahLivePreviewStage.renderWardrobeCardAtlas();

        this.drawDefaultBackground();

        Mix instance = Mix.getInstance();
        NanoVGManager nvg = instance.getNanoVGManager();
        AccentColor accent = instance.getColorManager().getCurrentColor();
        ScaledResolution sr = new ScaledResolution(mc);

        shellW = Math.min(820.0F, sr.getScaledWidth() - 36.0F);
        shellH = Math.min(480.0F, sr.getScaledHeight() - 36.0F);
        shellX = (sr.getScaledWidth() - shellW) / 2.0F;
        shellY = (sr.getScaledHeight() - shellH) / 2.0F;

        nvg.setupAndDraw(() -> drawNanoVG(nvg, accent, mouseX, mouseY));
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawNanoVG(NanoVGManager nvg, AccentColor accent, int mouseX, int mouseY) {
        nvg.drawRoundedRect(shellX, shellY, shellW, shellH, 14.0F, ModMenuTheme.surface());
        nvg.drawOutlineRoundedRect(shellX, shellY, shellW, shellH, 14.0F, 1.0F, ModMenuTheme.outline());

        // Header bar
        float headerH = 48.0F;
        float headerMidY = shellY + headerH / 2.0F;
        MixLogo.draw(nvg, shellX + 26.0F, headerMidY, 20.0F, 1.0F);
        nvg.drawTextMid("Wardrobe", shellX + 44.0F, headerMidY, ModMenuTheme.onSurface(), 15.0F, Fonts.DEMIBOLD);

        String badge = totalEquippedCount() + " equipped";
        float badgeW = nvg.getTextWidth(badge, 8.5F, Fonts.MEDIUM) + 16.0F;
        float badgeX = shellX + 128.0F;
        nvg.drawRoundedRect(badgeX, headerMidY - 9.0F, badgeW, 18.0F, 9.0F, ModMenuTheme.surfaceContainer());
        nvg.drawCenteredTextMid(badge, badgeX + badgeW / 2.0F, headerMidY, ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.MEDIUM);

        closeS = 26.0F;
        closeX = shellX + shellW - 14.0F - closeS;
        closeY = headerMidY - closeS / 2.0F;
        boolean closeHov = MouseUtils.isInside(mouseX, mouseY, closeX, closeY, closeS, closeS);
        nvg.drawRoundedRect(closeX, closeY, closeS, closeS, 7.0F,
                closeHov ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainer());
        nvg.drawCenteredTextMid(Icon.X, closeX + closeS / 2.0F, closeY + closeS / 2.0F,
                ModMenuTheme.onSurface(), 10.0F, Fonts.ICON);

        themeS = 26.0F;
        themeX = closeX - 8.0F - themeS;
        themeY = closeY;
        boolean themeHov = MouseUtils.isInside(mouseX, mouseY, themeX, themeY, themeS, themeS);
        nvg.drawRoundedRect(themeX, themeY, themeS, themeS, 7.0F,
                themeHov ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainer());
        nvg.drawCenteredTextMid(ModMenuTheme.isSilentLight() ? "L" : "D",
                themeX + themeS / 2.0F, themeY + themeS / 2.0F, ModMenuTheme.onSurface(), 10.0F, Fonts.DEMIBOLD);

        nvg.drawRect(shellX, shellY + headerH, shellW, 1.0F, ModMenuTheme.outlineVariant());

        // Split layout: Left = Wardrobe Inventory (~64%), Right = 3D Skin Preview (~36%)
        float bodyY = shellY + headerH + 12.0F;
        float bodyH = shellH - headerH - 24.0F;
        float rightW = Math.max(210.0F, Math.min(280.0F, shellW * 0.34F));
        float gap = 12.0F;

        invX = shellX + 14.0F;
        invY = bodyY;
        invW = shellW - 28.0F - rightW - gap;
        invH = bodyH;

        float rightX = invX + invW + gap;
        drawInventoryPanel(nvg, accent, mouseX, mouseY);
        drawSkinPreviewPanel(nvg, rightX, bodyY, rightW, bodyH, mouseX, mouseY);
    }

    private void drawInventoryPanel(NanoVGManager nvg, AccentColor accent, int mouseX, int mouseY) {
        catChips.clear();
        float cx = invX;
        float cy = invY;
        float chipH = 22.0F;
        for (String cat : categories) {
            float cw = nvg.getTextWidth(cat, 8.5F, Fonts.MEDIUM) + 20.0F;
            if (cx > invX && cx + cw > invX + invW) {
                cx = invX;
                cy += chipH + 5.0F;
            }
            boolean sel = cat.equals(selectedCategory);
            boolean hov = MouseUtils.isInside(mouseX, mouseY, cx, cy, cw, chipH);
            nvg.drawRoundedRect(cx, cy, cw, chipH, 11.0F,
                    sel ? ModMenuTheme.primaryContainer()
                            : (hov ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainer()));
            if (sel) {
                nvg.drawOutlineRoundedRect(cx, cy, cw, chipH, 11.0F, 1.0F, ModMenuTheme.primary());
            }
            nvg.drawCenteredTextMid(cat, cx + cw / 2.0F, cy + chipH / 2.0F,
                    sel ? ModMenuTheme.onPrimaryContainer() : ModMenuTheme.onSurfaceVariant(),
                    8.5F, Fonts.MEDIUM);
            catChips.add(new CatChip(cat, cx, cy, cw, chipH));
            cx += cw + 5.0F;
        }

        gridTop = cy + chipH + 10.0F;
        gridBottom = invY + invH;
        float gridH = Math.max(0.0F, gridBottom - gridTop);

        int cols = Math.max(3, Math.min(4, (int) ((invW + 8.0F) / 118.0F)));
        float cardGap = 8.0F;
        float cardW = (invW - cardGap * (cols - 1)) / cols;
        float cardH = cardW * 1.15F + 24.0F;
        int rows = (entries.size() + cols - 1) / cols;
        float contentH = rows == 0 ? 0.0F : rows * (cardH + cardGap) - cardGap;

        scroll.setMaxScroll(Math.max(0.0F, contentH - gridH));
        if (MouseUtils.isInside(mouseX, mouseY, invX, gridTop, invW, gridH)) {
            scroll.onScroll();
        }
        scroll.onAnimation();

        nvg.save();
        nvg.intersectScissor(invX - 1.0F, gridTop, invW + 2.0F, gridH);

        if (entries.isEmpty()) {
            nvg.drawCenteredTextMid("No cosmetics equipped yet",
                    invX + invW / 2.0F, gridTop + gridH / 2.0F,
                    ModMenuTheme.onSurfaceVariant(), 10.0F, Fonts.MEDIUM);
        } else {
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                int col = i % cols;
                int row = i / cols;
                float x = invX + col * (cardW + cardGap);
                float y = gridTop + row * (cardH + cardGap) + scroll.getValue();
                if (y + cardH < gridTop || y > gridBottom) {
                    continue;
                }
                boolean worn = entry.isWorn();
                boolean hov = mouseY >= gridTop && mouseY <= gridBottom
                        && MouseUtils.isInside(mouseX, mouseY, x, y, cardW, cardH);

                nvg.drawRoundedRect(x, y, cardW, cardH, 10.0F,
                        worn ? ModMenuTheme.primaryContainer()
                                : (hov ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainer()));
                if (worn) {
                    nvg.drawGradientOutlineRoundedRect(x, y, cardW, cardH, 10.0F, 1.5F,
                            accent.getColor1(), accent.getColor2());
                } else {
                    nvg.drawOutlineRoundedRect(x, y, cardW, cardH, 10.0F, 0.8F, ModMenuTheme.outlineVariant());
                }

                float thumbX = x + 6.0F;
                float thumbY = y + 6.0F;
                float thumbW = cardW - 12.0F;
                float thumbH = cardH - 34.0F;

                if (entry.cape != null) {
                    nvg.drawRoundedRect(thumbX, thumbY, thumbW, thumbH, 7.0F, new Color(18, 22, 32, 220));
                    float cw = Math.min(thumbW - 16.0F, (thumbH - 12.0F) * (2.0F / 3.0F));
                    float ch = cw * 1.5F;
                    float sx = thumbX + (thumbW - cw) / 2.0F;
                    float sy = thumbY + (thumbH - ch) / 2.0F;
                    if (entry.cape instanceof NormalCape) {
                        nvg.drawRoundedImage(((NormalCape) entry.cape).getSample(), sx, sy, cw, ch, 4.0F);
                    } else if (entry.cape instanceof CustomCape) {
                        nvg.drawRoundedImage(((CustomCape) entry.cape).getSample(), sx, sy, cw, ch, 4.0F);
                    }
                } else {
                    drawCosmeticThumb(nvg, entry.cosmetic, thumbX, thumbY, thumbW, thumbH);
                }

                if (worn) {
                    nvg.drawGradientRoundedRect(x + cardW - 22.0F, y + 10.0F, 14.0F, 14.0F, 7.0F,
                            accent.getColor1(), accent.getColor2());
                    nvg.drawCenteredTextMid(Icon.CHECK, x + cardW - 15.0F, y + 17.0F,
                            ModMenuTheme.onPrimary(), 7.5F, Fonts.ICON);
                }

                nvg.drawCenteredTextMid(nvg.getLimitText(entry.title(), 9.0F, Fonts.MEDIUM, cardW - 10.0F),
                        x + cardW / 2.0F, y + cardH - 13.0F,
                        worn ? ModMenuTheme.onPrimaryContainer() : ModMenuTheme.onSurface(),
                        9.0F, Fonts.MEDIUM);
            }
        }
        nvg.restore();
    }

    private void drawCosmeticThumb(NanoVGManager nvg, Cosmetic c, float x, float y, float w, float h) {
        if (FuriahLivePreviewStage.drawWardrobeCardThumb(nvg, c.ordinal(), x, y, w, h, 7.0F)) {
            return;
        }
        Color c1 = new Color(c.getPrimaryColor() | 0xFF000000, true);
        Color c2 = new Color(c.getSecondaryColor() | 0xFF000000, true);
        Color bgTop = new Color(
                Math.max(18, (c1.getRed() + c2.getRed()) / 8),
                Math.max(22, (c1.getGreen() + c2.getGreen()) / 8),
                Math.max(32, (c1.getBlue() + c2.getBlue()) / 8), 235);
        Color bgBot = new Color(12, 16, 24, 245);
        nvg.drawRoundedRect(x, y, w, h, 7.0F, bgBot);
        nvg.drawVerticalGradientRect(x, y, w, h, bgTop, bgBot);

        float cx = x + w / 2.0F;
        float cy = y + h * 0.44F;
        Slot slot = c.getSlot();
        if (slot == Slot.WINGS) {
            // Pair of stylized wings
            nvg.drawRoundedRect(cx - 26.0F, cy - 12.0F, 22.0F, 11.0F, 5.0F, c1);
            nvg.drawRoundedRect(cx - 22.0F, cy - 2.0F, 18.0F, 9.0F, 4.0F, c2);
            nvg.drawRoundedRect(cx + 4.0F, cy - 12.0F, 22.0F, 11.0F, 5.0F, c1);
            nvg.drawRoundedRect(cx + 4.0F, cy - 2.0F, 18.0F, 9.0F, 4.0F, c2);
            nvg.drawRoundedRect(cx - 3.0F, cy - 9.0F, 6.0F, 16.0F, 3.0F, new Color(240, 244, 252, 220));
        } else if (slot == Slot.HAT) {
            // Hat silhouette (brim + crown + band)
            nvg.drawRoundedRect(cx - 22.0F, cy + 4.0F, 44.0F, 6.0F, 3.0F, c1);
            nvg.drawRoundedRect(cx - 14.0F, cy - 14.0F, 28.0F, 18.0F, 4.0F, c1);
            nvg.drawRoundedRect(cx - 14.0F, cy - 1.0F, 28.0F, 5.0F, 2.0F, c2);
        } else if (slot == Slot.HALO) {
            // Glowing halo ring
            nvg.drawOutlineRoundedRect(cx - 20.0F, cy - 8.0F, 40.0F, 16.0F, 8.0F, 3.5F, c1);
            nvg.drawOutlineRoundedRect(cx - 22.0F, cy - 10.0F, 44.0F, 20.0F, 10.0F, 1.2F,
                    new Color(c2.getRed(), c2.getGreen(), c2.getBlue(), 140));
        } else if (slot == Slot.BACK) {
            // Backpack / katana emblem
            nvg.drawRoundedRect(cx - 14.0F, cy - 14.0F, 28.0F, 28.0F, 6.0F, c1);
            nvg.drawRoundedRect(cx - 10.0F, cy - 4.0F, 20.0F, 6.0F, 3.0F, c2);
            nvg.drawRoundedRect(cx - 4.0F, cy - 18.0F, 8.0F, 6.0F, 2.5F, c2);
        } else if (slot == Slot.FACE) {
            // Headphones / visor / mask emblem
            nvg.drawRoundedRect(cx - 20.0F, cy - 7.0F, 40.0F, 14.0F, 5.0F, c1);
            nvg.drawRoundedRect(cx - 15.0F, cy - 3.0F, 12.0F, 6.0F, 3.0F, c2);
            nvg.drawRoundedRect(cx + 3.0F, cy - 3.0F, 12.0F, 6.0F, 3.0F, c2);
        } else if (slot == Slot.BANDANA) {
            // Headband + twin tails
            nvg.drawRoundedRect(cx - 20.0F, cy - 6.0F, 40.0F, 10.0F, 4.0F, c1);
            nvg.drawRoundedRect(cx + 8.0F, cy + 2.0F, 6.0F, 14.0F, 3.0F, c1);
            nvg.drawRoundedRect(cx + 15.0F, cy + 2.0F, 5.0F, 11.0F, 2.5F, c2);
        } else if (slot == Slot.PET || slot == Slot.MORPH) {
            // Cute pet / morph silhouette (head + eyes)
            nvg.drawRoundedRect(cx - 14.0F, cy - 16.0F, 8.0F, 9.0F, 3.0F, c1);
            nvg.drawRoundedRect(cx + 6.0F, cy - 16.0F, 8.0F, 9.0F, 3.0F, c1);
            nvg.drawRoundedRect(cx - 14.0F, cy - 9.0F, 28.0F, 22.0F, 7.0F, c1);
            nvg.drawRoundedRect(cx - 8.0F, cy - 2.0F, 4.0F, 4.0F, 2.0F, c2);
            nvg.drawRoundedRect(cx + 4.0F, cy - 2.0F, 4.0F, 4.0F, 2.0F, c2);
            nvg.drawRoundedRect(cx - 4.0F, cy + 5.0F, 8.0F, 3.0F, 1.5F, c2);
        }

        nvg.drawCenteredTextMid(slot.getLabel(), cx, y + h - 10.0F,
                new Color(220, 228, 240, 190), 7.5F, Fonts.MEDIUM);
    }

    private void drawSkinPreviewPanel(NanoVGManager nvg,
                                      float x, float y, float w, float h, int mouseX, int mouseY) {
        nvg.drawRoundedRect(x, y, w, h, 12.0F, ModMenuTheme.surfaceContainerLow());
        nvg.drawOutlineRoundedRect(x, y, w, h, 12.0F, 1.0F, ModMenuTheme.outlineVariant());

        float controlsH = 68.0F;
        stageX = x + 8.0F;
        stageY = y + 8.0F;
        stageW = w - 16.0F;
        stageH = Math.max(120.0F, h - controlsH - 16.0F);

        nvg.drawRoundedRect(stageX, stageY, stageW, stageH, 10.0F, new Color(12, 16, 24, 240));
        FuriahLivePreviewStage.drawTexture(nvg, wardrobeTexId, STAGE_TEX_W, STAGE_TEX_H,
                stageX, stageY, stageW, stageH, 10.0F);
        nvg.drawOutlineRoundedRect(stageX, stageY, stageW, stageH, 10.0F, 1.0F, ModMenuTheme.outline());

        nvg.drawRoundedRect(stageX + 8.0F, stageY + 8.0F, 56.0F, 16.0F, 5.0F, new Color(10, 14, 22, 170));
        nvg.drawCenteredTextMid("3D SKIN", stageX + 36.0F, stageY + 16.0F,
                new Color(235, 242, 255), 7.5F, Fonts.DEMIBOLD);
        nvg.drawCenteredTextMid("Drag to rotate", stageX + stageW / 2.0F, stageY + stageH - 10.0F,
                new Color(210, 220, 235, 175), 8.0F, Fonts.REGULAR);

        float infoY = stageY + stageH + 14.0F;
        String user = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        nvg.drawTextMid(nvg.getLimitText(user, 10.5F, Fonts.DEMIBOLD, stageW * 0.55F),
                stageX + 2.0F, infoY, ModMenuTheme.onSurface(), 10.5F, Fonts.DEMIBOLD);
        String capeLabel = "Cape: " + activeCapeName();
        float capeW = nvg.getTextWidth(capeLabel, 8.5F, Fonts.REGULAR);
        nvg.drawTextMid(capeLabel, stageX + stageW - Math.min(capeW, stageW * 0.48F), infoY,
                ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);

        float btnY = infoY + 15.0F;
        float btnH = 24.0F;
        float bGap = 6.0F;
        float btnW = (stageW - bGap * 2.0F) / 3.0F;

        btnSlimX = stageX;
        btnSlimY = btnY;
        btnSlimW = btnW;
        btnSlimH = btnH;

        btnWalkX = stageX + btnW + bGap;
        btnWalkY = btnY;
        btnWalkW = btnW;
        btnWalkH = btnH;

        btnSpinX = stageX + (btnW + bGap) * 2.0F;
        btnSpinY = btnY;
        btnSpinW = btnW;
        btnSpinH = btnH;

        drawControlPill(nvg, btnSlimX, btnSlimY, btnSlimW, btnSlimH,
                slimModel ? "Slim" : "Classic", slimModel, mouseX, mouseY);
        drawControlPill(nvg, btnWalkX, btnWalkY, btnWalkW, btnWalkH,
                walkPose ? "Walk" : "Idle", walkPose, mouseX, mouseY);
        drawControlPill(nvg, btnSpinX, btnSpinY, btnSpinW, btnSpinH,
                autoSpin ? "Spin On" : "Spin Off", autoSpin, mouseX, mouseY);
    }

    private void drawControlPill(NanoVGManager nvg, float x, float y, float w, float h,
                                 String label, boolean active, int mouseX, int mouseY) {
        boolean hov = MouseUtils.isInside(mouseX, mouseY, x, y, w, h);
        nvg.drawRoundedRect(x, y, w, h, 7.0F,
                active ? ModMenuTheme.primaryContainer()
                        : (hov ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainer()));
        nvg.drawOutlineRoundedRect(x, y, w, h, 7.0F, 0.9F,
                active ? ModMenuTheme.primary() : ModMenuTheme.outlineVariant());
        nvg.drawCenteredTextMid(label, x + w / 2.0F, y + h / 2.0F,
                active ? ModMenuTheme.onPrimaryContainer() : ModMenuTheme.onSurface(),
                8.5F, Fonts.MEDIUM);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0) {
            return;
        }
        if (MouseUtils.isInside(mouseX, mouseY, closeX, closeY, closeS, closeS)) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (MouseUtils.isInside(mouseX, mouseY, themeX, themeY, themeS, themeS)) {
            ModMenuTheme.toggleSilentLight();
            return;
        }
        if (MouseUtils.isInside(mouseX, mouseY, stageX, stageY, stageW, stageH)) {
            draggingStage = true;
            autoSpin = false;
            lastDragX = mouseX;
            lastDragY = mouseY;
            return;
        }
        if (MouseUtils.isInside(mouseX, mouseY, btnSlimX, btnSlimY, btnSlimW, btnSlimH)) {
            slimModel = !slimModel;
            return;
        }
        if (MouseUtils.isInside(mouseX, mouseY, btnWalkX, btnWalkY, btnWalkW, btnWalkH)) {
            walkPose = !walkPose;
            return;
        }
        if (MouseUtils.isInside(mouseX, mouseY, btnSpinX, btnSpinY, btnSpinW, btnSpinH)) {
            autoSpin = !autoSpin;
            return;
        }

        for (CatChip chip : catChips) {
            if (MouseUtils.isInside(mouseX, mouseY, chip.x, chip.y, chip.w, chip.h)) {
                if (!chip.name.equals(selectedCategory)) {
                    selectedCategory = chip.name;
                    rebuildEntries();
                }
                return;
            }
        }

        if (mouseY >= gridTop && mouseY <= gridBottom
                && MouseUtils.isInside(mouseX, mouseY, invX, gridTop, invW, gridBottom - gridTop)) {
            int cols = Math.max(3, Math.min(4, (int) ((invW + 8.0F) / 118.0F)));
            float cardGap = 8.0F;
            float cardW = (invW - cardGap * (cols - 1)) / cols;
            float cardH = cardW * 1.15F + 24.0F;
            for (int i = 0; i < entries.size(); i++) {
                int col = i % cols;
                int row = i / cols;
                float x = invX + col * (cardW + cardGap);
                float y = gridTop + row * (cardH + cardGap) + scroll.getValue();
                if (MouseUtils.isInside(mouseX, mouseY, x, y, cardW, cardH)) {
                    entries.get(i).toggle();
                    if (CAT_EQUIPPED.equals(selectedCategory)) {
                        rebuildEntries();
                    }
                    return;
                }
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        draggingStage = false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }

    private static final class CatChip {
        final String name;
        final float x, y, w, h;

        CatChip(String name, float x, float y, float w, float h) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private static final class Entry {
        final Cape cape;
        final Cosmetic cosmetic;

        private Entry(Cape cape, Cosmetic cosmetic) {
            this.cape = cape;
            this.cosmetic = cosmetic;
        }

        static Entry ofCape(Cape cape) {
            return new Entry(cape, null);
        }

        static Entry ofCosmetic(Cosmetic cosmetic) {
            return new Entry(null, cosmetic);
        }

        String title() {
            return cape != null ? cape.getName() : cosmetic.getName();
        }

        boolean isWorn() {
            if (cape != null) {
                CapeManager cm = Mix.getInstance().getCapeManager();
                return cm != null && cape.equals(cm.getCurrentCape());
            }
            return WardrobeCosmeticManager.getInstance().isEquipped(cosmetic);
        }

        void toggle() {
            if (cape != null) {
                CapeManager cm = Mix.getInstance().getCapeManager();
                if (cm == null) {
                    return;
                }
                Cape none = cm.getCapeByName("None");
                boolean currentlyWorn = cape.equals(cm.getCurrentCape());
                cm.setCurrentCape(currentlyWorn && none != null ? none : cape);
                Mod capeMod = WaveyCapesMod.getInstance();
                if (capeMod != null) {
                    capeMod.setToggled(!currentlyWorn);
                }
            } else if (cosmetic != null) {
                WardrobeCosmeticManager.getInstance().toggle(cosmetic);
            }
        }
    }
}
