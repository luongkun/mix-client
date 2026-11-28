package mix.client.mixui.visuals.furiah.fx.kit;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashSet;

import mix.client.mixui.visuals.furiah.core.FuriahsVisuals;

public final class FxFonts {

    private static Font bold;

    private FxFonts() {
    }

    public static void ensure() {
        if (bold != null) {
            return;
        }
        HashSet<String> available = new HashSet<String>();
        try {
            available.addAll(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getAvailableFontFamilyNames()));
        } catch (Throwable throwable) {
            FuriahsVisuals.LOG.warn("Could not list system fonts, using SansSerif", throwable);
        }
        String family = "SansSerif";
        for (String name : new String[] { "Segoe UI", "SF Pro Text", "Helvetica Neue", "Inter",
                "Roboto", "Noto Sans", "Ubuntu", "DejaVu Sans", "Arial" }) {
            if (available.contains(name)) {
                family = name;
                break;
            }
        }
        bold = available.contains(family + " Semibold")
                ? new Font(family + " Semibold", 0, 12)
                : new Font(family, 1, 12);
    }

    public static boolean available() {
        return bold != null;
    }

    public static Font bold(float size) {
        ensure();
        return bold.deriveFont(size);
    }
}
