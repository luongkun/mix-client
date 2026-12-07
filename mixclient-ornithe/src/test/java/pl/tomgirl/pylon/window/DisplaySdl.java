package pl.tomgirl.pylon.window;

/** Test-only stand-in for Pylon's optional runtime API; never included in the mod jar. */
public final class DisplaySdl {
    private static final DisplaySdl INSTANCE = new DisplaySdl();
    public boolean rawInput = true;
    public boolean failNext;
    public int calls;

    public static DisplaySdl instance() {
        return INSTANCE;
    }

    public void setRawInput(boolean value) {
        calls++;
        rawInput = value;
        if (failNext) {
            failNext = false;
            // Real Pylon changes its flag before setting SDL's hint, which can fail.
            throw new IllegalStateException("fixture: SDL hint rejected");
        }
    }
}
