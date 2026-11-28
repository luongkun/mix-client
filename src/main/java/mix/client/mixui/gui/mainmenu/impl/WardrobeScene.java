package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import javax.imageio.ImageIO;

import org.lwjgl.input.Keyboard;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AvatarManager;
import mix.client.mixui.management.cape.CapeManager;
import mix.client.mixui.management.cape.impl.Cape;
import mix.client.mixui.management.cape.impl.CustomCape;
import mix.client.mixui.management.cape.impl.NormalCape;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.utils.ImageUtils;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.file.FileUtils;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.mouse.Scroll;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;

/**
 * In-game wardrobe: local skins and capes.
 *
 * Skins live in cache/skin/*.png. Picking one copies it over the current
 * account's skin and refreshes the cached head crop so the pill and this
 * scene update immediately. Capes come from CapeManager and apply to every
 * account type (MixHandler.onCape).
 */
public class WardrobeScene extends MainMenuScene {

    private static final float PANEL_W = 352F;
    private static final float PANEL_H = 218F;
    private static final float HEADER_H = 32F;
    private static final float TAB_H = 20F;
    private static final float CELL = 50F;
    private static final float CELL_GAP = 8F;
    private static final float PREVIEW_W = 88F;
    private static final Color GLASS_EDGE = new Color(255, 255, 255, 26);

    private final Scroll scroll = new Scroll();
    private final List<File> skins = new ArrayList<File>();
    private int tab;
    private volatile boolean refreshNeeded;

    public WardrobeScene(GuiMixMainMenu parent) {
        super(parent);
    }

    @Override
    public void initScene() {
        refreshSkins();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (refreshNeeded) {
            refreshNeeded = false;
            refreshSkins();
        }
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        nvg.setupAndDraw(() -> {
            ScaledResolution sr = new ScaledResolution(mc);
            drawNanoVG(nvg, mouseX, mouseY, sr);
        });
    }

    private void drawNanoVG(NanoVGManager nvg, int mouseX, int mouseY, ScaledResolution sr) {
        float x = (sr.getScaledWidth() - PANEL_W) / 2F;
        float y = Math.max(14F, (sr.getScaledHeight() - PANEL_H) / 2F - 6F);

        nvg.drawRoundedRect(x, y, PANEL_W, PANEL_H, 14F, ModMenuTheme.surfaceContainer());
        nvg.drawOutlineRoundedRect(x, y, PANEL_W, PANEL_H, 14F, 1F, GLASS_EDGE);

        /* header */
        boolean backHover = MouseUtils.isInside(mouseX, mouseY, x + 8F, y + 6F, 20F, 20F);
        nvg.drawRoundedRect(x + 8F, y + 6F, 20F, 20F, 10F,
                backHover ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
        nvg.drawCenteredText(Icon.ARROW_LEFT, x + 18F, y + 6F + (20F - 12F) / 2F,
                backHover ? Color.WHITE : ModMenuTheme.onSurface(), 12F, Fonts.ICON);
        nvg.drawText(TranslateText.WARDROBE.getText(), x + 34F, y + (HEADER_H - 12F) / 2F,
                ModMenuTheme.onSurface(), 12F, Fonts.VIET_DEMIBOLD);

        boolean closeHover = MouseUtils.isInside(mouseX, mouseY, x + PANEL_W - 28F, y + 6F, 20F, 20F);
        nvg.drawRoundedRect(x + PANEL_W - 28F, y + 6F, 20F, 20F, 10F,
                closeHover ? new Color(214, 78, 88, 190) : ModMenuTheme.surfaceContainerLow());
        nvg.drawCenteredText(Icon.X, x + PANEL_W - 18F, y + 6F + (20F - 11F) / 2F,
                Color.WHITE, 11F, Fonts.ICON);

        /* preview column */
        float previewX = x + 12F;
        float previewY = y + HEADER_H + 4F;
        Account account = Mix.getInstance().getAccountManager().getCurrentAccount();
        File avatar = AvatarManager.getInstance().getAvatarFile(account);
        if (avatar != null && avatar.isFile()) {
            nvg.drawRoundedImage(avatar, previewX, previewY, 56F, 56F, 12F);
        } else {
            nvg.drawPlayerHead(new ResourceLocation("textures/entity/steve.png"),
                    previewX, previewY, 56F, 56F, 12F);
        }
        String name = account != null ? account.getName() : "Player";
        nvg.drawText(nvg.getLimitText(name, 10F, Fonts.VIET_MEDIUM, PREVIEW_W - 8F),
                previewX, previewY + 62F, ModMenuTheme.onSurface(), 10F, Fonts.VIET_MEDIUM);
        Cape currentCape = Mix.getInstance().getCapeManager().getCurrentCape();
        String capeLine = TranslateText.CAPES.getText() + ": "
                + (currentCape == null ? "None" : currentCape.getName());
        nvg.drawText(nvg.getLimitText(capeLine, 8F, Fonts.VIET_REGULAR, PREVIEW_W - 4F),
                previewX, previewY + 76F, ModMenuTheme.onSurfaceVariant(), 8F, Fonts.VIET_REGULAR);

        /* tabs */
        float tabsX = x + 12F;
        float tabsY = y + PANEL_H - TAB_H - 10F;
        String[] tabLabels = {TranslateText.SKINS.getText(), TranslateText.CAPES.getText()};
        float tabW = (PREVIEW_W - 6F) / 2F;
        for (int i = 0; i < tabLabels.length; i++) {
            boolean active = tab == i;
            float tx = tabsX + i * (tabW + 6F);
            nvg.drawRoundedRect(tx, tabsY, tabW, TAB_H, TAB_H / 2F,
                    active ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
            if (active) {
                nvg.drawOutlineRoundedRect(tx, tabsY, tabW, TAB_H, TAB_H / 2F, 1F,
                        new Color(210, 221, 232, 90));
            }
            nvg.drawCenteredText(tabLabels[i], tx + tabW / 2F, tabsY + (TAB_H - 9F) / 2F,
                    active ? Color.WHITE : ModMenuTheme.onSurfaceVariant(), 9F, Fonts.VIET_MEDIUM);
        }

        /* list */
        float listX = x + 12F + PREVIEW_W + 8F;
        float listY = y + HEADER_H + 6F;
        float listW = PANEL_W - 12F - PREVIEW_W - 8F - 12F;
        float listH = PANEL_H - HEADER_H - 6F - TAB_H - 16F;

        scroll.onScroll();
        scroll.onAnimation();

        nvg.save();
        nvg.scissor(listX, listY, listW, listH);
        nvg.translate(0, scroll.getValue());

        if (tab == 0) {
            drawSkins(nvg, mouseX, mouseY, listX, listY, listW);
        } else {
            drawCapes(nvg, mouseX, mouseY, listX, listY, listW);
        }
        nvg.restore();

        float contentHeight = tab == 0 ? skinRows(listW) : capeRows(listW);
        scroll.setMaxScroll(Math.max(0F, contentHeight - listH));
    }

    private float skinRows(float listW) {
        int columns = Math.max(1, (int) ((listW + CELL_GAP) / (CELL + CELL_GAP)));
        int count = skins.size() + 1; /* upload tile */
        int rows = (count + columns - 1) / columns;
        return rows * (CELL + 14F + CELL_GAP);
    }

    private float capeRows(float listW) {
        int columns = Math.max(1, (int) ((listW + CELL_GAP) / (CELL + CELL_GAP)));
        int count = Mix.getInstance().getCapeManager().getCapes().size();
        int rows = (count + columns - 1) / columns;
        return rows * (CELL + 14F + CELL_GAP);
    }

    private void drawSkins(NanoVGManager nvg, int mouseX, int mouseY, float x, float y, float listW) {
        int columns = Math.max(1, (int) ((listW + CELL_GAP) / (CELL + CELL_GAP)));
        int index = 0;

        /* upload */
        float cx = x + (index % columns) * (CELL + CELL_GAP);
        float cy = y + (index / columns) * (CELL + 14F + CELL_GAP);
        boolean hover = MouseUtils.isInside(mouseX, mouseY, cx, cy, CELL, CELL);
        nvg.drawRoundedRect(cx, cy, CELL, CELL, 10F,
                hover ? ModMenuTheme.surfaceContainerHigh() : ModMenuTheme.surfaceContainerLow());
        nvg.drawOutlineRoundedRect(cx, cy, CELL, CELL, 10F, 1F, GLASS_EDGE);
        nvg.drawCenteredText(Icon.PLUS, cx + CELL / 2F, cy + (CELL - 16F) / 2F,
                hover ? Color.WHITE : ModMenuTheme.onSurfaceVariant(), 16F, Fonts.ICON);
        nvg.drawCenteredText(TranslateText.UPLOAD.getText(), cx + CELL / 2F, cy + CELL + 3F,
                ModMenuTheme.onSurfaceVariant(), 8F, Fonts.VIET_REGULAR);
        index++;

        for (File skin : skins) {
            cx = x + (index % columns) * (CELL + CELL_GAP);
            cy = y + (index / columns) * (CELL + 14F + CELL_GAP);
            boolean selected = isSelectedSkin(skin);
            hover = MouseUtils.isInside(mouseX, mouseY, cx, cy, CELL, CELL);
            File head = headFor(skin);
            if (head != null && head.isFile()) {
                nvg.drawRoundedImage(head, cx, cy, CELL, CELL, 10F);
            } else {
                nvg.drawRoundedRect(cx, cy, CELL, CELL, 10F, ModMenuTheme.surfaceContainerLow());
            }
            if (selected || hover) {
                nvg.drawOutlineRoundedRect(cx, cy, CELL, CELL, 10F, selected ? 1.5F : 1F,
                        selected ? new Color(210, 221, 232, 160) : GLASS_EDGE);
            }
            String label = stripPng(skin.getName());
            nvg.drawCenteredText(nvg.getLimitText(label, 8F, Fonts.VIET_REGULAR, CELL + 8F),
                    cx + CELL / 2F, cy + CELL + 3F,
                    selected ? ModMenuTheme.onSurface() : ModMenuTheme.onSurfaceVariant(),
                    8F, Fonts.VIET_REGULAR);
            index++;
        }
    }

    private void drawCapes(NanoVGManager nvg, int mouseX, int mouseY, float x, float y, float listW) {
        CapeManager capes = Mix.getInstance().getCapeManager();
        Cape current = capes.getCurrentCape();
        int columns = Math.max(1, (int) ((listW + CELL_GAP) / (CELL + CELL_GAP)));
        int index = 0;
        for (Cape cape : capes.getCapes()) {
            float cx = x + (index % columns) * (CELL + CELL_GAP);
            float cy = y + (index / columns) * (CELL + 14F + CELL_GAP);
            boolean selected = current != null && cape.getName().equals(current.getName());
            boolean hover = MouseUtils.isInside(mouseX, mouseY, cx, cy, CELL, CELL);
            nvg.drawRoundedRect(cx, cy, CELL, CELL, 10F, ModMenuTheme.surfaceContainerLow());
            if (cape instanceof NormalCape) {
                ResourceLocation sample = ((NormalCape) cape).getSample();
                if (sample != null) {
                    nvg.drawRoundedImage(sample, cx + 6F, cy + 4F, CELL - 12F, CELL - 8F, 6F);
                }
            } else if (cape instanceof CustomCape) {
                File sample = ((CustomCape) cape).getSample();
                if (sample != null && sample.isFile()) {
                    nvg.drawRoundedImage(sample, cx + 6F, cy + 4F, CELL - 12F, CELL - 8F, 6F);
                }
            }
            if (selected || hover) {
                nvg.drawOutlineRoundedRect(cx, cy, CELL, CELL, 10F, selected ? 1.5F : 1F,
                        selected ? new Color(210, 221, 232, 160) : GLASS_EDGE);
            }
            if (cape.isPremium()) {
                nvg.drawText(Icon.STAR, cx + CELL - 12F, cy + 5F,
                        new Color(238, 196, 108), 9F, Fonts.ICON);
            }
            nvg.drawCenteredText(nvg.getLimitText(cape.getName(), 8F, Fonts.VIET_REGULAR, CELL + 10F),
                    cx + CELL / 2F, cy + CELL + 3F,
                    selected ? ModMenuTheme.onSurface() : ModMenuTheme.onSurfaceVariant(),
                    8F, Fonts.VIET_REGULAR);
            index++;
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        float x = (sr.getScaledWidth() - PANEL_W) / 2F;
        float y = Math.max(14F, (sr.getScaledHeight() - PANEL_H) / 2F - 6F);

        if (MouseUtils.isInside(mouseX, mouseY, x + 8F, y + 6F, 20F, 20F)
                || MouseUtils.isInside(mouseX, mouseY, x + PANEL_W - 28F, y + 6F, 20F, 20F)) {
            setCurrentScene(getSceneByClass(MainScene.class));
            return;
        }

        float tabsY = y + PANEL_H - TAB_H - 10F;
        float tabW = (PREVIEW_W - 6F) / 2F;
        for (int i = 0; i < 2; i++) {
            if (MouseUtils.isInside(mouseX, mouseY, x + 12F + i * (tabW + 6F), tabsY, tabW, TAB_H)) {
                tab = i;
                scroll.setMaxScroll(0F);
                return;
            }
        }

        float listX = x + 12F + PREVIEW_W + 8F;
        float listY = y + HEADER_H + 6F;
        float listW = PANEL_W - 12F - PREVIEW_W - 8F - 12F;
        float listH = PANEL_H - HEADER_H - 6F - TAB_H - 16F;
        /* cells scrolled out of the clipped list must not swallow clicks */
        if (!MouseUtils.isInside(mouseX, mouseY, listX, listY, listW, listH)) {
            return;
        }
        float offsetY = scroll.getValue();

        if (tab == 0) {
            int columns = Math.max(1, (int) ((listW + CELL_GAP) / (CELL + CELL_GAP)));
            /* upload is index 0 */
            if (hitCell(mouseX, mouseY, listX, listY + offsetY, columns, 0)) {
                pickSkin();
                return;
            }
            for (int i = 0; i < skins.size(); i++) {
                if (hitCell(mouseX, mouseY, listX, listY + offsetY, columns, i + 1)) {
                    applySkin(skins.get(i));
                    return;
                }
            }
        } else {
            CapeManager capes = Mix.getInstance().getCapeManager();
            int columns = Math.max(1, (int) ((listW + CELL_GAP) / (CELL + CELL_GAP)));
            List<Cape> list = capes.getCapes();
            for (int i = 0; i < list.size(); i++) {
                if (hitCell(mouseX, mouseY, listX, listY + offsetY, columns, i)) {
                    Cape cape = list.get(i);
                    if (cape.isPremium() && !Mix.getInstance().getApi().isSpecialUser()) {
                        Mix.getInstance().getNotificationManager().post(
                                TranslateText.ERROR, TranslateText.PREMIUM_ONLY, NotificationType.ERROR);
                        return;
                    }
                    capes.setCurrentCape(cape);
                    return;
                }
            }
        }
    }

    private boolean hitCell(int mouseX, int mouseY, float listX, float listY, int columns, int index) {
        float cx = listX + (index % columns) * (CELL + CELL_GAP);
        float cy = listY + (index / columns) * (CELL + 14F + CELL_GAP);
        return MouseUtils.isInside(mouseX, mouseY, cx, cy, CELL, CELL);
    }

    @Override
    public void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            setCurrentScene(getSceneByClass(MainScene.class));
        }
    }

    private void pickSkin() {
        Multithreading.runAsync(() -> {
            File picked = FileUtils.selectImageFile();
            if (picked == null) {
                return;
            }
            try {
                BufferedImage image = ImageIO.read(picked);
                if (image == null || image.getWidth() != 64 || image.getHeight() != 64) {
                    Mix.getInstance().getNotificationManager().post(
                            TranslateText.ERROR, TranslateText.SKIN_INVALID, NotificationType.ERROR);
                    return;
                }
                File dest = new File(skinDir(), picked.getName());
                FileUtils.copyFile(picked, dest);
                refreshNeeded = true;
            } catch (Exception ignored) {
            }
        });
    }

    private void applySkin(File skin) {
        Mix instance = Mix.getInstance();
        Account account = instance.getAccountManager().getCurrentAccount();
        if (account == null) {
            instance.getNotificationManager().post(
                    TranslateText.ERROR, TranslateText.NO_ACCOUNT, NotificationType.ERROR);
            return;
        }
        try {
            File dest = new File(skinDir(), account.getName() + ".png");
            if (!skin.equals(dest)) {
                FileUtils.copyFile(skin, dest);
            }
            account.setSkinFile(dest);
            instance.getAccountManager().save();
            /* rebuild the head cache so the pill updates without a restart */
            File headDir = new File(instance.getFileManager().getCacheDir(), "head");
            BufferedImage raw = ImageIO.read(dest);
            BufferedImage head = ImageUtils.scissor(raw, 8, 8, 8, 8);
            BufferedImage layer = ImageUtils.scissor(raw, 40, 8, 8, 8);
            ImageIO.write(ImageUtils.resize(ImageUtils.combine(head, layer), 128, 128),
                    "png", new File(headDir, account.getName() + ".png"));
            MixHandlerBridge.invalidateOfflineSkin();
            instance.getNotificationManager().post(
                    TranslateText.WARDROBE, TranslateText.SKIN_APPLIED, NotificationType.SUCCESS);
        } catch (Exception ignored) {
        }
    }

    private boolean isSelectedSkin(File skin) {
        Account account = Mix.getInstance().getAccountManager().getCurrentAccount();
        if (account == null || account.getSkinFile() == null) {
            return false;
        }
        return skin.getName().equals(account.getSkinFile().getName())
                || stripPng(skin.getName()).equalsIgnoreCase(account.getName());
    }

    private File skinDir() {
        FileManager fm = Mix.getInstance().getFileManager();
        File dir = new File(fm.getCacheDir(), "skin");
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return dir;
    }

    private File headFor(File skin) {
        try {
            File dir = new File(Mix.getInstance().getFileManager().getCacheDir(), "wardrobe-head");
            if (!dir.isDirectory()) {
                dir.mkdirs();
            }
            File out = new File(dir, skin.getName());
            if (out.exists() && out.lastModified() >= skin.lastModified()) {
                return out;
            }
            BufferedImage raw = ImageIO.read(skin);
            if (raw == null || raw.getWidth() < 32 || raw.getHeight() < 32) {
                return null;
            }
            BufferedImage head = ImageUtils.scissor(raw, 8, 8, 8, 8);
            BufferedImage layer = ImageUtils.scissor(raw, 40, 8, 8, 8);
            ImageIO.write(ImageUtils.resize(ImageUtils.combine(head, layer), 128, 128), "png", out);
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void refreshSkins() {
        skins.clear();
        File[] files = skinDir().listFiles();
        if (files != null) {
            Arrays.sort(files, new Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return Long.compare(b.lastModified(), a.lastModified());
                }
            });
            for (File f : files) {
                if (f.isFile() && FileUtils.isImageFile(f)) {
                    skins.add(f);
                }
            }
        }
    }

    private static String stripPng(String name) {
        return name.endsWith(".png") ? name.substring(0, name.length() - 4) : name;
    }

    /** Tiny hop so the wardrobe does not need to know MixHandler internals. */
    private static final class MixHandlerBridge {
        private static void invalidateOfflineSkin() {
            mix.client.mixui.MixHandler.invalidateOfflineSkin();
        }
    }
}
