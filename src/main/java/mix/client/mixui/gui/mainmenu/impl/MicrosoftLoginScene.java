package mix.client.mixui.gui.mainmenu.impl;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.FirstLoginScene;
import mix.client.mixui.gui.mainmenu.impl.welcome.LastMessageScene;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.mcef.Mcef;
import mix.client.mixui.mcef.McefBrowser;
import mix.client.mixui.utils.Multithreading;

public class MicrosoftLoginScene extends MainMenuScene {

	private McefBrowser browser;
	private boolean loginStarted;

	public MicrosoftLoginScene(GuiMixMainMenu parent) {
		super(parent);
	}

	@Override
	public void initGui() {
		if (browser != null) {
			resizeBrowser();
		}
	}

	@Override
	public void initScene() {
		if (browser == null) {
			String url = "https://login.live.com/oauth20_authorize.srf?client_id=00000000402b5328&response_type=code&redirect_uri=https://login.live.com/oauth20_desktop.srf&scope=XboxLive.signin%20offline_access&prompt=login";
			boolean transparent = false;

			browser = Mcef.createBrowser(url, transparent);
			loginStarted = false;
		}

		if (browser != null) {
			resizeBrowser();
		}
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		NanoVGManager nvg = Mix.getInstance().getNanoVGManager();

		Mcef.getApp().getHandle().N_DoMessageLoopWork();

		nvg.setupAndDraw(() -> drawNanoVG(mouseX, mouseY, partialTicks));

		if (browser != null) {
			String browserUrl = browser.getURL();
			if (browserUrl == null) {
				return;
			}

			if (browserUrl.contains("The%20user%20has%20denied%20access%20to%20the%20scope%20requested")) {
				backToAccountScene();
				return;
			}

			if (!loginStarted && browserUrl.contains("https://login.live.com/oauth20_desktop.srf?code")) {
				loginStarted = true;
				final String loginUrl = browserUrl;
				Multithreading.runAsync(() -> Mix.getInstance().getAccountManager()
						.getAuthenticator().loginWithUrl(loginUrl));

				if (Mix.getInstance().getApi().isFirstLogin()) {
					setCurrentScene(getSceneByClass(LastMessageScene.class));
				} else {
					setCurrentScene(getSceneByClass(MainScene.class));
				}
			}
		}
	}

	private void drawNanoVG(int mouseX, int mouseY, float partialTicks) {
		int width = getParent().width;
		int height = getParent().height;

		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();

		if (browser != null) {
			nvg.drawImage(browser.getTexture(), 0, 0, width, height);
		}
	}

	@Override
	public void handleInput() {
		int width = getParent().width;
		int height = getParent().height;

		while (Keyboard.next()) {
			boolean pressed = Keyboard.getEventKeyState();
			char key = Keyboard.getEventCharacter();
			int num = Keyboard.getEventKey();

			if (browser != null) {
				if (pressed) {
					browser.sendKeyPressed(num, key, 0);
				} else {
					browser.sendKeyReleased(num, key, 0);
				}

				if (key != 0) {
					browser.sendKeyTyped(key, 0);
				}
			}

			if (pressed) {
				keyTyped(key, num);
			}
		}

		while (Mouse.next()) {
			int button = Mouse.getEventButton();
			boolean pressed = Mouse.getEventButtonState();
			int sx = Mouse.getEventX();
			int sy = Mouse.getEventY();
			int wheel = Mouse.getEventDWheel();

			if (browser != null) {
				int y = mc.displayHeight - sy;

				if (wheel != 0) {
					browser.sendMouseWheel(sx, y, 0, 1, wheel);
				} else if (button == -1) {
					browser.sendMouseMove(sx, y, 0, y < 0);
				} else {
					browser.sendMouseButton(sx, y, 0, button + 1, pressed, 1);
				}
			}

			if (pressed) {
				int x = sx * width / mc.displayWidth;
				int y = height - (sy * height / mc.displayHeight) - 1;

				try {
					mouseClicked(x, y, button);
				} catch (Exception ignored) {
				}
			}
		}
	}

	@Override
	public void keyTyped(char typedChar, int keyCode) {
		if (keyCode == Keyboard.KEY_ESCAPE) {
			backToAccountScene();
		}
	}

	@Override
	public void onSceneClosed() {
		if (browser != null) {
			browser.close();
			browser = null;
		}
	}

	private void resizeBrowser() {
		if (getParent().width > 100 && getParent().height > 100) {
			browser.resize(mc.displayWidth, mc.displayHeight);
		}
	}

	private void backToAccountScene() {
		setCurrentScene(Mix.getInstance().getApi().isFirstLogin()
				? getSceneByClass(FirstLoginScene.class)
				: getSceneByClass(AccountScene.class));
	}
}
