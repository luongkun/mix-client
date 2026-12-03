package mix.client.mixui.management.nanovg.font;

import java.nio.ByteBuffer;

import org.lwjgl.nanovg.NanoVG;

import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.utils.IOUtils;

public class FontManager {

	public void init(long nvg) {
		for(Font f : Fonts.getFonts()) {
			loadFont(nvg, f);
		}
		wireFallbacks(nvg);
	}

	/*
	 * Hai tang fallback sau moi font chinh (Pretendard, Latin only):
	 *  - InterViet cho tieng Viet (Latin Extended Additional: o, a, o huy...);
	 *  - MiSans cho Trung/Nhat, vi Pretendard khong co glyph CJK nen ban cn/ja se
	 *    thanh o vuong neu thieu tang nay.
	 * NanoVG tu lay glyph thieu tu fallback theo dung thu tu da dang ky.
	 */
	private void wireFallbacks(long nvg) {
		try {
			wire(nvg, Fonts.REGULAR, Fonts.VIET_REGULAR, Fonts.CJK_REGULAR);
			wire(nvg, Fonts.MEDIUM, Fonts.VIET_MEDIUM, Fonts.CJK_MEDIUM);
			wire(nvg, Fonts.DEMIBOLD, Fonts.VIET_DEMIBOLD, Fonts.CJK_DEMIBOLD);
			wire(nvg, Fonts.LIGHT, Fonts.VIET_REGULAR, Fonts.CJK_REGULAR);
			wire(nvg, Fonts.BOLD, Fonts.VIET_DEMIBOLD, Fonts.CJK_DEMIBOLD);
			wire(nvg, Fonts.SPOTIFY, Fonts.VIET_REGULAR, Fonts.CJK_REGULAR);
		} catch (Throwable t) {
			MixLogger.error("Failed to wire font fallbacks",
					t instanceof Exception ? (Exception) t : new RuntimeException(t));
		}
	}

	private void wire(long nvg, Font primary, Font vietnamese, Font cjk) {
		NanoVG.nvgAddFallbackFontId(nvg, primary.getHandle(), vietnamese.getHandle());
		NanoVG.nvgAddFallbackFontId(nvg, primary.getHandle(), cjk.getHandle());
	}
	
	private void loadFont(long nvg, Font font) {
		
		if(font.isLoaded()) {
			return;
		}
		
		int loaded = -1;
		
		try {
			ByteBuffer buffer = IOUtils.resourceToByteBuffer(font.getResourceLocation());
			loaded = NanoVG.nvgCreateFontMem(nvg, font.getName(), buffer, false);
			font.setBuffer(buffer);
		} catch (Exception e) {
			MixLogger.error("Failed to load font", e);
		}
		
		if(loaded == -1) {
			throw new RuntimeException("Failed to init font " + font.getName());
		}else {
			font.setLoaded(true);
			font.setHandle(loaded);
		}
	}
}
