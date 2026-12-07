package mix.client.mixui.management.wardrobe;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import mix.client.mixui.Mix;

/**
 * Manages wearable 3D character cosmetics in the Wardrobe (Wings, Hats, Face, Halos, Bandanas, Pets, Back).
 * Powered by ported open-source 3D models & UV textures (Canelex DragonWings, SimpleHats Blockbench models,
 * HyperiumClient models, OpenCosmetics MiniGolem). Persists equipped slots to {@code mixclient/wardrobe.json}.
 */
public final class WardrobeCosmeticManager {

    public enum Slot {
        MORPH("Morphs"),
        WINGS("Wings"),
        HAT("Hats"),
        FACE("Face"),
        HALO("Halos"),
        BANDANA("Bandanas"),
        PET("Pets"),
        BACK("Back");

        private final String label;

        Slot(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public enum Cosmetic {
        // =====================================================================
        // MORPHS — Full-body client-side Mob model replacements (1.8.9 native)
        // =====================================================================
        MORPH_SKELETON("morph_skeleton", "Skeleton", Slot.MORPH, 0xE2E8F0, 0x64748B, null, false),
        MORPH_TUNG_TUNG_SAHUR("morph_tung_tung_sahur", "Tung Tung Sahur", Slot.MORPH, 0xC6864E, 0x7A4A26, null, false),
        MORPH_WITHER_SKELETON("morph_wither_skeleton", "Wither Skeleton", Slot.MORPH, 0x27272A, 0x52525B, null, false),
        MORPH_ZOMBIE("morph_zombie", "Zombie", Slot.MORPH, 0x4D7C0F, 0x0284C7, null, false),
        MORPH_PIGMAN("morph_pigman", "Zombie Pigman", Slot.MORPH, 0xF472B6, 0x65A30D, null, false),
        MORPH_ENDERMAN("morph_enderman", "Enderman", Slot.MORPH, 0x18181B, 0xC084FC, null, false),
        MORPH_CREEPER("morph_creeper", "Creeper", Slot.MORPH, 0x22C55E, 0x14532D, null, false),
        MORPH_IRON_GOLEM("morph_iron_golem", "Iron Golem", Slot.MORPH, 0xCBD5E1, 0x4ADE80, null, false),
        MORPH_BLAZE("morph_blaze", "Blaze", Slot.MORPH, 0xF97316, 0xFDE047, null, false),
        MORPH_SNOW_GOLEM("morph_snow_golem", "Snow Golem", Slot.MORPH, 0xF8FAFC, 0xEA580C, null, false),
        MORPH_WITCH("morph_witch", "Witch", Slot.MORPH, 0x581C87, 0x15803D, null, false),
        MORPH_WOLF("morph_wolf", "Wolf", Slot.MORPH, 0xD6D3D1, 0x78716C, null, false),

        // =====================================================================
        // WINGS — Asura, Volt, Butterfly 1-10 + Canelex DragonWings
        // =====================================================================
        ASURA_WINGS("asura_wings", "Asura Wings", Slot.WINGS, 0xDC2626, 0x18181B, "asura_wings", false),
        VOLT_WINGS("volt_wings", "Volt Wings", Slot.WINGS, 0x38BDF8, 0xFDE047, "volt_wings", false),
        RK_ANGEL_WINGS("rk_angel_wings", "Seraph Wings", Slot.WINGS, 0xF8FAFC, 0xE2E8F0, "tex:rk_angel_wings", false),
        RK_FALLEN_WINGS("rk_fallen_wings", "Fallen Wings", Slot.WINGS, 0x1E1B4B, 0x475569, "tex:rk_fallen_wings", false),
        RK_FLANDRE_WINGS("rk_flandre_wings", "Crystal Wings", Slot.WINGS, 0xF43F5E, 0x38BDF8, "tex:rk_flandre_wings", false),
        RK_KUROYUKI_WINGS("rk_kuroyuki_wings", "Kuroyuki Wings", Slot.WINGS, 0x312E81, 0xA855F7, "tex:rk_kuroyuki_wings", false),
        RK_MECH_WINGS("rk_mech_wings", "Mech Wings", Slot.WINGS, 0x64748B, 0x38BDF8, "tex:rk_mech_wings", false),
        RK_METAL_WINGS("rk_metal_wings", "Metal Wings", Slot.WINGS, 0x94A3B8, 0xCBD5E1, "tex:rk_metal_wings", false),
        BUTTERFLY_WINGS_1("butterfly_wings_1", "Butterfly I", Slot.WINGS, 0xF472B6, 0xFCE7F3, "butterfly_wings_1", false),
        BUTTERFLY_WINGS_2("butterfly_wings_2", "Butterfly II", Slot.WINGS, 0x38BDF8, 0xE0F2FE, "butterfly_wings_2", false),
        BUTTERFLY_WINGS_3("butterfly_wings_3", "Butterfly III", Slot.WINGS, 0xA855F7, 0xF3E8FF, "butterfly_wings_3", false),
        BUTTERFLY_WINGS_4("butterfly_wings_4", "Butterfly IV", Slot.WINGS, 0x22C55E, 0xDCFCE7, "butterfly_wings_4", false),
        BUTTERFLY_WINGS_5("butterfly_wings_5", "Butterfly V", Slot.WINGS, 0xF59E0B, 0xFEF3C7, "butterfly_wings_5", false),
        BUTTERFLY_WINGS_6("butterfly_wings_6", "Butterfly VI", Slot.WINGS, 0xEF4444, 0xFEE2E2, "butterfly_wings_6", false),
        BUTTERFLY_WINGS_7("butterfly_wings_7", "Butterfly VII", Slot.WINGS, 0x14B8A6, 0xCCFBF1, "butterfly_wings_7", false),
        BUTTERFLY_WINGS_8("butterfly_wings_8", "Butterfly VIII", Slot.WINGS, 0x6366F1, 0xE0E7FF, "butterfly_wings_8", false),
        BUTTERFLY_WINGS_9("butterfly_wings_9", "Butterfly IX", Slot.WINGS, 0xEC4899, 0xFBCFE8, "butterfly_wings_9", false),
        BUTTERFLY_WINGS_10("butterfly_wings_10", "Butterfly X", Slot.WINGS, 0xEAB308, 0xFEF9C3, "butterfly_wings_10", false),
        DRAGON_WINGS("dragon_wings", "Dragon Wings", Slot.WINGS, 0x9B5DE5, 0x241B2F, null, false),
        ANGEL_WINGS("angel_wings", "Angel Wings", Slot.WINGS, 0xF8FAFC, 0xDBEAFE, null, false),
        DEMON_WINGS("demon_wings", "Demon Wings", Slot.WINGS, 0xEF4444, 0x7F1D1D, null, false),
        CYBER_WINGS("cyber_wings", "Cyber Wings", Slot.WINGS, 0x38BDF8, 0x0F172A, null, false),
        PHOENIX_WINGS("phoenix_wings", "Phoenix Wings", Slot.WINGS, 0xF97316, 0xFACC15, null, false),
        SAKURA_WINGS("sakura_wings", "Sakura Wings", Slot.WINGS, 0xF472B6, 0xFCE7F3, null, false),
        EMERALD_WINGS("emerald_wings", "Emerald Wings", Slot.WINGS, 0x10B981, 0x064E3B, null, false),

        // =====================================================================
        // HATS — SimpleHats Blockbench JSON + Hyperium 1.8.9 models
        // =====================================================================
        ROYAL_CROWN("royal_crown", "Royal Crown", Slot.HAT, 0xFACC15, 0xEF4444, "bigcrown", false),
        TOP_HAT("top_hat", "Top Hat", Slot.HAT, 0x1E293B, 0xDC2626, "tophat", false),
        WITCH_HAT("witch_hat", "Witch Hat", Slot.HAT, 0x4C1D95, 0xF59E0B, "zigzagwitchhat", false),
        SANTA_HAT("santa_hat", "Santa Hat", Slot.HAT, 0xDC2626, 0xF8FAFC, "santahat", false),
        COWBOY_HAT("cowboy_hat", "Cowboy Hat", Slot.HAT, 0x92400E, 0xD97706, "cowboy", false),
        CAT_EARS("cat_ears", "Cat Ears Hat", Slot.HAT, 0xF1F5F9, 0xF472B6, "cat_hat", false),
        BUNNY_EARS("bunny_ears", "Bunny Hat", Slot.HAT, 0xF8FAFC, 0xF472B6, "bunnyhat", false),
        FOX_HAT("fox_hat", "Fox Ears", Slot.HAT, 0xEA580C, 0xFFF7ED, "foxhat", false),
        DEVIL_HORNS("devil_horns", "Demon Horns", Slot.HAT, 0xB91C1C, 0x450A0A, "demonhorns", false),
        CRYSTAL_HORNS("crystal_horns", "Crystal Horns", Slot.HAT, 0x38BDF8, 0xE0F2FE, "crystal_horns", false),
        DRAGON_SKULL("dragon_skull", "Dragon Skull", Slot.HAT, 0xCBD5E1, 0x475569, "dragonskull", false),
        ENDER_SKULL("ender_skull", "Ender Skull", Slot.HAT, 0x312E81, 0xC084FC, "dragonskullender", false),
        ICE_DRAGON_SKULL("ice_dragon_skull", "Ice Skull", Slot.HAT, 0x7DD3FC, 0x0369A1, "icedragonskull", false),
        BAT_WING_HAT("bat_wing_hat", "Bat Wing Hat", Slot.HAT, 0x1E1B4B, 0x6366F1, "batwinghat", false),
        WINGED_HELMET("winged_helmet", "Winged Helm", Slot.HAT, 0xF1F5F9, 0xFACC15, "winghat", false),
        VIKING_HELMET("viking_helmet", "Viking Helm", Slot.HAT, 0x64748B, 0xCBD5E1, "vikinghat", false),
        ASTRONAUT_HELMET("astronaut_helmet", "Astronaut", Slot.HAT, 0xF8FAFC, 0x38BDF8, "astronaut", false),
        BEAR_BEANIE("bear_beanie", "Cozy Beanie", Slot.HAT, 0xDC2626, 0xFCA5A5, "beanie", false),
        FLOWER_CROWN("flower_crown", "Flower Crown", Slot.HAT, 0xF472B6, 0x4ADE80, "flowercrown", false),
        DEER_ANTLERS("deer_antlers", "Deer Antlers", Slot.HAT, 0x92400E, 0xD97706, "antlers", false),
        FEZ_HAT("fez_hat", "Fez Hat", Slot.HAT, 0xB91C1C, 0xFACC15, null, false),
        LEGO_HAT("lego_hat", "Lego Hat", Slot.HAT, 0xEF4444, 0xFACC15, null, false),
        PENGUIN_HAT("penguin_hat", "Penguin Hat", Slot.HAT, 0x1E293B, 0xF97316, "penguinhat", false),
        UNICORN_HORN("unicorn_horn", "Unicorn Horn", Slot.HAT, 0xF472B6, 0xFDE047, "unicornhorn", false),
        PIKA_EARS("pika_ears", "Pika Ears", Slot.HAT, 0xFACC15, 0x18181B, "pika_ears", false),
        EEVEE_EARS("eevee_ears", "Eevee Ears", Slot.HAT, 0xB45309, 0xFEF3C7, "eevee_ears", false),
        NEKO_EARS("neko_ears", "Neko Ears", Slot.HAT, 0xF8FAFC, 0xF472B6, "nekoears", false),
        LONG_FOX_EARS("long_fox_ears", "Long Fox Ears", Slot.HAT, 0xEA580C, 0xFFF7ED, "longfoxears", false),
        ARCTIC_FOX_HAT("arctic_fox_hat", "Arctic Fox Hat", Slot.HAT, 0xE2E8F0, 0x94A3B8, "greyfoxhat", false),
        SLIME_HEAD("slime_head", "Slime Head", Slot.HAT, 0x4ADE80, 0x16A34A, "slime_head", false),
        MUSHROOM_CAP("mushroom_cap", "Mushroom Cap", Slot.HAT, 0xDC2626, 0xF8FAFC, "redshroomcap", false),
        CHEF_HAT("chef_hat", "Chef Hat", Slot.HAT, 0xF8FAFC, 0xCBD5E1, "chefshat", false),
        SOMBRERO("sombrero", "Sombrero", Slot.HAT, 0xF59E0B, 0xEF4444, "sombrero", false),
        DRAGON_HEAD("dragon_head", "Dragon Head", Slot.HAT, 0x1E1B4B, 0xA855F7, "dragonhead", false),
        ELF_HAT("elf_hat", "Elf Hat", Slot.HAT, 0x16A34A, 0xFACC15, "elfhat", false),
        GOLD_CROWN("gold_crown", "Gold Crown", Slot.HAT, 0xFACC15, 0xF59E0B, "crown", false),
        RIBBON_BERET("ribbon_beret", "Ribbon Beret", Slot.HAT, 0xEC4899, 0xFBCFE8, "beret_ribbon", false),
        BASEBALL_CAP("baseball_cap", "Baseball Cap", Slot.HAT, 0x2563EB, 0x93C5FD, "baseballhat", false),
        BACKWARDS_CAP("backwards_cap", "Backwards Cap", Slot.HAT, 0xDC2626, 0xFCA5A5, "capbackwards", false),
        PIRATE_HAT("pirate_hat", "Pirate Hat", Slot.HAT, 0x1E293B, 0xFACC15, "bicorne", false),
        BOWLER_HAT("bowler_hat", "Bowler Hat", Slot.HAT, 0x334155, 0x94A3B8, "bowler", false),
        DRUID_ANTLERS("druid_antlers", "Druid Antlers", Slot.HAT, 0x15803D, 0x86EFAC, "druid_antlers", false),
        FISHING_HAT("fishing_hat", "Fishing Hat", Slot.HAT, 0x78716C, 0xD6D3D1, "fishing_hat", false),
        SONIC_HOOD("sonic_hood", "Blue Hood", Slot.HAT, 0x2563EB, 0x60A5FA, "sonichood", false),
        RABBIT_EARS("rabbit_ears", "Rabbit Ears", Slot.HAT, 0xF8FAFC, 0xF472B6, "rabbitears", false),
        TOP_CAT_HAT("top_cat_hat", "Top Cat Hat", Slot.HAT, 0x1E293B, 0xF472B6, "topcathat", false),
        VIKING_BEARD("viking_beard", "Viking Beard", Slot.HAT, 0x92400E, 0xCBD5E1, "vikinghatbeard", false),
        BROWN_SHROOM("brown_shroom", "Shroom Cap", Slot.HAT, 0x92400E, 0xFDE68A, "shroomcap", false),
        TANUKI_LEAF("tanuki_leaf", "Tanuki Leaf", Slot.HAT, 0x22C55E, 0x86EFAC, "tanuki_leaf", false),
        FLOWER_HEAD("flower_head", "Head Flower", Slot.HAT, 0xF472B6, 0xFDE047, "floweronhead", false),
        LIL_BOWS("lil_bows", "Twin Bows", Slot.HAT, 0xEC4899, 0xF9A8D4, "lil_bows", false),
        ACORN_HAT("acorn_hat", "Acorn Hat", Slot.HAT, 0x78350F, 0xD97706, "acornhat", false),
        BUCKET_HAT("bucket_hat", "Bucket Helm", Slot.HAT, 0x64748B, 0xCBD5E1, "bucket", false),
        BURGER_HAT("burger_hat", "Burger Hat", Slot.HAT, 0xD97706, 0x22C55E, "burgerhat", false),
        BREAD_HAT("bread_hat", "Bread Hat", Slot.HAT, 0xB45309, 0xFDE68A, "breadhat", false),
        PARTY_HAT("party_hat", "Party Hat", Slot.HAT, 0xEC4899, 0xFDE047, "partyhat", false),
        JESTER_HAT("jester_hat", "Jester Hat", Slot.HAT, 0x7C3AED, 0xFACC15, "jesterhat", false),
        STRAWBERRY_HAT("strawberry_hat", "Strawberry Hat", Slot.HAT, 0xEF4444, 0x22C55E, "strawberry_hat", false),
        USHANKA("ushanka", "Ushanka", Slot.HAT, 0x475569, 0xCBD5E1, "ushanka", false),
        BEE_HAT("bee_hat", "Bee Hat", Slot.HAT, 0xFACC15, 0x18181B, "beehat", false),
        POLICE_HELMET("police_helmet", "Police Helm", Slot.HAT, 0x1D4ED8, 0xFACC15, "policebucket", false),
        POLICE_SIREN("police_siren", "Police Siren", Slot.HAT, 0xEF4444, 0x2563EB, "policesiren", false),
        APPLE_HAT("apple_hat", "Apple Hat", Slot.HAT, 0xDC2626, 0x22C55E, "apple", false),
        CAKE_HAT("cake_hat", "Cake Hat", Slot.HAT, 0xF8FAFC, 0xEF4444, "christmascakehat", false),
        CHEESE_SLICE("cheese_slice", "Cheese Slice", Slot.HAT, 0xFACC15, 0xD97706, "cheeseslice", false),
        CHEESE_MAN("cheese_man", "Cheese Head", Slot.HAT, 0xFDE047, 0xB45309, "stinkycheeseman", false),
        TV_HEAD("tv_head", "TV Head", Slot.HAT, 0x334155, 0x38BDF8, "tvhead", false),
        TV_HEAD_RAT("tv_head_rat", "TV Rat Head", Slot.HAT, 0x334155, 0xF472B6, "tvheadrat", false),
        TV_HEAD_STATIC("tv_head_static", "TV Static", Slot.HAT, 0x1E293B, 0x94A3B8, "tvheadstatic", false),
        BIG_RIBBON("big_ribbon", "Big Ribbon", Slot.HAT, 0xEC4899, 0xF9A8D4, "bigribbon", false),
        BIG_BRAIN("big_brain", "Big Brain", Slot.HAT, 0xF472B6, 0xFCE7F3, "bigbrain", false),
        MINER_HAT("miner_hat", "Miner Helmet", Slot.HAT, 0xFACC15, 0xFDE68A, "minerhat", false),
        TOAST_HAT("toast_hat", "Toast Hat", Slot.HAT, 0xD97706, 0xFEF3C7, "toast", false),
        TRAFFIC_CONE("traffic_cone", "Traffic Cone", Slot.HAT, 0xF97316, 0xF8FAFC, "traffic_cone", false),
        TECHNO_CROWN("techno_crown", "Techno Crown", Slot.HAT, 0xFACC15, 0xEF4444, "techno_crown", false),
        HALLOWEEN_HORNS("halloween_horns", "Spooky Horns", Slot.HAT, 0xF97316, 0x18181B, "halloween_318", false),
        HALLOWEEN_HAT("halloween_hat", "Halloween Hat", Slot.HAT, 0x7C3AED, 0xF97316, "halloween_319", false),
        HALLOWEEN_EARS("halloween_ears", "Bat Ears", Slot.HAT, 0x18181B, 0xEF4444, "halloween_320", false),
        ALIEN_ANTENNAE("alien_antennae", "Alien Antennae", Slot.HAT, 0x22C55E, 0x86EFAC, "alien_antennae", false),
        AZUMANGA_HAT("azumanga_hat", "Azumanga Hat", Slot.HAT, 0xFACC15, 0xF8FAFC, "azumanga_hat", false),
        SLIME_CUBE("slime_cube", "Slime Cube", Slot.HAT, 0x4ADE80, 0x16A34A, "slime_cube_dnd", false),
        BURNING_CAP("burning_cap", "Flame Commander", Slot.HAT, 0xDC2626, 0xFACC15, "burning_m_bison", false),
        CHI_EARS("chi_ears", "Chi Ears", Slot.HAT, 0xF8FAFC, 0xEC4899, "chi_ears", false),
        CHICKEN_HEAD("chicken_head", "Chicken Mask", Slot.HAT, 0xF8FAFC, 0xEF4444, "chickenhead", false),
        CADDY_CAP("caddy_cap", "Caddy Cap", Slot.HAT, 0x15803D, 0xF8FAFC, "caddycap", false),
        ARTSY_BERET("artsy_beret", "Artist Beret", Slot.HAT, 0x6366F1, 0xF472B6, "artsy", false),
        AEGIS_HELM("aegis_helm", "Aegis Crown", Slot.HAT, 0x38BDF8, 0xFACC15, "aegishat", false),
        LICH_CROWN("lich_crown", "Lich Crown", Slot.HAT, 0x7C3AED, 0xC084FC, "amalgalichhat", false),
        BRICK_HAT("brick_hat", "Brick Block", Slot.HAT, 0xB45309, 0x78350F, "brownbrick", false),
        FRONT_HORNS("front_horns", "Bull Horns", Slot.HAT, 0xE2E8F0, 0x475569, "fronthorns", false),
        LARGE_HORNS("large_horns", "Great Horns", Slot.HAT, 0x1E1B4B, 0xEF4444, "largehorns", false),
        MEGA_HELM("mega_helm", "Mega Helm", Slot.HAT, 0x2563EB, 0x38BDF8, "megamanhat", false),
        FULL_DIAMOND_HELM("full_diamond_helm", "Diamond Helm", Slot.HAT, 0x22D3EE, 0xA5F3FC, "fulldiamondhelm", false),
        FULL_GOLD_HELM("full_gold_helm", "Gold Helm", Slot.HAT, 0xFACC15, 0xFEF08A, "fullgoldhelm", false),
        FULL_IRON_HELM("full_iron_helm", "Iron Helm", Slot.HAT, 0xCBD5E1, 0xF1F5F9, "fullironhelm", false),
        FULL_STEEL_HELM("full_steel_helm", "Steel Helm", Slot.HAT, 0x64748B, 0x94A3B8, "fullsteelhelm", false),
        FINN_HOOD("finn_hood", "Finn Hood", Slot.HAT, 0xF8FAFC, 0xE2E8F0, "finnhood", false),
        JACKO_HAT("jacko_hat", "Jack-O Hat", Slot.HAT, 0xF97316, 0xFDE047, "jackohat", false),
        FAKE_FIRE("fake_fire", "Flame Crown", Slot.HAT, 0xEF4444, 0xFACC15, "fakefire", false),
        FIREWORKS_HAT("fireworks_hat", "Fireworks Hat", Slot.HAT, 0xEC4899, 0x38BDF8, "fireworks", false),
        CHRISTMAS_TREE("christmas_tree", "Xmas Tree", Slot.HAT, 0x16A34A, 0xEF4444, "christmastree", false),
        CANDLE_HAT("candle_hat", "Candle Hat", Slot.HAT, 0xFEF3C7, 0xF97316, "candleonhead", false),
        EXPLORER_HAT("explorer_hat", "Explorer Hat", Slot.HAT, 0x92400E, 0xD97706, "explorerhat", false),
        DOCTOR_HAT("doctor_hat", "Doctor Mirror", Slot.HAT, 0xE2E8F0, 0x38BDF8, "doctorhat", false),
        DRINKIN_HAT("drinkin_hat", "Drinkin Hat", Slot.HAT, 0xEF4444, 0x38BDF8, "drinkinhat", false),
        DIMMA_HAT("dimma_hat", "Tall Hat", Slot.HAT, 0xF8FAFC, 0xCBD5E1, "dimmahat", false),
        GRINCH_HAT("grinch_hat", "Grinch Hat", Slot.HAT, 0x22C55E, 0xDC2626, "grinchhat", false),
        ICE_CREAM_HAT("ice_cream_hat", "Soft Serve", Slot.HAT, 0xF8FAFC, 0xF472B6, "dairyqueen", false),
        LIL_BOW("lil_bow", "Lil Bow", Slot.HAT, 0xEC4899, 0xFBCFE8, "lilbow", false),
        DUM_HAT("dum_hat", "Cone Cap", Slot.HAT, 0xE2E8F0, 0x64748B, "dumhat", false),
        DISCIPLINE_HAT("discipline_hat", "Discipline Hat", Slot.HAT, 0x78350F, 0xFACC15, "hat_of_discipline", false),
        HAT_ICON("hat_icon", "Classic Cap", Slot.HAT, 0x3B82F6, 0x93C5FD, "haticon", false),
        HOST_HAT("host_hat", "Host Hat", Slot.HAT, 0x1E293B, 0xFACC15, "hosthat", false),

        // =====================================================================
        // FACE — SimpleHats Blockbench JSON headphones, shades & masks
        // =====================================================================
        HEADPHONES_BLUE("headphones_blue", "Blue Headset", Slot.FACE, 0x2563EB, 0x38BDF8, "headphonesblue", false),
        HEADPHONES_PINK("headphones_pink", "Pink Headset", Slot.FACE, 0xEC4899, 0xF9A8D4, "headphonespink", false),
        HEADPHONES_RED("headphones_red", "Red Headset", Slot.FACE, 0xDC2626, 0xFCA5A5, "headphonesred", false),
        PIXEL_SUNGLASSES("pixel_sunglasses", "Sunglasses", Slot.FACE, 0x09090B, 0xE2E8F0, "sunglasses", false),
        CYBER_SHADES("cyber_shades", "Cyber Shades", Slot.FACE, 0x0F172A, 0x22D3EE, "triangleshades", false),
        GHOST_MASK("ghost_mask", "Ghost Mask", Slot.FACE, 0xF8FAFC, 0x1E293B, "ghostmask", false),
        HOCKEY_MASK("hockey_mask", "Hockey Mask", Slot.FACE, 0xF1F5F9, 0xDC2626, "hockeymask", false),
        ROUND_GLASSES("round_glasses", "Round Glasses", Slot.FACE, 0x1E293B, 0x38BDF8, "circular_glasses", false),
        SPORT_SHADES("sport_shades", "Sport Shades", Slot.FACE, 0x0F172A, 0xF97316, "sport_sunglasses", false),
        ANGRY_MASK("angry_mask", "Angry Mask", Slot.FACE, 0xDC2626, 0xF8FAFC, "angrymask", false),
        HORSE_MASK("horse_mask", "Horse Mask", Slot.FACE, 0x92400E, 0xD97706, "horsemask", false),
        BIG_SHADES("big_shades", "Big Shades", Slot.FACE, 0x09090B, 0x38BDF8, "sunglassesbig", false),
        RIM_GLASSES("rim_glasses", "Rim Glasses", Slot.FACE, 0x1E293B, 0x94A3B8, "rimglasses", false),
        SLEEP_MASK("sleep_mask", "Sleep Mask", Slot.FACE, 0x6366F1, 0xC7D2FE, "sleepeyemask", false),
        MONOCLE("monocle", "Monocle", Slot.FACE, 0xFACC15, 0xE0F2FE, "monocle", false),
        GOGGLES("goggles", "Aviator Goggles", Slot.FACE, 0x78350F, 0x38BDF8, "goggles", false),
        PLAGUE_DOCTOR("plague_doctor", "Plague Mask", Slot.FACE, 0x18181B, 0x94A3B8, "plaguedoctor", false),
        DWARF_BEARD("dwarf_beard", "Miner Beard", Slot.FACE, 0x92400E, 0xD97706, "dwarfminerbeard", false),
        DORK_GLASSES("dork_glasses", "Nerd Glasses", Slot.FACE, 0x1E293B, 0xF8FAFC, "dorkglassesandteeth", false),
        BIG_EYES("big_eyes", "Googly Eyes", Slot.FACE, 0xF8FAFC, 0x18181B, "bigeyes", false),
        BINKY("binky", "Binky", Slot.FACE, 0x38BDF8, 0xE0F2FE, "binky", false),
        BLUE_FIRE_EYE("blue_fire_eye", "Blue Flame Eye", Slot.FACE, 0x38BDF8, 0x60A5FA, "bluefireeye", false),
        CAMERA_BEARD("camera_beard", "Camera Beard", Slot.FACE, 0x334155, 0x38BDF8, "camerabeard", false),
        CUCUMBER_MASK("cucumber_mask", "Spa Mask", Slot.FACE, 0x22C55E, 0x86EFAC, "cucumbereyemask", false),
        VIKING_LONG_BEARD("viking_long_beard", "Dwarf Beard", Slot.FACE, 0xB45309, 0xFDE68A, "dwarfbeard", false),
        CLOVER_GLASSES("clover_glasses", "Clover Glasses", Slot.FACE, 0x16A34A, 0xFDE047, "gnome_clover_wig_glasses", false),

        // =====================================================================
        // HALOS — SimpleHats Blockbench JSON floating halos
        // =====================================================================
        ANGEL_HALO("angel_halo", "Angel Halo", Slot.HALO, 0xFDE047, 0xFEF9C3, "halo", false),
        CYBER_HALO("cyber_halo", "Cyber Halo", Slot.HALO, 0x38BDF8, 0xE0F2FE, "halo", true),
        CRIMSON_HALO("crimson_halo", "Crimson Halo", Slot.HALO, 0xF43F5E, 0xFFE4E6, "halo", true),
        ANGEL_AND_DEVIL("angel_and_devil", "Angel & Devil", Slot.HALO, 0xFACC15, 0xEF4444, "angel_and_devil", false),
        RAINBOW_ORBITERS("rainbow_orbiters", "Rainbow Orbs", Slot.HALO, 0xEC4899, 0x38BDF8, "rainboworbiters", false),
        FLOATING_STAR("floating_star", "Floating Star", Slot.HALO, 0xFDE047, 0xFEF9C3, "floatingstar", false),

        // =====================================================================
        // BANDANAS — SimpleHats Blockbench JSON dyeable bandana (tintindex 0)
        // =====================================================================
        CRIMSON_BANDANA("crimson_bandana", "Crimson Bandana", Slot.BANDANA, 0xDC2626, 0x991B1B, "bandana", false),
        SHADOW_BANDANA("shadow_bandana", "Shadow Bandana", Slot.BANDANA, 0x1E293B, 0x475569, "bandana", false),
        OCEAN_BANDANA("ocean_bandana", "Ocean Bandana", Slot.BANDANA, 0x2563EB, 0x60A5FA, "bandana", false),
        SNOW_BANDANA("snow_bandana", "Snow Bandana", Slot.BANDANA, 0xF8FAFC, 0xCBD5E1, "bandana", false),

        // =====================================================================
        // PETS — OpenCosmetics MiniGolem, Hyperium Hamster, SimpleHats head pets
        // =====================================================================
        MINI_GOLEM("mini_golem", "Mini Golem", Slot.PET, 0xCBD5E1, 0x4ADE80, null, false),
        HAMSTER_PET("hamster_pet", "Hamster Buddy", Slot.PET, 0xD97706, 0xFEF3C7, null, false),
        AXOLOTL_FRIEND("axolotl_friend", "Axolotl Buddy", Slot.PET, 0xF472B6, 0xFCE7F3, "axolotl_on_head", false),
        BEE_FRIEND("bee_friend", "Bee Buddy", Slot.PET, 0xFACC15, 0x1E293B, "bee_on_head", false),
        PENGUIN_BUDDY("penguin_buddy", "Baby Penguin", Slot.PET, 0x1E293B, 0xF8FAFC, "penguinbaby", false),
        SNOWMAN_BUDDY("snowman_buddy", "Snowman Buddy", Slot.PET, 0xF8FAFC, 0xF97316, "snowmanbaby", false),
        CAT_BUDDY("cat_buddy", "Cat Buddy", Slot.PET, 0xF59E0B, 0xFEF3C7, "cat_on_head", false),
        DOLPHIN_BUDDY("dolphin_buddy", "Dolphin Buddy", Slot.PET, 0x38BDF8, 0xE0F2FE, "babydolphin", false),
        TURTLE_BUDDY("turtle_buddy", "Turtle Buddy", Slot.PET, 0x22C55E, 0xBBF7D0, "babyturtle", false),
        PANDA_BUDDY("panda_buddy", "Panda Buddy", Slot.PET, 0xF8FAFC, 0x18181B, "teddy_bear_panda", false),
        CRAB_BUDDY("crab_buddy", "Crab Buddy", Slot.PET, 0xEF4444, 0xFCA5A5, "crabonhead", false),
        CREWMATE_BUDDY("crewmate_buddy", "Mini Crewmate", Slot.PET, 0xEF4444, 0x38BDF8, "baby_crewmate", false),
        BEETLE_BUDDY("beetle_buddy", "Beetle Buddy", Slot.PET, 0x15803D, 0x4ADE80, "beetle_on_head", false),
        CHICKEN_BUDDY("chicken_buddy", "Chicken Buddy", Slot.PET, 0xF8FAFC, 0xF97316, "chickenonhead", false),
        FISH_BUDDY("fish_buddy", "Fish Buddy", Slot.PET, 0xF97316, 0xFDE047, "fishonhead", false),
        TEDDY_BUDDY("teddy_buddy", "Teddy Bear", Slot.PET, 0x92400E, 0xD97706, "teddy_bear", false),
        CATERPILLAR_BUDDY("caterpillar_buddy", "Caterpillar", Slot.PET, 0x22C55E, 0xFDE047, "caterpillar_on_head", false),
        ARTSY_DOLL("artsy_doll", "Mini Doll", Slot.PET, 0xF472B6, 0x6366F1, "artsy_doll", false),
        BEEHOLDER_PET("beeholder_pet", "Beeholder", Slot.PET, 0xFACC15, 0xA855F7, "eyeholder_beeholder", false),
        ALIEN_PHIL("alien_phil", "Alien Buddy", Slot.PET, 0x22C55E, 0xA3E635, "alienphil", false),
        PP_BEAR("pp_bear", "Bear Plushie", Slot.PET, 0x92400E, 0xD97706, "pp_bear_plushie", false),
        PP_RABBIT("pp_rabbit", "Rabbit Plushie", Slot.PET, 0xB45309, 0xFDE68A, "pp_brown_rabbit_plushie", false),
        PP_CAPYBARA("pp_capybara", "Capybara Plush", Slot.PET, 0xA16207, 0xFEF3C7, "pp_capybara_plushie", false),
        PP_CAT("pp_cat", "Cat Plushie", Slot.PET, 0xF59E0B, 0xFEF3C7, "pp_cat_plushie", false),
        PP_DOG("pp_dog", "Dog Plushie", Slot.PET, 0xD97706, 0xF8FAFC, "pp_dog_plushie", false),
        PP_DOLPHIN("pp_dolphin", "Dolphin Plush", Slot.PET, 0x38BDF8, 0xE0F2FE, "pp_dolphin_plushie", false),
        PP_DUCK("pp_duck", "Duck Plushie", Slot.PET, 0xFACC15, 0xF97316, "pp_duck_plushie", false),
        PP_ELEPHANT("pp_elephant", "Elephant Plush", Slot.PET, 0x94A3B8, 0xE2E8F0, "pp_elephant_plushie", false),
        PP_FENNEC("pp_fennec", "Fennec Plushie", Slot.PET, 0xF59E0B, 0xFFFBEB, "pp_fennec_fox_plushie", false),
        PP_FROG("pp_frog", "Frog Plushie", Slot.PET, 0x22C55E, 0x86EFAC, "pp_frog_plushie", false),
        PP_GOOSE("pp_goose", "Goose Plushie", Slot.PET, 0xF8FAFC, 0xF97316, "pp_goose_plushie", false),
        PP_HEDGEHOG("pp_hedgehog", "Hedgehog Plush", Slot.PET, 0x78350F, 0xD6D3D1, "pp_hedgehog_plushie", false),

        // =====================================================================
        // BACK — Techno Cape + Multi-voxel back gear (Katanas, Jetpack, Scythe)
        // =====================================================================
        TECHNO_CAPE("techno_cape", "Techno Cape", Slot.BACK, 0xDC2626, 0xFACC15, "techno_cape", false),
        TWIN_KATANAS("twin_katanas", "Twin Katanas", Slot.BACK, 0x1E293B, 0xEF4444, null, false),
        SAMURAI_KATANA("samurai_katana", "Samurai Katana", Slot.BACK, 0x18181B, 0xFACC15, null, false),
        JETPACK("jetpack", "Jetpack", Slot.BACK, 0x64748B, 0x38BDF8, null, false),
        ADVENTURE_BACKPACK("adventure_backpack", "Adventure Pack", Slot.BACK, 0x92400E, 0xF59E0B, null, false),
        CYBER_BACKPACK("cyber_backpack", "Cyber Pack", Slot.BACK, 0x0F172A, 0x22D3EE, null, false),
        REAPER_SCYTHE("reaper_scythe", "Reaper Scythe", Slot.BACK, 0x312E81, 0xC084FC, null, false),

        // =====================================================================
        // FULL SIMPLEHATS COLLECTION (176 remaining Blockbench 3D models)
        // =====================================================================
        SH_BANDANARGB("sh_bandanargb", "RGB Bandana", Slot.FACE, 0x3B82F6, 0x93C5FD, "bandanargb", false),
        SH_BASEBALLEASTER("sh_baseballeaster", "Easter Baseball Cap", Slot.HAT, 0xEC4899, 0xFBCFE8, "baseballeaster", false),
        SH_BASEBALLHATFESTIVE("sh_baseballhatfestive", "Festive Baseball Cap", Slot.HAT, 0x10B981, 0xA7F3D0, "baseballhatfestive", false),
        SH_BASEBALLHATJULY("sh_baseballhatjuly", "Summer Baseball Cap", Slot.HAT, 0xF59E0B, 0xFDE68A, "baseballhatjuly", false),
        SH_BASEBALLHATRGB("sh_baseballhatrgb", "RGB Baseball Cap", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "baseballhatrgb", false),
        SH_BEANIEEASTER("sh_beanieeaster", "Easter Beanie", Slot.HAT, 0xEF4444, 0xFCA5A5, "beanieeaster", false),
        SH_BEANIEFESTIVE("sh_beaniefestive", "Festive Beanie", Slot.HAT, 0x06B6D4, 0xA5F3FC, "beaniefestive", false),
        SH_BEANIEJULY("sh_beaniejuly", "Summer Beanie", Slot.HAT, 0xF97316, 0xFED7AA, "beaniejuly", false),
        SH_BEANIERGB("sh_beaniergb", "RGB Beanie", Slot.HAT, 0x6366F1, 0xC7D2FE, "beaniergb", false),
        SH_BEANIESPOOKY("sh_beaniespooky", "Halloween Beanie", Slot.HAT, 0x14B8A6, 0x99F6E4, "beaniespooky", false),
        SH_BEEHATPRIDE("sh_beehatpride", "Beehatpride", Slot.HAT, 0x3B82F6, 0x93C5FD, "beehatpride", false),
        SH_BEEHATTRANS("sh_beehattrans", "Beehattrans", Slot.HAT, 0xEC4899, 0xFBCFE8, "beehattrans", false),
        SH_BIGSTEVEHEAD("sh_bigstevehead", "Mascot Head", Slot.HAT, 0x10B981, 0xA7F3D0, "bigstevehead", false),
        SH_CAMERA("sh_camera", "Camera Head", Slot.HAT, 0xF59E0B, 0xFDE68A, "camera", false),
        SH_CANDYCANE("sh_candycane", "Candy Cane", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "candycane", false),
        SH_CARDBOARD_BOX("sh_cardboard_box", "Cardboard Box", Slot.HAT, 0xEF4444, 0xFCA5A5, "cardboard_box", false),
        SH_CARROTONSTICK("sh_carrotonstick", "Carrot on a Stick", Slot.HAT, 0x06B6D4, 0xA5F3FC, "carrotonstick", false),
        SH_CARTOONEGG("sh_cartoonegg", "Cartoon Egg", Slot.HAT, 0xF97316, 0xFED7AA, "cartoonegg", false),
        SH_CHALK_STICK("sh_chalk_stick", "Chalk Stick", Slot.HAT, 0x6366F1, 0xC7D2FE, "chalk_stick", false),
        SH_CHOCOLATE_SAUCED("sh_chocolate_sauced", "Chocolate Sauced", Slot.HAT, 0x14B8A6, 0x99F6E4, "chocolate_sauced", false),
        SH_CLOCKFACE("sh_clockface", "Clock Head", Slot.HAT, 0x3B82F6, 0x93C5FD, "clockface", false),
        SH_COWBOYRGB("sh_cowboyrgb", "RGB Cowboy Hat", Slot.HAT, 0xEC4899, 0xFBCFE8, "cowboyrgb", false),
        SH_CUPHEAD("sh_cuphead", "Cup Head", Slot.HAT, 0x10B981, 0xA7F3D0, "cuphead", false),
        SH_CYCLOPSEYE("sh_cyclopseye", "Cyclops Eye", Slot.HAT, 0xF59E0B, 0xFDE68A, "cyclopseye", false),
        SH_DANGEREQSUE("sh_dangereqsue", "Dangeresque Shades", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "dangereqsue", false),
        SH_DANGERESQUEJULY("sh_dangeresquejuly", "Summer Dangeresque Sha", Slot.HAT, 0xEF4444, 0xFCA5A5, "dangeresquejuly", false),
        SH_DEJIKO("sh_dejiko", "Dejiko's Hat", Slot.HAT, 0x06B6D4, 0xA5F3FC, "dejiko", false),
        SH_DEMONEYES("sh_demoneyes", "Demon Eyes", Slot.HAT, 0xF97316, 0xFED7AA, "demoneyes", false),
        SH_DIGGER("sh_digger", "Diglett", Slot.HAT, 0x6366F1, 0xC7D2FE, "digger", false),
        SH_DIPPER("sh_dipper", "Dipper", Slot.HAT, 0x14B8A6, 0x99F6E4, "dipper", false),
        SH_DISCOBALL("sh_discoball", "Disco", Slot.HAT, 0x3B82F6, 0x93C5FD, "discoball", false),
        SH_DISGUISE("sh_disguise", "Disguise", Slot.HAT, 0xEC4899, 0xFBCFE8, "disguise", false),
        SH_DOUBLETAKE("sh_doubletake", "Double Take", Slot.HAT, 0x10B981, 0xA7F3D0, "doubletake", false),
        SH_DRUID_ANTLERS_RARE("sh_druid_antlers_rare", "Elder Druid Antlers", Slot.HAT, 0xF59E0B, 0xFDE68A, "druid_antlers_rare", false),
        SH_EASTERHEAD("sh_easterhead", "Easter Island Head", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "easterhead", false),
        SH_EGGCRACKED("sh_eggcracked", "Eggcracked", Slot.HAT, 0xEF4444, 0xFCA5A5, "eggcracked", false),
        SH_EGGHEAD("sh_egghead", "Egg Head", Slot.HAT, 0x06B6D4, 0xA5F3FC, "egghead", false),
        SH_EGGHEADSPOTS("sh_eggheadspots", "Eggheadspots", Slot.HAT, 0xF97316, 0xFED7AA, "eggheadspots", false),
        SH_EGGONHEAD("sh_eggonhead", "Egg on Head", Slot.PET, 0x6366F1, 0xC7D2FE, "eggonhead", false),
        SH_EYEHOLDER_DARK("sh_eyeholder_dark", "Dark Eyeholder", Slot.HAT, 0x14B8A6, 0x99F6E4, "eyeholder_dark", false),
        SH_EYEHOLDER_EVIL("sh_eyeholder_evil", "Evil Eyeholder", Slot.HAT, 0x3B82F6, 0x93C5FD, "eyeholder_evil", false),
        SH_EYEHOLDER_WARM("sh_eyeholder_warm", "Warm Eyeholder", Slot.HAT, 0xEC4899, 0xFBCFE8, "eyeholder_warm", false),
        SH_EYEHOLDER_XANATH("sh_eyeholder_xanath", "Xanath Eyeholder", Slot.HAT, 0x10B981, 0xA7F3D0, "eyeholder_xanath", false),
        SH_EYEPATCH("sh_eyepatch", "Eye Patch", Slot.FACE, 0xF59E0B, 0xFDE68A, "eyepatch", false),
        SH_FAKEBLIGHT("sh_fakeblight", "Blight", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "fakeblight", false),
        SH_FARMERBRIM("sh_farmerbrim", "Farmer Brim", Slot.HAT, 0xEF4444, 0xFCA5A5, "farmerbrim", false),
        SH_FESTIVEANTLERS("sh_festiveantlers", "Festive Antlers", Slot.HAT, 0x06B6D4, 0xA5F3FC, "festiveantlers", false),
        SH_FESTIVERIBBON("sh_festiveribbon", "Festive Ribbon", Slot.HAT, 0xF97316, 0xFED7AA, "festiveribbon", false),
        SH_FEZ("sh_fez", "Fez", Slot.HAT, 0x6366F1, 0xC7D2FE, "fez", false),
        SH_FLAGJULY("sh_flagjuly", "Summer Flag", Slot.HAT, 0x14B8A6, 0x99F6E4, "flagjuly", false),
        SH_FLIES("sh_flies", "Flies", Slot.HAT, 0x3B82F6, 0x93C5FD, "flies", false),
        SH_FLOATINGHEARTS("sh_floatinghearts", "Floating Hearts", Slot.HALO, 0xEC4899, 0xFBCFE8, "floatinghearts", false),
        SH_FRO("sh_fro", "Fro", Slot.HAT, 0x10B981, 0xA7F3D0, "fro", false),
        SH_FROZENHEAD("sh_frozenhead", "Frozen Head", Slot.HAT, 0xF59E0B, 0xFDE68A, "frozenhead", false),
        SH_GNOME("sh_gnome", "Gnome Hat", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "gnome", false),
        SH_GNOME_CLOVER_WIG("sh_gnome_clover_wig", "Gnome Disguise", Slot.HAT, 0xEF4444, 0xFCA5A5, "gnome_clover_wig", false),
        SH_GRANDMADISGUISE("sh_grandmadisguise", "Grandma Disguise", Slot.HAT, 0x06B6D4, 0xA5F3FC, "grandmadisguise", false),
        SH_GREASER("sh_greaser", "Greaser", Slot.HAT, 0xF97316, 0xFED7AA, "greaser", false),
        SH_GREENBIRB("sh_greenbirb", "Green Birb", Slot.HAT, 0x6366F1, 0xC7D2FE, "greenbirb", false),
        SH_GREENSTACHE("sh_greenstache", "Greenstache", Slot.HAT, 0x14B8A6, 0x99F6E4, "greenstache", false),
        SH_HEADBOLTS("sh_headbolts", "Head Bolts", Slot.HAT, 0x3B82F6, 0x93C5FD, "headbolts", false),
        SH_HEADPHONESREGGAE("sh_headphonesreggae", "Headphonesreggae", Slot.HAT, 0xEC4899, 0xFBCFE8, "headphonesreggae", false),
        SH_HEADSHOT("sh_headshot", "Headshot", Slot.HAT, 0x10B981, 0xA7F3D0, "headshot", false),
        SH_HOLYHEAD("sh_holyhead", "Holy Head", Slot.HAT, 0xF59E0B, 0xFDE68A, "holyhead", false),
        SH_JULYDOUBLE("sh_julydouble", "Summer Gear", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "julydouble", false),
        SH_JULYSUNGLASSES("sh_julysunglasses", "Julysunglasses", Slot.FACE, 0xEF4444, 0xFCA5A5, "julysunglasses", false),
        SH_JULYTOPHAT("sh_julytophat", "Julytophat", Slot.HAT, 0x06B6D4, 0xA5F3FC, "julytophat", false),
        SH_KIRBYMOUTHFUL("sh_kirbymouthful", "Mouthful", Slot.FACE, 0xF97316, 0xFED7AA, "kirbymouthful", false),
        SH_LADYBUG_ON_HEAD("sh_ladybug_on_head", "Ladybug Friend", Slot.PET, 0x6366F1, 0xC7D2FE, "ladybug_on_head", false),
        SH_LIGHTNING_EYES("sh_lightning_eyes", "Lightning Eyes", Slot.HAT, 0x14B8A6, 0x99F6E4, "lightning_eyes", false),
        SH_LIL_TERMAGANT("sh_lil_termagant", "Lil' Termagant", Slot.HAT, 0x3B82F6, 0x93C5FD, "lil_termagant", false),
        SH_MADSCIENTIST("sh_madscientist", "Wily Head", Slot.HAT, 0xEC4899, 0xFBCFE8, "madscientist", false),
        SH_MAGIKARP("sh_magikarp", "Magikarp", Slot.HAT, 0x10B981, 0xA7F3D0, "magikarp", false),
        SH_MEDUSA("sh_medusa", "Medusa", Slot.HAT, 0xF59E0B, 0xFDE68A, "medusa", false),
        SH_MILADY_DOLL("sh_milady_doll", "Milady Doll", Slot.PET, 0x8B5CF6, 0xDDD6FE, "milady_doll", false),
        SH_MIMIC_HEAD("sh_mimic_head", "Mimic", Slot.HAT, 0xEF4444, 0xFCA5A5, "mimic_head", false),
        SH_MIMIC_HEAD_DARK("sh_mimic_head_dark", "Dark Mimic", Slot.HAT, 0x06B6D4, 0xA5F3FC, "mimic_head_dark", false),
        SH_MIMIC_HEAD_GOLD("sh_mimic_head_gold", "Gold Mimic", Slot.HAT, 0xF97316, 0xFED7AA, "mimic_head_gold", false),
        SH_MINDFLAYER("sh_mindflayer", "Mindflayer", Slot.HAT, 0x6366F1, 0xC7D2FE, "mindflayer", false),
        SH_MINDFLAYER_ALHOON("sh_mindflayer_alhoon", "Alhoon", Slot.HAT, 0x14B8A6, 0x99F6E4, "mindflayer_alhoon", false),
        SH_MISTLETOE("sh_mistletoe", "Mistletoe", Slot.HAT, 0x3B82F6, 0x93C5FD, "mistletoe", false),
        SH_MOHAWK("sh_mohawk", "Mohawk", Slot.HAT, 0xEC4899, 0xFBCFE8, "mohawk", false),
        SH_MONKEYKING("sh_monkeyking", "Monkey King", Slot.HAT, 0x10B981, 0xA7F3D0, "monkeyking", false),
        SH_MOREEYES("sh_moreeyes", "Eye Head", Slot.HAT, 0xF59E0B, 0xFDE68A, "moreeyes", false),
        SH_MURDERED("sh_murdered", "Murdered", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "murdered", false),
        SH_NYAN_DOLL("sh_nyan_doll", "Nyan Doll", Slot.PET, 0xEF4444, 0xFCA5A5, "nyan_doll", false),
        SH_OCTODAD("sh_octodad", "Octodad", Slot.HAT, 0x06B6D4, 0xA5F3FC, "octodad", false),
        SH_ORANGE_HAT("sh_orange_hat", "Orange Hat", Slot.HAT, 0xF97316, 0xFED7AA, "orange_hat", false),
        SH_PALMTREE("sh_palmtree", "Palm Tree", Slot.HAT, 0x6366F1, 0xC7D2FE, "palmtree", false),
        SH_PAPERBAG("sh_paperbag", "Paper Bag", Slot.HAT, 0x14B8A6, 0x99F6E4, "paperbag", false),
        SH_PAYPAY("sh_paypay", "Paypay", Slot.HAT, 0x3B82F6, 0x93C5FD, "paypay", false),
        SH_PEEPO("sh_peepo", "Peepo", Slot.HAT, 0xEC4899, 0xFBCFE8, "peepo", false),
        SH_PEPPINO("sh_peppino", "Peppino", Slot.HAT, 0x10B981, 0xA7F3D0, "peppino", false),
        SH_PIGHEAD("sh_pighead", "Pig Head", Slot.HAT, 0xF59E0B, 0xFDE68A, "pighead", false),
        SH_PINHEAD("sh_pinhead", "Pin Head", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "pinhead", false),
        SH_POG("sh_pog", "Poggers", Slot.HAT, 0xEF4444, 0xFCA5A5, "pog", false),
        SH_POHATOE("sh_pohatoe", "Pohatoe", Slot.HAT, 0x06B6D4, 0xA5F3FC, "pohatoe", false),
        SH_POM_MOOG("sh_pom_moog", "Pom-Moog", Slot.HAT, 0xF97316, 0xFED7AA, "pom_moog", false),
        SH_POOFBALLHAT("sh_poofballhat", "Poofball", Slot.HAT, 0x6366F1, 0xC7D2FE, "poofballhat", false),
        SH_POOFBALLRGB("sh_poofballrgb", "RGB Poofball", Slot.HAT, 0x14B8A6, 0x99F6E4, "poofballrgb", false),
        SH_POPEHAT("sh_popehat", "Pope Hat", Slot.HAT, 0x3B82F6, 0x93C5FD, "popehat", false),
        SH_POTIONHEAD("sh_potionhead", "Potion Head", Slot.PET, 0xEC4899, 0xFBCFE8, "potionhead", false),
        SH_PRESENTSSTACK("sh_presentsstack", "Presents", Slot.HAT, 0x10B981, 0xA7F3D0, "presentsstack", false),
        SH_PROPELHAT("sh_propelhat", "Propeller", Slot.HAT, 0xF59E0B, 0xFDE68A, "propelhat", false),
        SH_PUCHIKO("sh_puchiko", "Puchiko's Hat", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "puchiko", false),
        SH_QUESTBOOK("sh_questbook", "Questbook Hat", Slot.HAT, 0xEF4444, 0xFCA5A5, "questbook", false),
        SH_RABBITONHEAD("sh_rabbitonhead", "Bunny on Head", Slot.PET, 0x06B6D4, 0xA5F3FC, "rabbitonhead", false),
        SH_RABI_EN_ROSE("sh_rabi_en_rose", "Rabi~en~Rose's Hat", Slot.HAT, 0xF97316, 0xFED7AA, "rabi_en_rose", false),
        SH_RABI_EN_ROSE_WIG("sh_rabi_en_rose_wig", "Rabi En Rose Wig", Slot.HAT, 0x6366F1, 0xC7D2FE, "rabi_en_rose_wig", false),
        SH_RAINCLOUD("sh_raincloud", "Raincloud", Slot.HAT, 0x14B8A6, 0x99F6E4, "raincloud", false),
        SH_RANAHAT("sh_ranahat", "Rana Cap", Slot.HAT, 0x3B82F6, 0x93C5FD, "ranahat", false),
        SH_REDEYES("sh_redeyes", "Red Eyes", Slot.HAT, 0xEC4899, 0xFBCFE8, "redeyes", false),
        SH_REDNOSE("sh_rednose", "Red Nose", Slot.FACE, 0x10B981, 0xA7F3D0, "rednose", false),
        SH_REDSTACHE("sh_redstache", "Plumber Stache", Slot.HAT, 0xF59E0B, 0xFDE68A, "redstache", false),
        SH_RGBBIGRIBBON("sh_rgbbigribbon", "RGB Big Ribbon", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "rgbbigribbon", false),
        SH_RGBBOWLER("sh_rgbbowler", "RGB Bowler Cap", Slot.PET, 0xEF4444, 0xFCA5A5, "rgbbowler", false),
        SH_RGBDRAGONSKULL("sh_rgbdragonskull", "RGB Dragon Skull", Slot.HAT, 0x06B6D4, 0xA5F3FC, "rgbdragonskull", false),
        SH_RGBDRINKINHAT("sh_rgbdrinkinhat", "RGB Drinking Hat", Slot.HAT, 0xF97316, 0xFED7AA, "rgbdrinkinhat", false),
        SH_RGBEASTERHEAD("sh_rgbeasterhead", "RGB Easter Island Head", Slot.HAT, 0x6366F1, 0xC7D2FE, "rgbeasterhead", false),
        SH_RGBFULLHELM("sh_rgbfullhelm", "RGB Armor Helm", Slot.HAT, 0x14B8A6, 0x99F6E4, "rgbfullhelm", false),
        SH_RGBPARTYHAT("sh_rgbpartyhat", "RGB Party Hat", Slot.HAT, 0x3B82F6, 0x93C5FD, "rgbpartyhat", false),
        SH_RGBSMALLBOWLER("sh_rgbsmallbowler", "RGB Small Bowler Cap", Slot.PET, 0xEC4899, 0xFBCFE8, "rgbsmallbowler", false),
        SH_RGBSUNGLASSES("sh_rgbsunglasses", "RGB Sunglasses", Slot.FACE, 0x10B981, 0xA7F3D0, "rgbsunglasses", false),
        SH_RGBTOPTOPHATHAT("sh_rgbtoptophathat", "RGB Toptop Hathat", Slot.HAT, 0xF59E0B, 0xFDE68A, "rgbtoptophathat", false),
        SH_RGBUSHANKA("sh_rgbushanka", "RGB Ushanka", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "rgbushanka", false),
        SH_RIGHT_HAND_HAT("sh_right_hand_hat", "Right Hand", Slot.HAT, 0xEF4444, 0xFCA5A5, "right_hand_hat", false),
        SH_RIGHT_HAND_HAT_CYBORG("sh_right_hand_hat_cyborg", "Right Hand Hat Cyborg", Slot.HAT, 0x06B6D4, 0xA5F3FC, "right_hand_hat_cyborg", false),
        SH_ROCK("sh_rock", "Rock Eye", Slot.HAT, 0xF97316, 0xFED7AA, "rock", false),
        SH_ROUND_PURPLE_WIG("sh_round_purple_wig", "Purple Wig", Slot.HAT, 0x6366F1, 0xC7D2FE, "round_purple_wig", false),
        SH_ROUND_PURPLE_WIG_GLASSES("sh_round_purple_wig_glasses", "Round Purple Wig Glass", Slot.FACE, 0x14B8A6, 0x99F6E4, "round_purple_wig_glasses", false),
        SH_ROUND_RED_WIG("sh_round_red_wig", "Red Wig", Slot.HAT, 0x3B82F6, 0x93C5FD, "round_red_wig", false),
        SH_ROUND_RED_WIG_GLASSES("sh_round_red_wig_glasses", "Round Red Wig Glasses", Slot.FACE, 0xEC4899, 0xFBCFE8, "round_red_wig_glasses", false),
        SH_RUBBERNIPPLE("sh_rubbernipple", "Baby Bottle Head", Slot.HAT, 0x10B981, 0xA7F3D0, "rubbernipple", false),
        SH_SANDCASTLE("sh_sandcastle", "Sand Castle", Slot.HAT, 0xF59E0B, 0xFDE68A, "sandcastle", false),
        SH_SANTACLAUS("sh_santaclaus", "Santa Claus", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "santaclaus", false),
        SH_SAUSAGE("sh_sausage", "Sausage", Slot.HAT, 0xEF4444, 0xFCA5A5, "sausage", false),
        SH_SCOUTER("sh_scouter", "Scouter", Slot.HAT, 0x06B6D4, 0xA5F3FC, "scouter", false),
        SH_SEAWEEDHAT("sh_seaweedhat", "Seaweed Hat", Slot.HAT, 0xF97316, 0xFED7AA, "seaweedhat", false),
        SH_SHAKEHAT("sh_shakehat", "Shake Head", Slot.HAT, 0x6366F1, 0xC7D2FE, "shakehat", false),
        SH_SHEEP("sh_sheep", "Sheep Head", Slot.HAT, 0x14B8A6, 0x99F6E4, "sheep", false),
        SH_SHINYMAGIKARP("sh_shinymagikarp", "Shinymagikarp", Slot.HAT, 0x3B82F6, 0x93C5FD, "shinymagikarp", false),
        SH_SHREKEARS("sh_shrekears", "Shrek Ears", Slot.HAT, 0xEC4899, 0xFBCFE8, "shrekears", false),
        SH_SIDEBOW("sh_sidebow", "Sidebow", Slot.HAT, 0x10B981, 0xA7F3D0, "sidebow", false),
        SH_SIMSGEM("sh_simsgem", "Plumbob", Slot.HAT, 0xF59E0B, 0xFDE68A, "simsgem", false),
        SH_SMOKINGPIPE("sh_smokingpipe", "Smoking Pipe", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "smokingpipe", false),
        SH_SPADESOLDIER("sh_spadesoldier", "Spade Soldier", Slot.HAT, 0xEF4444, 0xFCA5A5, "spadesoldier", false),
        SH_SPIDERWEB("sh_spiderweb", "Web Head", Slot.HAT, 0x06B6D4, 0xA5F3FC, "spiderweb", false),
        SH_SPRINGER("sh_springer", "Springer", Slot.HAT, 0xF97316, 0xFED7AA, "springer", false),
        SH_SPROUT("sh_sprout", "Sprout", Slot.HAT, 0x6366F1, 0xC7D2FE, "sprout", false),
        SH_SPYZOMBIE("sh_spyzombie", "Spy Zombie", Slot.HAT, 0x14B8A6, 0x99F6E4, "spyzombie", false),
        SH_STACKOFEGGS("sh_stackofeggs", "Egg Stack", Slot.HAT, 0x3B82F6, 0x93C5FD, "stackofeggs", false),
        SH_STRESS("sh_stress", "Stress", Slot.HAT, 0xEC4899, 0xFBCFE8, "stress", false),
        SH_STUCK_LOLLIPOP("sh_stuck_lollipop", "Stuck Lollipop", Slot.HAT, 0x10B981, 0xA7F3D0, "stuck_lollipop", false),
        SH_SUMMERHAT("sh_summerhat", "Summer Hat", Slot.HAT, 0xF59E0B, 0xFDE68A, "summerhat", false),
        SH_SUPERSANDHAT("sh_supersandhat", "Saiyan Head", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "supersandhat", false),
        SH_SWIMMER("sh_swimmer", "Swimmer Cap", Slot.HAT, 0xEF4444, 0xFCA5A5, "swimmer", false),
        SH_TEDDY_BEAR_BEE("sh_teddy_bear_bee", "Teddy Bear Bee", Slot.PET, 0x06B6D4, 0xA5F3FC, "teddy_bear_bee", false),
        SH_TEDDY_BEAR_KEN("sh_teddy_bear_ken", "Teddy Bear Ken", Slot.PET, 0xF97316, 0xFED7AA, "teddy_bear_ken", false),
        SH_TEDDY_BEAR_REMBO("sh_teddy_bear_rembo", "Teddy Bear Rembo", Slot.PET, 0x6366F1, 0xC7D2FE, "teddy_bear_rembo", false),
        SH_TEDDY_BEAR_RYU("sh_teddy_bear_ryu", "Teddy Bear Ryu", Slot.PET, 0x14B8A6, 0x99F6E4, "teddy_bear_ryu", false),
        SH_TEDDY_BEAR_SCARY("sh_teddy_bear_scary", "Teddy Bear Scary", Slot.PET, 0x3B82F6, 0x93C5FD, "teddy_bear_scary", false),
        SH_THE_NOISE("sh_the_noise", "The Noise", Slot.HAT, 0xEC4899, 0xFBCFE8, "the_noise", false),
        SH_THE_NOISIER("sh_the_noisier", "The Noisier", Slot.HAT, 0x10B981, 0xA7F3D0, "the_noisier", false),
        SH_THUMBNAIL("sh_thumbnail", "Youtube Thumbnail", Slot.HAT, 0xF59E0B, 0xFDE68A, "thumbnail", false),
        SH_TICK_ON_HEAD("sh_tick_on_head", "Tick Friend", Slot.PET, 0x8B5CF6, 0xDDD6FE, "tick_on_head", false),
        SH_TINKERHAT("sh_tinkerhat", "Tinker's Helm", Slot.HAT, 0xEF4444, 0xFCA5A5, "tinkerhat", false),
        SH_TOILET("sh_toilet", "Toilet Head", Slot.HAT, 0x06B6D4, 0xA5F3FC, "toilet", false),
        SH_TOMATO_SPLATS("sh_tomato_splats", "Tomato Splats", Slot.HAT, 0xF97316, 0xFED7AA, "tomato_splats", false),
        SH_TOPTOPHATHAT("sh_toptophathat", "Toptop Hathat", Slot.HAT, 0x6366F1, 0xC7D2FE, "toptophathat", false),
        SH_TOY_STORY_ALIEN("sh_toy_story_alien", "Toy Story Alien", Slot.HAT, 0x14B8A6, 0x99F6E4, "toy_story_alien", false),
        SH_TRICORNE("sh_tricorne", "Tricorne", Slot.HAT, 0x3B82F6, 0x93C5FD, "tricorne", false),
        SH_TWILIGHT_DOLL("sh_twilight_doll", "Twilight Doll", Slot.PET, 0xEC4899, 0xFBCFE8, "twilight_doll", false),
        SH_UDDER_HAT("sh_udder_hat", "Udder Hat", Slot.HAT, 0x10B981, 0xA7F3D0, "udder_hat", false),
        SH_VILLAGERNOSE("sh_villagernose", "Villager Nose", Slot.FACE, 0xF59E0B, 0xFDE68A, "villagernose", false),
        SH_WORM_HAT("sh_worm_hat", "Worm Hat", Slot.HAT, 0x8B5CF6, 0xDDD6FE, "worm_hat", false),
        SH_WORMS_MINE("sh_worms_mine", "Worm's Mine", Slot.HAT, 0xEF4444, 0xFCA5A5, "worms_mine", false);

        private final String id;
        private final String name;
        private final Slot slot;
        private final int primaryColor;
        private final int secondaryColor;
        private final String jsonModel;
        private final boolean tintAll;

        Cosmetic(String id, String name, Slot slot, int primaryColor, int secondaryColor,
                 String jsonModel, boolean tintAll) {
            this.id = id;
            this.name = name;
            this.slot = slot;
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            this.jsonModel = jsonModel;
            this.tintAll = tintAll;
        }

        public String getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public Slot getSlot() {
            return slot;
        }

        public int getPrimaryColor() {
            return primaryColor;
        }

        public int getSecondaryColor() {
            return secondaryColor;
        }

        public String getJsonModel() {
            return jsonModel;
        }

        public boolean isTintAll() {
            return tintAll;
        }

        public static Cosmetic byId(String id) {
            if (id == null) {
                return null;
            }
            for (Cosmetic c : values()) {
                if (c.id.equalsIgnoreCase(id)) {
                    return c;
                }
            }
            return null;
        }
    }

    public enum CustomWeapon {
        ASURA_SWORD("asura_sword", "Asura Sword", "asura_sword", 0xFFDC2626, 0.0F, 90.0F, 0.70F, -0.35F),
        ILLITHID_SWORD("illithid_sword", "Illithid Sword", "illithid_sword", 0xFF9333EA, 0.0F, 90.0F, 0.74F, -0.32F),
        VANQUISHER_SWORD("vanquisher_sword", "Vanquisher Sword", "vanquisher_sword", 0xFFF59E0B, 0.0F, 90.0F, 0.65F, -0.28F),
        TECHNO_SWORD("techno_sword", "Techno Sword", "techno_sword", 0xFFEC4899, 0.0F, 0.0F, 0.85F, -0.22F),
        ALT3D_NETHERITE("alt3d_netherite", "Obsidian 3D Sword", "alt3d_netherite_sword", 0xFF52525B, -90.0F, 0.0F, 0.90F, -0.05F),
        ALT3D_DIAMOND("alt3d_diamond", "Diamond 3D Sword", "alt3d_diamond_sword", 0xFF22D3EE, -90.0F, 0.0F, 0.90F, -0.05F),
        ALT3D_GOLDEN("alt3d_golden", "Golden 3D Sword", "alt3d_golden_sword", 0xFFFACC15, -90.0F, 0.0F, 0.88F, -0.05F),
        ALT3D_IRON("alt3d_iron", "Iron 3D Sword", "alt3d_iron_sword", 0xFFCBD5E1, -90.0F, 0.0F, 0.90F, -0.05F),
        ALT3D_STONE("alt3d_stone", "Stone 3D Sword", "alt3d_stone_sword", 0xFF94A3B8, -90.0F, 0.0F, 0.90F, -0.05F),
        ALT3D_WOODEN("alt3d_wooden", "Wooden 3D Sword", "alt3d_wooden_sword", 0xFFD97706, -90.0F, 0.0F, 0.90F, -0.05F);

        private final String id;
        private final String name;
        private final String jsonModel;
        private final int accentColor;
        private final float rotateX;
        private final float rotateY;
        private final float scale;
        private final float cardYOffset;

        CustomWeapon(String id, String name, String jsonModel, int accentColor,
                     float rotateX, float rotateY, float scale, float cardYOffset) {
            this.id = id;
            this.name = name;
            this.jsonModel = jsonModel;
            this.accentColor = accentColor;
            this.rotateX = rotateX;
            this.rotateY = rotateY;
            this.scale = scale;
            this.cardYOffset = cardYOffset;
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public String getJsonModel() { return jsonModel; }
        public int getAccentColor() { return accentColor; }
        public float getRotateX() { return rotateX; }
        public float getRotateY() { return rotateY; }
        public float getScale() { return scale; }
        public float getCardYOffset() { return cardYOffset; }

        public static CustomWeapon byId(String id) {
            if (id == null) {
                return null;
            }
            for (CustomWeapon w : values()) {
                if (w.id.equalsIgnoreCase(id)) {
                    return w;
                }
            }
            return null;
        }
    }

    private static final WardrobeCosmeticManager INSTANCE = new WardrobeCosmeticManager();
    private final EnumMap<Slot, Cosmetic> equipped = new EnumMap<Slot, Cosmetic>(Slot.class);
    private CustomWeapon equippedWeapon;
    private boolean loaded;

    private WardrobeCosmeticManager() {
    }

    public static WardrobeCosmeticManager getInstance() {
        INSTANCE.ensureLoaded();
        return INSTANCE;
    }

    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        load();
    }

    public Cosmetic getEquipped(Slot slot) {
        return equipped.get(slot);
    }

    public boolean isEquipped(Cosmetic cosmetic) {
        return cosmetic != null && equipped.get(cosmetic.getSlot()) == cosmetic;
    }

    public void toggle(Cosmetic cosmetic) {
        if (cosmetic == null) {
            return;
        }
        if (equipped.get(cosmetic.getSlot()) == cosmetic) {
            equipped.remove(cosmetic.getSlot());
        } else {
            equipped.put(cosmetic.getSlot(), cosmetic);
        }
        save();
    }

    public void unequip(Slot slot) {
        if (equipped.remove(slot) != null) {
            save();
        }
    }

    public int getEquippedCount() {
        return equipped.size();
    }

    public CustomWeapon getEquippedWeapon() {
        return equippedWeapon;
    }

    public boolean isWeaponEquipped(CustomWeapon weapon) {
        return weapon != null && equippedWeapon == weapon;
    }

    public void setEquippedWeapon(CustomWeapon weapon) {
        if (this.equippedWeapon != weapon) {
            this.equippedWeapon = weapon;
            save();
        }
    }

    public List<Cosmetic> getBySlot(Slot slot) {
        List<Cosmetic> out = new ArrayList<Cosmetic>();
        for (Cosmetic c : Cosmetic.values()) {
            if (c.getSlot() == slot) {
                out.add(c);
            }
        }
        return out;
    }

    private File configFile() {
        try {
            Mix mix = Mix.getInstance();
            if (mix != null && mix.getFileManager() != null) {
                return new File(mix.getFileManager().getMixDir(), "wardrobe.json");
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void load() {
        File file = configFile();
        if (file == null || !file.isFile()) {
            return;
        }
        try (FileReader reader = new FileReader(file)) {
            JsonObject obj = new Gson().fromJson(reader, JsonObject.class);
            if (obj == null) {
                return;
            }
            for (Slot slot : Slot.values()) {
                JsonElement el = obj.get(slot.name());
                if (el != null && el.isJsonPrimitive()) {
                    Cosmetic c = Cosmetic.byId(el.getAsString());
                    if (c != null && c.getSlot() == slot) {
                        equipped.put(slot, c);
                    }
                }
            }
            JsonElement cwEl = obj.get("CUSTOM_WEAPON");
            if (cwEl != null && cwEl.isJsonPrimitive()) {
                equippedWeapon = CustomWeapon.byId(cwEl.getAsString());
            } else {
                JsonElement asuraEl = obj.get("ASURA_SWORD");
                if (asuraEl != null && asuraEl.isJsonPrimitive() && asuraEl.getAsBoolean()) {
                    equippedWeapon = CustomWeapon.ASURA_SWORD;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void save() {
        File file = configFile();
        if (file == null) {
            return;
        }
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            JsonObject obj = new JsonObject();
            for (Map.Entry<Slot, Cosmetic> entry : equipped.entrySet()) {
                if (entry.getValue() != null) {
                    obj.addProperty(entry.getKey().name(), entry.getValue().getId());
                }
            }
            if (equippedWeapon != null) {
                obj.addProperty("CUSTOM_WEAPON", equippedWeapon.getId());
            }
            try (FileWriter writer = new FileWriter(file)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(obj, writer);
            }
        } catch (Throwable ignored) {
        }
    }
}
