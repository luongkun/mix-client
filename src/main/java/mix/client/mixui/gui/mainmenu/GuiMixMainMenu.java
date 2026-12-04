package mix.client.mixui.gui.mainmenu;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

import org.lwjgl.input.Mouse;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.impl.AccountScene;
import mix.client.mixui.gui.mainmenu.impl.BackgroundScene;
import mix.client.mixui.gui.mainmenu.impl.MainScene;
import mix.client.mixui.gui.mainmenu.impl.MicrosoftLoginScene;
import mix.client.mixui.gui.mainmenu.impl.ShopScene;
import mix.client.mixui.gui.mainmenu.impl.TokenLoginScene;
import mix.client.mixui.gui.mainmenu.impl.WardrobeScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.AccentColorSelectScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.CheckingDataScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.FirstLoginScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.LastMessageScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.LoginMessageScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.ThemeSelectScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.WelcomeMessageScene;
import mix.client.mixui.injection.interfaces.IMixinMinecraft;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AccountManager;
import mix.client.mixui.management.account.AccountType;
import mix.client.mixui.management.account.AvatarManager;
import mix.client.mixui.management.event.impl.EventRenderNotification;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.music.MusicGate;
import mix.client.mixui.management.music.MusicManager;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.gui.MixLogo;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.profile.mainmenu.impl.Background;
import mix.client.mixui.management.profile.mainmenu.impl.CustomBackground;
import mix.client.mixui.management.profile.mainmenu.impl.DefaultBackground;
import mix.client.mixui.utils.animation.normal.Animation;
import mix.client.mixui.utils.animation.normal.Direction;
import mix.client.mixui.utils.animation.normal.other.DecelerateAnimation;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.render.BlurUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Session;

public class GuiMixMainMenu extends GuiScreen {

	/* Account chip: compact header with avatar, name and presence line, plus an
	   overflow button that sits just outside the chip (18:49 mockup). */
	private static final float ACCOUNT_HEADER = 26F;
	private static final float ACCOUNT_ROW = 22F;
	private static final float ACCOUNT_DOTS = 20F;
	private static final float ACCOUNT_MARGIN = 12F;

	private MainMenuScene currentScene;
	
	private SimpleAnimation[] backgroundAnimations = new SimpleAnimation[2];

	private boolean openAccount;
	private SimpleAnimation accountAnimation = new SimpleAnimation();
	private SimpleAnimation accountHover = new SimpleAnimation();
	private float accountX, accountY, accountWidth, accountHeight;

	private ArrayList<MainMenuScene> scenes = new ArrayList<MainMenuScene>();

	private Account removeAccount;

	private Animation fadeIconAnimation, fadeBackgroundAnimation;
    
	public GuiMixMainMenu() {
		
		Mix instance = Mix.getInstance();
		
		for(int i = 0; i < backgroundAnimations.length; i++) {
			backgroundAnimations[i] = new SimpleAnimation();
		}
		
		scenes.add(new MainScene(this));
		scenes.add(new AccountScene(this));
		scenes.add(new BackgroundScene(this));
		scenes.add(new ShopScene(this));
		scenes.add(new WelcomeMessageScene(this));
		scenes.add(new ThemeSelectScene(this));
		scenes.add(new AccentColorSelectScene(this));
		scenes.add(new LoginMessageScene(this));
		scenes.add(new FirstLoginScene(this));
		scenes.add(new LastMessageScene(this));
		scenes.add(new CheckingDataScene(this));
		scenes.add(new MicrosoftLoginScene(this));
		scenes.add(new TokenLoginScene(this));
		scenes.add(new WardrobeScene(this));
		
		if(instance.getApi().isFirstLogin()) {
			currentScene = getSceneByClass(WelcomeMessageScene.class);
		} else {
			// The launcher (PCL2 / official launcher) already handed us a session, so never
			// open the account scene on startup: only fall back to it when there is no
			// account AND no usable session name either.
			if(instance.getAccountManager().getCurrentAccount() == null && "Login".equals(getSessionDisplayName())) {
				currentScene = getSceneByClass(AccountScene.class);
			} else {
				currentScene = getSceneByClass(MainScene.class);
			}
		}
	}
	
	@Override
	public void initGui() {
		currentScene.initGui();
		
		// 主菜单一露脸就静音，但**不在这里恢复**：关掉主菜单只代表玩家点了「单人游戏」
		// 或「多人游戏」，他还在挑存档/服务器，音乐不该在这时候响起来。
		// 欠下的恢复留给 MusicGate，由世界加载事件（EventLoadWorld）来还。
		MusicGate.pauseForMenu();
	}
	
	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		mix.client.mixui.debug.MenuPerformance.beginFrame();
		
		ScaledResolution sr = new ScaledResolution(mc);
		
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		boolean isFirstLogin = instance.getApi().isFirstLogin();
		
		if(removeAccount != null) {
			instance.getAccountManager().getAccounts().remove(removeAccount);
			
			if(removeAccount.equals(instance.getAccountManager().getCurrentAccount())) {
				instance.getAccountManager().setCurrentAccount(null);
			}
			
			instance.getAccountManager().save();
			removeAccount = null;
		}
		
		backgroundAnimations[0].setAnimation(Mouse.getX(), 16);
		backgroundAnimations[1].setAnimation(Mouse.getY(), 16);
		
		nvg.setupAndDraw(() -> drawBackground(sr, instance, nvg));
		BlurUtils.clearFrostMask();
		BlurUtils.drawBlurScreen(8.0F);
		AcrylicGlass.prepare(instance.getProfileManager().getBackgroundManager().getCurrentBackground(),
				sr, backgroundAnimations[0].getValue(), backgroundAnimations[1].getValue(),
				BlurUtils.getBlurredTexture(), mc.displayWidth, mc.displayHeight);
		nvg.setupAndDraw(() -> drawNanoVG(sr, instance, nvg));
		
		/* The ported Adapt menus (main, accounts, wardrobe) draw their own header,
		   so the old floating account chip is not shown there and its hitboxes stay
		   inactive. Leaving it enabled on the wardrobe also drew it over the
		   panel's own name badge. */
		if(isAdaptScene()) {
			openAccount = false;
		} else if(!isFirstLogin) {
			drawAccount(mouseX, mouseY, instance, nvg);
		}
		
		if(currentScene != null) {
			currentScene.drawScreen(mouseX, mouseY, partialTicks);
		}
		
		if(fadeBackgroundAnimation == null || (fadeBackgroundAnimation != null && !fadeBackgroundAnimation.isDone(Direction.FORWARDS))) {
			nvg.setupAndDraw(() -> drawSplashScreen(sr, nvg));
		}
		
		nvg.setupAndDraw(() -> {
			new EventRenderNotification().call();
		});
		
		super.drawScreen(mouseX, mouseY, partialTicks);
		mix.client.mixui.debug.MenuPerformance.endFrame();
	}
	
	private void drawNanoVG(ScaledResolution sr, Mix instance, NanoVGManager nvg) {
		drawBackground(sr, instance, nvg);

		/* MainScene and AccountScene draw Adapt's own footer, so the old
		   Mojang/version line would land on top of it. */
		if(currentScene instanceof MainScene || currentScene instanceof AccountScene
				|| currentScene instanceof WardrobeScene) {
			return;
		}

		String copyright = "Copyright Mojang AB. Do not distribute!";
		Color footer = new Color(255, 255, 255, 110);
		nvg.drawText(copyright, 4, sr.getScaledHeight() - 12, footer, 9, Fonts.REGULAR);
		String version = "Mix Client " + instance.getVersion();
		nvg.drawText(version, sr.getScaledWidth() - nvg.getTextWidth(version, 9, Fonts.REGULAR) - 4,
				sr.getScaledHeight() - 12, footer, 9, Fonts.REGULAR);
	}

	private void drawBackground(ScaledResolution sr, Mix instance, NanoVGManager nvg) {
		Background currentBackground = instance.getProfileManager().getBackgroundManager().getCurrentBackground();

		/* Adapt+ blurs the backdrop only inside its panels (Glass.drawPanel calls
		   drawBackdropBlur); the wallpaper itself stays as the artist made it, so
		   the blurred copy is drawn by the cards, never over the whole screen. */
		if(currentBackground instanceof DefaultBackground) {

			DefaultBackground bg = (DefaultBackground) currentBackground;

			nvg.drawImage(bg.getImage(), -21 + backgroundAnimations[0].getValue() / 90, backgroundAnimations[1].getValue() * -1 / 90, sr.getScaledWidth() + 21, sr.getScaledHeight() + 20);
		}else if(currentBackground instanceof CustomBackground) {

			CustomBackground bg = (CustomBackground) currentBackground;

			nvg.drawImage(bg.getImage(), -21 + backgroundAnimations[0].getValue() / 90, backgroundAnimations[1].getValue() * -1 / 90, sr.getScaledWidth() + 21, sr.getScaledHeight() + 20);
		}

		// AdaptMainMenuScreen.extractBackground: a 45% black wash over the bottom
		// 45% and a 28/255 black one over the top quarter, nothing else.
		nvg.drawVerticalGradientRect(0, sr.getScaledHeight() * 0.55F, sr.getScaledWidth(),
				sr.getScaledHeight() * 0.45F, new Color(0, 0, 0, 0), new Color(0, 0, 0, 48));
		nvg.drawVerticalGradientRect(0, 0, sr.getScaledWidth(), sr.getScaledHeight() * 0.25F,
				new Color(0, 0, 0, 28), new Color(0, 0, 0, 0));
	}
	
	private void drawAccount(int mouseX, int mouseY, Mix instance, NanoVGManager nvg) {
		
		Account currentAccount = instance.getAccountManager().getCurrentAccount();
		
		nvg.setupAndDraw(() -> drawAccountNanoVG(mouseX, mouseY, instance, nvg, currentAccount));
	}
	
	private void drawAccountNanoVG(int mouseX, int mouseY, Mix instance, NanoVGManager nvg, Account currentAccount) {
		AccountManager accountManager = instance.getAccountManager();
		ScaledResolution sr = new ScaledResolution(mc);
		String displayName = currentAccount == null ? getSessionDisplayName() : currentAccount.getName();
		int others = accountOthers(accountManager, currentAccount);
		boolean online = currentAccount != null && currentAccount.getType() != AccountType.OFFLINE;
		String presence = online ? "Online" : "Offline";

		float dotsX = sr.getScaledWidth() - ACCOUNT_MARGIN - ACCOUNT_DOTS;
		boolean dotsHovered = MouseUtils.isInside(mouseX, mouseY, dotsX, 10F, ACCOUNT_DOTS, ACCOUNT_DOTS);
		float width = Math.max(84F, 32F + nvg.getTextWidth(displayName, 8F, Fonts.MEDIUM) + 12F);
		float progress = accountAnimation.getValue();
		accountAnimation.setAnimation(openAccount ? 1F : 0F, 16);
		progress = accountAnimation.getValue();
		accountX = dotsX - 8F - width;
		accountY = 10F;
		accountWidth = width;
		accountHeight = ACCOUNT_HEADER + progress * (others + 3) * ACCOUNT_ROW;

		boolean chipHovered = MouseUtils.isInside(mouseX, mouseY, accountX, accountY,
				accountWidth, Math.max(ACCOUNT_HEADER, accountHeight));
		accountHover.setAnimation(chipHovered || dotsHovered || openAccount ? 1F : 0F, 14);
		AcrylicGlass.draw(nvg, accountX, accountY, accountWidth, accountHeight, 10F,
				accountHover.getValue(), openAccount ? 1F : 0F);

		File avatar = AvatarManager.getInstance().getAvatarFile(currentAccount);
		if (avatar != null && avatar.isFile()) {
			nvg.drawRoundedImage(avatar, accountX + 4.5F, accountY + 4.5F, 17F, 17F, 5F);
		} else {
			nvg.drawPlayerHead(new ResourceLocation("textures/entity/steve.png"),
					accountX + 4.5F, accountY + 4.5F, 17F, 17F, 5F);
		}
		nvg.drawText(displayName, accountX + 26F, accountY + 4.5F,
				ModMenuTheme.onSurface(), 8F, Fonts.MEDIUM);

		Color dotColor = online ? new Color(30, 215, 96) : new Color(150, 150, 150);
		nvg.drawCircle(accountX + 28F, accountY + 18.5F, 2F, dotColor);
		nvg.drawText(presence, accountX + 33F, accountY + 15.5F,
				ModMenuTheme.onSurfaceVariant(), 6F, Fonts.REGULAR);

		AcrylicGlass.draw(nvg, dotsX, accountY, ACCOUNT_DOTS, ACCOUNT_DOTS, ACCOUNT_DOTS / 2F,
				dotsHovered ? 1F : 0F, openAccount ? 1F : 0F);
		nvg.drawCenteredText(Icon.MORE_HORIZONTAL, dotsX + ACCOUNT_DOTS / 2F, accountY + (ACCOUNT_DOTS - 11F) / 2F,
				dotsHovered || openAccount ? Color.WHITE : ModMenuTheme.onSurfaceVariant(), 11F, Fonts.ICON);

		if (progress > 0.01F) {
			nvg.save();
			nvg.setAlpha(progress);
			float rowY = accountY + ACCOUNT_HEADER;
			for (Account account : accountManager.getAccounts()) {
				if (currentAccount != null && account.equals(currentAccount)) {
					continue;
				}
				File otherAvatar = AvatarManager.getInstance().getAvatarFile(account);
				AcrylicGlass.drawNested(nvg, accountX + 4F, rowY, accountWidth - 8F, ACCOUNT_ROW - 2F, 6F,
						0F, 0F);
				if (otherAvatar != null && otherAvatar.isFile()) {
					nvg.drawRoundedImage(otherAvatar, accountX + 8F, rowY + 3.5F, 14F, 14F, 4F);
				} else {
					nvg.drawPlayerHead(new ResourceLocation("textures/entity/steve.png"),
							accountX + 8F, rowY + 3.5F, 14F, 14F, 4F);
				}
				nvg.drawText(account.getName(), accountX + 28F, rowY + 13F,
						ModMenuTheme.onSurface(), 8F, Fonts.REGULAR);
				nvg.drawCenteredText(Icon.TRASH, accountX + accountWidth - 14F, rowY + 15F,
						new Color(224, 112, 112), 9F, Fonts.ICON);
				rowY += ACCOUNT_ROW;
			}

			String[] labels = {TranslateText.SELECT_BACKGROUND.getText(), "Shop", "Add account"};
			String[] icons = {Icon.IMAGE, Icon.SHOPPING, Icon.PLUS};
			for (int i = 0; i < labels.length; i++) {
				AcrylicGlass.drawNested(nvg, accountX + 4F, rowY, accountWidth - 8F, ACCOUNT_ROW - 2F, 6F,
						0F, 0F);
				nvg.drawCenteredText(icons[i], accountX + 15F, rowY + 15F,
						ModMenuTheme.onSurfaceVariant(), 9F, Fonts.ICON);
				nvg.drawText(labels[i], accountX + 28F, rowY + 13F,
						ModMenuTheme.onSurface(), 8F, Fonts.REGULAR);
				rowY += ACCOUNT_ROW;
			}
			nvg.restore();
		}
	}
	
	/** Scenes that carry their own top-right header; the old chip is hidden there. */
	private boolean isAdaptScene() {
		return currentScene instanceof MainScene || currentScene instanceof AccountScene
				|| currentScene instanceof WardrobeScene;
	}

	private int accountOthers(AccountManager accountManager, Account currentAccount) {
		int others = 0;
		for(Account account : accountManager.getAccounts()) {
			if(currentAccount == null || !account.equals(currentAccount)) {
				others++;
			}
		}
		return others;
	}

	private String getSessionDisplayName() {

		try {

			// Also called from the constructor, where the inherited mc field is still null.
			Minecraft client = mc != null ? mc : Minecraft.getMinecraft();
			Session session = client == null ? null : client.getSession();

			if(session != null) {

				String name = session.getUsername();

				if(name != null && !name.trim().isEmpty() && !"Player".equalsIgnoreCase(name)) {
					return name.trim();
				}
			}
		} catch (Exception e) {
		}

		return "Login";
	}

	private void drawSplashScreen(ScaledResolution sr, NanoVGManager nvg) {
		
		if(fadeIconAnimation == null) {
			fadeIconAnimation = new DecelerateAnimation(1000, 1);
			fadeIconAnimation.setDirection(Direction.FORWARDS);
			fadeIconAnimation.reset();
		}
		
		if(fadeIconAnimation != null) {
			
			if(fadeIconAnimation.isDone(Direction.FORWARDS) && fadeBackgroundAnimation == null) {
				fadeBackgroundAnimation = new DecelerateAnimation(1000, 1);
				fadeBackgroundAnimation.setDirection(Direction.FORWARDS);
				fadeBackgroundAnimation.reset();
			}
			
			nvg.drawRect(0, 0, sr.getScaledWidth(), sr.getScaledHeight(), new Color(0, 0, 0, fadeBackgroundAnimation != null ? (int) (255 - (fadeBackgroundAnimation.getValue() * 255)) : 255));
			MixLogo.draw(nvg, sr.getScaledWidth() / 2F, sr.getScaledHeight() / 2F, 130F, (float) (1.0F - fadeIconAnimation.getValue()));
		}
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		
		Mix instance = Mix.getInstance();
		AccountManager accountManager = instance.getAccountManager();
		boolean isFirstLogin = instance.getApi().isFirstLogin();
		
		/* The ported Adapt menus draw their own header, and the old chip's
		   hitboxes would otherwise cover the AccountScene "Add account" button. */
		boolean adaptScene = isAdaptScene();

		if(mouseButton == 0 && !isFirstLogin && !adaptScene) {
			ScaledResolution sr = new ScaledResolution(mc);
			Account currentAccount = accountManager.getCurrentAccount();
			int others = accountOthers(accountManager, currentAccount);
			float width = accountWidth > 0F ? accountWidth : 118F;
			float x = accountX;
			float y = accountY;
			float fullHeight = ACCOUNT_HEADER + (others + 3) * ACCOUNT_ROW;
			float dotsSize = ACCOUNT_DOTS;
			float dotsX = sr.getScaledWidth() - ACCOUNT_MARGIN - dotsSize;

			boolean insideChip = MouseUtils.isInside(mouseX, mouseY, x, y, width, fullHeight);
			boolean insideDots = MouseUtils.isInside(mouseX, mouseY, dotsX, y, dotsSize, dotsSize);

			if(openAccount && !insideChip && !insideDots) {
				openAccount = false;
				return;
			}

			if(insideDots || MouseUtils.isInside(mouseX, mouseY, x, y, width, ACCOUNT_HEADER)) {
				if(currentAccount == null) {
					setCurrentScene(getSceneByClass(AccountScene.class));
				} else {
					openAccount = !openAccount;
					if(openAccount) {
						accountAnimation.setValue(1F);
					}
				}
				return;
			}

			if(openAccount) {
				float rowY = y + ACCOUNT_HEADER;
				for(Account account : accountManager.getAccounts()) {
					if(currentAccount != null && account.equals(currentAccount)) {
						continue;
					}
					if(MouseUtils.isInside(mouseX, mouseY, x + width - 26F, rowY + 1F, 20F, ACCOUNT_ROW - 2F)) {
						removeAccount = account;
						openAccount = false;
						return;
					}
					if(MouseUtils.isInside(mouseX, mouseY, x + 4F, rowY, width - 8F, ACCOUNT_ROW - 2F)) {
						openAccount = false;
						if(AccountType.TOKEN.equals(account.getType()) || AccountType.LAUNCHER.equals(account.getType())) {
							((IMixinMinecraft) mc).setSession(new Session(account.getName(), account.getUuid(), account.getRefreshToken(), "mojang"));
							accountManager.setCurrentAccount(account);
							accountManager.save();
						}else if(AccountType.MICROSOFT.equals(account.getType())) {
							Multithreading.runAsync(() -> accountManager.getAuthenticator()
									.loginWithRefreshToken(account.getRefreshToken()));
						}else {
							((IMixinMinecraft) mc).setSession(new Session(account.getName(), "0", "0", "mojang"));
							accountManager.setCurrentAccount(account);
							accountManager.save();
						}
						return;
					}
					rowY += ACCOUNT_ROW;
				}

				if(MouseUtils.isInside(mouseX, mouseY, x + 4F, rowY, width - 8F, ACCOUNT_ROW - 2F)) {
					openAccount = false;
					setCurrentScene(getSceneByClass(BackgroundScene.class));
					return;
				}
				rowY += ACCOUNT_ROW;
				if(MouseUtils.isInside(mouseX, mouseY, x + 4F, rowY, width - 8F, ACCOUNT_ROW - 2F)) {
					openAccount = false;
					setCurrentScene(getSceneByClass(ShopScene.class));
					return;
				}
				rowY += ACCOUNT_ROW;
				if(MouseUtils.isInside(mouseX, mouseY, x + 4F, rowY, width - 8F, ACCOUNT_ROW - 2F)) {
					openAccount = false;
					setCurrentScene(getSceneByClass(AccountScene.class));
					return;
				}
			}
		}

		currentScene.mouseClicked(mouseX, mouseY, mouseButton);
		try {
			super.mouseClicked(mouseX, mouseY, mouseButton);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}
	
	@Override
	public void handleMouseInput() throws java.io.IOException {

		int wheel = Mouse.getEventDWheel();

		super.handleMouseInput();

		if(wheel != 0 && currentScene != null) {
			currentScene.mouseScrolled(wheel > 0 ? 1 : -1);
		}
	}

	@Override
	protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
		if(currentScene != null) {
			currentScene.mouseDragged(mouseX, mouseY, clickedMouseButton);
		}
	}

	@Override
	public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
		currentScene.mouseReleased(mouseX, mouseY, mouseButton);
	}
	
	@Override
	public void keyTyped(char typedChar, int keyCode) {
		currentScene.keyTyped(typedChar, keyCode);
	}
	
	@Override
	public void handleInput() {
		
		if(currentScene instanceof MicrosoftLoginScene) {
			currentScene.handleInput();
		} else {
			try {
				super.handleInput();
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
		}
	}
	
	@Override
	public void onGuiClosed() {
		currentScene.onGuiClosed();
		
		// 这里以前会把暂停的音乐恢复回去，那是错的：点「单人游戏」进的是存档列表，
		// 点「多人游戏」进的是服务器列表，玩家还没进任何世界，音乐就已经响了。
		// 恢复点已挪到 MusicGate.resumeOnWorldJoin()（世界加载时才触发）。
	}
	
	public MainMenuScene getCurrentScene() {
		return currentScene;
	}

	public void setCurrentScene(MainMenuScene currentScene) {
		
		if(this.currentScene != null) {
			this.currentScene.onSceneClosed();
		}

		this.currentScene = currentScene;
		
		if(this.currentScene != null) {
			this.currentScene.initScene();
		}
	}
	
	public boolean isDoneBackgroundAnimation() {
		return fadeBackgroundAnimation != null && fadeBackgroundAnimation.isDone(Direction.FORWARDS);
	}
	
	public MainMenuScene getSceneByClass(Class<? extends MainMenuScene > clazz) {
		
		for(MainMenuScene s : scenes) {
			if(s.getClass().equals(clazz)) {
				return s;
			}
		}
		
		return null;
	}
	
	public Color getBackgroundColor() {
		return new Color(230, 230, 230, 120);
	}
}
