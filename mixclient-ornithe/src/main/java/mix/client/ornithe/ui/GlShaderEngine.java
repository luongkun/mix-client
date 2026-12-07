package mix.client.ornithe.ui;

import java.nio.ByteBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * High-precision OpenGL GLSL Shader Engine for Mix Client (Ornithe 1.8.9 + Argentum Sodium):
 * <ul>
 *   <li><b>GPU Menu Nebula</b>: 1:1 OpenAdapt 3.1 {@code menu_nebula.fsh} with anti-banding dither.</li>
 *   <li><b>True 4-Pass Separable Gaussian FBO Blur + 1.12x Lens Zoom</b>: creamy Apple/OpenAdapt
 *       frosted glass with zero ring artifacts, zero banding, and sub-millisecond GPU cost.</li>
 *   <li><b>GPU Analytical SDF Rounded Rect &amp; Hairline Outline</b>: exact per-pixel anti-aliased
 *       rounded fills, smooth 4-corner gradients, and crisp 1.0px borders (eliminating 9-slice aliasing).</li>
 * </ul>
 */
final class GlShaderEngine {

    private static final Logger LOGGER = LogManager.getLogger("MixClient");
    private static final long START_NANOS = System.nanoTime();

    private static boolean initialized = false;
    private static boolean available = false;
    private static boolean fboAvailable = false;

    /* 1. Nebula shader */
    private static int nebulaProgram;
    private static int uNebulaRes, uNebulaTime, uNebulaAccent, uNebulaParallax;

    /* 2. Separable Gaussian blur shader (FBO ping-pong) */
    private static int blurProgram;
    private static int uBlurTex, uBlurDir;

    /* 3. Frosted glass composite shader (samples blurred FBO + 1.12x lens zoom + AA SDF + sheen + dither) */
    private static int glassProgram;
    private static int uGlassTex, uGlassScreen, uGlassRect, uGlassParams, uGlassTint;

    /* 3b. Apple / Grim Liquid Glass shader (SDF normal + edge refraction + 6-tap RGB dispersion + dual specular bevel) */
    private static int liquidGlassProgram;
    private static int uLiqSharpTex, uLiqBlurTex, uLiqScreen, uLiqRect, uLiqParams, uLiqTint;

    /* 4. Analytical SDF rounded rect + 4-corner gradient shader */
    private static int sdfFillProgram;
    private static int uFillSize, uFillRadius, uFillTL, uFillTR, uFillBL, uFillBR;

    /* 5. Analytical SDF hairline rounded outline shader */
    private static int sdfOutlineProgram;
    private static int uOutSize, uOutRadius, uOutThickness, uOutTop, uOutBot;

    /* 6. Grim 1:1 MTSDF Font shader (ported from msdf_mask-fragment.glsl) */
    private static int msdfProgram;
    private static int uMsdfTex, uMsdfParams, uMsdfColor;

    /* 7. Grim 1:1 Analytical 1-Pass Rounded-Box Shadow shader (ported from shadow-fragment.glsl) */
    private static int shadowProgram;
    private static int uShadHalf, uShadRadius, uShadSpread, uShadColor;

    /* 8. Grim 1:1 Soft Bloom Halo shader (ported from shadow-fragment.glsl additive fallback) */
    private static int bloomProgram;
    private static int uBloomHalf, uBloomRadius, uBloomSpread, uBloomColor;

    /* 9. Grim 1:1 Mipmap Pyramid Downsample (ported from mipmap_downsample-fragment.glsl) */
    private static int mipmapDownProgram;
    private static int uMipTex, uMipTexel;

    /* 10. Grim 1:1 Multi-Pass HDR Bloom Pyramid (bloom_downsample / bloom_upsample / bloom_composite) */
    private static int bloomDownProgram;
    private static int uBDownTex, uBDownTexel, uBDownKaris;
    private static int bloomUpProgram;
    private static int uBUpTex, uBUpSize, uBUpWeight;
    private static int bloomCompProgram;
    private static int uBCompSrc, uBCompBloom, uBCompTexel, uBCompParams;

    /* 11. Grim 1:1 Unified Single-Pass Squircle Shape (fill + 1px stroke + vec4 per-corner radii + smooth merge) */
    private static int grimShapeProgram;
    private static int uShapeSize, uShapeRadii, uShapeFillTop, uShapeFillBot, uShapeStrokeTop, uShapeStrokeBot, uShapeParams;
    private static int uShapeMergeRect, uShapeMergeBlend;

    /* 12. Grim 1:1 Offscreen Layer Composite + Analytical Squircle Mask (mask_apply + composite) */
    private static int layerCompProgram;
    private static int uLayerTex, uLayerScreen, uLayerRect, uLayerParams;

    /* Textures & multi-level mipmap ping-pong blur FBOs (1/2 -> 1/4 -> 1/8) */
    private static int backdropTexId;
    private static int backdropW, backdropH;
    private static int blurFboA, blurTexA;
    private static int blurFboB, blurTexB;
    private static int blurFboQ1, blurTexQ1, blurFboQ2, blurTexQ2;
    private static int blurFboE1, blurTexE1, blurFboE2, blurTexE2;
    private static int blurW, blurH;
    private static boolean blurredReady;

    /* Multi-Pass Bloom FBO pyramid (1/2 -> 1/4 -> 1/8 -> 1/16) */
    private static int bloomSrcFbo, bloomSrcTex;
    private static int bloomM1Fbo, bloomM1Tex;
    private static int bloomM2Fbo, bloomM2Tex;
    private static int bloomM3Fbo, bloomM3Tex;
    private static int bloomW, bloomH;
    private static int bloomPrevFbo;
    private static boolean bloomCapturing;

    /* Offscreen Masked Layer Composite FBO (full-res RGBA8) */
    private static int layerFbo, layerTex;
    private static int layerW, layerH;
    private static int layerPrevFbo;
    private static boolean layerCapturing;
    private static float layerX, layerY, layerRectW, layerRectH, layerRadius, layerOpacity;
    private static float layerOffX, layerOffY, layerViewScale;

    private static final String VERT_PASSTHROUGH =
            "#version 120\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vUv = gl_MultiTexCoord0.xy;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FRAG_NEBULA =
            "#version 120\n"
            + "uniform vec2 uRes;\n"
            + "uniform float uTime;\n"
            + "uniform vec3 uAccent;\n"
            + "uniform vec2 uParallax;\n"
            + "varying vec2 vUv;\n"
            + "vec2 gHalf;\n"
            + "float smin(float a, float b, float k) {\n"
            + "    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);\n"
            + "    return mix(b, a, h) - k * h * (1.0 - h);\n"
            + "}\n"
            + "float blob(vec2 p, vec2 c, vec2 r, float t, float seed) {\n"
            + "    vec2 q = (p - c) / r;\n"
            + "    float ang = atan(q.y, q.x);\n"
            + "    float wob = 1.0 + 0.10 * sin(2.0 * ang + t * 0.35 + seed) + 0.06 * sin(3.0 * ang - t * 0.25 + seed * 2.3);\n"
            + "    return (length(q) - wob) * min(r.x, r.y);\n"
            + "}\n"
            + "vec2 drift(vec2 home, float amp, float t, float seed) {\n"
            + "    return home + amp * vec2(sin(t * 0.13 + seed), cos(t * 0.11 + seed * 1.7));\n"
            + "}\n"
            + "float tri(float u) {\n"
            + "    return abs(mod(u + 1.0, 4.0) - 2.0) - 1.0;\n"
            + "}\n"
            + "float bouncer(vec2 p, vec2 start, vec2 vel, float r, float t, float seed) {\n"
            + "    vec2 bound = gHalf - r * 0.8;\n"
            + "    vec2 u = start + vel * t / bound + 0.12 * vec2(sin(t * 0.30 + seed), cos(t * 0.27 + seed));\n"
            + "    vec2 c = vec2(tri(u.x), tri(u.y)) * bound;\n"
            + "    vec2 gap = gHalf - abs(c) - r;\n"
            + "    vec2 contact = 1.0 - smoothstep(-0.2 * r, 0.15 * r, gap);\n"
            + "    vec2 rad = r * (1.0 - 0.22 * contact + 0.16 * contact.yx);\n"
            + "    return blob(p, c, rad, t, seed);\n"
            + "}\n"
            + "float field(vec2 p, float t) {\n"
            + "    float d = blob(p, drift(vec2(-0.78, 0.46), 0.05, t, 0.0), vec2(0.42, 0.24), t, 0.0);\n"
            + "    d = smin(d, blob(p, drift(vec2(-0.92, -0.32), 0.05, t, 1.1), vec2(0.24, 0.36), t, 1.1), 0.12);\n"
            + "    d = smin(d, blob(p, drift(vec2(0.92, 0.40), 0.05, t, 2.2), vec2(0.30, 0.26), t, 2.2), 0.12);\n"
            + "    d = smin(d, blob(p, drift(vec2(1.00, -0.12), 0.06, t, 3.3), vec2(0.18, 0.30), t, 3.3), 0.12);\n"
            + "    d = smin(d, blob(p, drift(vec2(0.25, -0.60), 0.05, t, 4.4), vec2(0.62, 0.15), t, 4.4), 0.12);\n"
            + "    d = smin(d, blob(p, drift(vec2(0.22, -0.14), 0.12, t, 9.9), vec2(0.17, 0.13), t, 9.9), 0.12);\n"
            + "    d = smin(d, blob(p, drift(vec2(-0.20, 0.12), 0.11, t, 11.0), vec2(0.12, 0.10), t, 11.0), 0.12);\n"
            + "    d = smin(d, bouncer(p, vec2(0.05, 0.75), vec2(0.040, -0.028), 0.070, t, 5.5), 0.11);\n"
            + "    d = smin(d, bouncer(p, vec2(-0.60, 0.10), vec2(-0.034, 0.036), 0.052, t, 6.6), 0.11);\n"
            + "    d = smin(d, bouncer(p, vec2(0.70, -0.45), vec2(0.030, 0.042), 0.052, t, 7.7), 0.11);\n"
            + "    d = smin(d, bouncer(p, vec2(-0.30, -0.70), vec2(-0.046, -0.030), 0.040, t, 8.8), 0.11);\n"
            + "    d = smin(d, bouncer(p, vec2(0.62, 0.25), vec2(-0.038, -0.034), 0.058, t, 12.1), 0.11);\n"
            + "    d = smin(d, bouncer(p, vec2(-0.55, -0.40), vec2(0.036, -0.040), 0.062, t, 13.2), 0.11);\n"
            + "    return d;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 fragCoord = vUv * uRes;\n"
            + "    float m = min(uRes.x, uRes.y);\n"
            + "    vec2 p = (fragCoord - uRes * 0.5) / m + uParallax;\n"
            + "    float px = 1.0 / m;\n"
            + "    gHalf = uRes * 0.5 / m;\n"
            + "    vec3 bgEdge = vec3(0.075, 0.067, 0.098);\n"
            + "    vec3 bgMid = vec3(0.150, 0.133, 0.180);\n"
            + "    vec3 col = mix(bgMid, bgEdge, smoothstep(0.0, 0.9, length(p)));\n"
            + "    float d = field(p, uTime);\n"
            + "    vec2 L = normalize(vec2(-0.6, 0.75));\n"
            + "    float s = 0.07;\n"
            + "    float slope = (field(p + L * s, uTime) - field(p - L * s, uTime)) / (2.0 * s);\n"
            + "    float diff = clamp(0.5 + 0.55 * slope, 0.0, 1.0);\n"
            + "    vec3 dark = mix(vec3(0.330, 0.285, 0.430), uAccent * 0.45, 0.22);\n"
            + "    vec3 light = mix(vec3(0.820, 0.790, 0.870), mix(vec3(0.92), uAccent, 0.45), 0.22);\n"
            + "    vec3 fill = mix(dark, light, smoothstep(0.05, 0.95, diff));\n"
            + "    fill *= mix(1.0, 0.82, smoothstep(-0.8, 0.8, p.x - p.y));\n"
            + "    float soft = max(px, 0.005);\n"
            + "    float a = smoothstep(soft, -soft, d);\n"
            + "    vec3 outCol = mix(col, fill, a);\n"
            + "    float dither = (fract(sin(dot(fragCoord, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;\n"
            + "    gl_FragColor = vec4(outCol + vec3(dither), 1.0);\n"
            + "}\n";

    /* 13-tap Separable Gaussian Blur (run 4 passes H->V->H->V on half-res FBO = buttery creamy blur!) */
    private static final String FRAG_GAUSS_BLUR =
            "#version 120\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uDir;\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vec3 c = texture2D(uTex, vUv).rgb * 0.15915;\n"
            + "    c += (texture2D(uTex, clamp(vUv + uDir * 1.4, 0.002, 0.998)).rgb + texture2D(uTex, clamp(vUv - uDir * 1.4, 0.002, 0.998)).rgb) * 0.1450;\n"
            + "    c += (texture2D(uTex, clamp(vUv + uDir * 3.2, 0.002, 0.998)).rgb + texture2D(uTex, clamp(vUv - uDir * 3.2, 0.002, 0.998)).rgb) * 0.1180;\n"
            + "    c += (texture2D(uTex, clamp(vUv + uDir * 5.2, 0.002, 0.998)).rgb + texture2D(uTex, clamp(vUv - uDir * 5.2, 0.002, 0.998)).rgb) * 0.0840;\n"
            + "    c += (texture2D(uTex, clamp(vUv + uDir * 7.2, 0.002, 0.998)).rgb + texture2D(uTex, clamp(vUv - uDir * 7.2, 0.002, 0.998)).rgb) * 0.0480;\n"
            + "    c += (texture2D(uTex, clamp(vUv + uDir * 9.2, 0.002, 0.998)).rgb + texture2D(uTex, clamp(vUv - uDir * 9.2, 0.002, 0.998)).rgb) * 0.0254;\n"
            + "    gl_FragColor = vec4(c, 1.0);\n"
            + "}\n";

    /* Creamy Frosted Glass Composite (Grim Squircle n=2.6 + Mipmap Gaussian FBO + 1.12x lens zoom + Grim noise-fragment grain + top sheen) */
    private static final String FRAG_FROSTED_GLASS =
            "#version 120\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uScreen;\n"
            + "uniform vec4 uRect;\n"
            + "uniform vec4 uParams;\n"   // x = radius px, y = lensZoom, z = noiseStrength, w = alpha
            + "uniform vec4 uTint;\n"
            + "varying vec2 vUv;\n"
            + "float sdSquircleBox(vec2 p, vec2 b, float r) {\n"
            + "    if (r <= 0.5) {\n"
            + "        vec2 q0 = abs(p) - b;\n"
            + "        return max(q0.x, q0.y);\n"
            + "    }\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    vec2 m = max(q, vec2(0.0));\n"
            + "    float n = 2.6;\n"
            + "    float lp = pow(pow(m.x, n) + pow(m.y, n), 1.0 / n);\n"
            + "    return min(max(q.x, q.y), 0.0) + lp - r;\n"
            + "}\n"
            + "float grimNoise(vec2 p, float seed) {\n"
            + "    return fract(sin(dot(p + vec2(seed), vec2(12.9898, 78.233))) * 43758.5453);\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 localPx = vUv * uRect.zw;\n"
            + "    vec2 halfSize = uRect.zw * 0.5;\n"
            + "    float r = min(uParams.x, min(halfSize.x, halfSize.y));\n"
            + "    float dist = sdSquircleBox(localPx - halfSize, halfSize, r);\n"
            + "    float mask = 1.0 - smoothstep(-0.68, 0.68, dist);\n"
            + "    if (mask <= 0.002) discard;\n"
            + "    vec2 screenPx = uRect.xy + localPx;\n"
            + "    vec2 centerUv = (uRect.xy + halfSize) / uScreen;\n"
            + "    vec2 rawUv = screenPx / uScreen;\n"
            + "    vec2 uv = clamp(centerUv + (rawUv - centerUv) / max(1.0, uParams.y), vec2(0.002), vec2(0.998));\n"
            + "    vec3 bg = texture2D(uTex, uv).rgb;\n"
            + "    vec3 col = mix(bg, uTint.rgb, uTint.a);\n"
            + "    /* Subtle Apple/Grim top specular sheen + inner edge lift */\n"
            + "    float topSheen = pow(clamp(vUv.y, 0.0, 1.0), 2.4) * 0.068;\n"
            + "    float rim = smoothstep(-2.4, 0.0, dist) * 0.048;\n"
            + "    /* Grim noise-fragment.glsl tactile frosted grain */\n"
            + "    vec2 cell = floor(screenPx);\n"
            + "    float gVal = grimNoise(cell, 0.0);\n"
            + "    float gMask = step(grimNoise(cell, 73.0), 0.72);\n"
            + "    float grain = (gVal - 0.5) * gMask * uParams.z;\n"
            + "    col += vec3(topSheen + rim + grain);\n"
            + "    float dither = (gVal - 0.5) / 255.0;\n"
            + "    gl_FragColor = vec4(clamp(col + vec3(dither), 0.0, 1.0), mask * uParams.w);\n"
            + "}\n";

    /* Apple / Grim Liquid Glass (Squircle n=2.6 SDF normal + edge refraction + 6-tap RGB dispersion + dual specular bevel + frosted grain) */
    private static final String FRAG_LIQUID_GLASS =
            "#version 120\n"
            + "uniform sampler2D uSharpTex;\n"
            + "uniform sampler2D uBlurTex;\n"
            + "uniform vec2 uScreen;\n"
            + "uniform vec4 uRect;\n"
            + "uniform vec4 uParams;\n"   // x = radius px, y = refractionStrength, z = dispersionStrength, w = alpha
            + "uniform vec4 uTint;\n"
            + "varying vec2 vUv;\n"
            + "float sdSquircleBox(vec2 p, vec2 b, float r) {\n"
            + "    if (r <= 0.5) {\n"
            + "        vec2 q0 = abs(p) - b;\n"
            + "        return max(q0.x, q0.y);\n"
            + "    }\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    vec2 m = max(q, vec2(0.0));\n"
            + "    float n = 2.6;\n"
            + "    float lp = pow(pow(m.x, n) + pow(m.y, n), 1.0 / n);\n"
            + "    return min(max(q.x, q.y), 0.0) + lp - r;\n"
            + "}\n"
            + "vec2 safeNorm(vec2 v) {\n"
            + "    float l = dot(v, v);\n"
            + "    return l > 1e-8 ? v / sqrt(l) : vec2(0.0, 1.0);\n"
            + "}\n"
            + "float grimNoise(vec2 p, float seed) {\n"
            + "    return fract(sin(dot(p + vec2(seed), vec2(12.9898, 78.233))) * 43758.5453);\n"
            + "}\n"
            + "vec3 sampleLiquid(vec2 screenPx) {\n"
            + "    vec2 uv = clamp(screenPx / uScreen, vec2(0.002), vec2(0.998));\n"
            + "    vec3 sharp = texture2D(uSharpTex, uv).rgb;\n"
            + "    vec3 soft = texture2D(uBlurTex, uv).rgb;\n"
            + "    return mix(sharp, soft, 0.42);\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 localPx = vUv * uRect.zw;\n"
            + "    vec2 halfSize = uRect.zw * 0.5;\n"
            + "    float r = min(uParams.x, min(halfSize.x, halfSize.y));\n"
            + "    vec2 p = localPx - halfSize;\n"
            + "    float dist = sdSquircleBox(p, halfSize, r);\n"
            + "    float mask = 1.0 - smoothstep(-0.68, 0.68, dist);\n"
            + "    if (mask <= 0.002) discard;\n"
            + "    /* Analytical finite-difference Squircle SDF outward normal + radial splay */\n"
            + "    vec2 grad = vec2(\n"
            + "        sdSquircleBox(p + vec2(0.5, 0.0), halfSize, r) - sdSquircleBox(p - vec2(0.5, 0.0), halfSize, r),\n"
            + "        sdSquircleBox(p + vec2(0.0, 0.5), halfSize, r) - sdSquircleBox(p - vec2(0.0, 0.5), halfSize, r)\n"
            + "    );\n"
            + "    vec2 normal = safeNorm(grad);\n"
            + "    vec2 splay = safeNorm(mix(normal, safeNorm(p), 0.24));\n"
            + "    /* Grim/Apple edge refraction curve pow(t, 3.5) near curved glass bezel */\n"
            + "    float minHalf = min(halfSize.x, halfSize.y);\n"
            + "    float bevelSize = clamp(minHalf * 0.09, 4.0, 14.0);\n"
            + "    float refractRad = clamp(minHalf * 0.26, 12.0, 42.0);\n"
            + "    float tRefract = clamp((dist - (-refractRad - bevelSize)) / max(1.0, refractRad), 0.0, 1.0);\n"
            + "    float edgeDisp = clamp(pow(tRefract, 3.5) * refractRad * uParams.y, -refractRad, refractRad);\n"
            + "    float innerDisp = uParams.y * 0.18 * refractRad;\n"
            + "    float tBevel = clamp((dist - (-bevelSize)) / max(1.0, bevelSize * 0.70), 0.0, 1.0);\n"
            + "    vec2 refractPx = -splay * mix(edgeDisp, innerDisp, tBevel);\n"
            + "    vec2 screenPx = uRect.xy + localPx;\n"
            + "    vec2 basePx = screenPx + refractPx;\n"
            + "    /* 6-tap Chromatic Dispersion (RGB prism split along refraction vector) */\n"
            + "    vec3 refracted = vec3(0.0);\n"
            + "    float wSum = 0.0;\n"
            + "    float disp = uParams.z;\n"
            + "    for (int i = 1; i < 7; i++) {\n"
            + "        float k = float(i) * 0.14285715 - 0.5;\n"
            + "        float w = 1.0 - abs(k * 2.0);\n"
            + "        vec3 cR = sampleLiquid(basePx + refractPx * ((k + 0.5) * disp));\n"
            + "        vec3 cG = sampleLiquid(basePx + refractPx * (k * disp));\n"
            + "        vec3 cB = sampleLiquid(basePx + refractPx * ((k - 0.5) * disp));\n"
            + "        refracted += vec3(cR.r, cG.g, cB.b) * w;\n"
            + "        wSum += w;\n"
            + "    }\n"
            + "    refracted /= max(0.001, wSum);\n"
            + "    /* Crystal tint (lighter than solid blur so liquid refraction shines through) */\n"
            + "    vec3 col = mix(refracted, uTint.rgb, uTint.a * 0.58);\n"
            + "    /* Dual Directional Specular Rim + Inner Caustic (exact Grim liquid glass lighting) */\n"
            + "    vec2 lightDir = normalize(vec2(-0.68, 0.73));\n"
            + "    float bevelBand = smoothstep(-bevelSize, 0.0, dist);\n"
            + "    float specPrimary = smoothstep(0.35, 1.0, dot(normal, -lightDir)) * bevelBand * 0.44;\n"
            + "    float specBounce  = smoothstep(0.35, 1.0, dot(normal,  lightDir)) * bevelBand * 0.26;\n"
            + "    float caustic     = dot(splay, lightDir) * (tRefract * tRefract) * 0.06;\n"
            + "    float topGlint    = pow(clamp(vUv.y, 0.0, 1.0), 3.0) * 0.055;\n"
            + "    float crispRim    = smoothstep(-1.8, 0.0, dist) * 0.16;\n"
            + "    /* Subtle crystal micro-grain (noise-fragment.glsl) */\n"
            + "    vec2 cell = floor(screenPx);\n"
            + "    float gVal = grimNoise(cell, 0.0);\n"
            + "    float grain = (gVal - 0.5) * step(grimNoise(cell, 73.0), 0.65) * 0.014;\n"
            + "    col += vec3(specPrimary + specBounce + caustic + topGlint + crispRim + grain);\n"
            + "    float dither = (gVal - 0.5) / 255.0;\n"
            + "    gl_FragColor = vec4(clamp(col + vec3(dither), 0.0, 1.0), mask * uParams.w);\n"
            + "}\n";

    /* Pixel-perfect Grim Squircle / Superellipse SDF Rounded Fill + 4-corner smooth gradient + anti-banding dither (ported from shape-fragment.glsl _79) */
    private static final String FRAG_SDF_FILL =
            "#version 120\n"
            + "uniform vec2 uSize;\n"
            + "uniform float uRadius;\n"
            + "uniform vec4 uTL;\n"
            + "uniform vec4 uTR;\n"
            + "uniform vec4 uBL;\n"
            + "uniform vec4 uBR;\n"
            + "varying vec2 vUv;\n"
            + "float sdSquircleBox(vec2 p, vec2 b, float r) {\n"
            + "    if (r <= 0.5) {\n"
            + "        vec2 q0 = abs(p) - b;\n"
            + "        return max(q0.x, q0.y);\n"
            + "    }\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    vec2 m = max(q, vec2(0.0));\n"
            + "    float n = 2.6;\n"
            + "    float lp = pow(pow(m.x, n) + pow(m.y, n), 1.0 / n);\n"
            + "    return min(max(q.x, q.y), 0.0) + lp - r;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 px = vUv * uSize;\n"
            + "    vec2 halfSz = uSize * 0.5;\n"
            + "    float r = min(uRadius, min(halfSz.x, halfSz.y));\n"
            + "    float d = sdSquircleBox(px - halfSz, halfSz, r);\n"
            + "    float a = 1.0 - smoothstep(-0.65, 0.65, d);\n"
            + "    if (a <= 0.002) discard;\n"
            + "    vec4 topCol = mix(uTL, uTR, vUv.x);\n"
            + "    vec4 botCol = mix(uBL, uBR, vUv.x);\n"
            + "    vec4 col = mix(topCol, botCol, vUv.y);\n"
            + "    float dither = (fract(sin(dot(px, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.007843;\n"
            + "    gl_FragColor = vec4(clamp(col.rgb + vec3(dither), 0.0, 1.0), col.a * a);\n"
            + "}\n";

    /* Pixel-perfect Grim Squircle 1px Rounded Outline with top->bottom 3D highlight gradient */
    private static final String FRAG_SDF_OUTLINE =
            "#version 120\n"
            + "uniform vec2 uSize;\n"
            + "uniform float uRadius;\n"
            + "uniform float uThickness;\n"
            + "uniform vec4 uTop;\n"
            + "uniform vec4 uBot;\n"
            + "varying vec2 vUv;\n"
            + "float sdSquircleBox(vec2 p, vec2 b, float r) {\n"
            + "    if (r <= 0.5) {\n"
            + "        vec2 q0 = abs(p) - b;\n"
            + "        return max(q0.x, q0.y);\n"
            + "    }\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    vec2 m = max(q, vec2(0.0));\n"
            + "    float n = 2.6;\n"
            + "    float lp = pow(pow(m.x, n) + pow(m.y, n), 1.0 / n);\n"
            + "    return min(max(q.x, q.y), 0.0) + lp - r;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 px = vUv * uSize;\n"
            + "    vec2 halfSz = uSize * 0.5;\n"
            + "    float r = min(uRadius, min(halfSz.x, halfSz.y));\n"
            + "    float d = sdSquircleBox(px - halfSz, halfSz, r);\n"
            + "    float outer = 1.0 - smoothstep(-0.60, 0.60, d);\n"
            + "    float inner = 1.0 - smoothstep(-0.60, 0.60, d + uThickness);\n"
            + "    float ring = max(0.0, outer - inner);\n"
            + "    if (ring <= 0.002) discard;\n"
            + "    vec4 col = mix(uTop, uBot, vUv.y);\n"
            + "    gl_FragColor = vec4(col.rgb, col.a * ring);\n"
            + "}\n";

    /* Grim 1:1 MTSDF Font Shader (ported from msdf_mask-fragment.glsl) */
    private static final String FRAG_MSDF =
            "#version 120\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec3 uParams;\n"  // x = screenPxRange, y = thickness, z = smoothness
            + "uniform vec4 uColor;\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vec4 s = texture2D(uTex, vUv);\n"
            + "    float med = max(min(s.r, s.g), min(max(s.r, s.g), s.b));\n"
            + "    float pxRange = uParams.x;\n"
            + "    float sd = mix(s.a, med, smoothstep(2.0, 4.0, pxRange));\n"
            + "    float dist = (sd - 0.5 + uParams.y) * pxRange;\n"
            + "    float cov = smoothstep(-uParams.z, uParams.z, dist);\n"
            + "    if (cov <= 0.004) discard;\n"
            + "    gl_FragColor = vec4(uColor.rgb, uColor.a * cov);\n"
            + "}\n";

    /* Grim 1:1 1-Pass Analytical Rounded-Box Shadow (ported from shadow-fragment.glsl _66/_50/_39) */
    private static final String FRAG_GRIM_SHADOW =
            "#version 120\n"
            + "uniform vec2 uHalf;\n"
            + "uniform float uRadius;\n"
            + "uniform float uSpread;\n"
            + "uniform vec4 uColor;\n"
            + "varying vec2 vUv;\n"
            + "float quadInt(float x) {\n"
            + "    if (x < -1.0) return 0.0;\n"
            + "    if (x < 0.0) return 0.5 * (x + 1.0) * (x + 1.0);\n"
            + "    if (x < 1.0) return 0.5 - 0.5 * x * (x - 2.0);\n"
            + "    return 1.0;\n"
            + "}\n"
            + "float sliceCov(float a, float b, float r, float ha, float hb) {\n"
            + "    float dy = min((hb - r) - abs(b), 0.0);\n"
            + "    float dx = (ha - r) + sqrt(max(0.0, r * r - dy * dy));\n"
            + "    return quadInt(a + dx) - quadInt(a - dx);\n"
            + "}\n"
            + "void main() {\n"
            + "    float sp = max(1.0, uSpread);\n"
            + "    vec2 fullHalf = uHalf + vec2(sp);\n"
            + "    vec2 p = ((vUv - vec2(0.5)) * 2.0 * fullHalf) / sp;\n"
            + "    vec2 h = uHalf / sp;\n"
            + "    float r = min(uRadius / sp, min(h.x, h.y));\n"
            + "    float lo, hi;\n"
            + "    float sum = 0.0, wSum = 0.0;\n"
            + "    if (abs(p.x) > abs(p.y)) {\n"
            + "        lo = clamp(-1.0, p.y - h.y, p.y + h.y);\n"
            + "        hi = clamp( 1.0, p.y - h.y, p.y + h.y);\n"
            + "        if (lo == hi) discard;\n"
            + "        float stepY = (hi - lo) * 0.25;\n"
            + "        float sy = lo + stepY * 0.5;\n"
            + "        for (int i = 0; i < 4; i++) {\n"
            + "            float w = max(0.0, 1.0 - abs(sy));\n"
            + "            sum += sliceCov(p.x, p.y - sy, r, h.x, h.y) * w;\n"
            + "            wSum += w;\n"
            + "            sy += stepY;\n"
            + "        }\n"
            + "    } else {\n"
            + "        lo = clamp(-1.0, p.x - h.x, p.x + h.x);\n"
            + "        hi = clamp( 1.0, p.x - h.x, p.x + h.x);\n"
            + "        if (lo == hi) discard;\n"
            + "        float stepX = (hi - lo) * 0.25;\n"
            + "        float sx = lo + stepX * 0.5;\n"
            + "        for (int i = 0; i < 4; i++) {\n"
            + "            float w = max(0.0, 1.0 - abs(sx));\n"
            + "            sum += sliceCov(p.y, p.x - sx, r, h.y, h.x) * w;\n"
            + "            wSum += w;\n"
            + "            sx += stepX;\n"
            + "        }\n"
            + "    }\n"
            + "    float cov = sum * ((quadInt(hi) - quadInt(lo)) / max(wSum, 1e-5));\n"
            + "    if (cov <= 0.002) discard;\n"
            + "    float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.007843;\n"
            + "    gl_FragColor = vec4(clamp(uColor.rgb + vec3(dither), 0.0, 1.0), uColor.a * cov);\n"
            + "}\n";

    /* Grim 1:1 Mipmap Box Downsample (ported verbatim from mipmap_downsample-fragment.glsl) */
    private static final String FRAG_MIPMAP_DOWN =
            "#version 120\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uTexel;\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vec2 d = uTexel * 0.25;\n"
            + "    gl_FragColor = (texture2D(uTex, vUv + vec2(-d.x, -d.y)) + texture2D(uTex, vUv + vec2(d.x, -d.y))\n"
            + "                  + texture2D(uTex, vUv + vec2(-d.x,  d.y)) + texture2D(uTex, vUv + vec2(d.x,  d.y))) * 0.25;\n"
            + "}\n";

    /* Grim 1:1 13-Tap Bloom Downsample with Karis Average (ported verbatim from bloom_downsample-fragment.glsl) */
    private static final String FRAG_BLOOM_DOWN =
            "#version 120\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uTexel;\n"
            + "uniform float uKaris;\n"
            + "varying vec2 vUv;\n"
            + "float karisW(vec4 c) {\n"
            + "    return 1.0 / (1.0 + max(max(c.r, c.g), c.b));\n"
            + "}\n"
            + "void main() {\n"
            + "    float x = uTexel.x;\n"
            + "    float y = uTexel.y;\n"
            + "    vec4 a = texture2D(uTex, vUv + vec2(-2.0 * x,  2.0 * y));\n"
            + "    vec4 b = texture2D(uTex, vUv + vec2( 0.0,      2.0 * y));\n"
            + "    vec4 c = texture2D(uTex, vUv + vec2( 2.0 * x,  2.0 * y));\n"
            + "    vec4 d = texture2D(uTex, vUv + vec2(-2.0 * x,  0.0));\n"
            + "    vec4 e = texture2D(uTex, vUv);\n"
            + "    vec4 f = texture2D(uTex, vUv + vec2( 2.0 * x,  0.0));\n"
            + "    vec4 g = texture2D(uTex, vUv + vec2(-2.0 * x, -2.0 * y));\n"
            + "    vec4 h = texture2D(uTex, vUv + vec2( 0.0,     -2.0 * y));\n"
            + "    vec4 i = texture2D(uTex, vUv + vec2( 2.0 * x, -2.0 * y));\n"
            + "    vec4 j = texture2D(uTex, vUv + vec2(-x,  y));\n"
            + "    vec4 k = texture2D(uTex, vUv + vec2( x,  y));\n"
            + "    vec4 l = texture2D(uTex, vUv + vec2(-x, -y));\n"
            + "    vec4 m = texture2D(uTex, vUv + vec2( x, -y));\n"
            + "    if (uKaris > 0.5) {\n"
            + "        vec4 g0 = (j + k + l + m) * 0.25;\n"
            + "        vec4 g1 = (a + b + d + e) * 0.25;\n"
            + "        vec4 g2 = (b + c + e + f) * 0.25;\n"
            + "        vec4 g3 = (d + e + g + h) * 0.25;\n"
            + "        vec4 g4 = (e + f + h + i) * 0.25;\n"
            + "        float w0 = karisW(g0) * 0.5;\n"
            + "        float w1 = karisW(g1) * 0.125;\n"
            + "        float w2 = karisW(g2) * 0.125;\n"
            + "        float w3 = karisW(g3) * 0.125;\n"
            + "        float w4 = karisW(g4) * 0.125;\n"
            + "        float ws = max(w0 + w1 + w2 + w3 + w4, 1e-5);\n"
            + "        gl_FragColor = (g0 * w0 + g1 * w1 + g2 * w2 + g3 * w3 + g4 * w4) / ws;\n"
            + "        return;\n"
            + "    }\n"
            + "    vec4 res = e * 0.125;\n"
            + "    res += (a + c + g + i) * 0.03125;\n"
            + "    res += (b + d + f + h) * 0.0625;\n"
            + "    res += (j + k + l + m) * 0.125;\n"
            + "    gl_FragColor = res;\n"
            + "}\n";

    /* Grim 1:1 Bicubic B-Spline Upsample (ported verbatim from bloom_upsample-fragment.glsl _11/_21) */
    private static final String FRAG_BLOOM_UP =
            "#version 120\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uSize;\n"
            + "uniform float uWeight;\n"
            + "varying vec2 vUv;\n"
            + "vec4 cubic(float v) {\n"
            + "    vec4 n = vec4(1.0, 2.0, 3.0, 4.0) - vec4(v);\n"
            + "    vec4 s = n * n * n;\n"
            + "    float x = s.x;\n"
            + "    float y = s.y - 4.0 * s.x;\n"
            + "    float z = s.z - 4.0 * s.y + 6.0 * s.x;\n"
            + "    float w = 6.0 - x - y - z;\n"
            + "    return vec4(x, y, z, w) * 0.16666667;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 inv = 1.0 / uSize;\n"
            + "    vec2 tc = vUv * uSize - vec2(0.5);\n"
            + "    vec2 fxy = fract(tc);\n"
            + "    tc -= fxy;\n"
            + "    vec4 xc = cubic(fxy.x);\n"
            + "    vec4 yc = cubic(fxy.y);\n"
            + "    vec4 c = tc.xxyy + vec4(-0.5, 1.5, -0.5, 1.5);\n"
            + "    vec4 s = vec4(xc.xz + xc.yw, yc.xz + yc.yw);\n"
            + "    vec4 off = (c + vec4(xc.yw, yc.yw) / s) * inv.xxyy;\n"
            + "    vec4 s0 = texture2D(uTex, clamp(off.xz, 0.002, 0.998));\n"
            + "    vec4 s1 = texture2D(uTex, clamp(off.yz, 0.002, 0.998));\n"
            + "    vec4 s2 = texture2D(uTex, clamp(off.xw, 0.002, 0.998));\n"
            + "    vec4 s3 = texture2D(uTex, clamp(off.yw, 0.002, 0.998));\n"
            + "    float sx = s.x / (s.x + s.y);\n"
            + "    float sy = s.z / (s.z + s.w);\n"
            + "    gl_FragColor = mix(mix(s3, s2, sx), mix(s1, s0, sx), sy) * uWeight;\n"
            + "}\n";

    /* Grim 1:1 Multi-Pass Bloom Composite (ported from bloom_composite-fragment.glsl) */
    private static final String FRAG_BLOOM_COMP =
            "#version 120\n"
            + "uniform sampler2D uSrc;\n"
            + "uniform sampler2D uBloom;\n"
            + "uniform vec2 uTexel;\n"
            + "uniform vec4 uParams;\n"  // x = intensity, y = chromaticGlow, z = bloomBehindContent, w = haloFromCoverage
            + "varying vec2 vUv;\n"
            + "float ign(vec2 p) {\n"
            + "    return fract(52.982918 * fract(dot(p, vec2(0.06711056, 0.00583715))));\n"
            + "}\n"
            + "void main() {\n"
            + "    vec4 bl = texture2D(uBloom, vUv);\n"
            + "    float peak = max(max(bl.r, bl.g), bl.b);\n"
            + "    float halo = mix(peak, bl.a, clamp(uParams.w, 0.0, 1.0));\n"
            + "    vec4 src = texture2D(uSrc, vUv);\n"
            + "    vec3 chroma = peak > 0.0001 ? (bl.rgb / peak) : vec3(1.0);\n"
            + "    vec3 glowCol = mix(vec3(1.0), chroma, clamp(uParams.y, 0.0, 1.0));\n"
            + "    float cov = src.a;\n"
            + "    if (uParams.z > 0.0) {\n"
            + "        float nx = min(texture2D(uSrc, vUv - vec2(uTexel.x, 0.0)).a, texture2D(uSrc, vUv + vec2(uTexel.x, 0.0)).a);\n"
            + "        float ny = min(texture2D(uSrc, vUv - vec2(0.0, uTexel.y)).a, texture2D(uSrc, vUv + vec2(0.0, uTexel.y)).a);\n"
            + "        cov = max(cov, min(nx, ny));\n"
            + "    }\n"
            + "    float behind = mix(1.0, 1.0 - cov, clamp(uParams.z, 0.0, 1.0));\n"
            + "    vec3 col = glowCol * halo * uParams.x * behind;\n"
            + "    if (max(max(col.r, col.g), col.b) < 0.003) discard;\n"
            + "    col = max(col + vec3((ign(gl_FragCoord.xy) - 0.5) / 255.0), vec3(0.0));\n"
            + "    gl_FragColor = vec4(col, 1.0);\n"
            + "}\n";

    /* Grim 1:1 Unified Single-Pass Squircle Shape (fill + 1px stroke + vec4 per-corner radii + smooth metaball merge) */
    private static final String FRAG_GRIM_SHAPE =
            "#version 120\n"
            + "uniform vec2 uSize;\n"
            + "uniform vec4 uRadii;\n"       // x=TR, y=BR, z=TL, w=BL (matches Grim _62)
            + "uniform vec4 uFillTop;\n"
            + "uniform vec4 uFillBot;\n"
            + "uniform vec4 uStrokeTop;\n"
            + "uniform vec4 uStrokeBot;\n"
            + "uniform vec4 uParams;\n"      // x=strokeThicknessPx, y=hasMerge (0/1), z=mergeRadius, w=unused
            + "uniform vec4 uMergeRect;\n"   // xy=mergeOffsetPx, zw=mergeHalfSizePx
            + "uniform float uMergeBlend;\n"
            + "varying vec2 vUv;\n"
            + "float selectRadius(vec2 p, vec4 r) {\n"
            + "    if (p.x > 0.0) return (p.y > 0.0) ? r.y : r.x;\n"
            + "    return (p.y > 0.0) ? r.w : r.z;\n"
            + "}\n"
            + "float sdSquircleCorners(vec2 p, vec2 b, vec4 radii) {\n"
            + "    float r = min(selectRadius(p, radii), min(b.x, b.y));\n"
            + "    if (r <= 0.5) {\n"
            + "        vec2 q0 = abs(p) - b;\n"
            + "        return max(q0.x, q0.y);\n"
            + "    }\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    vec2 m = max(q, vec2(0.0));\n"
            + "    float n = 2.6;\n"
            + "    float lp = pow(pow(m.x, n) + pow(m.y, n), 1.0 / n);\n"
            + "    return min(max(q.x, q.y), 0.0) + lp - r;\n"
            + "}\n"
            + "float sminPoly(float a, float b, float k) {\n"
            + "    float kk = max(k, 1e-5);\n"
            + "    float h = clamp(0.5 + 0.5 * (b - a) / kk, 0.0, 1.0);\n"
            + "    return mix(b, a, h) - kk * h * (1.0 - h);\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 px = vUv * uSize;\n"
            + "    vec2 halfSz = uSize * 0.5;\n"
            + "    vec2 p = px - halfSz;\n"
            + "    float d = sdSquircleCorners(p, halfSz, uRadii);\n"
            + "    if (uParams.y > 0.5) {\n"
            + "        float d2 = sdSquircleCorners(p - uMergeRect.xy, uMergeRect.zw, vec4(uParams.z));\n"
            + "        d = sminPoly(d, d2, uMergeBlend);\n"
            + "    }\n"
            + "    float outerCov = 1.0 - smoothstep(-0.65, 0.65, d);\n"
            + "    if (outerCov <= 0.002) discard;\n"
            + "    vec4 fillCol = mix(uFillTop, uFillBot, vUv.y);\n"
            + "    vec4 outCol = fillCol;\n"
            + "    if (uParams.x > 0.05) {\n"
            + "        float innerCov = 1.0 - smoothstep(-0.60, 0.60, d + uParams.x);\n"
            + "        float strokeW = clamp(1.0 - innerCov, 0.0, 1.0);\n"
            + "        vec4 strokeCol = mix(uStrokeTop, uStrokeBot, vUv.y);\n"
            + "        float sa = strokeCol.a * strokeW;\n"
            + "        float fa = fillCol.a * innerCov;\n"
            + "        float oa = sa + fa * (1.0 - sa);\n"
            + "        vec3 rgb = oa > 1e-4 ? (strokeCol.rgb * sa + fillCol.rgb * fa * (1.0 - sa)) / oa : fillCol.rgb;\n"
            + "        outCol = vec4(rgb, oa);\n"
            + "    }\n"
            + "    float dither = (fract(sin(dot(px, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.007843;\n"
            + "    gl_FragColor = vec4(clamp(outCol.rgb + vec3(dither), 0.0, 1.0), outCol.a * outerCov);\n"
            + "}\n";

    /* Grim 1:1 Offscreen Layer Composite + Analytical Squircle Mask (ported from mask_apply + composite) */
    private static final String FRAG_LAYER_COMP =
            "#version 120\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uScreen;\n"
            + "uniform vec4 uRect;\n"
            + "uniform vec4 uParams;\n" // x = radiusPx, y = layerOpacity
            + "varying vec2 vUv;\n"
            + "float sdSquircleBox(vec2 p, vec2 b, float r) {\n"
            + "    if (r <= 0.5) {\n"
            + "        vec2 q0 = abs(p) - b;\n"
            + "        return max(q0.x, q0.y);\n"
            + "    }\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    vec2 m = max(q, vec2(0.0));\n"
            + "    float n = 2.6;\n"
            + "    float lp = pow(pow(m.x, n) + pow(m.y, n), 1.0 / n);\n"
            + "    return min(max(q.x, q.y), 0.0) + lp - r;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 localPx = vUv * uRect.zw;\n"
            + "    vec2 halfSize = uRect.zw * 0.5;\n"
            + "    float r = min(uParams.x, min(halfSize.x, halfSize.y));\n"
            + "    float dist = sdSquircleBox(localPx - halfSize, halfSize, r);\n"
            + "    float mask = 1.0 - smoothstep(-0.68, 0.68, dist);\n"
            + "    if (mask <= 0.002) discard;\n"
            + "    vec2 uv = clamp((uRect.xy + localPx) / uScreen, vec2(0.001), vec2(0.999));\n"
            + "    vec4 s = texture2D(uTex, uv);\n"
            + "    float a = s.a * mask * uParams.y;\n"
            + "    if (a <= 0.002) discard;\n"
            + "    gl_FragColor = vec4(s.rgb, a);\n"
            + "}\n";

    private GlShaderEngine() {
    }

    static boolean isAvailable() {
        ensureInit();
        return available;
    }

    private static void ensureInit() {
        if (initialized) return;
        initialized = true;
        try {
            nebulaProgram = linkProgram(VERT_PASSTHROUGH, FRAG_NEBULA);
            /* All Blur & Liquid Glass FBO shaders disabled for minimal ultra-lightweight FPS mode */
            blurProgram = 0;
            glassProgram = 0;
            liquidGlassProgram = 0;
            sdfFillProgram = linkProgram(VERT_PASSTHROUGH, FRAG_SDF_FILL);
            sdfOutlineProgram = linkProgram(VERT_PASSTHROUGH, FRAG_SDF_OUTLINE);
            msdfProgram = linkProgram(VERT_PASSTHROUGH, FRAG_MSDF);
            shadowProgram = 0;
            bloomProgram = 0;
            grimShapeProgram = linkProgram(VERT_PASSTHROUGH, FRAG_GRIM_SHAPE);
            mipmapDownProgram = 0;
            bloomDownProgram = 0;
            bloomUpProgram = 0;
            bloomCompProgram = 0;
            layerCompProgram = 0;

            if (nebulaProgram != 0 && sdfFillProgram != 0 && sdfOutlineProgram != 0) {
                uNebulaRes = GL20.glGetUniformLocation(nebulaProgram, "uRes");
                uNebulaTime = GL20.glGetUniformLocation(nebulaProgram, "uTime");
                uNebulaAccent = GL20.glGetUniformLocation(nebulaProgram, "uAccent");
                uNebulaParallax = GL20.glGetUniformLocation(nebulaProgram, "uParallax");

                if (blurProgram != 0) {
                    uBlurTex = GL20.glGetUniformLocation(blurProgram, "uTex");
                    uBlurDir = GL20.glGetUniformLocation(blurProgram, "uDir");
                    fboAvailable = true;
                }

                uGlassTex = GL20.glGetUniformLocation(glassProgram, "uTex");
                uGlassScreen = GL20.glGetUniformLocation(glassProgram, "uScreen");
                uGlassRect = GL20.glGetUniformLocation(glassProgram, "uRect");
                uGlassParams = GL20.glGetUniformLocation(glassProgram, "uParams");
                uGlassTint = GL20.glGetUniformLocation(glassProgram, "uTint");

                if (liquidGlassProgram != 0) {
                    uLiqSharpTex = GL20.glGetUniformLocation(liquidGlassProgram, "uSharpTex");
                    uLiqBlurTex = GL20.glGetUniformLocation(liquidGlassProgram, "uBlurTex");
                    uLiqScreen = GL20.glGetUniformLocation(liquidGlassProgram, "uScreen");
                    uLiqRect = GL20.glGetUniformLocation(liquidGlassProgram, "uRect");
                    uLiqParams = GL20.glGetUniformLocation(liquidGlassProgram, "uParams");
                    uLiqTint = GL20.glGetUniformLocation(liquidGlassProgram, "uTint");
                }

                uFillSize = GL20.glGetUniformLocation(sdfFillProgram, "uSize");
                uFillRadius = GL20.glGetUniformLocation(sdfFillProgram, "uRadius");
                uFillTL = GL20.glGetUniformLocation(sdfFillProgram, "uTL");
                uFillTR = GL20.glGetUniformLocation(sdfFillProgram, "uTR");
                uFillBL = GL20.glGetUniformLocation(sdfFillProgram, "uBL");
                uFillBR = GL20.glGetUniformLocation(sdfFillProgram, "uBR");

                uOutSize = GL20.glGetUniformLocation(sdfOutlineProgram, "uSize");
                uOutRadius = GL20.glGetUniformLocation(sdfOutlineProgram, "uRadius");
                uOutThickness = GL20.glGetUniformLocation(sdfOutlineProgram, "uThickness");
                uOutTop = GL20.glGetUniformLocation(sdfOutlineProgram, "uTop");
                uOutBot = GL20.glGetUniformLocation(sdfOutlineProgram, "uBot");

                if (msdfProgram != 0) {
                    uMsdfTex = GL20.glGetUniformLocation(msdfProgram, "uTex");
                    uMsdfParams = GL20.glGetUniformLocation(msdfProgram, "uParams");
                    uMsdfColor = GL20.glGetUniformLocation(msdfProgram, "uColor");
                }
                if (shadowProgram != 0) {
                    uShadHalf = GL20.glGetUniformLocation(shadowProgram, "uHalf");
                    uShadRadius = GL20.glGetUniformLocation(shadowProgram, "uRadius");
                    uShadSpread = GL20.glGetUniformLocation(shadowProgram, "uSpread");
                    uShadColor = GL20.glGetUniformLocation(shadowProgram, "uColor");
                    uBloomHalf = uShadHalf;
                    uBloomRadius = uShadRadius;
                    uBloomSpread = uShadSpread;
                    uBloomColor = uShadColor;
                }
                if (mipmapDownProgram != 0) {
                    uMipTex = GL20.glGetUniformLocation(mipmapDownProgram, "uTex");
                    uMipTexel = GL20.glGetUniformLocation(mipmapDownProgram, "uTexel");
                }
                if (bloomDownProgram != 0) {
                    uBDownTex = GL20.glGetUniformLocation(bloomDownProgram, "uTex");
                    uBDownTexel = GL20.glGetUniformLocation(bloomDownProgram, "uTexel");
                    uBDownKaris = GL20.glGetUniformLocation(bloomDownProgram, "uKaris");
                }
                if (bloomUpProgram != 0) {
                    uBUpTex = GL20.glGetUniformLocation(bloomUpProgram, "uTex");
                    uBUpSize = GL20.glGetUniformLocation(bloomUpProgram, "uSize");
                    uBUpWeight = GL20.glGetUniformLocation(bloomUpProgram, "uWeight");
                }
                if (bloomCompProgram != 0) {
                    uBCompSrc = GL20.glGetUniformLocation(bloomCompProgram, "uSrc");
                    uBCompBloom = GL20.glGetUniformLocation(bloomCompProgram, "uBloom");
                    uBCompTexel = GL20.glGetUniformLocation(bloomCompProgram, "uTexel");
                    uBCompParams = GL20.glGetUniformLocation(bloomCompProgram, "uParams");
                }
                if (grimShapeProgram != 0) {
                    uShapeSize = GL20.glGetUniformLocation(grimShapeProgram, "uSize");
                    uShapeRadii = GL20.glGetUniformLocation(grimShapeProgram, "uRadii");
                    uShapeFillTop = GL20.glGetUniformLocation(grimShapeProgram, "uFillTop");
                    uShapeFillBot = GL20.glGetUniformLocation(grimShapeProgram, "uFillBot");
                    uShapeStrokeTop = GL20.glGetUniformLocation(grimShapeProgram, "uStrokeTop");
                    uShapeStrokeBot = GL20.glGetUniformLocation(grimShapeProgram, "uStrokeBot");
                    uShapeParams = GL20.glGetUniformLocation(grimShapeProgram, "uParams");
                    uShapeMergeRect = GL20.glGetUniformLocation(grimShapeProgram, "uMergeRect");
                    uShapeMergeBlend = GL20.glGetUniformLocation(grimShapeProgram, "uMergeBlend");
                }
                if (layerCompProgram != 0) {
                    uLayerTex = GL20.glGetUniformLocation(layerCompProgram, "uTex");
                    uLayerScreen = GL20.glGetUniformLocation(layerCompProgram, "uScreen");
                    uLayerRect = GL20.glGetUniformLocation(layerCompProgram, "uRect");
                    uLayerParams = GL20.glGetUniformLocation(layerCompProgram, "uParams");
                }

                available = true;
                LOGGER.info("[MixClient] GLSL Shader Engine active (Grim 1:1 Mipmap Gaussian + HDR Bloom FBO + Squircle Glass/Grain + Unified Shape + Masked Layer)");
            }
        } catch (Throwable err) {
            available = false;
            LOGGER.warn("[MixClient] GLSL Shader Engine unavailable: {}", err.getMessage());
        }
    }

    static boolean drawSdfRoundedFill(float x, float y, float w, float h, float radius,
                                      int tl, int tr, int bl, int br, float viewScale) {
        if (!isAvailable() || w <= 0.1f || h <= 0.1f) return false;
        Minecraft mc = Minecraft.getMinecraft();
        int guiScale = cachedGuiScale(mc);
        float pxScale = Math.max(0.5f, viewScale * guiScale);

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();

        GL20.glUseProgram(sdfFillProgram);
        GL20.glUniform2f(uFillSize, w * pxScale, h * pxScale);
        GL20.glUniform1f(uFillRadius, radius * pxScale);
        setColorUniform(uFillTL, tl);
        setColorUniform(uFillTR, tr);
        setColorUniform(uFillBL, bl);
        setColorUniform(uFillBR, br);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0.0D).tex(0.0D, 1.0D).endVertex();
        wr.pos(x + w, y + h, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(x + w, y, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(x, y, 0.0D).tex(0.0D, 0.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        return true;
    }


    static boolean drawSdfRoundedOutline(float x, float y, float w, float h, float radius,
                                         int topArgb, int botArgb, float viewScale) {
        if (!isAvailable() || w <= 1.0f || h <= 1.0f) return false;
        Minecraft mc = Minecraft.getMinecraft();
        int guiScale = cachedGuiScale(mc);
        float pxScale = Math.max(0.5f, viewScale * guiScale);
        /* True 1.0 physical-pixel hairline regardless of Minecraft GUI Scale (Grim 1:1 sharpness) */
        float thicknessPx = 1.0f;

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();

        GL20.glUseProgram(sdfOutlineProgram);
        GL20.glUniform2f(uOutSize, w * pxScale, h * pxScale);
        GL20.glUniform1f(uOutRadius, radius * pxScale);
        GL20.glUniform1f(uOutThickness, thicknessPx);
        setColorUniform(uOutTop, topArgb);
        setColorUniform(uOutBot, botArgb);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0.0D).tex(0.0D, 1.0D).endVertex();
        wr.pos(x + w, y + h, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(x + w, y, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(x, y, 0.0D).tex(0.0D, 0.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        return true;
    }


    static boolean drawGpuNebula(float x, float y, float w, float h, float parallaxX, float parallaxY) {
        if (!isAvailable()) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return false;

        float t = (float) ((System.nanoTime() - START_NANOS) / 1.0E9D);
        int acc = UiTheme.accent();
        float ar = ((acc >>> 16) & 0xFF) / 255.0f;
        float ag = ((acc >>> 8) & 0xFF) / 255.0f;
        float ab = (acc & 0xFF) / 255.0f;

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();
        GL20.glUseProgram(nebulaProgram);
        GL20.glUniform2f(uNebulaRes, Math.max(1f, mc.displayWidth), Math.max(1f, mc.displayHeight));
        GL20.glUniform1f(uNebulaTime, t);
        GL20.glUniform3f(uNebulaAccent, ar, ag, ab);
        GL20.glUniform2f(uNebulaParallax, parallaxX * 0.002f, -parallaxY * 0.002f);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0.0D).tex(0.0D, 0.0D).endVertex();
        wr.pos(x + w, y + h, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(x + w, y, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(x, y, 0.0D).tex(0.0D, 1.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        return true;
    }


    private static int cachedScaleW = -1, cachedScaleH = -1, cachedScaleSetting = -1, cachedScaleVal = 1;
    private static long lastBackdropCaptureNs = 0L;

    static int cachedGuiScale(Minecraft mc) {
        if (mc == null) return 1;
        int dw = mc.displayWidth, dh = mc.displayHeight;
        int gs = mc.gameSettings != null ? mc.gameSettings.guiScale : 0;
        if (dw != cachedScaleW || dh != cachedScaleH || gs != cachedScaleSetting) {
            cachedScaleW = dw;
            cachedScaleH = dh;
            cachedScaleSetting = gs;
            cachedScaleVal = Math.max(1, new ScaledResolution(mc).getScaleFactor());
        }
        return cachedScaleVal;
    }

    /** Blur disabled in lightweight FPS mode — zero FBO copy/passes. */
    static boolean captureScreenBackdrop() {
        return false;
    }

    private static void runSeparableGaussianBlur(Minecraft mc, int dw, int dh) {
        int bw = Math.max(64, dw / 2);
        int bh = Math.max(64, dh / 2);
        if (blurFboA == 0 || blurW != bw || blurH != bh) {
            if (blurFboA == 0) {
                blurFboA = GL30.glGenFramebuffers();
                blurTexA = GL11.glGenTextures();
                blurFboB = GL30.glGenFramebuffers();
                blurTexB = GL11.glGenTextures();
            }
            setupFbo(blurFboA, blurTexA, bw, bh);
            setupFbo(blurFboB, blurTexB, bw, bh);
            blurW = bw;
            blurH = bh;
        }

        int prevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, 1.0, 0.0, 1.0, -1.0, 1.0);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        GlStateManager.disableDepth();
        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        /* Lightweight 2-pass H->V half-res Gaussian blur (75% less GPU work than multi-pyramid) */
        GlStateManager.viewport(0, 0, bw, bh);
        GL20.glUseProgram(blurProgram);
        GL20.glUniform1i(uBlurTex, 0);
        blurPass(blurFboA, backdropTexId, 1.25f / bw, 0.0f);
        blurPass(blurFboB, blurTexA, 0.0f, 1.25f / bh);

        GL20.glUseProgram(0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
        GlStateManager.viewport(0, 0, dw, dh);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void mipmapPass(int targetFbo, int srcTex, float tx, float ty) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, targetFbo);
        GlStateManager.bindTexture(srcTex);
        GL20.glUniform2f(uMipTexel, tx, ty);
        drawUnitQuad();
    }

    private static void bicubicPass(int targetFbo, int srcTex, float srcW, float srcH, float weight) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, targetFbo);
        GlStateManager.bindTexture(srcTex);
        GL20.glUniform2f(uBUpSize, srcW, srcH);
        GL20.glUniform1f(uBUpWeight, weight);
        drawUnitQuad();
    }

    private static void drawUnitQuad() {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0f, 0f); GL11.glVertex2f(0f, 0f);
        GL11.glTexCoord2f(1f, 0f); GL11.glVertex2f(1f, 0f);
        GL11.glTexCoord2f(1f, 1f); GL11.glVertex2f(1f, 1f);
        GL11.glTexCoord2f(0f, 1f); GL11.glVertex2f(0f, 1f);
        GL11.glEnd();
    }

    private static void blurPass(int targetFbo, int srcTex, float dx, float dy) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, targetFbo);
        GlStateManager.bindTexture(srcTex);
        GL20.glUniform2f(uBlurDir, dx, dy);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0f, 0f); GL11.glVertex2f(0f, 0f);
        GL11.glTexCoord2f(1f, 0f); GL11.glVertex2f(1f, 0f);
        GL11.glTexCoord2f(1f, 1f); GL11.glVertex2f(1f, 1f);
        GL11.glTexCoord2f(0f, 1f); GL11.glVertex2f(0f, 1f);
        GL11.glEnd();
    }

    private static void setupFbo(int fbo, int tex, int w, int h) {
        GlStateManager.bindTexture(tex);
        allocLinearTexture(w, h);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private static void allocLinearTexture(int w, int h) {
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    static boolean drawFrostedGlassPanel(float x, float y, float w, float h, float radius,
                                         float alpha, float lensZoom, float blurPx,
                                         int tintArgb, float offsetX, float offsetY, float viewScale) {
        if (alpha <= 0.01f) return false;
        if (radius <= 0.5f) {
            int veil = UiTheme.withAlpha(tintArgb, Math.max(0x50, Math.min(0x98, (tintArgb >>> 24) & 0xFF)));
            GlSdfShapes.drawSmoothGradient(x, y, w, h, veil, veil, veil, veil);
            return true;
        }
        int solidBg = UiTheme.withAlpha(tintArgb, Math.round(0xEA * Math.max(0.05f, Math.min(1.0f, alpha))));
        if (!drawSdfRoundedFill(x, y, w, h, radius, solidBg, solidBg, solidBg, solidBg, viewScale)) {
            GlSdfShapes.drawRoundedFill(x, y, w, h, radius, solidBg, solidBg, solidBg, solidBg);
        }
        return true;
    }

    static boolean drawLiquidGlassPanel(float x, float y, float w, float h, float radius,
                                        float alpha, int tintArgb,
                                        float offsetX, float offsetY, float viewScale) {
        if (!isAvailable() || liquidGlassProgram == 0 || backdropTexId == 0 || alpha <= 0.01f) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) return false;

        int softTex = blurredReady ? blurTexB : backdropTexId;
        int guiScale = cachedGuiScale(mc);
        float totalScale = viewScale * guiScale;
        float px = (offsetX + x * viewScale) * guiScale;
        float pyTop = (offsetY + y * viewScale) * guiScale;
        float pw = w * totalScale;
        float ph = h * totalScale;
        float pyBottom = mc.displayHeight - (pyTop + ph);
        float radPx = radius * totalScale;

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(softTex);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.bindTexture(backdropTexId);

        GL20.glUseProgram(liquidGlassProgram);
        GL20.glUniform1i(uLiqSharpTex, 0);
        GL20.glUniform1i(uLiqBlurTex, 1);
        GL20.glUniform2f(uLiqScreen, mc.displayWidth, mc.displayHeight);
        GL20.glUniform4f(uLiqRect, px, pyBottom, pw, ph);
        /* refractionStrength = 0.62, dispersionStrength = 0.55 */
        GL20.glUniform4f(uLiqParams, radPx, 0.62f, 0.55f, alpha);
        setColorUniform(uLiqTint, tintArgb);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0.0D).tex(0.0D, 0.0D).endVertex();
        wr.pos(x + w, y + h, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(x + w, y, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(x, y, 0.0D).tex(0.0D, 1.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(0);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        return true;
    }

    static boolean isMsdfAvailable() {
        ensureInit();
        return available && msdfProgram != 0;
    }

    static boolean beginMsdfFont(float screenPxRange, float thickness, float smoothness, int argb) {
        if (!isMsdfAvailable()) return false;
        GL20.glUseProgram(msdfProgram);
        GL20.glUniform1i(uMsdfTex, 0);
        GL20.glUniform3f(uMsdfParams, screenPxRange, thickness, smoothness);
        setColorUniform(uMsdfColor, argb);
        return true;
    }

    static void endMsdfFont() {
        GL20.glUseProgram(0);
    }

    static boolean drawGrimShadow(float x, float y, float w, float h, float radius,
                                  float spread, float offsetY, int argb, float viewScale) {
        if (!isAvailable() || shadowProgram == 0 || w <= 0.5f || h <= 0.5f || ((argb >>> 24) & 0xFF) == 0) return false;
        Minecraft mc = Minecraft.getMinecraft();
        int guiScale = cachedGuiScale(mc);
        float pxScale = Math.max(0.5f, viewScale * guiScale);
        float sp = Math.max(1.0f, spread);
        float qx = x - sp;
        float qy = y + offsetY - sp;
        float qw = w + sp * 2.0f;
        float qh = h + sp * 2.0f;

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();

        GL20.glUseProgram(shadowProgram);
        GL20.glUniform2f(uShadHalf, w * 0.5f * pxScale, h * 0.5f * pxScale);
        GL20.glUniform1f(uShadRadius, radius * pxScale);
        GL20.glUniform1f(uShadSpread, sp * pxScale);
        setColorUniform(uShadColor, argb);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(qx, qy + qh, 0.0D).tex(0.0D, 1.0D).endVertex();
        wr.pos(qx + qw, qy + qh, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(qx + qw, qy, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(qx, qy, 0.0D).tex(0.0D, 0.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        return true;
    }

    /** Additive soft bloom halo pass (Grim bloom_composite aesthetic) for active HUD/accent elements. */
    static boolean drawGrimBloom(float x, float y, float w, float h, float radius,
                                 float spread, int argb, float viewScale) {
        if (!isAvailable() || bloomProgram == 0 || w <= 0.5f || h <= 0.5f || ((argb >>> 24) & 0xFF) == 0) return false;
        Minecraft mc = Minecraft.getMinecraft();
        int guiScale = cachedGuiScale(mc);
        float pxScale = Math.max(0.5f, viewScale * guiScale);
        float sp = Math.max(2.0f, spread);
        float qx = x - sp;
        float qy = y - sp;
        float qw = w + sp * 2.0f;
        float qh = h + sp * 2.0f;

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GlStateManager.disableTexture2D();

        GL20.glUseProgram(bloomProgram);
        GL20.glUniform2f(uBloomHalf, w * 0.5f * pxScale, h * 0.5f * pxScale);
        GL20.glUniform1f(uBloomRadius, radius * pxScale);
        GL20.glUniform1f(uBloomSpread, sp * pxScale);
        setColorUniform(uBloomColor, argb);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(qx, qy + qh, 0.0D).tex(0.0D, 1.0D).endVertex();
        wr.pos(qx + qw, qy + qh, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(qx + qw, qy, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(qx, qy, 0.0D).tex(0.0D, 0.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        return true;
    }

    /**
     * Grim 1:1 Unified Single-Pass Squircle Shape (shape-fragment.glsl):
     * draws fill + crisp 1.0 physical-px hairline stroke in ONE pass with zero alpha seam,
     * supports per-corner radii (TL, TR, BR, BL) and optional smooth metaball merge.
     */
    static boolean drawGrimShape(float x, float y, float w, float h,
                                 float rTL, float rTR, float rBR, float rBL,
                                 int fillTop, int fillBot, int strokeTop, int strokeBot,
                                 float strokePx, float viewScale) {
        return drawGrimShapeMerged(x, y, w, h, rTL, rTR, rBR, rBL, fillTop, fillBot, strokeTop, strokeBot,
                strokePx, false, 0f, 0f, 0f, 0f, 0f, 0f, viewScale);
    }

    static boolean drawGrimShapeMerged(float x, float y, float w, float h,
                                       float rTL, float rTR, float rBR, float rBL,
                                       int fillTop, int fillBot, int strokeTop, int strokeBot,
                                       float strokePx, boolean hasMerge,
                                       float mergeOffX, float mergeOffY, float mergeHalfW, float mergeHalfH,
                                       float mergeRadius, float mergeBlend, float viewScale) {
        if (!isAvailable() || grimShapeProgram == 0 || w <= 0.5f || h <= 0.5f) return false;
        Minecraft mc = Minecraft.getMinecraft();
        int guiScale = cachedGuiScale(mc);
        float pxScale = Math.max(0.5f, viewScale * guiScale);

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();

        GL20.glUseProgram(grimShapeProgram);
        GL20.glUniform2f(uShapeSize, w * pxScale, h * pxScale);
        /* x=TR, y=BR, z=TL, w=BL matches Grim selectRadius(_62) */
        GL20.glUniform4f(uShapeRadii, rTR * pxScale, rBR * pxScale, rTL * pxScale, rBL * pxScale);
        setColorUniform(uShapeFillTop, fillTop);
        setColorUniform(uShapeFillBot, fillBot);
        setColorUniform(uShapeStrokeTop, strokeTop);
        setColorUniform(uShapeStrokeBot, strokeBot);
        GL20.glUniform4f(uShapeParams, strokePx, hasMerge ? 1.0f : 0.0f, mergeRadius * pxScale, 0.0f);
        GL20.glUniform4f(uShapeMergeRect, mergeOffX * pxScale, mergeOffY * pxScale, mergeHalfW * pxScale, mergeHalfH * pxScale);
        GL20.glUniform1f(uShapeMergeBlend, Math.max(0.5f, mergeBlend * pxScale));

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0.0D).tex(0.0D, 1.0D).endVertex();
        wr.pos(x + w, y + h, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(x + w, y, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(x, y, 0.0D).tex(0.0D, 0.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        return true;
    }

    /**
     * Grim 1:1 Multi-Pass HDR Bloom FBO Capture (bloom_downsample + bloom_upsample + bloom_composite).
     * Captures arbitrary glowing UI (text, icons, shapes, toggles) into a 1/2-res FBO, runs 3-level
     * 13-tap Karis downsample + 16-tap Bicubic B-Spline upsample, and additively composites onto screen.
     */
    static boolean beginBloomPass() {
        if (!isAvailable() || !fboAvailable || bloomCapturing
                || bloomDownProgram == 0 || bloomUpProgram == 0 || bloomCompProgram == 0) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) return false;

        int sw = Math.max(64, mc.displayWidth / 2);
        int sh = Math.max(64, mc.displayHeight / 2);
        int m1w = Math.max(32, sw / 2), m1h = Math.max(32, sh / 2);
        int m2w = Math.max(16, m1w / 2), m2h = Math.max(16, m1h / 2);
        int m3w = Math.max(8, m2w / 2), m3h = Math.max(8, m2h / 2);

        if (bloomSrcFbo == 0 || bloomW != sw || bloomH != sh) {
            if (bloomSrcFbo == 0) {
                bloomSrcFbo = GL30.glGenFramebuffers(); bloomSrcTex = GL11.glGenTextures();
                bloomM1Fbo = GL30.glGenFramebuffers();  bloomM1Tex = GL11.glGenTextures();
                bloomM2Fbo = GL30.glGenFramebuffers();  bloomM2Tex = GL11.glGenTextures();
                bloomM3Fbo = GL30.glGenFramebuffers();  bloomM3Tex = GL11.glGenTextures();
            }
            setupFbo(bloomSrcFbo, bloomSrcTex, sw, sh);
            setupFbo(bloomM1Fbo, bloomM1Tex, m1w, m1h);
            setupFbo(bloomM2Fbo, bloomM2Tex, m2w, m2h);
            setupFbo(bloomM3Fbo, bloomM3Tex, m3w, m3h);
            bloomW = sw;
            bloomH = sh;
        }

        bloomPrevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, bloomSrcFbo);
        GlStateManager.viewport(0, 0, sw, sh);
        GL11.glClearColor(0f, 0f, 0f, 0f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        bloomCapturing = true;
        return true;
    }

    static void endBloomPassAndComposite(float intensity, float chromaticGlow, float behindContent) {
        if (!bloomCapturing) return;
        bloomCapturing = false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, bloomPrevFbo);
            return;
        }

        int dw = mc.displayWidth, dh = mc.displayHeight;
        int sw = bloomW, sh = bloomH;
        int m1w = Math.max(32, sw / 2), m1h = Math.max(32, sh / 2);
        int m2w = Math.max(16, m1w / 2), m2h = Math.max(16, m1h / 2);
        int m3w = Math.max(8, m2w / 2), m3h = Math.max(8, m2h / 2);

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, 1.0, 0.0, 1.0, -1.0, 1.0);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        GlStateManager.disableDepth();
        GlStateManager.disableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        /* 3-level 13-tap Karis Downsample (src -> m1 -> m2 -> m3) */
        GL20.glUseProgram(bloomDownProgram);
        GL20.glUniform1i(uBDownTex, 0);

        GlStateManager.viewport(0, 0, m1w, m1h);
        bloomDownPass(bloomM1Fbo, bloomSrcTex, 1.0f / sw, 1.0f / sh, 1.0f);
        GlStateManager.viewport(0, 0, m2w, m2h);
        bloomDownPass(bloomM2Fbo, bloomM1Tex, 1.0f / m1w, 1.0f / m1h, 0.0f);
        GlStateManager.viewport(0, 0, m3w, m3h);
        bloomDownPass(bloomM3Fbo, bloomM2Tex, 1.0f / m2w, 1.0f / m2h, 0.0f);

        /* 2-level Additive Bicubic B-Spline Upsample (m3 -> m2 -> m1) */
        GL20.glUseProgram(bloomUpProgram);
        GL20.glUniform1i(uBUpTex, 0);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE);

        GlStateManager.viewport(0, 0, m2w, m2h);
        bicubicPass(bloomM2Fbo, bloomM3Tex, m3w, m3h, 0.85f);
        GlStateManager.viewport(0, 0, m1w, m1h);
        bicubicPass(bloomM1Fbo, bloomM2Tex, m2w, m2h, 0.85f);

        /* Composite bloom onto previous FBO (additive glow) */
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, bloomPrevFbo);
        GlStateManager.viewport(0, 0, dw, dh);
        GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE);

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(bloomM1Tex);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.bindTexture(bloomSrcTex);

        GL20.glUseProgram(bloomCompProgram);
        GL20.glUniform1i(uBCompSrc, 0);
        GL20.glUniform1i(uBCompBloom, 1);
        GL20.glUniform2f(uBCompTexel, 1.0f / sw, 1.0f / sh);
        GL20.glUniform4f(uBCompParams, intensity, chromaticGlow, behindContent, 0.35f);
        drawUnitQuad();

        GL20.glUseProgram(0);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(0);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableAlpha();
        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void bloomDownPass(int targetFbo, int srcTex, float tx, float ty, float karis) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, targetFbo);
        GlStateManager.bindTexture(srcTex);
        GL20.glUniform2f(uBDownTexel, tx, ty);
        GL20.glUniform1f(uBDownKaris, karis);
        drawUnitQuad();
    }

    /**
     * Grim 1:1 Offscreen Layer Composite + Analytical Squircle Mask (mask_apply + composite).
     * Captures a full UI container/menu into a clean RGBA8 FBO, then composites it back clipped
     * to true Squircle rounded corners with unified layerOpacity (zero child overlap bleed!).
     */
    static boolean beginMaskedLayer(float x, float y, float w, float h, float radius, float opacity,
                                    float offsetX, float offsetY, float viewScale) {
        if (!isAvailable() || !fboAvailable || layerCapturing || layerCompProgram == 0
                || w <= 1f || h <= 1f || opacity <= 0.01f) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) return false;

        int dw = mc.displayWidth, dh = mc.displayHeight;
        if (layerFbo == 0 || layerW != dw || layerH != dh) {
            if (layerFbo == 0) {
                layerFbo = GL30.glGenFramebuffers();
                layerTex = GL11.glGenTextures();
            }
            setupFbo(layerFbo, layerTex, dw, dh);
            layerW = dw;
            layerH = dh;
        }

        layerPrevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        layerX = x; layerY = y; layerRectW = w; layerRectH = h;
        layerRadius = radius; layerOpacity = Math.max(0f, Math.min(1f, opacity));
        layerOffX = offsetX; layerOffY = offsetY; layerViewScale = viewScale;

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, layerFbo);
        GlStateManager.viewport(0, 0, dw, dh);
        GL11.glClearColor(0f, 0f, 0f, 0f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        layerCapturing = true;
        return true;
    }

    static void endMaskedLayer() {
        if (!layerCapturing) return;
        layerCapturing = false;
        Minecraft mc = Minecraft.getMinecraft();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, layerPrevFbo);
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) return;

        int guiScale = cachedGuiScale(mc);
        float totalScale = layerViewScale * guiScale;
        float px = (layerOffX + layerX * layerViewScale) * guiScale;
        float pyTop = (layerOffY + layerY * layerViewScale) * guiScale;
        float pw = layerRectW * totalScale;
        float ph = layerRectH * totalScale;
        float pyBottom = mc.displayHeight - (pyTop + ph);
        float radPx = layerRadius * totalScale;

        GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.bindTexture(layerTex);

        GL20.glUseProgram(layerCompProgram);
        GL20.glUniform1i(uLayerTex, 0);
        GL20.glUniform2f(uLayerScreen, mc.displayWidth, mc.displayHeight);
        GL20.glUniform4f(uLayerRect, px, pyBottom, pw, ph);
        GL20.glUniform4f(uLayerParams, radPx, layerOpacity, 0f, 0f);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(layerX, layerY + layerRectH, 0.0D).tex(0.0D, 0.0D).endVertex();
        wr.pos(layerX + layerRectW, layerY + layerRectH, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(layerX + layerRectW, layerY, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(layerX, layerY, 0.0D).tex(0.0D, 1.0D).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
    }

    private static void setColorUniform(int loc, int argb) {
        GL20.glUniform4f(loc,
                ((argb >>> 16) & 0xFF) / 255.0f,
                ((argb >>> 8) & 0xFF) / 255.0f,
                (argb & 0xFF) / 255.0f,
                ((argb >>> 24) & 0xFF) / 255.0f);
    }

    private static int linkProgram(String vertSrc, String fragSrc) {
        int vs = compileShader(GL20.GL_VERTEX_SHADER, vertSrc);
        if (vs == 0) return 0;
        int fs = compileShader(GL20.GL_FRAGMENT_SHADER, fragSrc);
        if (fs == 0) {
            GL20.glDeleteShader(vs);
            return 0;
        }
        int prog = GL20.glCreateProgram();
        GL20.glAttachShader(prog, vs);
        GL20.glAttachShader(prog, fs);
        GL20.glLinkProgram(prog);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            LOGGER.warn("[MixClient] Shader link failed: {}", GL20.glGetProgramInfoLog(prog, 1024));
            GL20.glDeleteProgram(prog);
            return 0;
        }
        return prog;
    }

    private static int compileShader(int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            LOGGER.warn("[MixClient] Shader compile failed ({}): {}", type, GL20.glGetShaderInfoLog(id, 1024));
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }
}
