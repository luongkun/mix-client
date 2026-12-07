package mix.client.mixui.gui.modmenu;

import java.awt.Color;
import java.awt.Desktop;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.mouse.Scroll;
import mix.client.mixui.utils.render.GlassSurface;
import mix.client.mixui.visuals.furiah.core.FuriahLivePreviewStage;
import mix.client.mixui.visuals.furiah.core.FuriahsVisuals;
import mix.client.mixui.visuals.furiah.module.Module;
import mix.client.mixui.visuals.furiah.module.glow.GlowModule;
import mix.client.mixui.visuals.furiah.setting.PresetSetting;
import mix.client.mixui.visuals.furiah.module.particles.ImageAssignmentSetting;
import mix.client.mixui.visuals.furiah.module.particles.LibraryImageSetting;
import mix.client.mixui.visuals.furiah.module.particles.ParticlesModule;
import mix.client.mixui.visuals.furiah.setting.BooleanSetting;
import mix.client.mixui.visuals.furiah.setting.ColorSetting;
import mix.client.mixui.visuals.furiah.setting.EnumSetSetting;
import mix.client.mixui.visuals.furiah.setting.ModeSetting;
import mix.client.mixui.visuals.furiah.setting.Setting;
import mix.client.mixui.visuals.furiah.setting.SliderSetting;
import mix.client.mixui.visuals.furiah.setting.TextSetting;
import mix.client.mixui.visuals.furiah.setting.WidgetSetting;

public final class FuriahSettingsPanel {
    private final Scroll scroll = new Scroll();
    private final Map<Setting, Rect> rows = new HashMap<Setting, Rect>();
    private final Map<Setting, Rect> sliders = new HashMap<Setting, Rect>();
    private final Map<ColorSetting, Map<String, Rect>> colorSliders = new HashMap<ColorSetting, Map<String, Rect>>();
    private Module module;
    private Setting dragging;
    private ColorSetting colorDragging;
    private String colorDragKey;
    private double colorDragMin, colorDragMax;
    private Setting textEditing;
    private final StringBuilder textBuffer = new StringBuilder();
    private float panelX, panelY, panelWidth, panelHeight;
    private Rect closeButton;
    private Rect resetButton;
    private Rect imageFolderButton;
    private Rect previewRect;
    private Rect replayButton;
    private Rect enableToggle;
    private Rect burstButton;
    private final Map<String, Rect> presetChips = new HashMap<String, Rect>();
    private Module inlineModule;
    private boolean orbitDragging;
    private int lastOrbitX, lastOrbitY;

    public boolean isOpen() {
        return module != null;
    }

    public void open(Module module) {
        this.module = module;
        this.dragging = null;
        this.colorDragging = null;
        this.colorDragKey = null;
        this.textEditing = null;
        this.orbitDragging = false;
        this.previewRect = null;
        this.replayButton = null;
        scroll.resetAll();
        rows.clear();
        sliders.clear();
        FuriahLivePreviewStage.resetOrbit();
        if (module != null && module.hasPreview()) {
            module.restartPreview();
        }
    }

    public void close() {
        module = null;
        dragging = null;
        colorDragging = null;
        colorDragKey = null;
        textEditing = null;
        orbitDragging = false;
        previewRect = null;
        replayButton = null;
        rows.clear();
        sliders.clear();
        colorSliders.clear();
    }

    public void preRender() {
        if (module != null && FuriahLivePreviewStage.supportsBigPreview(module)) {
            FuriahLivePreviewStage.renderBig(module, 480, 520);
        }
    }

    public void draw(NanoVGManager nvg, int mouseX, int mouseY, float partialTicks,
                     float categoryX, float categoryY, float categoryWidth, float categoryHeight) {
        if (module == null) {
            return;
        }
        boolean hasLivePreview = FuriahLivePreviewStage.supportsBigPreview(module);
        panelWidth = hasLivePreview
                ? Math.min(760F, categoryWidth - 32F)
                : Math.min(540F, categoryWidth - 40F);
        panelHeight = Math.min(460F, categoryHeight - 36F);
        panelX = categoryX + (categoryWidth - panelWidth) / 2F;
        panelY = categoryY + (categoryHeight - panelHeight) / 2F;
        closeButton = new Rect(panelX + panelWidth - 40F, panelY + 16F, 24F, 24F);
        resetButton = new Rect(panelX + panelWidth - 148F, panelY + 16F, 96F, 24F);
        imageFolderButton = module instanceof ParticlesModule
                ? new Rect(panelX + panelWidth - 252F, panelY + 16F, 92F, 24F) : null;

        nvg.drawRoundedRect(categoryX, categoryY, categoryWidth, categoryHeight, 0F,
                new Color(0, 0, 0, 120));
        GlassSurface.draw(nvg, panelX, panelY, panelWidth, panelHeight, DesignTokens.RADIUS_PANEL, 0F, 0F);
        nvg.drawGradientOutlineRoundedRect(panelX, panelY, panelWidth, panelHeight, 18F, 1.5F,
                ModMenuTheme.primaryContainer(), ModMenuTheme.primaryContainer());
        nvg.drawText(module.getName(), panelX + 20F, panelY + 20F, ModMenuTheme.onSurface(),
                15F, Fonts.DEMIBOLD);
        nvg.drawText(TranslateText.SETTINGS.getText(), panelX + 20F, panelY + 42F,
                ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.REGULAR);
        drawButton(nvg, resetButton, TranslateText.RESET.getText(), false);
        if (imageFolderButton != null) {
            drawButton(nvg, imageFolderButton, TranslateText.IMAGE.getText(), false);
        }
        drawButton(nvg, closeButton, Icon.X, true);

        float viewportY = panelY + 66F;
        float viewportHeight = panelHeight - 84F;

        float settingsClipX = panelX + 12F;
        float settingsClipW = panelWidth - 24F;
        float rowX = panelX + 16F;
        float rowW = panelWidth - 32F;

        if (hasLivePreview) {
            float previewColW = Math.min(252F, panelWidth * 0.36F);
            float previewH = viewportHeight - 40F;
            previewRect = new Rect(panelX + 16F, viewportY + 4F, previewColW, previewH);
            replayButton = new Rect(previewRect.x, previewRect.y + previewRect.height + 8F, previewRect.width, 26F);

            if (orbitDragging) {
                if (Mouse.isButtonDown(0)) {
                    int dx = mouseX - lastOrbitX;
                    int dy = mouseY - lastOrbitY;
                    if (dx != 0 || dy != 0) {
                        FuriahLivePreviewStage.orbit(module, dx, dy);
                        lastOrbitX = mouseX;
                        lastOrbitY = mouseY;
                    }
                } else {
                    orbitDragging = false;
                }
            }

            nvg.drawRoundedRect(previewRect.x, previewRect.y, previewRect.width, previewRect.height,
                    12F, new Color(12, 16, 24, 240));
            FuriahLivePreviewStage.drawTexture(
                    nvg,
                    FuriahLivePreviewStage.getLastBigTexId(),
                    FuriahLivePreviewStage.getLastBigTexW(),
                    FuriahLivePreviewStage.getLastBigTexH(),
                    previewRect.x, previewRect.y, previewRect.width, previewRect.height, 12F);
            nvg.drawOutlineRoundedRect(previewRect.x, previewRect.y, previewRect.width, previewRect.height,
                    12F, 1.0F, ModMenuTheme.outline());
            nvg.drawRoundedRect(previewRect.x + 8F, previewRect.y + 8F, 52F, 16F, 5F, new Color(10, 14, 22, 175));
            nvg.drawCenteredTextMid("LIVE 3D", previewRect.x + 34F, previewRect.y + 16F,
                    new Color(235, 242, 255), 7.5F, Fonts.DEMIBOLD);
            nvg.drawCenteredTextMid("Drag to rotate", previewRect.x + previewRect.width / 2F,
                    previewRect.y + previewRect.height - 11F, new Color(210, 220, 235, 175), 8F, Fonts.REGULAR);

            String[] tests = module.getPreviewTests();
            String replayLabel = (tests != null && tests.length > 0) ? tests[0] : "Replay Preview";
            drawButton(nvg, replayButton, replayLabel, false);

            settingsClipX = previewRect.x + previewRect.width + 10F;
            settingsClipW = panelX + panelWidth - 12F - settingsClipX;
            rowX = settingsClipX + 4F;
            rowW = settingsClipW - 8F;
        } else {
            previewRect = null;
            replayButton = null;
            orbitDragging = false;
        }

        List<Setting> settings = new ArrayList<Setting>();
        for (Setting setting : module.getSettings()) {
            if (!"enabled".equals(setting.getId()) && !(setting instanceof WidgetSetting)
                    && setting.showInMenu() && setting.isVisible()) {
                settings.add(setting);
            }
        }
        float contentHeight = 0F;
        for (Setting setting : settings) {
            contentHeight += height(setting) + 8F;
        }
        scroll.setMaxScroll(Math.max(0F, contentHeight - viewportHeight));
        if (MouseUtils.isInside(mouseX, mouseY, settingsClipX, viewportY,
                settingsClipW, viewportHeight)) {
            scroll.onScroll();
        }
        scroll.onAnimation();
        updateDragging(mouseX);

        rows.clear();
        sliders.clear();
        colorSliders.clear();
        nvg.save();
        nvg.scissor(settingsClipX, viewportY, settingsClipW, viewportHeight);
        nvg.translate(0F, scroll.getValue());
        float y = viewportY + 4F;
        for (Setting setting : settings) {
            float h = height(setting);
            Rect row = new Rect(rowX, y, rowW, h);
            rows.put(setting, row);
            GlassSurface.drawNested(nvg, row.x, row.y, row.width, row.height, 10F, 0F, 0F);
            drawSetting(nvg, setting, row, mouseX, mouseY);
            y += h + 8F;
        }
        nvg.restore();
    }

    public boolean isTextEditing() {
        return textEditing != null;
    }

    /**
     * Renders the module's settings directly inside a Cosmetics tab (no popup modal),
     * matching the original Furiah's Visuals layout for Particles & Glow.
     */
    public void drawInline(NanoVGManager nvg, Module target, int mouseX, int mouseY, float partialTicks,
                           float areaX, float areaY, float areaWidth, float areaHeight) {
        if (target == null) {
            return;
        }
        if (inlineModule != target) {
            inlineModule = target;
            module = target;
            dragging = null;
            colorDragging = null;
            colorDragKey = null;
            textEditing = null;
            scroll.resetAll();
        } else {
            module = target;
        }

        panelX = areaX;
        panelY = areaY;
        panelWidth = areaWidth;
        panelHeight = areaHeight;
        closeButton = null;
        previewRect = null;
        replayButton = null;

        List<Setting> settings = new ArrayList<Setting>();
        for (Setting setting : target.getSettings()) {
            if (!"enabled".equals(setting.getId()) && !(setting instanceof WidgetSetting)
                    && setting.showInMenu() && setting.isVisible()) {
                settings.add(setting);
            }
        }

        float rowX = areaX + 4F;
        float rowW = areaWidth - 8F;

        // Pre-compute total content height (header + optional preset chips + grouped settings)
        float headerH = 44F;
        float chipsH = 0F;
        if (target instanceof GlowModule) {
            List<PresetSetting.Chip> chips = ((GlowModule) target).glowPresets();
            float cx = 0F;
            int chipRows = chips.isEmpty() ? 0 : 1;
            for (PresetSetting.Chip c : chips) {
                float cw = nvg.getTextWidth(c.name, 9.5F, Fonts.MEDIUM) + 34F;
                if (cx > 0F && cx + cw > rowW - 24F) {
                    cx = 0F;
                    chipRows++;
                }
                cx += cw + 8F;
            }
            if (chipRows > 0) {
                chipsH = 26F + chipRows * 32F + 10F;
            }
        }

        float contentH = headerH + 10F + (chipsH > 0F ? chipsH + 10F : 0F);
        String lastGroup = null;
        for (Setting setting : settings) {
            String grp = setting.getGroup();
            if (grp != null && !grp.isEmpty() && !grp.equals(lastGroup)) {
                contentH += 22F;
                lastGroup = grp;
            }
            contentH += height(setting) + 8F;
        }
        contentH += 12F;

        scroll.setMaxScroll(Math.max(0F, contentH - areaHeight));
        if (MouseUtils.isInside(mouseX, mouseY, areaX, areaY, areaWidth, areaHeight)) {
            scroll.onScroll();
        }
        scroll.onAnimation();
        updateDragging(mouseX);

        rows.clear();
        sliders.clear();
        colorSliders.clear();
        presetChips.clear();

        float scrollVal = scroll.getValue();
        float curY = areaY + 4F + scrollVal;

        nvg.save();
        nvg.intersectScissor(areaX, areaY, areaWidth, areaHeight);

        // 1. Header bar: Module title + Enabled toggle + Burst/Images (Particles) + Reset
        GlassSurface.drawNested(nvg, rowX, curY, rowW, headerH, 11F, 0F, 0F);
        nvg.drawText(target.getName(), rowX + 14F, curY + 14F, ModMenuTheme.onSurface(), 13F, Fonts.DEMIBOLD);

        float rightX = rowX + rowW - 12F;
        // Enable toggle switch
        enableToggle = new Rect(rightX - 42F, curY + 13F, 42F, 18F);
        boolean on = target.isEnabled();
        nvg.drawRoundedRect(enableToggle.x, enableToggle.y, 42F, 18F, 9F, ModMenuTheme.surfaceContainerHighest());
        if (on) {
            nvg.drawGradientRoundedRect(enableToggle.x, enableToggle.y, 42F, 18F, 9F,
                    ModMenuTheme.primary(), ModMenuTheme.secondary());
        }
        nvg.drawRoundedRect(enableToggle.x + (on ? 24F : 3F), enableToggle.y + 3F, 12F, 12F, 6F,
                on ? Color.WHITE : ModMenuTheme.onSurfaceVariant());
        rightX -= 52F;

        resetButton = new Rect(rightX - 64F, curY + 10F, 64F, 24F);
        drawButton(nvg, resetButton, TranslateText.RESET.getText(), false);
        rightX -= 72F;

        if (target instanceof ParticlesModule) {
            imageFolderButton = new Rect(rightX - 74F, curY + 10F, 74F, 24F);
            drawButton(nvg, imageFolderButton, TranslateText.IMAGE.getText(), false);
            rightX -= 82F;

            burstButton = new Rect(rightX - 72F, curY + 10F, 72F, 24F);
            drawButton(nvg, burstButton, "Burst", false);
        } else {
            imageFolderButton = null;
            burstButton = null;
        }
        curY += headerH + 10F;

        // 2. Preset chips for GlowModule (matching Furiah's original Glow preset chips)
        if (target instanceof GlowModule && chipsH > 0F) {
            GlowModule glow = (GlowModule) target;
            GlassSurface.drawNested(nvg, rowX, curY, rowW, chipsH, 11F, 0F, 0F);
            nvg.drawRoundedRect(rowX + 12F, curY + 11F, 5F, 5F, 2.5F, ModMenuTheme.primary());
            nvg.drawText("PRESETS", rowX + 22F, curY + 8F, ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.DEMIBOLD);

            float cx = rowX + 12F;
            float cy = curY + 26F;
            String currentPreset = glow.currentGlowPreset();
            for (PresetSetting.Chip chip : glow.glowPresets()) {
                float cw = nvg.getTextWidth(chip.name, 9.5F, Fonts.MEDIUM) + 34F;
                if (cx > rowX + 12F && cx + cw > rowX + rowW - 12F) {
                    cx = rowX + 12F;
                    cy += 32F;
                }
                Rect chipRect = new Rect(cx, cy, cw, 25F);
                presetChips.put(chip.id, chipRect);
                boolean active = chip.id.equals(currentPreset);
                boolean hov = MouseUtils.isInside(mouseX, mouseY, chipRect.x, chipRect.y, chipRect.width, chipRect.height);
                nvg.drawRoundedRect(chipRect.x, chipRect.y, chipRect.width, chipRect.height, 12.5F,
                        active ? ModMenuTheme.primaryContainer()
                                : (hov ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerHighest()));
                if (active) {
                    nvg.drawOutlineRoundedRect(chipRect.x, chipRect.y, chipRect.width, chipRect.height,
                            12.5F, 1.3F, ModMenuTheme.primary());
                }
                nvg.drawRoundedRect(chipRect.x + 8F, chipRect.y + 7.5F, 10F, 10F, 5F,
                        new Color(chip.colorA | 0xFF000000, true));
                nvg.drawTextMid(chip.name, chipRect.x + 23F, chipRect.y + 12.5F,
                        active ? ModMenuTheme.onPrimaryContainer() : ModMenuTheme.onSurface(),
                        9.5F, Fonts.MEDIUM);
                cx += cw + 8F;
            }
            curY += chipsH + 10F;
        }

        // 3. Grouped settings rows
        lastGroup = null;
        for (Setting setting : settings) {
            String grp = setting.getGroup();
            if (grp != null && !grp.isEmpty() && !grp.equals(lastGroup)) {
                if (curY + 22F >= areaY && curY <= areaY + areaHeight) {
                    nvg.drawRoundedRect(rowX + 4F, curY + 8F, 5F, 5F, 2.5F, ModMenuTheme.primary());
                    nvg.drawText(grp.toUpperCase(), rowX + 14F, curY + 5F,
                            ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.DEMIBOLD);
                }
                curY += 22F;
                lastGroup = grp;
            }
            float h = height(setting);
            Rect row = new Rect(rowX, curY, rowW, h);
            rows.put(setting, row);
            if (curY + h >= areaY && curY <= areaY + areaHeight) {
                GlassSurface.drawNested(nvg, row.x, row.y, row.width, row.height, 10F, 0F, 0F);
                drawSetting(nvg, setting, row, mouseX, mouseY);
            }
            curY += h + 8F;
        }
        nvg.restore();
    }

    public boolean mouseClickedInline(int mouseX, int mouseY, int mouseButton) {
        if (module == null || mouseButton != 0) {
            return false;
        }
        if (!MouseUtils.isInside(mouseX, mouseY, panelX, panelY, panelWidth, panelHeight)) {
            return false;
        }
        if (enableToggle != null && enableToggle.contains(mouseX, mouseY)) {
            module.setEnabled(!module.isEnabled());
            saveSettings();
            return true;
        }
        if (burstButton != null && burstButton.contains(mouseX, mouseY) && module instanceof ParticlesModule) {
            ((ParticlesModule) module).burst();
            return true;
        }
        if (imageFolderButton != null && imageFolderButton.contains(mouseX, mouseY) && module instanceof ParticlesModule) {
            try {
                Desktop.getDesktop().open(((ParticlesModule) module).imageFolder());
            } catch (Exception ignored) {
            }
            return true;
        }
        if (resetButton != null && resetButton.contains(mouseX, mouseY)) {
            module.resetToDefaults();
            saveSettings();
            textEditing = null;
            return true;
        }
        if (module instanceof GlowModule) {
            GlowModule glow = (GlowModule) module;
            for (Map.Entry<String, Rect> entry : presetChips.entrySet()) {
                if (entry.getValue().contains(mouseX, mouseY)) {
                    glow.applyGlowPreset(entry.getKey());
                    glow.setEnabled(true);
                    saveSettings();
                    return true;
                }
            }
        }
        mouseClickedRows(mouseX, mouseY);
        return true;
    }

    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (module == null || mouseButton != 0) {
            return;
        }
        if (closeButton != null && closeButton.contains(mouseX, mouseY)) {
            close();
            return;
        }
        if (imageFolderButton != null && imageFolderButton.contains(mouseX, mouseY)) {
            try {
                Desktop.getDesktop().open(((ParticlesModule) module).imageFolder());
            } catch (Exception ignored) {
            }
            return;
        }
        if (resetButton != null && resetButton.contains(mouseX, mouseY)) {
            module.resetToDefaults();
            saveSettings();
            textEditing = null;
            return;
        }
        if (previewRect != null && previewRect.contains(mouseX, mouseY)) {
            orbitDragging = true;
            lastOrbitX = mouseX;
            lastOrbitY = mouseY;
            return;
        }
        if (replayButton != null && replayButton.contains(mouseX, mouseY)) {
            String[] tests = module.getPreviewTests();
            if (tests != null && tests.length > 0) {
                module.runPreviewTest(0);
            } else {
                module.restartPreview();
            }
            return;
        }
        if (!MouseUtils.isInside(mouseX, mouseY, panelX, panelY, panelWidth, panelHeight)) {
            close();
            return;
        }
        mouseClickedRows(mouseX, mouseY);
    }

    private void mouseClickedRows(int mouseX, int mouseY) {
        for (Map.Entry<Setting, Rect> entry : rows.entrySet()) {
            Setting setting = entry.getKey();
            Rect row = entry.getValue();
            if (!row.contains(mouseX, mouseY)) {
                continue;
            }
            float localY = mouseY - row.y;
            if (setting instanceof BooleanSetting) {
                BooleanSetting bool = (BooleanSetting) setting;
                bool.set(!bool.get());
                saveSettings();
            } else if (setting instanceof SliderSetting) {
                Rect track = sliders.get(setting);
                if (track != null && track.contains(mouseX, mouseY)) {
                    dragging = setting;
                    updateSlider(setting, mouseX, track);
                }
            } else if (setting instanceof ModeSetting) {
                ModeSetting<?> mode = (ModeSetting<?>) setting;
                if (mouseX > row.x + row.width - 44F) {
                    mode.setIndex(mode.getIndex() + 1);
                } else if (mouseX > row.x + row.width - 176F) {
                    mode.setIndex(mode.getIndex() - 1);
                } else {
                    mode.setIndex(mode.getIndex() + 1);
                }
                saveSettings();
            } else if (setting instanceof ColorSetting) {
                colorClicked((ColorSetting) setting, row, mouseX, mouseY);
            } else if (setting instanceof EnumSetSetting) {
                enumClicked((EnumSetSetting<?>) setting, row, mouseX, localY);
            } else if (setting instanceof TextSetting) {
                beginText(setting, ((TextSetting) setting).get());
            } else if (setting instanceof LibraryImageSetting) {
                beginText(setting, ((LibraryImageSetting) setting).get());
            } else if (setting instanceof ImageAssignmentSetting) {
                imageAssignmentClicked((ImageAssignmentSetting) setting, row, mouseX, localY);
            }
            return;
        }
    }

    public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
        dragging = null;
        colorDragging = null;
        colorDragKey = null;
    }

    public void keyTyped(char typedChar, int keyCode) {
        if (textEditing == null) {
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN) {
            finishText();
            return;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (textBuffer.length() > 0) {
                textBuffer.deleteCharAt(textBuffer.length() - 1);
            }
            applyText();
        } else if (typedChar >= ' ' && typedChar != 127) {
            int max = textEditing instanceof TextSetting
                    ? ((TextSetting) textEditing).getMaxLength() : 64;
            if (textBuffer.length() < max) {
                textBuffer.append(typedChar);
                applyText();
            }
        }
    }

    private void drawSetting(NanoVGManager nvg, Setting setting, Rect row, int mouseX, int mouseY) {
        if (setting instanceof BooleanSetting) {
            BooleanSetting bool = (BooleanSetting) setting;
            nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 12F,
                    ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
            float x = row.x + row.width - 54F;
            float y = row.y + 9F;
            nvg.drawRoundedRect(x, y, 42F, 18F, 9F, ModMenuTheme.surfaceContainerHighest());
            nvg.drawGradientRoundedRect(x, y, 42F, 18F, 9F,
                    ModMenuTheme.applyAlpha(ModMenuTheme.primary(), bool.get() ? 255 : 0),
                    ModMenuTheme.applyAlpha(ModMenuTheme.secondary(), bool.get() ? 255 : 0));
            nvg.drawRoundedRect(x + (bool.get() ? 24F : 3F), y + 3F, 12F, 12F, 6F,
                    bool.get() ? Color.WHITE : ModMenuTheme.onSurfaceVariant());
        } else if (setting instanceof SliderSetting) {
            SliderSetting slider = (SliderSetting) setting;
            nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 8F,
                    ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
            nvg.drawText(slider.format(), row.x + row.width - 74F, row.y + 8F,
                    ModMenuTheme.onSurfaceVariant(), 9F, Fonts.REGULAR);
            Rect track = new Rect(row.x + 12F, row.y + 28F, row.width - 24F, 6F);
            sliders.put(setting, track);
            drawSlider(nvg, slider, track);
        } else if (setting instanceof ModeSetting) {
            ModeSetting<?> mode = (ModeSetting<?>) setting;
            nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 12F,
                    ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
            float x = row.x + row.width - 176F;
            nvg.drawRoundedRect(x, row.y + 7F, 164F, 22F, 8F, ModMenuTheme.surfaceContainerHighest());
            nvg.drawText("<", x + 8F, row.y + 13F, ModMenuTheme.onSurfaceVariant(), 10F, Fonts.REGULAR);
            nvg.drawText(">", x + 148F, row.y + 13F, ModMenuTheme.onSurfaceVariant(), 10F, Fonts.REGULAR);
            nvg.drawCenteredText(nvg.getLimitText(ModeSetting.displayName(mode.get()), 9.5F,
                    Fonts.MEDIUM, 126F), x + 82F, row.y + 14F, Color.WHITE, 9.5F, Fonts.MEDIUM);
        } else if (setting instanceof ColorSetting) {
            drawColor(nvg, (ColorSetting) setting, row);
        } else if (setting instanceof EnumSetSetting) {
            drawEnumSet(nvg, (EnumSetSetting<?>) setting, row);
        } else if (setting instanceof TextSetting || setting instanceof LibraryImageSetting) {
            String value = setting instanceof TextSetting
                    ? ((TextSetting) setting).get() : ((LibraryImageSetting) setting).get();
            nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 7F,
                    ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
            nvg.drawRoundedRect(row.x + 12F, row.y + 22F, row.width - 24F, 22F, 7F,
                    ModMenuTheme.surfaceContainerHighest());
            nvg.drawText(value + (textEditing == setting ? "|" : ""), row.x + 20F, row.y + 29F,
                    ModMenuTheme.onSurface(), 9.5F, Fonts.REGULAR);
        } else if (setting instanceof ImageAssignmentSetting) {
            drawImageAssignment(nvg, (ImageAssignmentSetting) setting, row);
        } else {
            nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 12F,
                    ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
        }
    }

    private void drawColor(NanoVGManager nvg, ColorSetting setting, Rect row) {
        nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 8F,
                ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
        float modeX = row.x + row.width - 142F;
        nvg.drawRoundedRect(modeX, row.y + 5F, 130F, 22F, 8F, ModMenuTheme.surfaceContainerHighest());
        nvg.drawCenteredText(ModeSetting.displayName(setting.getMode()), modeX + 65F, row.y + 13F,
                Color.WHITE, 9.5F, Fonts.MEDIUM);
        float paletteX = row.x + 74F;
        for (int i = 0; i < 12; i++) {
            Color color = Color.getHSBColor(i / 12F, 0.78F, 1.0F);
            nvg.drawRoundedRect(paletteX + i * 20F, row.y + 34F, 16F, 14F, 4F, color);
        }
        nvg.drawText("A", row.x + 12F, row.y + 35F, ModMenuTheme.onSurfaceVariant(), 9F, Fonts.MEDIUM);
        nvg.drawRoundedRect(row.x + 34F, row.y + 33F, 26F, 16F, 5F,
                new Color(setting.getColorA(), true));
        float y = row.y + 58F;
        if (setting.getMode() == ColorSetting.Mode.GRADIENT) {
            for (int i = 0; i < 12; i++) {
                Color color = Color.getHSBColor(i / 12F, 0.78F, 1.0F);
                nvg.drawRoundedRect(paletteX + i * 20F, y, 16F, 14F, 4F, color);
            }
            nvg.drawText("B", row.x + 12F, y + 1F, ModMenuTheme.onSurfaceVariant(), 9F, Fonts.MEDIUM);
            nvg.drawRoundedRect(row.x + 34F, y - 1F, 26F, 16F, 5F,
                    new Color(setting.getColorB(), true));
            y += 26F;
            y = drawSmallSlider(nvg, setting, "Scroll", setting.getScrollSpeed(), 0D, 3D,
                    row.x + 12F, y, row.width - 24F);
        } else if (setting.getMode() == ColorSetting.Mode.CHROMA) {
            y = drawSmallSlider(nvg, setting, "Speed", setting.getChromaSpeed(), 0.1D, 3D,
                    row.x + 12F, y, row.width - 24F);
            y = drawSmallSlider(nvg, setting, "Saturation", setting.getChromaSaturation(), 0D, 1D,
                    row.x + 12F, y, row.width - 24F);
            y = drawSmallSlider(nvg, setting, "Brightness", setting.getChromaBrightness(), 0.1D, 1D,
                    row.x + 12F, y, row.width - 24F);
            drawSmallSlider(nvg, setting, "Spread", setting.getChromaSpread(), 0D, 1D,
                    row.x + 12F, y, row.width - 24F);
        }
    }

    private void drawEnumSet(NanoVGManager nvg, EnumSetSetting setting, Rect row) {
        nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 8F,
                ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
        float x = row.x + 12F;
        float y = row.y + 30F;
        for (Enum<?> value : setting.values()) {
            String name = ModeSetting.displayName(value);
            float width = nvg.getTextWidth(name, 9F, Fonts.MEDIUM) + 22F;
            if (x + width > row.x + row.width - 12F) {
                x = row.x + 12F;
                y += 25F;
            }
            boolean on = setting.includes(value);
            nvg.drawRoundedRect(x, y, width, 20F, 8F,
                    on ? ModMenuTheme.primaryContainer() : ModMenuTheme.surfaceContainerHighest());
            nvg.drawCenteredText(name, x + width / 2F, y + 7F,
                    on ? ModMenuTheme.onPrimaryContainer() : ModMenuTheme.onSurfaceVariant(),
                    9F, Fonts.MEDIUM);
            x += width + 6F;
        }
    }

    private void drawImageAssignment(NanoVGManager nvg, ImageAssignmentSetting setting, Rect row) {
        nvg.drawText(setting.getLabel(), row.x + 12F, row.y + 8F,
                ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);
        nvg.drawRoundedRect(row.x + row.width - 142F, row.y + 5F, 130F, 22F, 8F,
                ModMenuTheme.surfaceContainerHighest());
        nvg.drawCenteredText(ModeSetting.displayName(setting.getMode()),
                row.x + row.width - 77F, row.y + 13F, Color.WHITE, 9.5F, Fonts.MEDIUM);
        if (module instanceof ParticlesModule) {
            ParticlesModule particles = (ParticlesModule) module;
            particles.ensureLibrary();
            List<String> names = particles.imageNames();
            float x = row.x + 12F;
            float y = row.y + 34F;
            int shown = 0;
            for (String name : names) {
                if (shown++ >= 8) {
                    break;
                }
                float width = Math.min(150F, nvg.getTextWidth(name, 8.5F, Fonts.REGULAR) + 20F);
                if (x + width > row.x + row.width - 12F) {
                    x = row.x + 12F;
                    y += 24F;
                }
                boolean on = setting.uses(name);
                nvg.drawRoundedRect(x, y, width, 20F, 7F,
                        on ? ModMenuTheme.primaryContainer() : ModMenuTheme.surfaceContainerHighest());
                nvg.drawCenteredText(nvg.getLimitText(name, 8.5F, Fonts.REGULAR, width - 12F),
                        x + width / 2F, y + 7F,
                        on ? ModMenuTheme.onPrimaryContainer() : ModMenuTheme.onSurfaceVariant(),
                        8.5F, Fonts.REGULAR);
                x += width + 6F;
            }
        }
    }

    private float drawSmallSlider(NanoVGManager nvg, ColorSetting setting, String label,
                                  double value, double min, double max,
                                  float x, float y, float width) {
        nvg.drawText(label, x, y, ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);
        nvg.drawText(String.format("%.2f", value), x + width - 42F, y,
                ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);
        Rect track = new Rect(x, y + 14F, width, 4F);
        Map<String, Rect> tracks = colorSliders.get(setting);
        if (tracks == null) {
            tracks = new HashMap<String, Rect>();
            colorSliders.put(setting, tracks);
        }
        tracks.put(label, track);
        float fraction = (float) ((value - min) / (max - min));
        nvg.drawRoundedRect(track.x, track.y, track.width, track.height, 2F,
                ModMenuTheme.surfaceContainerHighest());
        nvg.drawGradientRoundedRect(track.x, track.y, track.width * fraction, track.height, 2F,
                ModMenuTheme.primary(), ModMenuTheme.secondary());
        return y + 34F;
    }

    private void drawSlider(NanoVGManager nvg, SliderSetting slider, Rect track) {
        float fraction = (float) ((slider.get() - slider.getMin()) / (slider.getMax() - slider.getMin()));
        nvg.drawRoundedRect(track.x, track.y, track.width, track.height, 3F,
                ModMenuTheme.surfaceContainerHighest());
        nvg.drawGradientRoundedRect(track.x, track.y, track.width * fraction, track.height, 3F,
                ModMenuTheme.primary(), ModMenuTheme.secondary());
        nvg.drawRoundedRect(track.x + track.width * fraction - 5F, track.y - 3F, 10F, 12F, 6F,
                Color.WHITE);
    }

    private void drawButton(NanoVGManager nvg, Rect rect, String label, boolean iconOnly) {
        nvg.drawRoundedRect(rect.x, rect.y, rect.width, rect.height, 8F,
                ModMenuTheme.surfaceContainerHigh());
        if (iconOnly) {
            nvg.drawCenteredText(label, rect.x + rect.width / 2F, rect.y + 8F,
                    ModMenuTheme.onSurfaceVariant(), 10F, Fonts.ICON);
        } else {
            nvg.drawCenteredText(label, rect.x + rect.width / 2F, rect.y + 8F,
                    ModMenuTheme.onSurface(), 9F, Fonts.MEDIUM);
        }
    }

    private void colorClicked(ColorSetting setting, Rect row, int mouseX, int mouseY) {
        float localY = mouseY - row.y;
        Map<String, Rect> tracks = colorSliders.get(setting);
        if (tracks != null) {
            for (Map.Entry<String, Rect> entry : tracks.entrySet()) {
                if (entry.getValue().contains(mouseX, mouseY)) {
                    colorDragging = setting;
                    colorDragKey = entry.getKey();
                    if ("Speed".equals(colorDragKey)) {
                        colorDragMin = 0.1D;
                        colorDragMax = 3.0D;
                    } else if ("Brightness".equals(colorDragKey)) {
                        colorDragMin = 0.1D;
                        colorDragMax = 1.0D;
                    } else if ("Scroll".equals(colorDragKey)) {
                        colorDragMin = 0.0D;
                        colorDragMax = 3.0D;
                    } else {
                        colorDragMin = 0.0D;
                        colorDragMax = 1.0D;
                    }
                    updateColorSlider(mouseX, entry.getValue());
                    return;
                }
            }
        }
        if (mouseX > row.x + row.width - 142F && localY < 32F) {
            ColorSetting.Mode[] values = ColorSetting.Mode.values();
            for (int i = 1; i <= values.length; i++) {
                ColorSetting.Mode next = values[(setting.getMode().ordinal() + i) % values.length];
                if (next != ColorSetting.Mode.GLOBAL || setting.allowsGlobal()) {
                    setting.setMode(next);
                    break;
                }
            }
            saveSettings();
            return;
        }
        if (mouseX >= row.x + 74F && mouseX <= row.x + 314F && localY >= 31F && localY <= 51F) {
            int index = Math.max(0, Math.min(11, (int) ((mouseX - row.x - 74F) / 20F)));
            setting.setColorA(Color.getHSBColor(index / 12F, 0.78F, 1.0F).getRGB());
            saveSettings();
            return;
        }
        if (setting.getMode() == ColorSetting.Mode.GRADIENT
                && mouseX >= row.x + 74F && mouseX <= row.x + 314F
                && localY >= 55F && localY <= 75F) {
            int index = Math.max(0, Math.min(11, (int) ((mouseX - row.x - 74F) / 20F)));
            setting.setColorB(Color.getHSBColor(index / 12F, 0.78F, 1.0F).getRGB());
            saveSettings();
        }
    }

    private void enumClicked(EnumSetSetting setting, Rect row, int mouseX, float localY) {
        float x = row.x + 12F;
        float y = row.y + 30F;
        for (Enum<?> value : setting.values()) {
            String name = ModeSetting.displayName(value);
            float width = Mix.getInstance().getNanoVGManager().getTextWidth(name, 9F, Fonts.MEDIUM) + 22F;
            if (x + width > row.x + row.width - 12F) {
                x = row.x + 12F;
                y += 25F;
            }
            if (mouseX >= x && mouseX <= x + width && mouseYOrLocal(localY, y, row.y)) {
                setting.toggle(value);
                saveSettings();
                return;
            }
            x += width + 6F;
        }
    }

    private boolean mouseYOrLocal(float localY, float chipY, float rowY) {
        return localY >= chipY - rowY && localY <= chipY - rowY + 20F;
    }

    private void imageAssignmentClicked(ImageAssignmentSetting setting, Rect row, int mouseX, float localY) {
        if (mouseX > row.x + row.width - 142F && localY < 32F) {
            ImageAssignmentSetting.Mode[] values = ImageAssignmentSetting.Mode.values();
            setting.setMode(values[(setting.getMode().ordinal() + 1) % values.length]);
            saveSettings();
            return;
        }
        if (!(module instanceof ParticlesModule)) {
            return;
        }
        ParticlesModule particles = (ParticlesModule) module;
        particles.ensureLibrary();
        List<String> names = particles.imageNames();
        float x = row.x + 12F;
        float y = row.y + 34F;
        int shown = 0;
        for (String name : names) {
            if (shown++ >= 8) {
                break;
            }
            float width = Math.min(150F, Mix.getInstance().getNanoVGManager()
                    .getTextWidth(name, 8.5F, Fonts.REGULAR) + 20F);
            if (x + width > row.x + row.width - 12F) {
                x = row.x + 12F;
                y += 24F;
            }
            if (mouseX >= x && mouseX <= x + width && localY >= y - row.y && localY <= y - row.y + 20F) {
                setting.click(name);
                saveSettings();
                return;
            }
            x += width + 6F;
        }
    }

    private void updateDragging(int mouseX) {
        if (dragging instanceof SliderSetting) {
            Rect track = sliders.get(dragging);
            if (track != null) {
                updateSlider(dragging, mouseX, track);
            }
        } else if (colorDragging != null) {
            Map<String, Rect> tracks = colorSliders.get(colorDragging);
            Rect track = tracks == null ? null : tracks.get(colorDragKey);
            if (track != null) {
                updateColorSlider(mouseX, track);
            }
        }
    }

    private void updateColorSlider(int mouseX, Rect track) {
        float fraction = Math.max(0F, Math.min(1F, (mouseX - track.x) / track.width));
        double value = colorDragMin + fraction * (colorDragMax - colorDragMin);
        if ("Speed".equals(colorDragKey)) {
            colorDragging.setChromaSpeed(value);
        } else if ("Saturation".equals(colorDragKey)) {
            colorDragging.setChromaSaturation((float) value);
        } else if ("Brightness".equals(colorDragKey)) {
            colorDragging.setChromaBrightness((float) value);
        } else if ("Spread".equals(colorDragKey)) {
            colorDragging.setChromaSpread((float) value);
        } else if ("Scroll".equals(colorDragKey)) {
            colorDragging.setScrollSpeed(value);
        }
        saveSettings();
    }

    private void updateSlider(Setting setting, int mouseX, Rect track) {
        SliderSetting slider = (SliderSetting) setting;
        float fraction = Math.max(0F, Math.min(1F, (mouseX - track.x) / track.width));
        slider.set(slider.getMin() + fraction * (slider.getMax() - slider.getMin()));
        saveSettings();
    }

    private void beginText(Setting setting, String value) {
        textEditing = setting;
        textBuffer.setLength(0);
        textBuffer.append(value);
    }

    private void applyText() {
        if (textEditing instanceof TextSetting) {
            ((TextSetting) textEditing).set(textBuffer.toString());
        } else if (textEditing instanceof LibraryImageSetting) {
            ((LibraryImageSetting) textEditing).set(textBuffer.toString());
        }
        saveSettings();
    }

    private void finishText() {
        applyText();
        textEditing = null;
    }

    private void saveSettings() {
        FuriahsVisuals.instance.getConfig().saveIfDirty();
    }

    private float height(Setting setting) {
        if (setting instanceof ColorSetting) {
            ColorSetting.Mode mode = ((ColorSetting) setting).getMode();
            return mode == ColorSetting.Mode.CHROMA ? 210F : (mode == ColorSetting.Mode.GRADIENT ? 142F : 92F);
        }
        if (setting instanceof ImageAssignmentSetting) {
            return 116F;
        }
        if (setting instanceof EnumSetSetting) {
            return 70F;
        }
        if (setting instanceof SliderSetting) {
            return 48F;
        }
        return 38F;
    }

    private static final class Rect {
        private final float x, y, width, height;

        private Rect(float x, float y, float width, float height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        private boolean contains(int mouseX, int mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        }
    }
}
