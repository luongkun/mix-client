package mix.client.ornithe.ui;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.opengl.GL11;

/**
 * {@link UiRenderer} built on vanilla {@link Gui#drawRect} (Tessellator quads),
 * {@code FontRenderer} and intersecting {@code GL11.glScissor}.
 *
 * <p>Under luka-vulkan, Astatine's {@code GLCompatPlugin} translates LWJGL GL11
 * calls to Vulkan, so the exact same code paints cleanly on both OpenGL (Forge)
 * and Vulkan (Fabric) with zero NanoVG/LWJGL3 dependency.</p>
 */
public final class GlCompatUiRenderer implements UiRenderer {

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Deque<int[]> scissorStack = new ArrayDeque<>();

    private ScaledResolution scaled() {
        return new ScaledResolution(mc);
    }

    @Override
    public int width() {
        return scaled().getScaledWidth();
    }

    @Override
    public int height() {
        return scaled().getScaledHeight();
    }

    @Override
    public void rect(float x, float y, float width, float height, int argb) {
        if (width <= 0f || height <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        Gui.drawRect(round(x), round(y), round(x + width), round(y + height), argb);
    }

    @Override
    public void roundedRect(float x, float y, float width, float height, float radius, int argb) {
        if (width <= 0f || height <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        int ix = round(x);
        int iy = round(y);
        int iw = round(width);
        int ih = round(height);
        int r = Math.min(round(radius), Math.min(iw / 2, ih / 2));
        if (r <= 1) {
            Gui.drawRect(ix, iy, ix + iw, iy + ih, argb);
            return;
        }
        /* Center body */
        Gui.drawRect(ix, iy + r, ix + iw, iy + ih - r, argb);
        /* Top and bottom rounded caps using crisp 1px scanline strips */
        for (int row = 0; row < r; row++) {
            double dy = (r - row) - 0.5D;
            int inset = Math.max(0, r - (int) Math.round(Math.sqrt(Math.max(0D, r * r - dy * dy))));
            Gui.drawRect(ix + inset, iy + row, ix + iw - inset, iy + row + 1, argb);
            Gui.drawRect(ix + inset, iy + ih - row - 1, ix + iw - inset, iy + ih - row, argb);
        }
    }

    @Override
    public void roundedOutline(float x, float y, float width, float height, float radius, int argb) {
        if (width <= 2f || height <= 2f || ((argb >>> 24) & 0xFF) == 0) return;
        int ix = round(x);
        int iy = round(y);
        int iw = round(width);
        int ih = round(height);
        int r = Math.min(round(radius), Math.min(iw / 2, ih / 2));
        if (r <= 1) {
            outline(x, y, width, height, argb);
            return;
        }
        /* Left & right straight edges */
        Gui.drawRect(ix, iy + r, ix + 1, iy + ih - r, argb);
        Gui.drawRect(ix + iw - 1, iy + r, ix + iw, iy + ih - r, argb);
        /* Top & bottom straight edges */
        Gui.drawRect(ix + r, iy, ix + iw - r, iy + 1, argb);
        Gui.drawRect(ix + r, iy + ih - 1, ix + iw - r, iy + ih, argb);
        /* Continuous corner arcs (connect previous row inset to current row inset) */
        int prevInset = r;
        for (int row = 0; row < r; row++) {
            double dy = (r - row) - 0.5D;
            int inset = Math.max(0, r - (int) Math.round(Math.sqrt(Math.max(0D, r * r - dy * dy))));
            int span = Math.max(1, prevInset - inset);
            if (row > 0) {
                Gui.drawRect(ix + inset, iy + row, ix + inset + span, iy + row + 1, argb);
                Gui.drawRect(ix + iw - inset - span, iy + row, ix + iw - inset, iy + row + 1, argb);
                Gui.drawRect(ix + inset, iy + ih - row - 1, ix + inset + span, iy + ih - row, argb);
                Gui.drawRect(ix + iw - inset - span, iy + ih - row - 1, ix + iw - inset, iy + ih - row, argb);
            }
            prevInset = inset;
        }
    }

    @Override
    public void glassCard(float x, float y, float width, float height, float radius, boolean hovered, boolean active) {
        int bg = active
                ? UiTheme.blend(UiTheme.GLASS_BG_HOVER, UiTheme.accent(), hovered ? 0.22f : 0.14f)
                : (hovered ? UiTheme.GLASS_BG_HOVER : UiTheme.GLASS_BG);
        roundedRect(x, y, width, height, radius, bg);
        int border = active ? UiTheme.accentBorder() : (hovered ? 0x44FFFFFF : UiTheme.GLASS_BORDER);
        roundedOutline(x, y, width, height, radius, border);
        /* Top specular highlight line */
        int r = Math.max(2, Math.min(round(radius), round(width / 4f)));
        rect(x + r, y + 1f, Math.max(0f, width - r * 2f), 1f, active ? UiTheme.accentDim() : UiTheme.GLASS_HIGHLIGHT);
    }

    @Override
    public void gradient(float x, float y, float width, float height, int topArgb, int bottomArgb) {
        if (width <= 0f || height <= 0f) return;
        int bands = Math.max(1, Math.min(28, round(height)));
        int x1 = round(x);
        int x2 = round(x + width);
        for (int i = 0; i < bands; i++) {
            float t = bands == 1 ? 0f : i / (float) (bands - 1);
            int y1 = round(y + height * i / bands);
            int y2 = round(y + height * (i + 1) / bands);
            Gui.drawRect(x1, y1, x2, y2, UiTheme.blend(topArgb, bottomArgb, t));
        }
    }

    @Override
    public void hGradient(float x, float y, float width, float height, int leftArgb, int rightArgb) {
        if (width <= 0f || height <= 0f) return;
        int bands = Math.max(1, Math.min(28, round(width)));
        int y1 = round(y);
        int y2 = round(y + height);
        for (int i = 0; i < bands; i++) {
            float t = bands == 1 ? 0f : i / (float) (bands - 1);
            int x1 = round(x + width * i / bands);
            int x2 = round(x + width * (i + 1) / bands);
            Gui.drawRect(x1, y1, x2, y2, UiTheme.blend(leftArgb, rightArgb, t));
        }
    }

    @Override
    public void outline(float x, float y, float width, float height, int argb) {
        rect(x, y, width, 1f, argb);
        rect(x, y + height - 1f, width, 1f, argb);
        rect(x, y + 1f, 1f, height - 2f, argb);
        rect(x + width - 1f, y + 1f, 1f, height - 2f, argb);
    }

    @Override
    public void pushScissor(float x, float y, float width, float height) {
        int scale = Math.max(1, scaled().getScaleFactor());
        int sx = Math.max(0, round(x * scale));
        int sy = Math.max(0, mc.displayHeight - round((y + height) * scale));
        int sw = Math.max(0, round(width * scale));
        int sh = Math.max(0, round(height * scale));
        if (!scissorStack.isEmpty()) {
            int[] parent = scissorStack.peek();
            int x1 = Math.max(parent[0], sx);
            int y1 = Math.max(parent[1], sy);
            int x2 = Math.min(parent[0] + parent[2], sx + sw);
            int y2 = Math.min(parent[1] + parent[3], sy + sh);
            sx = x1;
            sy = y1;
            sw = Math.max(0, x2 - x1);
            sh = Math.max(0, y2 - y1);
        }
        scissorStack.push(new int[] { sx, sy, sw, sh });
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(sx, sy, sw, sh);
    }

    @Override
    public void popScissor() {
        if (!scissorStack.isEmpty()) {
            scissorStack.pop();
        }
        if (scissorStack.isEmpty()) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        } else {
            int[] prev = scissorStack.peek();
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(prev[0], prev[1], prev[2], prev[3]);
        }
    }

    @Override
    public void text(String value, float x, float y, int argb, boolean shadow) {
        if (value == null || value.isEmpty()) return;
        if (shadow) {
            mc.fontRendererObj.drawStringWithShadow(value, round(x), round(y), argb);
        } else {
            mc.fontRendererObj.drawString(value, round(x), round(y), argb, false);
        }
    }

    @Override
    public void textCentered(String value, float centerX, float y, int argb, boolean shadow) {
        if (value == null || value.isEmpty()) return;
        text(value, centerX - textWidth(value) / 2f, y, argb, shadow);
    }

    @Override
    public int textWidth(String value) {
        return value == null ? 0 : mc.fontRendererObj.getStringWidth(value);
    }

    @Override
    public int fontHeight() {
        return mc.fontRendererObj.FONT_HEIGHT;
    }

    private static int round(float value) {
        return Math.round(value);
    }
}
