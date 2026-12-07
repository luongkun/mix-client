package mix.client.mixui.management.badge;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mix.client.mixui.Mix;
import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.management.nanovg.font.MaterialIcons;
import net.minecraft.entity.Entity;
import net.minecraft.client.Minecraft;

/** Badge ids match the launcher catalogue. The shared file contains cosmetics only. */
public final class BadgeManager {
    public static final String PROPERTY = "mixclient.badge";
    public static final String FILE_PROPERTY = "mixclient.badgeFile";
    public static final String NONE = "none";
    private final File file;
    private final List<Badge> badges = new ArrayList<Badge>();
    private Badge current;
    private long nextRefresh;

    public BadgeManager() {
        this(new File(System.getProperty(FILE_PROPERTY,
                new File(Mix.getInstance().getFileManager().getMixDir(), "badge.json").getPath())),
                System.getProperty(PROPERTY));
    }

    /** Explicit paths keep the state contract testable without starting Minecraft. */
    public BadgeManager(File file, String launchSelection) {
        this.file = file;
        add("founder", "Founder", "Here before the first release", 0xE5B357, MaterialIcons.STAR, 'e');
        add("beta", "Beta tester", "Ran the pre-release builds", 0xA68BFA, MaterialIcons.SCIENCE, 'd');
        add("pvp", "Duelist", "Queued for the arena", 0xF2695C, MaterialIcons.SWORDS, 'c');
        add("builder", "Builder", "Shipped a structure worth keeping", 0xE08C4A, MaterialIcons.HANDYMAN, '6');
        add("speedrun", "Speedrunner", "Beat the dragon under the clock", 0x4BB6D8, MaterialIcons.TIMER, 'b');
        add("veteran", "Veteran", "Years in the world", 0x9FB0C4, MaterialIcons.SHIELD, '7');
        add("nightowl", "Night owl", "Always online after midnight", 0x7C8CF0, MaterialIcons.NIGHTS_STAY, '9');
        add("collector", "Collector", "Every cosmetic, eventually", 0x4FC08D, MaterialIcons.INVENTORY_2, 'a');
        add("champion", "Champion", "Top of a Mix Client event", 0xF0D15C, MaterialIcons.WORKSPACE_PREMIUM, 'e');
        current = byId(read());
        if (NONE.equalsIgnoreCase(launchSelection) || byId(launchSelection) != null) {
            current = byId(launchSelection);
            save();
        }
    }

    private void add(String id, String name, String hint, int tint, String glyph, char tagColor) {
        badges.add(new Badge(id, name, hint, tint, glyph, tagColor));
    }

    public List<Badge> badges() { return Collections.unmodifiableList(badges); }
    public Badge current() {
        long now = System.currentTimeMillis();
        if (now >= nextRefresh) {
            nextRefresh = now + 1000L;
            current = byId(read());
        }
        return current;
    }
    public boolean isWorn(Badge badge) { return badge != null && badge == current(); }

    /** No remote-player badges are guessed from names or ranks. */
    public Badge forEntity(Entity entity) {
        return entity != null && entity == Minecraft.getMinecraft().thePlayer ? current() : null;
    }

    public Badge byId(String id) {
        if (id != null) {
            String key = id.trim().toLowerCase(Locale.ROOT);
            for (Badge badge : badges) {
                if (badge.id.equals(key)) return badge;
            }
        }
        return null;
    }

    public void wear(Badge badge) {
        Badge next = badge == null ? null : byId(badge.id);
        if (next == current) return;
        current = next;
        save();
    }

    private String read() {
        if (!file.isFile() || file.length() > 4096L) return NONE;
        try {
            JsonObject json = new JsonParser().parse(new String(
                    Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement value = json.get("badge");
            return value == null || value.isJsonNull() ? NONE : value.getAsString();
        } catch (Exception exception) {
            MixLogger.error("Failed to read the equipped badge", exception);
            return NONE;
        }
    }

    private void save() {
        Path temp = null;
        try {
            Path destination = file.toPath().toAbsolutePath();
            Files.createDirectories(destination.getParent());
            temp = Files.createTempFile(destination.getParent(), "badge-", ".tmp");
            JsonObject json = new JsonObject();
            json.addProperty("badge", current == null ? null : current.id);
            Files.write(temp, new GsonBuilder().serializeNulls().create()
                    .toJson(json).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            MixLogger.error("Failed to save the equipped badge", exception);
        } finally {
            if (temp != null) {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
            }
        }
    }
}
