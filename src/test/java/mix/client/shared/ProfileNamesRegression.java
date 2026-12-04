package mix.client.shared;

import java.io.File;

public final class ProfileNamesRegression {
    public static void main(String[] args) {
        check("Default".equals(ProfileNames.normalize(null)));
        check("Default".equals(ProfileNames.normalize("default")));
        check("H\u1ed3 s\u01a1 PvP".equals(ProfileNames.normalize("  H\u1ed3 s\u01a1 PvP  ")));
        File parent = new File("profiles");
        check(ProfileNames.file(parent, "Pack One").equals(new File(parent, "Pack One.json")));
        int checks = 4;
        for (String invalid : new String[] { "", "..", "../outside", "a/b", "a\\b", "C:outside", "CON", "nul.txt", "x.", "x\0y" }) {
            try {
                ProfileNames.normalize(invalid);
                throw new AssertionError("Invalid name accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
            }
        }
        System.out.println("PROFILE REGRESSION OK: " + checks + " checks");
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Profile name regression");
    }
}
