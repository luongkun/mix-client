package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javax.imageio.ImageIO;

import mix.client.mixui.Mix;
import mix.client.mixui.MixHandler;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.cape.CapeManager;
import mix.client.mixui.management.cape.impl.Cape;
import mix.client.mixui.management.cape.impl.CustomCape;
import mix.client.mixui.management.cape.impl.NormalCape;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.utils.ImageUtils;
import mix.client.mixui.utils.IOUtils;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.file.FileUtils;

/**
 * The wardrobe's inventory: every card the grid can list (local skins, capes,
 * effect styles), the active category and search/worn filters, and the actions
 * behind each card (wear a skin, wear a cape, add a skin).
 *
 * <p>This is the data half of {@link WardrobeScene}; the scene owns drawing,
 * layout and input. Keeping it here means the list can be read without a
 * NanoVG context, and the scene no longer carries skin-file I/O.</p>
 */
final class WardrobeInventory {

    static final String ALL = "All";
    static final String SKINS = "Skins";
    static final String CAPES = "Capes";

    private String category = ALL;
    private List<String> categoryNames;
    private final List<Entry> skinEntries = new ArrayList<Entry>();
    private final List<Entry> capeEntries = new ArrayList<Entry>();
    private final Map<String, List<Entry>> effectSections = new HashMap<String, List<Entry>>();
    private final StringBuilder searchQuery = new StringBuilder();
    private final Set<String> pendingHeads =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private final Set<String> failedHeads =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private boolean wornOnly;
    private long readAt;
    private volatile boolean dirty = true;
    private Runnable capeChanged = new Runnable() {
        @Override
        public void run() {
        }
    };

    /** Called after the worn cape changes, so the 3D preview can refresh. */
    void onCapeChanged(Runnable listener) {
        capeChanged = listener;
    }

    String category() {
        return category;
    }

    void category(String category) {
        this.category = category;
    }

    /** Mutable search text; the scene edits it directly from key events. */
    StringBuilder search() {
        return searchQuery;
    }

    boolean wornOnly() {
        return wornOnly;
    }

    void wornOnly(boolean wornOnly) {
        this.wornOnly = wornOnly;
    }

    void toggleWornOnly() {
        wornOnly = !wornOnly;
    }

    void markDirty() {
        dirty = true;
    }

    boolean isDirty() {
        return dirty;
    }

    void clearSearch() {
        searchQuery.setLength(0);
    }

    /**
     * Reloads skins (and, once, capes) at most every two seconds. Returns true
     * when the list was actually rebuilt, so the scene can drop its image-size
     * cache.
     */
    boolean refresh() {
        long now = System.currentTimeMillis();
        if (!dirty && now - readAt < 2000L) {
            return false;
        }
        readAt = now;
        dirty = false;
        if (capeEntries.isEmpty()) {
            buildCapes();
        }
        buildSkins();
        return true;
    }

    private void buildCapes() {
        final CapeManager manager = Mix.getInstance().getCapeManager();
        for (final Cape cape : manager.getCapes()) {
            Object sample = null;
            if (cape instanceof NormalCape) {
                sample = ((NormalCape) cape).getSample();
            } else if (cape instanceof CustomCape) {
                File file = ((CustomCape) cape).getSample();
                sample = file != null && file.isFile() ? file : null;
            }
            boolean none = "None".equals(cape.getName());
            capeEntries.add(new Entry(CAPES, cape.getName(),
                    none ? TranslateText.WARDROBE_NO_CAPE.getText()
                            : cape.isPremium() ? TranslateText.WARDROBE_PREMIUM_CAPE.getText() : "",
                    0, sample, false, cape.isPremium() && !none, () -> {
                        Cape current = manager.getCurrentCape();
                        return current != null && current.getName().equals(cape.getName());
                    }, () -> wearCape(cape)));
        }
    }

    private void buildSkins() {
        skinEntries.clear();
        skinEntries.add(new Entry(SKINS, TranslateText.UPLOAD.getText(),
                TranslateText.WARDROBE_UPLOAD_HINT.getText(), 0, null, true,
                () -> false, this::pickSkin));
        File[] files = skinDir().listFiles();
        if (files == null) {
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        for (final File file : files) {
            if (!file.isFile() || !FileUtils.isImageFile(file)) {
                continue;
            }
            skinEntries.add(new Entry(SKINS, stripPng(file.getName()),
                    TranslateText.WARDROBE_LOCAL_SKIN.getText(),
                    0, headFor(file), false, new Supplier<Boolean>() {
                        @Override
                        public Boolean get() {
                            return isWornSkin(file);
                        }
                    }, () -> wearSkin(file)));
        }
    }

    /** A skin card is worn when it is the file the account's session reads. */
    private static boolean isWornSkin(File file) {
        Account current = Mix.getInstance().getAccountManager().getCurrentAccount();
        if (current == null) {
            return false;
        }
        if (file.equals(current.getSkinFile())) {
            return true;
        }
        String name = current.getName();
        return name != null && !name.isEmpty() && new File(skinDir(), name + ".png").equals(file);
    }

    private void wearCape(Cape cape) {
        Mix instance = Mix.getInstance();
        if (cape.isPremium() && !instance.getApi().isSpecialUser()) {
            instance.getNotificationManager().post("Wardrobe",
                    TranslateText.WARDROBE_PREMIUM_ONLY.getText(), NotificationType.ERROR);
            return;
        }
        instance.getCapeManager().setCurrentCape(cape);
        capeChanged.run();
    }

    /**
     * Skins are per account: the file is copied to cache/skin/&lt;name&gt;.png, which
     * is the file the preview and the in-game offline skin both read. The cached
     * head is dropped so the avatar crops a fresh one from the new skin.
     */
    private void wearSkin(File skin) {
        Mix instance = Mix.getInstance();
        Account current = instance.getAccountManager().getCurrentAccount();
        if (current == null || current.getName() == null || current.getName().isEmpty()) {
            instance.getNotificationManager().post("Wardrobe",
                    TranslateText.WARDROBE_SIGN_IN.getText(), NotificationType.ERROR);
            return;
        }
        try {
            File dest = new File(skinDir(), current.getName() + ".png");
            if (!skin.equals(dest)) {
                FileUtils.copyFile(skin, dest);
            }
            current.setSkinFile(dest);
            instance.getAccountManager().save();
            File head = new File(new File(instance.getFileManager().getCacheDir(), "head"),
                    current.getName() + ".png");
            if (head.isFile()) {
                head.delete();
            }
            MixHandler.invalidateOfflineSkin();
            dirty = true;
        } catch (Exception e) {
            instance.getNotificationManager().post("Wardrobe",
                    TranslateText.WARDROBE_WEAR_ERROR.getText() + ": " + e.getMessage(),
                    NotificationType.ERROR);
        }
    }

    /** File picker on a worker thread; the list reloads once the copy is done. */
    private void pickSkin() {
        Multithreading.runAsync(new Runnable() {
            @Override
            public void run() {
                Mix instance = Mix.getInstance();
                try {
                    File picked = FileUtils.selectImageFile();
                    if (picked == null) {
                        return;
                    }
                    BufferedImage image = ImageIO.read(picked);
                    if (image == null || image.getWidth() != 64
                            || (image.getHeight() != 64 && image.getHeight() != 32)) {
                        instance.getNotificationManager().post("Wardrobe",
                                TranslateText.WARDROBE_SKIN_FORMAT.getText(),
                                NotificationType.ERROR);
                        return;
                    }
                    FileUtils.copyFile(picked, new File(skinDir(), picked.getName()));
                    failedHeads.clear();
                } catch (Exception e) {
                    instance.getNotificationManager().post("Wardrobe",
                            TranslateText.WARDROBE_ADD_ERROR.getText() + ": " + e.getMessage(),
                            NotificationType.ERROR);
                }
                dirty = true;
            }
        });
    }

    /** Ctrl+V with the grid focused: a 64x64/64x32 clipboard image becomes a skin. */
    void pasteSkin() {
        Multithreading.runAsync(new Runnable() {
            @Override
            public void run() {
                Mix instance = Mix.getInstance();
                try {
                    java.awt.Image image = IOUtils.getImageFromClipboard();
                    if (image == null) {
                        instance.getNotificationManager().post("Wardrobe",
                                TranslateText.WARDROBE_NO_IMAGE.getText(),
                                NotificationType.ERROR);
                        return;
                    }
                    BufferedImage buffered = new BufferedImage(image.getWidth(null),
                            image.getHeight(null), BufferedImage.TYPE_INT_ARGB);
                    Graphics2D graphics = buffered.createGraphics();
                    graphics.drawImage(image, 0, 0, null);
                    graphics.dispose();
                    if (buffered.getWidth() != 64
                            || (buffered.getHeight() != 64 && buffered.getHeight() != 32)) {
                        instance.getNotificationManager().post("Wardrobe",
                                TranslateText.WARDROBE_SKIN_FORMAT.getText(),
                                NotificationType.ERROR);
                        return;
                    }
                    File out = new File(skinDir(),
                            "pasted-" + System.currentTimeMillis() + ".png");
                    ImageIO.write(buffered, "png", out);
                    failedHeads.clear();
                    dirty = true;
                    instance.getNotificationManager().post("Wardrobe",
                            TranslateText.WARDROBE_PASTED.getText(), NotificationType.SUCCESS);
                } catch (Exception e) {
                    instance.getNotificationManager().post("Wardrobe",
                            TranslateText.WARDROBE_PASTE_ERROR.getText() + ": " + e.getMessage(),
                            NotificationType.ERROR);
                }
            }
        });
    }

    /** Head crop of a skin for its card; the PNG is written off the render thread. */
    private File headFor(File skin) {
        File out = headFile(skin);
        if (out == null) {
            return null;
        }
        if (out.isFile() && out.lastModified() >= skin.lastModified()) {
            return out;
        }
        requestHead(skin);
        return null;
    }

    private static File headFile(File skin) {
        File dir = new File(Mix.getInstance().getFileManager().getCacheDir(), "wardrobe/head");
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            return null;
        }
        return new File(dir, skin.getName());
    }

    private void requestHead(final File skin) {
        final String key = skin.getAbsolutePath();
        if (failedHeads.contains(key) || !pendingHeads.add(key)) {
            return;
        }
        Multithreading.runAsync(new Runnable() {
            @Override
            public void run() {
                boolean written = false;
                try {
                    written = writeHead(skin);
                } catch (Exception ignored) {
                } finally {
                    pendingHeads.remove(key);
                    if (written) {
                        dirty = true;
                    } else {
                        failedHeads.add(key);
                    }
                }
            }
        });
    }

    private static boolean writeHead(File skin) throws Exception {
        File out = headFile(skin);
        if (out == null) {
            return false;
        }
        BufferedImage raw = ImageIO.read(skin);
        if (raw == null || raw.getWidth() < 64 || raw.getHeight() < 32) {
            return false;
        }
        BufferedImage head = ImageUtils.scissor(raw, 8, 8, 8, 8);
        BufferedImage layer = ImageUtils.scissor(raw, 40, 8, 8, 8);
        ImageIO.write(ImageUtils.resize(ImageUtils.combine(head, layer), 128, 128),
                "png", out);
        return true;
    }

    static File skinDir() {
        File dir = new File(Mix.getInstance().getFileManager().getCacheDir(), "skin");
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static String stripPng(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".png")
                ? name.substring(0, name.length() - 4) : name;
    }

    int wornTotal() {
        Cape current = Mix.getInstance().getCapeManager().getCurrentCape();
        return WardrobeItems.wornCount()
                + (current != null && !"None".equals(current.getName()) ? 1 : 0);
    }

    int inventoryTotal() {
        /* Must match what the All section lists: skins (including Upload) plus
           capes plus every effect card, including each family's None card. */
        return skinEntries.size() + capeEntries.size()
                + WardrobeItems.effects().size() + WardrobeItems.families().size();
    }

    int categoryCount(String name) {
        if (ALL.equals(name)) {
            return inventoryTotal();
        }
        if (SKINS.equals(name)) {
            return skinEntries.size();
        }
        if (CAPES.equals(name)) {
            return capeEntries.size();
        }
        List<Entry> section = effectSections.get(name);
        if (section != null) {
            return section.size();
        }
        int count = 0;
        for (WardrobeItems.Item item : WardrobeItems.effects()) {
            if (name.equals(item.family)) {
                count++;
            }
        }
        return count + 1;
    }

    List<String> categories() {
        if (categoryNames == null) {
            List<String> out = new ArrayList<String>();
            out.add(ALL);
            out.add(SKINS);
            out.add(CAPES);
            out.addAll(WardrobeItems.families());
            categoryNames = out;
        }
        return categoryNames;
    }

    /** Rows of the grid for the active category, each row with its own caption. */
    List<List<Entry>> sections() {
        String query = searchQuery.toString().trim().toLowerCase(Locale.ROOT);
        List<List<Entry>> out = new ArrayList<List<Entry>>();
        if (SKINS.equals(category)) {
            out.add(filtered(skinEntries, query));
        } else if (CAPES.equals(category)) {
            out.add(filtered(capeEntries, query));
        } else if (!ALL.equals(category)) {
            out.add(filtered(effectSection(category), query));
        } else {
            addSection(out, filtered(skinEntries, query));
            addSection(out, filtered(capeEntries, query));
            for (String family : WardrobeItems.families()) {
                addSection(out, filtered(effectSection(family), query));
            }
        }
        return out;
    }

    /** Every entry, regardless of the active filter. */
    List<Entry> entries() {
        List<Entry> out = new ArrayList<Entry>();
        out.addAll(skinEntries);
        out.addAll(capeEntries);
        for (String family : WardrobeItems.families()) {
            out.addAll(effectSection(family));
        }
        return out;
    }

    List<Entry> visibleEntries() {
        List<Entry> out = new ArrayList<Entry>();
        for (List<Entry> section : sections()) {
            out.addAll(section);
        }
        return out;
    }

    int visibleEntryCount() {
        return visibleEntries().size();
    }

    /** Search first, then the Worn-only toggle. */
    private List<Entry> filtered(List<Entry> section, String query) {
        List<Entry> base = matching(section, query);
        if (!wornOnly) {
            return base;
        }
        List<Entry> out = new ArrayList<Entry>();
        for (Entry entry : base) {
            if (entry.isWorn()) {
                out.add(entry);
            }
        }
        return out;
    }

    private static void addSection(List<List<Entry>> out, List<Entry> section) {
        if (!section.isEmpty()) {
            out.add(section);
        }
    }

    /** Entries whose name, description or family contains the query (case-insensitive). */
    private static List<Entry> matching(List<Entry> section, String query) {
        if (query.isEmpty()) {
            return section;
        }
        List<Entry> out = new ArrayList<Entry>();
        for (Entry entry : section) {
            if (entry.name.toLowerCase(Locale.ROOT).contains(query)
                    || entry.description.toLowerCase(Locale.ROOT).contains(query)
                    || entry.family.toLowerCase(Locale.ROOT).contains(query)) {
                out.add(entry);
            }
        }
        return out;
    }

    private List<Entry> effectSection(String family) {
        List<Entry> section = effectSections.get(family);
        if (section == null) {
            section = new ArrayList<Entry>();
            List<WardrobeItems.Item> items = new ArrayList<WardrobeItems.Item>();
            for (WardrobeItems.Item item : WardrobeItems.effects()) {
                if (family.equals(item.family)) {
                    items.add(item);
                }
            }
            /* Same as the cape list: a None card to take the whole family off. */
            if (!items.isEmpty()) {
                final WardrobeItems.Item first = items.get(0);
                section.add(new Entry(family, TranslateText.NONE.getText(),
                        String.format(TranslateText.WARDROBE_TAKE_OFF.getText(),
                                family.toLowerCase(Locale.ROOT)), 0, null, false,
                        () -> !first.moduleEnabled(), first::takeOff));
            }
            for (final WardrobeItems.Item item : items) {
                section.add(new Entry(family, item.name, item.description, item.color, null,
                        false, item::isWorn, () -> {
                            if (item.isWorn()) {
                                item.takeOff();
                            } else {
                                item.wear();
                            }
                        }));
            }
            effectSections.put(family, section);
        }
        return section;
    }

    /** One thing the wardrobe can list: a skin, a cape or an effect style. */
    static final class Entry {
        final String family;
        final String name;
        final String description;
        final int color;
        final Object image;
        final boolean upload;
        final boolean premium;
        Supplier<Boolean> worn;
        final Runnable activate;

        Entry(String family, String name, String description, int color, Object image,
              boolean upload, Supplier<Boolean> worn, Runnable activate) {
            this(family, name, description, color, image, upload, false, worn, activate);
        }

        Entry(String family, String name, String description, int color, Object image,
              boolean upload, boolean premium, Supplier<Boolean> worn, Runnable activate) {
            this.family = family;
            this.name = name == null ? "?" : name;
            this.description = description == null ? "" : description;
            this.color = color;
            this.image = image;
            this.upload = upload;
            this.premium = premium;
            this.worn = worn;
            this.activate = activate;
        }

        boolean isWorn() {
            try {
                return Boolean.TRUE.equals(worn.get());
            } catch (Throwable ignored) {
                return false;
            }
        }
    }
}
