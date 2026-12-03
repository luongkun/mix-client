package mix.client.mixui.management.nanovg.font;

import java.util.ArrayList;
import java.util.Arrays;

import net.minecraft.util.ResourceLocation;

public class Fonts {
	
	private static final String PATH = "mixclient/fonts/";
	
	/*
	 * Pretendard (SIL OFL 1.1, see Pretendard-OFL.txt in this folder) replaces
	 * Poppins. The bundled TTFs are Latin-subsetted (U+0020-00FF, general
	 * punctuation, currency) to about 33 KB each; Vietnamese and CJK still fall
	 * back to InterViet and MiSans below. "alternative" TTFs are used because
	 * NanoVG's stb_truetype loader cannot read the CFF-based OTF releases.
	 */
	public static final Font LIGHT = new Font("light", new ResourceLocation(PATH + "pretendard-light.ttf"));
	public static final Font REGULAR = new Font("regular", new ResourceLocation(PATH + "pretendard-regular.ttf"));
	public static final Font MEDIUM = new Font("medium", new ResourceLocation(PATH + "pretendard-medium.ttf"));
	public static final Font DEMIBOLD = new Font("demi-bold", new ResourceLocation(PATH + "pretendard-semibold.ttf"));
	public static final Font BOLD = new Font("bold", new ResourceLocation(PATH + "pretendard-bold.ttf"));
	/*
	 * The primary faces are Latin only, so the cn/ja language files would render
	 * as empty boxes without MiSans. It stays in resources purely as the CJK
	 * fallback behind Pretendard (see FontManager.wireFallbacks).
	 */
	public static final Font CJK_REGULAR = new Font("cjk-regular", new ResourceLocation(PATH + "MiSans-Regular.ttf"));
	public static final Font CJK_MEDIUM = new Font("cjk-medium", new ResourceLocation(PATH + "MiSans-Medium.ttf"));
	public static final Font CJK_DEMIBOLD = new Font("cjk-demibold", new ResourceLocation(PATH + "MiSans-Demibold.ttf"));
	public static final Font ICON = new Font("icon", new ResourceLocation(PATH + "Icon.ttf"));
	public static final Font SPOTIFY = new Font("spotify", new ResourceLocation(PATH + "sf.ttf"));

	/**
	 * Material Symbols Rounded —— MixClient v8.0 用的那套图标字体。
	 *
	 * <p>7.1.2 自带的 Icon.ttf 只有 200 来个自制单字符字形，图标全靠 {@code Icon.XXX}
	 * 里那串 "A"/"b"/"g" 之类的编码；v8.0 换成了 Google 的 Material Symbols Rounded
	 * （见 {@link MaterialIcons} 的码点表，3394 个字形），图标语义一眼可辨。
	 * 这里把两套并存：老代码继续用 {@link #ICON}，模组卡片改用 {@link #MATERIAL}。</p>
	 */
	public static final Font MATERIAL = new Font("material", new ResourceLocation(PATH + "MaterialSymbolsRounded.ttf"));

	/*
	 * Inter subsets chi phuc vu fallback tieng Viet (Latin Extended Additional);
	 * ky tu nao MiSans co thi van ve bang MiSans. Xem FontManager.wireFallbacks.
	 */
	public static final Font VIET_REGULAR = new Font("viet-regular", new ResourceLocation(PATH + "InterViet-Regular.ttf"));
	public static final Font VIET_MEDIUM = new Font("viet-medium", new ResourceLocation(PATH + "InterViet-Medium.ttf"));
	public static final Font VIET_DEMIBOLD = new Font("viet-demibold", new ResourceLocation(PATH + "InterViet-SemiBold.ttf"));

	public static ArrayList<Font> getFonts() {
		return new ArrayList<Font>(Arrays.asList(LIGHT, BOLD, MEDIUM, DEMIBOLD, REGULAR, ICON, MATERIAL, SPOTIFY,
				VIET_REGULAR, VIET_MEDIUM, VIET_DEMIBOLD, CJK_REGULAR, CJK_MEDIUM, CJK_DEMIBOLD));
	}
}
