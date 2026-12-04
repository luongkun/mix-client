package mix.client.shared;

import java.io.File;
import java.util.regex.Pattern;

/** A launch profile is a file name, never a path supplied by the renderer. */
public final class ProfileNames {
    private static final Pattern INVALID = Pattern.compile("[\\x00-\\x1f<>:\"/\\\\|?*]");
    private static final Pattern RESERVED = Pattern.compile("(?i)^(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\\.|$)");

    private ProfileNames() { }

    public static String normalize(String value) {
        String name = value == null ? "Default" : value.trim();
        if (name.isEmpty() || name.length() > 64 || INVALID.matcher(name).find()
                || name.equals(".") || name.equals("..") || name.endsWith(".")
                || RESERVED.matcher(name).find()) {
            throw new IllegalArgumentException("Invalid launch profile name");
        }
        return name.equalsIgnoreCase("Default") ? "Default" : name;
    }

    public static File file(File directory, String name) {
        return new File(directory, normalize(name) + ".json");
    }
}
