package mix.client.mixui.ui.comp.impl;

import java.awt.Color;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.color.ColorManager;
import mix.client.mixui.management.color.palette.ColorPalette;
import mix.client.mixui.management.color.palette.ColorType;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.ui.comp.Comp;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.utils.animation.ColorAnimation;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.mouse.MouseUtils;

public class CompToggleButton extends Comp {

	private SimpleAnimation opacityAnimation = new SimpleAnimation();
	private SimpleAnimation toggleAnimation = new SimpleAnimation();
	private ColorAnimation circleAnimation = new ColorAnimation();
	
	private BooleanSetting setting;
	
	private float scale;
	
	public CompToggleButton(float x, float y, float scale, BooleanSetting setting) {
		super(x, y);
		
		ColorPalette palette = Mix.getInstance().getColorManager().getPalette();
		
		this.setting = setting;
		this.scale = scale;
		toggleAnimation.setValue(setting.isToggled() ? 20.5F : 2.5F);
		circleAnimation.setColor(setting.isToggled() ? Color.WHITE : palette.getBackgroundColor(ColorType.DARK));
	}
	
	public CompToggleButton(BooleanSetting setting) {
		super(0, 0);
		
		ColorPalette palette = Mix.getInstance().getColorManager().getPalette();
		
		this.setting = setting;
		this.scale = 1.0F;
		toggleAnimation.setValue(setting.isToggled() ? 20.5F : 2.5F);
		circleAnimation.setColor(setting.isToggled() ? Color.WHITE : palette.getBackgroundColor(ColorType.DARK));
	}
	
	@Override
	public void draw(int mouseX, int mouseY, float partialTicks) {
		
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		ColorManager colorManager = instance.getColorManager();
		AccentColor accentColor = colorManager.getCurrentColor();
		ColorPalette palette = colorManager.getPalette();
		
		float x = this.getX();
		float y = this.getY();
		float width = 34 * scale;
		float height = 16 * scale;
		float circle = 11 * scale;
		boolean toggled = setting.isToggled();
		
		opacityAnimation.setAnimation(toggled ? 1.0F : 0.0F, 14);
		toggleAnimation.setAnimation(toggled ? 20.5F : 2.5F, 14);
		
		float radius = height / 2F;
		float op = opacityAnimation.getValue();
		nvg.drawRoundedRect(x, y, width, height, radius, ModMenuTheme.surfaceContainerHighest());
		if(op > 0.01F) {
			nvg.drawGradientRoundedRect(x, y, width, height, radius,
					ColorUtils.applyAlpha(accentColor.getColor1(), (int) (op * 255)),
					ColorUtils.applyAlpha(accentColor.getColor2(), (int) (op * 255)));
		}
		nvg.drawOutlineRoundedRect(x, y, width, height, radius, 0.85F,
				ModMenuTheme.mix(ModMenuTheme.outline(), ModMenuTheme.primaryBorder(165), op));
		Color offThumb = ModMenuTheme.isDark() ? new Color(204, 212, 224) : new Color(120, 126, 138);
		nvg.drawRoundedRect(x + (toggleAnimation.getValue() * scale), y + (2.5F * scale), circle, circle, circle / 2F,
				circleAnimation.getColor(toggled ? Color.WHITE : offThumb, 16));
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		
		float x = this.getX();
		float y = this.getY();
		float width = 34 * scale;
		float height = 16 * scale;
		
		if(MouseUtils.isInside(mouseX, mouseY, x, y, width, height) && mouseButton == 0) {
			setting.setToggled(!setting.isToggled());
		}
	}
	
	public float getScale() {
		return scale;
	}

	public void setScale(float scale) {
		this.scale = scale;
	}

	public BooleanSetting getSetting() {
		return setting;
	}
}
