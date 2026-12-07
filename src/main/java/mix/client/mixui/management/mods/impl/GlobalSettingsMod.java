package mix.client.mixui.management.mods.impl;

import java.util.ArrayList;
import java.util.Arrays;

import org.lwjgl.input.Keyboard;

import mix.client.mixui.Mix;
import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventKey;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.ModCategory;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;
import mix.client.mixui.management.mods.settings.impl.ComboSetting;
import mix.client.mixui.management.mods.settings.impl.KeybindSetting;
import mix.client.mixui.management.mods.settings.impl.NumberSetting;
import mix.client.mixui.management.mods.settings.impl.combo.Option;

public class GlobalSettingsMod extends Mod {

	private static GlobalSettingsMod instance;
	
	private ComboSetting modThemeSetting = new ComboSetting(TranslateText.HUD_THEME, this, TranslateText.LIQUID_GLASS, new ArrayList<Option>(Arrays.asList(
			new Option(TranslateText.NORMAL), new Option(TranslateText.GLOW), new Option(TranslateText.OUTLINE), new Option(TranslateText.VANILLA),
			new Option(TranslateText.OUTLINE_GLOW), new Option(TranslateText.VANILLA_GLOW), new Option(TranslateText.SHADOW),
			new Option(TranslateText.DARK), new Option(TranslateText.LIGHT), new Option(TranslateText.LIQUID_GLASS))));

	private ComboSetting hudStyleSetting = new ComboSetting(TranslateText.HUD_STYLE, this, TranslateText.RADIUS, new ArrayList<Option>(Arrays.asList(
			new Option(TranslateText.RADIUS), new Option(TranslateText.VANILLA))));
	
	private NumberSetting volumeSetting = new NumberSetting(TranslateText.VOLUME, this, 0.8, 0, 1, false);
	private KeybindSetting modMenuKeybindSetting = new KeybindSetting(TranslateText.KEYBIND, this, Keyboard.KEY_RSHIFT);
	private BooleanSetting leftHandModeSetting = new BooleanSetting(TranslateText.LEFT_HAND_MODE, this, false);
	private BooleanSetting hudCachingSetting = new BooleanSetting(TranslateText.HUD_CACHING, this, false);
	
	public GlobalSettingsMod() {
		super(TranslateText.NONE, TranslateText.NONE, ModCategory.OTHER);
		
		instance = this;
	}

	@Override
	public void setup() {
		this.setHide(true);
		this.setToggled(true);
	}
	
	@EventTarget
	public void onKey(EventKey event) {
		if(event.getKeyCode() == modMenuKeybindSetting.getKeyCode()) {
			mc.displayGuiScreen(Mix.getInstance().getApi().getModMenu());
		}
	}

	public static GlobalSettingsMod getInstance() {
		return instance;
	}

	public NumberSetting getVolumeSetting() {
		return volumeSetting;
	}

	public ComboSetting getModThemeSetting() {
		return modThemeSetting;
	}

	public ComboSetting getHudStyleSetting() {
		return hudStyleSetting;
	}

	public boolean isVanillaHudStyle() {
		Option opt = hudStyleSetting != null ? hudStyleSetting.getOption() : null;
		return opt != null && TranslateText.VANILLA.equals(opt.getTranslate());
	}

	public BooleanSetting getLeftHandModeSetting() {
		return leftHandModeSetting;
	}

	public boolean isLeftHandMode() {
		return leftHandModeSetting != null && leftHandModeSetting.isToggled();
	}

	public BooleanSetting getHudCachingSetting() {
		return hudCachingSetting;
	}

	public boolean isHudCaching() {
		return hudCachingSetting != null && hudCachingSetting.isToggled();
	}
}
