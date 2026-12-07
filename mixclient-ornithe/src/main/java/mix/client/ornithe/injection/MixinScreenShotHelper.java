package mix.client.ornithe.injection;

import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.ToastManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ScreenShotHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ported from OneClient's {@code Screencapper}:
 * shows a sleek OpenAdapt Toast and asynchronously copies the saved screenshot
 * to the system clipboard (zero frame stutter).
 */
@Mixin(ScreenShotHelper.class)
public abstract class MixinScreenShotHelper {

    @Inject(
            method = "saveScreenshot(Ljava/io/File;Ljava/lang/String;IILnet/minecraft/client/shader/Framebuffer;)Lnet/minecraft/util/IChatComponent;",
            at = @At("RETURN")
    )
    private static void mixclient$afterScreenshot(File gameDirectory, String screenshotName, int width, int height,
                                                  Framebuffer buffer, CallbackInfoReturnable<IChatComponent> cir) {
        if (!MixLite.get().isEnabled(MixLite.Module.SCREENSHOT_COPY)) return;
        File dir = new File(gameDirectory, "screenshots");
        if (!dir.isDirectory()) return;
        File newest = null;
        if (screenshotName != null) {
            File candidate = new File(dir, screenshotName);
            if (candidate.isFile()) newest = candidate;
        }
        if (newest == null) {
            File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".png"));
            if (files != null) {
                for (File f : files) {
                    if (newest == null || f.lastModified() > newest.lastModified()) {
                        newest = f;
                    }
                }
            }
        }
        if (newest == null) return;
        final File target = newest;
        boolean doCopy = MixLite.get().screenshotClipboard();
        ToastManager.push(ToastManager.Type.SUCCESS, doCopy ? "Screenshot Copied" : "Screenshot Saved", target.getName(), 2200L);
        if (!doCopy) return;
        Thread worker = new Thread(() -> {
            try {
                BufferedImage img = ImageIO.read(target);
                if (img == null) return;
                Transferable t = new Transferable() {
                    @Override
                    public DataFlavor[] getTransferDataFlavors() {
                        return new DataFlavor[]{ DataFlavor.imageFlavor };
                    }
                    @Override
                    public boolean isDataFlavorSupported(DataFlavor flavor) {
                        return DataFlavor.imageFlavor.equals(flavor);
                    }
                    @Override
                    public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                        if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
                        return (Image) img;
                    }
                };
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(t, null);
            } catch (Throwable ignored) {
            }
        }, "MixClient-ScreenshotClipboard");
        worker.setDaemon(true);
        worker.start();
    }
}
