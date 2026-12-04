package mix.client.mixui.management.notification;

import java.awt.Color;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.utils.TimerUtils;
import mix.client.mixui.utils.animation.normal.Animation;
import mix.client.mixui.utils.animation.normal.Direction;
import mix.client.mixui.utils.animation.normal.easing.EaseBackIn;
import mix.client.mixui.utils.buffer.ScreenAlpha;
import mix.client.mixui.utils.render.GlassSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

public class Notification {

	private Animation animation;
	private String title, message;
	private NotificationType type;
	private TimerUtils timer;
	
	private ScreenAlpha screenAlpha = new ScreenAlpha();
	
	public Notification(TranslateText title, TranslateText message, NotificationType type) {
		this(title == null ? "" : title.getText(), message == null ? "" : message.getText(), type);
	}

	public Notification(String title, String message, NotificationType type) {
		this.title = title == null ? "" : title;
		this.message = message == null ? "" : message;
		this.type = type;
		this.timer = new TimerUtils();
	}
	
	public void draw() {
		
		NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
		
		screenAlpha.wrap(() -> drawNanoVG(nvg), animation.getValueFloat());
	}
	
	private void drawNanoVG(NanoVGManager nvg) {
		
		ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
		Mix instance = Mix.getInstance();
		AccentColor currentColor = instance.getColorManager().getCurrentColor();
		
		float titleWidth = nvg.getTextWidth(title, 9.5F, Fonts.DEMIBOLD);
		float messageWidth = nvg.getTextWidth(message, 7.8F, Fonts.REGULAR);
		float maxWidth = Math.max(132F, Math.max(titleWidth, messageWidth) + 42F);
		float height = 36F;

		int x = (int) (sr.getScaledWidth() - maxWidth) - 10;
		int y = (int) (sr.getScaledHeight() - height) - 10;

		long durationMs = 3000L;
		long elapsed = Math.max(0L, System.currentTimeMillis() - timer.getLastMs());
		float remaining = Math.max(0F, Math.min(1F, 1F - (elapsed / (float) durationMs)));

		if(timer.delay(durationMs)) {
			animation.setDirection(Direction.BACKWARDS);
		}

		Color tone = toneColor(type, currentColor);

		nvg.save();
		nvg.translate(170 - (animation.getValueFloat() * 170), 0);

		GlassSurface.drawHud(nvg, x, y, maxWidth, height, 10F, 1.0F);
		nvg.drawOutlineRoundedRect(x, y, maxWidth, height, 10F, 0.9F, ColorUtils.applyAlpha(tone, 115));
		nvg.drawRoundedRect(x + 1F, y + 7F, 2.2F, height - 14F, 1.1F, tone);

		nvg.drawRoundedRect(x + 8F, y + 8F, 20F, 20F, 6.5F, ColorUtils.applyAlpha(tone, 42));
		nvg.drawCenteredTextMid(type.getIcon(), x + 18F, y + 18F, tone, 12.5F, Fonts.ICON);

		nvg.drawTextMid(title, x + 34F, y + 12.5F, ModMenuTheme.onSurface(), 9.5F, Fonts.DEMIBOLD);
		nvg.drawTextMid(message, x + 34F, y + 23.5F, ModMenuTheme.onSurfaceVariant(), 7.8F, Fonts.REGULAR);

		float barMaxW = maxWidth - 16F;
		nvg.drawRoundedRect(x + 8F, y + height - 3.2F, barMaxW, 1.6F, 0.8F, new Color(255, 255, 255, 24));
		if(remaining > 0.01F) {
			nvg.drawRoundedRect(x + 8F, y + height - 3.2F, barMaxW * remaining, 1.6F, 0.8F, tone);
		}

		nvg.restore();
	}
	
	public void show() {
		animation = new EaseBackIn(300, 1, 0);
		animation.setDirection(Direction.FORWARDS);
		animation.reset();
		timer.reset();
	}
	
	public boolean isShown() {
		return !animation.isDone(Direction.BACKWARDS);
	}
	
	public Animation getAnimation() {
		return animation;
	}

	public TimerUtils getTimer() {
		return timer;
	}

	private static Color toneColor(NotificationType type, AccentColor accent) {
		if(type == NotificationType.SUCCESS) {
			return new Color(52, 211, 153);
		}
		if(type == NotificationType.WARNING) {
			return new Color(251, 191, 36);
		}
		if(type == NotificationType.ERROR) {
			return new Color(248, 113, 113);
		}
		if(type == NotificationType.MUSIC) {
			return accent.getColor2();
		}
		return accent.getColor1();
	}
}
