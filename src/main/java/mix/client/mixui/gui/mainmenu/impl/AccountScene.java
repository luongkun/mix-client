package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

import org.lwjgl.input.Keyboard;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.LastMessageScene;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.injection.interfaces.IMixinMinecraft;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AccountManager;
import mix.client.mixui.management.account.AccountType;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.mcef.Mcef;
import mix.client.mixui.ui.comp.impl.field.CompMainMenuTextBox;
import mix.client.mixui.utils.ImageUtils;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.file.FileUtils;
import mix.client.mixui.utils.mouse.MouseUtils;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Session;

public class AccountScene extends MainMenuScene {

	public CompMainMenuTextBox textBox = new CompMainMenuTextBox();
	
	private File offlineSkin;
	
	public AccountScene(GuiMixMainMenu parent) {
		super(parent);
	}

	@Override
	public void initScene() {
		if(!Mcef.isInitialized()) {
			Mcef.getClient();
		}
	}
	
	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		
		ScaledResolution sr = new ScaledResolution(mc);
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		
		nvg.setupAndDraw(() -> drawNanoVG(mouseX, mouseY, partialTicks, sr, instance, nvg));
	}
	
	public void drawNanoVG(int mouseX, int mouseY, float partialTicks, ScaledResolution sr, Mix instance, NanoVGManager nvg) {
		
		int acWidth = 220;
		int acHeight = 138;
		int acX = sr.getScaledWidth() / 2 - (acWidth / 2);
		int acY = sr.getScaledHeight() / 2 - (acHeight / 2);
		
		String loginMessage = TranslateText.LOGIN_MESSAGE.getText();
		String offlineLogin = TranslateText.OFFLINE_LOGIN.getText();
		
		// Same chrome as the module hub and the Spotify card: flat near-black
		// surfaces, 1 px white-alpha hairlines, muted secondary text and the
		// client accent only on the primary action.
		nvg.drawRoundedRect(acX, acY, acWidth, acHeight, 12, ModMenuTheme.surfaceContainer());
		nvg.drawOutlineRoundedRect(acX, acY, acWidth, acHeight, 12, 1.0F, ModMenuTheme.outline());
		nvg.drawCenteredText(loginMessage, acX + (acWidth / 2F), acY + 11, ModMenuTheme.onSurface(), 11F, Fonts.VIET_MEDIUM);
		
		boolean tokenHovered = MouseUtils.isInside(mouseX, mouseY, acX + 10, acY + 29, 200, 30);
		nvg.drawRoundedRect(acX + 10, acY + 29, 200, 30, 8,
				tokenHovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
		nvg.drawOutlineRoundedRect(acX + 10, acY + 29, 200, 30, 8, 1.0F, ModMenuTheme.outlineVariant());
		nvg.drawText(Icon.LOGIN, acX + 18, acY + 38, ModMenuTheme.onSurfaceVariant(), 11, Fonts.ICON);
		nvg.drawText("Token Login", acX + 38, acY + 35, ModMenuTheme.onSurface(), 10, Fonts.VIET_REGULAR);
		nvg.drawText("Minecraft access token", acX + 38, acY + 46, ModMenuTheme.onSurfaceVariant(), 7, Fonts.VIET_REGULAR);
		
		nvg.drawText(offlineLogin, acX + 14, acY + 66, ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.VIET_REGULAR);
		
		boolean skinHovered = MouseUtils.isInside(mouseX, mouseY, acX + acWidth - 30, acY + 86, 20, 20);
		nvg.drawRoundedRect(acX + acWidth - 30, acY + 86, 20, 20, 7,
				skinHovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
		nvg.drawOutlineRoundedRect(acX + acWidth - 30, acY + 86, 20, 20, 7, 1.0F, ModMenuTheme.outlineVariant());
		nvg.drawCenteredText(Icon.USER, acX + acWidth - 20F, acY + 91, ModMenuTheme.onSurfaceVariant(), 10, Fonts.ICON);
		
		textBox.setBackgroundColor(ModMenuTheme.surfaceContainerLow());
		textBox.setFontColor(ModMenuTheme.onSurface());
		textBox.setPosition(acX + 10, acY + 86, 175, 20);
		textBox.setEmptyText(Icon.PENCIL, TranslateText.NAME.getText());
		textBox.draw(mouseX, mouseY, partialTicks);
		nvg.drawOutlineRoundedRect(acX + 10, acY + 86, 175, 20, 4, 1.0F, ModMenuTheme.outlineVariant());
		
		// Accent colours can be pale (the default is near-white), so the label picks
		// black or white from the fill's luminance instead of assuming white.
		Color accent = ModMenuTheme.primary();
		Color onAccent = ((accent.getRed() * 299 + accent.getGreen() * 587 + accent.getBlue() * 114) / 1000) > 150
				? new Color(18, 18, 18) : Color.WHITE;
		boolean loginHovered = MouseUtils.isInside(mouseX, mouseY, acX + acWidth - 96 - 10, acY + 86 + 25, 96, 20);
		nvg.drawRoundedRect(acX + acWidth - 96 - 10, acY + 86 + 25, 96, 20, 8,
				loginHovered ? ModMenuTheme.mix(accent, onAccent, 0.12F) : accent);
		nvg.drawCenteredText(TranslateText.LOGIN.getText(), acX + acWidth - (96 / 2F) - 10, acY + 86 + 31, onAccent, 9.5F, Fonts.VIET_MEDIUM);
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		
		ScaledResolution sr = new ScaledResolution(mc);
		
		Mix instance = Mix.getInstance();
		AccountManager accountManager = instance.getAccountManager();
		FileManager fileManager = instance.getFileManager();
		
		int acWidth = 220;
		int acHeight = 140;
		int acX = sr.getScaledWidth() / 2 - (acWidth / 2);
		int acY = sr.getScaledHeight() / 2 - (acHeight / 2);
		
		if(mouseButton == 0) {
			
			if(MouseUtils.isInside(mouseX, mouseY, acX + acWidth - 30, acY + 86, 20, 20)) {
				Multithreading.runAsync(() -> {
					
					File selectSkin = FileUtils.selectImageFile();
					
					if(selectSkin != null) {
						
						try {
							
							File copyFile = new File(fileManager.getCacheDir(), "skin/" + selectSkin.getName());
							BufferedImage image = ImageIO.read(selectSkin);
							
							if(image.getWidth() == 64 && image.getHeight() == 64) {
								FileUtils.copyFile(selectSkin, copyFile);
								offlineSkin = copyFile;
							}
							
						} catch(Exception e) {}
					}
				});
			}
			
			if(MouseUtils.isInside(mouseX, mouseY, acX + acWidth - 96 - 10, acY + 86 + 25, 96, 20)) {
				
				File renameFile = new File(fileManager.getCacheDir(), "skin/" + textBox.getText() + ".png");
				File headDir = new File(fileManager.getCacheDir(), "head");
				
				Account acc = new Account(textBox.getText(), "0", "0", AccountType.OFFLINE);
				
				if(offlineSkin != null) {
					offlineSkin.renameTo(renameFile);
					offlineSkin = renameFile;
				}
				
				if(offlineSkin != null && offlineSkin.exists()) {
					
					acc.setSkinFile(offlineSkin);
					
					try {
						
						BufferedImage rawImage = ImageIO.read(offlineSkin);
						BufferedImage headImage = ImageUtils.scissor(rawImage, 8, 8, 8, 8);
						BufferedImage layerImage = ImageUtils.scissor(rawImage, 40, 8, 8, 8);
						BufferedImage conbineImage = ImageUtils.combine(headImage, layerImage);
						
						ImageIO.write(ImageUtils.resize(conbineImage, 128, 128), "png", new File(headDir, acc.getName() + ".png"));
					} catch(Exception e) {}
				}
				
		        ((IMixinMinecraft) mc).setSession(new Session(acc.getName(), "0", "0", "mojang"));
		        
				if(accountManager.getAccountByName(acc.getName()) == null) {
					accountManager.getAccounts().add(acc);
				}
				
		        accountManager.setCurrentAccount(acc);
		        accountManager.save();
		        
		        offlineSkin = null;
		        
		        getAfterLoginRunnable().run();
			}
			
			if(MouseUtils.isInside(mouseX, mouseY, acX + 10, acY + 29, 200, 30)) {
				this.setCurrentScene(this.getSceneByClass(TokenLoginScene.class));
			}
		}
		
		textBox.mouseClicked(mouseX, mouseY, mouseButton);
	}
	
	@Override
	public void keyTyped(char typedChar, int keyCode) {
		
		textBox.keyTyped(typedChar, keyCode);
		
		if(keyCode == Keyboard.KEY_ESCAPE) {
			this.setCurrentScene(this.getSceneByClass(MainScene.class));
		}
	}
	
	private Runnable getAfterLoginRunnable() {
		
		Runnable runnable = new Runnable() {
			@Override
			public void run() {
		        if(Mix.getInstance().getApi().isFirstLogin()) {
					setCurrentScene(getSceneByClass(LastMessageScene.class));
		        } else {
					setCurrentScene(getSceneByClass(MainScene.class));
		        }
			}
		};
		
		return runnable;
	}
}
