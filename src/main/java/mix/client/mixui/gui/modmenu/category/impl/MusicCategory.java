package mix.client.mixui.gui.modmenu.category.impl;

import java.awt.Color;
import java.io.File;

import org.lwjgl.input.Mouse;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.CategoryIslandRenderer;
import mix.client.mixui.gui.modmenu.GuiModMenu;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.gui.modmenu.category.Category;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.impl.GlobalSettingsMod;
import mix.client.mixui.management.music.Music;
import mix.client.mixui.management.music.MusicManager;
import mix.client.mixui.management.music.MusicType;
import mix.client.mixui.management.music.systemmedia.SystemMediaBridge;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.ui.comp.impl.CompSlider;
import mix.client.mixui.ui.comp.impl.field.CompTextBox;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.SearchUtils;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.mouse.MouseUtils;
import net.minecraft.util.ResourceLocation;

/**
 * Trang nhạc: thư viện cục bộ, hàng đợi, và nhạc hệ thống đang phát.
 *
 * <p>Ba khu vực thay thế toàn bộ giao diện nhạc cũ. Phát nhạc cục bộ
 * chạy trên engine riêng; nhạc đang phát trên máy (Spotify, trình duyệt…)
 * chỉ được <b>nhận diện và điều khiển</b>, không phát lại trong game. Thanh
 * phát ở đáy hiển thị "ai đang ra tiếng": engine cục bộ ưu tiên, nếu không
 * thì rơi về phiên media hệ thống.</p>
 */
public class MusicCategory extends Category {

	private final CategoryIslandRenderer chipIsland = new CategoryIslandRenderer();

	private static final float MARGIN = 24F;
	private static final float ROW_HEIGHT = 54F;
	private static final float ROW_GAP = 8F;
	private static final float BAR_HEIGHT = 64F;
	private static final float CHIP_HEIGHT = 26F;

	private static final float LOCAL_FILTER_HEIGHT = 24F;
	private static final float LOCAL_FILTER_OFFSET = LOCAL_FILTER_HEIGHT + 12F;

	private static final float SEEK_HIT_PAD = 8F;

	/** Chiều cao thẻ "đang phát trên máy" ở khu vực SYSTEM. */
	private static final float SYSTEM_CARD_HEIGHT = 96F;

	private enum Section {
		LOCAL(TranslateText.MEDIA_NAV_LOCAL),
		QUEUE(TranslateText.MEDIA_NAV_QUEUE),
		SYSTEM(TranslateText.MEDIA_NAV_SYSTEM);

		private final TranslateText label;

		private Section(TranslateText label) {
			this.label = label;
		}

		public String getLabel() {
			return label.getText();
		}
	}

	private Section section = Section.LOCAL;
	private MusicType currentType;

	private CompSlider volumeSlider;
	private boolean openDownloader;
	private SimpleAnimation downloaderAnimation = new SimpleAnimation();
	private CompTextBox textBox = new CompTextBox();

	// 拖动进度：按下 seek 一次，拖动只改显示，松手再落一次
	private boolean seeking;
	private float seekFraction;

	public MusicCategory(GuiModMenu parent) {
		super(parent, TranslateText.MUSIC, Icon.MUSIC, true);
	}

	@Override
	public void onShown() {
		chipIsland.reset();
	}

	@Override
	public void initGui() {
		section = Section.LOCAL;
		currentType = MusicType.ALL;
		openDownloader = false;
		seeking = false;
		seekFraction = 0F;
		textBox.setText("");
		textBox.setFocused(false);
		textBox.setDefaultText(TranslateText.MEDIA_SYSTEM_HINT.getText());
		if(volumeSlider == null) {
			volumeSlider = new CompSlider(GlobalSettingsMod.getInstance().getVolumeSetting());
		}
	}

	@Override
	public void initCategory() {
	}

	@Override
	public boolean isSubPageOpen() {
		return openDownloader;
	}

	@Override
	public void keyTyped(char typedChar, int keyCode) {
		if(openDownloader) {
			textBox.keyTyped(typedChar, keyCode);
		}
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		AccentColor accent = instance.getColorManager().getCurrentColor();
		MusicManager musicManager = instance.getMusicManager();

		float chipY = getY() + 10F;
		float viewTop = CategoryIslandRenderer.viewportTop(chipY, CHIP_HEIGHT);
		float listTop = CategoryIslandRenderer.contentTop(chipY, CHIP_HEIGHT);

		float barX = barX();
		float barY = barY();
		float barWidth = barWidth();
		float listBottom = barY;
		float listHeight = listBottom - viewTop - 8F;

		updateSeekDrag(mouseX);

		float chipRowWidth = chipRowWidth(nvg);
		float chipStartX = getX() + MARGIN;

		float contentHeight = sectionContentHeight(musicManager, listTop);
		scroll.setMaxScroll(Math.max(0F,
				CategoryIslandRenderer.topSpacer(CHIP_HEIGHT) + contentHeight - listHeight));

		nvg.save();
		nvg.scissor(getX(), viewTop, getWidth(), listHeight);
		nvg.translate(0, scroll.getValue());
		drawSectionRows(nvg, mouseX, mouseY, listTop, chipStartX, chipY, chipRowWidth);
		nvg.restore();

		CategoryIslandRenderer.drawScrollFade(nvg, getX(), getWidth(), chipY, CHIP_HEIGHT, ModMenuTheme.surface());
		drawSectionChips(nvg, mouseX, mouseY, accent, chipStartX, chipY, chipRowWidth);

		downloaderAnimation.setAnimation(openDownloader ? 1.0F : 0.0F, 16);
		if(openDownloader || downloaderAnimation.getValue() > 0.01F) {
			nvg.save();
			nvg.translate(0, 50 - (downloaderAnimation.getValue() * 50));
			float downloaderX = barX + barWidth - 260F;
			float downloaderY = barY - 46F;
			nvg.drawRoundedRect(downloaderX, downloaderY, 250, 38, 12, ModMenuTheme.surfaceContainer());
			textBox.setPosition(downloaderX + 8, downloaderY + 7, 198, 24);
			textBox.draw(mouseX, mouseY, partialTicks);
			nvg.drawRoundedRect(downloaderX + 214, downloaderY + 7, 24, 24, 12, ModMenuTheme.primary());
			nvg.drawCenteredText(Icon.DOWNLOAD, downloaderX + 226, downloaderY + 12, Color.WHITE, 12, Fonts.ICON);
			nvg.restore();
		}

		drawPlayerBar(nvg, mouseX, mouseY, partialTicks, musicManager, accent, barX, barY, barWidth);
		musicManager.setVolume();
	}

	/* ---------------- top navigation ---------------- */

	private float chipWidth(NanoVGManager nvg, Section s) {
		return nvg.getTextWidth(s.getLabel(), 10.5F, Fonts.MEDIUM) + 26F;
	}

	private float chipRowWidth(NanoVGManager nvg) {
		Section[] all = Section.values();
		float width = 0F;
		for(int i = 0; i < all.length; i++) {
			width += chipWidth(nvg, all[i]);
			if(i < all.length - 1) {
				width += 8F;
			}
		}
		return width;
	}

	private void drawSectionChips(NanoVGManager nvg, int mouseX, int mouseY, AccentColor accent,
			float chipStartX, float chipY, float chipRowWidth) {

		chipIsland.draw(nvg, chipStartX, chipY, chipRowWidth, CHIP_HEIGHT, getX() + getWidth() - MARGIN);

		float chipX = chipStartX;
		for(Section s : Section.values()) {
			float width = chipWidth(nvg, s);
			boolean selected = s == section;
			boolean hovered = MouseUtils.isInside(mouseX, mouseY, chipX, chipY, width, CHIP_HEIGHT);
			String label = s.getLabel();
			if(selected) {
				nvg.drawGradientRoundedRect(chipX, chipY, width, CHIP_HEIGHT, CHIP_HEIGHT / 2F,
						accent.getColor1(), accent.getColor2());
				nvg.drawText(label, chipX + 13F, chipY + 8F, Color.WHITE, 10.5F, Fonts.MEDIUM);
			}else {
				nvg.drawRoundedRect(chipX, chipY, width, CHIP_HEIGHT, CHIP_HEIGHT / 2F,
						hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainer());
				nvg.drawText(label, chipX + 13F, chipY + 8F, ModMenuTheme.onSurfaceVariant(), 10.5F, Fonts.MEDIUM);
			}
			chipX += width + 8F;
		}
	}

	private void setSection(Section next) {
		if(next == null || next == section) {
			return;
		}
		section = next;
		textBox.setFocused(false);
		scroll.setScrollPosition(0F);
	}

	/* ---------------- list ---------------- */

	private float sectionContentHeight(MusicManager musicManager, float listTop) {
		switch(section) {
			case LOCAL:
				return LOCAL_FILTER_OFFSET + listSpan(countLocalRows(musicManager));
			case QUEUE:
				return listSpan(countLocalRows(musicManager));
			case SYSTEM:
				return SYSTEM_CARD_HEIGHT + ROW_GAP;
			default:
				return 0F;
		}
	}

	private float listSpan(int count) {
		return count <= 0 ? 0F : count * (ROW_HEIGHT + ROW_GAP) - ROW_GAP;
	}

	private int countLocalRows(MusicManager musicManager) {
		int count = 0;
		for(Music m : musicManager.getMusics()) {
			if(!filter(m)) {
				count++;
			}
		}
		return count;
	}

	private void drawSectionRows(NanoVGManager nvg, int mouseX, int mouseY,
			float listTop, float chipStartX, float chipY, float chipRowWidth) {
		switch(section) {
			case LOCAL:
				drawLocalFilterRow(nvg, mouseX, mouseY, listTop);
				drawLocalRows(nvg, mouseX, mouseY, listTop + LOCAL_FILTER_OFFSET,
						chipStartX, chipY, chipRowWidth, false);
				break;
			case QUEUE:
				drawLocalRows(nvg, mouseX, mouseY, listTop, chipStartX, chipY, chipRowWidth, true);
				break;
			case SYSTEM:
				drawSystemCard(nvg, mouseX, mouseY, listTop);
				break;
			default:
				break;
		}
	}

	private void drawLocalFilterRow(NanoVGManager nvg, int mouseX, int mouseY, float listTop) {
		AccentColor accent = Mix.getInstance().getColorManager().getCurrentColor();
		float x = getX() + MARGIN;
		for(MusicType type : MusicType.values()) {
			String name = type.getName();
			float width = nvg.getTextWidth(name, 9.5F, Fonts.MEDIUM) + 22F;
			boolean selected = type.equals(currentType);
			boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, listTop + scroll.getValue(),
					width, LOCAL_FILTER_HEIGHT);
			if(selected) {
				nvg.drawGradientRoundedRect(x, listTop, width, LOCAL_FILTER_HEIGHT, LOCAL_FILTER_HEIGHT / 2F,
						accent.getColor1(), accent.getColor2());
				nvg.drawText(name, x + 11F, listTop + 7F, Color.WHITE, 9.5F, Fonts.MEDIUM);
			}else {
				nvg.drawRoundedRect(x, listTop, width, LOCAL_FILTER_HEIGHT, LOCAL_FILTER_HEIGHT / 2F,
						hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
				nvg.drawText(name, x + 11F, listTop + 7F, ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.MEDIUM);
			}
			x += width + 6F;
		}
	}

	/**
	 * Hàng nhạc cục bộ. Khi {@code queueMode} bật, hàng đang phát được tô accent
	 * và hàng không có nút sao/thùng rác (đây là chế độ xem của HÀNG ĐỢI).
	 */
	private void drawLocalRows(NanoVGManager nvg, int mouseX, int mouseY,
			float listTop, float chipStartX, float chipY, float chipRowWidth, boolean queueMode) {

		MusicManager musicManager = Mix.getInstance().getMusicManager();
		Music current = musicManager.getCurrentMusic();
		int index = 0;
		boolean drewAny = false;

		for(Music m : musicManager.getMusics()) {
			if(filter(m)) {
				continue;
			}
			drewAny = true;
			float rowY = listTop + index * (ROW_HEIGHT + ROW_GAP);
			float rowX = getX() + MARGIN;
			float rowWidth = getWidth() - MARGIN * 2F;
			boolean active = queueMode && m.equals(current);
			boolean hovered = MouseUtils.isInside(mouseX, mouseY, rowX, rowY + scroll.getValue(), rowWidth, ROW_HEIGHT)
					&& !CategoryIslandRenderer.overIsland(mouseX, mouseY, chipStartX, chipY, chipRowWidth, CHIP_HEIGHT);
			nvg.drawRoundedRect(rowX, rowY, rowWidth, ROW_HEIGHT, 12, active
					? ModMenuTheme.mix(ModMenuTheme.surfaceContainerLow(), ModMenuTheme.primary(), 0.14F)
					: (hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow()));

			if(m.getIcon() == null) {
				nvg.drawRoundedImage(new ResourceLocation("mixclient/music.png"), rowX + 8, rowY + 8, 38, 38, 10);
			}else {
				nvg.drawRoundedImage(m.getIcon(), rowX + 8, rowY + 8, 38, 38, 10);
			}
			nvg.drawText(nvg.getLimitText(m.getName(), 11, Fonts.MEDIUM, Math.max(140F, rowWidth - 220F)),
					rowX + 58, rowY + 11, ModMenuTheme.onSurface(), 11, Fonts.MEDIUM);
			nvg.drawText(m.getType().getName(), rowX + 58, rowY + 30,
					ModMenuTheme.onSurfaceVariant(), 9, Fonts.REGULAR);

			if(queueMode) {
				if(active) {
					nvg.drawText(Icon.MUSIC, rowX + rowWidth - 40, rowY + 20,
							ModMenuTheme.primary(), 11, Fonts.ICON);
				}
			}else {
				m.getFavoriteAnimation().setAnimation(m.getType().equals(MusicType.FAVORITE) ? 1.0F : 0.0F, 16);
				nvg.drawText(Icon.STAR, rowX + rowWidth - 58, rowY + 20,
						ModMenuTheme.onSurfaceVariant(), 13, Fonts.ICON);
				nvg.drawText(Icon.STAR_FILL, rowX + rowWidth - 58, rowY + 20,
						new Color(255, 193, 74, (int) (m.getFavoriteAnimation().getValue() * 255)), 13, Fonts.ICON);
				nvg.drawText(Icon.TRASH, rowX + rowWidth - 34, rowY + 20, ModMenuTheme.error(), 13, Fonts.ICON);
			}
			index++;
		}

		if(!drewAny) {
			drawEmptyHint(nvg, listTop, queueMode
					? TranslateText.MEDIA_QUEUE_EMPTY.getText()
					: TranslateText.MEDIA_LOCAL_EMPTY.getText());
		}
	}

	/** Khu vực SYSTEM: một thẻ duy nhất mô tả phiên media hệ thống hiện tại. */
	private void drawSystemCard(NanoVGManager nvg, int mouseX, int mouseY, float listTop) {
		Mix instance = Mix.getInstance();
		AccentColor accent = instance.getColorManager().getCurrentColor();
		SystemMediaBridge bridge = instance.getSystemMediaBridge();
		SystemMediaBridge.Snapshot snapshot = bridge == null ? null : bridge.getSnapshot();

		float x = getX() + MARGIN;
		float width = getWidth() - MARGIN * 2F;
		nvg.drawRoundedRect(x, listTop, width, SYSTEM_CARD_HEIGHT, 14, ModMenuTheme.surfaceContainer());

		if(snapshot == null || !snapshot.present) {
			nvg.drawText(nvg.getLimitText(TranslateText.MEDIA_SYSTEM_EMPTY.getText(), 12, Fonts.MEDIUM, width - 60F),
					x + 20, listTop + 24, ModMenuTheme.onSurface(), 12, Fonts.MEDIUM);
			nvg.drawText(nvg.getLimitText(TranslateText.MEDIA_SYSTEM_HINT.getText(), 9.5F, Fonts.REGULAR, width - 60F),
					x + 20, listTop + 48, ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.REGULAR);
			return;
		}

		// ảnh bìa hệ thống (file cover.bin do bridge ghi lại, tự nạp lại khi đổi)
		File cover = bridge.getCoverFile();
		if(cover != null && cover.isFile()) {
			nvg.drawRoundedImage(cover, x + 14, listTop + 14, 68, 68, 12);
		}else {
			nvg.drawRoundedImage(new ResourceLocation("mixclient/music.png"), x + 14, listTop + 14, 68, 68, 12);
		}

		float textX = x + 94;
		float textMax = width - 190F;
		nvg.drawText(nvg.getLimitText(snapshot.title, 12.5F, Fonts.MEDIUM, textMax),
				textX, listTop + 18, ModMenuTheme.onSurface(), 12.5F, Fonts.MEDIUM);
		String artist = snapshot.artist.isEmpty() ? snapshot.appLabel() : snapshot.artist;
		nvg.drawText(nvg.getLimitText(artist, 9.5F, Fonts.REGULAR, textMax),
				textX, listTop + 38, ModMenuTheme.onSurfaceVariant(), 9.5F, Fonts.REGULAR);
		nvg.drawText(snapshot.playing ? Icon.PLAY : Icon.PAUSE, textX, listTop + 56,
				ModMenuTheme.primary(), 11, Fonts.ICON);
		nvg.drawText((snapshot.playing ? "" : "") + snapshot.appLabel(), textX + 18, listTop + 56,
				ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);

		// thanh tiến độ + thời gian (không kéo được: SMTC không có seek)
		float progressY = listTop + SYSTEM_CARD_HEIGHT - 24F;
		float progressW = width - 40F;
		nvg.drawRoundedRect(x + 20, progressY, progressW, 4, 2, ModMenuTheme.surfaceContainerHighest());
		float fraction = snapshot.progress();
		if(fraction > 0F) {
			nvg.drawGradientRoundedRect(x + 20, progressY, Math.max(4F, progressW * fraction), 4, 2,
					accent.getColor1(), accent.getColor2());
		}
		if(snapshot.duration > 0D) {
			nvg.drawText(formatDuration((long) (snapshot.position() * 1000D)) + " / " + formatDuration((long) (snapshot.duration * 1000D)),
					x + 20, progressY + 12, ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);
		}

		// ba nút điều khiển ở góc phải
		float buttonsX = x + width - 118F;
		drawSystemControl(nvg, Icon.BACK, buttonsX, listTop + 22, snapshot.canPrev, mouseX, mouseY);
		drawSystemControl(nvg, snapshot.playing ? Icon.PAUSE : Icon.PLAY, buttonsX + 44, listTop + 16, snapshot.canPlayPause, mouseX, mouseY);
		drawSystemControl(nvg, Icon.FORWARD, buttonsX + 88, listTop + 22, snapshot.canNext, mouseX, mouseY);
	}

	private void drawSystemControl(NanoVGManager nvg, String icon, float x, float y,
			boolean enabled, int mouseX, int mouseY) {
		AccentColor accent = Mix.getInstance().getColorManager().getCurrentColor();
		boolean hovered = enabled && MouseUtils.isInside(mouseX, mouseY, x, y, 30, 30);
		if(icon.equals(Icon.PAUSE) || icon.equals(Icon.PLAY)) {
			nvg.drawGradientRoundedRect(x, y, 34, 34, 17, accent.getColor1(), accent.getColor2());
			nvg.drawCenteredText(icon, x + 17, y + 17 - 8, Color.WHITE, 15, Fonts.ICON);
		}else {
			nvg.drawRoundedRect(x, y, 30, 30, 15,
					hovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
			nvg.drawCenteredText(icon, x + 15, y + 15 - 8,
					enabled ? ModMenuTheme.onSurface() : ModMenuTheme.onSurfaceVariant(), 13, Fonts.ICON);
		}
	}

	private void drawEmptyHint(NanoVGManager nvg, float y, String hint) {
		nvg.drawText(nvg.getLimitText(hint, 10.5F, Fonts.REGULAR, getWidth() - MARGIN * 2F),
				getX() + MARGIN, y + 14F, ModMenuTheme.onSurfaceVariant(), 10.5F, Fonts.REGULAR);
	}

	/* ---------------- player bar ---------------- */

	private float barX() {
		return getX() + MARGIN;
	}

	private float barY() {
		return getY() + getHeight() - BAR_HEIGHT - 8F;
	}

	private float barWidth() {
		return getWidth() - MARGIN * 2F;
	}

	private float progressWidth() {
		return Math.max(100F, Math.min(barWidth() * 0.28F, 220F));
	}

	private float progressX() {
		return barX() + 64F;
	}

	private float progressY() {
		return barY() + 40F;
	}

	/** Thanh phát đang hiển thị nguồn cục bộ hay nguồn hệ thống. */
	private boolean isLocalBar(MusicManager musicManager) {
		return musicManager != null && musicManager.isLoaded();
	}

	private void drawPlayerBar(NanoVGManager nvg, int mouseX, int mouseY, float partialTicks,
			MusicManager musicManager, AccentColor accent, float barX, float barY, float barWidth) {

		nvg.drawRoundedRect(barX, barY, barWidth, BAR_HEIGHT, 14, ModMenuTheme.surfaceContainer());

		boolean localBar = isLocalBar(musicManager);
		SystemMediaBridge bridge = Mix.getInstance().getSystemMediaBridge();
		SystemMediaBridge.Snapshot snapshot = (bridge == null) ? null : bridge.getSnapshot();
		boolean systemBar = !localBar && snapshot != null && snapshot.present;

		String barTitle;
		File coverArt = null;
		boolean barPlaying;
		long totalMs;
		long nowMs;
		float barProgress;

		if(localBar) {
			Music track = musicManager.getCurrentMusic();
			barTitle = track == null ? TranslateText.NOTHING_IS_PLAYING.getText() : track.getName();
			coverArt = track == null ? null : track.getIcon();
			barPlaying = musicManager.isPlaying();
			totalMs = (long) (musicManager.getEndTime() * 1000F);
			float now = musicManager.getCurrentTime();
			barProgress = totalMs <= 0L ? 0F : Math.min(1F, Math.max(0F, now * 1000F / totalMs));
			nowMs = (long) (now * 1000F);
		}else if(systemBar) {
			barTitle = snapshot.title.isEmpty() ? TranslateText.MEDIA_EMPTY.getText() : snapshot.title;
			barPlaying = snapshot.playing;
			totalMs = (long) (snapshot.duration * 1000D);
			barProgress = snapshot.progress();
			nowMs = (long) (snapshot.position() * 1000D);
			File cover = bridge.getCoverFile();
			if(cover != null && cover.isFile()) {
				coverArt = cover;
			}
		}else {
			barTitle = TranslateText.NOTHING_IS_PLAYING.getText();
			barPlaying = false;
			totalMs = 0L;
			nowMs = 0L;
			barProgress = 0F;
		}

		boolean barIdle = !localBar && !systemBar;

		if(coverArt != null) {
			nvg.drawRoundedImage(coverArt, barX + 10, barY + 10, 44, 44, 11);
		}else {
			nvg.drawRoundedImage(new ResourceLocation("mixclient/music.png"), barX + 10, barY + 10, 44, 44, 11);
		}

		String subtitle = "";
		if(systemBar) {
			subtitle = snapshot.artist.isEmpty() ? snapshot.appLabel() : snapshot.artist;
		}
		float titleWidth = progressWidth();
		nvg.drawText(nvg.getLimitText(barTitle, 11.5F, Fonts.MEDIUM, titleWidth), barX + 64, barY + 12,
				ModMenuTheme.onSurface(), 11.5F, Fonts.MEDIUM);
		if(!subtitle.isEmpty()) {
			nvg.drawText(nvg.getLimitText(subtitle, 8.5F, Fonts.REGULAR, titleWidth), barX + 64, barY + 28,
					ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);
		}

		// 进度条：本地可拖，系统只读
		boolean seekable = localBar && !barIdle && totalMs > 0L;
		boolean seekHovered = seekable && insideSeekBar(mouseX, mouseY);

		nvg.drawRoundedRect(progressX(), progressY(), progressWidth(), 4, 2,
				ModMenuTheme.surfaceContainerHighest());
		if(!barIdle && barProgress > 0F) {
			nvg.drawGradientRoundedRect(progressX(), progressY(),
					Math.max(4F, progressWidth() * barProgress), 4, 2,
					accent.getColor1(), accent.getColor2());
		}
		if(seekable && (seekHovered || seeking)) {
			float knobX = progressX() + Math.max(0F, Math.min(progressWidth(), progressWidth() * barProgress));
			nvg.drawGradientCircle(knobX, progressY() + 2F, seeking ? 5.5F : 4.2F,
					accent.getColor1(), accent.getColor2());
			nvg.drawCircle(knobX, progressY() + 2F, seeking ? 2.2F : 1.6F, ModMenuTheme.surfaceContainer());
		}
		if(totalMs > 0L) {
			nvg.drawText(formatDuration(nowMs) + " / " + formatDuration(totalMs),
					progressX() + progressWidth() + 10F, progressY() - 2F,
					ModMenuTheme.onSurfaceVariant(), 8.5F, Fonts.REGULAR);
		}

		// 控制按钮：本地走 engine，系统走 bridge
		float centerX = barX + (barWidth / 2F);
		boolean prevEnabled = localBar || (systemBar && snapshot.canPrev);
		boolean nextEnabled = localBar || (systemBar && snapshot.canNext);
		boolean playEnabled = localBar || (systemBar && snapshot.canPlayPause) || barIdle;
		drawBarControl(nvg, Icon.BACK, centerX - 58, barY + 19, 26, false, prevEnabled);
		drawBarControl(nvg, barIdle || !barPlaying ? Icon.PLAY : Icon.PAUSE, centerX - 17, barY + 15, 34, true, playEnabled);
		drawBarControl(nvg, Icon.FORWARD, centerX + 32, barY + 19, 26, false, nextEnabled);

		// 音量 + 添加歌曲：chỉ thuộc nguồn cục bộ
		float addWidth = 86F;
		float addX = barX + barWidth - addWidth - 10F;
		if(localBar || barIdle) {
			float volumeX = addX - 92F;
			float volume = volumeSlider.getSetting().getValueFloat();
			String volumeIcon = Icon.VOLUME;
			if(volume == 0) {
				volumeIcon = Icon.VOLUME_X;
			}else if(volume > 0.8F) {
				volumeIcon = Icon.VOLUME_2;
			}else if(volume > 0.4F) {
				volumeIcon = Icon.VOLUME_1;
			}
			nvg.drawText(volumeIcon, volumeX, barY + 30, ModMenuTheme.onSurfaceVariant(), 16, Fonts.ICON);
			volumeSlider.setX(volumeX + 22);
			volumeSlider.setY(barY + 37);
			volumeSlider.setWidth(58);
			volumeSlider.setHeight(4.5);
			volumeSlider.setCircle(false);
			volumeSlider.setShowValue(false);
			volumeSlider.draw(mouseX, mouseY, partialTicks);
		}

		boolean addHovered = MouseUtils.isInside(mouseX, mouseY, addX, barY + 18, addWidth, 28);
		nvg.drawRoundedRect(addX, barY + 18, addWidth, 28, 14,
				addHovered ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
		nvg.drawCenteredText("+ " + TranslateText.ADD_SONG.getText(), addX + (addWidth / 2F), barY + 25,
				ModMenuTheme.onSurface(), 9, Fonts.MEDIUM);
	}

	private void drawBarControl(NanoVGManager nvg, String icon, float x, float y, float size, boolean primary, boolean enabled) {
		if(primary) {
			AccentColor accent = Mix.getInstance().getColorManager().getCurrentColor();
			nvg.drawGradientRoundedRect(x, y, size, size, size / 2F, accent.getColor1(), accent.getColor2());
			nvg.drawCenteredText(icon, x + (size / 2F), y + (size / 2F) - 8, Color.WHITE, 15, Fonts.ICON);
		}else {
			nvg.drawRoundedRect(x, y, size, size, size / 2F, ModMenuTheme.surfaceContainerHigh());
			nvg.drawCenteredText(icon, x + (size / 2F), y + (size / 2F) - 8,
					enabled ? ModMenuTheme.onSurface() : ModMenuTheme.onSurfaceVariant(), 13, Fonts.ICON);
		}
	}

	/* ---------------- seek drag (local only) ---------------- */

	private boolean insideSeekBar(int mouseX, int mouseY) {
		return MouseUtils.isInside(mouseX, mouseY, progressX() - 4F, progressY() - SEEK_HIT_PAD,
				progressWidth() + 8F, 4F + SEEK_HIT_PAD * 2F);
	}

	private float seekFractionAt(int mouseX) {
		float width = progressWidth();
		if(width <= 0F) {
			return 0F;
		}
		return Math.max(0F, Math.min(1F, (mouseX - progressX()) / width));
	}

	private void updateSeekDrag(int mouseX) {
		if(!seeking) {
			return;
		}
		if(!Mouse.isButtonDown(0)) {
			commitSeek();
			return;
		}
		seekFraction = seekFractionAt(mouseX);
	}

	private void commitSeek() {
		if(!seeking) {
			return;
		}
		seeking = false;
		MusicManager musicManager = Mix.getInstance().getMusicManager();
		long total = (long) (musicManager.getEndTime() * 1000F);
		if(total <= 0L) {
			return;
		}
		musicManager.seek((seekFraction * total) / 1000.0D);
	}

	/* ---------------- input ---------------- */

	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		if(mouseButton != 0) {
			return;
		}

		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		MusicManager musicManager = instance.getMusicManager();
		SystemMediaBridge bridge = instance.getSystemMediaBridge();

		float chipY = getY() + 10F;
		float listTop = CategoryIslandRenderer.contentTop(chipY, CHIP_HEIGHT);
		float barX = barX();
		float barY = barY();
		float barWidth = barWidth();

		// 1) progress bar (local seek only)
		if(isLocalBar(musicManager) && insideSeekBar(mouseX, mouseY)) {
			handleSeekClick(mouseX, musicManager);
			return;
		}

		// 2) downloader popover
		if(openDownloader) {
			textBox.mouseClicked(mouseX, mouseY, mouseButton);
			float downloaderX = barX + barWidth - 260F;
			float downloaderY = barY - 46F;
			if(MouseUtils.isInside(mouseX, mouseY, downloaderX + 214, downloaderY + 7, 24, 24)) {
				openDownloader = false;
				textBox.setFocused(false);
				Multithreading.runAsync(() -> {
					instance.getNotificationManager().post(TranslateText.MUSIC,
							TranslateText.ADDED_MUSIC_QUEUE, NotificationType.INFO);
					if(musicManager.getYtdlp().download(textBox.getText())) {
						instance.getNotificationManager().post(TranslateText.MUSIC,
								TranslateText.MUSIC_DOWNLOAD_COMPLETE, NotificationType.SUCCESS);
						musicManager.load();
					}else {
						instance.getNotificationManager().post(TranslateText.MUSIC,
								TranslateText.MUSIC_DOWNLOAD_FAILED, NotificationType.ERROR);
					}
				});
				return;
			}
			if(!MouseUtils.isInside(mouseX, mouseY, downloaderX, downloaderY, 250, 38)) {
				openDownloader = false;
				textBox.setFocused(false);
				return;
			}
		}

		// 3) top navigation
		float chipX = getX() + MARGIN;
		for(Section s : Section.values()) {
			float width = chipWidth(nvg, s);
			if(MouseUtils.isInside(mouseX, mouseY, chipX, chipY, width, CHIP_HEIGHT)) {
				setSection(s);
				return;
			}
			chipX += width + 8F;
		}

		// 4) list rows / system card controls
		if(section == Section.SYSTEM && handleSystemClick(mouseX, mouseY, listTop, bridge)) {
			return;
		}
		if(MouseUtils.isInside(mouseX, mouseY, getX() + MARGIN, listTop,
				getWidth() - MARGIN * 2F, barY - listTop - 8F) && handleRowClick(mouseX, mouseY, listTop, musicManager)) {
			return;
		}

		// 5) player bar controls
		float centerX = barX + (barWidth / 2F);
		boolean localBar = isLocalBar(musicManager);
		SystemMediaBridge.Snapshot snapshot = bridge == null ? null : bridge.getSnapshot();
		boolean systemBar = !localBar && snapshot != null && snapshot.present;

		if(MouseUtils.isInside(mouseX, mouseY, centerX - 17, barY + 15, 34, 34)) {
			if(localBar) {
				musicManager.switchPlayBack();
			}else if(systemBar && bridge != null && snapshot.canPlayPause) {
				bridge.togglePlayPause();
			}
			return;
		}
		if(MouseUtils.isInside(mouseX, mouseY, centerX - 58, barY + 19, 26, 26)) {
			if(localBar) {
				musicManager.back();
			}else if(systemBar && bridge != null && snapshot.canPrev) {
				bridge.previous();
			}
			return;
		}
		if(MouseUtils.isInside(mouseX, mouseY, centerX + 32, barY + 19, 26, 26)) {
			if(localBar) {
				musicManager.next();
			}else if(systemBar && bridge != null && snapshot.canNext) {
				bridge.next();
			}
			return;
		}

		// 6) add song
		float addWidth = 86F;
		float addX = barX + barWidth - addWidth - 10F;
		if(MouseUtils.isInside(mouseX, mouseY, addX, barY + 18, addWidth, 28)) {
			if(openDownloader) {
				openDownloader = false;
				textBox.setFocused(false);
			}else {
				textBox.setText("");
				textBox.setFocused(true);
				openDownloader = true;
			}
			return;
		}

		// 7) volume
		volumeSlider.mouseClicked(mouseX, mouseY, mouseButton);
	}

	private void handleSeekClick(int mouseX, MusicManager musicManager) {
		long total = (long) (musicManager.getEndTime() * 1000F);
		if(total <= 0L) {
			return;
		}
		seekFraction = seekFractionAt(mouseX);
		seeking = true;
		musicManager.seek((seekFraction * total) / 1000.0D);
	}

	private boolean handleSystemClick(int mouseX, int mouseY, float listTop, SystemMediaBridge bridge) {
		if(bridge == null) {
			return false;
		}
		SystemMediaBridge.Snapshot snapshot = bridge.getSnapshot();
		if(snapshot == null || !snapshot.present) {
			return false;
		}
		float x = getX() + MARGIN;
		float width = getWidth() - MARGIN * 2F;
		float buttonsX = x + width - 118F;
		float base = listTop + scroll.getValue();
		if(MouseUtils.isInside(mouseX, mouseY, buttonsX, base + 22, 30, 30) && snapshot.canPrev) {
			bridge.previous();
			return true;
		}
		if(MouseUtils.isInside(mouseX, mouseY, buttonsX + 44, base + 16, 34, 34) && snapshot.canPlayPause) {
			bridge.togglePlayPause();
			return true;
		}
		if(MouseUtils.isInside(mouseX, mouseY, buttonsX + 88, base + 22, 30, 30) && snapshot.canNext) {
			bridge.next();
			return true;
		}
		return false;
	}

	private boolean handleRowClick(int mouseX, int mouseY, float listTop, MusicManager musicManager) {
		if(section == Section.LOCAL && handleLocalFilterClick(mouseX, mouseY, listTop)) {
			return true;
		}
		float rowsTop = section == Section.LOCAL ? listTop + LOCAL_FILTER_OFFSET : listTop;
		int index = 0;
		for(Music m : musicManager.getMusics()) {
			if(filter(m)) {
				continue;
			}
			float rowY = rowsTop + index * (ROW_HEIGHT + ROW_GAP) + scroll.getValue();
			float rowX = getX() + MARGIN;
			float rowWidth = getWidth() - MARGIN * 2F;
			boolean inside = MouseUtils.isInside(mouseX, mouseY, rowX, rowY, rowWidth, ROW_HEIGHT);
			boolean favorite = section == Section.LOCAL && MouseUtils.isInside(mouseX, mouseY, rowX + rowWidth - 61, rowY + 16, 20, 20);
			boolean trash = section == Section.LOCAL && MouseUtils.isInside(mouseX, mouseY, rowX + rowWidth - 37, rowY + 16, 20, 20);
			if(inside && !favorite && !trash) {
				musicManager.stop();
				musicManager.setCurrentMusic(m);
				musicManager.play();
				return true;
			}
			if(favorite) {
				m.setType(m.getType().equals(MusicType.ALL) ? MusicType.FAVORITE : MusicType.ALL);
				musicManager.saveData();
				return true;
			}
			if(trash) {
				musicManager.delete(m);
				return true;
			}
			index++;
		}
		return false;
	}

	private boolean handleLocalFilterClick(int mouseX, int mouseY, float listTop) {
		NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
		float x = getX() + MARGIN;
		float y = listTop + scroll.getValue();
		for(MusicType type : MusicType.values()) {
			float width = nvg.getTextWidth(type.getName(), 9.5F, Fonts.MEDIUM) + 22F;
			if(MouseUtils.isInside(mouseX, mouseY, x, y, width, LOCAL_FILTER_HEIGHT)) {
				currentType = type;
				scroll.setScrollPosition(0F);
				return true;
			}
			x += width + 6F;
		}
		return false;
	}

	/* ---------------- helpers ---------------- */

	private String formatDuration(long ms) {
		long total = Math.max(0L, ms) / 1000L;
		return (total / 60L) + ":" + ((total % 60L) < 10L ? "0" : "") + (total % 60L);
	}

	private boolean filter(Music m) {
		if(!currentType.equals(MusicType.ALL) && !m.getType().equals(currentType)) {
			return true;
		}
		if(!this.getSearchBox().getText().isEmpty()
				&& !SearchUtils.isSimillar(m.getName(), this.getSearchBox().getText())) {
			return true;
		}
		return false;
	}
}
