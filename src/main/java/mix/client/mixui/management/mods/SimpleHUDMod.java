package mix.client.mixui.management.mods;

import mix.client.mixui.Mix;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;

public class SimpleHUDMod extends HUDMod {

	public SimpleHUDMod(TranslateText nameTranslate, TranslateText descriptionText) {
		super(nameTranslate, descriptionText);
	}

	public void draw() {
		
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		
		if(getText() != null) {
			nvg.setupAndDraw(() -> {
				
				float bgWidth = (float) Math.ceil(this.getTextWidth(this.getText(), HUD_FONT_SIZE, Fonts.MEDIUM) + HUD_PADDING_X * 2F);
				
				this.drawBackground(bgWidth, HUD_HEIGHT);
				this.drawTextMid(this.getText(), HUD_PADDING_X, HUD_HEIGHT / 2F, HUD_FONT_SIZE, Fonts.MEDIUM);
				
				this.setWidth((int) bgWidth);
				this.setHeight((int) HUD_HEIGHT);
			});
		}
	}
	
	public String getText() {
		return null;
	}
}
