package mix.client.mixui.ui.comp.impl.field;

import java.awt.Color;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.HeaderGlow;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.color.ColorManager;
import mix.client.mixui.management.color.palette.ColorPalette;
import mix.client.mixui.management.color.palette.ColorType;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.utils.TimerUtils;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.mouse.MouseUtils;

public class CompSearchBox extends CompTextBoxBase {

	private TimerUtils timer = new TimerUtils();
	private SimpleAnimation searchAnimation = new SimpleAnimation();
	// Hover glow and focus ring are driven separately so the field reacts to the
	// cursor even before it is clicked, and keeps a stronger state once focused.
	private SimpleAnimation hoverAnimation = new SimpleAnimation();
	private SimpleAnimation focusAnimation = new SimpleAnimation();
	
	public CompSearchBox(float x, float y, float width, float height) {
		super(x, y, width, height);
	}
	
	public CompSearchBox() {
		super(0, 0, 0, 0);
	}

	@Override
	public void draw(int mouseX, int mouseY, float partialTicks) {
		
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		ColorManager colorManager = instance.getColorManager();
		ColorPalette palette = colorManager.getPalette();
		
		float height = this.getHeight();
		int selectionEnd = this.getSelectionEnd();
		int cursorPosition = this.getCursorPosition();
		String text = this.getText();
		boolean focused = this.isFocused();
		
		float addX = 0;
		float halfHeight = height / 2F;
		// Left gutter reserved for the magnifier glyph. The text/caret used to sit
		// at +16 while the glyph already reached +18, so they overlapped.
		float textX = this.getX() + 26F;
		float rightPad = text.isEmpty() ? 8F : 22F;
		
		int outTextSize = 0;
		String resultText = "";
		
		for(char c : this.getText().toCharArray()) {
			
			resultText = resultText + Character.toString(c);
			
			if(nvg.getTextWidth(resultText, halfHeight, Fonts.REGULAR) + 26F + rightPad > this.getWidth()) {
				outTextSize++;
				
			    addX = this.getWidth() - nvg.getTextWidth(resultText, halfHeight, Fonts.REGULAR) - 26F - rightPad;
			}
		}
		
	    if(selectionEnd < outTextSize) {
	    	
			StringBuilder reversedText = new StringBuilder(this.getText()).reverse();
			
	    	addX = this.getWidth() - nvg.getTextWidth(reversedText.toString().substring(outTextSize - selectionEnd), halfHeight, Fonts.REGULAR) - 26F - rightPad;
	    }
	    
		// The search field is its own capsule: it never sits inside an extra
		// wrapper, it only reacts with motion. Everything below is drawn on the
		// capsule itself (same bounds, same radius) so no outer container appears.
		boolean hovered = MouseUtils.isInside(mouseX, mouseY, this.getX(), this.getY(), this.getWidth(), this.getHeight());
		
		hoverAnimation.setAnimation(hovered ? 1.0F : 0.0F, 16);
		focusAnimation.setAnimation(focused ? 1.0F : 0.0F, 15);
		
		float hover = hoverAnimation.getValue();
		float focus = focusAnimation.getValue();
		float emphasis = Math.max(hover * 0.55F, focus);
		float radius = this.getHeight() / 2F;
		
		Color accent = colorManager.getCurrentColor().getColor1();
		// Only the capsule itself animates: no shadow, no wrapper, no second
		// shape with its own bounds. The motion is a stroked halo that hugs the
		// capsule outline exactly, so the field keeps reading as one capsule.
		Color capsuleFill = mix(ModMenuTheme.surfaceContainerLow(), ModMenuTheme.surfaceContainerHigh(), 0.45F * emphasis);
		capsuleFill = mix(capsuleFill, accent, 0.12F * focus);
		Color borderColor = mix(ModMenuTheme.outline(), ModMenuTheme.primaryBorder(165), Math.max(hover * 0.45F, focus));
		
		float glowIntensity = 0.16F + HeaderGlow.breath() * 0.14F + hover * 0.26F + focus * 0.48F;
		
		HeaderGlow.draw(nvg, this.getX(), this.getY(), this.getWidth(), this.getHeight(), radius, glowIntensity, accent);
		
		nvg.drawRoundedRect(this.getX(), this.getY(), this.getWidth(), this.getHeight(), radius, capsuleFill);
		nvg.drawOutlineRoundedRect(this.getX(), this.getY(), this.getWidth(), this.getHeight(), radius, 1.0F, borderColor);
		
		nvg.save();
		nvg.scissor(this.getX() + 1, this.getY(), this.getWidth() - 2, this.getHeight());
		
		if(cursorPosition != selectionEnd) {
			
			int start = selectionEnd > cursorPosition ? cursorPosition : selectionEnd;
			int end = selectionEnd > cursorPosition ? selectionEnd : cursorPosition;
			
			float selectionWidth = nvg.getTextWidth(this.getText().substring(start, end), halfHeight, Fonts.REGULAR);
			float offset = nvg.getTextWidth(this.getText().substring(0, start), halfHeight, Fonts.REGULAR);
			
			if(selectionWidth != 0) {
				nvg.drawRect(textX + offset + addX, this.getY() + (this.getHeight() / 2) - (nvg.getTextHeight(text, halfHeight, Fonts.REGULAR) / 2), selectionWidth, nvg.getTextHeight(text, halfHeight, Fonts.REGULAR), colorManager.getCurrentColor().getColor1());
			}
		}
		
		searchAnimation.setAnimation(!focused && this.getText().isEmpty() ? 1.0F : 0.0F, 16);
		
		float midY = this.getY() + (this.getHeight() / 2F);
		float fontSize = Math.min(11.5F, halfHeight * 0.82F);
		nvg.drawCenteredTextMid(Icon.SEARCH, this.getX() + 14F, midY,
				mix(ModMenuTheme.onSurfaceVariant(), accent, 0.78F * Math.max(focus, hover * 0.5F)), 12F, Fonts.ICON);
		
		if(this.getText().isEmpty()) {
			nvg.save();
			nvg.translate((searchAnimation.getValue() * 6) - 6, 0);
			nvg.drawTextMid(TranslateText.SEARCH.getText(), textX, midY,
					ModMenuTheme.applyAlpha(ModMenuTheme.onSurfaceVariant(), (int) (searchAnimation.getValue() * 215)),
					fontSize, Fonts.REGULAR);
			nvg.restore();
		}
		
		nvg.drawTextMid(this.getText(), textX + addX, midY, ModMenuTheme.onSurface(), fontSize, Fonts.REGULAR);
		
		if(timer.delay(600)) {
			
			float position = nvg.getTextWidth(this.getText(), fontSize, Fonts.REGULAR) - nvg.getTextWidth(this.getText().substring(cursorPosition), fontSize, Fonts.REGULAR);
			
			if(focused && cursorPosition == selectionEnd) {
				nvg.drawRect(textX + addX + position, midY - 6F, 1.0F, 12F, accent);
			}
			
			if(timer.delay(1200)) {
				timer.reset();
			}
		}
		
		nvg.restore();

		if(!text.isEmpty()) {
			float clearX = this.getX() + this.getWidth() - 18F;
			float clearY = this.getY() + (this.getHeight() - 14F) / 2F;
			boolean clearHovered = MouseUtils.isInside(mouseX, mouseY, clearX - 2F, clearY - 2F, 18F, 18F);
			if(clearHovered) {
				nvg.drawRoundedRect(clearX, clearY, 14F, 14F, 7F, ModMenuTheme.surfaceContainerHighest());
			}
			nvg.drawCenteredTextMid(Icon.X, clearX + 7F, clearY + 7F,
					clearHovered ? ModMenuTheme.onSurface() : ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.ICON);
		}
	}
	
	private static Color mix(Color a, Color b, float amount) {
		amount = Math.max(0.0F, Math.min(1.0F, amount));
		return new Color(
				(int) (a.getRed() + (b.getRed() - a.getRed()) * amount),
				(int) (a.getGreen() + (b.getGreen() - a.getGreen()) * amount),
				(int) (a.getBlue() + (b.getBlue() - a.getBlue()) * amount),
				a.getAlpha());
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		if(mouseButton == 0 && !this.getText().isEmpty()) {
			float clearX = this.getX() + this.getWidth() - 18F;
			float clearY = this.getY() + (this.getHeight() - 14F) / 2F;
			if(MouseUtils.isInside(mouseX, mouseY, clearX - 2F, clearY - 2F, 18F, 18F)) {
				this.setText("");
				this.setFocused(true);
				return;
			}
		}
		super.mouseClicked(mouseX, mouseY, mouseButton);
	}
	
	@Override
	public void keyTyped(char typedChar, int keyCode) {
		super.keyTyped(typedChar, keyCode);
	}
}
