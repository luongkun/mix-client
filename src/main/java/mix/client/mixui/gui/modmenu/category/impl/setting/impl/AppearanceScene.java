package mix.client.mixui.gui.modmenu.category.impl.setting.impl;

import java.awt.Color;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.gui.modmenu.category.impl.SettingCategory;
import mix.client.mixui.gui.modmenu.category.impl.setting.SettingScene;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.color.ColorManager;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.impl.GlobalSettingsMod;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.ui.comp.impl.CompComboBox;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.mouse.Scroll;
import mix.client.mixui.utils.render.GlassSurface;

public class AppearanceScene extends SettingScene {

 private Scroll scroll = new Scroll();
 private CompComboBox modTheme;
 private CompComboBox hudStyle;

 public AppearanceScene(SettingCategory parent) {
 super(parent, TranslateText.APPEARANCE, TranslateText.APPEARANCE_DESCRIPTION, Icon.MONITOR);
 }

 @Override
 public void initGui() {
 modTheme = new CompComboBox(150, GlobalSettingsMod.getInstance().getModThemeSetting());
 hudStyle = new CompComboBox(150, GlobalSettingsMod.getInstance().getHudStyleSetting());
 }

 @Override
 public void drawScreen(int mouseX, int mouseY, float partialTicks) {

 Mix instance = Mix.getInstance();
 NanoVGManager nvg = instance.getNanoVGManager();
 ColorManager colorManager = instance.getColorManager();
 AccentColor currentColor = colorManager.getCurrentColor();

 float x = this.getX();
 float y = this.getY();
 float width = this.getWidth();

 // Accent colours
 float accentY = y;
 GlassSurface.draw(nvg, x, accentY, width, 104F, DesignTokens.RADIUS_CARD, 0F, 0F);
 nvg.drawText(TranslateText.ACCENT_COLOR.getText(), x + 16F, accentY + 13F,
 ModMenuTheme.onSurface(), 11.5F, Fonts.MEDIUM);

 float viewportX = x + 10F;
 float viewportY = accentY + 36F;
 float viewportWidth = width - 20F;
 float viewportHeight = 54F;

 int colorCount = colorManager.getColors().size();
 scroll.setMaxScroll(Math.max(0, colorCount * 44F - 4F - viewportWidth));

 if(MouseUtils.isInside(mouseX, mouseY, viewportX, viewportY, viewportWidth, viewportHeight)) {
 scroll.onScroll();
 }
 scroll.onAnimation();

 nvg.save();
 nvg.scissor(viewportX, viewportY, viewportWidth, viewportHeight);
 nvg.translate(scroll.getValue(), 0);

 float offsetX = 0;

 for(AccentColor c : colorManager.getColors()) {

 float circleX = x + 16F + offsetX;
 float circleY = accentY + 44F;
 boolean hovered = MouseUtils.isInside(mouseX, mouseY, circleX + scroll.getValue(), circleY, 36F, 36F);

 c.getAnimation().setAnimation(c.equals(currentColor) ? 1.0F : 0.0F, 16);

 nvg.drawGradientRoundedRect(circleX, circleY, 36F, 36F, 18F, c.getColor1(), c.getColor2());

 float selected = c.getAnimation().getValue();

 if(selected > 0.01F) {
 nvg.drawOutlineRoundedRect(circleX - 2F, circleY - 2F, 40F, 40F, 20F, 1.4F,
 ColorUtils.applyAlpha(currentColor.getInterpolateColor(), (int) (selected * 255)));
 nvg.drawCenteredText(Icon.CHECK, circleX + 18F, circleY + 10F,
 new Color(255, 255, 255, (int) (selected * 255)), 14, Fonts.ICON);
 }else if(hovered) {
 nvg.drawOutlineRoundedRect(circleX - 2F, circleY - 2F, 40F, 40F, 20F, 1F,
 ModMenuTheme.outline());
 }

 offsetX += 44F;
 }

 nvg.restore();

 // HUD theme
 float hudY = accentY + 116F;
 GlassSurface.draw(nvg, x, hudY, width, 64F, DesignTokens.RADIUS_CARD, 0F, 0F);
 nvg.drawText(TranslateText.HUD_THEME.getText(), x + 16F, hudY + 15F,
 ModMenuTheme.onSurface(), 11.5F, Fonts.MEDIUM);
 nvg.drawText(TranslateText.APPEARANCE_DESCRIPTION.getText(), x + 16F, hudY + 35F,
 ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);

 modTheme.setX(x + width - 166F);
 modTheme.setY(hudY + 24F);
 modTheme.draw(mouseX, mouseY, partialTicks);

 // HUD style (Radius vs Vanilla square box)
 float styleY = hudY + 76F;
 GlassSurface.draw(nvg, x, styleY, width, 64F, DesignTokens.RADIUS_CARD, 0F, 0F);
 nvg.drawText(TranslateText.HUD_STYLE.getText(), x + 16F, styleY + 15F,
 ModMenuTheme.onSurface(), 11.5F, Fonts.MEDIUM);
 nvg.drawText("Switch between rounded (Radius) and square (Vanilla) HUD boxes.", x + 16F, styleY + 35F,
 ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);

 hudStyle.setX(x + width - 166F);
 hudStyle.setY(styleY + 24F);
 hudStyle.draw(mouseX, mouseY, partialTicks);
 }

 @Override
 public void mouseClicked(int mouseX, int mouseY, int mouseButton) {

 if(mouseButton != 0) {
 return;
 }

 Mix instance = Mix.getInstance();
 ColorManager colorManager = instance.getColorManager();

 float x = this.getX();
 float y = this.getY();
 float width = this.getWidth();

 float accentY = y;
 float viewportX = x + 10F;
 float viewportY = accentY + 36F;

 if(MouseUtils.isInside(mouseX, mouseY, viewportX, viewportY, width - 20F, 54F)) {

 float offsetX = scroll.getValue();

 for(AccentColor c : colorManager.getColors()) {

 if(MouseUtils.isInside(mouseX, mouseY, x + 16F + offsetX, accentY + 44F, 36F, 36F)) {
 colorManager.setCurrentColor(c);
 break;
 }

 offsetX += 44F;
 }
 }

 modTheme.mouseClicked(mouseX, mouseY, mouseButton);
 hudStyle.mouseClicked(mouseX, mouseY, mouseButton);
 }

}
