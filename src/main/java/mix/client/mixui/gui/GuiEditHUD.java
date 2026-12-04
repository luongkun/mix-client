package mix.client.mixui.gui;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.event.impl.EventRenderNotification;
import mix.client.mixui.management.mods.HUDMod;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.utils.MathUtils;
import mix.client.mixui.utils.animation.normal.Animation;
import mix.client.mixui.utils.animation.normal.Direction;
import mix.client.mixui.utils.animation.normal.easing.EaseBackIn;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.render.BlurUtils;
import mix.client.mixui.utils.render.GlassSurface;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;

public class GuiEditHUD extends GuiScreen {

	private static final float TOOLBAR_HEIGHT = 30F;
	private static final float TOOLBAR_MARGIN_BOTTOM = 16F;

	private Animation introAnimation;
	private boolean fromModMenu;
	private GuiScreen returnScreen;
	private boolean snapping, canSnap;
	private ArrayList<HUDMod> mods;

	private float menuBtnX, menuBtnY, menuBtnW, menuBtnH;
	private float doneBtnX, doneBtnY, doneBtnW, doneBtnH;

	public GuiEditHUD(boolean fromModMenu) {
		this(fromModMenu, null);
	}

	public GuiEditHUD(GuiScreen returnScreen) {
		this(false, returnScreen);
	}

	private GuiEditHUD(boolean fromModMenu, GuiScreen returnScreen) {
		this.fromModMenu = fromModMenu;
		this.returnScreen = returnScreen;
		this.mods = new ArrayList<HUDMod>(Mix.getInstance().getModManager().getHudMods());
		Collections.reverse(mods);
	}

	@Override
	public void initGui() {

		for(HUDMod m : mods) {
			m.setDragging(false);
			m.getAnimation().setValue(0.0F);
		}

		introAnimation = new EaseBackIn(320, 1.0F, 2.0F);
		introAnimation.setDirection(Direction.FORWARDS);
	}

	private HUDMod findTopHoveredMod(int mouseX, int mouseY) {
		for(HUDMod m : mods) {
			if(m.isToggled() && !m.isHide()
					&& MouseUtils.isInside(mouseX, mouseY, m.getX(), m.getY(), m.getWidth(), m.getHeight())) {
				return m;
			}
		}
		return null;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {

		ScaledResolution sr = new ScaledResolution(mc);
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		AccentColor accent = instance.getColorManager().getCurrentColor();
		Color primary = accent.getColor1();

		snapping = false;

		if(introAnimation.isDone(Direction.BACKWARDS)) {
			mc.displayGuiScreen(null);
			return;
		}

		BlurUtils.drawBlurScreen((float) (Math.min(introAnimation.getValue(), 1) * 14) + 1F);

		HUDMod topHovered = findTopHoveredMod(mouseX, mouseY);
		HUDMod activeBadgeMod = null;
		boolean snappedCenterX = false;
		boolean snappedCenterY = false;

		int halfScreenWidth = sr.getScaledWidth() / 2;
		int halfScreenHeight = sr.getScaledHeight() / 2;
		int snapRange = 5;

		// Update drag, scale and snapping before rendering HUDs and overlays
		for(HUDMod m : mods) {
			if(!m.isToggled() || m.isHide()) {
				m.getAnimation().setAnimation(0.0F, 14);
				continue;
			}

			boolean isInside = m.equals(topHovered);

			if(isInside) {
				int dWheel = Mouse.getDWheel();
				if(dWheel != 0) {
					float newScale = m.getScale() + (dWheel > 0 ? 0.1F : -0.1F);
					float roundedScale = Math.round(newScale * 10.0F) / 10.0F;
					m.setScale(roundedScale);
				}
			}

			boolean active = isInside || m.isDragging();
			m.getAnimation().setAnimation(active ? 1.0F : 0.0F, 14);
			if(m.isDragging() || (activeBadgeMod == null && isInside)) {
				activeBadgeMod = m;
			}

			if(m.isDragging()) {
				m.setX(mouseX + m.getDraggingX());
				m.setY(mouseY + m.getDraggingY());
			}

			int modX = m.getX();
			int modY = m.getY();
			int modWidth = m.getWidth();
			int modHeight = m.getHeight();

			m.setX(Math.max(0, Math.min(modX, sr.getScaledWidth() - modWidth)));
			m.setY(Math.max(0, Math.min(modY, sr.getScaledHeight() - modHeight)));
			modX = m.getX();
			modY = m.getY();

			if(canSnap && m.isDragging()) {
				if(MathUtils.isInRange(modX + (modWidth / 2), halfScreenWidth - snapRange, halfScreenWidth + snapRange)) {
					m.setX(halfScreenWidth - (modWidth / 2));
					snappedCenterX = true;
				}
				if(MathUtils.isInRange(modY + (modHeight / 2), halfScreenHeight - snapRange, halfScreenHeight + snapRange)) {
					m.setY(halfScreenHeight - (modHeight / 2));
					snappedCenterY = true;
				}
			}
		}

		final boolean centerXActive = snappedCenterX;
		final boolean centerYActive = snappedCenterY;
		final HUDMod badgeMod = activeBadgeMod;

		// Render the actual HUDs first so selection guides and toolbar float crisply above them
		new EventRender2D(partialTicks).call();

		nvg.setupAndDraw(() -> {
			// Subtle screen center crosshairs; highlight in active accent color when snapped
			Color guideRest = new Color(255, 255, 255, 34);
			Color guideActive = ColorUtils.applyAlpha(primary, 195);
			nvg.drawRect(0, halfScreenHeight, sr.getScaledWidth(), centerYActive ? 1.0F : 0.6F,
					centerYActive ? guideActive : guideRest);
			nvg.drawRect(halfScreenWidth, 0, centerXActive ? 1.0F : 0.6F, sr.getScaledHeight(),
					centerXActive ? guideActive : guideRest);

			// Mod-to-mod snap guides + Liquid Glass hover/drag selection frames
			for(HUDMod m : mods) {
				if(!m.isToggled() || m.isHide()) {
					continue;
				}

				int modX = m.getX();
				int modY = m.getY();
				int modWidth = m.getWidth();
				int modHeight = m.getHeight();

				if(m.isDragging() && canSnap) {
					for(HUDMod m2 : instance.getModManager().getHudMods()) {
						if(m2.isToggled() && !m2.isHide() && !m2.equals(m) && !snapping) {
							int mod2X = m2.getX();
							int mod2Y = m2.getY();
							int mod2Width = m2.getWidth();
							int mod2Height = m2.getHeight();

							if(MathUtils.isInRange(mod2X, modX - snapRange, modX + snapRange)) {
								nvg.drawRect(mod2X, 0, 0.85F, sr.getScaledHeight(), guideActive);
								snapping = true;
								m.setX(mod2X);
							}
							if(MathUtils.isInRange(mod2Y, modY - snapRange, modY + snapRange)) {
								nvg.drawRect(0, mod2Y, sr.getScaledWidth(), 0.85F, guideActive);
								snapping = true;
								m.setY(mod2Y);
							}
							if(MathUtils.isInRange(mod2X + mod2Width, modX - snapRange, modX + snapRange)) {
								nvg.drawRect(mod2X + mod2Width, 0, 0.85F, sr.getScaledHeight(), guideActive);
								snapping = true;
								m.setX(mod2X + mod2Width);
							}
							if(MathUtils.isInRange(mod2Y + mod2Height, modY - snapRange, modY + snapRange)) {
								nvg.drawRect(0, mod2Y + mod2Height, sr.getScaledWidth(), 0.85F, guideActive);
								snapping = true;
								m.setY(mod2Y + mod2Height);
							}
							if(MathUtils.isInRange(mod2X, modX + modWidth - snapRange, modX + modWidth + snapRange)) {
								nvg.drawRect(mod2X, 0, 0.85F, sr.getScaledHeight(), guideActive);
								snapping = true;
								m.setX(mod2X - modWidth);
							}
							if(MathUtils.isInRange(mod2Y, modY + modHeight - snapRange, modY + modHeight + snapRange)) {
								nvg.drawRect(0, mod2Y, sr.getScaledWidth(), 0.85F, guideActive);
								snapping = true;
								m.setY(mod2Y - modHeight);
							}
							if(MathUtils.isInRange(mod2X + mod2Width, modX + modWidth - snapRange, modX + modWidth + snapRange)) {
								nvg.drawRect(mod2X + mod2Width, 0, 0.85F, sr.getScaledHeight(), guideActive);
								snapping = true;
								m.setX(mod2X + mod2Width - modWidth);
							}
							if(MathUtils.isInRange(mod2Y + mod2Height, modY + modHeight - snapRange, modY + modHeight + snapRange)) {
								nvg.drawRect(0, mod2Y + mod2Height, sr.getScaledWidth(), 0.85F, guideActive);
								snapping = true;
								m.setY(mod2Y + mod2Height - modHeight);
							}
						}
					}
				}

				float anim = m.getAnimation().getValue();
				float frameX = m.getX() - 2.5F;
				float frameY = m.getY() - 2.5F;
				float frameW = m.getWidth() + 5.0F;
				float frameH = m.getHeight() + 5.0F;
				float frameR = Math.max(4.0F, Math.min(12.0F, 6.5F * m.getScale()));

				// Faint resting frame so all draggable HUD regions are visible while editing
				nvg.drawOutlineRoundedRect(frameX, frameY, frameW, frameH, frameR, 0.75F,
						new Color(255, 255, 255, 42));

				if(anim > 0.01F) {
					nvg.drawRoundedRect(frameX, frameY, frameW, frameH, frameR,
							ColorUtils.applyAlpha(primary, (int) (anim * (m.isDragging() ? 34F : 20F))));
					nvg.drawOutlineRoundedRect(frameX, frameY, frameW, frameH, frameR, 1.35F,
							ColorUtils.applyAlpha(primary, (int) (anim * 230F)));
				}
			}

			// Floating inspector pill showing name, coordinates & scale of hovered/dragged HUD
			if(badgeMod != null && badgeMod.getAnimation().getValue() > 0.05F) {
				float alpha = badgeMod.getAnimation().getValue();
				String info = String.format(Locale.ROOT, "%s  \u00b7  %d, %d  \u00b7  %.1fx",
						badgeMod.getName(), badgeMod.getX(), badgeMod.getY(), badgeMod.getScale());
				float pillW = nvg.getTextWidth(info, 8.0F, Fonts.MEDIUM) + 14F;
				float pillH = 16F;
				float pillX = Math.max(6F, Math.min(sr.getScaledWidth() - pillW - 6F,
						badgeMod.getX() + (badgeMod.getWidth() - pillW) / 2F));
				float pillY = badgeMod.getY() > pillH + 10F
						? badgeMod.getY() - pillH - 6F
						: badgeMod.getY() + badgeMod.getHeight() + 6F;
				nvg.save();
				nvg.setAlpha(alpha);
				GlassSurface.drawHud(nvg, pillX, pillY, pillW, pillH, 5.5F, alpha);
				nvg.drawOutlineRoundedRect(pillX, pillY, pillW, pillH, 5.5F, 0.8F,
						ColorUtils.applyAlpha(primary, 130));
				nvg.drawCenteredTextMid(info, pillX + (pillW / 2F), pillY + (pillH / 2F),
						Color.WHITE, 8.0F, Fonts.MEDIUM);
				nvg.restore();
			}

			// Floating bottom Liquid Glass toolbar
			drawToolbar(nvg, sr, mouseX, mouseY, accent);
		});

		new EventRenderNotification().call();
	}

	private void drawToolbar(NanoVGManager nvg, ScaledResolution sr, int mouseX, int mouseY, AccentColor accent) {
		String hint = "Drag to move  \u00b7  Scroll to scale  \u00b7  Middle-click reset";
		float hintW = nvg.getTextWidth(hint, 8.0F, Fonts.REGULAR);
		menuBtnW = 68F;
		menuBtnH = 20F;
		doneBtnW = 48F;
		doneBtnH = 20F;

		float barW = 12F + hintW + 12F + menuBtnW + 6F + doneBtnW + 8F;
		float barX = (sr.getScaledWidth() - barW) / 2F;
		float barY = sr.getScaledHeight() - TOOLBAR_HEIGHT - TOOLBAR_MARGIN_BOTTOM;

		menuBtnX = barX + 12F + hintW + 12F;
		menuBtnY = barY + (TOOLBAR_HEIGHT - menuBtnH) / 2F;
		doneBtnX = menuBtnX + menuBtnW + 6F;
		doneBtnY = menuBtnY;

		boolean menuHovered = MouseUtils.isInside(mouseX, mouseY, menuBtnX, menuBtnY, menuBtnW, menuBtnH);
		boolean doneHovered = MouseUtils.isInside(mouseX, mouseY, doneBtnX, doneBtnY, doneBtnW, doneBtnH);

		GlassSurface.drawHud(nvg, barX, barY, barW, TOOLBAR_HEIGHT, 10F, 1.0F);
		nvg.drawTextMid(hint, barX + 12F, barY + (TOOLBAR_HEIGHT / 2F),
				new Color(220, 226, 236, 210), 8.0F, Fonts.REGULAR);

		GlassSurface.drawNested(nvg, menuBtnX, menuBtnY, menuBtnW, menuBtnH, 6F, menuHovered ? 1F : 0F, 0F);
		if(menuHovered) {
			nvg.drawOutlineRoundedRect(menuBtnX, menuBtnY, menuBtnW, menuBtnH, 6F, 0.9F,
					ColorUtils.applyAlpha(accent.getColor1(), 145));
		}
		nvg.drawCenteredTextMid("Mod Menu", menuBtnX + (menuBtnW / 2F), menuBtnY + (menuBtnH / 2F),
				menuHovered ? accent.getColor1() : Color.WHITE, 8.0F, Fonts.MEDIUM);

		nvg.drawGradientRoundedRect(doneBtnX, doneBtnY, doneBtnW, doneBtnH, 6F,
				ColorUtils.applyAlpha(accent.getColor1(), doneHovered ? 255 : 220),
				ColorUtils.applyAlpha(accent.getColor2(), doneHovered ? 255 : 220));
		nvg.drawCenteredTextMid("Done", doneBtnX + (doneBtnW / 2F), doneBtnY + (doneBtnH / 2F),
				ModMenuTheme.onPrimary(), 8.0F, Fonts.DEMIBOLD);
	}

	private void closeEditor(boolean openModMenu) {
		Mix.getInstance().getProfileManager().save();
		if(openModMenu) {
			mc.displayGuiScreen(Mix.getInstance().getApi().getModMenu());
		}else if(returnScreen != null) {
			mc.displayGuiScreen(returnScreen);
		}else if(fromModMenu) {
			mc.displayGuiScreen(Mix.getInstance().getApi().getModMenu());
		}else {
			introAnimation.setDirection(Direction.BACKWARDS);
		}
	}

	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {

		if(mouseButton == 0) {
			if(MouseUtils.isInside(mouseX, mouseY, menuBtnX, menuBtnY, menuBtnW, menuBtnH)) {
				closeEditor(true);
				return;
			}
			if(MouseUtils.isInside(mouseX, mouseY, doneBtnX, doneBtnY, doneBtnW, doneBtnH)) {
				closeEditor(false);
				return;
			}
		}

		HUDMod hit = findTopHoveredMod(mouseX, mouseY);
		if(hit != null) {
			if(mouseButton == 0) {
				canSnap = true;
				hit.setDragging(true);
				hit.setDraggingX(hit.getX() - mouseX);
				hit.setDraggingY(hit.getY() - mouseY);
			}else if(mouseButton == 1) {
				canSnap = false;
				hit.setDragging(true);
				hit.setDraggingX(hit.getX() - mouseX);
				hit.setDraggingY(hit.getY() - mouseY);
			}else if(mouseButton == 2) {
				hit.setScale(1.0F);
			}
		}

		try {
			super.mouseClicked(mouseX, mouseY, mouseButton);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	@Override
	public void mouseReleased(int mouseX, int mouseY, int mouseButton) {

		for(HUDMod m : mods) {
			m.setDragging(false);
			m.captureAnchor();
		}

		super.mouseReleased(mouseX, mouseY, mouseButton);
	}

	@Override
	public void keyTyped(char typedChar, int keyCode) {
		if(keyCode == Keyboard.KEY_ESCAPE) {
			closeEditor(false);
		}
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}
}
