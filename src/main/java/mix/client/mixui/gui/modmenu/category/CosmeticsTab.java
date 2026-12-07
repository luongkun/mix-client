package mix.client.mixui.gui.modmenu.category;

import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.font.Icon;

public enum CosmeticsTab {
    BADGE("Badges", Icon.STAR),
    CAPE(TranslateText.COSMETICS_TAB_CAPE, Icon.SHOPPING),
    TARGET_AURA(TranslateText.COSMETICS_TAB_TARGET_AURA, Icon.ACTIVITY),
    KILL_EFFECT(TranslateText.COSMETICS_TAB_KILL_EFFECT, Icon.SHIELD_FILL),
    HIT_EFFECT(TranslateText.COSMETICS_TAB_HIT_EFFECT, Icon.ACTIVITY),
    TRAIL(TranslateText.COSMETICS_TAB_TRAIL, Icon.MOVE),
    LANDING(TranslateText.COSMETICS_TAB_LANDING, Icon.DOWNLOAD),
    AMBIENCE(TranslateText.COSMETICS_TAB_AMBIENCE, Icon.CLOUD_LIGHTING),
    PARTICLES(TranslateText.COSMETICS_TAB_PARTICLES, Icon.STAR),
    WEAPONS(TranslateText.COSMETICS_TAB_WEAPONS, Icon.SHIELD_FILL),
    GLOW(TranslateText.COSMETICS_TAB_GLOW, Icon.STAR_FILL),
    DYNAMIC_SKIES(TranslateText.COSMETICS_TAB_DYNAMIC_SKIES, Icon.CLOUD_LIGHTING);

    private final TranslateText name;
    private final String icon;
    private String literal;

    CosmeticsTab(String name, String icon) {
        this.name = null;
        this.literal = name;
        this.icon = icon;
    }

    CosmeticsTab(TranslateText name, String icon) {
        this.name = name;
        this.icon = icon;
    }

    public String getName() {
        return name == null ? literal : name.getText();
    }

    public String getIcon() {
        return icon;
    }
}
