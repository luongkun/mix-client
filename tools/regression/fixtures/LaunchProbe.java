import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A short-lived game-process fixture, not a Minecraft launcher. */
public final class LaunchProbe {
    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = System.in.read(buffer)) != -1) bytes.write(buffer, 0, count);
        String config = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        Matcher match = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"").matcher(config);
        String token = match.find() ? match.group(1) : "missing";
        Path log = Paths.get(System.getenv("APPDATA"), ".mixclient", "logs", "latest.log");
        Files.createDirectories(log.getParent());
        Files.write(log, "[INFO] Fixture process started\n".getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        System.out.println("[MixClient] GAME_STARTED");
        Thread.sleep(800);
        Files.write(log, ("[ERROR] java.lang.OutOfMemoryError: Java heap space; accessToken=" + token + "\n")
                .getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        System.out.println("[MixClient] GAME_EXIT_CODE=7");
        System.exit(1);
    }
}
