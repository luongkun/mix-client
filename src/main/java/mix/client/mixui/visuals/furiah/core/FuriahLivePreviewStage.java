package mix.client.mixui.visuals.furiah.core;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import org.lwjgl.BufferUtils;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.nanovg.NanoVGGL2;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.visuals.furiah.module.Module;
import mix.client.mixui.visuals.furiah.module.ambience.AmbienceModule;
import mix.client.mixui.visuals.furiah.module.misc.skins.SkinHooks;
import java.util.Arrays;
import mix.client.mixui.visuals.furiah.module.hit.HitEffectModule;
import mix.client.mixui.visuals.furiah.module.kill.KillEffectsModule;
import mix.client.mixui.visuals.furiah.module.landing.LandingImpactModule;
import mix.client.mixui.visuals.furiah.module.sky.SkyModule;
import mix.client.mixui.visuals.furiah.setting.ModeSetting;
import java.util.List;
import mix.client.mixui.visuals.furiah.module.glow.GlowModule;
import mix.client.mixui.visuals.furiah.module.particles.ParticlesModule;
import mix.client.mixui.visuals.furiah.module.trails.TrailsModule;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponsModule;
import mix.client.mixui.visuals.furiah.setting.PresetSetting;
import mix.client.mixui.visuals.furiah.render.BodyProxy;
import mix.client.mixui.visuals.furiah.render.Camera;
import mix.client.mixui.visuals.furiah.render.GlSave;
import mix.client.mixui.visuals.furiah.render.GlTarget;
import mix.client.mixui.visuals.furiah.render.RenderState;
import mix.client.mixui.visuals.furiah.render.Textures;
import mix.client.mixui.visuals.furiah.render.Vfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Offscreen OpenGL FBO stage that hosts Furiah's Visuals native live 3D previews
 * (with player mannequin, orbit camera, backdrop, and real shaders/particles)
 * and renders them cleanly into NanoVG rounded rectangles with zero GL state conflict.
 */
public final class FuriahLivePreviewStage {
    private static final long FRAME_INTERVAL_NANOS = 16_600_000L; // ~60 FPS cap for big preview
    private static final long CARD_INTERVAL_NANOS = 33_000_000L;  // ~30 FPS cap for card preview
    private static final float FOV = 34.0F;
    private static final int STAGE_TOP = -15394262;
    private static final int STAGE_HORIZON = -14011568;

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final NVGPaint PAINT = NVGPaint.create();

    private static final GlSave SAVE = new GlSave();
    private static final Camera CAMERA = new Camera();
    private static final BodyProxy.Snapshot BODY = new BodyProxy.Snapshot();
    private static final BodyProxy.Part[] PARTS = BodyProxy.newParts();
    private static final BodyProxy.Look LOOK = new BodyProxy.Look();

    private static GlTarget bigTarget;
    private static int bigW;
    private static int bigH;
    private static long bigLastWall;
    private static long bigLastClock;
    private static Module bigLastModule;
    private static int bigTexId = -1;
    private static int bigTexW;
    private static int bigTexH;

    private static GlTarget cardTarget;
    private static int cardW;
    private static int cardH;
    private static long cardLastWall;
    private static long cardLastClock;
    private static Module cardLastModule;
    private static int cardTexId = -1;
    private static GlTarget wardrobeTarget;
    private static int wardrobeW;
    private static int wardrobeH;
    private static int wardrobeTexId = -1;

    public static final int WARDROBE_ATLAS_COLS = 20;
    public static final int WARDROBE_ATLAS_ROWS = 20;
    private static final int WARDROBE_ATLAS_MAX = WARDROBE_ATLAS_COLS * WARDROBE_ATLAS_ROWS;
    private static final int WARDROBE_ATLAS_CELL = 192;
    private static GlTarget wardrobeCardAtlas;
    private static final boolean[] wardrobeCardReady = new boolean[WARDROBE_ATLAS_MAX];
    private static int wardrobeCardAtlasTexId = -1;
    private static final GlTarget[] customWeaponTargets = new GlTarget[32];
    private static final int[] customWeaponTexIds = new int[32];

    private static final int STYLE_ATLAS_COLS = 6;
    private static final int STYLE_ATLAS_ROWS = 4;
    private static final int STYLE_ATLAS_MAX = STYLE_ATLAS_COLS * STYLE_ATLAS_ROWS;
    private static GlTarget styleAtlas;
    private static int styleAtlasCellW;
    private static int styleAtlasCellH;
    private static Module styleAtlasModule;
    private static final boolean[] styleAtlasReady = new boolean[STYLE_ATLAS_MAX];
    private static final float[] styleAtlasPhase = new float[STYLE_ATLAS_MAX];
    private static int styleAtlasCursor;
    private static long styleAtlasLastWall;
    private static int styleAtlasTexId = -1;

    private static float orbitYaw = -28.0F;
    private static float orbitPitch = 14.0F;
    private static long lastDraggedWall;

    private static final Map<Long, Integer> NVG_IMAGE_CACHE = new HashMap<Long, Integer>();

    private FuriahLivePreviewStage() {
    }

    public static boolean supportsBigPreview(Module module) {
        if (module == null) {
            return false;
        }
        return module instanceof TrailsModule
                || module instanceof AmbienceModule
                || module instanceof WeaponsModule
                || module.hasPreview();
    }

    public static void resetOrbit() {
        orbitYaw = -28.0F;
        orbitPitch = 14.0F;
        lastDraggedWall = 0L;
    }

    public static void orbit(Module module, float dx, float dy) {
        if (module instanceof TrailsModule) {
            ((TrailsModule) module).orbitBigPreview(dx, dy);
            return;
        }
        if (module instanceof WeaponsModule) {
            ((WeaponsModule) module).orbitBigPreview(dx, dy);
            return;
        }
        orbitYaw += dx * 0.55F;
        orbitPitch = Math.max(-45.0F, Math.min(60.0F, orbitPitch + dy * 0.45F));
        lastDraggedWall = System.nanoTime();
    }

    public static int getLastBigTexId() {
        return bigTexId;
    }

    public static int getLastBigTexW() {
        return bigTexW;
    }

    public static int getLastBigTexH() {
        return bigTexH;
    }

    /**
     * Renders the large live 3D preview for the given module into an offscreen FBO.
     * Must be called OUTSIDE of any NanoVG beginFrame/endFrame block.
     */
    public static int renderBig(Module module, int width, int height) {
        if (!supportsBigPreview(module)) {
            bigTexId = -1;
            return -1;
        }
        int w = Math.max(64, Math.min(1024, width));
        int h = Math.max(64, Math.min(1024, height));

        if (module instanceof TrailsModule) {
            int tex = ((TrailsModule) module).drawBigPreview(w, h);
            bigTexId = tex;
            bigTexW = w;
            bigTexH = h;
            return tex;
        }
        if (module instanceof AmbienceModule) {
            AmbienceModule amb = (AmbienceModule) module;
            int tex = amb.drawBigPreview(amb.editing.get(), w, h, false);
            bigTexId = tex;
            bigTexW = w;
            bigTexH = h;
            return tex;
        }
        if (module instanceof WeaponsModule) {
            int tex = ((WeaponsModule) module).drawBigPreview(w, h);
            bigTexId = tex;
            bigTexW = w;
            bigTexH = h;
            return tex;
        }

        long wall = System.nanoTime();
        boolean switched = module != bigLastModule;
        if (switched) {
            bigLastModule = module;
            module.restartPreview();
            bigLastWall = 0L;
        }
        if (!switched && bigTarget != null && bigW == w && bigH == h
                && wall - bigLastWall < FRAME_INTERVAL_NANOS) {
            bigTexId = bigTarget.texture;
            bigTexW = w;
            bigTexH = h;
            return bigTexId;
        }

        long now = ClientClock.nanos();
        float dt = bigLastWall == 0L ? 0.016F : Math.min(0.1F, (float) (now - bigLastClock) / 1.0E9F);
        bigLastWall = wall;
        bigLastClock = now;

        // Gentle auto-orbit when idle for > 2.5 seconds
        if (lastDraggedWall == 0L || wall - lastDraggedWall > 2_500_000_000L) {
            orbitYaw += dt * (module instanceof SkyModule ? 9.0F : 14.0F);
        }

        if (bigTarget != null && (bigW != w || bigH != h)) {
            GlTarget.delete(bigTarget);
            bigTarget = null;
        }
        bigW = w;
        bigH = h;

        int tex = renderStageModule(module, true, w, h, dt, orbitYaw, orbitPitch);
        bigTexId = tex;
        bigTexW = w;
        bigTexH = h;
        return tex;
    }

    /**
     * Renders a compact live 3D card preview for the currently selected style of
     * Landing / Hit / Kill / Sky modules.
     */
    public static int renderCardLive(Module module, int width, int height) {
        if (module == null || !module.hasPreview()) {
            cardTexId = -1;
            return -1;
        }
        int w = Math.max(48, Math.min(512, width));
        int h = Math.max(48, Math.min(512, height));

        long wall = System.nanoTime();
        boolean switched = module != cardLastModule;
        if (switched) {
            cardLastModule = module;
            cardLastWall = 0L;
        }
        if (!switched && cardTarget != null && cardW == w && cardH == h
                && wall - cardLastWall < CARD_INTERVAL_NANOS) {
            cardTexId = cardTarget.texture;
            return cardTexId;
        }

        long now = ClientClock.nanos();
        float dt = cardLastWall == 0L ? 0.016F : Math.min(0.1F, (float) (now - cardLastClock) / 1.0E9F);
        cardLastWall = wall;
        cardLastClock = now;

        if (cardTarget != null && (cardW != w || cardH != h)) {
            GlTarget.delete(cardTarget);
            cardTarget = null;
        }
        cardW = w;
        cardH = h;

        float autoYaw = (float) ((System.currentTimeMillis() * 0.018D) % 360.0D);
        float pitch = module instanceof SkyModule ? -12.0F : 12.0F;
        cardTexId = renderStageModule(module, false, w, h, dt, autoYaw, pitch);
        return cardTexId;
    }

    public static int getStyleAtlasTexId() {
        return styleAtlasTexId;
    }

    public static boolean isStyleAtlasCellReady(Module module, int ordinal) {
        return styleAtlasTexId > 0
                && module == styleAtlasModule
                && ordinal >= 0 && ordinal < STYLE_ATLAS_MAX
                && styleAtlasReady[ordinal];
    }

    /**
     * Progressively renders every style of Landing / Hit / Kill / Dynamic Skies into a 6x4 FBO atlas
     * without mutating the user's selected config (uses ModeSetting.setQuietly + restores immediately).
     */
    public static <E extends Enum<E>> int renderStyleAtlas(Module module, ModeSetting<E> styleSetting,
                                                           E[] values, int cellW, int cellH) {
        if (module == null || styleSetting == null || values == null || values.length == 0 || !module.hasPreview()) {
            return -1;
        }
        int w = Math.max(48, Math.min(320, cellW));
        int h = Math.max(48, Math.min(320, cellH));
        int count = Math.min(values.length, STYLE_ATLAS_MAX);

        if (styleAtlas != null && (styleAtlasCellW != w || styleAtlasCellH != h)) {
            GlTarget.delete(styleAtlas);
            styleAtlas = null;
            styleAtlasTexId = -1;
            Arrays.fill(styleAtlasReady, false);
        }
        if (module != styleAtlasModule) {
            styleAtlasModule = module;
            Arrays.fill(styleAtlasReady, false);
            styleAtlasCursor = 0;
            styleAtlasLastWall = 0L;
            for (int i = 0; i < STYLE_ATLAS_MAX; i++) {
                styleAtlasPhase[i] = (i * 0.17F) % 1.0F;
            }
        }
        styleAtlasCellW = w;
        styleAtlasCellH = h;

        int pendingCount = 0;
        for (int i = 0; i < count; i++) {
            if (!styleAtlasReady[i]) {
                pendingCount++;
            }
        }

        long wall = System.nanoTime();
        if (pendingCount == 0 && styleAtlas != null && wall - styleAtlasLastWall < CARD_INTERVAL_NANOS) {
            styleAtlasTexId = styleAtlas.texture;
            return styleAtlasTexId;
        }
        float elapsedSec = styleAtlasLastWall == 0L ? 0.033F
                : Math.min(0.15F, (float) (wall - styleAtlasLastWall) / 1.0E9F);
        styleAtlasLastWall = wall;

        // Advance continuous animation phase for every card
        float loopSec = (module instanceof HitEffectModule) ? 0.95F
                : (module instanceof KillEffectsModule) ? 1.85F
                : (module instanceof LandingImpactModule) ? 1.95F : 12.0F;
        for (int i = 0; i < count; i++) {
            styleAtlasPhase[i] = (styleAtlasPhase[i] + elapsedSec / loopSec) % 1.0F;
        }

        // Fill initial cells fast (4/frame); once filled, continuously animate 4 cells/frame (8 for fast Sky)
        int budget = (module instanceof SkyModule) ? 8 : 4;
        E previous = styleSetting.get();

        beginGl();
        try {
            if (styleAtlas == null) {
                styleAtlas = GlTarget.create(w * STYLE_ATLAS_COLS, h * STYLE_ATLAS_ROWS, 32856, 6408, true, true);
                if (styleAtlas == null) {
                    styleAtlasTexId = -1;
                    return -1;
                }
            }
            styleAtlas.bind();

            int rendered = 0;
            for (int step = 0; step < count && rendered < budget; step++) {
                int i;
                if (pendingCount > 0) {
                    i = step;
                    if (styleAtlasReady[i]) {
                        continue;
                    }
                } else {
                    i = styleAtlasCursor % count;
                    styleAtlasCursor = (styleAtlasCursor + 1) % count;
                }

                int col = i % STYLE_ATLAS_COLS;
                int row = i / STYLE_ATLAS_COLS;
                GlStateManager.viewport(col * w, row * h, w, h);

                styleSetting.setQuietly(values[i]);
                float phase = styleAtlasPhase[i];
                if (module instanceof SkyModule) {
                    GlStateManager.clearColor(0.05F, 0.07F, 0.11F, 1.0F);
                    GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
                    GlStateManager.matrixMode(5889);
                    GlStateManager.loadIdentity();
                    perspective(62.0F, (float) w / (float) h, 0.05F, 100.0F);
                    GlStateManager.matrixMode(5888);
                    GlStateManager.loadIdentity();
                    module.renderPreviewBackdrop(0.033F, -25.0F + i * 18.0F + phase * 360.0F, -12.0F);
                } else {
                    module.restartPreview();
                    float targetTime;
                    if (module instanceof LandingImpactModule) {
                        // Cycle smoothly from jump takeoff through landing impact burst
                        targetTime = 0.25F + phase * 1.55F;
                    } else if (module instanceof HitEffectModule) {
                        // Cycle smoothly from hit flash through full expansion
                        targetTime = 0.06F + phase * 0.78F;
                    } else if (module instanceof KillEffectsModule) {
                        // Cycle smoothly from death trigger through full kill effect
                        targetTime = 0.12F + phase * 1.55F;
                    } else {
                        targetTime = 0.15F + phase * 0.85F;
                    }
                    int warmSteps = Math.max(2, Math.min(18, (int) Math.ceil(targetTime / 0.095F)));
                    float stepDt = targetTime / warmSteps;
                    float yaw = -26.0F + (float) Math.sin(phase * Math.PI * 2.0) * 14.0F;

                    GlStateManager.matrixMode(5889);
                    GlStateManager.loadIdentity();
                    perspective(FOV, (float) w / (float) h, 0.05F, 100.0F);
                    GlStateManager.matrixMode(5888);
                    GlStateManager.loadIdentity();
                    GlStateManager.translate(0.0F, 0.0F, -5.4F);
                    GlStateManager.rotate(13.0F, 1.0F, 0.0F, 0.0F);
                    GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
                    GlStateManager.translate((float) -module.getPreviewFocusX(), -1.08F, (float) -module.getPreviewFocusZ());
                    RenderState.begin();
                    try {
                        CAMERA.captureModelView();
                        Vfx.setCamera(CAMERA);
                    } finally {
                        RenderState.end();
                    }

                    for (int s = 0; s < warmSteps; s++) {
                        module.renderPreview(stepDt);
                    }

                    drawBackdrop();
                    GlStateManager.matrixMode(5889);
                    GlStateManager.loadIdentity();
                    perspective(FOV, (float) w / (float) h, 0.05F, 100.0F);
                    GlStateManager.matrixMode(5888);
                    GlStateManager.loadIdentity();
                    GlStateManager.translate(0.0F, 0.0F, -5.4F);
                    GlStateManager.rotate(13.0F, 1.0F, 0.0F, 0.0F);
                    GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
                    GlStateManager.translate((float) -module.getPreviewFocusX(), -1.08F, (float) -module.getPreviewFocusZ());

                    RenderState.begin();
                    try {
                        CAMERA.captureModelView();
                        Vfx.setCamera(CAMERA);
                        drawPlatform();
                        if (module.showsPreviewMannequin()) {
                            prepareBody();
                            drawMannequin(module.getPreviewModelOffsetY());
                        }
                    } finally {
                        RenderState.end();
                    }
                    module.renderPreview(0.016F);
                }

                styleAtlasReady[i] = true;
                rendered++;
            }

            styleAtlasTexId = styleAtlas.texture;
            return styleAtlasTexId;
        } catch (Throwable ignored) {
            return styleAtlasTexId;
        } finally {
            styleSetting.setQuietly(previous);
            if (!(module instanceof SkyModule)) {
                module.restartPreview();
            }
            endGl();
        }
    }

    /**
     * Renders a 3D mannequin + glowing aura halo preview atlas for every Glow preset.
     */
    public static int renderGlowAtlas(GlowModule module, int cellW, int cellH) {
        if (module == null) {
            return -1;
        }
        List<PresetSetting.Chip> presets = module.glowPresets();
        if (presets == null || presets.isEmpty()) {
            return -1;
        }
        int w = Math.max(48, Math.min(320, cellW));
        int h = Math.max(48, Math.min(320, cellH));
        int count = Math.min(presets.size(), STYLE_ATLAS_MAX);
        if (styleAtlas != null && (styleAtlasCellW != w || styleAtlasCellH != h)) {
            GlTarget.delete(styleAtlas);
            styleAtlas = null;
            styleAtlasTexId = -1;
            Arrays.fill(styleAtlasReady, false);
        }
        if (module != styleAtlasModule) {
            styleAtlasModule = module;
            Arrays.fill(styleAtlasReady, false);
        }
        styleAtlasCellW = w;
        styleAtlasCellH = h;

        long wall = System.nanoTime();
        boolean due = wall - cardLastWall >= CARD_INTERVAL_NANOS;
        boolean anyMissing = false;
        for (int i = 0; i < count; i++) {
            if (!styleAtlasReady[i]) {
                anyMissing = true;
                break;
            }
        }
        if (!due && !anyMissing && styleAtlas != null) {
            styleAtlasTexId = styleAtlas.texture;
            return styleAtlasTexId;
        }
        if (due) {
            cardLastWall = wall;
        }

        float time = (float) ((System.currentTimeMillis() % 60000L) / 1000.0D);
        beginGl();
        try {
            if (styleAtlas == null) {
                styleAtlas = GlTarget.create(w * STYLE_ATLAS_COLS, h * STYLE_ATLAS_ROWS, 32856, 6408, true, true);
                if (styleAtlas == null) {
                    return -1;
                }
            }
            styleAtlas.bind();
            prepareBody();

            for (int i = 0; i < count; i++) {
                PresetSetting.Chip chip = presets.get(i);
                int col = i % STYLE_ATLAS_COLS;
                int row = i / STYLE_ATLAS_COLS;
                GlStateManager.viewport(col * w, row * h, w, h);

                drawBackdrop();
                GlStateManager.matrixMode(5889);
                GlStateManager.loadIdentity();
                perspective(FOV, (float) w / (float) h, 0.05F, 100.0F);
                GlStateManager.matrixMode(5888);
                GlStateManager.loadIdentity();
                GlStateManager.translate(0.0F, 0.0F, -5.2F);
                GlStateManager.rotate(12.0F, 1.0F, 0.0F, 0.0F);
                GlStateManager.rotate(-22.0F + time * 18.0F + i * 15.0F, 0.0F, 1.0F, 0.0F);
                GlStateManager.translate(0.0F, -1.05F, 0.0F);

                RenderState.begin();
                try {
                    CAMERA.captureModelView();
                    Vfx.setCamera(CAMERA);
                    drawPlatform();
                    drawMannequin(0.0);

                    int colA = (chip.colorA & 0x00FFFFFF) | 0xCC000000;
                    int colB = (chip.colorB & 0x00FFFFFF) | 0x88000000;
                    RenderState.additive();
                    Vfx.sprite(Textures.RADIAL_FILL, 0.0, 1.05, 0.0, 1.45, 0.0F, (chip.colorA & 0x00FFFFFF) | 0x55000000);
                    Vfx.flatRing(Textures.LINE_CORE, 0.0, 0.06, 0.0, 0.92, 0.08, 48, colA);
                    Vfx.flatRing(Textures.LINE_CORE, 0.0, 0.95 + Math.sin(time * 2.2 + i) * 0.25, 0.0, 0.72, 0.05, 48, colB);
                    Vfx.flatRing(Textures.LINE_CORE, 0.0, 1.45 - Math.sin(time * 2.2 + i) * 0.25, 0.0, 0.56, 0.04, 48, colA);
                    Vfx.flush();
                } finally {
                    RenderState.end();
                }
                styleAtlasReady[i] = true;
            }
            styleAtlasTexId = styleAtlas.texture;
            return styleAtlasTexId;
        } catch (Throwable ignored) {
            return styleAtlasTexId;
        } finally {
            endGl();
        }
    }

    /**
     * Renders a 3D mannequin + swirling particle burst preview atlas for every Particles replacement.
     */
    public static int renderParticlesAtlas(ParticlesModule module, int cellW, int cellH) {
        if (module == null) {
            return -1;
        }
        ParticlesModule.Replacement[] values = ParticlesModule.Replacement.values();
        int w = Math.max(48, Math.min(320, cellW));
        int h = Math.max(48, Math.min(320, cellH));
        int count = Math.min(values.length, STYLE_ATLAS_MAX);
        if (styleAtlas != null && (styleAtlasCellW != w || styleAtlasCellH != h)) {
            GlTarget.delete(styleAtlas);
            styleAtlas = null;
            styleAtlasTexId = -1;
            Arrays.fill(styleAtlasReady, false);
        }
        if (module != styleAtlasModule) {
            styleAtlasModule = module;
            Arrays.fill(styleAtlasReady, false);
        }
        styleAtlasCellW = w;
        styleAtlasCellH = h;

        long wall = System.nanoTime();
        boolean due = wall - cardLastWall >= CARD_INTERVAL_NANOS;
        boolean anyMissing = false;
        for (int i = 0; i < count; i++) {
            if (!styleAtlasReady[i]) {
                anyMissing = true;
                break;
            }
        }
        if (!due && !anyMissing && styleAtlas != null) {
            styleAtlasTexId = styleAtlas.texture;
            return styleAtlasTexId;
        }
        if (due) {
            cardLastWall = wall;
        }

        float time = (float) ((System.currentTimeMillis() % 60000L) / 1000.0D);
        beginGl();
        try {
            if (styleAtlas == null) {
                styleAtlas = GlTarget.create(w * STYLE_ATLAS_COLS, h * STYLE_ATLAS_ROWS, 32856, 6408, true, true);
                if (styleAtlas == null) {
                    return -1;
                }
            }
            styleAtlas.bind();
            prepareBody();

            for (int i = 0; i < count; i++) {
                int col = i % STYLE_ATLAS_COLS;
                int row = i / STYLE_ATLAS_COLS;
                GlStateManager.viewport(col * w, row * h, w, h);

                drawBackdrop();
                GlStateManager.matrixMode(5889);
                GlStateManager.loadIdentity();
                perspective(FOV, (float) w / (float) h, 0.05F, 100.0F);
                GlStateManager.matrixMode(5888);
                GlStateManager.loadIdentity();
                GlStateManager.translate(0.0F, 0.0F, -5.2F);
                GlStateManager.rotate(12.0F, 1.0F, 0.0F, 0.0F);
                GlStateManager.rotate(-24.0F + time * 14.0F, 0.0F, 1.0F, 0.0F);
                GlStateManager.translate(0.0F, -1.05F, 0.0F);

                RenderState.begin();
                try {
                    CAMERA.captureModelView();
                    Vfx.setCamera(CAMERA);
                    drawPlatform();
                    drawMannequin(0.0);

                    if (values[i] != ParticlesModule.Replacement.NONE) {
                        int rgb = particlePreviewRgb(values[i]);
                        int bright = (rgb & 0x00FFFFFF) | 0xEE000000;
                        int soft = (rgb & 0x00FFFFFF) | 0x66000000;
                        RenderState.additive();
                        for (int k = 0; k < 16; k++) {
                            double ang = time * 1.8 + k * (Math.PI * 2.0 / 16.0) + i * 0.7;
                            double rad = 0.55 + 0.55 * Math.sin(k * 1.7 + time * 1.1);
                            double py = 0.25 + ((k * 0.13 + time * 0.45) % 1.65);
                            double px = Math.cos(ang) * rad;
                            double pz = Math.sin(ang) * rad;
                            double sz = 0.12 + 0.07 * Math.sin(k * 2.3 + time * 3.0);
                            Vfx.sprite(Textures.RADIAL_FILL, px, py, pz, sz * 1.8, 0.0F, soft);
                            Vfx.sprite(Textures.SPARK, px, py, pz, sz, (float) ang, bright);
                        }
                        Vfx.flush();
                    }
                } finally {
                    RenderState.end();
                }
                styleAtlasReady[i] = true;
            }
            styleAtlasTexId = styleAtlas.texture;
            return styleAtlasTexId;
        } catch (Throwable ignored) {
            return styleAtlasTexId;
        } finally {
            endGl();
        }
    }

    private static int particlePreviewRgb(ParticlesModule.Replacement r) {
        switch (r) {
            case HEARTS: return 0xFF4D6D;
            case FLAMES: return 0xFF8C24;
            case REDSTONE: return 0xEF4444;
            case NOTES: return 0x38BDF8;
            case HAPPY_VILLAGER: return 0x4ADE80;
            case ANGRY_VILLAGER: return 0xF97316;
            case WITCH_MAGIC: return 0xC084FC;
            case SPELL: return 0x60A5FA;
            case LAVA: return 0xFB923C;
            case SNOWBALL: return 0xE2E8F0;
            case CLOUD: return 0xCBD5E1;
            case FIREWORK_SPARK: return 0xFDE047;
            case PORTAL: return 0xA855F7;
            default: return 0x94A3B8;
        }
    }

    /**
     * Renders a crisp 3D player mannequin (with live skin + equipped cape) for GuiWardrobe.
     */
    public static int renderWardrobeSkin(int width, int height, float yaw, float pitch,
                                         boolean slim, boolean walk,
                                         net.minecraft.util.ResourceLocation capeLoc) {
        int w = Math.max(128, Math.min(1024, width));
        int h = Math.max(128, Math.min(1024, height));
        if (wardrobeTarget != null && (wardrobeW != w || wardrobeH != h)) {
            GlTarget.delete(wardrobeTarget);
            wardrobeTarget = null;
        }
        wardrobeW = w;
        wardrobeH = h;

        beginGl();
        try {
            if (wardrobeTarget == null) {
                wardrobeTarget = GlTarget.create(w, h, 32856, 6408, true, true);
                if (wardrobeTarget == null) {
                    wardrobeTexId = -1;
                    return -1;
                }
            }
            wardrobeTarget.bind();
            GlStateManager.viewport(0, 0, w, h);

            drawBackdrop();
            GlStateManager.matrixMode(5889);
            GlStateManager.loadIdentity();
            perspective(30.0F, (float) w / (float) h, 0.05F, 100.0F);
            GlStateManager.matrixMode(5888);
            GlStateManager.loadIdentity();
            GlStateManager.translate(0.0F, 0.0F, -4.65F);
            GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
            GlStateManager.translate(0.0F, -0.98F, 0.0F);

            mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Cosmetic activeMorph =
                    mix.client.mixui.management.wardrobe.WardrobeMorphRenderer.getEquippedMorph();

            RenderState.begin();
            try {
                CAMERA.captureModelView();
                Vfx.setCamera(CAMERA);
                drawPlatform();

                if (activeMorph == null) {
                    prepareBody();
                    BODY.slim = slim;
                    BODY.cape = capeLoc;
                    float t = (float) ((System.currentTimeMillis() % 60000L) / 1000.0D);
                    BODY.pose.mannequin(t * 20.0F, slim, 0.0);
                    BODY.pose.x = 0.0;
                    BODY.pose.z = 0.0;
                    BODY.pose.bodyYaw = 0.0F;
                    if (walk) {
                        BODY.pose.limbSwing = t * 6.2F;
                        BODY.pose.limbSwingAmount = 0.62F;
                    } else {
                        BODY.pose.limbSwing = 0.0F;
                        BODY.pose.limbSwingAmount = 0.0F;
                    }
                    BODY.pose.sneaking = false;
                    BodyProxy.rest(BODY, PARTS);
                    LOOK.reset();
                    LOOK.lightmap = false;
                    LOOK.cape = (capeLoc != null);
                    GlStateManager.enableDepth();
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GlStateManager.depthMask(true);
                    GL11.glDepthMask(true);
                    BodyProxy.draw(BODY, PARTS, LOOK, 0.0, 0.0, 0.0);
                    Vfx.flush();
                }
            } finally {
                RenderState.end();
            }
            float cosmeticTime = (float) ((System.currentTimeMillis() % 60000L) / 1000.0D);
            if (activeMorph != null) {
                mix.client.mixui.management.wardrobe.WardrobeMorphRenderer.renderMorphModel(activeMorph, cosmeticTime, walk, false);
            } else {
                mix.client.mixui.management.wardrobe.WardrobeCosmeticRenderer.renderOnMannequin(cosmeticTime, walk);
            }
            wardrobeTexId = wardrobeTarget.texture;
            return wardrobeTexId;
        } catch (Throwable ignored) {
            return wardrobeTexId;
        } finally {
            endGl();
        }
    }

    /**
     * Progressively renders a real 3D preview thumbnail for every Wardrobe Cosmetic into a
     * cached 12x10 FBO atlas (128x128 per cell). Renders up to 10 uncached items per frame
     * and costs 0 GPU work once all items are cached.
     */
    public static int renderWardrobeCardAtlas() {
        mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Cosmetic[] all =
                mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Cosmetic.values();
        int count = Math.min(all.length, WARDROBE_ATLAS_MAX);

        int pending = 0;
        for (int i = 0; i < count; i++) {
            if (!wardrobeCardReady[i]) {
                pending++;
            }
        }
        if (pending == 0 && wardrobeCardAtlas != null) {
            wardrobeCardAtlasTexId = wardrobeCardAtlas.texture;
            return wardrobeCardAtlasTexId;
        }

        beginGl();
        try {
            if (wardrobeCardAtlas == null) {
                wardrobeCardAtlas = GlTarget.create(
                        WARDROBE_ATLAS_COLS * WARDROBE_ATLAS_CELL,
                        WARDROBE_ATLAS_ROWS * WARDROBE_ATLAS_CELL,
                        32856, 6408, true, true);
                if (wardrobeCardAtlas == null) {
                    wardrobeCardAtlasTexId = -1;
                    return -1;
                }
            }
            wardrobeCardAtlas.bind();
            int rendered = 0;
            for (int i = 0; i < count && rendered < 16; i++) {
                if (wardrobeCardReady[i]) {
                    continue;
                }
                int col = i % WARDROBE_ATLAS_COLS;
                int row = i / WARDROBE_ATLAS_COLS;
                int vx = col * WARDROBE_ATLAS_CELL;
                int vy = row * WARDROBE_ATLAS_CELL;
                GlStateManager.viewport(vx, vy, WARDROBE_ATLAS_CELL, WARDROBE_ATLAS_CELL);

                GL11.glEnable(GL11.GL_SCISSOR_TEST);
                GL11.glScissor(vx, vy, WARDROBE_ATLAS_CELL, WARDROBE_ATLAS_CELL);
                GlStateManager.depthMask(true);
                GL11.glDepthMask(true);
                GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
                drawBackdrop();

                GlStateManager.matrixMode(5889);
                GlStateManager.loadIdentity();
                perspective(32.0F, 1.0F, 0.05F, 50.0F);
                GlStateManager.matrixMode(5888);
                GlStateManager.loadIdentity();
                GlStateManager.translate(0.0F, -0.05F, -3.15F);
                GlStateManager.rotate(18.0F, 1.0F, 0.0F, 0.0F);
                GlStateManager.rotate(-28.0F, 0.0F, 1.0F, 0.0F);

                mix.client.mixui.management.wardrobe.WardrobeCosmeticRenderer.renderSinglePreview(all[i], 0.35F);
                GL11.glDisable(GL11.GL_SCISSOR_TEST);

                wardrobeCardReady[i] = true;
                rendered++;
            }
            wardrobeCardAtlasTexId = wardrobeCardAtlas.texture;
            return wardrobeCardAtlasTexId;
        } catch (Throwable ignored) {
            return wardrobeCardAtlasTexId;
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            endGl();
        }
    }

    public static boolean isWardrobeCardReady(int ordinal) {
        return wardrobeCardAtlasTexId > 0
                && ordinal >= 0 && ordinal < WARDROBE_ATLAS_MAX
                && wardrobeCardReady[ordinal];
    }

    public static boolean drawWardrobeCardThumb(NanoVGManager nvg, int ordinal,
                                                float x, float y, float w, float h, float radius) {
        if (!isWardrobeCardReady(ordinal)) {
            return false;
        }
        return drawAtlasCell(nvg, wardrobeCardAtlasTexId,
                WARDROBE_ATLAS_COLS, WARDROBE_ATLAS_ROWS, ordinal,
                WARDROBE_ATLAS_CELL, WARDROBE_ATLAS_CELL, x, y, w, h, radius);
    }

    /**
     * Renders crisp cached 256x256 3D previews for all custom Blockbench Swords in the Weapons tab.
     */
    public static void renderCustomWeaponCards() {
        mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.CustomWeapon[] all =
                mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.CustomWeapon.values();
        boolean anyMissing = false;
        for (int i = 0; i < all.length && i < customWeaponTargets.length; i++) {
            if (customWeaponTargets[i] == null || customWeaponTexIds[i] <= 0) {
                anyMissing = true;
                break;
            }
        }
        if (!anyMissing) {
            return;
        }
        beginGl();
        try {
            for (int i = 0; i < all.length && i < customWeaponTargets.length; i++) {
                if (customWeaponTargets[i] != null && customWeaponTexIds[i] > 0) {
                    continue;
                }
                GlTarget tgt = GlTarget.create(256, 256, 32856, 6408, true, true);
                if (tgt == null) {
                    continue;
                }
                customWeaponTargets[i] = tgt;
                tgt.bind();
                GlStateManager.viewport(0, 0, 256, 256);
                GlStateManager.depthMask(true);
                GL11.glDepthMask(true);
                GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
                drawBackdrop();

                GlStateManager.matrixMode(5889);
                GlStateManager.loadIdentity();
                perspective(34.0F, 1.0F, 0.05F, 50.0F);
                GlStateManager.matrixMode(5888);
                GlStateManager.loadIdentity();
                GlStateManager.translate(0.0F, 0.0F, -3.1F);
                GlStateManager.rotate(10.0F, 1.0F, 0.0F, 0.0F);

                mix.client.mixui.management.wardrobe.WardrobeCosmeticRenderer.renderCustomWeapon(all[i], false, true);
                customWeaponTexIds[i] = tgt.texture;
            }
        } catch (Throwable ignored) {
        } finally {
            endGl();
        }
    }

    public static boolean drawCustomWeaponCard(NanoVGManager nvg, int weaponOrdinal,
                                               float x, float y, float w, float h, float radius) {
        if (weaponOrdinal < 0 || weaponOrdinal >= customWeaponTexIds.length || customWeaponTexIds[weaponOrdinal] <= 0) {
            return false;
        }
        return drawTexture(nvg, customWeaponTexIds[weaponOrdinal], 256, 256, x, y, w, h, radius);
    }

    private static int renderStageModule(Module module, boolean isBig, int w, int h,
                                         float dt, float yaw, float pitch) {
        beginGl();
        try {
            GlTarget target = isBig ? bigTarget : cardTarget;
            if (target == null) {
                target = GlTarget.create(w, h, 32856, 6408, true, true);
                if (isBig) {
                    bigTarget = target;
                } else {
                    cardTarget = target;
                }
            }
            if (target == null) {
                return -1;
            }

            target.bind();
            GlStateManager.viewport(0, 0, w, h);

            if (module instanceof SkyModule) {
                GlStateManager.clearColor(0.05F, 0.07F, 0.11F, 1.0F);
                GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
                GlStateManager.matrixMode(5889);
                GlStateManager.loadIdentity();
                perspective(62.0F, (float) w / (float) h, 0.05F, 100.0F);
                GlStateManager.matrixMode(5888);
                GlStateManager.loadIdentity();
                module.renderPreviewBackdrop(dt, yaw, pitch);
                return target.texture;
            }

            drawBackdrop();
            GlStateManager.matrixMode(5889);
            GlStateManager.loadIdentity();
            perspective(FOV, (float) w / (float) h, 0.05F, 100.0F);
            GlStateManager.matrixMode(5888);
            GlStateManager.loadIdentity();

            float distance = isBig ? 5.2F : 5.6F;
            GlStateManager.translate(0.0F, 0.0F, -distance);
            GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
            GlStateManager.translate(
                    (float) -module.getPreviewFocusX(),
                    -1.08F,
                    (float) -module.getPreviewFocusZ());

            RenderState.begin();
            try {
                CAMERA.captureModelView();
                Vfx.setCamera(CAMERA);
                drawPlatform();
                if (module.showsPreviewMannequin()) {
                    prepareBody();
                    drawMannequin(module.getPreviewModelOffsetY());
                }
            } finally {
                RenderState.end();
            }

            module.renderPreview(dt);
            return target.texture;
        } catch (Throwable ignored) {
            return -1;
        } finally {
            endGl();
        }
    }

    /**
     * Draws a full OpenGL FBO texture into NanoVG clipped to a rounded rectangle.
     */
    public static boolean drawTexture(NanoVGManager nvg, int glTex, int texW, int texH,
                                      float x, float y, float w, float h, float radius) {
        if (glTex <= 0 || texW <= 0 || texH <= 0) {
            return false;
        }
        long ctx = nvg.getContext();
        int nvgImg = getOrCreateNvgImage(ctx, glTex, texW, texH);
        if (nvgImg <= 0) {
            return false;
        }
        NanoVG.nvgImagePattern(ctx, x, y, w, h, 0.0F, nvgImg, 1.0F, PAINT);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRoundedRect(ctx, x, y, w, h, radius);
        NanoVG.nvgFillPaint(ctx, PAINT);
        NanoVG.nvgFill(ctx);
        return true;
    }

    /**
     * Draws one cell from a Furiah FBO preview atlas (Trails 6x4, Ambience 4x4, TargetAura 5x4)
     * into NanoVG clipped to a rounded rectangle.
     */
    public static boolean drawAtlasCell(NanoVGManager nvg, int glTex, int cols, int rows,
                                        int cell, int cellW, int cellH,
                                        float x, float y, float w, float h, float radius) {
        if (glTex <= 0 || cell < 0 || cols <= 0 || rows <= 0 || cellW <= 0 || cellH <= 0) {
            return false;
        }
        long ctx = nvg.getContext();
        int atlasW = cols * cellW;
        int atlasH = rows * cellH;
        int nvgImg = getOrCreateNvgImage(ctx, glTex, atlasW, atlasH);
        if (nvgImg <= 0) {
            return false;
        }
        int col = cell % cols;
        // OpenGL FBO row 0 is at the bottom; with NVG_IMAGE_FLIPY row 0 maps to bottom in NanoVG too.
        int rowFromTop = (rows - 1) - (cell / cols);
        float imgW = w * cols;
        float imgH = h * rows;
        float ox = x - col * w;
        float oy = y - rowFromTop * h;

        NanoVG.nvgImagePattern(ctx, ox, oy, imgW, imgH, 0.0F, nvgImg, 1.0F, PAINT);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRoundedRect(ctx, x, y, w, h, radius);
        NanoVG.nvgFillPaint(ctx, PAINT);
        NanoVG.nvgFill(ctx);
        return true;
    }

    private static int getOrCreateNvgImage(long ctx, int glTex, int texW, int texH) {
        long key = (((long) glTex) << 32) ^ ((((long) texW) & 0xFFFFL) << 16) ^ (texH & 0xFFFFL);
        Integer cached = NVG_IMAGE_CACHE.get(key);
        if (cached != null && cached.intValue() > 0) {
            return cached.intValue();
        }
        // Evict stale entries for same glTex with different dimensions
        if (NVG_IMAGE_CACHE.size() > 24) {
            Iterator<Map.Entry<Long, Integer>> it = NVG_IMAGE_CACHE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Long, Integer> e = it.next();
                NanoVG.nvgDeleteImage(ctx, e.getValue().intValue());
                it.remove();
            }
        }
        int handle = NanoVGGL2.nvglCreateImageFromHandle(ctx, glTex, texW, texH,
                NanoVG.NVG_IMAGE_FLIPY | NanoVGGL2.NVG_IMAGE_NODELETE);
        if (handle > 0) {
            NVG_IMAGE_CACHE.put(key, handle);
        }
        return handle;
    }

    private static void prepareBody() {
        Minecraft mc = Minecraft.getMinecraft();
        UUID id = mc.thePlayer != null ? mc.thePlayer.getUniqueID() : mc.getSession().getProfile().getId();
        BODY.skin = SkinHooks.ownSkin();
        BODY.slim = SkinHooks.ownSlim();
        BODY.cape = null;
        for (int i = 0; i < 4; i++) {
            BODY.armor[i] = null;
        }
        BODY.held = null;
        BODY.entity = null;
        BODY.name = mc.getSession().getUsername();
        BODY.id = id;
        BODY.entityId = -6;
        BODY.vx = 0.0;
        BODY.vy = 0.0;
        BODY.vz = 0.0;
        BODY.light = 15728880;
        BODY.valid = true;
    }

    private static void drawMannequin(double offsetY) {
        float ageTicks = (float) ((System.currentTimeMillis() % 60000L) / 50.0D);
        BODY.pose.mannequin(ageTicks, BODY.slim, offsetY);
        BODY.pose.x = 0.0;
        BODY.pose.z = 0.0;
        BODY.pose.bodyYaw = 0.0F;
        BODY.pose.limbSwing = 0.0F;
        BODY.pose.limbSwingAmount = 0.0F;
        BODY.pose.sneaking = false;
        BodyProxy.rest(BODY, PARTS);
        LOOK.reset();
        LOOK.lightmap = false;
        LOOK.cape = false;
        BodyProxy.draw(BODY, PARTS, LOOK, 0.0, 0.0, 0.0);
        Vfx.flush();
    }

    private static void drawPlatform() {
        RenderState.translucent(true);
        Vfx.flatSprite(Textures.RADIAL_FILL, 0.0, 0.001, 0.0, 1.35, 0.0, -1339675848);
        Vfx.flatRing(Textures.LINE_CORE, 0.0, 0.002, 0.0, 1.32, 0.03, 64, 1614430546);
        Vfx.flush();
        RenderState.additive();
    }

    private static void drawBackdrop() {
        GlStateManager.matrixMode(5889);
        GlStateManager.loadIdentity();
        GlStateManager.matrixMode(5888);
        GlStateManager.loadIdentity();
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableTexture2D();
        GlStateManager.enableDepth();
        GlStateManager.depthFunc(519);
        GlStateManager.depthMask(true);
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.shadeModel(7425);
        Vfx.resetTextureBinding();
        Vfx.quad(-1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, -1.0, 1.0, -1.0, -1.0, 1.0,
                STAGE_TOP, STAGE_TOP, STAGE_HORIZON, STAGE_HORIZON);
        Vfx.flush();
        GlStateManager.depthFunc(515);
    }

    private static void beginGl() {
        GlStateManager.matrixMode(5889);
        GlStateManager.pushMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.pushMatrix();
        SAVE.save();
        GL20.glUseProgram(0);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        Textures.ensureLoaded();
    }

    private static void endGl() {
        SAVE.restore();
        GlStateManager.matrixMode(5889);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.popMatrix();
    }

    private static void perspective(float fov, float aspect, float near, float far) {
        float f = (float) (1.0 / Math.tan(Math.toRadians(fov * 0.5)));
        ((Buffer) MATRIX).clear();
        MATRIX.put(f / aspect).put(0.0F).put(0.0F).put(0.0F);
        MATRIX.put(0.0F).put(f).put(0.0F).put(0.0F);
        MATRIX.put(0.0F).put(0.0F).put((far + near) / (near - far)).put(-1.0F);
        MATRIX.put(0.0F).put(0.0F).put(2.0F * far * near / (near - far)).put(0.0F);
        ((Buffer) MATRIX).flip();
        GL11.glMultMatrix(MATRIX);
    }
}
