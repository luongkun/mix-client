package mix.client.mixui.management.profile.mainmenu;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import mix.client.mixui.Mix;
import net.minecraft.client.multiplayer.ServerData;

public final class LastServerStore {
    private static final Gson GSON = new Gson();
    private static Data cached;
    private static long loadedAt;

    private LastServerStore() {
    }

    public static Data load() {
        long now = System.currentTimeMillis();
        if (cached != null && now - loadedAt < 5000L) {
            return cached;
        }
        loadedAt = now;
        try {
            File file = file();
            if (!file.isFile()) {
                cached = null;
                return null;
            }
            JsonObject json = new JsonParser().parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
            Data data = new Data();
            data.name = json.has("name") ? json.get("name").getAsString() : "";
            data.ip = json.has("ip") ? json.get("ip").getAsString() : "";
            data.lastPlayed = json.has("lastPlayed") ? json.get("lastPlayed").getAsLong() : 0L;
            cached = data.name.isEmpty() || data.ip.isEmpty() ? null : data;
        } catch (Exception ignored) {
            cached = null;
        }
        return cached;
    }

    public static void record(ServerData server) {
        if (server == null) {
            return;
        }
        record(server.serverName, server.serverIP);
    }

    public static void record(String name, String ip) {
        if (name == null || name.trim().isEmpty() || ip == null || ip.trim().isEmpty()) {
            return;
        }
        Data data = new Data();
        data.name = name.trim();
        data.ip = ip.trim();
        data.lastPlayed = System.currentTimeMillis();
        cached = data;
        loadedAt = System.currentTimeMillis();
        try {
            File file = file();
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                return;
            }
            Files.write(file.toPath(), GSON.toJson(data).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    private static File file() {
        return new File(Mix.getInstance().getFileManager().getCacheDir(), "last-server.json");
    }

    public static final class Data {
        public String name;
        public String ip;
        public long lastPlayed;
    }
}
