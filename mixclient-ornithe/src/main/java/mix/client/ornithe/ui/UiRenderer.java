package mix.client.ornithe.ui;

/**
 * Shared drawing surface MixUI talks to instead of calling NanoVG directly.
 * Draws the Ornithe UI through Argentum's OpenGL stack with anti-aliased
 * MiSans typography (regular / title / small).
 */
public interface UiRenderer {

    int width();

    int height();

    void rect(float x, float y, float width, float height, int argb);

    void roundedRect(float x, float y, float width, float height, float radius, int argb);

    default void roundedRectCorners(float x, float y, float width, float height,
                                    float rTL, float rTR, float rBR, float rBL, int argb) {
        roundedRect(x, y, width, height, Math.max(Math.max(rTL, rTR), Math.max(rBR, rBL)), argb);
    }

    default void unifiedPanel(float x, float y, float width, float height, float radius,
                              int fillTop, int fillBot, int strokeTop, int strokeBot) {
        roundedGradient(x, y, width, height, radius, fillTop, fillBot);
        roundedOutline3D(x, y, width, height, radius, strokeTop, strokeBot);
    }

    default boolean beginMaskedLayer(float x, float y, float width, float height, float radius, float opacity) {
        return false;
    }

    default void endMaskedLayer() {
    }

    default boolean beginBloomPass() {
        return false;
    }

    default void endBloomPass(float intensity, float chromaticGlow, float behindContent) {
    }

    void roundedGradient(float x, float y, float width, float height, float radius, int topArgb, int bottomArgb);

    void roundedHGradient(float x, float y, float width, float height, float radius, int leftArgb, int rightArgb);

    void roundedOutline(float x, float y, float width, float height, float radius, int argb);

    void roundedOutline3D(float x, float y, float width, float height, float radius, int topArgb, int bottomArgb);

    void dropShadow(float x, float y, float width, float height, float radius, float spread, float offsetY, int argb);

    void radialGlow(float centerX, float centerY, float radius, int argb);

    void cursorGlow(float x, float y, float width, float height, float mouseX, float mouseY, float radius, int argb);

    void icon(String name, float x, float y, float size, int argb);

    void brandMark(float x, float y, float size, int argb);

    void brandAppIcon(float x, float y, float size, float alpha);

    void playerHead(String username, float x, float y, float size, float alpha);

    void wallpaper(int index, float x, float y, float width, float height, float parallaxX, float parallaxY, float dimAlpha);

    void nebulaBackdrop(float x, float y, float width, float height, float parallaxX, float parallaxY);

    boolean captureBackdrop();

    boolean frostedGlass(float x, float y, float width, float height, float radius,
                         float alpha, float lensZoom, float blurPx, int tintArgb);

    void frostedBackdrop(float x, float y, float width, float height, float screenW, float screenH, float alpha, float lensZoom);

    void setScissorTransform(float offsetX, float offsetY, float scale);

    void displayText(String value, float x, float y, int argb, boolean shadow);

    void displayCentered(String value, float centerX, float y, int argb, boolean shadow);

    int displayWidth(String value);

    int displayHeight();

    void glassCard(float x, float y, float width, float height, float radius, boolean hovered, boolean active);

    void glassCard(float x, float y, float width, float height, float radius, boolean hovered, boolean active, float opacity);

    void gradient(float x, float y, float width, float height, int topArgb, int bottomArgb);

    void hGradient(float x, float y, float width, float height, int leftArgb, int rightArgb);

    void outline(float x, float y, float width, float height, int argb);

    void pushScissor(float x, float y, float width, float height);

    void popScissor();

    void text(String value, float x, float y, int argb, boolean shadow);

    void textCentered(String value, float centerX, float y, int argb, boolean shadow);

    int textWidth(String value);

    int fontHeight();

    void titleText(String value, float x, float y, int argb, boolean shadow);

    void titleCentered(String value, float centerX, float y, int argb, boolean shadow);

    int titleWidth(String value);

    int titleHeight();

    void smallText(String value, float x, float y, int argb, boolean shadow);

    void smallCentered(String value, float centerX, float y, int argb, boolean shadow);

    int smallWidth(String value);

    int smallHeight();
}
