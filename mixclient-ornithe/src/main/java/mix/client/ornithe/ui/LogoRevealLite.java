package mix.client.ornithe.ui;

/**
 * Splash-to-MainMenu logo glide animation adapted from OpenAdapt 3.1 ({@code LogoReveal}):
 * plays once on client startup, displaying a glowing centered M emblem with progress bar
 * before dissolving the backdrop and gliding the emblem seamlessly into the Main Menu wordmark.
 */
public final class LogoRevealLite {

    private static final float HOLD_END = 0.58F;
    private static final float HANDOFF_END = 1.28F;

    private static boolean started = false;
    private static boolean finished = false;
    private static long startNanos = 0L;

    private static float targetX = 0.0F;
    private static float targetY = 0.0F;
    private static float targetSize = 24.0F;
    private static boolean hasTarget = false;

    private LogoRevealLite() {
    }

    public static void ensureStarted() {
        if (!started) {
            started = true;
            startNanos = System.nanoTime();
        }
    }

    public static void reportTargetLogoBounds(float x, float y, float size) {
        targetX = x;
        targetY = y;
        targetSize = Math.max(8.0F, size);
        hasTarget = true;
    }

    public static boolean isActive() {
        ensureStarted();
        if (finished) return false;
        float t = elapsed();
        if (t >= HANDOFF_END) {
            finished = true;
            return false;
        }
        return true;
    }

    public static float targetMarkAlpha() {
        if (!isActive()) return 1.0F;
        float t = elapsed();
        if (t < HANDOFF_END - 0.10F) return 0.0F;
        return smoothstep(HANDOFF_END - 0.10F, HANDOFF_END, t);
    }

    public static void render(UiRenderer ui, float viewW, float viewH) {
        if (!isActive() || ui == null) return;
        float t = elapsed();

        float handoff = t <= HOLD_END ? 0.0F : smoothstep(HOLD_END, HANDOFF_END, t);
        float coverAlpha = 1.0F - smoothstep(HOLD_END, HANDOFF_END - 0.06F, t);
        float pop = smoothstep(0.0F, 0.28F, t);

        /* 1. Obsidian splash cover dissolving smoothly into Main Menu */
        if (coverAlpha > 0.01F) {
            ui.rect(0.0F, 0.0F, viewW, viewH, UiTheme.withAlpha(0xFF07080D, Math.round(248.0F * coverAlpha)));
            ui.radialGlow(viewW * 0.5F, viewH * 0.5F, 180.0F,
                    UiTheme.withAlpha(UiTheme.accent(), Math.round(48.0F * coverAlpha * pop)));
        }

        /* 2. Thin loading progress bar during hold phase */
        float barAlpha = coverAlpha * smoothstep(0.08F, 0.26F, t) * (1.0F - smoothstep(HOLD_END - 0.06F, HOLD_END + 0.10F, t));
        if (barAlpha > 0.01F) {
            float bw = 112.0F;
            float bx = (viewW - bw) * 0.5F;
            float by = viewH * 0.5F + 44.0F;
            float prog = smoothstep(0.05F, HOLD_END, t);
            ui.roundedRect(bx, by, bw, 2.5F, 1.25F, UiTheme.withAlpha(0xFF242A3B, Math.round(230.0F * barAlpha)));
            ui.roundedRect(bx, by, Math.max(4.0F, bw * prog), 2.5F, 1.25F,
                    UiTheme.withAlpha(UiTheme.accent(), Math.round(245.0F * barAlpha)));
        }

        /* 3. Expanding subtle ripple ring on launch */
        float ripT = smoothstep(0.16F, 0.72F, t);
        float ripA = (1.0F - ripT) * coverAlpha * 0.55F;
        if (ripA > 0.01F) {
            float r = 28.0F + ripT * 58.0F;
            ui.roundedOutline(viewW * 0.5F - r, viewH * 0.5F - r, r * 2.0F, r * 2.0F, r,
                    UiTheme.withAlpha(UiTheme.accent(), Math.round(160.0F * ripA)));
        }

        /* 4. Gliding M emblem: center -> exact target wordmark badge */
        float startSize = 54.0F * (0.45F + 0.55F * pop);
        float endSize = hasTarget ? targetSize : 24.0F;
        float curSize = startSize * (float) Math.pow(endSize / Math.max(1.0F, startSize), handoff);

        float startCx = viewW * 0.5F;
        float startCy = viewH * 0.5F;
        float endCx = hasTarget ? (targetX + endSize * 0.5F) : startCx;
        float endCy = hasTarget ? (targetY + endSize * 0.5F) : startCy;

        float cx = lerp(startCx, endCx, handoff);
        float cy = lerp(startCy, endCy, handoff);
        float x = cx - curSize * 0.5F;
        float y = cy - curSize * 0.5F;
        float radius = curSize * 0.25F;
        float emblemAlpha = pop * (1.0F - smoothstep(HANDOFF_END - 0.08F, HANDOFF_END, t));

        if (emblemAlpha > 0.01F) {
            ui.radialGlow(cx, cy, curSize * 1.45F, UiTheme.withAlpha(UiTheme.accent(), Math.round(64.0F * emblemAlpha)));
            ui.brandAppIcon(x, y, curSize, emblemAlpha);
        }
    }

    private static float elapsed() {
        return (float) (System.nanoTime() - startNanos) / 1.0E9F;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0.0F, Math.min(1.0F, (x - edge0) / Math.max(0.0001F, edge1 - edge0)));
        return t * t * (3.0F - 2.0F * t);
    }
}
