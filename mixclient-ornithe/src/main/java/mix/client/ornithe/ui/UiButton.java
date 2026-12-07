package mix.client.ornithe.ui;

/**
 * Refined macOS / Forge Liquid Glass button with spring hover & toggle physics,
 * hairline specular borders, cursor-reactive glow, and crisp vector gear icon.
 * Automatically scales spacing smoothly for both compact HUD controls and
 * spacious 938x580 Mod Menu cards.
 */
public final class UiButton {

    public enum Style {
        PRIMARY,
        TOGGLE,
        CHIP
    }

    private final String label;
    private final String subtitle;
    private final Style style;
    private final Runnable action;
    private Runnable settingsAction;

    private int x;
    private int y;
    private int width;
    private int height;
    private boolean enabled = true;
    private boolean toggled;
    private boolean hovered;

    private float hoverAnim;
    private float toggleAnim;
    private boolean animInit;
    private long lastFrameNs;

    public UiButton(String label, Style style, Runnable action) {
        this(label, null, style, action);
    }

    public UiButton(String label, String subtitle, Style style, Runnable action) {
        this.label = label;
        this.subtitle = subtitle;
        this.style = style;
        this.action = action;
    }

    public UiButton bounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        return this;
    }

    public UiButton enabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public UiButton toggled(boolean toggled) {
        this.toggled = toggled;
        if (!animInit) {
            this.toggleAnim = toggled ? 1f : 0f;
        }
        return this;
    }

    public UiButton onSettings(Runnable settingsAction) {
        this.settingsAction = settingsAction;
        return this;
    }

    public boolean isHovered() {
        return hovered;
    }

    private boolean isSpacious() {
        return height >= 46;
    }

    private void stepAnimations() {
        long now = System.nanoTime();
        if (!animInit) {
            animInit = true;
            lastFrameNs = now;
            hoverAnim = hovered ? 1f : 0f;
            toggleAnim = toggled ? 1f : 0f;
            return;
        }
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameNs) / 1_000_000_000f));
        lastFrameNs = now;
        float speed = 1f - (float) Math.exp(-16.0 * dt);
        hoverAnim += ((hovered ? 1f : 0f) - hoverAnim) * speed;
        toggleAnim += ((toggled ? 1f : 0f) - toggleAnim) * speed;
    }

    public void render(UiRenderer renderer, int mouseX, int mouseY) {
        hovered = enabled && inside(mouseX, mouseY);
        stepAnimations();

        if (style == Style.CHIP) {
            float rad = height / 2f;
            if (toggled) {
                renderer.dropShadow(x, y, width, height, rad, 6f, 1.5f, UiTheme.withAlpha(UiTheme.accent(), 0x3A));
                renderer.roundedHGradient(x, y, width, height, rad, UiTheme.accent(), UiTheme.accentSecondary());
                renderer.roundedOutline3D(x, y, width, height, rad, 0x48FFFFFF, 0x14FFFFFF);
                float textY = y + (height - renderer.fontHeight()) / 2f + 1f;
                renderer.textCentered(label, x + width / 2f, textY, UiTheme.onAccent(), false);
            } else {
                renderer.glassCard(x, y, width, height, rad, hovered, false);
                if (hoverAnim > 0.02f) {
                    renderer.cursorGlow(x, y, width, height, mouseX, mouseY, width * 0.65f,
                            UiTheme.withAlpha(0xFFFFFFFF, Math.round(0x18 * hoverAnim)));
                }
                float textY = y + (height - renderer.fontHeight()) / 2f + 1f;
                renderer.textCentered(label, x + width / 2f, textY,
                        UiTheme.blend(UiTheme.TEXT_MUTED, UiTheme.TEXT, hoverAnim), false);
            }
            return;
        }

        if (style == Style.TOGGLE) {
            boolean big = isSpacious();
            float rad = big ? 11f : 6f;
            float liftY = y - hoverAnim * (big ? 1.2f : 0.6f);
            renderer.glassCard(x, liftY, width, height, rad, hovered, toggled);
            if (hoverAnim > 0.02f) {
                renderer.cursorGlow(x, liftY, width, height, mouseX, mouseY, big ? 92f : 48f,
                        UiTheme.withAlpha(toggled ? UiTheme.accent() : 0xFFFFFFFF, Math.round(0x1C * hoverAnim)));
            }
            if (toggleAnim > 0.02f) {
                float barH = (height - (big ? 22f : 10f)) * (0.45f + 0.55f * toggleAnim);
                float barY = liftY + (height - barH) / 2f;
                renderer.roundedRect(x + (big ? 5f : 2.5f), barY, big ? 3f : 2.2f, barH, 1.5f,
                        UiTheme.withAlpha(UiTheme.accent(), Math.round(0xFF * toggleAnim)));
            }

            int padLeft = big ? 18 : 10;
            int rightReserve = big ? (settingsAction != null ? 98 : 66) : (settingsAction != null ? 58 : 42);
            int labelColor = enabled
                    ? UiTheme.blend(UiTheme.TEXT_MUTED, UiTheme.TEXT, Math.max(toggleAnim, hoverAnim * 0.7f))
                    : UiTheme.TEXT_FAINT;
            if (subtitle != null && !subtitle.isEmpty() && height >= 26) {
                int maxTextW = Math.max(36, width - padLeft - rightReserve);
                if (big) {
                    renderer.titleText(trimToWidth(renderer, label, maxTextW, 1), x + padLeft, liftY + 13, labelColor, false);
                    renderer.text(trimToWidth(renderer, subtitle, maxTextW, 0), x + padLeft, liftY + 34, UiTheme.TEXT_FAINT, false);
                } else {
                    renderer.text(trimToWidth(renderer, label, maxTextW, 0), x + padLeft, liftY + 5, labelColor, false);
                    renderer.smallText(trimToWidth(renderer, subtitle, maxTextW, 2), x + padLeft, liftY + 17, UiTheme.TEXT_FAINT, false);
                }
            } else {
                float textY = liftY + (height - renderer.fontHeight()) / 2f + 1f;
                renderer.text(trimToWidth(renderer, label, Math.max(24, width - padLeft - rightReserve), 0),
                        x + padLeft, textY, labelColor, false);
            }
            if (settingsAction != null) {
                drawGearPill(renderer, mouseX, mouseY, liftY, big);
            }
            drawSwitch(renderer, liftY, big);
            return;
        }

        /* PRIMARY Liquid Glass button */
        float rad = isSpacious() ? 9f : 6f;
        float liftY = y - hoverAnim * 0.8f;
        renderer.glassCard(x, liftY, width, height, rad, hovered && enabled, hovered && enabled);
        if (hoverAnim > 0.02f && enabled) {
            renderer.cursorGlow(x, liftY, width, height, mouseX, mouseY, 64f,
                    UiTheme.withAlpha(UiTheme.accent(), Math.round(0x28 * hoverAnim)));
        }
        int barColor = enabled
                ? UiTheme.blend(UiTheme.accentDim(), UiTheme.accent(), hoverAnim)
                : UiTheme.DISABLED;
        renderer.roundedRect(x + 3f, liftY + 5, 2.2f, height - 10, 1.1f, barColor);
        float textY = liftY + (height - renderer.fontHeight()) / 2f + 1f;
        renderer.textCentered(label, x + width / 2f, textY, enabled ? UiTheme.TEXT : UiTheme.TEXT_FAINT, false);
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (!enabled || !inside(mouseX, mouseY)) return false;
        if (style == Style.TOGGLE && settingsAction != null) {
            if (button == 1 || (button == 0 && insideGear(mouseX, mouseY))) {
                settingsAction.run();
                return true;
            }
        }
        if (button != 0) return false;
        if (action != null) action.run();
        return true;
    }

    private boolean inside(int mouseX, int mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private int gearSize() {
        return isSpacious() ? 24 : 14;
    }

    private int gearX() {
        return isSpacious() ? (x + width - 86) : (x + width - 48);
    }

    private int gearY() {
        int s = gearSize();
        return y + (height - s) / 2;
    }

    private boolean insideGear(int mouseX, int mouseY) {
        int gx = gearX();
        int gy = gearY();
        int s = gearSize();
        return mouseX >= gx && mouseX <= gx + s && mouseY >= gy && mouseY <= gy + s;
    }

    private void drawGearPill(UiRenderer renderer, int mouseX, int mouseY, float baseY, boolean big) {
        int s = gearSize();
        int gx = gearX();
        float gy = baseY + (height - s) / 2f;
        boolean gh = insideGear(mouseX, mouseY);
        float r = big ? 7f : 4.5f;
        renderer.roundedRect(gx, gy, s, s, r, gh ? UiTheme.accentSoft() : 0x16FFFFFF);
        if (gh) {
            renderer.roundedOutline(gx, gy, s, s, r, UiTheme.accentBorder());
        }
        float iconSz = big ? 13f : 8f;
        float pad = (s - iconSz) / 2f;
        renderer.icon("gear", gx + pad, gy + pad, iconSz, gh ? UiTheme.accent() : UiTheme.TEXT_MUTED);
    }

    private void drawSwitch(UiRenderer renderer, float baseY, boolean big) {
        int sw = big ? 38 : 24;
        int sh = big ? 20 : 12;
        int sx = x + width - (big ? 16 : 8) - sw;
        float sy = baseY + (height - sh) / 2f;
        float rad = sh / 2f;
        int trackLeft = UiTheme.blend(0x2EFFFFFF, UiTheme.accent(), toggleAnim);
        int trackRight = UiTheme.blend(0x22FFFFFF, UiTheme.accentSecondary(), toggleAnim);
        renderer.roundedHGradient(sx, sy, sw, sh, rad, trackLeft, trackRight);
        renderer.roundedOutline3D(sx, sy, sw, sh, rad, 0x34FFFFFF, 0x10FFFFFF);

        float knob = big ? 14f : 8f;
        float inset = (sh - knob) / 2f;
        float knobX = (sx + inset) + (sw - knob - inset * 2f) * toggleAnim;
        float knobY = sy + inset;
        renderer.dropShadow(knobX, knobY, knob, knob, knob / 2f, big ? 4f : 2.5f, 1.2f, 0x48000000);
        int knobColor = UiTheme.blend(0xE8FFFFFF, UiTheme.onAccent(), toggleAnim);
        renderer.roundedRect(knobX, knobY, knob, knob, knob / 2f, knobColor);
    }

    private static String trimToWidth(UiRenderer renderer, String text, int maxWidth, int tier) {
        if (text == null || text.isEmpty()) return "";
        if (measure(renderer, text, tier) <= maxWidth) return text;
        int end = text.length();
        while (end > 1) {
            String candidate = text.substring(0, end - 1) + "..";
            if (measure(renderer, candidate, tier) <= maxWidth) return candidate;
            end--;
        }
        return text.substring(0, 1);
    }

    private static int measure(UiRenderer r, String text, int tier) {
        if (tier == 1) return r.titleWidth(text);
        if (tier == 2) return r.smallWidth(text);
        return r.textWidth(text);
    }
}
