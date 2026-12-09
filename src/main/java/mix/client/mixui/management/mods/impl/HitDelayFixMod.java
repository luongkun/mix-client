package mix.client.mixui.management.mods.impl;

import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.ModCategory;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;

public class HitDelayFixMod extends Mod {

	private static HitDelayFixMod instance;

	/* Pump queued mouse-button events once per rendered frame (see
	   MixinMinecraft#pumpMouseInput) instead of letting attack clicks wait
	   for the next 20Hz tick boundary, and re-raycast at click time.
	   OFF by default: both change attack-packet timing / hit registration
	   away from the vanilla tick cadence, which timing and reach checks
	   on multiplayer servers can flag. Existing profiles that already
	   saved this key as true keep it; delete/set false to restore exact
	   vanilla timing. */
	private BooleanSetting frameInputSetting = new BooleanSetting(TranslateText.FRAME_INPUT, this, false);
	
	public HitDelayFixMod() {
		super(TranslateText.HIT_DELAY_FIX, TranslateText.HIT_DELAY_FIX_DESCRIPTION, ModCategory.PLAYER);
		
		instance = this;

		this.setHide(true);
		this.setToggled(true);
	}

	@Override
	public boolean isForced() {
		return true;
	}

	public static HitDelayFixMod getInstance() {
		return instance;
	}
	
	public BooleanSetting getFrameInputSetting() {
		return frameInputSetting;
	}
}
