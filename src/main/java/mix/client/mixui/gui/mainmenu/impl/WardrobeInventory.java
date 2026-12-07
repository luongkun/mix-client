package mix.client.mixui.gui.mainmenu.impl;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import mix.client.mixui.Mix;
import mix.client.mixui.management.badge.Badge;
import mix.client.mixui.management.badge.BadgeManager;
import mix.client.mixui.management.cape.CapeManager;
import mix.client.mixui.management.cape.impl.Cape;
import mix.client.mixui.management.cape.impl.CustomCape;
import mix.client.mixui.management.cape.impl.NormalCape;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.notification.NotificationType;

/**
 * The wardrobe's inventory: every card the grid can list (capes and effect
 * styles), the active category and search/worn filters, and the action behind
 * each card (wear a cape, toggle an effect).
 *
 * <p>This is the data half of {@link WardrobeScene}; the scene owns drawing,
 * layout and input. Keeping it here means the list can be read without a
 * NanoVG context.</p>
 */
final class WardrobeInventory {

    static final String ALL = "All";

    static final String CAPES = "Capes";

    static final String BADGES = "Badges";

    private String category = ALL;
    private List<String> categoryNames;
    private final List<Entry> capeEntries = new ArrayList<Entry>();
    private final List<Entry> badgeEntries = new ArrayList<Entry>();
    private final Map<String, List<Entry>> effectSections = new HashMap<String, List<Entry>>();
    private final StringBuilder searchQuery = new StringBuilder();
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
      * Reloads the cape list at most every two seconds. Returns true when the list
      * was actually rebuilt, so the scene can drop its image-size cache.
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
        if (badgeEntries.isEmpty()) {
            buildBadges();
        }
        return true;
    }

    private void buildBadges() {
        final BadgeManager manager = Mix.getInstance().getBadgeManager();
        badgeEntries.add(new Entry(BADGES, TranslateText.NONE.getText(), "Remove your nametag badge",
                0, null, () -> manager.current() == null, () -> manager.wear(null)));
        for (final Badge badge : manager.badges()) {
            badgeEntries.add(new Entry(BADGES, badge.name, badge.hint, badge.tint, badge,
                    () -> manager.isWorn(badge),
                    () -> manager.wear(manager.isWorn(badge) ? null : badge)));
        }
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
                    0, sample, cape.isPremium() && !none, () -> {
                        Cape current = manager.getCurrentCape();
                        return current != null && current.getName().equals(cape.getName());
                    }, () -> wearCape(cape)));
        }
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

    int wornTotal() {
        Cape current = Mix.getInstance().getCapeManager().getCurrentCape();
        return WardrobeItems.wornCount()
                + (Mix.getInstance().getBadgeManager().current() != null ? 1 : 0)
                + (current != null && !"None".equals(current.getName()) ? 1 : 0);
    }

    int inventoryTotal() {
        /* Must match what the All section lists: capes plus every effect card,
           including each family's None card. */
        return capeEntries.size() + badgeEntries.size()
                + WardrobeItems.effects().size() + WardrobeItems.families().size();
    }

    int categoryCount(String name) {
        if (ALL.equals(name)) {
            return inventoryTotal();
        }
        if (CAPES.equals(name)) {
            return capeEntries.size();
        }
        if (BADGES.equals(name)) {
            return badgeEntries.size();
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
            out.add(BADGES);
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
        if (CAPES.equals(category)) {
            out.add(filtered(capeEntries, query));
        } else if (BADGES.equals(category)) {
            out.add(filtered(badgeEntries, query));
        } else if (!ALL.equals(category)) {
            out.add(filtered(effectSection(category), query));
        } else {
            addSection(out, filtered(badgeEntries, query));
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
        out.addAll(badgeEntries);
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
                                family.toLowerCase(Locale.ROOT)), 0, null,
                        () -> !first.moduleEnabled(), first::takeOff));
            }
            for (final WardrobeItems.Item item : items) {
                section.add(new Entry(family, item.name, item.description, item.color, null,
                        item::isWorn, () -> {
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

    /** One thing the wardrobe can list: a cape or an effect style. */
    static final class Entry {
        final String family;
        final String name;
        final String description;
        final int color;
        final Object image;
        final boolean premium;
        Supplier<Boolean> worn;
        final Runnable activate;

        Entry(String family, String name, String description, int color, Object image,
              Supplier<Boolean> worn, Runnable activate) {
            this(family, name, description, color, image, false, worn, activate);
        }

        Entry(String family, String name, String description, int color, Object image,
              boolean premium, Supplier<Boolean> worn, Runnable activate) {
            this.family = family;
            this.name = name == null ? "?" : name;
            this.description = description == null ? "" : description;
            this.color = color;
            this.image = image;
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
