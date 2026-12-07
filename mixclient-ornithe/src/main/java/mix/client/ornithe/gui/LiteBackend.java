package mix.client.ornithe.gui;

import java.io.File;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;

/**
 * Contract connecting the Ornithe Fabric/Argentum menus ({@link GuiMixMainMenuLite},
 * {@link GuiModMenuLite}) to the {@link mix.client.ornithe.MixLite} backend.
 */
public interface LiteBackend {

    enum ModGroup {
        ALL("All"),
        FAVORITES("Favorites"),
        ENABLED("Enabled"),
        HUD("HUD"),
        PVP("PvP"),
        RENDER("Render"),
        WORLD("World");

        public final String label;

        ModGroup(String label) {
            this.label = label;
        }
    }

    enum SettingKind {
        TOGGLE,
        SLIDER,
        CHOICE,
        KEYBIND,
        COLOR
    }

    interface ModuleEntry {
        String id();
        String name();
        String description();
        String icon();
        ModGroup group();
        boolean isHud();
        boolean isEnabled();
        void toggle();
        boolean hasSettings();
        List<SettingEntry> settings();
        default boolean isFavorite() { return false; }
        default void toggleFavorite() {}
    }

    interface SettingEntry {
        String id();
        String name();
        String description();
        SettingKind kind();

        default String tab() { return "General"; }
        default String section() { return "General"; }

        default boolean boolValue() { return false; }
        default void setBool(boolean value) {}

        default float sliderValue() { return 0f; }
        default float sliderMin() { return 0f; }
        default float sliderMax() { return 1f; }
        default void setSlider(float value) {}
        default String sliderText() { return ""; }

        default String choiceLabel() { return ""; }
        default void cycleChoice() {}

        default int keyCode() { return 0; }
        default void setKeyCode(int keyCode) {}
        default String keyName() { return "NONE"; }

        default int colorRgb() { return 0xFFFFFFFF; }
        default void setColorRgb(int rgb) {}
    }

    String clientName();
    String clientVersion();
    String loaderTag();
    String profileName();
    String playerName();
    boolean isOnlineSession();

    int modMenuKeyCode();
    void setModMenuKeyCode(int keyCode);

    List<ModuleEntry> modules();
    List<SettingEntry> globalSettings();

    List<String> profiles();
    void selectProfile(String name);
    void saveProfile();

    String activeAccentId();
    void applyAccent(String accentId);

    File screenshotsDir();

    void openEditHud(GuiScreen returnScreen);
    boolean supportsAccountsScreen();
    void openAccountsScreen(GuiScreen returnScreen);
    boolean supportsWardrobeScreen();
    void openWardrobeScreen(GuiScreen returnScreen);
    boolean supportsBackgroundScreen();
    void openBackgroundScreen(GuiScreen returnScreen);
}
