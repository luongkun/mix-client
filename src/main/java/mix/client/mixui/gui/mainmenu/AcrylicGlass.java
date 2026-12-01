package mix.client.mixui.gui.mainmenu;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.io.File;
import java.io.InputStream;
import java.security.MessageDigest;

import javax.imageio.ImageIO;

import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.nanovg.NanoVGGL2;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.profile.mainmenu.impl.Background;
import mix.client.mixui.management.profile.mainmenu.impl.CustomBackground;
import mix.client.mixui.management.profile.mainmenu.impl.DefaultBackground;
import mix.client.mixui.utils.render.GlassSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;

public final class AcrylicGlass {
    private static String backdropKey;
    private static File backdropFile;
    private static int staticBackdropImage;
    private static int backdropImage;
    private static int liveTexture;
    private static int liveImage;
    private static int liveWidth;
    private static int liveHeight;
    private static float backdropX;
    private static float backdropY;
    private static float backdropWidth;
    private static float backdropHeight;

    private AcrylicGlass() {
    }

    public static void prepare(Background background, ScaledResolution sr,
                               float parallaxX, float parallaxY,
                               int liveTexture, int liveWidth, int liveHeight) {
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        if (liveTexture > 0 && liveWidth > 0 && liveHeight > 0) {
            int image = ensureLiveImage(nvg, liveTexture, liveWidth, liveHeight);
            if (image > 0) {
                backdropImage = image;
                backdropX = 0.0F;
                backdropY = 0.0F;
                backdropWidth = sr.getScaledWidth();
                backdropHeight = sr.getScaledHeight();
                return;
            }
        }

        backdropX = -21F + parallaxX / 90F;
        backdropY = parallaxY * -1F / 90F;
        backdropWidth = sr.getScaledWidth() + 21F;
        backdropHeight = sr.getScaledHeight() + 20F;
        backdropImage = staticBackdropImage;

        /* The key carries a blur version: caches made by an older kernel are
           rebuilt instead of being reused. */
        String key = sourceKey(background);
        key = key == null ? null : "blur4:" + key;
        if (key == null) {
            backdropImage = 0;
            return;
        }
        if (key.equals(backdropKey) && staticBackdropImage > 0) {
            return;
        }

        if (backdropFile != null) {
            nvg.getAssetManager().removeImage(nvg.getContext(), backdropFile);
        }
        backdropKey = key;
        backdropFile = null;
        staticBackdropImage = 0;
        backdropImage = 0;

        try {
            File cache = cacheFile(key);
            if (!cache.isFile()) {
                BufferedImage source = readSource(background);
                if (source == null) {
                    return;
                }
                writeBlurredCache(source, cache);
            }
            if (nvg.getAssetManager().loadImage(nvg.getContext(), cache)) {
                backdropFile = cache;
                staticBackdropImage = nvg.getAssetManager().getImage(cache);
                backdropImage = staticBackdropImage;
            }
        } catch (Throwable ignored) {
        }
    }

    private static int ensureLiveImage(NanoVGManager nvg, int texture, int width, int height) {
        if (texture == liveTexture && width == liveWidth && height == liveHeight && liveImage > 0) {
            return liveImage;
        }
        if (liveImage > 0) {
            NanoVG.nvgDeleteImage(nvg.getContext(), liveImage);
            liveImage = 0;
        }
        int image = NanoVGGL2.nvglCreateImageFromHandle(nvg.getContext(), texture,
                width, height, NanoVG.NVG_IMAGE_FLIPY | NanoVGGL2.NVG_IMAGE_NODELETE);
        if (image > 0) {
            liveTexture = texture;
            liveWidth = width;
            liveHeight = height;
            liveImage = image;
        } else {
            liveTexture = 0;
            liveWidth = 0;
            liveHeight = 0;
        }
        return liveImage;
    }

    public static boolean isLiveBackdropReady() {
        if (liveImage <= 0 || backdropImage != liveImage) {
            return false;
        }
        int[] width = new int[1];
        int[] height = new int[1];
        NanoVG.nvgImageSize(Mix.getInstance().getNanoVGManager().getContext(), liveImage, width, height);
        return width[0] == liveWidth && height[0] == liveHeight;
    }

    public static void draw(NanoVGManager nvg, float x, float y, float width, float height,
                            float radius, float hover, float active) {
        GlassSurface.draw(nvg, x, y, width, height, radius, hover, active,
                backdropImage, backdropX, backdropY, backdropWidth, backdropHeight);
    }

    public static void drawNested(NanoVGManager nvg, float x, float y, float width, float height,
                                  float radius, float hover, float active) {
        GlassSurface.drawNested(nvg, x, y, width, height, radius, hover, active);
    }

    public static float radiusCard() {
        return DesignTokens.RADIUS_CARD;
    }

    private static String sourceKey(Background background) {
        if (background instanceof DefaultBackground) {
            ResourceLocation image = ((DefaultBackground) background).getImage();
            return "resource:" + image.getResourceDomain() + ":" + image.getResourcePath();
        }
        if (background instanceof CustomBackground) {
            File image = ((CustomBackground) background).getImage();
            return "file:" + image.getAbsolutePath() + ":" + image.lastModified();
        }
        return null;
    }

    private static File cacheFile(String key) throws Exception {
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "mixclient/cache/mainmenu-glass");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IllegalStateException("Could not create glass cache");
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes("UTF-8"));
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            name.append(String.format("%02x", digest[i] & 0xFF));
        }
        return new File(dir, name.append(".png").toString());
    }

    private static BufferedImage readSource(Background background) throws Exception {
        if (background instanceof CustomBackground) {
            return ImageIO.read(((CustomBackground) background).getImage());
        }
        if (background instanceof DefaultBackground) {
            ResourceLocation location = ((DefaultBackground) background).getImage();
            try (InputStream stream = Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream()) {
                return ImageIO.read(stream);
            }
        }
        return null;
    }

    private static void writeBlurredCache(BufferedImage source, File target) throws Exception {
        int width = Math.max(1, Math.min(480, source.getWidth() / 4));
        int height = Math.max(1, Math.round(source.getHeight() * (float) width / source.getWidth()));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }

        /* OpenAdapt blurs at quarter resolution with sigma 1.9. Keep the same
           resolution and kernel, then let NanoVG scale the cached image back up. */
        int radius = 6;
        float[] kernel = new float[radius * 2 + 1];
        double sigma = 1.9D;
        double sum = 0.0D;
        for (int i = -radius; i <= radius; i++) {
            double value = Math.exp(-(i * i) / (2.0D * sigma * sigma));
            kernel[i + radius] = (float) value;
            sum += value;
        }
        for (int i = 0; i < kernel.length; i++) {
            kernel[i] /= (float) sum;
        }
        /* Two separable passes: the old code ran the kernel with height 1 only,
           so the wallpaper was blurred horizontally and stayed sharp vertically. */
        BufferedImage horizontal = new ConvolveOp(new Kernel(kernel.length, 1, kernel),
                ConvolveOp.EDGE_NO_OP, null).filter(scaled, null);
        BufferedImage blurred = new ConvolveOp(new Kernel(1, kernel.length, kernel),
                ConvolveOp.EDGE_NO_OP, null).filter(horizontal, null);
        ImageIO.write(blurred, "png", target);
    }
}
