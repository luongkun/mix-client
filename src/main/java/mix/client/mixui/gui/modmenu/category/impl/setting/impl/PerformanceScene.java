package mix.client.mixui.gui.modmenu.category.impl.setting.impl;

import java.awt.Color;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.gui.modmenu.category.impl.SettingCategory;
import mix.client.mixui.gui.modmenu.category.impl.setting.SettingScene;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.impl.BorderlessFullscreenMod;
import mix.client.mixui.management.mods.impl.EntityCullingMod;
import mix.client.mixui.management.mods.impl.GlobalSettingsMod;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.render.GlassSurface;

/**
 * Settings scene for General & Performance toggles:
 * Left Hand Mode, Borderless Fullscreen, Entity Culling, and HUD Caching.
 */
public class PerformanceScene extends SettingScene {

    private static final float CARD_H = 62.0F;
    private static final float CARD_GAP = 10.0F;
    private static final float TOGGLE_W = 36.0F;
    private static final float TOGGLE_H = 18.0F;

    private final SimpleAnimation[] anims = new SimpleAnimation[] {
            new SimpleAnimation(), new SimpleAnimation(), new SimpleAnimation(), new SimpleAnimation()
    };

    public PerformanceScene(SettingCategory parent) {
        super(parent, TranslateText.GENERAL_PERFORMANCE, TranslateText.GENERAL_PERFORMANCE_DESCRIPTION, Icon.CPU);
    }

    private boolean isRowEnabled(int index) {
        switch (index) {
            case 0:
                return GlobalSettingsMod.getInstance() != null && GlobalSettingsMod.getInstance().isLeftHandMode();
            case 1:
                return BorderlessFullscreenMod.getInstance() != null && BorderlessFullscreenMod.getInstance().isToggled();
            case 2:
                return EntityCullingMod.getInstance() != null && EntityCullingMod.getInstance().isToggled();
            case 3:
                return GlobalSettingsMod.getInstance() != null && GlobalSettingsMod.getInstance().isHudCaching();
            default:
                return false;
        }
    }

    private void toggleRow(int index) {
        switch (index) {
            case 0:
                if (GlobalSettingsMod.getInstance() != null) {
                    GlobalSettingsMod.getInstance().getLeftHandModeSetting()
                            .setToggled(!GlobalSettingsMod.getInstance().isLeftHandMode());
                }
                break;
            case 1:
                if (BorderlessFullscreenMod.getInstance() != null) {
                    BorderlessFullscreenMod.getInstance().toggle();
                }
                break;
            case 2:
                if (EntityCullingMod.getInstance() != null) {
                    EntityCullingMod.getInstance().toggle();
                }
                break;
            case 3:
                if (GlobalSettingsMod.getInstance() != null) {
                    GlobalSettingsMod.getInstance().getHudCachingSetting()
                            .setToggled(!GlobalSettingsMod.getInstance().isHudCaching());
                }
                break;
            default:
                break;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Mix instance = Mix.getInstance();
        NanoVGManager nvg = instance.getNanoVGManager();
        AccentColor accent = instance.getColorManager().getCurrentColor();

        float x = this.getX();
        float y = this.getY();
        float width = this.getWidth();

        String[] titles = new String[] {
                TranslateText.LEFT_HAND_MODE.getText(),
                TranslateText.BORDERLESS_FULSCREEN.getText(),
                TranslateText.ENTITY_CULLING.getText(),
                TranslateText.HUD_CACHING.getText()
        };
        String[] descriptions = new String[] {
                "Render your first-person hand and held item on the left side.",
                "Borderless windowed fullscreen for instant Alt-Tab without flicker.",
                "Skip rendering hidden entities & block entities behind walls.",
                "Cache 2D HUD modules into a framebuffer (30 Hz) to boost FPS."
        };

        for (int i = 0; i < titles.length; i++) {
            float cy = y + i * (CARD_H + CARD_GAP);
            boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, cy, width, CARD_H);
            boolean on = isRowEnabled(i);

            GlassSurface.draw(nvg, x, cy, width, CARD_H, DesignTokens.RADIUS_CARD, hovered ? 1.0F : 0.0F, 0.0F);

            nvg.drawText(titles[i], x + 16.0F, cy + 14.0F, ModMenuTheme.onSurface(), 11.5F, Fonts.MEDIUM);
            nvg.drawText(descriptions[i], x + 16.0F, cy + 34.0F, ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);

            float tx = x + width - TOGGLE_W - 18.0F;
            float ty = cy + (CARD_H - TOGGLE_H) * 0.5F;

            anims[i].setAnimation(on ? 1.0F : 0.0F, 14);
            float t = anims[i].getValue();
            float r = TOGGLE_H * 0.5F;

            nvg.drawRoundedRect(tx, ty, TOGGLE_W, TOGGLE_H, r, ModMenuTheme.surfaceContainerHighest());
            if (t > 0.01F) {
                nvg.drawGradientRoundedRect(tx, ty, TOGGLE_W, TOGGLE_H, r,
                        ColorUtils.applyAlpha(accent.getColor1(), (int) (t * 255)),
                        ColorUtils.applyAlpha(accent.getColor2(), (int) (t * 255)));
            }
            nvg.drawOutlineRoundedRect(tx, ty, TOGGLE_W, TOGGLE_H, r, 0.85F,
                    ModMenuTheme.mix(ModMenuTheme.outline(), ModMenuTheme.primaryBorder(165), t));

            float knobSize = 12.0F;
            float knobX = tx + 3.0F + t * (TOGGLE_W - knobSize - 6.0F);
            float knobY = ty + (TOGGLE_H - knobSize) * 0.5F;
            Color offThumb = ModMenuTheme.isDark() ? new Color(204, 212, 224) : new Color(120, 126, 138);
            nvg.drawRoundedRect(knobX, knobY, knobSize, knobSize, knobSize * 0.5F,
                    on ? Color.WHITE : offThumb);
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return;
        }
        float x = this.getX();
        float y = this.getY();
        float width = this.getWidth();

        for (int i = 0; i < 4; i++) {
            float cy = y + i * (CARD_H + CARD_GAP);
            if (MouseUtils.isInside(mouseX, mouseY, x, cy, width, CARD_H)) {
                toggleRow(i);
                return;
            }
        }
    }
}
