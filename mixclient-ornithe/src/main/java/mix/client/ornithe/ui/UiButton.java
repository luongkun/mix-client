package mix.client.ornithe.ui;

/**
 * Rounded Liquid Glass button drawn through {@link UiRenderer} from {@link UiTheme} tokens.
 * Supports {@code PRIMARY} (action buttons), {@code TOGGLE} (module rows with description + pill switch),
 * and {@code CHIP} (filter tabs).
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

    private int x;
    private int y;
    private int width;
    private int height;
    private boolean enabled = true;
    private boolean toggled;
    private boolean hovered;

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
        return this;
    }

    public boolean isHovered() {
        return hovered;
    }

    public void render(UiRenderer renderer, int mouseX, int mouseY) {
        hovered = enabled && inside(mouseX, mouseY);

        if (style == Style.CHIP) {
            if (toggled) {
                renderer.roundedRect(x, y, width, height, height / 2f, UiTheme.accent());
                int textY = y + (height - renderer.fontHeight()) / 2 + 1;
                renderer.textCentered(label, x + width / 2f, textY, UiTheme.onAccent(), false);
            } else {
                renderer.glassCard(x, y, width, height, height / 2f, hovered, false);
                int textY = y + (height - renderer.fontHeight()) / 2 + 1;
                renderer.textCentered(label, x + width / 2f, textY, hovered ? UiTheme.TEXT : UiTheme.TEXT_MUTED, false);
            }
            return;
        }

        if (style == Style.TOGGLE) {
            renderer.glassCard(x, y, width, height, 5f, hovered, toggled);
            if (toggled) {
                renderer.roundedRect(x + 2, y + 4, 2, height - 8, 1f, UiTheme.accent());
            }
            if (subtitle != null && !subtitle.isEmpty() && height >= 26) {
                int maxTextW = Math.max(20, width - 48);
                renderer.text(trimToWidth(renderer, label, maxTextW), x + 10, y + 5, enabled ? (toggled ? UiTheme.TEXT : UiTheme.TEXT_MUTED) : UiTheme.TEXT_FAINT, false);
                renderer.text(trimToWidth(renderer, subtitle, maxTextW), x + 10, y + 16, UiTheme.TEXT_FAINT, false);
            } else {
                int textY = y + (height - renderer.fontHeight()) / 2 + 1;
                renderer.text(label, x + 10, textY, enabled ? (toggled ? UiTheme.TEXT : UiTheme.TEXT_MUTED) : UiTheme.TEXT_FAINT, false);
            }
            drawSwitch(renderer);
            return;
        }

        renderer.glassCard(x, y, width, height, 5f, hovered && enabled, hovered && enabled);
        renderer.roundedRect(x + 2, y + 4, 2, height - 8, 1f, hovered && enabled ? UiTheme.accent() : UiTheme.accentDim());
        int textY = y + (height - renderer.fontHeight()) / 2 + 1;
        renderer.textCentered(label, x + width / 2f, textY, enabled ? UiTheme.TEXT : UiTheme.TEXT_FAINT, false);
    }

    /** Returns true when this button consumed the click. */
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !enabled || !inside(mouseX, mouseY)) return false;
        if (action != null) action.run();
        return true;
    }

    private boolean inside(int mouseX, int mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private void drawSwitch(UiRenderer renderer) {
        int switchWidth = 24;
        int switchHeight = 12;
        int switchX = x + width - 10 - switchWidth;
        int switchY = y + (height - switchHeight) / 2;
        renderer.roundedRect(switchX, switchY, switchWidth, switchHeight, 6f, toggled ? UiTheme.accent() : 0x33FFFFFF);
        int knob = 8;
        int knobX = toggled ? (switchX + switchWidth - knob - 2) : (switchX + 2);
        renderer.roundedRect(knobX, switchY + 2, knob, knob, 4f, toggled ? UiTheme.onAccent() : 0xCCFFFFFF);
    }

    private static String trimToWidth(UiRenderer renderer, String text, int maxWidth) {
        if (text == null || renderer.textWidth(text) <= maxWidth) return text;
        String suffix = "...";
        int limit = maxWidth - renderer.textWidth(suffix);
        if (limit <= 0) return "";
        int end = text.length();
        while (end > 0 && renderer.textWidth(text.substring(0, end)) > limit) {
            end--;
        }
        return text.substring(0, end) + suffix;
    }
}
