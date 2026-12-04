package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Color;
import java.io.File;
import java.io.IOException;

import org.lwjgl.input.Keyboard;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.AcrylicGlass;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.color.palette.ColorPalette;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.management.profile.mainmenu.BackgroundManager;
import mix.client.mixui.management.profile.mainmenu.impl.Background;
import mix.client.mixui.management.profile.mainmenu.impl.CustomBackground;
import mix.client.mixui.management.profile.mainmenu.impl.DefaultBackground;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.file.FileUtils;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.mouse.Scroll;
import mix.client.mixui.utils.render.GlassSurface;
import net.minecraft.client.gui.ScaledResolution;

public class BackgroundScene extends MainMenuScene {

	private Scroll scroll = new Scroll();
	
	public BackgroundScene(GuiMixMainMenu parent) {
		super(parent);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		
		ScaledResolution sr = new ScaledResolution(mc);
		
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		
		nvg.setupAndDraw(() -> drawNanoVG(mouseX, mouseY, sr, instance, nvg));
	}
	
	private void drawNanoVG(int mouseX, int mouseY, ScaledResolution sr, Mix instance, NanoVGManager nvg) {
		
		BackgroundManager backgroundManager = instance.getProfileManager().getBackgroundManager();
		ColorPalette palette = instance.getColorManager().getPalette();
		
		int acWidth = 240;
		int acHeight = 148;
		int acX = sr.getScaledWidth() / 2 - (acWidth / 2);
		int acY = sr.getScaledHeight() / 2 - (acHeight / 2);
		int offsetX = 0;
		int offsetY = 0;
		int index = 1;
		int prevIndex = 1;
		
		scroll.onScroll();
		scroll.onAnimation();
		
		AcrylicGlass.draw(nvg, acX, acY, acWidth, acHeight, DesignTokens.RADIUS_CARD, 0F, 0F);
		nvg.drawRect(acX + 10, acY + 25, acWidth - 20, 0.6F, new Color(255, 255, 255, 28));
		boolean backHovered = MouseUtils.isInside(mouseX, mouseY, acX + 8, acY + 4, 18, 18);
		GlassSurface.drawNested(nvg, acX + 8, acY + 4, 18, 18, 6F, backHovered ? 1F : 0F, 0F);
		nvg.drawCenteredTextMid(Icon.ARROW_LEFT, acX + 17F, acY + 13F,
				backHovered ? ModMenuTheme.primary() : ModMenuTheme.onSurfaceVariant(), 10F, Fonts.ICON);
		nvg.drawCenteredTextMid(TranslateText.SELECT_BACKGROUND.getText(), acX + (acWidth / 2F), acY + 13F,
				ModMenuTheme.onSurface(), 11.5F, Fonts.DEMIBOLD);
		
		nvg.save();
		nvg.scissor(acX, acY + 25, acWidth, acHeight - 25);
		nvg.translate(0, scroll.getValue());
		
		for(Background bg : backgroundManager.getBackgrounds()) {
			
			if(bg instanceof DefaultBackground) {
				
				DefaultBackground defBackground = (DefaultBackground) bg;
				
				if(bg.getId() == 999) {
					GlassSurface.drawNested(nvg, acX + 11 + offsetX, acY + 35 + offsetY, 102.5F, 57.5F, 10F, 0F, 0F);
					nvg.drawCenteredText(Icon.PLUS, acX + 10 + offsetX + (102.5F / 2), acY + 42.5F + offsetY, Color.WHITE, 26, Fonts.ICON);
				}else {
					nvg.drawRoundedImage(defBackground.getImage(), acX + 11 + offsetX, acY + 35 + offsetY, 102.5F, 57.5F, 6);
				}
			}
			
			if(bg instanceof CustomBackground) {
				
				CustomBackground cusBackground = (CustomBackground) bg;
				
				cusBackground.getTrashAnimation().setAnimation(MouseUtils.isInside(mouseX, mouseY, acX + 11 + offsetX, acY + 35 + offsetY + scroll.getValue(), 102.5F, 57.5F) ? 1.0F : 0.0F, 16);
				
				nvg.drawRoundedImage(cusBackground.getImage(), acX + 11 + offsetX, acY + 35 + offsetY, 102.5F, 57.5F, 6);
				nvg.drawText(Icon.TRASH, acX + offsetX + 100, acY + 38 + offsetY, palette.getMaterialRed((int) (cusBackground.getTrashAnimation().getValue() * 255)), 10, Fonts.ICON);
			}
			
			boolean selectedBg = bg.equals(backgroundManager.getCurrentBackground());
			boolean cardHovered = MouseUtils.isInside(mouseX, mouseY, acX + 11 + offsetX, acY + 35 + offsetY + scroll.getValue(), 102.5F, 57.5F);
			if(selectedBg) {
				nvg.drawOutlineRoundedRect(acX + 10.5F + offsetX, acY + 34.5F + offsetY, 103.5F, 58.5F, 6.5F, 1.5F, ModMenuTheme.primary());
			}else if(cardHovered) {
				nvg.drawOutlineRoundedRect(acX + 10.5F + offsetX, acY + 34.5F + offsetY, 103.5F, 58.5F, 6.5F, 1.0F, new Color(255, 255, 255, 110));
			}
			nvg.drawRoundedRectVarying(acX + offsetX + 11, acY + offsetY + 76.5F, 102.5F, 16, 0, 0, 6, 6,
					new Color(10, 12, 18, 178));
			nvg.drawCenteredTextMid(bg.getName(), acX + offsetX + 11 + (102.5F / 2F), acY + offsetY + 84.5F,
					selectedBg ? ModMenuTheme.primary() : Color.WHITE, 9F, Fonts.MEDIUM);
			
			offsetX+=115;
			
			if(index % 2 == 0) {
				offsetY+=70;
				offsetX = 0;
				prevIndex++;
			}
			
			index++;
		}
		
		nvg.restore();
		
		scroll.setMaxScroll(prevIndex == 1 ? 0 : offsetY - (70 / 1.56F) - (index % 2 == 1 ? 70 : 0));
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		
		ScaledResolution sr = new ScaledResolution(mc);
		
		Mix instance = Mix.getInstance();
		FileManager fileManager = instance.getFileManager();
		BackgroundManager backgroundManager = instance.getProfileManager().getBackgroundManager();
		
		int acWidth = 240;
		int acHeight = 148;
		int acX = sr.getScaledWidth() / 2 - (acWidth / 2);
		int acY = sr.getScaledHeight() / 2 - (acHeight / 2);
		if(mouseButton == 0 && MouseUtils.isInside(mouseX, mouseY, acX + 8, acY + 4, 18, 18)) {
			this.setCurrentScene(this.getSceneByClass(MainScene.class));
			return;
		}
		int offsetX = 0;
		int offsetY = (int) (0 + scroll.getValue());
		int index = 1;
		
		for(Background bg : backgroundManager.getBackgrounds()) {
			
			if(mouseButton == 0) {
				
				if(MouseUtils.isInside(mouseX, mouseY, acX + 11 + offsetX, acY + 35 + offsetY, 102.5F, 57.5F)) {
					
					if(bg.getId() == 999) {
						
						if(instance.getApi().isSpecialUser()) {
							Multithreading.runAsync(() -> {
								File file = FileUtils.selectImageFile();
								File bgCacheDir = new File(fileManager.getCacheDir(), "background");
								
								if(file != null && bgCacheDir.exists() && file.exists() && FileUtils.getExtension(file).equals("png")) {
									
									File destFile = new File(bgCacheDir, file.getName());
									
									try {
										FileUtils.copyFile(file, destFile);
										backgroundManager.addCustomBackground(destFile);
									} catch (IOException e) {}
								}
							});
						} else {
							instance.getNotificationManager().post(TranslateText.ERROR, TranslateText.PREMIUM_ONLY, NotificationType.ERROR);
						}
					}else {
						
						if(bg instanceof CustomBackground && !instance.getApi().isSpecialUser()) {
							instance.getNotificationManager().post(TranslateText.ERROR, TranslateText.PREMIUM_ONLY, NotificationType.ERROR);
							return;
						}
						
						backgroundManager.setCurrentBackground(bg);
					}
				}
				
				if(bg instanceof CustomBackground && MouseUtils.isInside(mouseX, mouseY, acX + offsetX + 98, acY + 35.5F + offsetY, 14, 14)) {
					
					CustomBackground cusBackground = (CustomBackground) bg;
					
					if(backgroundManager.getCurrentBackground().equals(cusBackground)) {
						backgroundManager.setCurrentBackground(backgroundManager.getBackgroundById(0));
					}
					
					backgroundManager.removeCustomBackground(cusBackground);
				}
			}
			
			offsetX+=115;
			
			if(index % 2 == 0) {
				offsetY+=70;
				offsetX = 0;
			}
			
			index++;
		}
	}
	
	@Override
	public void keyTyped(char typedChar, int keyCode) {
		
		if(keyCode == Keyboard.KEY_ESCAPE) {
			this.setCurrentScene(this.getSceneByClass(MainScene.class));
		}
	}
}
