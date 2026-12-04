package mix.client.mixui.ui.comp.impl;

import java.awt.Color;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.color.ColorManager;
import mix.client.mixui.management.color.palette.ColorPalette;
import mix.client.mixui.management.color.palette.ColorType;
import mix.client.mixui.management.mods.settings.impl.NumberSetting;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.ui.comp.Comp;
import mix.client.mixui.utils.MathUtils;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.mouse.MouseUtils;

public class CompSlider extends Comp {
	
	private NumberSetting setting;
	private double width, height;
	
	private double baseWidth, valueWidth;
	private boolean dragging;
	private boolean circle;
	private boolean showValue;
	
	private SimpleAnimation animation = new SimpleAnimation();
	private SimpleAnimation draggingAnimation = new SimpleAnimation();
	
	public CompSlider(float x, float y, NumberSetting setting, float width) {
		super(x, y);
		this.setting = setting;
		this.width = width;
		this.height = 4;
		this.circle = true;
		this.showValue = true;
	}
	
	public CompSlider(NumberSetting setting) {
		super(0, 0);
		this.setting = setting;
		this.width = 90;
		this.height = 4;
		this.circle = true;
		this.showValue = true;
	}

	@Override
	public void draw(int mouseX, int mouseY, float partialTicks) {
		
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		ColorManager colorManager = instance.getColorManager();
		AccentColor accentColor = colorManager.getCurrentColor();
		ColorPalette palette = colorManager.getPalette();
		
		double maxValue = setting.getMaxValue();
		double minValue = setting.getMinValue();
		double value = setting.getValue();
		
		baseWidth = width * (maxValue - minValue) / (maxValue - minValue);
		valueWidth = width * (value - minValue) / (maxValue - minValue);
		
		double diff = Math.min(width, Math.max(0, mouseX - (this.getX() - 1.5F)));
		
		if(dragging) {
			if(diff == 0) {
				setting.setValue(minValue);
			}else {
				setting.setValue(MathUtils.roundToPlace(((diff / width) * (maxValue - minValue) + minValue), 2));
			}
		}
		
		boolean hovered = dragging || MouseUtils.isInside(mouseX, mouseY, this.getX() - 6, this.getY() - 4, baseWidth + 12, Math.max(14, height * height));
		animation.setAnimation((float) valueWidth, 16);
		draggingAnimation.setAnimation(hovered ? 1.0F : 0.0F, 16);
		float active = draggingAnimation.getValue();
		float thumbX = this.getX() + animation.getValue();
		
		nvg.drawRoundedRect(this.getX(), this.getY(), (float) baseWidth, (float) height, (float) (height / 2.0), ModMenuTheme.surfaceContainerHighest());
		if(animation.getValue() > 0.5F) {
			nvg.drawGradientRoundedRect(this.getX(), this.getY(), animation.getValue(), (float) height, (float) (height / 2.0), accentColor.getColor1(), accentColor.getColor2());
		}
		
		if(circle) {
			float thumbSize = 9.0F + active * 1.5F;
			float tx = thumbX - (thumbSize / 2F);
			float ty = this.getY() + ((float) height - thumbSize) / 2F;
			nvg.drawShadow(tx, ty, thumbSize, thumbSize, thumbSize / 2F, 2);
			nvg.drawRoundedRect(tx, ty, thumbSize, thumbSize, thumbSize / 2F, Color.WHITE);
			nvg.drawOutlineRoundedRect(tx, ty, thumbSize, thumbSize, thumbSize / 2F, 1.3F, accentColor.getColor1());
		}
		
		if(showValue && active > 0.02F) {
			String text = String.valueOf(value);
			float pillW = nvg.getTextWidth(text, 7.5F, Fonts.MEDIUM) + 8F;
			float pillH = 13F;
			float pillX = thumbX - (pillW / 2F);
			float pillY = this.getY() - 18F + (1F - active) * 3F;
			nvg.save();
			nvg.setAlpha(active);
			nvg.drawRoundedRect(pillX, pillY, pillW, pillH, 4.5F, ModMenuTheme.surfaceContainerHigh());
			nvg.drawOutlineRoundedRect(pillX, pillY, pillW, pillH, 4.5F, 0.8F, ModMenuTheme.primaryBorder(125));
			nvg.drawCenteredTextMid(text, thumbX, pillY + (pillH / 2F), ModMenuTheme.onSurface(), 7.5F, Fonts.MEDIUM);
			nvg.restore();
		}
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		if(MouseUtils.isInside(mouseX, mouseY, this.getX() - 6, this.getY() - 3, baseWidth + 12, height * height) && mouseButton == 0) {
			dragging = true;
		}
	}
	
	@Override
	public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
		dragging = false;
	}
	
	public double getWidth() {
		return width;
	}

	public void setWidth(double width) {
		this.width = width;
	}

	public double getHeight() {
		return height;
	}

	public void setHeight(double height) {
		this.height = height;
	}

	public NumberSetting getSetting() {
		return setting;
	}

	public void setCircle(boolean circle) {
		this.circle = circle;
	}

	public void setShowValue(boolean showValue) {
		this.showValue = showValue;
	}
}
