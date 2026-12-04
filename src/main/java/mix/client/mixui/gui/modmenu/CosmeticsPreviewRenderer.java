package mix.client.mixui.gui.modmenu;

import java.awt.Color;

import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;

import mix.client.mixui.management.nanovg.NanoVGManager;

public final class CosmeticsPreviewRenderer {

    public enum PreviewKind {
        TRAIL_RIBBON, TRAIL_COMET, TRAIL_FOOTPRINTS, TRAIL_AFTERIMAGE,
        TRAIL_EMBERS, TRAIL_SMOKE, TRAIL_LIGHT_WALL, TRAIL_HELIX,
        TRAIL_LIGHTNING, TRAIL_STARDUST, TRAIL_SPEED_LINES, TRAIL_ICONS,
        TRAIL_ROSE_PATH, TRAIL_BRUSHSTROKE, TRAIL_PAPER_TRAIL,
        TRAIL_STAINED_GLASS, TRAIL_DATAMOSH, TRAIL_MERCURY, TRAIL_WRAITH,
        TRAIL_COGS, TRAIL_CARD_TRAIL, TRAIL_DOODLE_LINE,
        TRAIL_GILDED_CHAIN, TRAIL_CARTOON_DUST,
        LANDING_JUMP_CIRCLES, LANDING_NEURAL_NET, LANDING_XRAY_SCAN,
        LANDING_HEX_PULSE, LANDING_WARP_DOME, LANDING_DUST_RING,
        LANDING_ENERGY_FISSURES, LANDING_SEAL_STAMP, LANDING_LIGHT_PILLAR,
        LANDING_FEATHER_FALL, LANDING_LIQUID_RIPPLE, LANDING_SPARKLE_BURST,
        LANDING_BRAMBLE_BLOOM, LANDING_INK_BLOT, LANDING_POP_UP,
        LANDING_CATHEDRAL_LIGHT, LANDING_BAD_SECTOR, LANDING_CHROME_SPLASH,
        LANDING_SHADOW_POOL, LANDING_CLOCKFACE, LANDING_CARD_SPREAD,
        LANDING_SKETCH_RINGS, LANDING_CHAIN_SLAM, LANDING_THUD,
        AMBIENCE_WIND, AMBIENCE_COMET_SPARKS, AMBIENCE_SNOWFALL,
        AMBIENCE_WIRE_CRYSTALS, AMBIENCE_CIRCUIT_LINES, AMBIENCE_FIREFLIES,
        AMBIENCE_EMBERS, AMBIENCE_BOKEH, AMBIENCE_PETALS,
        AMBIENCE_PLEXUS, AMBIENCE_GROUND_MIST, AMBIENCE_AURORA,
        PARTICLE_NONE, PARTICLE_HEART, PARTICLE_FLAME, PARTICLE_REDSTONE,
        PARTICLE_NOTE, PARTICLE_VILLAGER_HAPPY, PARTICLE_VILLAGER_ANGRY,
        PARTICLE_WITCH_MAGIC, PARTICLE_SPELL, PARTICLE_LAVA,
        PARTICLE_SNOWBALL, PARTICLE_CLOUD, PARTICLE_FIREWORK,
        PARTICLE_PORTAL,
        KILL_RAGDOLL, KILL_DECAPITATION, KILL_BEAM, KILL_SHOCKWAVE,
        KILL_DISINTEGRATE, KILL_SLICE, KILL_SHATTER, KILL_SOUL_ASCEND,
        KILL_BLACK_HOLE, KILL_DEREZZ, KILL_FIREWORK, KILL_TOMBSTONE,
        KILL_OVERGROWTH, KILL_INK_WASH, KILL_FOLD_AWAY, KILL_SANCTIFY,
        KILL_SIGNAL_LOST, KILL_MELTDOWN, KILL_CONSUMED, KILL_WIND_DOWN,
        KILL_FATE_CARD, KILL_ERASED, KILL_CHAINED, KILL_KNOCKOUT,
        HIT_VORTEX, HIT_BLOCK_BURST, HIT_WARP_BUBBLE, HIT_CRESCENT_SLASH,
        HIT_SHOCKWAVE_CONE, HIT_SPARK_SPRAY, HIT_GLASS_SHATTER, HIT_HEX_SHIELD,
        HIT_ARC_LIGHTNING, HIT_ICON_BURST, HIT_SOUL_KNOCK, HIT_PIERCE,
        HIT_THORN_LASH, HIT_INK_SLASH, HIT_PAPER_BURST, HIT_MOSAIC,
        HIT_CORRUPT, HIT_QUICKSILVER, HIT_SHADOW_BURST, HIT_GEAR_BURST,
        HIT_CARD_FLURRY, HIT_SCRIBBLE, HIT_SHACKLE, HIT_POW,
        TARGET_AURA, GLOW_EDGE,
        WEAPON_VANILLA, WEAPON_KNIFE, WEAPON_SWORD, WEAPON_POLEARM,
        WEAPON_HAMMER, WEAPON_BOW, WEAPON_MODERN, WEAPON_MAGIC, WEAPON_IMPORTED,
        DYNAMIC_SKY
    }

    private static final NVGColor color = NVGColor.create();
    private static final NVGColor color2 = NVGColor.create();
    private static final NVGPaint paint = NVGPaint.create();
    private static final Color DARK = new Color(14, 19, 28);
    private static final Color INK = new Color(10, 13, 20);
    private static final Color WHITE = new Color(242, 246, 255);

    private CosmeticsPreviewRenderer() {
    }

    public static void draw(NanoVGManager nvg, PreviewKind kind, Color tint,
                            float x, float y, float width, float height,
                            double time, boolean selected) {
        long ctx = nvg.getContext();
        NanoVG.nvgSave(ctx);
        NanoVG.nvgIntersectScissor(ctx, x, y, width, height);
        background(ctx, x, y, width, height, tint, time);
        if (kind.name().startsWith("TRAIL_")) {
            trail(ctx, kind, tint, x, y, width, height, time);
        } else if (kind.name().startsWith("LANDING_")) {
            landing(ctx, kind, tint, x, y, width, height, time);
        } else if (kind.name().startsWith("AMBIENCE_")) {
            ambience(ctx, kind, tint, x, y, width, height, time);
        } else if (kind.name().startsWith("PARTICLE_")) {
            particle(ctx, kind, tint, x, y, width, height, time);
        } else if (kind.name().startsWith("KILL_")) {
            kill(ctx, kind, tint, x, y, width, height, time);
        } else if (kind == PreviewKind.TARGET_AURA) {
            targetAura(ctx, tint, x, y, width, height, time);
        } else if (kind == PreviewKind.GLOW_EDGE) {
            glow(ctx, tint, x, y, width, height, time);
        } else if (kind.name().startsWith("WEAPON_")) {
            weapon(ctx, kind, tint, x, y, width, height, time);
        } else if (kind == PreviewKind.DYNAMIC_SKY) {
            dynamicSky(ctx, tint, x, y, width, height, time);
        } else {
            hit(ctx, kind, tint, x, y, width, height, time);
        }
        vignette(ctx, x, y, width, height);
        if (selected) {
            setColor(color, tint, 0.85F);
            NanoVG.nvgStrokeColor(ctx, color);
            NanoVG.nvgStrokeWidth(ctx, 1.4F);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgRoundedRect(ctx, x + 2F, y + 2F, width - 4F, height - 4F, 9F);
            NanoVG.nvgStroke(ctx);
        }
        NanoVG.nvgRestore(ctx);
    }

    private static void background(long ctx, float x, float y, float w, float h,
                                   Color tint, double time) {
        setColor(color, blend(DARK, tint, 0.16F), 1F);
        setColor(color2, blend(INK, tint, 0.06F), 1F);
        NanoVG.nvgFillPaint(ctx, NanoVG.nvgLinearGradient(ctx, x, y, x + w, y + h, color, color2, paint));
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRect(ctx, x, y, w, h);
        NanoVG.nvgFill(ctx);

        float cx = x + w * 0.5F;
        float cy = y + h * 0.52F;
        setColor(color, tint, 0.08F);
        setColor(color2, tint, 0F);
        NanoVG.nvgFillPaint(ctx, NanoVG.nvgRadialGradient(ctx, cx, cy, 1F, w * 0.65F, color, color2, paint));
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRect(ctx, x, y, w, h);
        NanoVG.nvgFill(ctx);
        perspectiveGrid(ctx, x, y, w, h, tint);

        for (int i = 0; i < 18; i++) {
            float px = x + hash(i * 7.31F) * w;
            float py = y + hash(i * 11.17F + 4F) * h;
            float pulse = 0.25F + 0.35F * (float) Math.sin(time * 1.2F + i);
            setColor(color, new Color(150, 170, 200), pulse);
            NanoVG.nvgFillColor(ctx, color);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgCircle(ctx, px, py, 0.55F + hash(i) * 0.55F);
            NanoVG.nvgFill(ctx);
        }
    }

    private static void perspectiveGrid(long ctx, float x, float y, float w, float h, Color tint) {
        float horizon = y + h * 0.68F;
        float cx = x + w * 0.5F;
        setColor(color, tint, 0.075F);
        NanoVG.nvgStrokeColor(ctx, color);
        NanoVG.nvgStrokeWidth(ctx, 0.6F);
        for (int i = -5; i <= 5; i++) {
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgMoveTo(ctx, cx + i * w * 0.035F, horizon);
            NanoVG.nvgLineTo(ctx, cx + i * w * 0.16F, y + h);
            NanoVG.nvgStroke(ctx);
        }
        for (int i = 1; i <= 5; i++) {
            float p = i / 5.0F;
            float gy = horizon + p * p * (y + h - horizon);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgMoveTo(ctx, x, gy);
            NanoVG.nvgLineTo(ctx, x + w, gy);
            NanoVG.nvgStroke(ctx);
        }
    }

    private static void trail(long ctx, PreviewKind kind, Color tint,
                              float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float ground = y + h * 0.73F;
        NanoVG.nvgLineCap(ctx, NanoVG.NVG_ROUND);
        NanoVG.nvgLineJoin(ctx, NanoVG.NVG_ROUND);

        glowLine(ctx, x + w * 0.14F, ground + 3F, x + w * 0.86F, ground + 3F,
                blend(tint, Color.BLACK, 0.65F), w * 0.62F, 0.18F);
        groundShadow(ctx, cx, ground + 3F, w * 0.18F, 0.25F);
        humanoid3D(ctx, cx, ground, 0.42F, blend(tint, INK, 0.3F), time, 0F, false);

        switch (kind) {
            case TRAIL_COMET: {
                float head = x + w * (0.22F + 0.56F * phase(time, 1.7D));
                glowCircle(ctx, head, y + h * 0.46F, 7F, tint, 0.95F);
                for (int i = 0; i < 16; i++) {
                    float p = (phase(time + i * 0.035D, 1.7D));
                    float px = x + w * (0.16F + p * 0.72F);
                    float py = y + h * 0.46F + (float) Math.sin(p * Math.PI * 2D + time) * 8F;
                    glowCircle(ctx, px, py, 1F + (1F - p) * 4F, tint, (1F - p) * 0.75F);
                }
                break;
            }
            case TRAIL_FOOTPRINTS: {
                for (int i = 0; i < 7; i++) {
                    float px = x + w * (0.16F + i * 0.105F);
                    float py = ground - (i % 2) * 7F;
                    NanoVG.nvgSave(ctx);
                    NanoVG.nvgTranslate(ctx, px, py);
                    NanoVG.nvgRotate(ctx, -0.22F + i * 0.06F);
                    glowCircle(ctx, 0F, -2F, 2.7F, tint, 0.75F);
                    glowCircle(ctx, 0F, 3.5F, 3.3F, tint, 0.75F);
                    NanoVG.nvgRestore(ctx);
                }
                break;
            }
            case TRAIL_AFTERIMAGE: {
                for (int i = 5; i >= 0; i--) {
                    float px = x + w * (0.25F + i * 0.075F);
                    float alpha = 0.1F + (5 - i) * 0.075F;
                    ghostBody(ctx, px, y + h * 0.35F, 0.72F, tint, alpha);
                }
                break;
            }
            case TRAIL_EMBERS:
            case TRAIL_SMOKE:
            case TRAIL_CARTOON_DUST:
            case TRAIL_ICONS: {
                for (int i = 0; i < 26; i++) {
                    float life = phase(time * (kind == PreviewKind.TRAIL_EMBERS ? 0.85D : 0.48D) + hash(i), 1D);
                    float px = x + w * (0.18F + hash(i + 3F) * 0.66F);
                    float py = ground - life * h * 0.62F + (float) Math.sin(time + i) * 4F;
                    float alpha = (1F - life) * 0.9F;
                    if (kind == PreviewKind.TRAIL_SMOKE || kind == PreviewKind.TRAIL_CARTOON_DUST) {
                        glowCircle(ctx, px, py, 2F + life * 10F, blend(tint, WHITE, life * 0.35F), alpha * 0.3F);
                    } else if (kind == PreviewKind.TRAIL_ICONS) {
                        star(ctx, px, py, 2.5F + life * 2F, tint, alpha, time + i);
                    } else {
                        glowCircle(ctx, px, py, 1.2F + (1F - life) * 2F, tint, alpha);
                    }
                }
                break;
            }
            case TRAIL_LIGHT_WALL:
            case TRAIL_STAINED_GLASS: {
                for (int i = 0; i < 10; i++) {
                    float bx = x + w * (0.17F + i * 0.07F);
                    float bh = h * (0.18F + 0.32F * hash(i));
                    setColor(color, tint, 0.18F);
                    setColor(color2, tint, 0.05F);
                    gradientRect(ctx, bx, ground - bh, w * 0.045F, bh, color, color2);
                    glowLine(ctx, bx, ground, bx, ground - bh, tint, 1.1F, 0.6F);
                    if (kind == PreviewKind.TRAIL_STAINED_GLASS) {
                        glowLine(ctx, bx + w * 0.045F, ground, bx + w * 0.045F, ground - bh, tint, 0.8F, 0.5F);
                    }
                }
                break;
            }
            case TRAIL_HELIX: {
                for (int strand = 0; strand < 2; strand++) {
                    NanoVG.nvgBeginPath(ctx);
                    for (int i = 0; i <= 42; i++) {
                        float p = i / 42F;
                        float px = x + w * (0.16F + p * 0.68F);
                        float py = y + h * 0.43F + (float) Math.sin(p * Math.PI * 5D + time * 2.4D + strand * Math.PI) * h * 0.2F;
                        if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
                    }
                    glowPath(ctx, tint, 1.6F, 0.7F);
                }
                break;
            }
            case TRAIL_LIGHTNING: {
                lightning(ctx, x + w * 0.14F, ground, x + w * 0.86F, y + h * 0.22F, tint, time, 9);
                lightning(ctx, x + w * 0.2F, ground + 3F, x + w * 0.8F, y + h * 0.36F, tint, time + 0.7D, 7);
                break;
            }
            case TRAIL_STARDUST: {
                for (int layer = 0; layer < 3; layer++) {
                    NanoVG.nvgBeginPath(ctx);
                    for (int i = 0; i <= 45; i++) {
                        float p = i / 45F;
                        float px = x + w * (0.14F + p * 0.72F);
                        float py = y + h * (0.48F + layer * 0.06F)
                                + (float) Math.sin(p * 11D + time * 1.5D + layer) * h * 0.13F;
                        if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
                    }
                    glowPath(ctx, blend(tint, new Color(layer == 0 ? 255 : 140, layer == 1 ? 130 : 180, 255), 0.4F), 1.2F + layer * 0.4F, 0.45F);
                }
                for (int i = 0; i < 22; i++) star(ctx, x + hash(i + 8F) * w + x * 0F,
                        y + hash(i + 21F) * h, 1.5F + hash(i) * 2.2F, WHITE,
                        0.4F + (float) Math.sin(time * 3D + i) * 0.25F, time + i);
                break;
            }
            case TRAIL_SPEED_LINES: {
                for (int i = 0; i < 18; i++) {
                    float py = y + h * (0.2F + hash(i) * 0.62F);
                    float p = phase(time * 0.9D + hash(i + 4F), 1D);
                    float px = x + w * (1.05F - p * 0.95F);
                    glowLine(ctx, px, py, px + w * (0.12F + hash(i) * 0.2F), py, tint, 0.8F, 0.5F * (1F - p));
                }
                break;
            }
            case TRAIL_ROSE_PATH:
            case TRAIL_BRUSHSTROKE:
            case TRAIL_DOODLE_LINE:
            case TRAIL_GILDED_CHAIN:
            case TRAIL_DATAMOSH:
            case TRAIL_PAPER_TRAIL: {
                float[] hues = {0F, 32F, 64F, 96F, 128F, 160F, 192F, 224F, 256F, 288F, 320F, 352F};
                for (int i = 0; i < 12; i++) {
                    float hue = (float) ((i * 31D + time * (kind == PreviewKind.TRAIL_DATAMOSH ? 90D : 18D)) % 360D);
                    Color c = kind == PreviewKind.TRAIL_DATAMOSH
                            ? Color.getHSBColor(hue / 360F, 0.9F, 1F)
                            : Color.getHSBColor(hues[i] / 360F, 0.52F, 0.96F);
                    float px = x + w * (0.16F + i * 0.058F);
                    float py = y + h * (0.5F + (float) Math.sin(time * 2F + i * 0.8D) * 0.16F);
                    if (kind == PreviewKind.TRAIL_GILDED_CHAIN) {
                        NanoVG.nvgBeginPath(ctx);
                        NanoVG.nvgEllipse(ctx, px, py, 5F, 2.8F);
                        setColor(color, c, 0.95F);
                        NanoVG.nvgStrokeColor(ctx, color);
                        NanoVG.nvgStrokeWidth(ctx, 1.4F);
                        NanoVG.nvgStroke(ctx);
                    } else if (kind == PreviewKind.TRAIL_PAPER_TRAIL) {
                        NanoVG.nvgSave(ctx);
                        NanoVG.nvgTranslate(ctx, px, py);
                        NanoVG.nvgRotate(ctx, (float) (time + i));
                        triangle(ctx, 0F, 0F, 6F, c, 0.9F);
                        NanoVG.nvgRestore(ctx);
                    } else if (kind == PreviewKind.TRAIL_ROSE_PATH) {
                        rose(ctx, px, py, 5F, c, 0.9F);
                    } else {
                        setColor(color, c, 0.55F);
                        NanoVG.nvgFillColor(ctx, color);
                        NanoVG.nvgBeginPath(ctx);
                        NanoVG.nvgRect(ctx, px - 3F, py - 9F, 6F, 18F);
                        NanoVG.nvgFill(ctx);
                    }
                }
                NanoVG.nvgBeginPath(ctx);
                for (int i = 0; i <= 38; i++) {
                    float p = i / 38F;
                    float px = x + w * (0.13F + p * 0.74F);
                    float py = y + h * 0.53F + (float) Math.sin(p * 14D + time * 2D) * 6F;
                    if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
                }
                glowPath(ctx, tint, kind == PreviewKind.TRAIL_BRUSHSTROKE ? 2.8F : 1.1F, 0.65F);
                break;
            }
            case TRAIL_MERCURY:
            case TRAIL_WRAITH: {
                for (int i = 0; i < 9; i++) {
                    float life = phase(time * 0.45D + i * 0.11D, 1D);
                    float px = x + w * (0.2F + i * 0.068F);
                    float py = ground - life * h * 0.58F;
                    Color c = kind == PreviewKind.TRAIL_MERCURY ? blend(tint, WHITE, 0.55F) : blend(tint, INK, 0.45F);
                    glowCircle(ctx, px, py, 2F + life * 8F, c, (1F - life) * 0.5F);
                }
                break;
            }
            case TRAIL_COGS: {
                for (int i = 0; i < 5; i++) {
                    float px = x + w * (0.2F + i * 0.15F);
                    float py = ground - (i % 2) * 13F;
                    gear(ctx, px, py, 7F + i % 2 * 3F, time * (i % 2 == 0 ? 1 : -1), tint, 0.8F);
                }
                break;
            }
            case TRAIL_CARD_TRAIL: {
                for (int i = 0; i < 5; i++) {
                    float px = x + w * (0.22F + i * 0.13F);
                    float py = y + h * 0.42F + (float) Math.sin(time * 2D + i) * 12F;
                    NanoVG.nvgSave(ctx);
                    NanoVG.nvgTranslate(ctx, px, py);
                    NanoVG.nvgRotate(ctx, (float) (Math.sin(time + i) * 0.45D));
                    setColor(color, blend(tint, WHITE, 0.45F), 0.9F);
                    NanoVG.nvgFillColor(ctx, color);
                    NanoVG.nvgBeginPath(ctx);
                    NanoVG.nvgRoundedRect(ctx, -6F, -9F, 12F, 18F, 2F);
                    NanoVG.nvgFill(ctx);
                    star(ctx, 0F, 0F, 3.5F, INK, 0.8F, 0D);
                    NanoVG.nvgRestore(ctx);
                }
                break;
            }
            default: {
                for (int layer = 0; layer < 4; layer++) {
                    NanoVG.nvgBeginPath(ctx);
                    for (int i = 0; i <= 44; i++) {
                        float p = i / 44F;
                        float px = x + w * (0.12F + p * 0.76F);
                        float py = y + h * (0.47F + layer * 0.045F)
                                + (float) Math.sin(p * Math.PI * 2D + time * 2D + layer * 0.6D) * h * 0.16F;
                        if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
                    }
                    glowPath(ctx, layer % 2 == 0 ? tint : blend(tint, WHITE, 0.35F), 1F + layer * 0.7F, 0.34F);
                }
                break;
            }
        }
    }

    private static void landing(long ctx, PreviewKind kind, Color tint,
                                float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float ground = y + h * 0.72F;
        float cycle = phase(time * 0.55D, 1D);
        float radius = w * (0.1F + cycle * 0.34F);
        float alpha = (1F - cycle) * 0.9F;
        NanoVG.nvgLineCap(ctx, NanoVG.NVG_ROUND);
        NanoVG.nvgLineJoin(ctx, NanoVG.NVG_ROUND);

        glowLine(ctx, x + w * 0.12F, ground + 2F, x + w * 0.88F, ground + 2F, blend(tint, INK, 0.7F), w * 0.7F, 0.22F);
        switch (kind) {
            case LANDING_JUMP_CIRCLES:
            case LANDING_HEX_PULSE:
            case LANDING_SKETCH_RINGS: {
                for (int i = 0; i < 3; i++) {
                    float p = phase(time * 0.55D + i * 0.23D, 1D);
                    float r = w * (0.06F + p * 0.32F);
                    if (kind == PreviewKind.LANDING_HEX_PULSE) polygon(ctx, cx, ground, r, 6, time * p, tint, (1F - p) * 0.85F, 1.5F);
                    else {
                        setColor(color, tint, (1F - p) * 0.75F);
                        NanoVG.nvgStrokeColor(ctx, color);
                        NanoVG.nvgStrokeWidth(ctx, 1.4F);
                        NanoVG.nvgBeginPath(ctx);
                        NanoVG.nvgEllipse(ctx, cx, ground, r, r * 0.24F);
                        NanoVG.nvgStroke(ctx);
                    }
                }
                if (kind == PreviewKind.LANDING_JUMP_CIRCLES) {
                    groundShadow(ctx, cx, ground, w * 0.16F, 0.25F);
                    humanoid3D(ctx, cx, ground - 4F - cycle * 18F, 0.48F,
                            blend(tint, INK, 0.25F), time, cycle, false);
                }
                break;
            }
            case LANDING_NEURAL_NET: {
                for (int i = 0; i < 16; i++) {
                    float angle = i * 2.39996F + (float) (time * 0.25D);
                    float r = radius * (0.35F + hash(i) * 0.65F);
                    float px = cx + (float) Math.cos(angle) * r;
                    float py = ground + (float) Math.sin(angle) * r * 0.34F - hash(i + 4F) * 18F;
                    int next = (i + 3) % 16;
                    float a2 = next * 2.39996F + (float) (time * 0.25D);
                    float r2 = radius * (0.35F + hash(next) * 0.65F);
                    glowLine(ctx, px, py, cx + (float) Math.cos(a2) * r2,
                            ground + (float) Math.sin(a2) * r2 * 0.34F - hash(next + 4F) * 18F,
                            tint, 0.7F, alpha * 0.45F);
                    glowCircle(ctx, px, py, 1.6F, tint, alpha);
                }
                break;
            }
            case LANDING_XRAY_SCAN:
            case LANDING_BAD_SECTOR: {
                ghostBody(ctx, cx, ground - 28F - cycle * 18F, 0.9F, tint, 0.6F * (1F - cycle));
                for (int i = 0; i < 9; i++) {
                    float sy = y + h * (0.2F + i * 0.06F);
                    setColor(color, i % 2 == 0 ? tint : new Color(255, 80, 100), 0.3F + (float) Math.sin(time * 8D + i) * 0.2F);
                    NanoVG.nvgFillColor(ctx, color);
                    fillRect(ctx, x + w * (0.18F + hash(i) * 0.12F), sy, w * (0.15F + hash(i + 2F) * 0.48F), 1.5F);
                }
                break;
            }
            case LANDING_WARP_DOME:
            case LANDING_LIQUID_RIPPLE:
            case LANDING_CHROME_SPLASH: {
                NanoVG.nvgBeginPath(ctx);
                NanoVG.nvgMoveTo(ctx, cx - radius, ground);
                for (int i = 0; i <= 40; i++) {
                    float p = i / 40F;
                    float px = cx - radius + p * radius * 2F;
                    float dome = (float) Math.sin(p * Math.PI) * h * (0.18F + cycle * 0.22F);
                    NanoVG.nvgLineTo(ctx, px, ground - dome);
                }
                NanoVG.nvgLineTo(ctx, cx + radius, ground);
                NanoVG.nvgClosePath(ctx);
                setColor(color, blend(tint, WHITE, 0.35F), 0.24F * alpha);
                NanoVG.nvgFillColor(ctx, color);
                NanoVG.nvgFill(ctx);
                glowPath(ctx, tint, 1.4F, alpha * 0.8F);
                for (int i = 0; i < 8; i++) {
                    float a = (float) (i * Math.PI / 4F);
                    float p = phase(time + i * 0.12D, 1D);
                    glowCircle(ctx, cx + (float) Math.cos(a) * radius * p, ground - (float) Math.sin(a) * h * 0.42F * p,
                            1.5F + p * 2F, tint, (1F - p) * 0.8F);
                }
                break;
            }
            case LANDING_DUST_RING:
            case LANDING_SHADOW_POOL: {
                for (int i = 0; i < 24; i++) {
                    float a = i * 2.39996F;
                    float p = phase(time * 0.7D + hash(i), 1D);
                    float r = radius * p;
                    Color c = kind == PreviewKind.LANDING_SHADOW_POOL ? blend(tint, INK, 0.7F) : blend(tint, new Color(170, 145, 115), 0.45F);
                    glowCircle(ctx, cx + (float) Math.cos(a) * r, ground + (float) Math.sin(a) * r * 0.28F - p * 8F,
                            2F + p * 9F, c, (1F - p) * 0.35F);
                }
                break;
            }
            case LANDING_ENERGY_FISSURES:
            case LANDING_BRAMBLE_BLOOM:
            case LANDING_INK_BLOT: {
                for (int i = 0; i < 7; i++) {
                    float a = i * 2.39996F;
                    float len = radius * (0.4F + hash(i) * 0.6F);
                    float ex = cx + (float) Math.cos(a) * len;
                    float ey = ground + (float) Math.sin(a) * len * 0.34F;
                    lightning(ctx, cx, ground, ex, ey, i % 2 == 0 ? tint : blend(tint, new Color(255, 110, 160), 0.5F), time + i, 4);
                    if (kind == PreviewKind.LANDING_BRAMBLE_BLOOM && i % 2 == 0) rose(ctx, ex, ey - 3F, 4F, tint, alpha);
                }
                break;
            }
            case LANDING_LIGHT_PILLAR:
            case LANDING_CATHEDRAL_LIGHT: {
                for (int i = 0; i < 6; i++) {
                    float px = cx + (i - 2.5F) * w * 0.08F;
                    float beamH = h * (0.25F + hash(i) * 0.35F) * alpha;
                    setColor(color, i % 2 == 0 ? tint : blend(tint, new Color(160, 120, 255), 0.5F), 0.12F);
                    setColor(color2, tint, 0F);
                    gradientRect(ctx, px - 5F, ground - beamH, 10F, beamH, color, color2);
                }
                glowCircle(ctx, cx, ground, 5F + cycle * 13F, tint, alpha);
                break;
            }
            case LANDING_FEATHER_FALL:
            case LANDING_POP_UP:
            case LANDING_CARD_SPREAD: {
                for (int i = 0; i < 12; i++) {
                    float p = phase(time * 0.55D + i * 0.07D, 1D);
                    float px = cx + (float) Math.sin(i * 2.3D) * radius * p;
                    float py = ground - (1F - p) * h * 0.58F + (float) Math.sin(time * 3D + i) * 5F;
                    if (kind == PreviewKind.LANDING_FEATHER_FALL) {
                        NanoVG.nvgSave(ctx);
                        NanoVG.nvgTranslate(ctx, px, py);
                        NanoVG.nvgRotate(ctx, (float) Math.sin(time + i));
                        setColor(color, tint, 0.8F * p);
                        NanoVG.nvgFillColor(ctx, color);
                        NanoVG.nvgBeginPath(ctx);
                        NanoVG.nvgEllipse(ctx, 0F, 0F, 2F, 6F);
                        NanoVG.nvgFill(ctx);
                        NanoVG.nvgRestore(ctx);
                    } else if (kind == PreviewKind.LANDING_CARD_SPREAD) {
                        NanoVG.nvgSave(ctx);
                        NanoVG.nvgTranslate(ctx, px, py);
                        NanoVG.nvgRotate(ctx, (float) (p * 2D + i));
                        setColor(color, blend(tint, WHITE, 0.5F), 0.85F * p);
                        NanoVG.nvgFillColor(ctx, color);
                        fillRect(ctx, -4F, -6F, 8F, 12F);
                        NanoVG.nvgRestore(ctx);
                    } else {
                        triangle(ctx, px, py, 3F + p * 4F, blend(tint, WHITE, 0.25F), 0.75F * p);
                    }
                }
                break;
            }
            case LANDING_SPARKLE_BURST:
            case LANDING_SEAL_STAMP: {
                if (kind == PreviewKind.LANDING_SEAL_STAMP) {
                    polygon(ctx, cx, ground - 7F, radius * 0.55F, 6, time * 0.3D, tint, alpha, 1.4F);
                    polygon(ctx, cx, ground - 7F, radius * 0.3F, 3, -time * 0.4D, tint, alpha, 1F);
                }
                for (int i = 0; i < 22; i++) {
                    float a = i * 2.39996F;
                    float p = phase(time * 0.8D + hash(i), 1D);
                    float r = radius * p;
                    if (i % 3 == 0) star(ctx, cx + (float) Math.cos(a) * r, ground - (float) Math.sin(a) * r * 0.7F,
                            1.5F + (1F - p) * 3F, WHITE, (1F - p) * 0.9F, time + i);
                    else glowCircle(ctx, cx + (float) Math.cos(a) * r, ground - (float) Math.sin(a) * r * 0.7F,
                            1.2F, tint, (1F - p) * 0.9F);
                }
                break;
            }
            case LANDING_CLOCKFACE: {
                setColor(color, tint, 1F);
                NanoVG.nvgStrokeColor(ctx, color);
                NanoVG.nvgStrokeWidth(ctx, 1.6F);
                NanoVG.nvgBeginPath(ctx);
                NanoVG.nvgEllipse(ctx, cx, ground - 10F, radius * 0.62F, radius * 0.23F);
                NanoVG.nvgStroke(ctx);
                for (int i = 0; i < 12; i++) {
                    float a = (float) (i * Math.PI / 6F + time);
                    glowCircle(ctx, cx + (float) Math.cos(a) * radius * 0.55F,
                            ground - 10F + (float) Math.sin(a) * radius * 0.2F, 1.2F, tint, alpha);
                }
                gear(ctx, cx, ground - 10F, 7F, time * 0.5D, tint, 0.8F);
                break;
            }
            case LANDING_CHAIN_SLAM: {
                for (int i = 0; i < 8; i++) {
                    float a = (float) (i * Math.PI / 4F);
                    float p = phase(time * 0.7D + i * 0.05D, 1D);
                    float r = radius * p;
                    NanoVG.nvgBeginPath(ctx);
                    NanoVG.nvgEllipse(ctx, cx + (float) Math.cos(a) * r, ground + (float) Math.sin(a) * r * 0.25F, 4F, 2.3F);
                    setColor(color, tint, (1F - p) * 0.9F);
                    NanoVG.nvgStrokeColor(ctx, color);
                    NanoVG.nvgStrokeWidth(ctx, 1.2F);
                    NanoVG.nvgStroke(ctx);
                }
                break;
            }
            case LANDING_THUD: {
                float scale = 0.7F + cycle * 0.55F;
                NanoVG.nvgSave(ctx);
                NanoVG.nvgTranslate(ctx, cx, ground - 15F);
                NanoVG.nvgScale(ctx, scale, scale);
                setColor(color, tint, 0.9F * (1F - cycle * 0.5F));
                NanoVG.nvgFillColor(ctx, color);
                NanoVG.nvgBeginPath(ctx);
                NanoVG.nvgMoveTo(ctx, -24F, 8F);
                NanoVG.nvgLineTo(ctx, -17F, -3F);
                NanoVG.nvgLineTo(ctx, -8F, 1F);
                NanoVG.nvgLineTo(ctx, 0F, -10F);
                NanoVG.nvgLineTo(ctx, 9F, 1F);
                NanoVG.nvgLineTo(ctx, 18F, -3F);
                NanoVG.nvgLineTo(ctx, 25F, 8F);
                NanoVG.nvgClosePath(ctx);
                NanoVG.nvgFill(ctx);
                NanoVG.nvgRestore(ctx);
                break;
            }
            default:
                glowCircle(ctx, cx, ground, 4F + cycle * 14F, tint, alpha);
                break;
        }
    }

    private static void ambience(long ctx, PreviewKind kind, Color tint,
                                 float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float cy = y + h * 0.5F;
        switch (kind) {
            case AMBIENCE_WIND: {
                for (int i = 0; i < 10; i++) {
                    float p = phase(time * 0.35D + i * 0.1D, 1D);
                    float py = y + h * (0.18F + i * 0.065F);
                    NanoVG.nvgBeginPath(ctx);
                    NanoVG.nvgMoveTo(ctx, x - w * 0.1F, py);
                    NanoVG.nvgBezierTo(ctx, x + w * 0.25F, py - 18F, x + w * 0.55F, py + 15F, x + w * 1.1F, py - 8F);
                    setColor(color, tint, 0.25F + (1F - p) * 0.35F);
                    NanoVG.nvgStrokeColor(ctx, color);
                    NanoVG.nvgStrokeWidth(ctx, 0.8F + i % 3 * 0.35F);
                    NanoVG.nvgStroke(ctx);
                }
                break;
            }
            case AMBIENCE_COMET_SPARKS:
            case AMBIENCE_FIREFLIES:
            case AMBIENCE_EMBERS:
            case AMBIENCE_BOKEH: {
                for (int i = 0; i < 25; i++) {
                    float p = phase(time * (kind == PreviewKind.AMBIENCE_EMBERS ? 0.3D : 0.18D) + hash(i), 1D);
                    float px = x + w * (0.12F + hash(i + 7F) * 0.76F) + (float) Math.sin(time + i) * 8F;
                    float py = y + h * (kind == PreviewKind.AMBIENCE_EMBERS ? 0.9F - p : 0.15F + p * 0.72F);
                    float r = kind == PreviewKind.AMBIENCE_BOKEH ? 3F + hash(i) * 8F : 1F + hash(i + 2F) * 2.2F;
                    float a = kind == PreviewKind.AMBIENCE_FIREFLIES ? 0.2F + (float) Math.abs(Math.sin(time * 2D + i)) * 0.8F : 0.55F;
                    glowCircle(ctx, px, py, r, blend(tint, new Color(255, 210, 120), kind == PreviewKind.AMBIENCE_EMBERS ? 0.55F : 0F), a);
                    if (kind == PreviewKind.AMBIENCE_COMET_SPARKS) glowLine(ctx, px, py, px - 16F, py - 5F, tint, 0.8F, a * 0.6F);
                }
                break;
            }
            case AMBIENCE_SNOWFALL:
            case AMBIENCE_PETALS: {
                for (int i = 0; i < 32; i++) {
                    float p = phase(time * 0.16D + hash(i), 1D);
                    float px = x + w * (0.1F + hash(i + 9F) * 0.8F) + (float) Math.sin(time * 1.3D + i) * 9F;
                    float py = y + h * (-0.05F + p * 1.1F);
                    if (kind == PreviewKind.AMBIENCE_PETALS) {
                        NanoVG.nvgSave(ctx);
                        NanoVG.nvgTranslate(ctx, px, py);
                        NanoVG.nvgRotate(ctx, (float) (time + i));
                        setColor(color, blend(tint, new Color(255, 150, 190), 0.4F), 0.75F);
                        NanoVG.nvgFillColor(ctx, color);
                        NanoVG.nvgBeginPath(ctx);
                        NanoVG.nvgEllipse(ctx, 0F, 0F, 1.6F, 3.8F);
                        NanoVG.nvgFill(ctx);
                        NanoVG.nvgRestore(ctx);
                    } else glowCircle(ctx, px, py, 1F + hash(i) * 1.4F, WHITE, 0.65F);
                }
                break;
            }
            case AMBIENCE_WIRE_CRYSTALS: {
                for (int i = 0; i < 7; i++) {
                    float px = x + w * (0.16F + hash(i) * 0.68F);
                    float py = y + h * (0.22F + hash(i + 3F) * 0.58F);
                    NanoVG.nvgSave(ctx);
                    NanoVG.nvgTranslate(ctx, px, py);
                    NanoVG.nvgRotate(ctx, (float) (time * 0.3D + i));
                    polygon(ctx, 0F, 0F, 5F + hash(i) * 6F, 6, 0F, tint, 0.6F, 0.9F);
                    NanoVG.nvgRestore(ctx);
                }
                break;
            }
            case AMBIENCE_CIRCUIT_LINES: {
                circuit(ctx, x + w * 0.12F, y + h * 0.2F, x + w * 0.88F, y + h * 0.8F, tint, time, 9);
                break;
            }
            case AMBIENCE_PLEXUS: {
                float[] px = new float[20];
                float[] py = new float[20];
                for (int i = 0; i < px.length; i++) {
                    float a = i * 2.39996F + (float) (time * 0.13D);
                    float r = (0.12F + hash(i) * 0.35F) * w;
                    px[i] = cx + (float) Math.cos(a) * r;
                    py[i] = cy + (float) Math.sin(a) * r * 0.7F;
                    glowCircle(ctx, px[i], py[i], 1.5F, tint, 0.7F);
                }
                for (int i = 0; i < px.length; i++) {
                    glowLine(ctx, px[i], py[i], px[(i + 4) % px.length], py[(i + 4) % px.length], tint, 0.55F, 0.2F);
                }
                break;
            }
            case AMBIENCE_GROUND_MIST: {
                for (int i = 0; i < 7; i++) {
                    float px = x + phase(time * 0.12D + i * 0.14D, 1D) * w;
                    float py = y + h * (0.72F + i % 2 * 0.08F);
                    glowCircle(ctx, px, py, 12F + i * 2F, blend(tint, WHITE, 0.3F), 0.12F);
                }
                break;
            }
            case AMBIENCE_AURORA: {
                for (int band = 0; band < 5; band++) {
                    NanoVG.nvgBeginPath(ctx);
                    for (int i = 0; i <= 40; i++) {
                        float p = i / 40F;
                        float px = x + p * w;
                        float py = y + h * (0.22F + band * 0.05F) + (float) Math.sin(p * 7D + time * 0.6D + band) * h * 0.09F;
                        if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
                    }
                    glowPath(ctx, band % 2 == 0 ? tint : blend(tint, new Color(100, 255, 190), 0.55F), 3F + band * 0.7F, 0.14F);
                }
                for (int i = 0; i < 25; i++) glowCircle(ctx, x + hash(i) * w, y + hash(i + 8F) * h * 0.62F,
                        0.6F + hash(i + 1F), WHITE, 0.35F + (float) Math.sin(time + i) * 0.2F);
                break;
            }
            default:
                break;
        }
    }

    private static void particle(long ctx, PreviewKind kind, Color tint,
                                 float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float cy = y + h * 0.53F;
        if (kind == PreviewKind.PARTICLE_NONE) {
            for (int i = 0; i < 12; i++) {
                float a = i * 2.39996F;
                float r = 12F + hash(i) * 22F;
                star(ctx, cx + (float) Math.cos(a + time * 0.15D) * r,
                        cy + (float) Math.sin(a + time * 0.15D) * r * 0.7F,
                        2F + hash(i + 4F) * 2F, i % 2 == 0 ? tint : WHITE, 0.65F, time + i);
            }
            return;
        }
        for (int i = 0; i < 24; i++) {
            float p = phase(time * 0.48D + hash(i), 1D);
            float a = i * 2.39996F + (float) (time * 0.1D);
            float r = (8F + p * 43F) * (0.5F + hash(i + 2F) * 0.5F);
            float px = cx + (float) Math.cos(a) * r;
            float py = cy + (float) Math.sin(a) * r * 0.72F - p * 14F;
            float alpha = (1F - p) * 0.9F;
            switch (kind) {
                case PARTICLE_HEART: heart(ctx, px, py, 3.2F, tint, alpha); break;
                case PARTICLE_FLAME: flame(ctx, px, py, 3.8F, tint, alpha); break;
                case PARTICLE_REDSTONE: glowCircle(ctx, px, py, 1.4F + p * 1.6F, tint, alpha); break;
                case PARTICLE_NOTE: note(ctx, px, py, 3.5F, i % 2 == 0 ? tint : WHITE, alpha); break;
                case PARTICLE_VILLAGER_HAPPY:
                case PARTICLE_FIREWORK: star(ctx, px, py, 2F + p * 2F, tint, alpha, time + i); break;
                case PARTICLE_VILLAGER_ANGRY:
                case PARTICLE_LAVA:
                case PARTICLE_CLOUD: glowCircle(ctx, px, py, 2F + p * 5F, tint, alpha * 0.6F); break;
                case PARTICLE_WITCH_MAGIC:
                case PARTICLE_PORTAL: spiral(ctx, px, py, 2F + p * 6F, tint, alpha, time + i); break;
                case PARTICLE_SPELL:
                case PARTICLE_SNOWBALL: glowCircle(ctx, px, py, 1.3F + p * 2F, blend(tint, WHITE, 0.5F), alpha); break;
                default: break;
            }
        }
    }

    private static void kill(long ctx, PreviewKind kind, Color tint,
                             float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float ground = y + h * 0.74F;
        float p = phase(time * 0.42D, 1.0D);
        float recoil = (float) Math.sin(p * Math.PI);
        groundShadow(ctx, cx, ground, w * 0.3F, 0.35F);
        humanoid3D(ctx, cx, ground - 31F - recoil * 8F, 0.86F, tint, time, p, true);
        switch (kind) {
            case KILL_RAGDOLL:
                slash3D(ctx, cx - 24F, ground - 28F, cx + 25F, ground - 4F, tint, time, 0.8F);
                break;
            case KILL_DECAPITATION:
                cuboid(ctx, cx + 20F + p * 16F, ground - 48F + p * 34F, 13F, 13F, 4F, tint, 0.9F);
                break;
            case KILL_BEAM:
                beam3D(ctx, cx, y + 2F, cx, ground, w * 0.18F, tint, 0.8F);
                lightning(ctx, cx - 12F, y + 4F, cx + 8F, ground, tint, time * 3D, 8);
                break;
            case KILL_SHOCKWAVE:
                ring3D(ctx, cx, ground, 10F + p * w * 0.36F, tint, 1F - p, 1.8F);
                particleBurst3D(ctx, cx, ground - 16F, p * w * 0.34F, tint, time, 20);
                break;
            case KILL_DISINTEGRATE:
            case KILL_CONSUMED:
                particleBurst3D(ctx, cx, ground - 22F, p * w * 0.34F, tint, time, 28);
                smoke3D(ctx, cx, ground - 20F, p * 30F, tint, time, 14);
                break;
            case KILL_SLICE:
                slash3D(ctx, cx - 30F, ground - 34F, cx + 30F, ground - 2F, tint, time, 1F);
                shards3D(ctx, cx, ground - 16F, p * 32F, tint, time, 12);
                break;
            case KILL_SHATTER:
                shards3D(ctx, cx, ground - 20F, p * 36F, blend(tint, WHITE, 0.4F), time, 18);
                break;
            case KILL_SOUL_ASCEND:
                glowCircle(ctx, cx, ground - 18F - p * 45F, 8F, blend(tint, WHITE, 0.35F), 1F - p);
                spiral(ctx, cx, ground - 18F - p * 45F, 13F, tint, 1F - p, time);
                break;
            case KILL_BLACK_HOLE:
                spiral(ctx, cx, ground - 20F, 8F + p * 22F, blend(tint, INK, 0.65F), 0.95F, time * 2D);
                ring3D(ctx, cx, ground - 20F, 12F + p * 26F, tint, 1F - p, 1.2F);
                break;
            case KILL_DEREZZ:
            case KILL_SIGNAL_LOST:
                glitch3D(ctx, cx, ground - 25F, w * 0.5F, tint, time, 11);
                for (int i = 0; i < 8; i++) cuboid(ctx, cx + (hash(i) - 0.5F) * 45F,
                        ground - 20F - hash(i + 3F) * 35F, 5F, 5F, 3F, tint, 0.7F);
                break;
            case KILL_FIREWORK:
                for (int i = 0; i < 26; i++) {
                    float a = i * 2.39996F;
                    float r = p * w * 0.34F;
                    if (i % 3 == 0) star(ctx, cx + (float) Math.cos(a) * r,
                            ground - 30F + (float) Math.sin(a) * r, 2F, tint, 1F - p, time + i);
                    else glowCircle(ctx, cx + (float) Math.cos(a) * r,
                            ground - 30F + (float) Math.sin(a) * r, 1.2F, tint, 1F - p);
                }
                break;
            case KILL_TOMBSTONE:
                cuboid(ctx, cx - 10F, ground - 28F, 20F, 27F, 6F, blend(tint, WHITE, 0.25F), 0.85F);
                glowLine(ctx, cx, ground - 20F, cx, ground - 8F, tint, 1F, 0.8F);
                glowLine(ctx, cx - 5F, ground - 14F, cx + 5F, ground - 14F, tint, 1F, 0.8F);
                break;
            case KILL_OVERGROWTH:
                vine3D(ctx, cx, ground, tint, time, 5);
                rose(ctx, cx - 12F, ground - 22F, 5F, tint, 0.9F);
                rose(ctx, cx + 14F, ground - 16F, 4F, tint, 0.8F);
                break;
            case KILL_INK_WASH:
                for (int i = 0; i < 12; i++) {
                    float a = i * 2.39996F;
                    glowCircle(ctx, cx + (float) Math.cos(a) * p * 28F,
                            ground - 18F + (float) Math.sin(a) * p * 18F,
                            3F + p * 7F, blend(tint, INK, 0.35F), (1F - p) * 0.35F);
                }
                break;
            case KILL_FOLD_AWAY:
                for (int i = 0; i < 8; i++) {
                    float a = i * 0.8F + (float) time;
                    triangle(ctx, cx + (float) Math.cos(a) * p * 30F,
                            ground - 20F - p * 28F + (float) Math.sin(a) * 10F,
                            4F, blend(tint, WHITE, 0.4F), 1F - p);
                }
                break;
            case KILL_SANCTIFY:
                for (int i = 0; i < 6; i++) {
                    float px = cx - 22F + i * 9F;
                    cuboid(ctx, px, ground - 38F + (i % 2) * 6F, 7F, 28F, 3F,
                            Color.getHSBColor(i / 6F, 0.55F, 0.95F), 0.75F);
                }
                beam3D(ctx, cx, y, cx, ground, w * 0.24F, tint, 0.35F);
                break;
            case KILL_MELTDOWN:
                for (int i = 0; i < 14; i++) {
                    float px = cx + (hash(i) - 0.5F) * 44F;
                    glowCircle(ctx, px, ground - 5F - hash(i + 2F) * 12F,
                            2F + p * 6F, blend(tint, WHITE, 0.55F), 0.75F);
                }
                break;
            case KILL_WIND_DOWN:
                for (int i = 0; i < 5; i++) gear(ctx, cx - 20F + i * 10F,
                        ground - 12F - (i % 2) * 13F, 5F + i % 2 * 2F,
                        time * (i % 2 == 0 ? 1 : -1), tint, 0.8F);
                break;
            case KILL_FATE_CARD:
                card3D(ctx, cx, ground - 22F - p * 14F, tint, time, 0.9F);
                flame(ctx, cx + 12F, ground - 20F, 5F, new Color(255, 135, 45), 1F - p);
                break;
            case KILL_ERASED:
                for (int i = 0; i < 9; i++) glowLine(ctx, cx - 24F + i * 6F,
                        ground - 34F + (float) Math.sin(i + time * 4D) * 8F,
                        cx - 18F + i * 6F, ground - 18F, tint, 0.9F, 0.55F);
                break;
            case KILL_CHAINED:
                chain3D(ctx, cx, ground - 18F, tint, time, 8);
                break;
            case KILL_KNOCKOUT:
                for (int i = 0; i < 12; i++) {
                    float a = (float) (i * Math.PI / 6F);
                    glowLine(ctx, cx + (float) Math.cos(a) * 20F,
                            ground - 25F + (float) Math.sin(a) * 20F,
                            cx + (float) Math.cos(a) * 34F,
                            ground - 25F + (float) Math.sin(a) * 34F,
                            tint, 1.6F, 0.8F);
                }
                break;
            default:
                break;
        }
    }

    private static void hit(long ctx, PreviewKind kind, Color tint,
                            float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float ground = y + h * 0.76F;
        float p = phase(time * 0.72D, 1.0D);
        float flash = (float) Math.pow(Math.max(0.0D, Math.sin(time * 4.5D)), 10.0D);
        groundShadow(ctx, cx, ground, w * 0.28F, 0.3F);
        humanoid3D(ctx, cx - 7F, ground - 30F, 0.82F, blend(tint, WHITE, flash * 0.45F), time, p, false);
        switch (kind) {
            case HIT_VORTEX:
                spiral(ctx, cx + 8F, ground - 20F, 10F + p * 24F, tint, 0.9F, time * 2D);
                ring3D(ctx, cx + 8F, ground - 20F, 8F + p * 22F, tint, 1F - p, 1.2F);
                break;
            case HIT_BLOCK_BURST:
                for (int i = 0; i < 16; i++) {
                    float a = i * 2.39996F;
                    float r = p * w * 0.34F;
                    cuboid(ctx, cx + (float) Math.cos(a) * r,
                            ground - 20F + (float) Math.sin(a) * r * 0.65F,
                            4F, 4F, 3F, tint, 1F - p);
                }
                break;
            case HIT_WARP_BUBBLE:
                glowCircle(ctx, cx + 5F, ground - 21F, 8F + p * 19F, tint, (1F - p) * 0.5F);
                ring3D(ctx, cx + 5F, ground - 21F, 10F + p * 21F, tint, 1F - p, 1.2F);
                break;
            case HIT_CRESCENT_SLASH:
            case HIT_INK_SLASH:
                slash3D(ctx, cx - 32F, ground - 36F, cx + 32F, ground - 2F, tint, time, 1F - p);
                break;
            case HIT_SHOCKWAVE_CONE:
                for (int i = 0; i < 4; i++) ring3D(ctx, cx + 4F, ground - 18F,
                        8F + phase(time + i * 0.2D, 1D) * 32F, tint, 0.7F, 1.1F);
                break;
            case HIT_SPARK_SPRAY:
                for (int i = 0; i < 22; i++) {
                    float a = i * 2.39996F;
                    float r = p * w * 0.36F;
                    glowLine(ctx, cx + (float) Math.cos(a) * r,
                            ground - 16F + (float) Math.sin(a) * r * 0.5F,
                            cx + (float) Math.cos(a) * (r + 8F),
                            ground - 16F + (float) Math.sin(a) * (r + 8F) * 0.5F,
                            tint, 0.8F, 1F - p);
                }
                break;
            case HIT_GLASS_SHATTER:
            case HIT_MOSAIC:
                shards3D(ctx, cx + 4F, ground - 20F, p * 34F, tint, time, 16);
                if (kind == PreviewKind.HIT_GLASS_SHATTER) ring3D(ctx, cx + 4F, ground - 20F,
                        8F + p * 24F, blend(tint, WHITE, 0.4F), 1F - p, 1F);
                break;
            case HIT_HEX_SHIELD:
                for (int i = 0; i < 3; i++) polygon(ctx, cx + 5F, ground - 20F,
                        12F + i * 8F + p * 4F, 6, time * 0.2D, tint, 0.8F - i * 0.18F, 1.1F);
                break;
            case HIT_ARC_LIGHTNING:
                lightning(ctx, cx - 22F, ground - 36F, cx + 24F, ground - 2F, tint, time * 4D, 9);
                lightning(ctx, cx + 20F, ground - 30F, cx - 16F, ground, tint, time * 4D + 1D, 7);
                break;
            case HIT_ICON_BURST:
                for (int i = 0; i < 18; i++) {
                    float a = i * 2.39996F;
                    float r = 8F + p * 30F;
                    float px = cx + (float) Math.cos(a) * r;
                    float py = ground - 20F + (float) Math.sin(a) * r * 0.7F;
                    if (i % 3 == 0) heart(ctx, px, py, 2.5F, tint, 1F - p);
                    else star(ctx, px, py, 2.5F, tint, 1F - p, time + i);
                }
                break;
            case HIT_SOUL_KNOCK:
                glowCircle(ctx, cx + 18F + p * 14F, ground - 24F - p * 20F, 7F, tint, 1F - p);
                spiral(ctx, cx + 18F + p * 14F, ground - 24F - p * 20F, 11F, tint, 1F - p, time);
                break;
            case HIT_PIERCE:
                beam3D(ctx, cx - 28F, ground - 22F, cx + 30F, ground - 22F, 4F, tint, 1F - p);
                star(ctx, cx + 26F, ground - 22F, 6F, WHITE, 1F - p, time);
                break;
            case HIT_THORN_LASH:
                vine3D(ctx, cx + 6F, ground, tint, time, 4);
                rose(ctx, cx + 18F, ground - 18F, 4F, tint, 0.9F);
                break;
            case HIT_PAPER_BURST:
                for (int i = 0; i < 16; i++) {
                    float a = i * 2.39996F;
                    float r = p * 32F;
                    triangle(ctx, cx + (float) Math.cos(a) * r,
                            ground - 20F + (float) Math.sin(a) * r * 0.65F,
                            3F, blend(tint, WHITE, 0.35F), 1F - p);
                }
                break;
            case HIT_CORRUPT:
                glitch3D(ctx, cx + 4F, ground - 22F, w * 0.5F, tint, time, 9);
                break;
            case HIT_QUICKSILVER:
                for (int i = 0; i < 14; i++) {
                    float a = i * 2.39996F;
                    float r = p * 30F;
                    glowCircle(ctx, cx + (float) Math.cos(a) * r,
                            ground - 18F + (float) Math.sin(a) * r * 0.6F,
                            2F + p * 4F, blend(tint, WHITE, 0.55F), 1F - p);
                }
                break;
            case HIT_SHADOW_BURST:
                smoke3D(ctx, cx + 6F, ground - 20F, p * 30F, blend(tint, INK, 0.55F), time, 16);
                break;
            case HIT_GEAR_BURST:
                for (int i = 0; i < 6; i++) gear(ctx, cx - 18F + i * 8F,
                        ground - 16F - (i % 2) * 14F, 5F + i % 2 * 2F,
                        time * (i % 2 == 0 ? 1 : -1), tint, 1F - p);
                break;
            case HIT_CARD_FLURRY:
                for (int i = 0; i < 6; i++) card3D(ctx, cx - 22F + i * 9F,
                        ground - 20F + (float) Math.sin(time * 2D + i) * 8F,
                        tint, time + i, 0.85F);
                break;
            case HIT_SCRIBBLE:
                for (int i = 0; i < 10; i++) glowLine(ctx, cx - 22F + i * 5F,
                        ground - 32F + (float) Math.sin(i * 1.7D + time * 5D) * 7F,
                        cx - 16F + i * 5F, ground - 14F, tint, 0.8F, 0.65F);
                break;
            case HIT_SHACKLE:
                chain3D(ctx, cx + 4F, ground - 18F, tint, time, 7);
                break;
            case HIT_POW:
                for (int i = 0; i < 14; i++) {
                    float a = (float) (i * Math.PI / 7F);
                    glowLine(ctx, cx + (float) Math.cos(a) * 17F,
                            ground - 20F + (float) Math.sin(a) * 17F,
                            cx + (float) Math.cos(a) * (25F + p * 12F),
                            ground - 20F + (float) Math.sin(a) * (25F + p * 12F),
                            tint, 1.5F, 1F - p);
                }
                star(ctx, cx + 4F, ground - 20F, 11F + p * 5F, tint, 1F - p, time);
                break;
            default:
                break;
        }
    }

    private static void humanoid3D(long ctx, float cx, float ground, float scale,
                                   Color tint, double time, float p, boolean falling) {
        NanoVG.nvgSave(ctx);
        NanoVG.nvgTranslate(ctx, cx, ground);
        NanoVG.nvgScale(ctx, scale, scale);
        if (falling) NanoVG.nvgRotate(ctx, (p - 0.5F) * 0.55F);
        float swing = (float) Math.sin(time * 3.2D) * 2F;
        Color dark = blend(tint, INK, 0.55F);
        Color light = blend(tint, WHITE, 0.18F);
        cuboid(ctx, -6F, -44F, 12F, 12F, 4F, light, 1F);
        cuboid(ctx, -9F, -30F, 18F, 22F, 5F, tint, 1F);
        cuboid(ctx, -13F, -29F + swing, 5F, 20F, 4F, dark, 1F);
        cuboid(ctx, 8F, -29F - swing, 5F, 20F, 4F, light, 1F);
        cuboid(ctx, -8F, -8F, 7F, 9F, 4F, dark, 1F);
        cuboid(ctx, 1F, -8F, 7F, 9F, 4F, dark, 1F);
        NanoVG.nvgRestore(ctx);
    }

    private static void cuboid(long ctx, float x, float y, float w, float h,
                               float depth, Color tint, float alpha) {
        Color dark = blend(tint, INK, 0.45F);
        Color light = blend(tint, WHITE, 0.2F);
        setColor(color, tint, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRect(ctx, x, y, w, h);
        NanoVG.nvgFill(ctx);
        setColor(color, light, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, x, y);
        NanoVG.nvgLineTo(ctx, x + depth, y - depth);
        NanoVG.nvgLineTo(ctx, x + w + depth, y - depth);
        NanoVG.nvgLineTo(ctx, x + w, y);
        NanoVG.nvgClosePath(ctx);
        NanoVG.nvgFill(ctx);
        setColor(color, dark, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, x + w, y);
        NanoVG.nvgLineTo(ctx, x + w + depth, y - depth);
        NanoVG.nvgLineTo(ctx, x + w + depth, y + h - depth);
        NanoVG.nvgLineTo(ctx, x + w, y + h);
        NanoVG.nvgClosePath(ctx);
        NanoVG.nvgFill(ctx);
    }

    private static void groundShadow(long ctx, float cx, float ground, float radius, float alpha) {
        setColor(color, new Color(0, 0, 0), alpha * 0.55F);
        setColor(color2, new Color(0, 0, 0), 0F);
        NanoVG.nvgFillPaint(ctx, NanoVG.nvgRadialGradient(ctx, cx, ground, 1F,
                radius, color, color2, paint));
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgEllipse(ctx, cx, ground, radius, radius * 0.22F);
        NanoVG.nvgFill(ctx);
    }

    private static void slash3D(long ctx, float x1, float y1, float x2, float y2,
                                Color tint, double time, float alpha) {
        for (int i = 0; i < 3; i++) {
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgMoveTo(ctx, x1, y1 + i * 3F);
            NanoVG.nvgBezierTo(ctx, x1 + 18F, y1 - 12F, x2 - 16F, y2 + 10F, x2, y2 + i * 2F);
            glowPath(ctx, i == 0 ? WHITE : tint, 1.2F + i * 0.6F, alpha * (0.9F - i * 0.2F));
        }
    }

    private static void shards3D(long ctx, float cx, float cy, float radius,
                                 Color tint, double time, int count) {
        for (int i = 0; i < count; i++) {
            float a = i * 2.39996F + (float) (time * 0.15D);
            float r = radius * (0.3F + hash(i) * 0.7F);
            float px = cx + (float) Math.cos(a) * r;
            float py = cy + (float) Math.sin(a) * r * 0.7F;
            NanoVG.nvgSave(ctx);
            NanoVG.nvgTranslate(ctx, px, py);
            NanoVG.nvgRotate(ctx, (float) (a + time));
            triangle(ctx, 0F, 0F, 2F + hash(i) * 3F,
                    i % 3 == 0 ? WHITE : tint, 0.85F);
            NanoVG.nvgRestore(ctx);
        }
    }

    private static void ring3D(long ctx, float cx, float cy, float radius,
                               Color tint, float alpha, float width) {
        setColor(color, tint, alpha);
        NanoVG.nvgStrokeColor(ctx, color);
        NanoVG.nvgStrokeWidth(ctx, width);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgEllipse(ctx, cx, cy, radius, radius * 0.3F);
        NanoVG.nvgStroke(ctx);
        glowLine(ctx, cx - radius * 0.7F, cy + 1F, cx + radius * 0.7F, cy + 1F,
                tint, width * 0.6F, alpha * 0.35F);
    }

    private static void beam3D(long ctx, float x1, float y1, float x2, float y2,
                               float width, Color tint, float alpha) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy / Math.max(1F, length);
        float ny = dx / Math.max(1F, length);
        setColor(color, tint, alpha * 0.08F);
        setColor(color2, tint, 0F);
        NanoVG.nvgFillPaint(ctx, NanoVG.nvgLinearGradient(ctx, x1 - nx * width, y1 - ny * width,
                x1 + nx * width, y1 + ny * width, color, color2, paint));
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, x1 + nx * width, y1 + ny * width);
        NanoVG.nvgLineTo(ctx, x2 + nx * width, y2 + ny * width);
        NanoVG.nvgLineTo(ctx, x2 - nx * width, y2 - ny * width);
        NanoVG.nvgLineTo(ctx, x1 - nx * width, y1 - ny * width);
        NanoVG.nvgClosePath(ctx);
        NanoVG.nvgFill(ctx);
        glowLine(ctx, x1, y1, x2, y2, WHITE, 1.2F, alpha);
    }

    private static void particleBurst3D(long ctx, float cx, float cy, float radius,
                                        Color tint, double time, int count) {
        for (int i = 0; i < count; i++) {
            float a = i * 2.39996F;
            float r = radius * (0.25F + hash(i) * 0.75F);
            float px = cx + (float) Math.cos(a) * r;
            float py = cy + (float) Math.sin(a) * r * 0.7F - hash(i + 3F) * 8F;
            glowCircle(ctx, px, py, 1F + hash(i) * 2F, tint, 0.8F);
        }
    }

    private static void smoke3D(long ctx, float cx, float cy, float radius,
                                Color tint, double time, int count) {
        for (int i = 0; i < count; i++) {
            float p = phase(time * 0.4D + hash(i), 1.0D);
            float a = i * 2.39996F;
            glowCircle(ctx, cx + (float) Math.cos(a) * radius * p,
                    cy - p * 18F + (float) Math.sin(a) * 6F,
                    2F + p * 8F, tint, (1F - p) * 0.22F);
        }
    }

    private static void card3D(long ctx, float cx, float cy, Color tint,
                               double time, float alpha) {
        NanoVG.nvgSave(ctx);
        NanoVG.nvgTranslate(ctx, cx, cy);
        NanoVG.nvgRotate(ctx, (float) Math.sin(time * 1.7D) * 0.2F);
        cuboid(ctx, -6F, -9F, 12F, 18F, 3F, blend(tint, WHITE, 0.35F), alpha);
        star(ctx, 0F, 0F, 3.5F, tint, alpha, time);
        NanoVG.nvgRestore(ctx);
    }

    private static void chain3D(long ctx, float cx, float cy, Color tint,
                                double time, int count) {
        for (int i = 0; i < count; i++) {
            float a = i * 0.7F + (float) (time * 0.4D);
            float px = cx + (float) Math.cos(a) * (8F + i * 2F);
            float py = cy + (float) Math.sin(a) * (5F + i * 1.2F);
            NanoVG.nvgSave(ctx);
            NanoVG.nvgTranslate(ctx, px, py);
            NanoVG.nvgRotate(ctx, a);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgEllipse(ctx, 0F, 0F, 4F, 2.3F);
            setColor(color, tint, 0.85F);
            NanoVG.nvgStrokeColor(ctx, color);
            NanoVG.nvgStrokeWidth(ctx, 1.1F);
            NanoVG.nvgStroke(ctx);
            NanoVG.nvgRestore(ctx);
        }
    }

    private static void glitch3D(long ctx, float cx, float cy, float width,
                                 Color tint, double time, int count) {
        for (int i = 0; i < count; i++) {
            float p = phase(time * 1.8D + i * 0.17D, 1.0D);
            float py = cy - 22F + i * 5F;
            float px = cx - width * 0.5F + hash(i + (float) Math.floor(time * 8D)) * width * 0.25F;
            setColor(color, i % 3 == 0 ? new Color(255, 70, 110) : tint, 0.25F + p * 0.45F);
            NanoVG.nvgFillColor(ctx, color);
            fillRect(ctx, px, py, width * (0.25F + hash(i) * 0.6F), 1.5F);
        }
    }

    private static void vine3D(long ctx, float cx, float ground, Color tint,
                               double time, int count) {
        for (int i = 0; i < count; i++) {
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgMoveTo(ctx, cx + (i - count / 2F) * 7F, ground);
            NanoVG.nvgBezierTo(ctx, cx - 18F + i * 5F, ground - 12F,
                    cx + 20F - i * 4F, ground - 26F,
                    cx + (float) Math.sin(time + i) * 12F, ground - 38F - i * 3F);
            glowPath(ctx, tint, 1.2F, 0.7F);
        }
    }

    private static void ghostBody(long ctx, float x, float y, float scale, Color tint, float alpha) {
        NanoVG.nvgSave(ctx);
        NanoVG.nvgTranslate(ctx, x, y);
        NanoVG.nvgScale(ctx, scale, scale);
        setColor(color, tint, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgCircle(ctx, 0F, -18F, 8F);
        NanoVG.nvgFill(ctx);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRoundedRect(ctx, -9F, -9F, 18F, 28F, 6F);
        NanoVG.nvgFill(ctx);
        glowLine(ctx, -7F, 0F, -16F, 13F, tint, 5F, alpha);
        glowLine(ctx, 7F, 0F, 16F, 13F, tint, 5F, alpha);
        glowLine(ctx, -5F, 17F, -7F, 31F, tint, 6F, alpha);
        glowLine(ctx, 5F, 17F, 7F, 31F, tint, 6F, alpha);
        NanoVG.nvgRestore(ctx);
    }

    private static void circuit(long ctx, float x1, float y1, float x2, float y2,
                            Color tint, double time, int count) {
        for (int i = 0; i < count; i++) {
            float p = i / (float) (count - 1);
            float sx = x1 + (x2 - x1) * p;
            float sy = y1 + (y2 - y1) * p + (float) Math.sin(time + i) * 5F;
            float len = 16F + hash(i) * 22F;
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgMoveTo(ctx, sx, sy);
            NanoVG.nvgLineTo(ctx, sx + len * 0.45F, sy);
            NanoVG.nvgLineTo(ctx, sx + len * 0.45F, sy + (i % 2 == 0 ? 10F : -10F));
            NanoVG.nvgLineTo(ctx, sx + len, sy + (i % 2 == 0 ? 10F : -10F));
            setColor(color, tint, 0.35F);
            NanoVG.nvgStrokeColor(ctx, color);
            NanoVG.nvgStrokeWidth(ctx, 0.8F);
            NanoVG.nvgStroke(ctx);
            float travel = phase(time * 0.7D + i * 0.13D, 1D);
            glowCircle(ctx, sx + len * travel, sy, 1.5F, tint, 0.85F);
        }
    }

    private static void polygon(long ctx, float cx, float cy, float r, int sides,
                                double rotation, Color c, float alpha, float stroke) {
        NanoVG.nvgBeginPath(ctx);
        for (int i = 0; i < sides; i++) {
            float a = (float) (i * Math.PI * 2D / sides + rotation);
            float px = cx + (float) Math.cos(a) * r;
            float py = cy + (float) Math.sin(a) * r;
            if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
        }
        NanoVG.nvgClosePath(ctx);
        setColor(color, c, alpha);
        NanoVG.nvgStrokeColor(ctx, color);
        NanoVG.nvgStrokeWidth(ctx, stroke);
        NanoVG.nvgStroke(ctx);
    }

    private static void lightning(long ctx, float x1, float y1, float x2, float y2,
                                  Color c, double time, int segments) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, x1, y1);
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy / Math.max(1F, length);
        float ny = dx / Math.max(1F, length);
        for (int i = 1; i < segments; i++) {
            float p = i / (float) segments;
            float offset = (hash((float) Math.floor(time * 12D) + i) - 0.5F) * Math.min(16F, length * 0.2F);
            NanoVG.nvgLineTo(ctx, x1 + dx * p + nx * offset, y1 + dy * p + ny * offset);
        }
        NanoVG.nvgLineTo(ctx, x2, y2);
        glowPath(ctx, c, 1.4F, 0.95F);
    }

    private static void glowPath(long ctx, Color c, float width, float alpha) {
        NanoVG.nvgLineCap(ctx, NanoVG.NVG_ROUND);
        for (int layer = 3; layer >= 1; layer--) {
            setColor(color, c, alpha * (layer == 1 ? 1F : 0.09F));
            NanoVG.nvgStrokeColor(ctx, color);
            NanoVG.nvgStrokeWidth(ctx, width + layer * 3F);
            NanoVG.nvgStroke(ctx);
        }
    }

    private static void glowLine(long ctx, float x1, float y1, float x2, float y2,
                                  Color c, float width, float alpha) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, x1, y1);
        NanoVG.nvgLineTo(ctx, x2, y2);
        glowPath(ctx, c, width, alpha);
    }

    private static void glowCircle(long ctx, float cx, float cy, float r, Color c, float alpha) {
        for (int layer = 4; layer >= 1; layer--) {
            setColor(color, c, alpha * (layer == 1 ? 1F : 0.06F));
            NanoVG.nvgFillColor(ctx, color);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgCircle(ctx, cx, cy, r + layer * Math.max(1F, r * 0.45F));
            NanoVG.nvgFill(ctx);
        }
    }

    private static void fillRect(long ctx, float x, float y, float w, float h) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRect(ctx, x, y, w, h);
        NanoVG.nvgFill(ctx);
    }

    private static void gradientRect(long ctx, float x, float y, float w, float h,
                                     NVGColor top, NVGColor bottom) {
        NanoVG.nvgFillPaint(ctx, NanoVG.nvgLinearGradient(ctx, x, y, x, y + h, top, bottom, paint));
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRect(ctx, x, y, w, h);
        NanoVG.nvgFill(ctx);
    }

    private static void targetAura(long ctx, Color tint, float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float ground = y + h * 0.78F;
        groundShadow(ctx, cx, ground, w * 0.2F, 0.3F);
        humanoid3D(ctx, cx, ground, 0.44F, blend(tint, INK, 0.35F), time, 0F, false);

        for (int ring = 0; ring < 3; ring++) {
            NanoVG.nvgSave(ctx);
            NanoVG.nvgTranslate(ctx, cx, y + h * (0.43F + ring * 0.06F));
            NanoVG.nvgRotate(ctx, (float) (time * (0.35F + ring * 0.17F) + ring * 0.7F));
            NanoVG.nvgScale(ctx, 1F, 0.34F + ring * 0.08F);
            setColor(color, tint, 0.72F - ring * 0.15F);
            NanoVG.nvgStrokeColor(ctx, color);
            NanoVG.nvgStrokeWidth(ctx, 1.6F);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgCircle(ctx, 0F, 0F, w * (0.23F + ring * 0.035F));
            NanoVG.nvgStroke(ctx);
            NanoVG.nvgRestore(ctx);
        }

        for (int i = 0; i < 7; i++) {
            double a = time * (0.7F + i * 0.03F) + i * 0.9F;
            float px = cx + (float) Math.cos(a) * w * 0.27F;
            float py = y + h * 0.48F + (float) Math.sin(a * 1.3F) * h * 0.2F;
            glowCircle(ctx, px, py, 1.8F + (i % 3), tint, 0.75F);
        }
        float pulse = phase(time, 1.8F);
        setColor(color, tint, (1F - pulse) * 0.55F);
        NanoVG.nvgStrokeColor(ctx, color);
        NanoVG.nvgStrokeWidth(ctx, 1.4F);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgEllipse(ctx, cx, ground, w * (0.12F + pulse * 0.22F), h * (0.035F + pulse * 0.08F));
        NanoVG.nvgStroke(ctx);
    }

    private static void glow(long ctx, Color tint, float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float cy = y + h * 0.5F;
        float pulse = 0.82F + (float) Math.sin(time * 2.4F) * 0.12F;
        glowCircle(ctx, cx, cy, Math.min(w, h) * 0.32F, tint, 0.22F * pulse);

        NanoVG.nvgSave(ctx);
        NanoVG.nvgTranslate(ctx, cx, cy);
        NanoVG.nvgRotate(ctx, -0.62F + (float) Math.sin(time * 0.9F) * 0.05F);
        float bladeY = -h * 0.3F;
        glowLine(ctx, 0F, h * 0.2F, 0F, bladeY, tint, 15F, 0.22F * pulse);
        setColor(color, blend(tint, WHITE, 0.45F), 0.95F);
        setColor(color2, blend(tint, INK, 0.35F), 0.95F);
        gradientRect(ctx, -5F, bladeY, 10F, h * 0.5F, color, color2);
        glowLine(ctx, -18F, h * 0.18F, 18F, h * 0.18F, blend(tint, WHITE, 0.2F), 5F, 0.9F);
        glowLine(ctx, 0F, h * 0.18F, 0F, h * 0.31F, blend(tint, INK, 0.25F), 7F, 0.95F);
        NanoVG.nvgRestore(ctx);

        for (int i = 0; i < 12; i++) {
            float life = phase(time * 0.55F + hash(i * 3.7F), 1F);
            float px = cx + (hash(i + 9F) - 0.5F) * w * 0.55F;
            float py = cy + (0.35F - life) * h * 0.7F;
            glowCircle(ctx, px, py, 0.8F + hash(i) * 1.8F, tint, (1F - life) * 0.7F);
        }
    }

    private static void weapon(long ctx, PreviewKind kind, Color tint, float x, float y, float w, float h, double time) {
        float cx = x + w * 0.5F;
        float ground = y + h * 0.82F;
        groundShadow(ctx, cx, ground, w * 0.2F, 0.35F);
        NanoVG.nvgSave(ctx);
        NanoVG.nvgTranslate(ctx, cx, y + h * 0.48F);
        NanoVG.nvgRotate(ctx, -0.28F + (float) Math.sin(time * 1.4F) * 0.08F);
        Color metal = blend(tint, WHITE, 0.32F);
        Color dark = blend(tint, INK, 0.55F);

        if (kind == PreviewKind.WEAPON_BOW) {
            setColor(color, metal, 0.95F);
            NanoVG.nvgStrokeColor(ctx, color);
            NanoVG.nvgStrokeWidth(ctx, 4F);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgMoveTo(ctx, -4F, -h * 0.32F);
            NanoVG.nvgBezierTo(ctx, w * 0.25F, -h * 0.18F, w * 0.25F, h * 0.18F, -4F, h * 0.32F);
            NanoVG.nvgStroke(ctx);
            glowLine(ctx, -4F, -h * 0.32F, -4F, h * 0.32F, tint, 1F, 0.7F);
            glowLine(ctx, -w * 0.28F, 0F, w * 0.24F, 0F, metal, 2F, 0.9F);
            star(ctx, w * 0.24F, 0F, 5F, tint, 0.9F, time);
        } else if (kind == PreviewKind.WEAPON_MODERN) {
            nvgRect(ctx, -w * 0.27F, -h * 0.09F, w * 0.52F, h * 0.14F, 4F, metal);
            nvgRect(ctx, -w * 0.05F, h * 0.04F, w * 0.12F, h * 0.2F, 3F, dark);
            nvgRect(ctx, -w * 0.3F, -h * 0.05F, w * 0.14F, h * 0.08F, 2F, dark);
            glowCircle(ctx, -w * 0.2F, -h * 0.02F, 3F, tint, 0.8F);
        } else if (kind == PreviewKind.WEAPON_MAGIC || kind == PreviewKind.WEAPON_IMPORTED) {
            glowLine(ctx, 0F, h * 0.32F, 0F, -h * 0.3F, dark, 7F, 0.95F);
            glowCircle(ctx, 0F, -h * 0.31F, Math.min(w, h) * 0.12F, tint, 0.85F);
            for (int i = 0; i < 5; i++) {
                double a = time * 0.8F + i * 1.26F;
                glowCircle(ctx, (float) Math.cos(a) * w * 0.15F,
                        -h * 0.31F + (float) Math.sin(a) * h * 0.12F, 1.6F, tint, 0.7F);
            }
        } else {
            float shaftTop = kind == PreviewKind.WEAPON_POLEARM ? -h * 0.38F : -h * 0.22F;
            glowLine(ctx, 0F, h * 0.32F, 0F, shaftTop, dark, kind == PreviewKind.WEAPON_POLEARM ? 5F : 8F, 0.95F);
            if (kind == PreviewKind.WEAPON_HAMMER) {
                nvgRect(ctx, -w * 0.2F, shaftTop - 5F, w * 0.4F, h * 0.16F, 4F, metal);
                glowLine(ctx, -w * 0.18F, shaftTop + 2F, w * 0.18F, shaftTop + 2F, tint, 2F, 0.45F);
            } else {
                NanoVG.nvgBeginPath(ctx);
                NanoVG.nvgMoveTo(ctx, 0F, shaftTop - h * 0.12F);
                NanoVG.nvgLineTo(ctx, kind == PreviewKind.WEAPON_KNIFE ? 5F : 9F, shaftTop + h * 0.06F);
                NanoVG.nvgLineTo(ctx, 0F, shaftTop + h * 0.13F);
                NanoVG.nvgLineTo(ctx, -4F, shaftTop + h * 0.04F);
                NanoVG.nvgClosePath(ctx);
                setColor(color, metal, 0.95F);
                NanoVG.nvgFillColor(ctx, color);
                NanoVG.nvgFill(ctx);
                glowLine(ctx, -14F, shaftTop + h * 0.06F, 14F, shaftTop + h * 0.06F, tint, 4F, 0.85F);
            }
        }
        NanoVG.nvgRestore(ctx);
    }

    private static void dynamicSky(long ctx, Color tint, float x, float y, float w, float h, double time) {
        setColor(color, blend(tint, INK, 0.28F), 1F);
        setColor(color2, blend(tint, WHITE, 0.12F), 1F);
        gradientRect(ctx, x, y, w, h, color, color2);
        for (int i = 0; i < 26; i++) {
            float px = x + hash(i * 5.1F) * w;
            float py = y + hash(i * 7.7F) * h * 0.65F;
            glowCircle(ctx, px, py, 0.5F + hash(i) * 0.8F, WHITE,
                    0.25F + 0.45F * (float) Math.sin(time * 1.4F + i));
        }
        float sunX = x + w * (0.68F + (float) Math.sin(time * 0.08F) * 0.04F);
        float sunY = y + h * 0.3F;
        glowCircle(ctx, sunX, sunY, Math.min(w, h) * 0.12F, blend(tint, WHITE, 0.35F), 0.7F);

        for (int layer = 0; layer < 3; layer++) {
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgMoveTo(ctx, x, y + h);
            for (int i = 0; i <= 18; i++) {
                float p = i / 18F;
                float py = y + h * (0.64F + layer * 0.1F)
                        + (float) Math.sin(p * Math.PI * 3F + time * (0.35F + layer * 0.12F) + layer) * h * 0.055F;
                NanoVG.nvgLineTo(ctx, x + p * w, py);
            }
            NanoVG.nvgLineTo(ctx, x + w, y + h);
            NanoVG.nvgClosePath(ctx);
            setColor(color, blend(tint, INK, 0.55F + layer * 0.12F), 0.9F);
            NanoVG.nvgFillColor(ctx, color);
            NanoVG.nvgFill(ctx);
        }
    }

    private static void nvgRect(long ctx, float x, float y, float w, float h, float r, Color colour) {
        setColor(color, colour, 1F);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRoundedRect(ctx, x, y, w, h, r);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgFill(ctx);
    }

    private static void vignette(long ctx, float x, float y, float w, float h) {
        setColor(color, new Color(0, 0, 0), 0F);
        setColor(color2, new Color(0, 0, 0), 0.28F);
        NanoVG.nvgFillPaint(ctx, NanoVG.nvgRadialGradient(ctx, x + w * 0.5F, y + h * 0.5F,
                w * 0.23F, w * 0.72F, color, color2, paint));
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRect(ctx, x, y, w, h);
        NanoVG.nvgFill(ctx);
    }

    private static void star(long ctx, float cx, float cy, float r, Color c,
                             float alpha, double rotation) {
        NanoVG.nvgBeginPath(ctx);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4D + rotation;
            float rr = i % 2 == 0 ? r : r * 0.28F;
            float px = cx + (float) Math.cos(a) * rr;
            float py = cy + (float) Math.sin(a) * rr;
            if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
        }
        NanoVG.nvgClosePath(ctx);
        setColor(color, c, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgFill(ctx);
    }

    private static void heart(long ctx, float cx, float cy, float size, Color c, float alpha) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, cx, cy + size);
        NanoVG.nvgBezierTo(ctx, cx - size * 2F, cy, cx - size, cy - size * 1.5F, cx, cy - size * 0.4F);
        NanoVG.nvgBezierTo(ctx, cx + size, cy - size * 1.5F, cx + size * 2F, cy, cx, cy + size);
        setColor(color, c, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgFill(ctx);
    }

    private static void flame(long ctx, float cx, float cy, float size, Color c, float alpha) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, cx, cy - size * 1.6F);
        NanoVG.nvgBezierTo(ctx, cx + size * 0.2F, cy - size * 0.5F, cx + size, cy + size * 0.3F, cx, cy + size);
        NanoVG.nvgBezierTo(ctx, cx - size, cy + size * 0.3F, cx - size * 0.3F, cy - size * 0.5F, cx, cy - size * 1.6F);
        setColor(color, c, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgFill(ctx);
    }

    private static void note(long ctx, float cx, float cy, float size, Color c, float alpha) {
        setColor(color, c, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgEllipse(ctx, cx - size * 0.35F, cy + size * 0.55F, size * 0.55F, size * 0.38F);
        NanoVG.nvgFill(ctx);
        NanoVG.nvgStrokeColor(ctx, color);
        NanoVG.nvgStrokeWidth(ctx, size * 0.22F);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, cx + size * 0.12F, cy + size * 0.45F);
        NanoVG.nvgLineTo(ctx, cx + size * 0.12F, cy - size);
        NanoVG.nvgLineTo(ctx, cx + size, cy - size * 0.7F);
        NanoVG.nvgStroke(ctx);
    }

    private static void spiral(long ctx, float cx, float cy, float r, Color c,
                               float alpha, double time) {
        NanoVG.nvgBeginPath(ctx);
        for (int i = 0; i <= 32; i++) {
            float p = i / 32F;
            float a = (float) (p * Math.PI * 3D + time);
            float rr = r * p;
            float px = cx + (float) Math.cos(a) * rr;
            float py = cy + (float) Math.sin(a) * rr;
            if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
        }
        glowPath(ctx, c, 0.8F, alpha);
    }

    private static void gear(long ctx, float cx, float cy, float r, double rotation,
                             Color c, float alpha) {
        NanoVG.nvgBeginPath(ctx);
        for (int i = 0; i < 32; i++) {
            float a = (float) (i * Math.PI * 2D / 32D + rotation);
            float rr = i % 4 < 2 ? r : r * 0.75F;
            float px = cx + (float) Math.cos(a) * rr;
            float py = cy + (float) Math.sin(a) * rr;
            if (i == 0) NanoVG.nvgMoveTo(ctx, px, py); else NanoVG.nvgLineTo(ctx, px, py);
        }
        NanoVG.nvgClosePath(ctx);
        setColor(color, c, alpha);
        NanoVG.nvgStrokeColor(ctx, color);
        NanoVG.nvgStrokeWidth(ctx, 1F);
        NanoVG.nvgStroke(ctx);
        setColor(color, INK, alpha);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgCircle(ctx, cx, cy, r * 0.25F);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgFill(ctx);
    }

    private static void rose(long ctx, float cx, float cy, float r, Color c, float alpha) {
        for (int petal = 0; petal < 5; petal++) {
            float a = (float) (petal * Math.PI * 2D / 5D);
            setColor(color, c, alpha * 0.75F);
            NanoVG.nvgFillColor(ctx, color);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgCircle(ctx, cx + (float) Math.cos(a) * r * 0.45F,
                    cy + (float) Math.sin(a) * r * 0.45F, r * 0.55F);
            NanoVG.nvgFill(ctx);
        }
        glowCircle(ctx, cx, cy, r * 0.24F, new Color(255, 220, 140), alpha);
    }

    private static void triangle(long ctx, float cx, float cy, float r, Color c, float alpha) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgMoveTo(ctx, cx, cy - r);
        NanoVG.nvgLineTo(ctx, cx + r * 0.9F, cy + r * 0.7F);
        NanoVG.nvgLineTo(ctx, cx - r * 0.9F, cy + r * 0.7F);
        NanoVG.nvgClosePath(ctx);
        setColor(color, c, alpha);
        NanoVG.nvgFillColor(ctx, color);
        NanoVG.nvgFill(ctx);
    }

    private static float phase(double value, double period) {
        double p = (value % period) / period;
        return (float) (p < 0D ? p + 1D : p);
    }

    private static float hash(float value) {
        float x = (float) Math.sin(value * 127.1D + 311.7D) * 43758.5453F;
        return x - (float) Math.floor(x);
    }

    private static Color blend(Color a, Color b, float t) {
        t = Math.max(0F, Math.min(1F, t));
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    private static void setColor(NVGColor target, Color source, float alpha) {
        target.r(source.getRed() / 255F);
        target.g(source.getGreen() / 255F);
        target.b(source.getBlue() / 255F);
        target.a(Math.max(0F, Math.min(1F, alpha)));
    }
}
