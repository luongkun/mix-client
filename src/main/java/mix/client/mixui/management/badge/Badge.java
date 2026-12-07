package mix.client.mixui.management.badge;

/**
 * One equippable badge. The id matches the launcher catalogue
 * ({@code launcher-desktop/src/data/badges.ts}) so a selection can travel
 * between the two sides of the client without a lookup table.
 */
public final class Badge {

    public final String id;
    public final String name;
    public final String hint;
    /** Icon tint, 0xRRGGBB. */
    public final int tint;
    /** Material Symbols glyph drawn inside the chip. */
    public final String glyph;
    /** Vanilla formatting code used when only the font renderer is available. */
    public final char tagColor;

    Badge(String id, String name, String hint, int tint, String glyph, char tagColor) {
        this.id = id;
        this.name = name;
        this.hint = hint;
        this.tint = tint;
        this.glyph = glyph;
        this.tagColor = tagColor;
    }
}
