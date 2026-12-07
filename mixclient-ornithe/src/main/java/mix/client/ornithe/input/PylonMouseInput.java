package mix.client.ornithe.input;

import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Optional bridge to the pinned Pylon 0.3 input backend; safe on stock LWJGL too. */
public final class PylonMouseInput {
    private static final Logger LOGGER = Logger.getLogger("MixClient");
    private static boolean resolved;
    private static Object display;
    private static Method setter;
    private static Boolean applied;
    private static boolean warned;

    private PylonMouseInput() {
    }

    /** Call on the client thread after loading a profile or changing Raw Input. */
    public static boolean apply(boolean rawInput) {
        if (applied != null && applied.booleanValue() == rawInput) return true;
        try {
            if (!resolved) {
                resolved = true;
                Class<?> backend = Class.forName("pl.tomgirl.pylon.window.DisplaySdl");
                Object instance = backend.getMethod("instance").invoke(null);
                Method method = backend.getMethod("setRawInput", boolean.class);
                display = instance;
                setter = method;
            }
            if (setter == null) return false;
            // Pylon applies SDL's system-scaling hint live on its window thread.
            // Do not re-grab the cursor or poll/flush pending mouse movement.
            applied = null;
            setter.invoke(display, rawInput);
            applied = rawInput;
            LOGGER.info("[MixClient] Mouse input: " + (rawInput ? "raw" : "system") + " (Pylon)");
            return true;
        } catch (ClassNotFoundException absent) {
            // The same client may be started without the optional Pylon backend.
            LOGGER.info("[MixClient] Pylon mouse mode unavailable; using the existing input backend");
            return false;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            applied = null;
            if (!warned) {
                warned = true;
                LOGGER.log(Level.WARNING, "[MixClient] Could not apply Pylon mouse input mode", failure);
            }
            return false;
        }
    }
}
