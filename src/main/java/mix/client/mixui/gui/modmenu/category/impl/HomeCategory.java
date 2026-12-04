package mix.client.mixui.gui.modmenu.category.impl;

import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.GuiEditHUD;
import mix.client.mixui.gui.modmenu.GuiModMenu;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.gui.modmenu.category.Category;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AccountManager;
import mix.client.mixui.management.account.AvatarManager;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.color.ColorManager;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.ModCategory;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.nanovg.font.MaterialIcons;
import mix.client.mixui.management.profile.MenuPrefs;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.render.GlassSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

public class HomeCategory extends Category {

	private static final float MARGIN = 24F;
	private static final float GAP = 14F;
	private static final float FAVORITE_HEADER = 38F;
	private static final float FAVORITE_ROW_HEIGHT = 30F;
	private static final float FAVORITE_ROW_GAP = 6F;
	private static final float FAVORITE_COLUMN_GAP = 12F;

	public HomeCategory(GuiModMenu parent) {
		super(parent, TranslateText.HOME, Icon.HOME, false);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {

		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		ColorManager colorManager = instance.getColorManager();
		AccountManager accountManager = instance.getAccountManager();
		AccentColor currentColor = colorManager.getCurrentColor();

		float contentX = getX() + MARGIN;
		float contentY = getY() + 16F;
		float contentWidth = getWidth() - (MARGIN * 2F);
		float contentBottom = getY() + getHeight() - 16F;
		float contentHeight = contentBottom - contentY;
		float heroHeight = clamp(contentHeight * 0.42F, 148F, 196F);
		float heroWidth = contentWidth;

		// Welcome hero
		File headFile = AvatarManager.getInstance().getAvatarFile(accountManager.getCurrentAccount());

		GlassSurface.draw(nvg, contentX, contentY, heroWidth, heroHeight, DesignTokens.RADIUS_CARD, 0F, 0F);
		nvg.drawGradientRoundedRect(contentX + 2F, contentY + 12F, 3.5F, heroHeight - 24F, 1.75F, currentColor.getColor1(), currentColor.getColor2());

		float avatarSize = clamp(heroHeight * 0.40F, 52F, 76F);
		float avatarY = contentY + ((heroHeight - avatarSize) / 2F);
		float textX = contentX + 22F + avatarSize + 18F;

		if(headFile == null || !headFile.exists()) {
			nvg.drawPlayerHead(new ResourceLocation("textures/entity/steve.png"), contentX + 22F, avatarY, avatarSize, avatarSize, 14);
		}else {
			nvg.drawRoundedImage(headFile, contentX + 22F, avatarY, avatarSize, avatarSize, 14);
		}

		Account account = accountManager.getCurrentAccount();
		String accountName = account != null ? account.getName()
				: Minecraft.getMinecraft().getSession().getUsername();
		float textY = contentY + (heroHeight / 2F) - 38F;

		nvg.drawText(TranslateText.WELCOME_TO_MIX.getText(), textX, textY, ModMenuTheme.onSurface(), 16, Fonts.DEMIBOLD);
		nvg.drawText(accountName == null ? "-" : accountName, textX, textY + 24F, ModMenuTheme.primary(), 12, Fonts.MEDIUM);

		String version = "MixClient " + instance.getVersion();
		float versionWidth = nvg.getTextWidth(version, 9.5F, Fonts.MEDIUM) + 20F;
		GlassSurface.drawNested(nvg, textX, textY + 46F, versionWidth, 22, 11, 0F, 0F);
		nvg.drawCenteredTextMid(version, textX + (versionWidth / 2F), textY + 57F, ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.MEDIUM);

		// Accent theme swatch pill next to version badge
		String themeName = currentColor.getName();
		float themePillX = textX + versionWidth + 8F;
		float themePillW = nvg.getTextWidth(themeName, 9.5F, Fonts.MEDIUM) + 28F;
		if(themePillX + themePillW < contentX + heroWidth - 220F) {
			GlassSurface.drawNested(nvg, themePillX, textY + 46F, themePillW, 22, 11, 0F, 0F);
			nvg.drawCircle(themePillX + 11F, textY + 57F, 3.5F, currentColor.getColor1());
			nvg.drawTextMid(themeName, themePillX + 19F, textY + 57F, ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.MEDIUM);
		}

		// Right-side live status + quick action buttons
		int activeMods = getActiveModCount();
		String activeText = activeMods + " / " + getTotalMods() + " active";
		float statW = nvg.getTextWidth(activeText, 9.5F, Fonts.MEDIUM) + 26F;
		float rightEdge = contentX + heroWidth - 20F;
		float statY = contentY + 20F;
		GlassSurface.drawNested(nvg, rightEdge - statW, statY, statW, 22F, 11F, 0F, 0F);
		nvg.drawCircle(rightEdge - statW + 10F, statY + 11F, 3.0F, ModMenuTheme.success());
		nvg.drawTextMid(activeText, rightEdge - statW + 18F, statY + 11F, ModMenuTheme.onSurface(), 9.5F, Fonts.MEDIUM);

		float btnH = 30F;
		float btnY = contentY + heroHeight - btnH - 20F;
		float hudBtnW = 94F;
		float modsBtnW = 108F;
		float hudBtnX = rightEdge - hudBtnW;
		float modsBtnX = hudBtnX - 8F - modsBtnW;
		boolean modsHover = MouseUtils.isInside(mouseX, mouseY, modsBtnX, btnY, modsBtnW, btnH);
		boolean hudHover = MouseUtils.isInside(mouseX, mouseY, hudBtnX, btnY, hudBtnW, btnH);

		nvg.drawGradientRoundedRect(modsBtnX, btnY, modsBtnW, btnH, 9F,
				ColorUtils.applyAlpha(currentColor.getColor1(), modsHover ? 255 : 225),
				ColorUtils.applyAlpha(currentColor.getColor2(), modsHover ? 255 : 225));
		nvg.drawCenteredTextMid("Browse Mods", modsBtnX + (modsBtnW / 2F), btnY + (btnH / 2F),
				ModMenuTheme.onPrimary(), 10F, Fonts.DEMIBOLD);

		GlassSurface.drawNested(nvg, hudBtnX, btnY, hudBtnW, btnH, 9F, hudHover ? 1F : 0F, 0F);
		if(hudHover) {
			nvg.drawOutlineRoundedRect(hudBtnX, btnY, hudBtnW, btnH, 9F, 1.0F, ModMenuTheme.primaryBorder(140));
		}
		nvg.drawCenteredTextMid("Edit HUD", hudBtnX + (hudBtnW / 2F), btnY + (btnH / 2F),
				hudHover ? ModMenuTheme.primary() : ModMenuTheme.onSurface(), 10F, Fonts.MEDIUM);

		// Favourites: the mods the user starred are listed right here and can be
		// toggled without opening the module browser.  (The music player stays
		// hidden until the NetEase player works again, its category is still in
		// the navigation rail.)
		FavoriteLayout layout = getFavoriteLayout();
		ArrayList<Mod> favoriteMods = getFavoriteMods();
		int favoriteCount = MenuPrefs.getInstance().getFavoriteCount();
		int totalMods = getTotalMods();

		GlassSurface.draw(nvg, contentX, layout.top, contentWidth, layout.height, DesignTokens.RADIUS_CARD, 0F, 0F);

		float headerY = layout.top + 14F;
		boolean headerHovered = MouseUtils.isInside(mouseX, mouseY, contentX, layout.top, contentWidth, 34F);
		float arrowSize = 22F;
		float arrowX = contentX + contentWidth - 18F - arrowSize;
		float arrowY = headerY - 4F;

		nvg.drawText(TranslateText.FAVORITE.getText(), contentX + 18F, headerY, ModMenuTheme.onSurface(), 13, Fonts.DEMIBOLD);

		GlassSurface.drawNested(nvg, arrowX, arrowY, arrowSize, arrowSize, arrowSize / 2F,
				headerHovered ? 1F : 0F, 0F);
		nvg.drawCenteredText(Icon.ARROW_RIGHT, arrowX + (arrowSize / 2F), arrowY + 5.5F,
				headerHovered ? ModMenuTheme.primary() : ModMenuTheme.onSurfaceVariant(), 12, Fonts.ICON);

		String counter = favoriteCount + " / " + totalMods + "  " + TranslateText.MODULE.getText();
		nvg.drawText(counter, arrowX - 12F - nvg.getTextWidth(counter, 9.5F, Fonts.REGULAR), headerY + 3F,
				ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.REGULAR);

		if(favoriteMods.isEmpty()) {

			float centerY = layout.listTop + (layout.listHeight / 2F);

			nvg.drawCenteredText(Icon.STAR, contentX + (contentWidth / 2F), centerY - 44F,
					ModMenuTheme.applyAlpha(ModMenuTheme.onSurfaceVariant(), 55), 30F, Fonts.ICON);
			nvg.drawCenteredText(TranslateText.FAVORITE_EMPTY.getText(), contentX + (contentWidth / 2F), centerY - 6F,
					ModMenuTheme.onSurfaceVariant(), 10.5F, Fonts.MEDIUM);
			nvg.drawCenteredText(TranslateText.FAVORITE_EMPTY_HINT.getText(), contentX + (contentWidth / 2F), centerY + 12F,
					ModMenuTheme.applyAlpha(ModMenuTheme.onSurfaceVariant(), 150), 9F, Fonts.REGULAR);

		}else {

			int capacity = layout.columns * layout.rowsPerColumn;

			for(int i = 0; i < favoriteMods.size() && i < capacity; i++) {

				Mod m = favoriteMods.get(i);
				float rowX = layout.rowX(i);
				float rowY = layout.rowY(i);
				float animation = m.getAnimation().getValue();
				boolean hovered = MouseUtils.isInside(mouseX, mouseY, rowX, rowY, layout.rowWidth, FAVORITE_ROW_HEIGHT);

				m.getAnimation().setAnimation(m.isToggled() ? 1.0F : 0.0F, 11);

				GlassSurface.drawNested(nvg, rowX, rowY, layout.rowWidth, FAVORITE_ROW_HEIGHT, 10F,
						hovered ? 1F : 0F, 0F);

				if(hovered) {
					nvg.drawOutlineRoundedRect(rowX, rowY, layout.rowWidth, FAVORITE_ROW_HEIGHT, 10F, 1F,
							ColorUtils.applyAlpha(currentColor.getColor1(), 130));
				}

				nvg.drawRoundedRect(rowX + 8F, rowY + 7F, 16F, 16F, 5F,
						ModMenuTheme.mix(ModMenuTheme.surfaceContainerHigh(), ModMenuTheme.primaryContainer(), animation));
				// 与模组卡片同一套居中约定：drawCenteredTextMid 按字形包围盒居中，
				// 换 Material Symbols 字体后不需要再手调 y 偏移。
				nvg.drawCenteredTextMid(getModIcon(m), rowX + 16F, rowY + 15F,
						ModMenuTheme.mix(ModMenuTheme.onSurfaceVariant(), ModMenuTheme.onPrimaryContainer(), animation), 11F, Fonts.MATERIAL);

				nvg.drawText(nvg.getLimitText(m.getName(), 10.5F, Fonts.MEDIUM, layout.rowWidth - 110F), rowX + 32F, rowY + 10F,
						ModMenuTheme.onSurface(), 10.5F, Fonts.MEDIUM);

				nvg.drawCenteredTextMid(MaterialIcons.STAR, rowX + layout.rowWidth - 44F, rowY + 15F,
						ModMenuTheme.primary(), 14F, Fonts.MATERIAL);

				float switchX = rowX + layout.rowWidth - 34F;
				float switchY = rowY + 6F;

				nvg.drawRoundedRect(switchX, switchY, 30, 16, 8,
						ModMenuTheme.mix(ModMenuTheme.surfaceContainerHighest(), ModMenuTheme.primary(), animation));
				nvg.drawRoundedRect(switchX + 2 + (animation * 14), switchY + 2, 12, 12, 6, Color.WHITE);
			}
		}
	}

	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {

		if(mouseButton != 0) {
			return;
		}

		float contentX = getX() + MARGIN;
		float contentY = getY() + 16F;
		float contentWidth = getWidth() - (MARGIN * 2F);
		float contentBottom = getY() + getHeight() - 16F;
		float heroHeight = clamp((contentBottom - contentY) * 0.42F, 148F, 196F);
		float rightEdge = contentX + contentWidth - 20F;
		float btnH = 30F;
		float btnY = contentY + heroHeight - btnH - 20F;
		float hudBtnW = 94F;
		float modsBtnW = 108F;
		float hudBtnX = rightEdge - hudBtnW;
		float modsBtnX = hudBtnX - 8F - modsBtnW;

		if(MouseUtils.isInside(mouseX, mouseY, modsBtnX, btnY, modsBtnW, btnH)) {
			openAllModules();
			return;
		}
		if(MouseUtils.isInside(mouseX, mouseY, hudBtnX, btnY, hudBtnW, btnH)) {
			Minecraft.getMinecraft().displayGuiScreen(new GuiEditHUD(true));
			return;
		}

		FavoriteLayout layout = getFavoriteLayout();

		if(!MouseUtils.isInside(mouseX, mouseY, contentX, layout.top, contentWidth, layout.height)) {
			return;
		}

		ArrayList<Mod> favoriteMods = getFavoriteMods();
		int capacity = layout.columns * layout.rowsPerColumn;

		for(int i = 0; i < favoriteMods.size() && i < capacity; i++) {

			Mod m = favoriteMods.get(i);
			float rowX = layout.rowX(i);
			float rowY = layout.rowY(i);

			if(!MouseUtils.isInside(mouseX, mouseY, rowX, rowY, layout.rowWidth, FAVORITE_ROW_HEIGHT)) {
				continue;
			}

			if(MouseUtils.isInside(mouseX, mouseY, rowX + layout.rowWidth - 54F, rowY + 3F, 22F, FAVORITE_ROW_HEIGHT - 6F)) {
				MenuPrefs.getInstance().toggleFavorite(m.getNameKey());
			}else {
				m.toggle();
			}

			return;
		}

		// Header or empty space: open the complete favourite list.
		openFavoriteList();
	}

	private void openFavoriteList() {

		Category moduleCategory = getParent().getCategoryByClass(ModuleCategory.class);

		if(moduleCategory instanceof ModuleCategory) {
			((ModuleCategory) moduleCategory).setFilterCategory(ModCategory.FAVORITE);
			getParent().setCurrentCategory(moduleCategory);
			moduleCategory.scroll.setScrollPosition(0);
		}
	}

	private void openAllModules() {

		Category moduleCategory = getParent().getCategoryByClass(ModuleCategory.class);

		if(moduleCategory instanceof ModuleCategory) {
			((ModuleCategory) moduleCategory).setFilterCategory(ModCategory.ALL);
			getParent().setCurrentCategory(moduleCategory);
			moduleCategory.scroll.setScrollPosition(0);
		}
	}

	private int getActiveModCount() {
		int active = 0;
		for(Mod m : Mix.getInstance().getModManager().getMods()) {
			if(m.isToggled() && !m.isHide()) {
				active++;
			}
		}
		return active;
	}

	private ArrayList<Mod> getFavoriteMods() {

		ArrayList<Mod> result = new ArrayList<Mod>();
		List<String> favorites = MenuPrefs.getInstance().getFavorites();
		ArrayList<Mod> mods = Mix.getInstance().getModManager().getMods();

		for(String nameKey : favorites) {

			if(nameKey == null) {
				continue;
			}

			for(Mod m : mods) {

				if(nameKey.equals(m.getNameKey()) && !m.isHide()) {
					result.add(m);
					break;
				}
			}
		}

		return result;
	}

	private String getModIcon(Mod m) {

		Category moduleCategory = getParent().getCategoryByClass(ModuleCategory.class);

		if(moduleCategory instanceof ModuleCategory) {
			return ((ModuleCategory) moduleCategory).getModIconFor(m);
		}

		return Icon.SLIDERS;
	}

	private FavoriteLayout getFavoriteLayout() {

		FavoriteLayout layout = new FavoriteLayout();

		float contentY = getY() + 16F;
		float contentWidth = getWidth() - (MARGIN * 2F);
		float contentBottom = getY() + getHeight() - 16F;
		float contentHeight = contentBottom - contentY;
		float heroHeight = clamp(contentHeight * 0.42F, 148F, 196F);

		layout.top = contentY + heroHeight + GAP;
		layout.height = contentBottom - layout.top;
		layout.listTop = layout.top + FAVORITE_HEADER;
		layout.listHeight = Math.max(0F, layout.top + layout.height - 10F - layout.listTop);
		layout.columns = Math.max(1, (int) ((contentWidth - 36F + FAVORITE_COLUMN_GAP) / 220F));
		layout.rowsPerColumn = Math.max(1, (int) ((layout.listHeight + FAVORITE_ROW_GAP) / (FAVORITE_ROW_HEIGHT + FAVORITE_ROW_GAP)));
		layout.rowWidth = (contentWidth - 36F - (FAVORITE_COLUMN_GAP * (layout.columns - 1))) / layout.columns;
		layout.contentX = getX() + MARGIN;

		return layout;
	}

	private static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}

	private int getTotalMods() {

		Category moduleCategory = getParent().getCategoryByClass(ModuleCategory.class);

		if(moduleCategory instanceof ModuleCategory) {
			return ((ModuleCategory) moduleCategory).getTotalMods();
		}

		return Mix.getInstance().getModManager().getMods().size();
	}

	private class FavoriteLayout {

		private float contentX;
		private float top;
		private float height;
		private float listTop;
		private float listHeight;
		private int columns;
		private int rowsPerColumn;
		private float rowWidth;

		private float rowX(int index) {
			return contentX + 18F + ((index / rowsPerColumn) * (rowWidth + FAVORITE_COLUMN_GAP));
		}

		private float rowY(int index) {
			return listTop + ((index % rowsPerColumn) * (FAVORITE_ROW_HEIGHT + FAVORITE_ROW_GAP));
		}
	}
}
