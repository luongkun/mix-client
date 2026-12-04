package mix.client.mixui.debug;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.FileWriter;
import java.lang.management.BufferPoolMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.impl.AccountScene;
import mix.client.mixui.gui.mainmenu.impl.MainScene;
import mix.client.mixui.gui.mainmenu.impl.WardrobeScene;
import mix.client.mixui.management.nanovg.NanoVGManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;
import org.lwjgl.opengl.Display;

/** Explicit opt-in benchmark; it never runs during an ordinary launch. */
public final class MenuPerformance {
    public static final boolean ENABLED = Boolean.getBoolean("mixclient.perf");
    private static final int CYCLES = Math.max(10, Math.min(1000, Integer.getInteger("mixclient.perf.cycles", 100)));
    private static final int DWELL = Math.max(8, Integer.getInteger("mixclient.perf.dwell", 10));
    private static final File OUTPUT = new File(System.getProperty("mixclient.perf.output", "menu-performance"));
    private static final List<Double> intervals = new ArrayList<Double>();
    private static final List<Double> drawTimes = new ArrayList<Double>();
    private static long started;
    private static long previousFrame;
    private static long frameStart;
    private static long excludeUntil;
    private static int ticks;
    private static int lastCycle = -1;
    private static boolean finished;

    private MenuPerformance() {}

    public static void beginFrame() {
        if (!ENABLED || finished) return;
        long now = System.nanoTime();
        frameStart = now;
        if (previousFrame > 0 && now > excludeUntil && lastCycle >= 10) {
            intervals.add((now - previousFrame) / 1000000.0D);
        }
        previousFrame = now;
    }

    public static void endFrame() {
        if (ENABLED && !finished && frameStart > excludeUntil && lastCycle >= 10) {
            drawTimes.add((System.nanoTime() - frameStart) / 1000000.0D);
        }
    }

    public static void tick(Minecraft mc) {
        if (!ENABLED || finished || !(mc.currentScreen instanceof GuiMixMainMenu)) return;
        try {
            GuiMixMainMenu menu = (GuiMixMainMenu) mc.currentScreen;
            if (started == 0) {
                OUTPUT.mkdirs();
                JsonObject runtime = new JsonObject();
                runtime.addProperty("pid", ManagementFactory.getRuntimeMXBean().getName().split("@")[0]);
                runtime.addProperty("width", mc.displayWidth);
                runtime.addProperty("height", mc.displayHeight);
                runtime.addProperty("renderer", org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER));
                runtime.addProperty("jvm", System.getProperty("java.runtime.version"));
                write(new File(OUTPUT, "runtime.json"), runtime, false);
                mc.gameSettings.limitFramerate = 120;
                mc.gameSettings.enableVsync = false;
                Display.setVSyncEnabled(false);
                started = System.currentTimeMillis();
            }
            if (++ticks < 60) return;
            int step = ticks - 60;
            int cycle = step / (3 * DWELL);
            int phase = (step / DWELL) % 3;
            if (step % DWELL == 0) {
                menu.setCurrentScene(menu.getSceneByClass(phase == 0 ? MainScene.class : phase == 1 ? AccountScene.class : WardrobeScene.class));
            }
            if (cycle == 9 && step % DWELL == DWELL - 2) {
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, "perf-" + (phase == 0 ? "main" : phase == 1 ? "accounts" : "wardrobe") + ".png",
                        mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            }
            if (cycle != lastCycle) {
                lastCycle = cycle;
                if (cycle >= 10 && (cycle - 10) % 10 == 0) sample(cycle - 10);
                if (cycle >= CYCLES + 10) {
                    finished = true;
                    System.out.println("[MixClient] MIXCLIENT_PERF_OK cycles=" + CYCLES);
                    mc.shutdown();
                }
            }
        } catch (Exception error) {
            finished = true;
            error.printStackTrace();
            System.out.println("[MixClient] MIXCLIENT_PERF_FAIL " + error.getMessage());
            mc.shutdown();
        }
    }

    private static void sample(int cycles) throws Exception {
        JsonObject value = new JsonObject();
        value.addProperty("cycles", cycles);
        value.addProperty("elapsedMs", System.currentTimeMillis() - started);
        value.add("frameIntervalMs", distribution(intervals));
        value.add("menuDrawMs", distribution(drawTimes));
        intervals.clear();
        drawTimes.clear();
        // Retained heap snapshots are diagnostic, not natural-GC frame samples.
        System.gc();
        value.addProperty("heapUsedAfterGc", ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
        value.addProperty("heapCommitted", ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getCommitted());
        value.addProperty("threads", ManagementFactory.getThreadMXBean().getThreadCount());
        long collections = 0, gcMillis = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            collections += Math.max(0, gc.getCollectionCount());
            gcMillis += Math.max(0, gc.getCollectionTime());
        }
        value.addProperty("gcCount", collections);
        value.addProperty("gcTimeMs", gcMillis);
        JsonArray buffers = new JsonArray();
        for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
            JsonObject buffer = new JsonObject();
            buffer.addProperty("name", pool.getName());
            buffer.addProperty("count", pool.getCount());
            buffer.addProperty("bytes", pool.getMemoryUsed());
            buffers.add(buffer);
        }
        value.add("buffers", buffers);
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        value.addProperty("nvgColors", nvg.getColorCacheSize());
        value.addProperty("nvgImages", nvg.getAssetManager().getImageCacheSize());
        value.addProperty("nvgTextureHandles", nvg.getAssetManager().getTextureCacheSize());
        value.addProperty("nvgSvgs", nvg.getAssetManager().getSvgCacheSize());
        write(new File(OUTPUT, "samples.jsonl"), value, true);
        System.out.println("[MixClient] PERF_SAMPLE cycles=" + cycles);
        excludeUntil = System.nanoTime() + 500000000L;
    }

    private static JsonObject distribution(List<Double> samples) {
        JsonObject value = new JsonObject();
        value.addProperty("count", samples.size());
        if (samples.isEmpty()) return value;
        Collections.sort(samples);
        double total = 0;
        for (Double sample : samples) total += sample;
        value.addProperty("mean", total / samples.size());
        value.addProperty("p50", samples.get((int) ((samples.size() - 1) * 0.50D)));
        value.addProperty("p95", samples.get((int) ((samples.size() - 1) * 0.95D)));
        value.addProperty("p99", samples.get((int) ((samples.size() - 1) * 0.99D)));
        value.addProperty("max", samples.get(samples.size() - 1));
        return value;
    }

    private static void write(File target, JsonObject value, boolean append) throws Exception {
        try (FileWriter writer = new FileWriter(target, append)) {
            writer.write(new Gson().toJson(value));
            writer.write('\n');
        }
    }
}
