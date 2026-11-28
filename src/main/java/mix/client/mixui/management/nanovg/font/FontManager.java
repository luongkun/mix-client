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
	 * MiSans khong co glyph tieng Viet (Latin Extended Additional: o, a, o huy...)
	 * nen moi chu tieng Viet do he thong/media card gui len se thanh o vuong.
	 * Ba subset Inter (OFL, xem META-INF/licenses/Inter-OFL.txt) di kem chi de
	 * lam fallback: NanoVG tu lay glyph thieu tu font fallback khi ve.
	 */
	private void wireFallbacks(long nvg) {
		try {
			NanoVG.nvgAddFallbackFontId(nvg, Fonts.REGULAR.getHandle(), Fonts.VIET_REGULAR.getHandle());
			NanoVG.nvgAddFallbackFontId(nvg, Fonts.MEDIUM.getHandle(), Fonts.VIET_MEDIUM.getHandle());
			NanoVG.nvgAddFallbackFontId(nvg, Fonts.DEMIBOLD.getHandle(), Fonts.VIET_DEMIBOLD.getHandle());
			NanoVG.nvgAddFallbackFontId(nvg, Fonts.SPOTIFY.getHandle(), Fonts.VIET_REGULAR.getHandle());
		} catch (Throwable t) {
			MixLogger.error("Failed to wire Vietnamese font fallback",
					t instanceof Exception ? (Exception) t : new RuntimeException(t));
		}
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
