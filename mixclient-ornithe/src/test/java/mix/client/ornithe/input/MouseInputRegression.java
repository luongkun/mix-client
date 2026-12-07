package mix.client.ornithe.input;

import java.net.URL;
import java.net.URLClassLoader;
import java.lang.reflect.Method;
import pl.tomgirl.pylon.window.DisplaySdl;

/** Exercises the production bridge without loading SDL, Minecraft or a real mouse. */
public final class MouseInputRegression {
    private static int checks;

    public static void main(String[] args) throws Exception {
        DisplaySdl backend = DisplaySdl.instance();
        check(backend.rawInput, "fixture starts with Pylon's raw-on default");
        check(PylonMouseInput.apply(false), "startup applies a disabled profile setting");
        check(!backend.rawInput && backend.calls == 1, "raw-off reaches the backend on first load");
        check(PylonMouseInput.apply(false) && backend.calls == 1, "unchanged mode avoids a redundant native call");
        check(PylonMouseInput.apply(true) && backend.rawInput && backend.calls == 2, "toggle enables native raw input");
        check(PylonMouseInput.apply(false) && !backend.rawInput && backend.calls == 3, "profile switch can disable raw input");

        backend.failNext = true;
        check(!PylonMouseInput.apply(true), "native failure is reported without crashing the client");
        check(backend.rawInput && backend.calls == 4, "fixture simulates Pylon's partial failure");
        check(PylonMouseInput.apply(false) && !backend.rawInput && backend.calls == 5,
                "partial failure invalidates the cache, even when restoring the previous mode");
        backend.failNext = true;
        check(!PylonMouseInput.apply(true), "a repeated native error also fails softly");
        check(PylonMouseInput.apply(true) && backend.rawInput && backend.calls == 7,
                "failed mode can be retried successfully");

        URL production = PylonMouseInput.class.getProtectionDomain().getCodeSource().getLocation();
        try (URLClassLoader withoutPylon = new URLClassLoader(new URL[] { production }, null)) {
            Class<?> bridge = Class.forName(PylonMouseInput.class.getName(), true, withoutPylon);
            Method apply = bridge.getMethod("apply", boolean.class);
            check(Boolean.FALSE.equals(apply.invoke(null, false)), "stock LWJGL without Pylon remains supported");
            check(Boolean.FALSE.equals(apply.invoke(null, true)), "missing backend remains a safe fallback on toggle");
        }
        System.out.println("Mouse input regression: " + checks + " checks PASS");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
