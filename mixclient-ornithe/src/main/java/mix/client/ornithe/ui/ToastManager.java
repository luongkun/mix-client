package mix.client.ornithe.ui;

import java.util.Iterator;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.client.renderer.GlStateManager;

/**
 * Spring-animated toast notification manager and renderer ported from OpenAdapt 3.1
 * ({@code NotificationRenderer}): bottom-right stacked cards with circular icon badge,
 * bold title, muted message, and glowing 2px progress bar.
 */
public final class ToastManager {

    public enum Type {
        INFO("info", 0),
        SUCCESS("spark", 0xFF4BE2A1),
        WARNING("fire", 0xFFFFC15E),
        ERROR("close", 0xFFFF6B7A);

        public final String icon;
        private final int fixedColor;

        Type(String icon, int fixedColor) {
            this.icon = icon;
            this.fixedColor = fixedColor;
        }

        public int color() {
            return fixedColor == 0 ? UiTheme.accent() : fixedColor;
        }
    }

    private static final class Toast {
        final Type type;
        final String title;
        final String message;
        final long createdMs;
        final long durationMs;
        final Spring slideSpring = Spring.smooth(0.0F);
        final Spring ySpring = new Spring(-1.0F, 340.0F, 34.0F);

        Toast(Type type, String title, String message, long durationMs) {
            this.type = type;
            this.title = title;
            this.message = message;
            this.createdMs = System.currentTimeMillis();
            this.durationMs = Math.max(800L, durationMs);
        }

        boolean isExpired() {
            return System.currentTimeMillis() - createdMs >= durationMs;
        }

        float progress() {
            float p = (float) (System.currentTimeMillis() - createdMs) / (float) durationMs;
            return Math.max(0.0F, Math.min(1.0F, p));
        }
    }

    private static final float WIDTH = 166.0F;
    private static final float HEIGHT = 38.0F;
    private static final float STRIDE = 44.0F;
    private static final float MARGIN = 8.0F;
    private static final int MAX_VISIBLE = 5;

    private static final CopyOnWriteArrayList<Toast> TOASTS = new CopyOnWriteArrayList<>();

    public static final class IslandActivity {
        public final String icon;
        public final int color;
        public final String title;
        public final String message;
        public final float progress;

        IslandActivity(String icon, int color, String title, String message, float progress) {
            this.icon = icon;
            this.color = color;
            this.title = title;
            this.message = message;
            this.progress = progress;
        }
    }

    /** Returns the newest active notification for Grim Dynamic Island Multi-Activity display, or null if idle. */
    public static IslandActivity activeIslandActivity() {
        for (int i = TOASTS.size() - 1; i >= 0; i--) {
            Toast t = TOASTS.get(i);
            if (!t.isExpired()) {
                return new IslandActivity(t.type.icon, t.type.color(), t.title, t.message, t.progress());
            }
        }
        return null;
    }

    private ToastManager() {
    }

    public static void push(Type type, String title, String message, long durationMs) {
        if (title == null) title = "";
        if (message == null) message = "";
        TOASTS.add(new Toast(type == null ? Type.INFO : type, title, message, durationMs));
        while (TOASTS.size() > MAX_VISIBLE) {
            TOASTS.remove(0);
        }
    }

    public static void push(Type type, String title, String message) {
        push(type, title, message, 2200L);
    }

    public static void render(UiRenderer ui) {
        if (TOASTS.isEmpty() || ui == null) return;
        float scale = 0.65F;
        float scaledW = ui.width() / scale;
        float scaledH = ui.height() / scale;
        float baseX = scaledW - MARGIN - WIDTH;
        float baseY = scaledH - MARGIN - HEIGHT;

        GlStateManager.pushMatrix();
        GlStateManager.scale(scale, scale, 1.0F);
        int stackIdx = 0;
        for (int i = TOASTS.size() - 1; i >= 0; i--) {
            Toast toast = TOASTS.get(i);
            boolean expired = toast.isExpired();
            float slide = toast.slideSpring.target(expired ? 0.0F : 1.0F).update();
            if (expired && slide < 0.02F) {
                TOASTS.remove(toast);
                continue;
            }
            float targetY = -stackIdx * STRIDE;
            if (toast.ySpring.get() == -1.0F && toast.ySpring.getTarget() == -1.0F) {
                toast.ySpring.snap(targetY);
            }
            float offsetY = toast.ySpring.target(targetY).update();
            float alpha = Math.max(0.0F, Math.min(1.0F, slide));
            float x = baseX + (1.0F - slide) * (WIDTH + 24.0F);
            float y = baseY + offsetY;
            renderToast(ui, toast, x, y, alpha);
            stackIdx++;
        }
        GlStateManager.popMatrix();
    }

    private static void renderToast(UiRenderer ui, Toast toast, float x, float y, float alpha) {
        int a255 = Math.round(alpha * 255.0F);
        if (a255 < 4) return;
        boolean liquid = UiTheme.surfaceStyle() == UiTheme.STYLE_LIQUID_GLASS;
        float rad = 9.0F;

        /* Grim NoticeStack 1:1 analytical shadow + sleek charcoal #212630 capsule */
        ui.dropShadow(x, y + 2.0F, WIDTH, HEIGHT, rad, 12.0F, 2.0F, UiTheme.withAlpha(0xFF000000, Math.round(88.0F * alpha)));
        int bgA = Math.round((liquid ? 205.0F : 238.0F) * alpha);
        ui.roundedRect(x, y, WIDTH, HEIGHT, rad, UiTheme.withAlpha(0xFF212630, bgA));
        if (liquid) {
            ui.roundedGradient(x + 1.0F, y + 1.0F, WIDTH - 2.0F, 13.0F, rad - 1.0F,
                    UiTheme.withAlpha(0xFFFFFFFF, Math.round(28.0F * alpha)),
                    UiTheme.withAlpha(0xFFFFFFFF, 0));
        }
        ui.roundedOutline3D(x, y, WIDTH, HEIGHT, rad,
                UiTheme.withAlpha(0xFFFFFFFF, Math.round((liquid ? 84.0F : 34.0F) * alpha)),
                UiTheme.withAlpha(0xFFFFFFFF, Math.round(16.0F * alpha)));

        /* Circular icon badge (20x20, centered at x+19, y+19) */
        int accent = toast.type.color();
        ui.roundedRect(x + 9.0F, y + 9.0F, 20.0F, 20.0F, 10.0F, UiTheme.withAlpha(accent, Math.round(44.0F * alpha)));
        ui.icon(toast.type.icon, x + 13.0F, y + 13.0F, 12.0F, UiTheme.withAlpha(accent, a255));

        /* Title + Message */
        int textMaxW = (int) (WIDTH - 46.0F);
        ui.smallText(UiTheme.fit(ui, toast.title, textMaxW, true), x + 36.0F, y + 7.0F,
                UiTheme.withAlpha(UiTheme.TEXT, a255), false);
        ui.smallText(UiTheme.fit(ui, toast.message, textMaxW, true), x + 36.0F, y + 18.0F,
                UiTheme.withAlpha(UiTheme.TEXT_MUTED, a255), false);

        /* 2px animated progress bar with subtle glow */
        float barX = x + 36.0F;
        float barY = y + 30.0F;
        float barW = WIDTH - 46.0F;
        ui.roundedRect(barX, barY, barW, 2.0F, 1.0F, UiTheme.withAlpha(0xFF2B3246, a255));
        float rem = 1.0F - toast.progress();
        if (rem > 0.002F) {
            float fw = Math.max(2.0F, barW * rem);
            ui.roundedRect(barX, barY, fw, 2.0F, 1.0F, UiTheme.withAlpha(accent, Math.round(225.0F * alpha)));
        }
    }

    public static void clear() {
        Iterator<Toast> it = TOASTS.iterator();
        while (it.hasNext()) {
            TOASTS.remove(it.next());
        }
    }
}
