package mix.client.ornithe.ui;

/**
 * The shared drawing surface MixUI talks to instead of calling NanoVG directly.
 *
 * <p>Works identically on OpenGL (Forge) and on luka-vulkan (Fabric), where
 * {@code GLCompatPlugin} rewrites LWJGL GL11 calls used by vanilla {@code Gui}
 * and {@code FontRenderer}.</p>
 */
public interface UiRenderer {

    /** Scaled (GUI) width in pixels. */
    int width();

    /** Scaled (GUI) height in pixels. */
    int height();

    /** Filled axis-aligned rectangle; {@code argb} carries alpha. */
    void rect(float x, float y, float width, float height, int argb);

    /** Filled rounded rectangle using scanline quads (100% GLCompat-safe). */
    void roundedRect(float x, float y, float width, float height, float radius, int argb);

    /** 1px rounded outline. */
    void roundedOutline(float x, float y, float width, float height, float radius, int argb);

    /** Liquid Glass 2.0 card surface with subtle top rim and optional accent border. */
    void glassCard(float x, float y, float width, float height, float radius, boolean hovered, boolean active);

    /** Vertical gradient, top colour to bottom colour. */
    void gradient(float x, float y, float width, float height, int topArgb, int bottomArgb);

    /** Horizontal gradient, left colour to right colour. */
    void hGradient(float x, float y, float width, float height, int leftArgb, int rightArgb);

    /** 1px rectangular outline. */
    void outline(float x, float y, float width, float height, int argb);

    /** Push an intersecting scissor clip rectangle in GUI coordinates. */
    void pushScissor(float x, float y, float width, float height);

    /** Restore the previous scissor clip rectangle. */
    void popScissor();

    void text(String value, float x, float y, int argb, boolean shadow);

    void textCentered(String value, float centerX, float y, int argb, boolean shadow);

    int textWidth(String value);

    int fontHeight();
}
