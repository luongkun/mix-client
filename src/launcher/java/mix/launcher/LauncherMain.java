package mix.launcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/* The headless half of the launcher: the Electron app is the user interface,
   this jar only starts the game. The desktop app is the sole supported way in;
   the modes below are what it and the smoke tooling call. */
public final class LauncherMain {
    /* LaunchConfig carries java.io.File fields (nativesDir, gameDir); Gson has
       no built-in way to read one, so a path string is turned into a File here. */
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(File.class, (JsonDeserializer<File>) (json, type, context) ->
                    json.isJsonPrimitive() ? new File(json.getAsString()) : null)
            .create();

    private LauncherMain() {
    }

    public static void main(String[] args) {
        boolean smoke = false;
        boolean optifineSmoke = false;
        boolean forgeSmoke = false;
        String launchFile = null;
        boolean launchStdin = false;
        for (int i = 0; i < args.length; i++) {
            if ("--smoke-test".equalsIgnoreCase(args[i])) {
                smoke = true;
            } else if ("--optifine-smoke".equalsIgnoreCase(args[i])) {
                optifineSmoke = true;
            } else if ("--forge-smoke".equalsIgnoreCase(args[i])) {
                forgeSmoke = true;
            } else if ("--launch-file".equalsIgnoreCase(args[i]) && i + 1 < args.length) {
                launchFile = args[++i];
            } else if ("--launch-stdin".equalsIgnoreCase(args[i])) {
                launchStdin = true;
            } else {
                System.err.println("Unknown option: " + args[i]);
                System.exit(2);
                return;
            }
        }

        purgeLegacyCredentials();

        if (launchStdin) {
            try {
                GameLauncher.LaunchConfig config;
                try (Reader reader = new InputStreamReader(System.in, StandardCharsets.UTF_8)) {
                    config = GSON.fromJson(reader, GameLauncher.LaunchConfig.class);
                }
                launch(config);
            } catch (Exception exception) {
                exception.printStackTrace();
                System.exit(1);
            }
        }

        if (launchFile != null) {
            /* the file carries the session token, so it is removed the moment it
               has been read; whatever happens to the launch afterwards */
            File file = new File(launchFile);
            GameLauncher.LaunchConfig config = null;
            try {
                try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                    config = GSON.fromJson(reader, GameLauncher.LaunchConfig.class);
                }
            } catch (Exception exception) {
                exception.printStackTrace();
            } finally {
                if (!file.delete()) {
                    System.err.println("[MixClient] Could not remove " + file);
                }
            }
            launch(config);
        }

        if (optifineSmoke) {
            GameLauncher.LaunchConfig config = new GameLauncher.LaunchConfig();
            config.username = "SmokeFine";
            config.ramMb = 2048;
            config.smokeTest = true;
            /* a smoke run must not fight the live game for .mixclient/natives:
               windows keeps the dlls mapped while the game is open */
            config.nativesDir = new File(GameLauncher.findDataDir(), "smoke/natives");
            config.optifine = true;
            config.fpsBoost = true;
            config.logName = "optifine-smoke.log";
            launch(config);
        }

        if (forgeSmoke) {
            GameLauncher.LaunchConfig config = new GameLauncher.LaunchConfig();
            config.username = "SmokeForge";
            config.ramMb = 2048;
            config.smokeTest = true;
            config.nativesDir = new File(GameLauncher.findDataDir(), "smoke/natives");
            config.forge = true;
            config.optifine = false;
            config.fpsBoost = true;
            config.logName = "forge-smoke.log";
            launch(config);
        }

        if (smoke) {
            GameLauncher.LaunchConfig config = new GameLauncher.LaunchConfig();
            config.username = "SmokeTest";
            config.ramMb = 2048;
            config.smokeTest = true;
            config.nativesDir = new File(GameLauncher.findDataDir(), "smoke/natives");
            launch(config);
        }

        System.err.println("Mix Client is started from its desktop launcher. Supported options:"
                + " --launch-stdin | --launch-file <json> | --smoke-test | --optifine-smoke | --forge-smoke");
        System.exit(2);
    }

    private static void launch(GameLauncher.LaunchConfig config) {
        if (config == null) {
            System.err.println("[MixClient] No launch configuration was given.");
            System.exit(1);
            return;
        }
        int code = GameLauncher.launch(config, System.out::println);
        System.exit(code == 0 ? 0 : 1);
    }

    /* Builds that still shipped the Swing window kept its Microsoft access and
       refresh tokens in plain text at <data>/launcher.json. Nothing reads that
       file any more, so it is deleted on sight. */
    private static void purgeLegacyCredentials() {
        File legacy = new File(GameLauncher.findDataDir(), "launcher.json");
        if (legacy.isFile() && !legacy.delete()) {
            System.err.println("[MixClient] Could not remove " + legacy);
        }
    }
}
