package mix.client.mixui.visuals.furiah.module.kill;

import mix.client.mixui.visuals.furiah.setting.EnumChoices;
import mix.client.mixui.visuals.furiah.setting.StringListSetting;

final class StyleSetSetting extends StringListSetting implements EnumChoices {

    StyleSetSetting(String id, String name, String description) {
        super(id, name, description, allNames());
    }

    @Override
    public Enum<?>[] choices() {
        return KillStyle.values();
    }

    private static String[] allNames() {
        KillStyle[] all = KillStyle.values();
        String[] names = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            names[i] = all[i].name();
        }
        return names;
    }

    boolean includes(KillStyle style) {
        return contains(style.name());
    }

    void toggle(KillStyle style) {
        if (includes(style)) {
            remove(style.name());
        } else {
            add(style.name());
        }
    }

    @Override
    public boolean showInMenu() {
        return true;
    }

    
}
