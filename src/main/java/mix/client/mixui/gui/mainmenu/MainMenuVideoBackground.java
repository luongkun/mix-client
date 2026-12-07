package mix.client.mixui.gui.mainmenu;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.imageio.ImageIO;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/**
 * Zero-stutter, crisp 720p animated video background player for Mix Client Main Menu.
 * Streams indexed JPEG frames from {@code assets/minecraft/mixclient/mainmenu/menu_bg.mvb}
 * on a dedicated background daemon thread and uploads into a single reusable GL_LINEAR texture.
 */
public final class MainMenuVideoBackground {

    private static final ResourceLocation VIDEO_LOC = new ResourceLocation("mixclient/mainmenu/menu_bg.mvb");

    private static volatile boolean loaded;
    private static volatile boolean loading;
    private static volatile boolean active;

    private static int videoFps = 18;
    private static int videoWidth = 1280;
    private static int videoHeight = 720;
    private static byte[][] compressedFrames;

    private static final Object BUFFER_LOCK = new Object();
    private static ByteBuffer readyBuffer;
    private static ByteBuffer workBuffer;
    private static int[] pixelScratch;
    private static volatile boolean frameDirty;
    private static int textureId = -1;
    private static int texW;
    private static int texH;

    private static final AtomicBoolean THREAD_STARTED = new AtomicBoolean(false);

    private MainMenuVideoBackground() {
    }

    public static void setActive(boolean menuOpen) {
        active = menuOpen;
        if (menuOpen) {
            ensureLoadedAsync();
        }
    }

    private static void ensureLoadedAsync() {
        if (loaded || loading) {
            return;
        }
        loading = true;
        Thread loader = new Thread(() -> {
            try {
                InputStream stream = null;
                try {
                    stream = Minecraft.getMinecraft().getResourceManager().getResource(VIDEO_LOC).getInputStream();
                } catch (Throwable ignored) {
                }
                if (stream == null) {
                    stream = MainMenuVideoBackground.class.getResourceAsStream("/assets/minecraft/mixclient/mainmenu/menu_bg.mvb");
                }
                if (stream == null) {
                    loading = false;
                    return;
                }
                try (DataInputStream in = new DataInputStream(stream)) {
                    int b0 = in.readUnsignedByte();
                    int b1 = in.readUnsignedByte();
                    int b2 = in.readUnsignedByte();
                    int b3 = in.readUnsignedByte();
                    if (b0 != 'M' || b1 != 'V' || b2 != 'B' || b3 != '1') {
                        loading = false;
                        return;
                    }
                    int fps = Math.max(1, in.readInt());
                    int w = Math.max(1, in.readInt());
                    int h = Math.max(1, in.readInt());
                    int count = Math.max(0, in.readInt());
                    if (count <= 0) {
                        loading = false;
                        return;
                    }
                    int[] lengths = new int[count];
                    for (int i = 0; i < count; i++) {
                        lengths[i] = in.readInt();
                    }
                    byte[][] frames = new byte[count][];
                    for (int i = 0; i < count; i++) {
                        byte[] data = new byte[lengths[i]];
                        in.readFully(data);
                        frames[i] = data;
                    }
                    videoFps = fps;
                    videoWidth = w;
                    videoHeight = h;
                    compressedFrames = frames;
                    readyBuffer = BufferUtils.createByteBuffer(w * h * 4);
                    workBuffer = BufferUtils.createByteBuffer(w * h * 4);
                    pixelScratch = new int[w * h];
                    loaded = true;
                    startDecoderThread();
                }
            } catch (Throwable ignored) {
                loading = false;
            }
        }, "MixClient-MenuVideoLoader");
        loader.setDaemon(true);
        loader.start();
    }

    private static void startDecoderThread() {
        if (!THREAD_STARTED.compareAndSet(false, true)) {
            return;
        }
        Thread decoder = new Thread(() -> {
            int index = 0;
            long frameMs = Math.max(16L, 1000L / Math.max(1, videoFps));
            while (true) {
                if (!active || !loaded || compressedFrames == null || compressedFrames.length == 0) {
                    try {
                        Thread.sleep(60L);
                    } catch (InterruptedException ignored) {
                        return;
                    }
                    continue;
                }
                long start = System.currentTimeMillis();
                try {
                    byte[] jpg = compressedFrames[index];
                    index = (index + 1) % compressedFrames.length;
                    BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpg));
                    if (img != null && img.getWidth() == videoWidth && img.getHeight() == videoHeight) {
                        img.getRGB(0, 0, videoWidth, videoHeight, pixelScratch, 0, videoWidth);
                        workBuffer.clear();
                        for (int i = 0; i < pixelScratch.length; i++) {
                            int argb = pixelScratch[i];
                            workBuffer.put((byte) ((argb >>> 16) & 0xFF));
                            workBuffer.put((byte) ((argb >>> 8) & 0xFF));
                            workBuffer.put((byte) (argb & 0xFF));
                            workBuffer.put((byte) 0xFF);
                        }
                        workBuffer.flip();
                        synchronized (BUFFER_LOCK) {
                            ByteBuffer tmp = readyBuffer;
                            readyBuffer = workBuffer;
                            workBuffer = tmp;
                            frameDirty = true;
                        }
                    }
                } catch (Throwable ignored) {
                }
                long elapsed = System.currentTimeMillis() - start;
                long sleep = frameMs - elapsed;
                if (sleep > 2L) {
                    try {
                        Thread.sleep(sleep);
                    } catch (InterruptedException ignored) {
                        return;
                    }
                }
            }
        }, "MixClient-MenuVideoDecoder");
        decoder.setDaemon(true);
        decoder.start();
    }

    public static void draw(ScaledResolution sr) {
        active = true;
        ensureLoadedAsync();

        float screenW = sr.getScaledWidth();
        float screenH = sr.getScaledHeight();

        if (frameDirty && loaded) {
            synchronized (BUFFER_LOCK) {
                if (frameDirty && readyBuffer != null) {
                    if (textureId <= 0) {
                        textureId = GL11.glGenTextures();
                        texW = 0;
                        texH = 0;
                    }
                    GlStateManager.bindTexture(textureId);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                    GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
                    if (texW != videoWidth || texH != videoHeight) {
                        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, videoWidth, videoHeight, 0,
                                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, readyBuffer);
                        texW = videoWidth;
                        texH = videoHeight;
                    } else {
                        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, videoWidth, videoHeight,
                                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, readyBuffer);
                    }
                    frameDirty = false;
                }
            }
        }

        if (textureId <= 0 || texW <= 0 || texH <= 0) {
            // Instant dark fallback during first ~50ms while frame 0 decodes
            GlStateManager.disableTexture2D();
            GlStateManager.color(0.055F, 0.063F, 0.086F, 1.0F);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2f(0.0F, 0.0F);
            GL11.glVertex2f(0.0F, screenH);
            GL11.glVertex2f(screenW, screenH);
            GL11.glVertex2f(screenW, 0.0F);
            GL11.glEnd();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            return;
        }

        // Aspect-fill (CSS object-fit: cover) so the 16:9 video fills any window cleanly without stretching
        float videoAspect = (float) texW / (float) texH;
        float screenAspect = screenW / Math.max(1.0F, screenH);
        float u0 = 0.0F, v0 = 0.0F, u1 = 1.0F, v1 = 1.0F;
        if (screenAspect > videoAspect) {
            float keepV = videoAspect / screenAspect;
            v0 = (1.0F - keepV) * 0.5F;
            v1 = 1.0F - v0;
        } else if (screenAspect < videoAspect) {
            float keepU = screenAspect / videoAspect;
            u0 = (1.0F - keepU) * 0.5F;
            u1 = 1.0F - u0;
        }

        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.bindTexture(textureId);

        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(u0, v0); GL11.glVertex2f(0.0F, 0.0F);
        GL11.glTexCoord2f(u0, v1); GL11.glVertex2f(0.0F, screenH);
        GL11.glTexCoord2f(u1, v1); GL11.glVertex2f(screenW, screenH);
        GL11.glTexCoord2f(u1, v0); GL11.glVertex2f(screenW, 0.0F);
        GL11.glEnd();

        GlStateManager.enableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
