package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Color;
import java.util.ArrayList;

import org.lwjgl.input.Keyboard;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.utils.render.GlassSurface;
import net.minecraft.client.gui.ScaledResolution;

public class ShopScene extends MainMenuScene {

	private ArrayList<TranslateText> premiumFeatures = new ArrayList<TranslateText>();
	private TranslateText premiumInfo;
	
	public ShopScene(GuiMixMainMenu parent) {
		super(parent);
		
		premiumFeatures.add(TranslateText.SPECIAL_BADGE);
		premiumFeatures.add(TranslateText.SPECIAL_CAPE);
		premiumFeatures.add(TranslateText.CUSTOM_CAPE);
		premiumInfo = TranslateText.PURCHASE;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		
		ScaledResolution sr = new ScaledResolution(mc);
		
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		
		nvg.setupAndDraw(() -> drawNanoVG(mouseX, mouseY, sr, instance, nvg));
	}
	
	private void drawNanoVG(int mouseX, int mouseY, ScaledResolution sr, Mix instance, NanoVGManager nvg) {
		
		int acWidth = 220;
		int acHeight = 190;
		int acX = sr.getScaledWidth() / 2 - (acWidth / 2);
		int acY = sr.getScaledHeight() / 2 - (acHeight / 2);
		
		int offsetY = 0;
		
		GlassSurface.draw(nvg, acX, acY, acWidth, acHeight, DesignTokens.RADIUS_CARD, 0F, 0F);
		nvg.drawCenteredText(TranslateText.PRICING_PLANS.getText(), acX + (acWidth / 2), acY + 12, Color.WHITE, 14, Fonts.MEDIUM);
		nvg.drawCenteredText(TranslateText.PRICING_PLANS_DESCRIPTION.getText(), acX + (acWidth / 2), acY + 30, Color.WHITE, 9, Fonts.REGULAR);
		GlassSurface.drawNested(nvg, acX + 20, acY + 50, 82, 128, 12, 0F, 0F);
		GlassSurface.drawNested(nvg, acX + acWidth - 102, acY + 50, 82, 128, 12, 0F, 0F);
		
		nvg.drawCenteredText(TranslateText.PREMIUM.getText(), acX + 20 + (82 / 2), acY + 58, Color.WHITE, 12, Fonts.MEDIUM);
		nvg.drawCenteredText("15$ / " + TranslateText.LIFETIME.getText(), acX + 20 + (82 / 2), acY + 71, Color.WHITE, 8, Fonts.REGULAR);
		nvg.drawRect(acX + 20, acY + 80, 82, 1, Color.WHITE);
		
		GlassSurface.drawNested(nvg, acX + 25, acY + 153, 72, 20, 8, 0F, 0F);
		GlassSurface.drawNested(nvg, acX + 25, acY + 153, 72, 20, 8, 0F, 0F);
		nvg.drawCenteredText(premiumInfo.getText(), acX + 25 + (72 / 2), acY + 159, Color.WHITE, 10, Fonts.MEDIUM);
		
		for(TranslateText t : premiumFeatures) {
			
			nvg.drawText(Icon.CHECK_CIRCLE, acX + 25, acY + 87 + offsetY, Color.WHITE, 9, Fonts.ICON);
			nvg.drawText(t.getText(), acX + 36, acY + 88 + offsetY, Color.WHITE, 8, Fonts.REGULAR);
			
			offsetY+=12;
		}
		
		nvg.drawCenteredText(TranslateText.SOON.getText(), acX + acWidth - (82) - 20 + (82 / 2), acY + 58, Color.WHITE, 12, Fonts.MEDIUM);
		nvg.drawCenteredText("??$ / " + TranslateText.MONTH.getText(), acX + acWidth - (82) - 20 + (82 / 2), acY + 71, Color.WHITE, 8, Fonts.REGULAR);
		nvg.drawRect(acX + acWidth - (82) - 20, acY + 80, 82, 1, Color.WHITE);
		
		GlassSurface.drawNested(nvg, acX + acWidth - 97, acY + 153, 72, 20, 8, 0F, 0F);
		GlassSurface.drawNested(nvg, acX + acWidth - 97, acY + 153, 72, 20, 8, 0F, 0F);
		nvg.drawCenteredText(TranslateText.SOON.getText(), acX + acWidth - (82) - 15 + (72 / 2), acY + 159, Color.WHITE, 10, Fonts.MEDIUM);
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {}
	
	@Override
	public void keyTyped(char typedChar, int keyCode) {
		
		if(keyCode == Keyboard.KEY_ESCAPE) {
			this.setCurrentScene(this.getSceneByClass(MainScene.class));
		}
	}
}
