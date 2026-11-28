package mix.client.mixui.management.mods.impl;

import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.SimpleHUDMod;

public class DayCounterMod extends SimpleHUDMod {

	
	public DayCounterMod() {
		super(TranslateText.DAY_COUNTER, TranslateText.DAY_COUNTER_DESCRIPTION);
	}

	@EventTarget
	public void onRender2D(EventRender2D event) {
		this.draw();
	}
	
	@Override
	public String getText() {
		
		long time = mc.theWorld.getWorldInfo().getWorldTotalTime() / 24000L;
		
		return time + " Day" + (time != 1L ? "s" :"");
	}
	
}
