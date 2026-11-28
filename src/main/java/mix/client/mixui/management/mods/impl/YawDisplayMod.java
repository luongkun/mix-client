package mix.client.mixui.management.mods.impl;

import java.util.Locale;

import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.SimpleHUDMod;
import net.minecraft.util.MathHelper;

public class YawDisplayMod extends SimpleHUDMod {

	public YawDisplayMod() {
		super(TranslateText.YAW_DISPLAY, TranslateText.YAW_DISPLAY_DESCRIPTION);
	}

	@EventTarget
	public void onRender2D(EventRender2D event) {
		this.draw();
	}

	@Override
	public String getText() {

		if (mc.thePlayer == null) {
			return null;
		}

		return String.format(Locale.US, "Yaw: %.1f", MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw));
	}

}
