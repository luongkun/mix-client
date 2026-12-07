package mix.client.ornithe.gui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.Spring;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Grim 1:1 HUD Overlay Editor for Mix Client (Ornithe Fabric):
 * - Sleek Grim charcoal glass surface (#212630) with Blur / Liquid Glass / Solid parity
 * - 4 interactive corner resize handles on the selected widget (drag to resize 50% - 200%, 1% precision)
 * - Floating Grim Widget Size Inspector (Name · live 50%-200% Size slider · Reset)
 * - Floating centered Grim Dock (Global HUD Size - / 100% / + · Reset All · Mod Menu · Done)
 * - Center crosshairs + 8-edge magnetic snapping + mouse-wheel scaling + arrow-key nudging
 */
public class GuiEditHudLite extends GuiScreen {

    private static final int SNAP_RANGE = 5;
    private static final float TOOLBAR_H = 32.0F;
    private static final float TOOLBAR_MARGIN_BOTTOM = 14.0F;
    private static final float HANDLE_R = 4.5F;

    private final GuiScreen returnScreen;
    private final UiRenderer ui = new GlCompatUiRenderer();
    private final MixLite mix = MixLite.get();
    private final Map<MixLite.Module, Float> hoverAnim = new EnumMap<>(MixLite.Module.class);

    private MixLite.Module selected;
    private int offsetX;
    private int offsetY;
    private boolean dragging;
    private boolean resizingCorner;
    private int resizeStartX;
    private int resizeStartY;
    private float resizeStartScale;
    private int resizeCornerIdx; // 0=NW, 1=NE, 2=SW, 3=SE

    private boolean draggingSizeSlider;
    private float inspX, inspY, inspW, inspH;
    private float sliderX, sliderY, sliderW;
    private float inspResetX, inspResetY, inspResetW, inspResetH;

    private boolean snappedCenterX;
    private boolean snappedCenterY;
    private final List<Float> snapLinesX = new ArrayList<>();
    private final List<Float> snapLinesY = new ArrayList<>();
    private final Spring introSpring = new Spring(0.0F, 320.0F, 28.0F);
    private final Spring pillXSpring = new Spring(0.0F, 420.0F, 34.0F);
    private final Spring pillYSpring = new Spring(0.0F, 420.0F, 34.0F);
    private final Spring pillWSpring = new Spring(160.0F, 420.0F, 34.0F);
    private boolean pillInit;
    private long lastFrameNs;

    private float gMinusX, gMinusY, gMinusW, gMinusH;
    private float gPlusX, gPlusY, gPlusW, gPlusH;
    private float resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private float menuBtnX, menuBtnY, menuBtnW, menuBtnH;
    private float doneBtnX, doneBtnY, doneBtnW, doneBtnH;
    private float barX, barY, barW;

    /* Grim 1:1 Right-Click Quick Settings Popover */
    private static final class QuickItem {
        final String label;
        final String value;
        final boolean danger;
        final Runnable action;

        QuickItem(String label, String value, boolean danger, Runnable action) {
            this.label = label;
            this.value = value;
            this.danger = danger;
            this.action = action;
        }
    }

    private MixLite.Module contextMod;
    private float ctxX, ctxY, ctxW, ctxH;
    private final List<QuickItem> ctxItems = new ArrayList<>();

    public GuiEditHudLite(GuiScreen returnScreen) {
        this.returnScreen = returnScreen;
    }

    @Override
    public void initGui() {
        mix.init();
        dragging = false;
        resizingCorner = false;
        draggingSizeSlider = false;
        contextMod = null;
        ctxItems.clear();
        hoverAnim.clear();
        introSpring.snap(0.0F);
        introSpring.target(1.0F);
        pillInit = false;
        lastFrameNs = System.nanoTime();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1.0E9F));
        lastFrameNs = now;

        float intro = Math.max(0.0F, Math.min(1.0F, introSpring.target(1.0F).update()));
        ui.setScissorTransform(0.0F, 0.0F, 1.0F);
        if (UiTheme.inGameShaders() && UiTheme.surfaceStyle() != UiTheme.STYLE_SOLID) {
            ui.captureBackdrop();
        }
        ui.rect(0, 0, width, height, UiTheme.withAlpha(0xFF0A0D14, Math.round(0x46 * intro)));

        boolean overToolbar = hit(mouseX, mouseY, barX, barY, barW, TOOLBAR_H);
        boolean overInspector = selected != null && hit(mouseX, mouseY, inspX, inspY, inspW, inspH);
        boolean overContext = contextMod != null && hit(mouseX, mouseY, ctxX, ctxY, ctxW, ctxH);
        MixLite.Module topHovered = (overToolbar || overInspector || overContext) ? null : widgetAt(mouseX, mouseY);

        /* Mouse wheel scaling on hovered/selected widget (Grim 5% fine step, 50%-200%) */
        int dWheel = Mouse.getDWheel();
        if (dWheel != 0) {
            MixLite.Module target = topHovered != null ? topHovered : selected;
            if (target != null) {
                float curScale = mix.widgetScale(target);
                mix.setWidgetScale(target, curScale + (dWheel > 0 ? 0.05F : -0.05F));
                mix.saveConfig();
            }
        }

        if (draggingSizeSlider && selected != null) {
            updateSizeSlider(mouseX);
        } else if (resizingCorner && selected != null) {
            updateCornerResize(mouseX, mouseY);
        } else if (dragging && selected != null) {
            moveSelection(mouseX, mouseY);
        } else {
            snappedCenterX = false;
            snappedCenterY = false;
            snapLinesX.clear();
            snapLinesY.clear();
        }

        /* 1. Render all active Grim HUD widgets */
        for (MixLite.Module module : MixLite.Module.values()) {
            if (!module.hudWidget || !mix.isEnabled(module)) continue;
            mix.drawWidget(mc, module, module == selected, module == topHovered);
        }

        /* 2. Center crosshairs (resting faint white, accent when snapped) */
        int halfW = width / 2;
        int halfH = height / 2;
        int guideRest = 0x22FFFFFF;
        int guideActive = UiTheme.withAlpha(UiTheme.accent(), 0xD0);
        ui.rect(0, halfH, width, snappedCenterY ? 1.0F : 0.7F, snappedCenterY ? guideActive : guideRest);
        ui.rect(halfW, 0, snappedCenterX ? 1.0F : 0.7F, height, snappedCenterX ? guideActive : guideRest);

        /* 3. Mod-to-mod magnetic snap guide lines */
        for (Float sx : snapLinesX) ui.rect(sx, 0, 1.0F, height, guideActive);
        for (Float sy : snapLinesY) ui.rect(0, sy, width, 1.0F, guideActive);

        /* 4. Grim rounded selection frames + 4 interactive corner resize handles */
        for (MixLite.Module m : MixLite.Module.values()) {
            if (!m.hudWidget || !mix.isEnabled(m)) continue;
            int[] size = mix.measureWidget(mc, m);
            if (size[0] <= 0 || size[1] <= 0) continue;
            int x = clamp(mix.widgetX(m), width, size[0]);
            int y = clamp(mix.widgetY(m), height, size[1]);

            boolean isSel = (m == selected);
            boolean active = (m == topHovered) || isSel;
            float prev = hoverAnim.getOrDefault(m, 0.0F);
            float anim = prev + ((active ? 1.0F : 0.0F) - prev) * Math.min(1.0F, dt * 15.0F);
            hoverAnim.put(m, anim);

            float fx = x - 2.0F;
            float fy = y - 2.0F;
            float fw = size[0] + 4.0F;
            float fh = size[1] + 4.0F;
            float fr = Math.max(5.0F, Math.min(12.0F, 6.0F * mix.effectiveWidgetScale(m)));

            ui.roundedOutline(fx, fy, fw, fh, fr, 0x26FFFFFF);
            if (anim > 0.02F) {
                int fillAlpha = Math.round(anim * ((isSel && (dragging || resizingCorner)) ? 34.0F : 16.0F));
                int outAlpha = Math.round(anim * 235.0F);
                ui.roundedRect(fx, fy, fw, fh, fr, UiTheme.withAlpha(UiTheme.accent(), fillAlpha));
                ui.roundedOutline(fx, fy, fw, fh, fr, UiTheme.withAlpha(UiTheme.accent(), outAlpha));
            }
            if (isSel) {
                drawCornerHandles(fx, fy, fw, fh, mouseX, mouseY);
            }
        }

        /* 5. Grim Floating Widget Size Inspector Pill (live 50%-200% Size slider) */
        MixLite.Module inspMod = selected != null ? selected : topHovered;
        if (inspMod != null) {
            drawWidgetInspector(inspMod, mouseX, mouseY);
        } else {
            pillInit = false;
            inspW = 0;
            inspH = 0;
        }

        /* 6. Grim Floating Centered Bottom Dock (Global HUD Size · Reset All · Mod Menu · Done) */
        drawGrimDock(mouseX, mouseY, intro);

        /* 7. Grim Right-Click Quick Settings Popover (on top of everything) */
        if (contextMod != null) {
            drawQuickSettingsPopover(mouseX, mouseY);
        }
    }

    private void openQuickSettings(MixLite.Module mod, int mx, int my) {
        contextMod = mod;
        selected = mod;
        dragging = false;
        resizingCorner = false;
        draggingSizeSlider = false;
        rebuildContextItems();
        ctxW = 148.0F;
        ctxH = 22.0F + ctxItems.size() * 18.0F + 6.0F;
        ctxX = Math.max(8.0F, Math.min(width - ctxW - 8.0F, mx + 4.0F));
        ctxY = Math.max(8.0F, Math.min(height - ctxH - 52.0F, my + 4.0F));
    }

    private void rebuildContextItems() {
        ctxItems.clear();
        MixLite.Module m = contextMod;
        if (m == null) return;
        if (m == MixLite.Module.MEDIA_PLAYER_HUD) {
            ctxItems.add(new QuickItem("Display Mode", mix.mediaPlayerStyleLabel(), false, mix::cycleMediaPlayerStyle));
            ctxItems.add(new QuickItem("Bars Color", mix.mediaBarsModeLabel(), false, mix::cycleMediaBarsMode));
            ctxItems.add(new QuickItem("Island Time", mix.mediaIslandTime() ? "ON" : "OFF", false, () -> mix.setMediaIslandTime(!mix.mediaIslandTime())));
            ctxItems.add(new QuickItem("Island Ping", mix.mediaIslandPing() ? "ON" : "OFF", false, () -> mix.setMediaIslandPing(!mix.mediaIslandPing())));
            ctxItems.add(new QuickItem("Island Lyrics", mix.mediaIslandLyrics() ? "ON" : "OFF", false, () -> mix.setMediaIslandLyrics(!mix.mediaIslandLyrics())));
            ctxItems.add(new QuickItem("Lyrics Preset", mix.lyricsPresetLabel(), false, mix::cycleLyricsPreset));
            ctxItems.add(new QuickItem("Lyrics Spot", mix.lyricsHudSpotLabel(), false, mix::cycleLyricsHudSpot));
        } else if (m == MixLite.Module.GRIM_INFO_PILL) {
            ctxItems.add(new QuickItem("FPS", mix.infoPillFps() ? "ON" : "OFF", false, () -> mix.setInfoPillFps(!mix.infoPillFps())));
            ctxItems.add(new QuickItem("BPS", mix.infoPillBps() ? "ON" : "OFF", false, () -> mix.setInfoPillBps(!mix.infoPillBps())));
            ctxItems.add(new QuickItem("Ping", mix.infoPillPing() ? "ON" : "OFF", false, () -> mix.setInfoPillPing(!mix.infoPillPing())));
            ctxItems.add(new QuickItem("CPS", mix.infoPillCps() ? "ON" : "OFF", false, () -> mix.setInfoPillCps(!mix.infoPillCps())));
            ctxItems.add(new QuickItem("Coords", mix.infoPillCoords() ? "ON" : "OFF", false, () -> mix.setInfoPillCoords(!mix.infoPillCoords())));
            ctxItems.add(new QuickItem("Server", mix.infoPillServer() ? "ON" : "OFF", false, () -> mix.setInfoPillServer(!mix.infoPillServer())));
        } else if (m == MixLite.Module.TARGET_INFO_HUD) {
            ctxItems.add(new QuickItem("Armor Mode", mix.targetHudArmorLabel(), false, mix::cycleTargetHudArmor));
            ctxItems.add(new QuickItem("Health %", mix.targetHudPercent() ? "ON" : "OFF", false, () -> mix.setTargetHudPercent(!mix.targetHudPercent())));
            ctxItems.add(new QuickItem("3D Preview", mix.targetHudLook() ? "ON" : "OFF", false, () -> mix.setTargetHudLook(!mix.targetHudLook())));
        } else {
            ctxItems.add(new QuickItem("HUD Style", mix.hudStyleLabel(), false, mix::cycleHudStyle));
            ctxItems.add(new QuickItem("Background", mix.hudBackground() ? "ON" : "OFF", false, () -> mix.setHudBackground(!mix.hudBackground())));
        }
        ctxItems.add(new QuickItem("Reset Widget", "100%", false, () -> {
            mix.resetWidget(m);
            mix.saveConfig();
        }));
        ctxItems.add(new QuickItem("Hide Widget", "OFF", true, () -> {
            if (mix.isEnabled(m)) mix.toggle(m);
            mix.saveConfig();
            if (selected == m) selected = null;
            contextMod = null;
        }));
    }

    private void drawQuickSettingsPopover(int mx, int my) {
        rebuildContextItems();
        ctxH = 22.0F + ctxItems.size() * 18.0F + 6.0F;
        ctxX = Math.max(8.0F, Math.min(width - ctxW - 8.0F, ctxX));
        ctxY = Math.max(8.0F, Math.min(height - ctxH - 52.0F, ctxY));

        float rad = 9.0F;
        ui.dropShadow(ctxX, ctxY + 2.0F, ctxW, ctxH, rad, 12.0F, 2.0F, 0x48000000);
        int bgTint = 0xE21C2029;
        if (!(UiTheme.inGameShaders() && UiTheme.surfaceStyle() != UiTheme.STYLE_SOLID
                && ui.frostedGlass(ctxX, ctxY, ctxW, ctxH, rad, 1.0F, 1.06F, 14.0F, bgTint))) {
            ui.roundedRect(ctxX, ctxY, ctxW, ctxH, rad, bgTint);
        }
        ui.roundedOutline3D(ctxX, ctxY, ctxW, ctxH, rad, 0x24FFFFFF, 0x0EFFFFFF);

        /* Header */
        String title = contextMod.label;
        String pct = Math.round(mix.widgetScale(contextMod) * 100.0F) + "%";
        ui.smallText(title, ctxX + 9.0F, ctxY + 6.5F, 0xFFF5F7FB, false);
        ui.smallText(pct, ctxX + ctxW - 9.0F - ui.smallWidth(pct), ctxY + 6.5F, UiTheme.accent(), false);
        ui.rect(ctxX + 8.0F, ctxY + 19.0F, ctxW - 16.0F, 0.7F, 0x18FFFFFF);

        /* Action rows */
        float ry = ctxY + 22.5F;
        for (QuickItem item : ctxItems) {
            boolean hov = hit(mx, my, ctxX + 4.0F, ry, ctxW - 8.0F, 16.5F);
            if (hov) {
                ui.roundedRect(ctxX + 4.0F, ry, ctxW - 8.0F, 16.5F, 5.0F,
                        item.danger ? 0x38FF5E6C : 0x22FFFFFF);
            }
            int lblCol = item.danger ? 0xFFFF7B87 : (hov ? 0xFFFFFFFF : 0xFFD4DBE8);
            int valCol = item.danger ? 0xFFFF7B87
                    : ("ON".equals(item.value) ? UiTheme.accent()
                    : ("OFF".equals(item.value) ? 0xFF7B8599 : 0xFFE6ECF7));
            ui.smallText(item.label, ctxX + 9.0F, ry + 3.5F, lblCol, false);
            ui.smallText(item.value, ctxX + ctxW - 9.0F - ui.smallWidth(item.value), ry + 3.5F, valCol, false);
            ry += 18.0F;
        }
    }

    private void drawCornerHandles(float fx, float fy, float fw, float fh, int mx, int my) {
        float[][] pts = {
                { fx, fy }, { fx + fw, fy },
                { fx, fy + fh }, { fx + fw, fy + fh }
        };
        for (int i = 0; i < 4; i++) {
            float cx = pts[i][0];
            float cy = pts[i][1];
            boolean hov = (resizingCorner && resizeCornerIdx == i)
                    || (Math.abs(mx - cx) <= HANDLE_R + 2.0F && Math.abs(my - cy) <= HANDLE_R + 2.0F);
            float sz = hov ? 7.6F : 6.0F;
            ui.roundedRect(cx - sz * 0.5F, cy - sz * 0.5F, sz, sz, sz * 0.5F, 0xFF212630);
            ui.roundedOutline(cx - sz * 0.5F, cy - sz * 0.5F, sz, sz, sz * 0.5F,
                    hov ? 0xFFFFFFFF : UiTheme.accent());
        }
    }

    private void drawWidgetInspector(MixLite.Module mod, int mx, int my) {
        int[] sz = mix.measureWidget(mc, mod);
        if (sz[0] <= 0 || sz[1] <= 0) return;
        int bx = clamp(mix.widgetX(mod), width, sz[0]);
        int by = clamp(mix.widgetY(mod), height, sz[1]);

        int pct = Math.round(mix.widgetScale(mod) * 100.0F);
        String nameLabel = mod.label;
        String pctLabel = pct + "%";
        boolean interactive = (mod == selected);

        float nameW = ui.smallWidth(nameLabel);
        float pctW = ui.smallWidth(pctLabel);
        float sW = interactive ? 72.0F : 0.0F;
        float resetW = interactive ? 32.0F : 0.0F;
        float targetW = interactive
                ? (10.0F + nameW + 10.0F + sW + 8.0F + pctW + 8.0F + resetW + 8.0F)
                : (10.0F + nameW + 10.0F + pctW + 10.0F);
        float pillH = interactive ? 22.0F : 17.0F;

        float targetX = Math.max(6.0F, Math.min(width - targetW - 6.0F, bx + (sz[0] - targetW) * 0.5F));
        float targetY = by > pillH + 12.0F ? (by - pillH - 8.0F) : (by + sz[1] + 8.0F);
        if (!pillInit) {
            pillXSpring.snap(targetX);
            pillYSpring.snap(targetY);
            pillWSpring.snap(targetW);
            pillInit = true;
        }
        inspX = pillXSpring.target(targetX).update();
        inspY = pillYSpring.target(targetY).update();
        inspW = pillWSpring.target(targetW).update();
        inspH = pillH;

        boolean liquid = UiTheme.surfaceStyle() == UiTheme.STYLE_LIQUID_GLASS;
        ui.dropShadow(inspX, inspY + 1.5F, inspW, inspH, 7.0F, 8.0F, 1.5F, 0x55000000);
        ui.roundedRect(inspX, inspY, inspW, inspH, 7.0F, liquid ? 0xCC212630 : 0xEB212630);
        ui.roundedOutline3D(inspX, inspY, inspW, inspH, 7.0F,
                UiTheme.withAlpha(UiTheme.accent(), 0xB8), 0x26FFFFFF);

        float textY = inspY + (inspH - ui.smallHeight()) * 0.5F;
        ui.smallText(nameLabel, inspX + 10.0F, textY, 0xFFFFFFFF, false);

        if (interactive) {
            sliderX = inspX + 10.0F + nameW + 10.0F;
            sliderW = sW;
            sliderY = inspY + inspH * 0.5F;
            float t = Math.max(0.0F, Math.min(1.0F, (mix.widgetScale(mod) - 0.50F) / 1.50F));
            ui.roundedRect(sliderX, sliderY - 1.75F, sliderW, 3.5F, 1.75F, 0x664A5162);
            ui.roundedHGradient(sliderX, sliderY - 1.75F, Math.max(3.5F, sliderW * t), 3.5F, 1.75F,
                    UiTheme.accent(), UiTheme.accentSecondary());
            float knobX = sliderX + sliderW * t;
            ui.roundedRect(knobX - 3.5F, sliderY - 3.5F, 7.0F, 7.0F, 3.5F, 0xFFFFFFFF);

            float pctX = sliderX + sliderW + 8.0F;
            ui.smallText(pctLabel, pctX, textY, UiTheme.accent(), false);

            inspResetX = pctX + pctW + 8.0F;
            inspResetY = inspY + 3.0F;
            inspResetW = resetW;
            inspResetH = inspH - 6.0F;
            boolean rHov = hit(mx, my, inspResetX, inspResetY, inspResetW, inspResetH);
            ui.roundedRect(inspResetX, inspResetY, inspResetW, inspResetH, 4.5F, rHov ? 0x38FFFFFF : 0x1AFFFFFF);
            ui.smallCentered("100%", inspResetX + inspResetW * 0.5F, inspResetY + (inspResetH - ui.smallHeight()) * 0.5F,
                    rHov ? 0xFFFFFFFF : 0xFFCBD5E1, false);
        } else {
            ui.smallText(pctLabel, inspX + inspW - 10.0F - pctW, textY, UiTheme.accent(), false);
        }
    }

    private void drawGrimDock(int mouseX, int mouseY, float intro) {
        String gTitle = "HUD Size";
        String gVal = Math.round(mix.globalHudScale() * 100.0F) + "%";
        float gTitleW = ui.smallWidth(gTitle);
        float gValW = Math.max(28.0F, ui.smallWidth(gVal));

        gMinusW = 18.0F; gMinusH = 20.0F;
        gPlusW = 18.0F;  gPlusH = 20.0F;
        resetBtnW = 54.0F; resetBtnH = 20.0F;
        menuBtnW = 62.0F;  menuBtnH = 20.0F;
        doneBtnW = 48.0F;  doneBtnH = 20.0F;

        float leftSectionW = 12.0F + gTitleW + 8.0F + gMinusW + 4.0F + gValW + 4.0F + gPlusW + 10.0F;
        float rightSectionW = resetBtnW + 6.0F + menuBtnW + 6.0F + doneBtnW + 8.0F;
        barW = Math.min(width - 12.0F, leftSectionW + 8.0F + rightSectionW);
        barX = (width - barW) * 0.5F;
        barY = height - TOOLBAR_H - TOOLBAR_MARGIN_BOTTOM + (1.0F - intro) * 32.0F;

        float btnY = barY + (TOOLBAR_H - doneBtnH) * 0.5F;
        doneBtnX = barX + barW - doneBtnW - 6.0F; doneBtnY = btnY;
        menuBtnX = doneBtnX - menuBtnW - 6.0F;    menuBtnY = btnY;
        resetBtnX = menuBtnX - resetBtnW - 6.0F;  resetBtnY = btnY;

        gMinusX = barX + 12.0F + gTitleW + 8.0F;  gMinusY = btnY;
        gPlusX = gMinusX + gMinusW + 4.0F + gValW + 4.0F; gPlusY = btnY;

        boolean liquid = UiTheme.surfaceStyle() == UiTheme.STYLE_LIQUID_GLASS;
        ui.dropShadow(barX, barY + 2.0F, barW, TOOLBAR_H, 11.0F, 12.0F, 2.0F, 0x62000000);
        ui.roundedRect(barX, barY, barW, TOOLBAR_H, 11.0F, liquid ? 0xC8212630 : 0xED212630);
        ui.roundedOutline3D(barX, barY, barW, TOOLBAR_H, 11.0F,
                liquid ? 0x66FFFFFF : 0x34FFFFFF, 0x18FFFFFF);

        float textY = barY + (TOOLBAR_H - ui.smallHeight()) * 0.5F;
        ui.smallText(gTitle, barX + 12.0F, textY, 0xFFB8C0D0, false);

        boolean minusHov = hit(mouseX, mouseY, gMinusX, gMinusY, gMinusW, gMinusH);
        boolean plusHov = hit(mouseX, mouseY, gPlusX, gPlusY, gPlusW, gPlusH);
        drawToolbarButton("-", gMinusX, gMinusY, gMinusW, gMinusH, minusHov, false);
        ui.smallCentered(gVal, gMinusX + gMinusW + 4.0F + gValW * 0.5F, textY, UiTheme.accent(), false);
        drawToolbarButton("+", gPlusX, gPlusY, gPlusW, gPlusH, plusHov, false);

        /* Subtle vertical divider */
        ui.rect(resetBtnX - 6.0F, barY + 7.0F, 1.0F, TOOLBAR_H - 14.0F, 0x26FFFFFF);

        drawToolbarButton("Reset All", resetBtnX, resetBtnY, resetBtnW, resetBtnH,
                hit(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH), false);
        drawToolbarButton("Mod Menu", menuBtnX, menuBtnY, menuBtnW, menuBtnH,
                hit(mouseX, mouseY, menuBtnX, menuBtnY, menuBtnW, menuBtnH), false);
        drawToolbarButton("Done", doneBtnX, doneBtnY, doneBtnW, doneBtnH,
                hit(mouseX, mouseY, doneBtnX, doneBtnY, doneBtnW, doneBtnH), true);
    }

    private void drawToolbarButton(String label, float x, float y, float w, float h, boolean hovered, boolean primary) {
        if (primary) {
            ui.roundedHGradient(x, y, w, h, 6.0F,
                    hovered ? UiTheme.blend(UiTheme.accent(), 0xFFFFFFFF, 0.14F) : UiTheme.accent(),
                    hovered ? UiTheme.blend(UiTheme.accentSecondary(), 0xFFFFFFFF, 0.14F) : UiTheme.accentSecondary());
            ui.smallCentered(label, x + w * 0.5F, y + (h - ui.smallHeight()) * 0.5F, UiTheme.onAccent(), false);
        } else {
            ui.roundedRect(x, y, w, h, 6.0F, hovered ? 0x36FFFFFF : 0x1AFFFFFF);
            if (hovered) {
                ui.roundedOutline(x, y, w, h, 6.0F, UiTheme.withAlpha(UiTheme.accent(), 0xA8));
            }
            ui.smallCentered(label, x + w * 0.5F, y + (h - ui.smallHeight()) * 0.5F,
                    hovered ? UiTheme.accent() : 0xFFEFF3FA, false);
        }
    }

    private void updateSizeSlider(int mx) {
        if (selected == null || sliderW <= 1.0F) return;
        float t = Math.max(0.0F, Math.min(1.0F, (mx - sliderX) / sliderW));
        mix.setWidgetScale(selected, 0.50F + t * 1.50F);
    }

    private void updateCornerResize(int mx, int my) {
        if (selected == null) return;
        int dx = mx - resizeStartX;
        int dy = my - resizeStartY;
        float delta = 0.0F;
        switch (resizeCornerIdx) {
            case 0: delta = (-dx - dy) * 0.5F; break; // NW
            case 1: delta = (dx - dy) * 0.5F; break;  // NE
            case 2: delta = (-dx + dy) * 0.5F; break; // SW
            default: delta = (dx + dy) * 0.5F; break; // SE
        }
        mix.setWidgetScale(selected, resizeStartScale + delta / 85.0F);
    }

    private int cornerHandleAt(MixLite.Module m, int mx, int my) {
        int[] sz = mix.measureWidget(mc, m);
        if (sz[0] <= 0 || sz[1] <= 0) return -1;
        float fx = clamp(mix.widgetX(m), width, sz[0]) - 2.0F;
        float fy = clamp(mix.widgetY(m), height, sz[1]) - 2.0F;
        float fw = sz[0] + 4.0F;
        float fh = sz[1] + 4.0F;
        float[][] pts = {
                { fx, fy }, { fx + fw, fy },
                { fx, fy + fh }, { fx + fw, fy + fh }
        };
        for (int i = 0; i < 4; i++) {
            if (Math.abs(mx - pts[i][0]) <= HANDLE_R + 2.5F && Math.abs(my - pts[i][1]) <= HANDLE_R + 2.5F) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        /* 0. Grim Right-Click Quick Settings Popover clicks */
        if (contextMod != null) {
            if (hit(mouseX, mouseY, ctxX, ctxY, ctxW, ctxH)) {
                if (mouseButton == 0) {
                    float ry = ctxY + 22.5F;
                    for (QuickItem item : ctxItems) {
                        if (hit(mouseX, mouseY, ctxX + 4.0F, ry, ctxW - 8.0F, 16.5F)) {
                            item.action.run();
                            return;
                        }
                        ry += 18.0F;
                    }
                }
                return;
            } else {
                contextMod = null;
            }
        }

        /* 1. Bottom Grim Dock clicks */
        if (mouseButton == 0 && hit(mouseX, mouseY, barX, barY, barW, TOOLBAR_H)) {
            if (hit(mouseX, mouseY, doneBtnX, doneBtnY, doneBtnW, doneBtnH)) {
                close();
            } else if (hit(mouseX, mouseY, menuBtnX, menuBtnY, menuBtnW, menuBtnH)) {
                mix.saveConfig();
                mc.displayGuiScreen(new GuiModMenuLite());
            } else if (hit(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
                mix.setGlobalHudScale(1.0F);
                mix.resetHudLayout();
                selected = null;
            } else if (hit(mouseX, mouseY, gMinusX, gMinusY, gMinusW, gMinusH)) {
                mix.setGlobalHudScale(mix.globalHudScale() - 0.05F);
            } else if (hit(mouseX, mouseY, gPlusX, gPlusY, gPlusW, gPlusH)) {
                mix.setGlobalHudScale(mix.globalHudScale() + 0.05F);
            }
            return;
        }

        /* 2. Floating Widget Size Inspector clicks */
        if (mouseButton == 0 && selected != null && hit(mouseX, mouseY, inspX, inspY, inspW, inspH)) {
            if (hit(mouseX, mouseY, inspResetX, inspResetY, inspResetW, inspResetH)) {
                mix.setWidgetScale(selected, 1.0F);
                mix.saveConfig();
            } else if (mouseX >= sliderX - 4.0F && mouseX <= sliderX + sliderW + 4.0F) {
                draggingSizeSlider = true;
                updateSizeSlider(mouseX);
            }
            return;
        }

        /* 3. Selected widget corner resize handles */
        if (mouseButton == 0 && selected != null) {
            int corner = cornerHandleAt(selected, mouseX, mouseY);
            if (corner >= 0) {
                resizingCorner = true;
                resizeCornerIdx = corner;
                resizeStartX = mouseX;
                resizeStartY = mouseY;
                resizeStartScale = mix.widgetScale(selected);
                return;
            }
        }

        /* 4. Widget hit-test */
        MixLite.Module target = widgetAt(mouseX, mouseY);
        if (mouseButton == 1 && target != null) {
            openQuickSettings(target, mouseX, mouseY);
            return;
        }
        if (mouseButton == 2 && target != null) {
            mix.resetWidget(target);
            mix.saveConfig();
            return;
        }
        if (mouseButton != 0) return;

        selected = target;
        if (selected != null) {
            int[] size = mix.measureWidget(mc, selected);
            offsetX = mouseX - clamp(mix.widgetX(selected), width, size[0]);
            offsetY = mouseY - clamp(mix.widgetY(selected), height, size[1]);
            dragging = true;
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long elapsed) {
        if (button != 0 || selected == null) return;
        if (draggingSizeSlider) {
            updateSizeSlider(mouseX);
        } else if (resizingCorner) {
            updateCornerResize(mouseX, mouseY);
        } else if (dragging) {
            moveSelection(mouseX, mouseY);
        }
    }

    private void moveSelection(int mouseX, int mouseY) {
        int[] size = mix.measureWidget(mc, selected);
        int w = size[0];
        int h = size[1];
        int x = clamp(mouseX - offsetX, width, w);
        int y = clamp(mouseY - offsetY, height, h);

        snapLinesX.clear();
        snapLinesY.clear();
        snappedCenterX = false;
        snappedCenterY = false;

        if (!isShiftKeyDown()) {
            int cx = (width - w) / 2;
            int cy = (height - h) / 2;
            if (Math.abs(x - cx) <= SNAP_RANGE) { x = cx; snappedCenterX = true; }
            if (Math.abs(y - cy) <= SNAP_RANGE) { y = cy; snappedCenterY = true; }

            boolean snappedX = snappedCenterX;
            boolean snappedY = snappedCenterY;
            for (MixLite.Module other : MixLite.Module.values()) {
                if (other == selected || !other.hudWidget || !mix.isEnabled(other)) continue;
                int[] osz = mix.measureWidget(mc, other);
                if (osz[0] <= 0 || osz[1] <= 0) continue;
                int ox = clamp(mix.widgetX(other), width, osz[0]);
                int oy = clamp(mix.widgetY(other), height, osz[1]);
                int ow = osz[0];
                int oh = osz[1];

                if (!snappedX) {
                    if (Math.abs(x - ox) <= SNAP_RANGE) { x = ox; snapLinesX.add((float) ox); snappedX = true; }
                    else if (Math.abs(x - (ox + ow)) <= SNAP_RANGE) { x = ox + ow; snapLinesX.add((float) (ox + ow)); snappedX = true; }
                    else if (Math.abs((x + w) - ox) <= SNAP_RANGE) { x = ox - w; snapLinesX.add((float) ox); snappedX = true; }
                    else if (Math.abs((x + w) - (ox + ow)) <= SNAP_RANGE) { x = ox + ow - w; snapLinesX.add((float) (ox + ow)); snappedX = true; }
                }
                if (!snappedY) {
                    if (Math.abs(y - oy) <= SNAP_RANGE) { y = oy; snapLinesY.add((float) oy); snappedY = true; }
                    else if (Math.abs(y - (oy + oh)) <= SNAP_RANGE) { y = oy + oh; snapLinesY.add((float) (oy + oh)); snappedY = true; }
                    else if (Math.abs((y + h) - oy) <= SNAP_RANGE) { y = oy - h; snapLinesY.add((float) oy); snappedY = true; }
                    else if (Math.abs((y + h) - (oy + oh)) <= SNAP_RANGE) { y = oy + oh - h; snapLinesY.add((float) (oy + oh)); snappedY = true; }
                }
            }
        }
        mix.setWidgetPos(selected, clamp(x, width, w), clamp(y, height, h));
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (state == 0 && (dragging || resizingCorner || draggingSizeSlider)) {
            if (dragging && selected != null) moveSelection(mouseX, mouseY);
            dragging = false;
            resizingCorner = false;
            draggingSizeSlider = false;
        contextMod = null;
        ctxItems.clear();
            mix.saveConfig();
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close();
        } else if (selected != null) {
            int step = isShiftKeyDown() ? 5 : 1;
            int dx = keyCode == Keyboard.KEY_LEFT ? -step : keyCode == Keyboard.KEY_RIGHT ? step : 0;
            int dy = keyCode == Keyboard.KEY_UP ? -step : keyCode == Keyboard.KEY_DOWN ? step : 0;
            if (dx == 0 && dy == 0) return;
            int[] size = mix.measureWidget(mc, selected);
            int x = clamp(mix.widgetX(selected), width, size[0]);
            int y = clamp(mix.widgetY(selected), height, size[1]);
            mix.setWidgetPos(selected, clamp(x + dx, width, size[0]), clamp(y + dy, height, size[1]));
            mix.saveConfig();
        }
    }

    protected int doneButtonCenterX() {
        return Math.round(doneBtnX + doneBtnW * 0.5F);
    }

    protected int doneButtonCenterY() {
        return Math.round(doneBtnY + doneBtnH * 0.5F);
    }

    private void close() {
        mix.saveConfig();
        mc.displayGuiScreen(returnScreen);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private MixLite.Module widgetAt(int mx, int my) {
        MixLite.Module[] modules = MixLite.Module.values();
        for (int i = modules.length - 1; i >= 0; i--) {
            MixLite.Module module = modules[i];
            if (!module.hudWidget || !mix.isEnabled(module)) continue;
            int[] size = mix.measureWidget(mc, module);
            if (size[0] <= 0 || size[1] <= 0) continue;
            int x = clamp(mix.widgetX(module), width, size[0]);
            int y = clamp(mix.widgetY(module), height, size[1]);
            if (mx >= x && mx < x + size[0] && my >= y && my < y + size[1]) return module;
        }
        return null;
    }

    private static boolean hit(int mx, int my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static int clamp(int pos, int screen, int size) {
        return Math.max(2, Math.min(screen - size - 2, pos));
    }
}
