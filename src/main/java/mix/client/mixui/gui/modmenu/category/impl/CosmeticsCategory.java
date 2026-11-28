package mix.client.mixui.gui.modmenu.category.impl;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import mix.client.mixui.Mix;
import mix.client.mixui.MixAPI;
import mix.client.mixui.gui.modmenu.CategoryIslandRenderer;
import mix.client.mixui.gui.modmenu.CosmeticsPreviewRenderer;
import mix.client.mixui.gui.modmenu.CosmeticsPreviewRenderer.PreviewKind;
import mix.client.mixui.gui.modmenu.FuriahSettingsPanel;
import mix.client.mixui.gui.modmenu.GuiModMenu;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.gui.modmenu.category.Category;
import mix.client.mixui.gui.modmenu.category.CosmeticsTab;
import mix.client.mixui.management.cape.CapeCategory;
import mix.client.mixui.management.cape.CapeManager;
import mix.client.mixui.management.cape.impl.Cape;
import mix.client.mixui.management.cape.impl.CustomCape;
import mix.client.mixui.management.cape.impl.NormalCape;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.impl.WaveyCapesMod;
import mix.client.mixui.management.mods.settings.Setting;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;
import mix.client.mixui.management.mods.settings.impl.ColorSetting;
import mix.client.mixui.management.mods.settings.impl.ComboSetting;
import mix.client.mixui.management.mods.settings.impl.NumberSetting;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.ui.comp.Comp;
import mix.client.mixui.ui.comp.impl.CompComboBox;
import mix.client.mixui.ui.comp.impl.CompSlider;
import mix.client.mixui.ui.comp.impl.CompToggleButton;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.utils.SearchUtils;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.visuals.furiah.core.FuriahRuntime;
import mix.client.mixui.visuals.furiah.core.FuriahsVisuals;
import mix.client.mixui.visuals.furiah.module.Module;
import mix.client.mixui.visuals.furiah.module.ambience.AmbienceModule;
import mix.client.mixui.visuals.furiah.module.ambience.AmbientStyle;
import mix.client.mixui.visuals.furiah.module.glow.GlowModule;
import mix.client.mixui.visuals.furiah.module.hit.HitEffectModule;
import mix.client.mixui.visuals.furiah.module.hit.HitStyle;
import mix.client.mixui.visuals.furiah.module.kill.KillEffectsModule;
import mix.client.mixui.visuals.furiah.module.kill.KillStyle;
import mix.client.mixui.visuals.furiah.module.landing.LandingImpactModule;
import mix.client.mixui.visuals.furiah.module.landing.LandingStyle;
import mix.client.mixui.visuals.furiah.module.particles.ParticlesModule;
import mix.client.mixui.visuals.furiah.module.sky.SkyModule;
import mix.client.mixui.visuals.furiah.module.sky.SkyStyle;
import mix.client.mixui.visuals.furiah.module.targetaura.EffectType;
import mix.client.mixui.visuals.furiah.module.targetaura.TargetAuraModule;
import mix.client.mixui.visuals.furiah.module.trails.TrailStyle;
import mix.client.mixui.visuals.furiah.module.trails.TrailsModule;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponDef;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponsModule;
import mix.client.mixui.visuals.furiah.setting.PresetSetting;

public class CosmeticsCategory extends Category {

    private static final float MARGIN = 24F;
    private static final float CARD_GAP = 14F;
    private static final float CHIP_HEIGHT = 26F;
    private static final float CAPE_FILTER_HEIGHT = 22F;
    private static final float CAPE_CARD_TARGET_WIDTH = 160F;
    private static final int MODULE_COLUMNS = 3;
    private static final float MODULE_HEADER_HEIGHT = 82F;
    private static final float EFFECT_CARD_HEIGHT = 150F;
    private static final float EFFECT_PREVIEW_HEIGHT = 88F;

    private final CategoryIslandRenderer chipIsland = new CategoryIslandRenderer();
    private final FuriahSettingsPanel furiahSettings = new FuriahSettingsPanel();
    private final SimpleAnimation groupAnimation = new SimpleAnimation();
    private final Map<Setting, Comp> settingComponents = new HashMap<Setting, Comp>();
    private CosmeticsTab currentTab = CosmeticsTab.CAPE;
    private CapeCategory currentCapeCategory = CapeCategory.ALL;
    private Mod settingsMod;
    private float tabScroll;
    private List<EffectEntry> effectCache;
    private CosmeticsTab effectCacheTab;
    private String effectCacheSearch;

    public CosmeticsCategory(GuiModMenu parent) {
        super(parent, TranslateText.COSMETICS, Icon.SHOPPING, true);
    }

    @Override
    public void onShown() {
        chipIsland.reset();
        tabScroll = 0F;
        closeSettings();
    }

    @Override
    public void initGui() {
        currentCapeCategory = CapeCategory.ALL;
    }

    @Override
    public void initCategory() {
    }

    public void selectTab(CosmeticsTab tab) {
        if (tab == null) {
            return;
        }
        currentTab = tab;
        tabScroll = 0F;
        closeSettings();
        scroll.setScrollPosition(0);
    }

    public void showSettings(Mod mod) {
        furiahSettings.close();
        settingsMod = mod;
    }

    public void showSettings(Module module) {
        settingsMod = null;
        furiahSettings.open(module);
    }

    public void closeSettings() {
        settingsMod = null;
        furiahSettings.close();
    }

    @Override
    public boolean isSubPageOpen() {
        return settingsMod != null || furiahSettings.isOpen();
    }

    @Override
    public boolean isEscapeConsumed() {
        if (isSubPageOpen()) {
            closeSettings();
            return true;
        }
        return false;
    }

    @Override
    public void keyTyped(char typedChar, int keyCode) {
        if (furiahSettings.isOpen()) {
            furiahSettings.keyTyped(typedChar, keyCode);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Mix instance = Mix.getInstance();
        NanoVGManager nvg = instance.getNanoVGManager();
        AccentColor accent = instance.getColorManager().getCurrentColor();
        float chipStartX = getX() + MARGIN;
        float chipY = getY() + 10F;
        float chipRowWidth = getTabRowWidth(nvg);
        tabScroll = Math.max(0F, Math.min(getMaxTabScroll(nvg), tabScroll));
        boolean capeTab = currentTab == CosmeticsTab.CAPE;
        float headerY = CategoryIslandRenderer.contentTop(chipY, CHIP_HEIGHT);
        drawModuleHeader(nvg, accent, headerY, mouseX, mouseY);
        float filterY = headerY + MODULE_HEADER_HEIGHT + 8F;
        float listTop = capeTab ? filterY + CAPE_FILTER_HEIGHT + 12F
                : headerY + MODULE_HEADER_HEIGHT + 16F;
        float viewportHeight = getY() + getHeight() - 12F - listTop;

        nvg.save();
        nvg.scissor(getX(), listTop, getWidth(), viewportHeight);
        if (capeTab) {
            drawCapes(nvg, accent, mouseX, mouseY, listTop, chipStartX, chipY, chipRowWidth);
        } else {
            drawEffects(nvg, accent, mouseX, mouseY, listTop, partialTicks);
        }
        nvg.restore();

        if (capeTab) {
            drawCapeFilters(nvg, accent, chipStartX, filterY, mouseX, mouseY);
        }
        CategoryIslandRenderer.drawScrollFade(nvg, getX(), getWidth(), chipY,
                CHIP_HEIGHT, ModMenuTheme.surface());
        chipIsland.draw(nvg, chipStartX, chipY, chipRowWidth, CHIP_HEIGHT,
                getX() + getWidth() - MARGIN);
        drawTabs(nvg, accent, chipStartX, chipY, mouseX, mouseY);

        if (furiahSettings.isOpen()) {
            furiahSettings.draw(nvg, mouseX, mouseY, partialTicks,
                    getX(), getY(), getWidth(), getHeight());
        } else if (settingsMod != null) {
            drawSettings(nvg, mouseX, mouseY, partialTicks);
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (furiahSettings.isOpen()) {
            if (mouseButton == 0) {
                furiahSettings.mouseClicked(mouseX, mouseY, mouseButton);
            }
            return;
        }
        if (settingsMod != null) {
            if (mouseButton == 0) {
                settingsClicked(mouseX, mouseY);
            }
            return;
        }
        if (mouseButton == 1) {
            if (currentTab != CosmeticsTab.CAPE) {
                groupClicked(mouseX, mouseY, 1);
            }
            return;
        }
        if (mouseButton != 0) {
            return;
        }
        Mix instance = Mix.getInstance();
        NanoVGManager nvg = instance.getNanoVGManager();
        float chipX = getX() + MARGIN;
        float chipY = getY() + 10F;
        float rowWidth = getTabRowWidth(nvg);
        if (getMaxTabScroll(nvg) > 0F) {
            float leftX = chipX;
            float rightX = chipX + rowWidth - CHIP_HEIGHT;
            if (MouseUtils.isInside(mouseX, mouseY, leftX, chipY, CHIP_HEIGHT, CHIP_HEIGHT)) {
                tabScroll = Math.max(0F, tabScroll - 96F);
                return;
            }
            if (MouseUtils.isInside(mouseX, mouseY, rightX, chipY, CHIP_HEIGHT, CHIP_HEIGHT)) {
                tabScroll = Math.min(getMaxTabScroll(nvg), tabScroll + 96F);
                return;
            }
        }
        chipX -= tabScroll;
        for (CosmeticsTab tab : CosmeticsTab.values()) {
            float chipWidth = getTabWidth(nvg, tab);
            if (MouseUtils.isInside(mouseX, mouseY, chipX, chipY, chipWidth, CHIP_HEIGHT)
                    && mouseX >= getX() + MARGIN && mouseX <= getX() + MARGIN + rowWidth) {
                if (currentTab != tab) {
                    currentTab = tab;
                    tabScroll = 0F;
                    closeSettings();
                    scroll.setScrollPosition(0);
                }
                return;
            }
            chipX += chipWidth + 8F;
        }
        if (currentTab == CosmeticsTab.CAPE) {
            float filterX = getX() + MARGIN;
            float filterY = CategoryIslandRenderer.contentTop(chipY, CHIP_HEIGHT)
                    + MODULE_HEADER_HEIGHT + 8F;
            for (CapeCategory category : CapeCategory.values()) {
                float width = nvg.getTextWidth(category.getName(), 9.5F, Fonts.MEDIUM) + 24F;
                if (MouseUtils.isInside(mouseX, mouseY, filterX, filterY, width, CAPE_FILTER_HEIGHT)) {
                    currentCapeCategory = category;
                    scroll.setScrollPosition(0);
                    return;
                }
                filterX += width + 6F;
            }
            capeClicked(mouseX, mouseY);
        } else {
            groupClicked(mouseX, mouseY, 0);
        }
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
        furiahSettings.mouseReleased(mouseX, mouseY, mouseButton);
        for (Comp component : settingComponents.values()) {
            component.mouseReleased(mouseX, mouseY, mouseButton);
        }
    }

    private void drawTabs(NanoVGManager nvg, AccentColor accent, float startX, float y,
                          int mouseX, int mouseY) {
        float rowWidth = getTabRowWidth(nvg);
        float maxScroll = getMaxTabScroll(nvg);
        nvg.save();
        nvg.scissor(startX, y, rowWidth, CHIP_HEIGHT);
        nvg.translate(-tabScroll, 0F);
        float x = startX;
        for (CosmeticsTab tab : CosmeticsTab.values()) {
            float width = getTabWidth(nvg, tab);
            boolean selected = tab == currentTab;
            boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, y, width, CHIP_HEIGHT);
            if (selected) {
                nvg.drawGradientRoundedRect(x, y, width, CHIP_HEIGHT, CHIP_HEIGHT / 2F,
                        accent.getColor1(), accent.getColor2());
                nvg.drawText(tab.getIcon(), x + 10F, y + 8F, Color.WHITE, 10.5F, Fonts.ICON);
                nvg.drawText(tab.getName(), x + 27F, y + 8F, Color.WHITE, 10.5F, Fonts.MEDIUM);
            } else {
                nvg.drawRoundedRect(x, y, width, CHIP_HEIGHT, CHIP_HEIGHT / 2F,
                        hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainer());
                nvg.drawText(tab.getIcon(), x + 10F, y + 8F, ModMenuTheme.onSurfaceVariant(),
                        10.5F, Fonts.ICON);
                nvg.drawText(tab.getName(), x + 27F, y + 8F, ModMenuTheme.onSurfaceVariant(),
                        10.5F, Fonts.MEDIUM);
            }
            x += width + 8F;
        }
        nvg.restore();

        if (maxScroll > 0F) {
            float leftX = startX;
            float rightX = startX + rowWidth - CHIP_HEIGHT;
            nvg.drawRoundedRect(leftX, y, CHIP_HEIGHT, CHIP_HEIGHT, CHIP_HEIGHT / 2F,
                    ModMenuTheme.surfaceContainerHigh());
            nvg.drawCenteredText(Icon.ARROW_LEFT, leftX + CHIP_HEIGHT / 2F, y + 8F,
                    ModMenuTheme.onSurfaceVariant(), 10F, Fonts.ICON);
            nvg.drawRoundedRect(rightX, y, CHIP_HEIGHT, CHIP_HEIGHT, CHIP_HEIGHT / 2F,
                    ModMenuTheme.surfaceContainerHigh());
            nvg.drawCenteredText(Icon.ARROW_RIGHT, rightX + CHIP_HEIGHT / 2F, y + 8F,
                    ModMenuTheme.onSurfaceVariant(), 10F, Fonts.ICON);
        }
    }

    private void drawCapeFilters(NanoVGManager nvg, AccentColor accent, float startX, float y,
                                 int mouseX, int mouseY) {
        float x = startX;
        for (CapeCategory category : CapeCategory.values()) {
            float width = nvg.getTextWidth(category.getName(), 9.5F, Fonts.MEDIUM) + 24F;
            boolean selected = category == currentCapeCategory;
            boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, y, width, CAPE_FILTER_HEIGHT);
            nvg.drawRoundedRect(x, y, width, CAPE_FILTER_HEIGHT, CAPE_FILTER_HEIGHT / 2F,
                    selected ? ModMenuTheme.applyAlpha(accent.getColor1(), 55)
                            : (hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow()));
            nvg.drawCenteredText(category.getName(), x + width / 2F, y + 7F,
                    selected ? ModMenuTheme.onPrimaryContainer() : ModMenuTheme.onSurfaceVariant(),
                    9.5F, Fonts.MEDIUM);
            x += width + 6F;
        }
    }

    private void drawCapes(NanoVGManager nvg, AccentColor accent, int mouseX, int mouseY,
                           float cardsTop, float chipStartX, float chipY, float chipRowWidth) {
        CapeManager capeManager = Mix.getInstance().getCapeManager();
        int columns = getCapeColumns();
        float cardWidth = (getWidth() - MARGIN * 2F - CARD_GAP * (columns - 1)) / columns;
        float cardHeight = getCapeCardHeight(cardWidth);
        int visible = 0;
        for (Cape cape : capeManager.getCapes()) {
            if (!filterCape(cape)) {
                visible++;
            }
        }
        int rows = (visible + columns - 1) / columns;
        float contentHeight = rows == 0 ? 0F
                : rows * (cardHeight + CARD_GAP) - CARD_GAP;
        float viewportHeight = getY() + getHeight() - 12F - cardsTop;
        scroll.setMaxScroll(Math.max(0F, contentHeight - viewportHeight));
        int index = 0;
        for (Cape cape : capeManager.getCapes()) {
            if (filterCape(cape)) {
                continue;
            }
            int column = index % columns;
            int row = index / columns;
            float cardX = getX() + MARGIN + column * (cardWidth + CARD_GAP);
            float cardY = cardsTop + row * (cardHeight + CARD_GAP) + scroll.getValue();
            if (cardY + cardHeight < cardsTop
                    || cardY > getY() + getHeight() - 12F) {
                index++;
                continue;
            }
            boolean selected = cape.equals(capeManager.getCurrentCape());
            boolean hovered = MouseUtils.isInside(mouseX, mouseY, cardX, cardY,
                    cardWidth, cardHeight)
                    && !CategoryIslandRenderer.overIsland(mouseX, mouseY, chipStartX, chipY,
                    chipRowWidth, CHIP_HEIGHT);
            cape.getAnimation().setAnimation(selected ? 1F : 0F, 16);
            nvg.drawRoundedRect(cardX, cardY, cardWidth, cardHeight, 14,
                    hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
            float selectedValue = cape.getAnimation().getValue();
            if (selectedValue > 0.01F) {
                nvg.drawGradientOutlineRoundedRect(cardX, cardY, cardWidth, cardHeight, 14, 2F,
                        ColorUtils.applyAlpha(accent.getColor1(), (int) (selectedValue * 255)),
                        ColorUtils.applyAlpha(accent.getColor2(), (int) (selectedValue * 255)));
            }
            float sampleWidth = Math.min(cardWidth - 24F, (cardHeight - 46F) * (2F / 3F));
            float sampleHeight = sampleWidth * 1.5F;
            float sampleX = cardX + (cardWidth - sampleWidth) / 2F;
            float sampleY = cardY + 10F;
            if (cape instanceof NormalCape && ((NormalCape) cape).getSample() != null) {
                nvg.drawRoundedImage(((NormalCape) cape).getSample(), sampleX, sampleY,
                        sampleWidth, sampleHeight, 10F);
            } else if (cape instanceof CustomCape && ((CustomCape) cape).getSample() != null) {
                nvg.drawRoundedImage(((CustomCape) cape).getSample(), sampleX, sampleY,
                        sampleWidth, sampleHeight, 10F);
            }
            nvg.drawCenteredText(nvg.getLimitText(cape.getName(), 10.5F, Fonts.MEDIUM, cardWidth - 20F),
                    cardX + cardWidth / 2F, cardY + cardHeight - 28F,
                    ModMenuTheme.onSurface(), 10.5F, Fonts.MEDIUM);
            if (selectedValue > 0.01F) {
                float checkX = cardX + cardWidth - 30F;
                nvg.drawRoundedRect(checkX, cardY + 10F, 20F, 20F, 10F,
                        ModMenuTheme.applyAlpha(accent.getColor1(), (int) (selectedValue * 230)));
                nvg.drawCenteredText(Icon.CHECK, checkX + 10F, cardY + 14F,
                        new Color(255, 255, 255, (int) (selectedValue * 255)), 11, Fonts.ICON);
            }
            index++;
        }
    }

    private void drawModuleHeader(NanoVGManager nvg, AccentColor accent, float y,
                                  int mouseX, int mouseY) {
        Mod capeMod = getCapeMod();
        Module effect = getGroupModule();
        if (capeMod == null && effect == null) {
            return;
        }
        boolean enabled = isGroupEnabled();
        groupAnimation.setAnimation(enabled ? 1F : 0F, 16);
        float animation = groupAnimation.getValue();
        float x = getX() + MARGIN;
        float width = getWidth() - MARGIN * 2F;
        boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, y, width, MODULE_HEADER_HEIGHT);
        nvg.drawRoundedRect(x, y, width, MODULE_HEADER_HEIGHT, 16,
                hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
        if (animation > 0.01F) {
            nvg.drawGradientOutlineRoundedRect(x, y, width, MODULE_HEADER_HEIGHT, 16, 2F,
                    ColorUtils.applyAlpha(accent.getColor1(), (int) (animation * 255)),
                    ColorUtils.applyAlpha(accent.getColor2(), (int) (animation * 255)));
        }
        nvg.drawGradientRoundedRect(x + 16F, y + 16F, 44F, 44F, 14,
                ModMenuTheme.applyAlpha(accent.getColor1(), 220),
                ModMenuTheme.applyAlpha(accent.getColor2(), 220));
        nvg.drawCenteredText(currentTab.getIcon(), x + 38F, y + 29F, Color.WHITE, 19, Fonts.ICON);
        nvg.drawText(getGroupTitle(), x + 74F, y + 18F, ModMenuTheme.onSurface(), 15F, Fonts.DEMIBOLD);
        nvg.drawText(nvg.getLimitText(getGroupDescription(), 10F, Fonts.REGULAR, width - 250F),
                x + 74F, y + 44F, ModMenuTheme.onSurfaceVariant(), 10F, Fonts.REGULAR);
        float toggleX = x + width - 68F;
        float toggleY = y + MODULE_HEADER_HEIGHT - 34F;
        drawModuleToggle(nvg, accent, toggleX, toggleY, enabled, animation);
        float hintX = x + width - 190F;
        float hintY = y + MODULE_HEADER_HEIGHT - 28F;
        nvg.drawText(Icon.SETTINGS, hintX, hintY, ModMenuTheme.onSurfaceVariant(), 9F, Fonts.ICON);
        nvg.drawText(TranslateText.RIGHT_CLICK.getText(), hintX + 15F, hintY + 1F,
                ModMenuTheme.onSurfaceVariant(), 8F, Fonts.REGULAR);
    }

    private void drawEffects(NanoVGManager nvg, AccentColor accent, int mouseX, int mouseY,
                             float cardsTop, float partialTicks) {
        List<EffectEntry> effects = getEffects();
        int columns = MODULE_COLUMNS;
        float available = getWidth() - MARGIN * 2F;
        float cardWidth = (available - CARD_GAP * (columns - 1)) / columns;
        float startX = getX() + MARGIN;
        int rows = (effects.size() + columns - 1) / columns;
        float contentHeight = rows == 0 ? 0F
                : rows * (EFFECT_CARD_HEIGHT + CARD_GAP) - CARD_GAP;
        float viewportHeight = getY() + getHeight() - 12F - cardsTop;
        scroll.setMaxScroll(Math.max(0F, contentHeight - viewportHeight));
        double time = System.currentTimeMillis() / 1000.0D;
        for (int i = 0; i < effects.size(); i++) {
            EffectEntry effect = effects.get(i);
            int column = i % columns;
            int row = i / columns;
            float cardX = startX + column * (cardWidth + CARD_GAP);
            float cardY = cardsTop + row * (EFFECT_CARD_HEIGHT + CARD_GAP) + scroll.getValue();
            if (cardY + EFFECT_CARD_HEIGHT < cardsTop
                    || cardY > getY() + getHeight() - 12F) {
                continue;
            }
            boolean hovered = MouseUtils.isInside(mouseX, mouseY, cardX,
                    cardY, cardWidth, EFFECT_CARD_HEIGHT);
            boolean selected = effect.selected.getAsBoolean();
            nvg.drawRoundedRect(cardX, cardY, cardWidth, EFFECT_CARD_HEIGHT, 14,
                    hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
            if (selected) {
                nvg.drawGradientOutlineRoundedRect(cardX, cardY, cardWidth, EFFECT_CARD_HEIGHT,
                        14, 2F, accent.getColor1(), accent.getColor2());
            }
            float previewX = cardX + 8F;
            float previewY = cardY + 8F;
            float previewWidth = cardWidth - 16F;
            nvg.drawRoundedRect(previewX, previewY, previewWidth, EFFECT_PREVIEW_HEIGHT, 10F,
                    ModMenuTheme.surfaceContainerHighest());
            CosmeticsPreviewRenderer.draw(nvg, effect.preview, effect.color.get(), previewX,
                    previewY, previewWidth, EFFECT_PREVIEW_HEIGHT, time + i * 0.37D, selected);
            if (selected) {
                nvg.drawGradientRoundedRect(cardX + cardWidth - 30F, cardY + 16F, 18F, 18F, 9F,
                        accent.getColor1(), accent.getColor2());
                nvg.drawCenteredText(Icon.CHECK, cardX + cardWidth - 21F, cardY + 20F,
                        Color.WHITE, 9F, Fonts.ICON);
            }
            nvg.drawText(nvg.getLimitText(effect.name, 11F, Fonts.DEMIBOLD, cardWidth - 20F),
                    cardX + 10F, cardY + 105F, ModMenuTheme.onSurface(), 11F, Fonts.DEMIBOLD);
            nvg.drawText(nvg.getLimitText(effect.description, 8.5F, Fonts.REGULAR, cardWidth - 20F),
                    cardX + 10F, cardY + 126F, ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);
        }
    }

    private void drawModuleToggle(NanoVGManager nvg, AccentColor accent, float x, float y,
                                  boolean toggled, float animation) {
        nvg.drawRoundedRect(x, y, 48F, 20F, 10F, ModMenuTheme.surfaceContainerHighest());
        nvg.drawGradientRoundedRect(x, y, 48F, 20F, 10F,
                ModMenuTheme.applyAlpha(accent.getColor1(), (int) (animation * 255)),
                ModMenuTheme.applyAlpha(accent.getColor2(), (int) (animation * 255)));
        float circleX = x + 3F + animation * 25F;
        nvg.drawRoundedRect(circleX, y + 3F, 14F, 14F, 7F,
                toggled ? Color.WHITE : ModMenuTheme.onSurfaceVariant());
    }

    private void drawSettings(NanoVGManager nvg, int mouseX, int mouseY, float partialTicks) {
        ArrayList<Setting> settings = Mix.getInstance().getModManager().getSettingsByMod(settingsMod);
        if (settings == null) {
            settings = new ArrayList<Setting>();
        }
        float panelWidth = Math.min(460F, getWidth() - 40F);
        float panelHeight = Math.min(getHeight() - 40F, 112F + settings.size() * 54F);
        float panelX = getX() + (getWidth() - panelWidth) / 2F;
        float panelY = getY() + (getHeight() - panelHeight) / 2F;
        nvg.drawRoundedRect(getX(), getY(), getWidth(), getHeight(), 0,
                new Color(0, 0, 0, 115));
        nvg.drawRoundedRect(panelX, panelY, panelWidth, panelHeight, 18,
                ModMenuTheme.surfaceContainerLow());
        nvg.drawGradientOutlineRoundedRect(panelX, panelY, panelWidth, panelHeight, 18, 1.5F,
                ModMenuTheme.primaryContainer(), ModMenuTheme.primaryContainer());
        nvg.drawText(settingsMod.getName(), panelX + 20F, panelY + 20F,
                ModMenuTheme.onSurface(), 15F, Fonts.DEMIBOLD);
        nvg.drawText(TranslateText.SETTINGS.getText(), panelX + 20F, panelY + 42F,
                ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.REGULAR);
        nvg.drawRoundedRect(panelX + panelWidth - 38F, panelY + 16F, 22F, 22F, 8F,
                ModMenuTheme.surfaceContainerHigh());
        nvg.drawCenteredText(Icon.X, panelX + panelWidth - 27F, panelY + 21F,
                ModMenuTheme.onSurfaceVariant(), 10F, Fonts.ICON);
        if (settings.isEmpty()) {
            nvg.drawCenteredText(TranslateText.NO_SETTINGS.getText(), panelX + panelWidth / 2F,
                    panelY + 82F, ModMenuTheme.onSurfaceVariant(), 10F, Fonts.REGULAR);
            return;
        }
        for (int i = 0; i < settings.size(); i++) {
            Setting setting = settings.get(i);
            float rowY = panelY + 68F + i * 54F;
            nvg.drawText(setting.getName(), panelX + 20F, rowY + 4F,
                    ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.MEDIUM);
            Comp component = getSettingComponent(setting);
            if (setting instanceof BooleanSetting) {
                component.setX(panelX + panelWidth - 65F);
                component.setY(rowY);
            } else if (setting instanceof ComboSetting) {
                component.setX(panelX + panelWidth - 158F);
                component.setY(rowY);
            } else if (setting instanceof NumberSetting) {
                component.setX(panelX + 20F);
                component.setY(rowY + 23F);
                ((CompSlider) component).setWidth(panelWidth - 40F);
            }
            component.draw(mouseX, mouseY, partialTicks);
            if (setting instanceof ColorSetting) {
                drawColorPresets(nvg, (ColorSetting) setting, panelX + 20F, rowY + 23F,
                        mouseX, mouseY);
            }
        }
    }

    private void drawColorPresets(NanoVGManager nvg, ColorSetting setting, float x, float y,
                                  int mouseX, int mouseY) {
        for (int i = 0; i < 12; i++) {
            float swatchX = x + i * 22F;
            Color color = ColorUtils.applyAlpha(Color.getHSBColor(i / 12F, 0.78F, 1.0F),
                    setting.getAlpha());
            nvg.drawRoundedRect(swatchX, y, 18F, 14F, 4F,
                    MouseUtils.isInside(mouseX, mouseY, swatchX, y, 18F, 14F)
                            ? ModMenuTheme.mix(color, Color.WHITE, 0.25F) : color);
        }
    }

    private void settingsClicked(int mouseX, int mouseY) {
        ArrayList<Setting> settings = Mix.getInstance().getModManager().getSettingsByMod(settingsMod);
        if (settings == null) {
            settings = new ArrayList<Setting>();
        }
        float panelWidth = Math.min(460F, getWidth() - 40F);
        float panelHeight = Math.min(getHeight() - 40F, 112F + settings.size() * 54F);
        float panelX = getX() + (getWidth() - panelWidth) / 2F;
        float panelY = getY() + (getHeight() - panelHeight) / 2F;
        if (!MouseUtils.isInside(mouseX, mouseY, panelX, panelY, panelWidth, panelHeight)
                || MouseUtils.isInside(mouseX, mouseY, panelX + panelWidth - 38F,
                panelY + 16F, 22F, 22F)) {
            settingsMod = null;
            return;
        }
        for (int i = 0; i < settings.size(); i++) {
            Setting setting = settings.get(i);
            float rowY = panelY + 68F + i * 54F;
            Comp component = getSettingComponent(setting);
            if (setting instanceof BooleanSetting) {
                component.setX(panelX + panelWidth - 65F);
                component.setY(rowY);
            } else if (setting instanceof ComboSetting) {
                component.setX(panelX + panelWidth - 158F);
                component.setY(rowY);
            } else if (setting instanceof NumberSetting) {
                component.setX(panelX + 20F);
                component.setY(rowY + 23F);
                ((CompSlider) component).setWidth(panelWidth - 40F);
            }
            if (setting instanceof ColorSetting) {
                for (int swatch = 0; swatch < 12; swatch++) {
                    if (MouseUtils.isInside(mouseX, mouseY, panelX + 20F + swatch * 22F,
                            rowY + 23F, 18F, 14F)) {
                        ColorSetting colorSetting = (ColorSetting) setting;
                        colorSetting.setHue(swatch / 12F);
                        colorSetting.setSaturation(0.78F);
                        colorSetting.setBrightness(1.0F);
                        return;
                    }
                }
            } else {
                component.mouseClicked(mouseX, mouseY, 0);
            }
        }
    }

    private Comp getSettingComponent(Setting setting) {
        Comp component = settingComponents.get(setting);
        if (component == null) {
            if (setting instanceof BooleanSetting) {
                component = new CompToggleButton(0F, 0F, 0.9F, (BooleanSetting) setting);
            } else if (setting instanceof ComboSetting) {
                component = new CompComboBox(0F, 0F, 136F, (ComboSetting) setting);
            } else if (setting instanceof NumberSetting) {
                component = new CompSlider(0F, 0F, (NumberSetting) setting, 200F);
            } else {
                component = new Comp(0F, 0F);
            }
            settingComponents.put(setting, component);
        }
        return component;
    }

    private void capeClicked(int mouseX, int mouseY) {
        Mix instance = Mix.getInstance();
        MixAPI api = instance.getApi();
        CapeManager capeManager = instance.getCapeManager();
        int columns = getCapeColumns();
        float cardWidth = (getWidth() - MARGIN * 2F - CARD_GAP * (columns - 1)) / columns;
        float cardHeight = getCapeCardHeight(cardWidth);
        float headerY = CategoryIslandRenderer.contentTop(getY() + 10F, CHIP_HEIGHT);
        float filterY = headerY + MODULE_HEADER_HEIGHT + 8F;
        float cardsTop = filterY + CAPE_FILTER_HEIGHT + 12F;
        float listBottom = getY() + getHeight() - 12F;
        if (mouseY < cardsTop || mouseY > listBottom
                || !MouseUtils.isInside(mouseX, mouseY, getX(), cardsTop, getWidth(), listBottom - cardsTop)) {
            return;
        }
        int index = 0;
        for (Cape cape : capeManager.getCapes()) {
            if (filterCape(cape)) {
                continue;
            }
            int column = index % columns;
            int row = index / columns;
            float cardX = getX() + MARGIN + column * (cardWidth + CARD_GAP);
            float cardY = cardsTop + row * (cardHeight + CARD_GAP) + scroll.getValue();
            if (MouseUtils.isInside(mouseX, mouseY, cardX, cardY, cardWidth, cardHeight)) {
                if (cape.isPremium() && !api.isSpecialUser()) {
                    instance.getNotificationManager().post(TranslateText.ERROR,
                            TranslateText.PREMIUM_ONLY, NotificationType.ERROR);
                } else {
                    capeManager.setCurrentCape(cape);
                }
                return;
            }
            index++;
        }
    }

    private void groupClicked(int mouseX, int mouseY, int mouseButton) {
        Mod capeMod = getCapeMod();
        Module effect = getGroupModule();
        if (capeMod == null && effect == null) {
            return;
        }
        float headerY = CategoryIslandRenderer.contentTop(getY() + 10F, CHIP_HEIGHT);
        float headerX = getX() + MARGIN;
        float headerWidth = getWidth() - MARGIN * 2F;
        if (MouseUtils.isInside(mouseX, mouseY, headerX, headerY, headerWidth, MODULE_HEADER_HEIGHT)) {
            if (mouseButton == 1) {
                if (effect != null) {
                    showSettings(effect);
                } else {
                    showSettings(capeMod);
                }
            } else if (mouseButton == 0
                    && MouseUtils.isInside(mouseX, mouseY, headerX + headerWidth - 68F,
                    headerY + MODULE_HEADER_HEIGHT - 34F, 48F, 20F)) {
                toggleGroup();
            }
            return;
        }
        if (currentTab == CosmeticsTab.CAPE) {
            if (mouseButton == 1) {
                showSettings(capeMod);
            } else if (mouseButton == 0) {
                capeClicked(mouseX, mouseY);
            }
            return;
        }
        float cardsTop = headerY + MODULE_HEADER_HEIGHT + 16F;
        float listBottom = getY() + getHeight() - 12F;
        if (mouseY < cardsTop || mouseY > listBottom
                || !MouseUtils.isInside(mouseX, mouseY, getX(), cardsTop, getWidth(), listBottom - cardsTop)) {
            return;
        }
        List<EffectEntry> effects = getEffects();
        int columns = MODULE_COLUMNS;
        float available = getWidth() - MARGIN * 2F;
        float cardWidth = (available - CARD_GAP * (columns - 1)) / columns;
        float startX = getX() + MARGIN;
        for (int i = 0; i < effects.size(); i++) {
            EffectEntry effectEntry = effects.get(i);
            int column = i % columns;
            int row = i / columns;
            float cardX = startX + column * (cardWidth + CARD_GAP);
            float cardY = cardsTop + row * (EFFECT_CARD_HEIGHT + CARD_GAP) + scroll.getValue();
            if (!MouseUtils.isInside(mouseX, mouseY, cardX, cardY, cardWidth, EFFECT_CARD_HEIGHT)) {
                continue;
            }
            if (mouseButton == 1) {
                showSettings(effectEntry.settingsModule);
            } else if (mouseButton == 0) {
                effectEntry.select.run();
            }
            return;
        }
    }

    private Mod getCapeMod() {
        return currentTab == CosmeticsTab.CAPE
                ? Mix.getInstance().getModManager().getModByTranslateKey(TranslateText.WAVEY_CAPES.getKey())
                : null;
    }

    private Module getGroupModule() {
        switch (currentTab) {
            case TARGET_AURA: return FuriahRuntime.targetAura();
            case KILL_EFFECT: return FuriahRuntime.kill();
            case HIT_EFFECT: return FuriahRuntime.hit();
            case TRAIL: return FuriahRuntime.trails();
            case LANDING: return FuriahRuntime.landing();
            case AMBIENCE: return FuriahRuntime.ambience();
            case PARTICLES: return FuriahRuntime.particles();
            case WEAPONS: return FuriahRuntime.weapons();
            case GLOW: return FuriahRuntime.glow();
            case DYNAMIC_SKIES: return FuriahRuntime.sky();
            default: return null;
        }
    }

    private boolean isGroupEnabled() {
        if (currentTab == CosmeticsTab.CAPE) {
            Mod capeMod = getCapeMod();
            return capeMod != null && capeMod.isToggled();
        }
        Module module = getGroupModule();
        return module != null && module.isEnabled();
    }

    private void toggleGroup() {
        boolean enable = !isGroupEnabled();
        if (currentTab == CosmeticsTab.CAPE) {
            Mod capeMod = getCapeMod();
            if (capeMod != null) {
                capeMod.setToggled(enable);
            }
        } else {
            Module module = getGroupModule();
            if (module != null) {
                module.setEnabled(enable);
            }
        }
        FuriahsVisuals.instance.getConfig().saveIfDirty();
    }

    private String getGroupTitle() {
        if (currentTab == CosmeticsTab.CAPE) {
            Mod capeMod = getCapeMod();
            return capeMod == null ? currentTab.getName() : capeMod.getName();
        }
        Module module = getGroupModule();
        return module == null ? currentTab.getName() : module.getName();
    }

    private String getGroupDescription() {
        if (currentTab == CosmeticsTab.CAPE) {
            Mod capeMod = getCapeMod();
            return capeMod == null ? "" : capeMod.getDescription();
        }
        Module module = getGroupModule();
        return module == null ? "" : module.getDescription();
    }

    private List<EffectEntry> getEffects() {
        String search = getSearchBox().getText();
        if (effectCache != null && effectCacheTab == currentTab
                && effectCacheSearch.equals(search)) {
            return effectCache;
        }
        ArrayList<EffectEntry> effects = new ArrayList<EffectEntry>();
        switch (currentTab) {
            case TRAIL: {
                TrailsModule module = FuriahRuntime.trails();
                for (TrailStyle style : TrailStyle.values()) {
                    effects.add(new EffectEntry(style.displayName(), style.description(),
                            trailPreview(style), () -> new Color(module.getStyle(style).color.getDisplayColor(), true),
                            () -> module.style.get() == style, () -> selectTrail(module, style), getGroupModule()));
                }
                break;
            }
            case LANDING: {
                LandingImpactModule module = FuriahRuntime.landing();
                for (LandingStyle style : LandingStyle.values()) {
                    effects.add(new EffectEntry(style.displayName(), style.description(),
                            landingPreview(style), () -> new Color(module.getStyle(style).color.getDisplayColor(), true),
                            () -> module.style.get() == style, () -> selectLanding(module, style), getGroupModule()));
                }
                break;
            }
            case AMBIENCE: {
                AmbienceModule module = FuriahRuntime.ambience();
                for (AmbientStyle style : AmbientStyle.values()) {
                    effects.add(new EffectEntry(style.displayName(), style.description(),
                            ambiencePreview(style), () -> new Color(module.style(style).color.getDisplayColor(), true),
                            () -> module.editing.get() == style, () -> selectAmbience(module, style), getGroupModule()));
                }
                break;
            }
            case KILL_EFFECT: {
                KillEffectsModule module = FuriahRuntime.kill();
                for (KillStyle style : KillStyle.values()) {
                    effects.add(new EffectEntry(style.displayName(), style.description(),
                            killPreview(style), () -> new Color(module.getStyle(style).color.getDisplayColor(), true),
                            () -> module.style.get() == style, () -> selectKill(module, style), getGroupModule()));
                }
                break;
            }
            case HIT_EFFECT: {
                HitEffectModule module = FuriahRuntime.hit();
                for (HitStyle style : HitStyle.values()) {
                    effects.add(new EffectEntry(style.displayName(), style.description(),
                            hitPreview(style), () -> new Color(module.getStyle(style).color.getDisplayColor(), true),
                            () -> module.style.get() == style, () -> selectHit(module, style), getGroupModule()));
                }
                break;
            }
            case PARTICLES: {
                ParticlesModule module = FuriahRuntime.particles();
                for (ParticlesModule.Replacement replacement : ParticlesModule.Replacement.values()) {
                    effects.add(new EffectEntry(replacement.displayName(), replacement.description(),
                            particlePreview(replacement), () -> particleColor(replacement),
                            () -> module.replacement.get() == replacement,
                            () -> selectParticle(module, replacement), getGroupModule()));
                }
                break;
            }
            case TARGET_AURA: {
                TargetAuraModule module = FuriahRuntime.targetAura();
                for (EffectType type : EffectType.values()) {
                    effects.add(new EffectEntry(type.displayName(), type.description(),
                            PreviewKind.TARGET_AURA,
                            () -> new Color(module.getEffect(type).color.getDisplayColor(), true),
                            () -> module.effect.get() == type,
                            () -> {
                                module.effect.set(type);
                                saveVisual(module);
                            }, getGroupModule()));
                }
                break;
            }
            case GLOW: {
                GlowModule module = FuriahRuntime.glow();
                for (PresetSetting.Chip preset : module.glowPresets()) {
                    effects.add(new EffectEntry(preset.name, preset.description,
                            PreviewKind.GLOW_EDGE,
                            () -> new Color(preset.colorA, true),
                            () -> preset.id.equals(module.currentGlowPreset()),
                            () -> {
                                module.applyGlowPreset(preset.id);
                                saveVisual(module);
                            }, getGroupModule()));
                }
                break;
            }
            case WEAPONS: {
                WeaponsModule module = FuriahRuntime.weapons();
                for (WeaponDef weapon : module.weapons()) {
                    effects.add(new EffectEntry(weapon.name, weapon.description,
                            weaponPreview(weapon.category),
                            () -> new Color(weapon.accentColor, true),
                            () -> weapon.id.equals(module.selectedWeaponId()),
                            () -> {
                                module.equipWeapon(weapon.id);
                                saveVisual(module);
                            }, getGroupModule()));
                }
                break;
            }
            case DYNAMIC_SKIES: {
                SkyModule module = FuriahRuntime.sky();
                for (SkyStyle style : SkyStyle.values()) {
                    effects.add(new EffectEntry(style.displayName(), style.description(),
                            PreviewKind.DYNAMIC_SKY,
                            () -> new Color(style.colorA, true),
                            () -> module.style.get() == style,
                            () -> {
                                module.style.set(style);
                                saveVisual(module);
                            }, getGroupModule()));
                }
                break;
            }
            default:
                break;
        }
        if (!search.isEmpty()) {
            for (int i = effects.size() - 1; i >= 0; i--) {
                EffectEntry effect = effects.get(i);
                if (!SearchUtils.isSimillar(effect.name, search)
                        && !SearchUtils.isSimillar(effect.description, search)) {
                    effects.remove(i);
                }
            }
        }
        effectCache = effects;
        effectCacheTab = currentTab;
        effectCacheSearch = search;
        return effects;
    }

    private void selectTrail(TrailsModule module, TrailStyle style) {
        module.style.set(style);
        if (!module.combine.get()) {
            for (TrailStyle other : TrailStyle.values()) {
                module.getStyle(other).on.set(other == style);
            }
        }
        module.getStyle(style).on.set(true);
        saveVisual(module);
    }

    private void selectLanding(LandingImpactModule module, LandingStyle style) {
        module.style.set(style);
        saveVisual(module);
    }

    private void selectAmbience(AmbienceModule module, AmbientStyle style) {
        module.editing.set(style);
        for (AmbientStyle other : AmbientStyle.values()) {
            module.style(other).setEnabled(other == style);
        }
        saveVisual(module);
    }

    private void selectParticle(ParticlesModule module, ParticlesModule.Replacement replacement) {
        module.replacement.set(replacement);
        saveVisual(module);
    }

    private void selectKill(KillEffectsModule module, KillStyle style) {
        module.style.set(style);
        saveVisual(module);
    }

    private void selectHit(HitEffectModule module, HitStyle style) {
        module.style.set(style);
        saveVisual(module);
    }

    private void saveVisual(Module module) {
        FuriahsVisuals.instance.getConfig().saveIfDirty();
    }

    private PreviewKind weaponPreview(WeaponDef.Category category) {
        switch (category) {
            case VANILLA: return PreviewKind.WEAPON_VANILLA;
            case KNIVES: return PreviewKind.WEAPON_KNIFE;
            case SWORDS: return PreviewKind.WEAPON_SWORD;
            case POLEARMS: return PreviewKind.WEAPON_POLEARM;
            case AXES_HAMMERS: return PreviewKind.WEAPON_HAMMER;
            case BOWS: return PreviewKind.WEAPON_BOW;
            case MODERN: return PreviewKind.WEAPON_MODERN;
            case MAGIC: return PreviewKind.WEAPON_MAGIC;
            default: return PreviewKind.WEAPON_IMPORTED;
        }
    }

    private PreviewKind trailPreview(TrailStyle style) {
        switch (style) {
            case RIBBON: return PreviewKind.TRAIL_RIBBON;
            case COMET: return PreviewKind.TRAIL_COMET;
            case FOOTPRINTS: return PreviewKind.TRAIL_FOOTPRINTS;
            case AFTERIMAGE: return PreviewKind.TRAIL_AFTERIMAGE;
            case EMBERS: return PreviewKind.TRAIL_EMBERS;
            case SMOKE: return PreviewKind.TRAIL_SMOKE;
            case LIGHT_WALL: return PreviewKind.TRAIL_LIGHT_WALL;
            case HELIX: return PreviewKind.TRAIL_HELIX;
            case LIGHTNING: return PreviewKind.TRAIL_LIGHTNING;
            case STARDUST: return PreviewKind.TRAIL_STARDUST;
            case SPEED_LINES: return PreviewKind.TRAIL_SPEED_LINES;
            case ICONS: return PreviewKind.TRAIL_ICONS;
            case ROSE_PATH: return PreviewKind.TRAIL_ROSE_PATH;
            case BRUSHSTROKE: return PreviewKind.TRAIL_BRUSHSTROKE;
            case PAPER_TRAIL: return PreviewKind.TRAIL_PAPER_TRAIL;
            case STAINED_GLASS: return PreviewKind.TRAIL_STAINED_GLASS;
            case DATAMOSH: return PreviewKind.TRAIL_DATAMOSH;
            case MERCURY: return PreviewKind.TRAIL_MERCURY;
            case WRAITH: return PreviewKind.TRAIL_WRAITH;
            case COGS: return PreviewKind.TRAIL_COGS;
            case CARD_TRAIL: return PreviewKind.TRAIL_CARD_TRAIL;
            case DOODLE_LINE: return PreviewKind.TRAIL_DOODLE_LINE;
            case GILDED_CHAIN: return PreviewKind.TRAIL_GILDED_CHAIN;
            case CARTOON_DUST: return PreviewKind.TRAIL_CARTOON_DUST;
            default: return PreviewKind.TRAIL_RIBBON;
        }
    }

    private PreviewKind landingPreview(LandingStyle style) {
        switch (style) {
            case JUMP_CIRCLES: return PreviewKind.LANDING_JUMP_CIRCLES;
            case NEURAL_NET: return PreviewKind.LANDING_NEURAL_NET;
            case XRAY_SCAN: return PreviewKind.LANDING_XRAY_SCAN;
            case HEX_PULSE: return PreviewKind.LANDING_HEX_PULSE;
            case WARP_DOME: return PreviewKind.LANDING_WARP_DOME;
            case DUST_RING: return PreviewKind.LANDING_DUST_RING;
            case ENERGY_FISSURES: return PreviewKind.LANDING_ENERGY_FISSURES;
            case SEAL_STAMP: return PreviewKind.LANDING_SEAL_STAMP;
            case LIGHT_PILLAR: return PreviewKind.LANDING_LIGHT_PILLAR;
            case FEATHER_FALL: return PreviewKind.LANDING_FEATHER_FALL;
            case LIQUID_RIPPLE: return PreviewKind.LANDING_LIQUID_RIPPLE;
            case SPARKLE_BURST: return PreviewKind.LANDING_SPARKLE_BURST;
            case BRAMBLE_BLOOM: return PreviewKind.LANDING_BRAMBLE_BLOOM;
            case INK_BLOT: return PreviewKind.LANDING_INK_BLOT;
            case POP_UP: return PreviewKind.LANDING_POP_UP;
            case CATHEDRAL_LIGHT: return PreviewKind.LANDING_CATHEDRAL_LIGHT;
            case BAD_SECTOR: return PreviewKind.LANDING_BAD_SECTOR;
            case CHROME_SPLASH: return PreviewKind.LANDING_CHROME_SPLASH;
            case SHADOW_POOL: return PreviewKind.LANDING_SHADOW_POOL;
            case CLOCKFACE: return PreviewKind.LANDING_CLOCKFACE;
            case CARD_SPREAD: return PreviewKind.LANDING_CARD_SPREAD;
            case SKETCH_RINGS: return PreviewKind.LANDING_SKETCH_RINGS;
            case CHAIN_SLAM: return PreviewKind.LANDING_CHAIN_SLAM;
            case THUD: return PreviewKind.LANDING_THUD;
            default: return PreviewKind.LANDING_JUMP_CIRCLES;
        }
    }

    private PreviewKind ambiencePreview(AmbientStyle style) {
        switch (style) {
            case WIND: return PreviewKind.AMBIENCE_WIND;
            case COMET_SPARKS: return PreviewKind.AMBIENCE_COMET_SPARKS;
            case SNOWFALL: return PreviewKind.AMBIENCE_SNOWFALL;
            case WIRE_CRYSTALS: return PreviewKind.AMBIENCE_WIRE_CRYSTALS;
            case CIRCUIT_LINES: return PreviewKind.AMBIENCE_CIRCUIT_LINES;
            case FIREFLIES: return PreviewKind.AMBIENCE_FIREFLIES;
            case EMBERS: return PreviewKind.AMBIENCE_EMBERS;
            case BOKEH: return PreviewKind.AMBIENCE_BOKEH;
            case PETALS: return PreviewKind.AMBIENCE_PETALS;
            case PLEXUS: return PreviewKind.AMBIENCE_PLEXUS;
            case GROUND_MIST: return PreviewKind.AMBIENCE_GROUND_MIST;
            case AURORA: return PreviewKind.AMBIENCE_AURORA;
            default: return PreviewKind.AMBIENCE_WIND;
        }
    }

    private PreviewKind killPreview(KillStyle style) {
        switch (style) {
            case RAGDOLL: return PreviewKind.KILL_RAGDOLL;
            case DECAPITATION: return PreviewKind.KILL_DECAPITATION;
            case BEAM: return PreviewKind.KILL_BEAM;
            case SHOCKWAVE: return PreviewKind.KILL_SHOCKWAVE;
            case DISINTEGRATE: return PreviewKind.KILL_DISINTEGRATE;
            case SLICE: return PreviewKind.KILL_SLICE;
            case SHATTER: return PreviewKind.KILL_SHATTER;
            case SOUL_ASCEND: return PreviewKind.KILL_SOUL_ASCEND;
            case BLACK_HOLE: return PreviewKind.KILL_BLACK_HOLE;
            case DEREZZ: return PreviewKind.KILL_DEREZZ;
            case FIREWORK: return PreviewKind.KILL_FIREWORK;
            case TOMBSTONE: return PreviewKind.KILL_TOMBSTONE;
            case OVERGROWTH: return PreviewKind.KILL_OVERGROWTH;
            case INK_WASH: return PreviewKind.KILL_INK_WASH;
            case FOLD_AWAY: return PreviewKind.KILL_FOLD_AWAY;
            case SANCTIFY: return PreviewKind.KILL_SANCTIFY;
            case SIGNAL_LOST: return PreviewKind.KILL_SIGNAL_LOST;
            case MELTDOWN: return PreviewKind.KILL_MELTDOWN;
            case CONSUMED: return PreviewKind.KILL_CONSUMED;
            case WIND_DOWN: return PreviewKind.KILL_WIND_DOWN;
            case FATE_CARD: return PreviewKind.KILL_FATE_CARD;
            case ERASED: return PreviewKind.KILL_ERASED;
            case CHAINED: return PreviewKind.KILL_CHAINED;
            case KNOCKOUT: return PreviewKind.KILL_KNOCKOUT;
            default: return PreviewKind.KILL_RAGDOLL;
        }
    }

    private PreviewKind hitPreview(HitStyle style) {
        switch (style) {
            case VORTEX: return PreviewKind.HIT_VORTEX;
            case BLOCK_BURST: return PreviewKind.HIT_BLOCK_BURST;
            case WARP_BUBBLE: return PreviewKind.HIT_WARP_BUBBLE;
            case CRESCENT_SLASH: return PreviewKind.HIT_CRESCENT_SLASH;
            case SHOCKWAVE_CONE: return PreviewKind.HIT_SHOCKWAVE_CONE;
            case SPARK_SPRAY: return PreviewKind.HIT_SPARK_SPRAY;
            case GLASS_SHATTER: return PreviewKind.HIT_GLASS_SHATTER;
            case HEX_SHIELD: return PreviewKind.HIT_HEX_SHIELD;
            case ARC_LIGHTNING: return PreviewKind.HIT_ARC_LIGHTNING;
            case ICON_BURST: return PreviewKind.HIT_ICON_BURST;
            case SOUL_KNOCK: return PreviewKind.HIT_SOUL_KNOCK;
            case PIERCE: return PreviewKind.HIT_PIERCE;
            case THORN_LASH: return PreviewKind.HIT_THORN_LASH;
            case INK_SLASH: return PreviewKind.HIT_INK_SLASH;
            case PAPER_BURST: return PreviewKind.HIT_PAPER_BURST;
            case MOSAIC: return PreviewKind.HIT_MOSAIC;
            case CORRUPT: return PreviewKind.HIT_CORRUPT;
            case QUICKSILVER: return PreviewKind.HIT_QUICKSILVER;
            case SHADOW_BURST: return PreviewKind.HIT_SHADOW_BURST;
            case GEAR_BURST: return PreviewKind.HIT_GEAR_BURST;
            case CARD_FLURRY: return PreviewKind.HIT_CARD_FLURRY;
            case SCRIBBLE: return PreviewKind.HIT_SCRIBBLE;
            case SHACKLE: return PreviewKind.HIT_SHACKLE;
            case POW: return PreviewKind.HIT_POW;
            default: return PreviewKind.HIT_VORTEX;
        }
    }

    private PreviewKind particlePreview(ParticlesModule.Replacement replacement) {
        switch (replacement) {
            case NONE: return PreviewKind.PARTICLE_NONE;
            case HEARTS: return PreviewKind.PARTICLE_HEART;
            case FLAMES: return PreviewKind.PARTICLE_FLAME;
            case REDSTONE: return PreviewKind.PARTICLE_REDSTONE;
            case NOTES: return PreviewKind.PARTICLE_NOTE;
            case HAPPY_VILLAGER: return PreviewKind.PARTICLE_VILLAGER_HAPPY;
            case ANGRY_VILLAGER: return PreviewKind.PARTICLE_VILLAGER_ANGRY;
            case WITCH_MAGIC: return PreviewKind.PARTICLE_WITCH_MAGIC;
            case SPELL: return PreviewKind.PARTICLE_SPELL;
            case LAVA: return PreviewKind.PARTICLE_LAVA;
            case SNOWBALL: return PreviewKind.PARTICLE_SNOWBALL;
            case CLOUD: return PreviewKind.PARTICLE_CLOUD;
            case FIREWORK_SPARK: return PreviewKind.PARTICLE_FIREWORK;
            case PORTAL: return PreviewKind.PARTICLE_PORTAL;
            default: return PreviewKind.PARTICLE_NONE;
        }
    }

    private Color particleColor(ParticlesModule.Replacement replacement) {
        switch (replacement) {
            case HEARTS: return new Color(255, 95, 125);
            case FLAMES: return new Color(255, 145, 45);
            case REDSTONE: return new Color(255, 55, 65);
            case NOTES: return new Color(145, 95, 220);
            case HAPPY_VILLAGER: return new Color(95, 220, 120);
            case ANGRY_VILLAGER: return new Color(245, 85, 65);
            case WITCH_MAGIC: return new Color(180, 90, 220);
            case SPELL: return new Color(235, 220, 255);
            case LAVA: return new Color(255, 110, 25);
            case SNOWBALL: return new Color(225, 242, 255);
            case CLOUD: return new Color(225, 230, 238);
            case FIREWORK_SPARK: return new Color(255, 215, 95);
            case PORTAL: return new Color(145, 80, 220);
            default: return new Color(255, 205, 90);
        }
    }

    private static final class EffectEntry {
        private final String name;
        private final String description;
        private final PreviewKind preview;
        private final Supplier<Color> color;
        private final BooleanSupplier selected;
        private final Runnable select;
        private final Module settingsModule;

        private EffectEntry(String name, String description, PreviewKind preview,
                            Supplier<Color> color, BooleanSupplier selected,
                            Runnable select, Module settingsModule) {
            this.name = name;
            this.description = description;
            this.preview = preview;
            this.color = color;
            this.selected = selected;
            this.select = select;
            this.settingsModule = settingsModule;
        }
    }

    private float getTabRowWidth(NanoVGManager nvg) {
        float width = 0F;
        for (CosmeticsTab tab : CosmeticsTab.values()) {
            width += getTabWidth(nvg, tab) + 8F;
        }
        return Math.min(width - 8F, getWidth() - MARGIN * 2F);
    }

    private float getMaxTabScroll(NanoVGManager nvg) {
        float width = 0F;
        for (CosmeticsTab tab : CosmeticsTab.values()) {
            width += getTabWidth(nvg, tab) + 8F;
        }
        return Math.max(0F, width - 8F - (getWidth() - MARGIN * 2F));
    }

    private float getTabWidth(NanoVGManager nvg, CosmeticsTab tab) {
        return nvg.getTextWidth(tab.getName(), 10.5F, Fonts.MEDIUM) + 40F;
    }

    private int getCapeColumns() {
        return Math.max(1, (int) ((getWidth() - MARGIN * 2F + CARD_GAP) / CAPE_CARD_TARGET_WIDTH));
    }

    private int getModuleColumns(int moduleCount) {
        return MODULE_COLUMNS;
    }

    private float getCapeCardHeight(float cardWidth) {
        return cardWidth * 1.26F + 40F;
    }

    private boolean filterCape(Cape cape) {
        if (currentCapeCategory != CapeCategory.ALL && currentCapeCategory != cape.getCategory()) {
            return true;
        }
        String search = getSearchBox().getText();
        return !search.isEmpty() && !SearchUtils.isSimillar(cape.getName(), search);
    }
}
