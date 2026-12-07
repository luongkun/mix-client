package mix.client.ornithe;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import mix.client.ornithe.debug.SelfCheck;
import mix.client.ornithe.gui.GuiEditHudLite;
import mix.client.ornithe.gui.OrnitheClientBridge;
import mix.client.ornithe.gui.GuiModMenuLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.ToastManager;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import mix.client.shared.ProfileNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.chunk.Chunk;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Mix Client runtime for Ornithe/Fabric + Argentum/OpenGL:
 * per-profile settings, launcher accent sync, custom UI, modules and draggable HUD.
 */
public final class MixLite {

    public static final String NAME = "Mix Client";
    public static final String VERSION = "2.0.0-ornithe";

    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATE_HUD_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.ENGLISH);
    private static final String[] CARDINALS = { "S", "SW", "W", "NW", "N", "NE", "E", "SE" };
    private static final String[] ARMOR_TAGS = { "BOOT", "LEGS", "CHST", "HELM" };
    private static final String[] TIME_LABELS = { "Dawn", "Noon", "Sunset", "Midnight" };
    private static final long[] TIME_TICKS = { 0L, 6000L, 12500L, 18000L };
    private static final String[] WEATHER_LABELS = { "Clear", "Rain", "Thunder" };
    private static final String[] HIT_COLOR_LABELS = { "Accent Sync", "Classic Red", "Crimson", "Cyan", "Gold", "White" };
    private static final int[] HIT_COLOR_VALUES = { 0, 0xFFFF2222, 0xFFFF3366, 0xFF3CE6FF, 0xFFFFC14D, 0xFFFFFFFF };
    private static final String[] GLINT_LABELS = { "Accent Sync", "Rainbow", "Crimson", "Cyan", "Gold", "Emerald", "White", "Hidden" };
    private static final int[] GLINT_VALUES = { 0, -1, 0xFFFF3355, 0xFF3CE6FF, 0xFFFFC14D, 0xFF4BE2A1, 0xFFFFFFFF, 0 };

    public enum Category {
        ALL("All"),
        HUD("HUD"),
        PVP("PvP");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    public enum Module {
        WATERMARK("Watermark", "Client & SODIUM badge", "spark", Category.HUD, true, true, 6, 6),
        FPS("FPS Counter", "Live frames per second", "monitor", Category.HUD, true, true, 6, 26),
        COORDINATES("Coordinates", "XYZ position & direction", "location", Category.HUD, true, true, 6, 44),
        CPS("CPS Counter", "Left & right clicks per sec", "mouse", Category.HUD, true, true, 6, 62),
        PING("Ping Display", "Server latency in ms", "wifi", Category.HUD, true, true, 6, 80),
        COMBO_REACH_HUD("Combo & Reach", "Hit streak & attack range", "fire", Category.HUD, true, true, 6, 98),
        CLOCK("Clock", "Local 24-hour clock", "clock", Category.HUD, true, false, 6, 116),
        KEYSTROKES("Keystrokes", "WASD, LMB, RMB & Space", "keybind", Category.HUD, true, true, 6, 134),
        ARMOR_HUD("Armor Status", "Armor & held durability", "shield", Category.HUD, true, true, 330, 150),
        POTION_HUD("Potion Status", "Active potion timers", "potion", Category.HUD, true, true, 330, 26),
        COMPASS_HUD("Direction HUD", "Top compass strip & yaw", "compass", Category.HUD, true, true, 175, 6),
        SPEEDOMETER_HUD("Speedometer", "Live movement speed (b/s)", "speed", Category.HUD, true, false, 6, 232),
        MEMORY_HUD("Memory Usage", "JVM heap usage monitor", "memory", Category.HUD, true, false, 6, 250),
        SERVER_IP_HUD("Server IP", "Current server address", "server", Category.HUD, true, false, 6, 268),
        DAY_COUNTER_HUD("Day Counter", "World day progression", "sun", Category.HUD, true, false, 6, 286),
        HEALTH_HUD("Health Display", "Live HP & absorption hearts", "heart", Category.HUD, true, false, 6, 304),
        PLAYER_COUNTER_HUD("Player Counter", "Online players on server", "group", Category.HUD, true, false, 6, 322),
        PLAYTIME_HUD("PlayTime", "Current session duration", "timer", Category.HUD, true, false, 6, 340),
        POTION_COUNTER_HUD("Potion Counter", "Splash pots & soup count", "potion", Category.HUD, true, false, 6, 358),
        BIOME_HUD("Biome Display", "Current world biome name", "biome", Category.HUD, true, false, 6, 376),
        YAW_HUD("Yaw Display", "Horizontal facing angle", "yaw", Category.HUD, true, false, 6, 394),
        PITCH_HUD("Pitch Display", "Vertical look angle", "pitch", Category.HUD, true, false, 6, 412),
        STOPWATCH_HUD("Stopwatch", "Duel timer (B start, N reset)", "timer", Category.HUD, true, false, 6, 430),
        GAMEMODE_HUD("GameMode", "Current player gamemode", "gamepad", Category.HUD, true, false, 6, 448),
        PACK_DISPLAY_HUD("Pack Display", "Active resource pack name", "folder", Category.HUD, true, false, 6, 466),
        CALENDAR_HUD("Calendar", "Current date display", "calendar", Category.HUD, true, false, 6, 484),
        WEATHER_HUD("Weather Display", "Current world weather", "cloud", Category.HUD, true, false, 6, 502),
        ITEM_INFO_HUD("Item Info", "Active held item name", "info", Category.HUD, true, false, 6, 520),
        BLOCK_INFO_HUD("Block Info", "Targeted block name", "cube", Category.HUD, true, false, 6, 538),
        REACH_HUD("Reach Display", "Dedicated attack reach", "reach", Category.HUD, true, false, 6, 556),
        INVENTORY_HUD("Inventory Info", "Used inventory slots", "inventory", Category.HUD, true, false, 6, 574),
        TARGET_INFO_HUD("Target Info", "Enemy HP & combat bar", "crosshair", Category.HUD, true, false, 180, 180),
        ARRAYLIST_HUD("ArrayList", "Active PvP/Render mods", "hud", Category.HUD, true, false, 340, 6),
        HORSE_STATS_HUD("Horse Stats", "Mounted horse speed & jump", "speed", Category.HUD, true, false, 6, 592),
        NAME_DISPLAY_HUD("Name Display", "Player ign badge", "profile", Category.HUD, true, false, 6, 610),
        SESSION_INFO_HUD("Session Info", "Hits & max combo stats", "timer", Category.HUD, true, false, 6, 628),
        JUMP_RESET_HUD("Jump Reset", "Knockback jump-reset cue", "jump", Category.HUD, true, false, 180, 160),
        BOSS_HEALTH_HUD("Boss Health", "Custom matte boss health bar", "heart", Category.HUD, true, false, 155, 26),
        MOUSE_STROKES_HUD("Mouse Strokes", "Live mouse movement pad", "mouse", Category.HUD, true, false, 84, 134),
        APPLE_SKIN_HUD("AppleSkin", "Food & saturation readout", "heart", Category.HUD, true, false, 6, 646),
        GODBRIDGE_HUD("Godbridge HUD", "Bridge pitch & yaw align cue", "compass", Category.HUD, true, false, 180, 140),
        HY_BEDWARS_HUD("BedWars Res", "OneClient HyBedWars resources", "inventory", Category.HUD, true, false, 6, 664),
        HY_BRIDGE_HUD("Bridge Height", "OneClient HyBridge Y limit", "location", Category.HUD, true, false, 6, 682),
        XP_LEVEL_HUD("XP Level", "OneClient live XP & progress", "spark", Category.HUD, true, false, 6, 700),
        ENTITY_COUNTER_HUD("Entity Counter", "OneClient EvergreenHUD live entity count", "cube", Category.HUD, true, false, 110, 6),
        C_COUNTER_HUD("C-Counter", "OneClient EvergreenHUD chunk render count", "cube", Category.HUD, true, false, 110, 22),
        FRAME_TIME_HUD("Frame Time", "OneClient EvergreenHUD frame time (ms)", "fps", Category.HUD, true, false, 110, 38),
        TPS_HUD("TPS Display", "OneClient EvergreenHUD server TPS", "ping", Category.HUD, true, false, 110, 54),
        FACING_HUD("Facing & Axis", "OneClient EvergreenHUD cardinal & axis", "compass", Category.HUD, true, false, 110, 70),
        INGAME_TIME_HUD("In-Game Time", "OneClient EvergreenHUD Minecraft clock", "clock", Category.HUD, true, false, 110, 86),
        BLOCK_ABOVE_HUD("Block Above", "OneClient EvergreenHUD block overhead", "block", Category.HUD, true, false, 110, 102),
        CHUNK_COORDS_HUD("Chunk Coords", "OneClient EvergreenHUD current chunk XZ", "location", Category.HUD, true, false, 110, 118),
        LIGHT_LEVEL_HUD("Light Level", "OneClient EvergreenHUD block & sky light", "sun", Category.HUD, true, false, 110, 134),
        ARROW_COUNTER_HUD("Arrow Counter", "OneClient EvergreenHUD arrows in bag", "crosshair", Category.HUD, true, false, 110, 150),
        GAPPLE_COUNTER_HUD("Gapple Counter", "OneClient EvergreenHUD golden apples", "spark", Category.HUD, true, false, 110, 166),
        PEARL_COUNTER_HUD("Pearl Counter", "OneClient EvergreenHUD ender pearls", "spark", Category.HUD, true, false, 110, 182),
        LORE_HUD("Item Lore", "OneClient EvergreenHUD held enchant info", "info", Category.HUD, true, false, 110, 198),
        SERVER_BRAND_HUD("Server Brand", "OneClient EvergreenHUD server software", "info", Category.HUD, true, false, 110, 214),
        SATURATION_HUD("Saturation", "OneClient EvergreenHUD food & saturation", "heart", Category.HUD, true, false, 110, 230),
        CUSTOM_TEXT_HUD("Custom Text", "OneClient EvergreenHUD custom tag HUD", "chat", Category.HUD, true, false, 110, 246),
        COOLDOWN_HUD("Pearl Cooldown", "OneClient live 16s ender pearl timer", "timer", Category.HUD, true, false, 110, 262),
        KDR_HUD("Session K/D", "OneClient live session kills & deaths", "sword", Category.HUD, true, false, 110, 278),
        DIRECTION_DEG_HUD("Heading Degrees", "OneClient exact yaw degrees readout", "compass", Category.HUD, true, false, 110, 294),
        ARMOR_POINTS_HUD("Defense Points", "OneClient total armor defense points", "shield", Category.HUD, true, false, 110, 310),
        MEDIA_PLAYER_HUD("Media Player", "Live Windows music & album cover HUD", "spark", Category.HUD, true, true, 640, 6),
        LYRICS_HUD("Synced Lyrics", "Live lrclib synced karaoke lyrics HUD", "chat", Category.HUD, true, true, 600, 56),
        GRIM_INFO_PILL("Info Pill", "Grim compact multi-element status pill (FPS / BPS / Ping / CPS / Coords / Server)", "info", Category.HUD, true, false, 8, 28),

        TOGGLE_SPRINT("ToggleSprint", "Auto-sprint & status HUD", "sprint", Category.PVP, true, true, 6, 214),
        TOGGLE_SNEAK("ToggleSneak", "Tap sneak key to hold crouch", "sneak", Category.PVP, false, false, 0, 0),
        FREELOOK("Freelook", "360 camera without turning", "freelook", Category.PVP, false, true, 0, 0),
        TAPLOOK("Taplook", "Tap key to toggle 3rd person", "tap", Category.PVP, false, false, 0, 0),
        OLD_ANIMATIONS("OldAnimations", "1.7 blockhit & rod visuals", "animation", Category.PVP, false, true, 0, 0),
        SLOW_SWING("SlowSwing", "Smooth slow hand swing", "swing", Category.PVP, false, false, 0, 0),
        HIT_COLOR("HitColor", "Custom damage flash tint", "color", Category.PVP, false, true, 0, 0),
        SNAP_TAP("SnapTap", "Last-key priority strafing", "keybind", Category.PVP, false, true, 0, 0),
        HIT_DELAY_FIX("HitDelayFix", "Remove 1.8.9 miss-click delay", "hitdelay", Category.PVP, false, true, 0, 0),
        NO_JUMP_DELAY("NoJumpDelay", "Remove 10-tick jump cooldown", "jump", Category.PVP, false, true, 0, 0),
        MINIMAL_VIEW_BOBBING("Minimal Bobbing", "Disable screen camera bobbing", "walk", Category.PVP, false, false, 0, 0),
        FOV_MODIFIER("FOV Modifier", "Custom FOV scale multiplier", "camera", Category.PVP, false, false, 0, 0),
        FAR_CAMERA("FarCamera", "Extended 3rd-person distance", "farcam", Category.PVP, false, false, 0, 0),
        BOW_ZOOM("Bow Zoom", "Auto-zoom while drawing bow", "crosshair", Category.PVP, false, false, 0, 0),
        CLEAR_WATER("Clear Water", "Remove dense underwater fog", "water", Category.PVP, false, true, 0, 0),
        BLOCK_OVERLAY("Block Overlay", "OneClient outline & fill block highlight", "block", Category.PVP, false, true, 0, 0),
        CROSSHAIR("Custom Crosshair", "Crisp PvP crosshair overlay", "crosshair", Category.PVP, false, false, 0, 0),
        CHAT_CLEAR_BG("Clear Chat BG", "Remove dark chat background", "chat", Category.PVP, false, false, 0, 0),
        NO_PUMPKIN_BLUR("No Pumpkin Blur", "Remove pumpkin overlay", "hide", Category.PVP, false, true, 0, 0),
        NAMETAG_SELF("Self Nametag", "Show own nametag in F5", "profile", Category.PVP, false, true, 0, 0),
        LOW_FIRE("Low Fire", "Lower first-person fire", "fire", Category.PVP, false, true, 0, 0),
        CUSTOM_HELD_ITEMS("Held Item Scale", "Scale first-person held item", "swing", Category.PVP, false, false, 0, 0),
        DAMAGE_TINT("Damage Tint", "Low-HP screen edge warning", "heart", Category.PVP, false, false, 0, 0),
        NAME_PROTECT("NameProtect", "Mask your username in UI", "profile", Category.PVP, false, false, 0, 0),
        AUTO_GG("AutoGG", "Auto send gg after matches", "spark", Category.PVP, false, false, 0, 0),
        AUTO_TEXT("AutoText", "Press hotkey to send glhf", "chat", Category.PVP, false, false, 0, 0),
        FPS_LIMITER("Unfocused FPS", "Cap FPS to 30 when unfocused", "monitor", Category.PVP, false, true, 0, 0),
        FULLBRIGHT("Fullbright", "Max brightness in dark areas", "lightbulb", Category.PVP, false, true, 0, 0),
        ZOOM("Zoom", "Smooth optical camera zoom", "zoom", Category.PVP, false, true, 0, 0),
        NO_HURT_CAM("NoHurtCam", "Remove damage screen shake", "vibration", Category.PVP, false, true, 0, 0),
        TIME_CHANGER("TimeChanger", "Lock visual world time", "sun", Category.PVP, false, false, 0, 0),
        WEATHER_CHANGER("WeatherChanger", "Lock visual world weather", "cloud", Category.PVP, false, false, 0, 0),
        HIDE_SCOREBOARD("Hide Scoreboard", "Hide sidebar scoreboard", "scoreboard", Category.PVP, false, false, 0, 0),
        GRIM_SCOREBOARD("Grim Scoreboard", "Grim 1:1 rounded glass scoreboard sidebar", "scoreboard", Category.HUD, false, true, 0, 0),
        FPS_SPOOFER("FPS Spoofer", "Multiply displayed FPS value", "monitor", Category.PVP, false, false, 0, 0),
        CLICK_EFFECT("Click Effect", "Accent pulse ring on clicks", "color", Category.PVP, false, false, 0, 0),
        KILL_SOUNDS("Kill Sounds", "Play crisp chime on kill", "spark", Category.PVP, false, false, 0, 0),
        QUICK_SWITCH("Quick Switch", "Hotkey swap hotbar slots 1-2", "keybind", Category.PVP, false, false, 0, 0),
        MODERN_HOTBAR("Modern Hotbar", "Sleek Accent active slot bar", "hud", Category.PVP, false, false, 0, 0),
        HITBOX("Hitboxes", "Show entity bounding boxes", "cube", Category.PVP, false, false, 0, 0),
        GLINT_COLORIZER("Glint Colorizer", "OneClient custom enchant glint", "spark", Category.PVP, false, false, 0, 0),
        VIGNETTE_TWEAKS("Vignette Tweaks", "OneClient disable dark vignette", "hide", Category.PVP, false, true, 0, 0),
        CONFIRM_DISCONNECT("Confirm Disconnect", "OneClient 2-click disconnect guard", "shield", Category.PVP, false, true, 0, 0),
        ITEM_PHYSICS("Item Physics", "OneClient flat lying drop items", "cube", Category.PVP, false, false, 0, 0),
        MOUNT_OPACITY("Mount Opacity", "OneClient translucent riding mount", "hide", Category.PVP, false, false, 0, 0),
        NUMERICAL_ENCHANTMENTS("Numeric Enchants", "OneClient Arabic enchant numbers", "info", Category.PVP, false, true, 0, 0),
        TNT_COUNTDOWN("TNT Countdown", "OneClient live primed TNT timer", "timer", Category.PVP, false, true, 0, 0),
        CHAT_TIMESTAMPS("Chat Timestamps", "OneClient [HH:mm] chat prefix", "clock", Category.PVP, false, false, 0, 0),
        COMPACT_CHAT("Compact Chat", "OneClient collapse duplicate chat", "chat", Category.PVP, false, true, 0, 0),
        CHAT_FILTER("Chat Block", "OneClient block lobby spam lines", "shield", Category.PVP, false, false, 0, 0),
        CONFIRM_RESET_KEYS("Confirm ResetKeys", "OneClient 2-click reset key guard", "keybind", Category.PVP, false, true, 0, 0),
        DROPPED_ITEM_SCALE("Dropped Item Size", "OneClient scale dropped items", "cube", Category.PVP, false, false, 0, 0),
        PARTICLE_MULTIPLIER("Particle Boost", "OneClient multiply crit particles", "spark", Category.PVP, false, false, 0, 0),
        TEXT_SHADOW_CLEAN("Sciophobia", "OneClient strip vanilla text shadow", "hide", Category.PVP, false, false, 0, 0),
        SMOOTH_SKIES("Smooth Skies", "OneClient remove dark void horizon", "sun", Category.PVP, false, true, 0, 0),
        BETTER_SCREENS("Better Screens", "OneClient centered potion inventory", "hud", Category.PVP, false, true, 0, 0),
        NO_BEACON_BEAM("No Beacon Beam", "OneClient hide laggy beacon beams", "hide", Category.PVP, false, false, 0, 0),
        NO_BLINDNESS("No Blindness", "OneClient clear blindness fog", "hide", Category.PVP, false, false, 0, 0),
        AUTO_TIP("AutoTip", "OneClient Hypixel auto /tip all", "spark", Category.PVP, false, false, 0, 0),
        HY_CHAT_COORDS("Chat Coords", "OneClient HyChatter share XYZ key", "location", Category.PVP, false, false, 0, 0),
        HY_LOBBY_QUICK("Quick Lobby", "OneClient HyLobby instant /l key", "home", Category.PVP, false, false, 0, 0),
        SMOOTH_VANILLA_SCROLL("Smooth Scroll", "OneClient smooth spring list scroll", "sliders", Category.PVP, false, true, 0, 0),
        BETTER_NIGHT_VISION("Smooth NightVision", "OneClient no night-vision flashing", "sun", Category.PVP, false, true, 0, 0),
        SHAKE_TWEAKS("Shake Tweaks", "OneClient stop nausea & portal wobble", "camera", Category.PVP, false, true, 0, 0),
        GUI_BG_BLUR("GUI Blur", "OneClient GPU frosted inventory blur", "hide", Category.PVP, false, false, 0, 0),
        SOUND_TWEAKS("Sound Tweaks", "OneClient mute portal/rain/TNT audio", "spark", Category.PVP, false, false, 0, 0),
        HIDE_SCOREBOARD_NUMS("Clean Scoreboard", "OneClient hide red scoreboard numbers", "hud", Category.PVP, false, true, 0, 0),
        SCREENSHOT_COPY("Screenshot Copy", "OneClient auto-copy F2 to clipboard", "camera", Category.PVP, false, true, 0, 0),
        ANTI_EXPLOIT("Exploit Guard", "OneClient block crash packet floods", "shield", Category.PVP, false, true, 0, 0),
        AUTO_WHO("Match Alerts", "OneClient PvP match start toast", "info", Category.PVP, false, true, 0, 0),
        CLIENT_BADGE("Client Badge", "OneClient Mix logo next to nametag & Tab", "spark", Category.PVP, false, true, 0, 0),
        MINIMAP_HUD("Minimap", "Live top-down terrain & entity radar", "compass", Category.HUD, true, false, 340, 8),
        WAYPOINT_HUD("Waypoints", "Track saved XYZ waypoints & distances", "location", Category.HUD, true, false, 340, 96),
        REARVIEW_HUD("Rearview", "Rear-sector tactical threat radar", "camera", Category.HUD, true, false, 180, 34),
        PLAYER_DISPLAY_HUD("Player Display", "Live 3D Paper Doll character preview", "profile", Category.HUD, true, false, 8, 128),
        IMAGE_DISPLAY_HUD("Image Display", "Render custom PNG/JPG overlay on HUD", "wallpaper", Category.HUD, true, false, 340, 160),
        SCRIPT_HUD("Script HUD", "Dynamic token HUD ({fps}, {cps}, {ping})", "sliders", Category.HUD, true, false, 8, 110),
        SOUND_SUBTITLES_HUD("Sound Subtitles", "1.9+ directional audio subtitles", "info", Category.HUD, true, false, 290, 210),
        PLAYER_LIST_HUD("Player List", "Nearby players with distance & HP", "group", Category.HUD, true, false, 300, 152),
        COOLDOWNS_PANEL_HUD("Cooldowns Panel", "Stacked Pearl, Gapple & Combat timers", "timer", Category.HUD, true, false, 8, 174),
        KEYBIND_PANEL_HUD("Keybind Panel", "Active PvP module keybinds list", "keybind", Category.HUD, true, false, 300, 214),
        CHAT_TRANSLATE("Chat Translate", "Auto-translate incoming chat messages", "chat", Category.PVP, false, false, 0, 0),
        TAB_EDITOR("Tab Editor", "Numeric ms ping & clean Tab list", "scoreboard", Category.PVP, false, true, 0, 0),
        NAMETAGS("Nametags", "Customize 3D nametag background & shadow", "profile", Category.PVP, false, false, 0, 0),
        INVENTORY_TWEAKS("Inventory Style", "Clean translucent inventory backdrop", "inventory", Category.PVP, false, false, 0, 0),
        DISCORD_RPC("Discord RPC", "Show live Mix Client status on Discord", "server", Category.PVP, false, true, 0, 0),
        MECHVIBES("Mechvibes", "Mechanical keyboard switch sound synth", "keybind", Category.PVP, false, false, 0, 0),
        RAW_INPUT("Raw Input", "Native mouse input without system acceleration", "mouse", Category.PVP, false, false, 0, 0),
        WEB_BROWSER("Web Browser", "Lightweight in-game Quick Browser overlay", "monitor", Category.PVP, false, false, 0, 0),
        VIA_VERSION("ViaVersion", "Target server protocol version selector", "wifi", Category.PVP, false, false, 0, 0),
        CLIENT_SPOOFER("Client Spoofer", "Customize MC|Brand sent to servers", "shield", Category.PVP, false, false, 0, 0),
        SKIN_PROTECT("Skin Protect", "Mask your skin locally for streaming", "hide", Category.PVP, false, false, 0, 0),
        HYPIXEL_QUICK_PLAY("Quick Play", "1-click Hypixel & PvP minigame launcher", "gamepad", Category.PVP, false, true, 0, 0),
        MINEMEN("Minemen Helper", "Practice PvP streak tracker & auto-gf", "spark", Category.PVP, false, false, 0, 0),
        BREADCRUMBS("Breadcrumbs", "3D glowing ribbon trail behind player", "walk", Category.PVP, false, false, 0, 0),
        JUMP_CIRCLE("Jump Circle", "Expanding 3D ring under feet on jump", "jump", Category.PVP, false, false, 0, 0),
        BLOOD_PARTICLES("Blood Particles", "Redstone blood burst on melee hits", "fire", Category.PVP, false, false, 0, 0),
        PROJECTILE_TRAIL("Projectile Trail", "Glowing 3D trails for arrows & pearls", "spark", Category.PVP, false, false, 0, 0),
        REACH_CIRCLES("Reach Circles", "3-block combat reach ring around players", "reach", Category.PVP, false, false, 0, 0),
        TARGET_INDICATOR("Target Indicator", "Animated 3D halo around combat target", "crosshair", Category.PVP, false, false, 0, 0),
        PLAYER_PREDICATOR("Player Predicator", "Predict enemy movement vector in 3D", "location", Category.PVP, false, false, 0, 0),
        CHUNK_ANIMATOR("Chunk Animator", "Smooth chunk fade-in entry visuals", "cube", Category.PVP, false, false, 0, 0),
        CHUNK_BORDERS("Chunk Borders", "F3+G style 3D chunk boundary grid", "block", Category.PVP, false, false, 0, 0),
        CLEAR_GLASS("Clear Glass", "Clean borderless glass appearance", "hide", Category.PVP, false, false, 0, 0),
        COLOR_SATURATION("Color Saturation", "Boost screen color vibrancy", "color", Category.PVP, false, false, 0, 0),
        MOTION_BLUR("Motion Blur", "Smooth directional turn motion streak", "camera", Category.PVP, false, false, 0, 0),
        ITEMS_2D("Items 2D", "Flat billboard-facing 2D dropped items", "inventory", Category.PVP, false, false, 0, 0),
        MO_BENDS("MoBends", "Enhanced fluid combat swing animations", "animation", Category.PVP, false, false, 0, 0),
        SHINY_POTS("Shiny Pots", "Vibrant glowing potion enchantment glint", "potion", Category.PVP, false, false, 0, 0),
        DAMAGE_TILT("Damage Tilt", "1.19+ directional hurt camera tilt", "vibration", Category.PVP, false, true, 0, 0),
        UHC_OVERLAY("UHC Overlay", "Enlarge gold, gapples & heads on ground", "heart", Category.PVP, false, false, 0, 0),
        OVERLAY_EDITOR("Overlay Editor", "Customize screen atmosphere & fire tint", "sliders", Category.PVP, false, false, 0, 0);

        public final String label;
        public final String description;
        public final String icon;
        public final Category category;
        public final boolean hudWidget;
        public final boolean defaultEnabled;
        public final int defaultX;
        public final int defaultY;

        Module(String label, String description, String icon, Category category, boolean hudWidget,
               boolean defaultEnabled, int defaultX, int defaultY) {
            this.label = label;
            this.description = description;
            this.icon = icon;
            this.category = category;
            this.hudWidget = hudWidget;
            this.defaultEnabled = defaultEnabled;
            this.defaultX = defaultX;
            this.defaultY = defaultY;
        }
    }

    /* Always-on PvP fixes: enabled by default and kept out of the mod menu, the
       way the Forge build has always shipped HitDelayFix and NoJumpDelay. */
    private static final java.util.Set<Module> FORCED_MODULES =
            java.util.EnumSet.of(Module.HIT_DELAY_FIX, Module.NO_JUMP_DELAY);

    public static boolean isForced(Module module) {
        return module != null && FORCED_MODULES.contains(module);
    }

    public static boolean isMenuVisible(Module module) {
        return module != null && !FORCED_MODULES.contains(module);
    }

    private static final MixLite INSTANCE = new MixLite();

    private final Map<Module, Boolean> modules = new LinkedHashMap<>();
    private final java.util.Set<Module> favorites = java.util.EnumSet.noneOf(Module.class);
    private final Map<Module, Integer> hudX = new EnumMap<>(Module.class);
    private final Map<Module, Integer> hudY = new EnumMap<>(Module.class);
    private final Map<Module, Float> hudScale = new EnumMap<>(Module.class);
    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private final UiRenderer renderer = new GlCompatUiRenderer();
    private final mix.client.ornithe.ui.Spring hotbarSlotSpring = new mix.client.ornithe.ui.Spring(0.0F, 520.0F, 38.0F);
    private boolean hotbarSpringInit;
    private final Map<String, mix.client.ornithe.ui.Spring> keyCapSprings = new java.util.HashMap<>();
    private final mix.client.ornithe.ui.Spring targetHudSpring = new mix.client.ornithe.ui.Spring(0.0F, 360.0F, 30.0F);
    private final mix.client.ornithe.ui.Spring targetHpSpring = new mix.client.ornithe.ui.Spring(1.0F, 280.0F, 28.0F);
    private boolean targetHudLook = true;
    private boolean targetHudFollow = true;
    private boolean targetHudPercent = false;
    private int targetHudArmorMode = 1; // 0=None, 1=Value, 2=Bar
    private long lastZoomNs;
    private long lastFreelookNs;

    private boolean initialised;
    private String profileName = "Default";
    private File config;
    private boolean modMenuKeyDown;

    /* Per-profile configurable settings (OneClient defaults) */
    private boolean hudBackground = true;
    private boolean hudTextShadow = true;
    private float hudOpacity = 0.75f;
    private int uiSurfaceStyle = UiTheme.STYLE_BLUR; // 0=Solid, 1=Blur (default), 2=Liquid Glass
    private int uiFontStyle = UiTheme.FONT_GRIM_ROUNDED; // Grim Rnd (default) or Pixel (Minecraft)
    private float menuScale = 1.0f; // 0.65x..1.35x (Grim animated menu scale)
    private float globalHudScale = 1.0f; // 0.50x..2.00x (Grim global HUD overlay scale)
    private int hudStyle = 0; // 0=Grim Glass, 1=Minimal Borderless, 2=Chroma Outline
    private float hudCornerRadius = 6.0f;
    private float zoomStrength = 4.0f;
    private boolean zoomSmoothCamera = true;
    private boolean zoomSmoothTransition = true;
    private boolean zoomScrollAdjust = true;
    private boolean zoomHideHand = false;
    private boolean zoomHideHud = false;
    private float zoomDynamicStrength = 4.0f;
    private int zoomKey = Keyboard.KEY_C;
    private boolean toggleSprintAlways = true;
    private boolean toggleSprintFlyBoost = false;
    private float toggleSprintFlySpeed = 2.0f;
    private boolean oldAnimBlockhit = true;
    private boolean oldAnimRod = true;
    private boolean oldAnimEat = true;
    private int customWorldTime = 6000;
    private int fastDaySpeed = 4;
    private int crosshairStyle = 0; // 0=Cross, 1=Circle, 2=Square, 3=Dot Only
    private int crosshairThickness = 1;
    private boolean crosshairOutline = true;
    private boolean crosshairDynamicGap = false;
    private float fullbrightGamma = 12.0f; // 1.0..15.0 (100%..1500%)
    private boolean keystrokesMouse = true;
    private boolean keystrokesSpace = true;
    private boolean keystrokesCps = true;
    private boolean keystrokesChroma = false;
    private boolean dynamicFov = true;
    private int freelookKey = Keyboard.KEY_LMENU;
    private int freelookPerspective = 0; // 0=Third Person (Back), 1=Third Person (Front), 2=First Person
    private int freelookPressMode = 0;   // 0=Hold, 1=Toggle, 2=Smart (Hold/Toggle)
    private int freelookHoldThreshold = 300; // ms (50..1000)
    private int freelookOnCycleChange = 0; // 0=Stop Freelook, 1=Keep Freelook
    private boolean freelookSmoothCamera = true;
    private int freelookSensitivity = 100; // 10..250 (%)
    private int freelookCinematic = 0;     // 0..100 (%)
    private boolean freelookPitchEnabled = true;
    private boolean freelookInvertPitch = false;
    private boolean freelookLockPitch = true;
    private int modMenuKey = Keyboard.KEY_RSHIFT;
    private int taplookKey = Keyboard.KEY_V;
    private int autoTextKey = Keyboard.KEY_G;
    private float fovScale = 1.0f;
    private float farCameraDist = 5.5f;
    private float heldItemScale = 0.85f;
    private float fpsMultiplier = 2.0f;
    private int quickSwitchKey = Keyboard.KEY_R;
    private int crosshairSize = 5;
    private int crosshairGap = 2;
    private boolean crosshairDot = true;
    private boolean crosshairAccent = true;
    private int worldTimePreset = 1; // Noon
    private int weatherPreset = 0;   // Clear
    private int hitColorMode = 0;    // Accent Sync
    private boolean hitUseCustomRgb = false;
    private int hitCustomR = 255, hitCustomG = 42, hitCustomB = 69;
    private float hitColorAlpha = 0.42f;
    private int glintColorMode = 0;  // Accent Sync
    private boolean glintUseCustomRgb = false;
    private int glintCustomR = 138, glintCustomG = 72, glintCustomB = 255;
    private boolean blockUseCustomRgb = false;
    private int blockCustomR = 255, blockCustomG = 255, blockCustomB = 255;
    private float mountOpacity = 0.35f;
    private float droppedItemScale = 1.25f;
    private int particleMultiplier = 2;
    private int chatCoordsKey = Keyboard.KEY_H;
    private int quickLobbyKey = Keyboard.KEY_J;
    private float vanillaScrollSpeed = 1.20f;
    private float hurtCamScale = 0.45f;
    private boolean noNauseaShake = true;
    private boolean mutePortalSound = true;
    private boolean muteWeatherSound = false;
    private boolean muteExplosionSound = false;
    private boolean autoWhoCommand = false;
    private int blockOverlayColorMode = 0; // 0=Accent, 1=Chroma, 2=White, 3=Crimson, 4=Cyan, 5=Gold
    private float blockOverlayLineWidth = 2.5f;
    private float blockOverlayAlpha = 0.85f;
    private boolean blockOverlayFill = true;
    private float blockOverlayFillAlpha = 0.18f;
    private boolean blockOverlayAlwaysPass = false;
    private float blockOverlayChromaSpeed = 1.0f;
    private boolean clock24Hour = false;
    private float guiBlurAlpha = 0.43f;
    private float damageTintThreshold = 0.40f;
    private float damageTintIntensity = 0.65f;
    private float lowFireOffset = -0.30f;
    private int exploitMaxParticles = 1000;
    private boolean chatTimestamp24h = true;
    private boolean screenshotClipboard = true;
    private int customTextPreset = 0;
    private String equippedCapeId = "founder_gold";
    private String equippedWingsId = "founder_gold";
    private float wingsScale = 1.0f;
    private int clientBadgeStyle = 0; // 0=Mono White M, 1=Accent M, 2=Founder Gold M
    private boolean mediaShowCover = true;
    private boolean mediaRotateCover = true;
    private boolean mediaShowProgress = true;
    private int mediaPlayPauseKey = 0;
    private int mediaNextKey = 0;
    private int mediaPrevKey = 0;
    private int lyricsOffsetMs = 0;
    private boolean lyricsMultiLine = true;
    private boolean lyricsKaraoke = true;
    private int mediaPlayerStyle = 2; // 0 = Island, 1 = Card, 2 = Both (Grim default: Island + Music Card)
    private boolean mediaIslandTime = true;
    private boolean mediaIslandPing = true;
    private boolean mediaIslandLyrics = true;
    private boolean infoPillFps = true;
    private boolean infoPillBps = true;
    private boolean infoPillPing = true;
    private boolean infoPillCps = false;
    private boolean infoPillCoords = false;
    private boolean infoPillServer = false;
    private float infoPillSmoothFps = 60.0f;
    private float infoPillSmoothBps = 0.0f;
    private boolean mediaBarsSynced = false; // Grim MusicPlayer: false=Static (default), true=Synced
    private boolean inGameShaders = false; // OFF by default for max FPS (0 FBO passes in-game); toggle ON in Settings for live HUD Blur
    private boolean fastEntityShadows = true; // Skip expensive vanilla block-scanning entity shadows (major lobby FPS boost)
    private boolean entityCulling = true; // Distance-cull distant entities/items/armor stands
    private float entityCullDist = 48.0f; // 16..96 blocks
    private boolean particleLimiter = true; // Cap excess particles during combat/explosions/rain
    private int maxParticles = 300; // 50..1000
    private int cachedHudScaleW = -1, cachedHudScaleH = -1, cachedHudScaleGs = -1, cachedHudScaleVal = 2;
    private boolean floatingScreenLyrics = true;
    private float floatingLyricsScale = 1.15f;
    /* ShowTheLyrics 2.2.2 1:1 On-Screen Lyrics Settings & 11 Presets */
    private int lyricsPreset = 10; // 0=Clean, 1=Neon, 2=Music Video, 3=Rainbow Wave, 4=Karaoke, 5=Sunset, 6=Retro, 7=Elegant, 8=Dreamy, 9=Poster, 10=PvP
    private int lyricsHudSpot = 0; // 0=Bottom, 1=Top, 2=Center, 3=Left, 4=Right
    private int lyricsLayoutMode = 2; // 0=Lines, 1=Words, 2=Scatter (PvP)
    private int lyricsAppearAnim = 1; // 0=Fade, 1=Pop, 2=Rise, 3=Wave, 4=Typewriter
    private int lyricsIdleAnim = 0; // 0=None, 1=Float, 2=Pulse, 3=Sway, 4=Wave
    private int lyricsColorMode = 0; // 0=Solid, 1=Gradient, 2=Rainbow Flow, 3=Album Cover
    private int lyricsAccentPalette = 0; // 0=Cream, 1=Ice, 2=Orchid, 3=Honey, 4=Coral, 5=Mint, 6=Lavender, 7=Blush, 8=Sage, 9=Slate
    private int lyricsGlowMode = 0; // 0=Off, 1=Soft, 2=Strong
    private boolean lyricsUppercase = true;
    private boolean lyricsDropShadow = true;
    private boolean lyricsOutline = false;
    private boolean lyricsSparkle = false;
    private boolean lyricsAlternateSides = false;
    private int minimapZoom = 2; // 1=close, 2=medium, 3=far
    private int scriptHudPreset = 0;
    private int chatTranslateLang = 0; // 0=vi, 1=en, 2=ja, 3=ko, 4=zh-CN
    private boolean tabNumericPing = true;
    private boolean tabHideHeaderFooter = false;
    private int nametagBgMode = 0; // 0=Normal, 1=Transparent, 2=Dark
    private boolean nametagShadow = false;
    private boolean inventoryCleanBg = true;
    private boolean discordShowServer = true;
    private int mechvibesProfile = 0; // 0=MX Blue, 1=MX Brown, 2=MX Red, 3=Topre
    private float mechvibesVolume = 0.55f;
    private float rawInputScale = 1.0f;
    private int webBrowserKey = Keyboard.KEY_B;
    private boolean webBrowserDown;
    private int viaVersionPreset = 0; // 0=1.8.9, 1=1.12.2, 2=1.16.5, 3=1.20.4, 4=1.21.4
    private int spoofBrandPreset = 0; // 0=Vanilla, 1=Lunar, 2=Badlion, 3=Fabric, 4=MixClient
    private boolean skinProtectSteve = true;
    private boolean skinProtectAll = false;
    private int quickPlayKey = Keyboard.KEY_P;
    private boolean quickPlayDown;
    private boolean minemenAutoGf = true;
    private float colorSaturationStrength = 1.25f;
    private float motionBlurStrength = 0.45f;
    private float uhcOverlayScale = 1.80f;
    private float overlayTintAlpha = 0.08f;
    private boolean mediaToggleDown;
    private boolean mediaNextDown;
    private boolean mediaPrevDown;
    private static final net.minecraft.util.ResourceLocation CAPE_FOUNDER_GOLD =
            new net.minecraft.util.ResourceLocation("mixclient", "textures/capes/mix_founder_gold.png");
    private long lastFrameNanos = -1L;
    private float smoothedFrameMs = 8.3f;
    private int sessionKills;
    private int sessionDeaths;
    private long lastPearlThrowMs;
    private long lastMatchAlertMs;

    /* Live runtime states */
    private final long sessionStartMs = System.currentTimeMillis();
    private boolean autoTextDown;
    private boolean quickSwitchDown;
    private boolean chatCoordsDown;
    private boolean quickLobbyDown;
    private long lastAutoTipMs;
    private long lastClickFxMs;
    private float mouseStrokeX;
    private float mouseStrokeY;
    private float mouseStrokeDeltaX;
    private float mouseStrokeDeltaY;
    private net.minecraft.scoreboard.ScoreObjective scoreboardCacheObjective;
    private long scoreboardCacheMs;
    private int scoreboardCacheRows;
    private String scoreboardCacheTitle = "";
    private List<String> scoreboardCacheLefts = java.util.Collections.emptyList();
    private List<String> scoreboardCacheRights = java.util.Collections.emptyList();
    private int scoreboardCacheMaxW;
    private int lastKillEntityId = -1;
    private long lastKillSoundMs;
    private boolean stopwatchRunning;
    private long stopwatchAccumMs;
    private long stopwatchLastStartMs;
    private boolean stopwatchToggleDown;
    private boolean stopwatchResetDown;
    private long lastAutoGgMs;
    private boolean taplookKeyDown;
    private boolean bowZooming;
    private boolean sneakToggled;
    private boolean zoomActive;
    private boolean savedSmoothCamera;
    private float zoomFactor = 1.0f;
    private boolean freelookActive;
    private float freelookYaw;
    private float freelookPitch;
    private float freelookTargetYaw;
    private float freelookTargetPitch;
    private boolean freelookKeyPrevDown;
    private long freelookKeyDownMs;
    private int freelookAppliedView = 1;
    private int savedThirdPersonView;
    private Float savedGamma;
    private int comboCount;
    private int maxComboCount;
    private int sessionHits;
    private EntityLivingBase lastTargetEntity;
    private int lastTargetId = -1;
    private long lastHitMs;
    private long lastHurtMs;
    private double lastReachBlocks;
    private int ticks;

    private MixLite() {
        for (Module module : Module.values()) {
            modules.put(module, module.defaultEnabled || isForced(module));
            if (module.hudWidget) {
                hudX.put(module, module.defaultX);
                hudY.put(module, module.defaultY);
                hudScale.put(module, 1.0f);
            }
        }
    }

    public static MixLite get() {
        return INSTANCE;
    }

    public synchronized void init() {
        if (initialised) return;
        initialised = true;
        mix.client.ornithe.system.ArgentumOptionsBridge.register();
        profileName = ProfileNames.normalize(System.getProperty("mixclient.profile", "Default"));
        Minecraft mc = Minecraft.getMinecraft();
        mix.client.ornithe.mods.ForgeSettingStore.init(mc.mcDataDir);
        File profilesDir = new File(mc.mcDataDir, "mixclient/ornithe/profiles");
        config = new File(profilesDir, profileName + ".properties");
        File legacy = new File(mc.mcDataDir, "mixclient/ornithe/lite.properties");
        if (!config.isFile() && "Default".equals(profileName) && legacy.isFile()) {
            loadFrom(legacy);
            save();
        } else {
            loadFrom(config);
        }
        mix.client.ornithe.input.PylonMouseInput.apply(isEnabled(Module.RAW_INPUT));
        MixClientOrnithe.LOGGER.info("[MixClient] MixLite ready (Ornithe) — profile={} accent={} modules={}",
                profileName, UiTheme.accentId(), enabledSummary());
    }

    public String profileName() {
        return profileName;
    }

    public List<String> listProfiles() {
        List<String> names = new ArrayList<>();
        Minecraft mc = Minecraft.getMinecraft();
        mix.client.ornithe.mods.ForgeSettingStore.init(mc.mcDataDir);
        File profilesDir = new File(mc.mcDataDir, "mixclient/ornithe/profiles");
        File[] files = profilesDir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".properties"));
        if (files != null) {
            for (File f : files) {
                String n = f.getName().substring(0, f.getName().length() - ".properties".length());
                if (!n.isEmpty() && !names.contains(n)) names.add(n);
            }
        }
        if (!names.contains(profileName)) names.add(0, profileName);
        return names;
    }

    public synchronized void switchProfile(String nextName) {
        String normalized = ProfileNames.normalize(nextName);
        if (normalized.equals(profileName)) return;
        save();
        profileName = normalized;
        Minecraft mc = Minecraft.getMinecraft();
        mix.client.ornithe.mods.ForgeSettingStore.init(mc.mcDataDir);
        File profilesDir = new File(mc.mcDataDir, "mixclient/ornithe/profiles");
        config = new File(profilesDir, profileName + ".properties");
        loadFrom(config);
        mix.client.ornithe.input.PylonMouseInput.apply(isEnabled(Module.RAW_INPUT));
        mouseStrokeDeltaX = mouseStrokeDeltaY = 0.0F;
        save();
        ToastManager.push(ToastManager.Type.INFO, "Profile Switched", "Active profile: " + profileName, 2000L);
    }

    public boolean isEnabled(Module module) {
        return Boolean.TRUE.equals(modules.get(module));
    }

    public boolean hasSettings(Module module) {
        return module != null;
    }

    public void toggle(Module module) {
        if (isForced(module)) return;
        boolean next = !isEnabled(module);
        modules.put(module, next);
        Minecraft mc = Minecraft.getMinecraft();
        if (module == Module.FULLBRIGHT && !next) restoreGamma(mc);
        if (module == Module.ZOOM && !next) releaseZoom(mc);
        if (module == Module.FREELOOK && !next) releaseFreelook(mc);
        if (module == Module.RAW_INPUT) mix.client.ornithe.input.PylonMouseInput.apply(next);
        if (module == Module.MOUSE_STROKES_HUD) mouseStrokeDeltaX = mouseStrokeDeltaY = 0.0F;
        if (module == Module.HITBOX && mc != null && mc.getRenderManager() != null) {
            mc.getRenderManager().setDebugBoundingBox(next);
        }
        save();
        ToastManager.push(next ? ToastManager.Type.SUCCESS : ToastManager.Type.INFO,
                module.label, next ? "Module enabled" : "Module disabled", 1800L);
        MixClientOrnithe.LOGGER.info("[MixClient] module {} -> {}", module.label, next ? "on" : "off");
    }

    /* ---------------- Configurable Settings Accessors ---------------- */

    public boolean hudBackground() { return hudBackground; }
    public void setHudBackground(boolean value) { hudBackground = value; save(); }

    public boolean smoothFont() { return UiTheme.smoothFont(); }
    public void setSmoothFont(boolean value) {
        UiTheme.setSmoothFont(value);
        save();
        ToastManager.push(ToastManager.Type.INFO, "UI Typography", value ? "Smooth Sans enabled" : "Minecraft Pixel Font enabled", 1800L);
    }

    public boolean hudTextShadow() { return hudTextShadow; }
    public void setHudTextShadow(boolean value) { hudTextShadow = value; save(); }

    public float hudOpacity() { return hudOpacity; }
    public void setHudOpacity(float value) { hudOpacity = Math.max(0.25f, Math.min(1.0f, value)); }

    public float zoomStrength() { return mix.client.ornithe.mods.ForgeModules.zoomFactor != null ? mix.client.ornithe.mods.ForgeModules.zoomFactor.get() : zoomStrength; }
    public void setZoomStrength(float value) { zoomStrength = Math.max(2.0f, Math.min(8.0f, value)); }

    public boolean zoomSmoothCamera() { return mix.client.ornithe.mods.ForgeModules.zoomSmoothCamera != null ? mix.client.ornithe.mods.ForgeModules.zoomSmoothCamera.get() : zoomSmoothCamera; }
    public void setZoomSmoothCamera(boolean value) { zoomSmoothCamera = value; save(); }
    public boolean zoomSmoothTransition() { return mix.client.ornithe.mods.ForgeModules.zoomSmooth != null ? mix.client.ornithe.mods.ForgeModules.zoomSmooth.get() : zoomSmoothTransition; }
    public void setZoomSmoothTransition(boolean v) { zoomSmoothTransition = v; save(); }
    public boolean zoomScrollAdjust() { return mix.client.ornithe.mods.ForgeModules.zoomScroll != null ? mix.client.ornithe.mods.ForgeModules.zoomScroll.get() : zoomScrollAdjust; }
    public void setZoomScrollAdjust(boolean v) { zoomScrollAdjust = v; save(); }
    public boolean zoomHideHand() { return zoomHideHand; }
    public void setZoomHideHand(boolean v) { zoomHideHand = v; save(); }
    public boolean zoomHideHud() { return zoomHideHud; }
    public void setZoomHideHud(boolean v) { zoomHideHud = v; save(); }
    public boolean isZoomActive() { return zoomActive; }

    public boolean toggleSprintAlways() { return mix.client.ornithe.mods.ForgeModules.toggleSprintAlways != null ? mix.client.ornithe.mods.ForgeModules.toggleSprintAlways.get() : toggleSprintAlways; }
    public void setToggleSprintAlways(boolean v) { toggleSprintAlways = v; save(); }
    public boolean toggleSprintFlyBoost() { return toggleSprintFlyBoost; }
    public void setToggleSprintFlyBoost(boolean v) { toggleSprintFlyBoost = v; save(); }
    public float toggleSprintFlySpeed() { return toggleSprintFlySpeed; }
    public void setToggleSprintFlySpeed(float v) { toggleSprintFlySpeed = Math.max(1.2f, Math.min(4.0f, v)); save(); }

    public boolean oldAnimBlockhit() { return mix.client.ornithe.mods.ForgeModules.oldAnimBlockHit != null ? mix.client.ornithe.mods.ForgeModules.oldAnimBlockHit.get() : oldAnimBlockhit; }
    public void setOldAnimBlockhit(boolean v) { oldAnimBlockhit = v; save(); }
    public boolean oldAnimRod() { return mix.client.ornithe.mods.ForgeModules.oldAnimRod != null ? mix.client.ornithe.mods.ForgeModules.oldAnimRod.get() : oldAnimRod; }
    public void setOldAnimRod(boolean v) { oldAnimRod = v; save(); }
    public boolean oldAnimEat() { return mix.client.ornithe.mods.ForgeModules.oldAnimPushing != null ? mix.client.ornithe.mods.ForgeModules.oldAnimPushing.get() : oldAnimEat; }
    public void setOldAnimEat(boolean v) { oldAnimEat = v; save(); }

    public int customWorldTime() { return customWorldTime; }
    public void setCustomWorldTime(int t) { customWorldTime = Math.max(0, Math.min(24000, t)); save(); }
    public int fastDaySpeed() { return fastDaySpeed; }
    public void setFastDaySpeed(int s) { fastDaySpeed = Math.max(1, Math.min(20, s)); save(); }

    private static final String[] CROSSHAIR_STYLE_LABELS = { "Cross", "Circle", "Square", "Dot Only" };
    public String crosshairStyleLabel() { return CROSSHAIR_STYLE_LABELS[Math.max(0, Math.min(3, crosshairStyle))]; }
    public void cycleCrosshairStyle() { crosshairStyle = (crosshairStyle + 1) % CROSSHAIR_STYLE_LABELS.length; save(); }
    public int crosshairThickness() { return crosshairThickness; }
    public void setCrosshairThickness(int t) { crosshairThickness = Math.max(1, Math.min(3, t)); save(); }
    public boolean crosshairOutline() { return crosshairOutline; }
    public void setCrosshairOutline(boolean v) { crosshairOutline = v; save(); }
    public boolean crosshairDynamicGap() { return crosshairDynamicGap; }
    public void setCrosshairDynamicGap(boolean v) { crosshairDynamicGap = v; save(); }

    public float fullbrightGamma() { return fullbrightGamma; }
    public void setFullbrightGamma(float g) { fullbrightGamma = Math.max(1.0f, Math.min(15.0f, g)); save(); }

    public boolean keystrokesMouse() { return keystrokesMouse; }
    public void setKeystrokesMouse(boolean v) { keystrokesMouse = v; save(); }
    public boolean keystrokesSpace() { return mix.client.ornithe.mods.ForgeModules.keystrokesSpace != null ? mix.client.ornithe.mods.ForgeModules.keystrokesSpace.get() : keystrokesSpace; }
    public void setKeystrokesSpace(boolean v) { keystrokesSpace = v; save(); }
    public boolean keystrokesCps() { return keystrokesCps; }
    public void setKeystrokesCps(boolean v) { keystrokesCps = v; save(); }
    public boolean keystrokesChroma() { return keystrokesChroma; }
    public void setKeystrokesChroma(boolean v) { keystrokesChroma = v; save(); }
    public boolean isFavorite(Module module) {
        return module != null && favorites.contains(module);
    }

    public void toggleFavorite(Module module) {
        if (module == null) return;
        if (favorites.contains(module)) favorites.remove(module);
        else favorites.add(module);
        save();
    }

    public int uiSurfaceStyle() { return uiSurfaceStyle; }
    public String uiSurfaceStyleLabel() { return UiTheme.surfaceStyleLabel(); }
    public void setUiSurfaceStyle(int style) {
        uiSurfaceStyle = Math.max(UiTheme.STYLE_SOLID, Math.min(UiTheme.STYLE_LIQUID_GLASS, style));
        UiTheme.setSurfaceStyle(uiSurfaceStyle);
        save();
    }
    public void cycleUiSurfaceStyle() {
        setUiSurfaceStyle((uiSurfaceStyle + 1) % 3);
    }

    public int uiFontStyle() { return uiFontStyle; }
    public String uiFontStyleLabel() { return uiFontStyle == UiTheme.FONT_MINECRAFT ? "Pixel" : "Grim Rnd"; }
    public void setUiFontStyle(int style) {
        uiFontStyle = (style == UiTheme.FONT_MINECRAFT) ? UiTheme.FONT_MINECRAFT : UiTheme.FONT_GRIM_ROUNDED;
        UiTheme.setFontStyle(uiFontStyle);
        save();
    }
    public void cycleUiFontStyle() {
        setUiFontStyle(uiFontStyle == UiTheme.FONT_MINECRAFT ? UiTheme.FONT_GRIM_ROUNDED : UiTheme.FONT_MINECRAFT);
    }

    public float menuScale() { return menuScale; }
    public void setMenuScale(float scale) {
        menuScale = Math.max(0.65f, Math.min(1.35f, scale));
        save();
    }

    public float globalHudScale() { return globalHudScale; }
    public void setGlobalHudScale(float scale) {
        globalHudScale = Math.max(0.50f, Math.min(2.00f, Math.round(scale * 100.0f) / 100.0f));
        save();
    }

    private static final String[] HUD_STYLE_LABELS = { "Flat Box", "No Box", "Chroma Outline" };
    public int hudStyle() { return hudStyle; }
    public String hudStyleLabel() { return HUD_STYLE_LABELS[Math.max(0, Math.min(2, hudStyle))]; }
    public void cycleHudStyle() { hudStyle = (hudStyle + 1) % HUD_STYLE_LABELS.length; save(); }
    public float hudCornerRadius() { return hudCornerRadius; }
    public void setHudCornerRadius(float r) { hudCornerRadius = Math.max(0.0f, Math.min(10.0f, r)); save(); }

    public void setHitCustomRgb(int rgb) {
        hitUseCustomRgb = true;
        hitCustomR = (rgb >>> 16) & 0xFF;
        hitCustomG = (rgb >>> 8) & 0xFF;
        hitCustomB = rgb & 0xFF;
        save();
    }

    public void setBlockCustomRgb(int rgb) {
        blockUseCustomRgb = true;
        blockCustomR = (rgb >>> 16) & 0xFF;
        blockCustomG = (rgb >>> 8) & 0xFF;
        blockCustomB = rgb & 0xFF;
        save();
    }

    public void setGlintCustomRgb(int rgb) {
        glintUseCustomRgb = true;
        glintCustomR = (rgb >>> 16) & 0xFF;
        glintCustomG = (rgb >>> 8) & 0xFF;
        glintCustomB = rgb & 0xFF;
        save();
    }

    public void drawHudPanel(UiRenderer r, float x, float y, float w, float h, boolean hovered, boolean selected) {
        /* Ultra-lightweight flat dark translucent square box (or No Box) — 1 quad, 0 blur, 0 shadow */
        if (hudStyle == 1) { // No Box
            if (hovered || selected) {
                r.outline(x, y, w, h, selected ? UiTheme.accent() : 0x55FFFFFF);
            }
            return;
        }
        int alpha = Math.max(0x38, Math.min(0xB8, Math.round(0x88 * Math.max(0.25F, hudOpacity))));
        int fill = (alpha << 24) | (selected ? 0x00141822 : (hovered ? 0x0010131A : 0x00000000));
        r.rect(x, y, w, h, fill);
        if (selected || hovered) {
            r.outline(x, y, w, h, selected ? UiTheme.accent() : 0x55FFFFFF);
        } else if (hudStyle == 2) { // Chroma Outline
            int chroma = 0xEE000000 | (java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 3200L) / 3200.0F, 0.78F, 1.0F) & 0x00FFFFFF);
            r.outline(x, y, w, h, chroma);
        }
    }

    public boolean dynamicFov() { return dynamicFov; }
    public void setDynamicFov(boolean v) { dynamicFov = v; save(); }

    private static final String[] TARGET_ARMOR_LABELS = { "None", "Value", "Bar", "Icon" };
    public boolean targetHudLook() { return targetHudLook; }
    public void setTargetHudLook(boolean v) { targetHudLook = v; save(); }
    public boolean targetHudFollow() { return targetHudFollow; }
    public void setTargetHudFollow(boolean v) { targetHudFollow = v; save(); }
    public boolean targetHudPercent() { return targetHudPercent; }
    public void setTargetHudPercent(boolean v) { targetHudPercent = v; save(); }
    public String targetHudArmorLabel() { return TARGET_ARMOR_LABELS[Math.max(0, Math.min(3, targetHudArmorMode))]; }
    public void cycleTargetHudArmor() { targetHudArmorMode = (targetHudArmorMode + 1) % TARGET_ARMOR_LABELS.length; save(); }

    public long lastPearlThrowMs() { return lastPearlThrowMs; }
    public long lastCombatMs() { return Math.max(lastHitMs, lastHurtMs); }

    public int zoomKey() { return mix.client.ornithe.mods.ForgeModules.zoomKeybind != null ? mix.client.ornithe.mods.ForgeModules.zoomKeybind.keyCode() : zoomKey; }
    public void setZoomKey(int keyCode) { if (keyCode > 0) { zoomKey = keyCode; save(); } }

    private static final String[] FREELOOK_PERSP_LABELS = { "Third Person (Back)", "Third Person (Front)", "First Person" };
    private static final int[] FREELOOK_PERSP_VIEWS = { 1, 2, 0 };
    private static final String[] FREELOOK_PRESS_LABELS = { "Hold", "Toggle", "Smart" };
    private static final String[] FREELOOK_CYCLE_LABELS = { "Stop Freelook", "Keep Freelook" };

    public int freelookKey() { return mix.client.ornithe.mods.ForgeModules.freelookKeybind != null ? mix.client.ornithe.mods.ForgeModules.freelookKeybind.keyCode() : freelookKey; }
    public void setFreelookKey(int keyCode) { if (keyCode > 0) { freelookKey = keyCode; save(); } }

    public String freelookPerspectiveLabel() { return FREELOOK_PERSP_LABELS[Math.max(0, Math.min(2, freelookPerspective))]; }
    public void cycleFreelookPerspective() { freelookPerspective = (freelookPerspective + 1) % FREELOOK_PERSP_LABELS.length; save(); }

    public String freelookPressModeLabel() {
        if (mix.client.ornithe.mods.ForgeModules.freelookMode != null) return mix.client.ornithe.mods.ForgeModules.freelookMode.choiceLabel();
        return FREELOOK_PRESS_LABELS[Math.max(0, Math.min(2, freelookPressMode))];
    }
    public void cycleFreelookPressMode() { freelookPressMode = (freelookPressMode + 1) % FREELOOK_PRESS_LABELS.length; save(); }

    public int freelookHoldThreshold() { return freelookHoldThreshold; }
    public void setFreelookHoldThreshold(int ms) { freelookHoldThreshold = Math.max(50, Math.min(1000, ms)); save(); }

    public String freelookOnCycleLabel() { return FREELOOK_CYCLE_LABELS[Math.max(0, Math.min(1, freelookOnCycleChange))]; }
    public void cycleFreelookOnCycle() { freelookOnCycleChange = (freelookOnCycleChange + 1) % FREELOOK_CYCLE_LABELS.length; save(); }

    public boolean freelookSmoothCamera() { return freelookSmoothCamera; }
    public void setFreelookSmoothCamera(boolean v) { freelookSmoothCamera = v; save(); }

    public int freelookSensitivity() { return freelookSensitivity; }
    public void setFreelookSensitivity(int pct) { freelookSensitivity = Math.max(10, Math.min(250, pct)); save(); }

    public int freelookCinematic() { return freelookCinematic; }
    public void setFreelookCinematic(int pct) { freelookCinematic = Math.max(0, Math.min(100, pct)); save(); }

    public boolean freelookPitchEnabled() { return freelookPitchEnabled; }
    public void setFreelookPitchEnabled(boolean v) { freelookPitchEnabled = v; save(); }

    public boolean freelookInvertPitch() { return mix.client.ornithe.mods.ForgeModules.freelookInvertPitch != null ? mix.client.ornithe.mods.ForgeModules.freelookInvertPitch.get() : freelookInvertPitch; }
    public void setFreelookInvertPitch(boolean value) { freelookInvertPitch = value; save(); }

    public boolean freelookLockPitch() { return freelookLockPitch; }
    public void setFreelookLockPitch(boolean v) { freelookLockPitch = v; save(); }

    public int modMenuKey() { return modMenuKey; }
    public void setModMenuKey(int keyCode) { if (keyCode > 0) { modMenuKey = keyCode; save(); } }

    public int taplookKey() { return mix.client.ornithe.mods.ForgeModules.taplookKeybind != null ? mix.client.ornithe.mods.ForgeModules.taplookKeybind.keyCode() : taplookKey; }
    public void setTaplookKey(int keyCode) { if (keyCode > 0) { taplookKey = keyCode; save(); } }

    public int autoTextKey() { return autoTextKey; }
    public void setAutoTextKey(int keyCode) { if (keyCode > 0) { autoTextKey = keyCode; save(); } }

    public float farCameraDistance() { return mix.client.ornithe.mods.ForgeModules.farCameraRange != null ? Math.max(4.0f, mix.client.ornithe.mods.ForgeModules.farCameraRange.get() / 4.0f) : farCameraDist; }
    public void setFarCameraDistance(float v) { farCameraDist = Math.max(4.0f, Math.min(8.5f, v)); }

    public float heldItemScale() { return mix.client.ornithe.mods.ForgeModules.heldScaleX != null ? mix.client.ornithe.mods.ForgeModules.heldScaleX.get() : heldItemScale; }
    public void setHeldItemScale(float v) { heldItemScale = Math.max(0.55f, Math.min(1.25f, v)); }

    public float fpsMultiplier() { return mix.client.ornithe.mods.ForgeModules.fpsSpoofMultiplier != null ? mix.client.ornithe.mods.ForgeModules.fpsSpoofMultiplier.get() : fpsMultiplier; }
    public void setFpsMultiplier(float v) { fpsMultiplier = Math.max(1.0f, Math.min(5.0f, v)); }

    public int quickSwitchKey() { return quickSwitchKey; }
    public void setQuickSwitchKey(int k) { if (k > 0) { quickSwitchKey = k; save(); } }

    public float fovScale() { return fovScale; }
    public void setFovScale(float value) { fovScale = Math.max(0.75f, Math.min(1.35f, value)); }

    public float applyFovModifier(float baseFov) {
        return isEnabled(Module.FOV_MODIFIER) ? (baseFov * fovScale) : baseFov;
    }

    public int crosshairSize() { return crosshairSize; }
    public void setCrosshairSize(int v) { crosshairSize = Math.max(2, Math.min(12, v)); }

    public int crosshairGap() { return crosshairGap; }
    public void setCrosshairGap(int v) { crosshairGap = Math.max(0, Math.min(8, v)); }

    public boolean crosshairDot() { return crosshairDot; }
    public void setCrosshairDot(boolean v) { crosshairDot = v; save(); }

    public boolean crosshairAccent() { return crosshairAccent; }
    public void setCrosshairAccent(boolean v) { crosshairAccent = v; save(); }

    public void onChatMessage(String raw) {
        if (raw == null || raw.isEmpty()) return;
        mix.client.ornithe.system.SystemUtilitySuite.onPracticeChat(raw);
        long now = System.currentTimeMillis();
        String lower = raw.toLowerCase(Locale.ROOT);
        Minecraft mc = Minecraft.getMinecraft();
        if (isEnabled(Module.KILL_SOUNDS) && mc.thePlayer != null && now - lastKillSoundMs > 400L) {
            String ign = mc.thePlayer.getName() != null ? mc.thePlayer.getName().toLowerCase(Locale.ROOT) : "";
            if (!ign.isEmpty() && (lower.contains("killed by " + ign) || lower.contains("slain by " + ign)
                    || lower.contains("shot by " + ign))) {
                lastKillSoundMs = now;
                sessionKills++;
                mc.thePlayer.playSound("random.orb", 0.85F, 1.35F);
            } else if (!ign.isEmpty() && (lower.startsWith(ign + " was killed") || lower.startsWith(ign + " was slain")
                    || lower.startsWith(ign + " fell into the void"))) {
                sessionDeaths++;
            }
        }
        if (isEnabled(Module.AUTO_WHO) && now - lastMatchAlertMs > 6000L
                && (lower.contains("the game starts in 1 second") || lower.contains("protect your bed")
                || lower.contains("cages opened") || lower.contains("match started"))) {
            lastMatchAlertMs = now;
            ToastManager.push(ToastManager.Type.INFO, "Match Started", "Good luck!", 2000L);
            if (autoWhoCommand && mc.thePlayer != null) {
                mc.thePlayer.sendChatMessage("/who");
            }
        }
        if (!isEnabled(Module.AUTO_GG)) return;
        if (now - lastAutoGgMs < 5000L) return;
        if (lower.contains("1st killer") || lower.contains("winner -")
                || lower.contains("victory!") || lower.contains("game over!")
                || lower.contains("reward summary")) {
            if (mc.thePlayer != null) {
                lastAutoGgMs = now;
                mc.thePlayer.sendChatMessage("gg");
            }
        }
    }

    public int worldTimePreset() { return worldTimePreset; }
    public String worldTimeLabel() {
        if (worldTimePreset == 4) return "Custom (" + customWorldTime + ")";
        if (worldTimePreset == 5) return "Fast Day (" + fastDaySpeed + "x)";
        return TIME_LABELS[Math.max(0, Math.min(TIME_LABELS.length - 1, worldTimePreset))];
    }
    public long worldTimeTicks() {
        if (mix.client.ornithe.mods.ForgeModules.timeChangerHour != null) {
            return Math.round(mix.client.ornithe.mods.ForgeModules.timeChangerHour.get() * 1000.0f) % 24000L;
        }
        if (worldTimePreset == 4) return customWorldTime;
        if (worldTimePreset == 5) return (long) ((System.currentTimeMillis() / 50L * fastDaySpeed) % 24000L);
        return TIME_TICKS[Math.max(0, Math.min(TIME_TICKS.length - 1, worldTimePreset))];
    }
    public void cycleWorldTime() { worldTimePreset = (worldTimePreset + 1) % 6; save(); }

    public int weatherPreset() { return weatherPreset; }
    public String weatherLabel() { return WEATHER_LABELS[Math.max(0, Math.min(WEATHER_LABELS.length - 1, weatherPreset))]; }
    public float weatherRainStrength() {
        if (mix.client.ornithe.mods.ForgeModules.weatherType != null) {
            int idx = mix.client.ornithe.mods.ForgeModules.weatherType.index();
            if (idx == 0) return 0.0f; // Clear
            return mix.client.ornithe.mods.ForgeModules.weatherRain != null ? mix.client.ornithe.mods.ForgeModules.weatherRain.get() : 1.0f;
        }
        return weatherPreset == 0 ? 0.0f : 1.0f;
    }
    public float weatherThunderStrength() {
        if (mix.client.ornithe.mods.ForgeModules.weatherType != null) {
            int idx = mix.client.ornithe.mods.ForgeModules.weatherType.index();
            if (idx != 2) return 0.0f; // Only Storm has thunder
            return mix.client.ornithe.mods.ForgeModules.weatherThunder != null ? mix.client.ornithe.mods.ForgeModules.weatherThunder.get() : 1.0f;
        }
        return weatherPreset == 2 ? 1.0f : 0.0f;
    }
    public void cycleWeatherPreset() { weatherPreset = (weatherPreset + 1) % WEATHER_LABELS.length; save(); }

    public boolean isSneakToggled() { return sneakToggled; }
    public void setSneakToggled(boolean toggled) { this.sneakToggled = toggled; }

    public int hitColorMode() { return hitColorMode; }
    public String hitColorLabel() {
        if (hitUseCustomRgb) return String.format(Locale.ROOT, "#%02X%02X%02X", hitCustomR, hitCustomG, hitCustomB);
        return HIT_COLOR_LABELS[Math.max(0, Math.min(HIT_COLOR_LABELS.length - 1, hitColorMode))];
    }
    public int hitColorRgb() {
        if (hitUseCustomRgb) return 0xFF000000 | (hitCustomR << 16) | (hitCustomG << 8) | hitCustomB;
        int idx = Math.max(0, Math.min(HIT_COLOR_VALUES.length - 1, hitColorMode));
        return idx == 0 ? UiTheme.accent() : HIT_COLOR_VALUES[idx];
    }
    public void cycleHitColorMode() {
        if (hitUseCustomRgb) {
            hitUseCustomRgb = false;
            hitColorMode = 0;
        } else {
            hitColorMode = (hitColorMode + 1) % HIT_COLOR_LABELS.length;
        }
        save();
    }
    public int hitCustomR() { return hitUseCustomRgb ? hitCustomR : ((hitColorRgb() >>> 16) & 0xFF); }
    public int hitCustomG() { return hitUseCustomRgb ? hitCustomG : ((hitColorRgb() >>> 8) & 0xFF); }
    public int hitCustomB() { return hitUseCustomRgb ? hitCustomB : (hitColorRgb() & 0xFF); }
    public void setHitCustomR(int v) { hitUseCustomRgb = true; hitCustomR = Math.max(0, Math.min(255, v)); }
    public void setHitCustomG(int v) { hitUseCustomRgb = true; hitCustomG = Math.max(0, Math.min(255, v)); }
    public void setHitCustomB(int v) { hitUseCustomRgb = true; hitCustomB = Math.max(0, Math.min(255, v)); }

    public float hitColorAlpha() { return hitColorAlpha; }
    public void setHitColorAlpha(float value) { hitColorAlpha = Math.max(0.15f, Math.min(0.80f, value)); }

    public int glintColorMode() { return glintColorMode; }
    public String glintColorLabel() {
        if (glintUseCustomRgb) return String.format(Locale.ROOT, "#%02X%02X%02X", glintCustomR, glintCustomG, glintCustomB);
        return GLINT_LABELS[Math.max(0, Math.min(GLINT_LABELS.length - 1, glintColorMode))];
    }
    public boolean isGlintHidden() { return !glintUseCustomRgb && glintColorMode == GLINT_LABELS.length - 1; }
    public int glintColorRgb() {
        if (mix.client.ornithe.mods.ForgeModules.glintType != null) {
            int idx = mix.client.ornithe.mods.ForgeModules.glintType.index();
            if (idx == 0) return UiTheme.accent();
            if (idx == 1) {
                float hue = (System.currentTimeMillis() % 4500L) / 4500.0f;
                return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.72f, 1.0f) & 0x00FFFFFF);
            }
            if (mix.client.ornithe.mods.ForgeModules.glintColor != null) {
                return mix.client.ornithe.mods.ForgeModules.glintColor.argb();
            }
        }
        if (glintUseCustomRgb) return 0xFF000000 | (glintCustomR << 16) | (glintCustomG << 8) | glintCustomB;
        int idx = Math.max(0, Math.min(GLINT_VALUES.length - 1, glintColorMode));
        if (idx == 0) return UiTheme.accent();
        if (idx == 1) {
            float hue = (System.currentTimeMillis() % 4500L) / 4500.0f;
            return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.72f, 1.0f) & 0x00FFFFFF);
        }
        return GLINT_VALUES[idx];
    }
    public void cycleGlintColorMode() {
        if (glintUseCustomRgb) {
            glintUseCustomRgb = false;
            glintColorMode = 0;
        } else {
            glintColorMode = (glintColorMode + 1) % GLINT_LABELS.length;
        }
        save();
    }
    public int glintCustomR() { return glintUseCustomRgb ? glintCustomR : ((glintColorRgb() >>> 16) & 0xFF); }
    public int glintCustomG() { return glintUseCustomRgb ? glintCustomG : ((glintColorRgb() >>> 8) & 0xFF); }
    public int glintCustomB() { return glintUseCustomRgb ? glintCustomB : (glintColorRgb() & 0xFF); }
    public void setGlintCustomR(int v) { glintUseCustomRgb = true; glintCustomR = Math.max(0, Math.min(255, v)); }
    public void setGlintCustomG(int v) { glintUseCustomRgb = true; glintCustomG = Math.max(0, Math.min(255, v)); }
    public void setGlintCustomB(int v) { glintUseCustomRgb = true; glintCustomB = Math.max(0, Math.min(255, v)); }

    public float mountOpacity() { return mountOpacity; }
    public void setMountOpacity(float v) { mountOpacity = Math.max(0.10f, Math.min(1.0f, v)); }

    public float droppedItemScale() { return droppedItemScale; }
    public void setDroppedItemScale(float v) { droppedItemScale = Math.max(0.60f, Math.min(1.80f, v)); }

    public int particleMultiplier() { return particleMultiplier; }
    public void setParticleMultiplier(int v) { particleMultiplier = Math.max(1, Math.min(5, v)); }

    public int chatCoordsKey() { return chatCoordsKey; }
    public void setChatCoordsKey(int k) { if (k > 0) { chatCoordsKey = k; save(); } }

    public int quickLobbyKey() { return quickLobbyKey; }
    public void setQuickLobbyKey(int k) { if (k > 0) { quickLobbyKey = k; save(); } }

    public float vanillaScrollSpeed() { return vanillaScrollSpeed; }
    public void setVanillaScrollSpeed(float v) { vanillaScrollSpeed = Math.max(0.50f, Math.min(2.50f, v)); }

    public float hurtCamScale() { return mix.client.ornithe.mods.ForgeModules.damageShakeIntensity != null ? (mix.client.ornithe.mods.ForgeModules.damageShakeIntensity.get() / 100.0f) : hurtCamScale; }
    public void setHurtCamScale(float v) { hurtCamScale = Math.max(0.0f, Math.min(2.0f, v)); }

    public boolean noNauseaShake() { return noNauseaShake; }
    public void setNoNauseaShake(boolean v) { noNauseaShake = v; save(); }

    public boolean mutePortalSound() { return mutePortalSound; }
    public void setMutePortalSound(boolean v) { mutePortalSound = v; save(); }

    public boolean muteWeatherSound() { return muteWeatherSound; }
    public void setMuteWeatherSound(boolean v) { muteWeatherSound = v; save(); }

    public boolean muteExplosionSound() { return muteExplosionSound; }
    public void setMuteExplosionSound(boolean v) { muteExplosionSound = v; save(); }

    public boolean autoWhoCommand() { return autoWhoCommand; }
    public void setAutoWhoCommand(boolean v) { autoWhoCommand = v; save(); }

    public int blockOverlayColorMode() { return blockOverlayColorMode; }
    public void cycleBlockOverlayColorMode() {
        if (blockUseCustomRgb) {
            blockUseCustomRgb = false;
            blockOverlayColorMode = 0;
        } else {
            blockOverlayColorMode = (blockOverlayColorMode + 1) % 6;
        }
        save();
    }
    public String blockOverlayColorLabel() {
        if (blockUseCustomRgb) return String.format(Locale.ROOT, "#%02X%02X%02X", blockCustomR, blockCustomG, blockCustomB);
        switch (blockOverlayColorMode) {
            case 1: return "Rainbow Chroma";
            case 2: return "Pure White";
            case 3: return "Crimson Red";
            case 4: return "Electric Cyan";
            case 5: return "Solar Gold";
            default: return "Accent Sync";
        }
    }
    public int blockOverlayRgb() {
        if (mix.client.ornithe.mods.ForgeModules.blockOverlayCustomColor != null) {
            if (mix.client.ornithe.mods.ForgeModules.blockOverlayCustomColor.get() && mix.client.ornithe.mods.ForgeModules.blockOverlayOutlineColor != null) {
                return mix.client.ornithe.mods.ForgeModules.blockOverlayOutlineColor.argb();
            }
            return UiTheme.accent();
        }
        if (blockUseCustomRgb) return 0xFF000000 | (blockCustomR << 16) | (blockCustomG << 8) | blockCustomB;
        switch (blockOverlayColorMode) {
            case 1: {
                long period = Math.max(600L, Math.round(3000.0f / Math.max(0.25f, blockOverlayChromaSpeed)));
                float hue = (System.currentTimeMillis() % period) / (float) period;
                return java.awt.Color.HSBtoRGB(hue, 0.82f, 1.0f);
            }
            case 2: return 0xFFFFFFFF;
            case 3: return 0xFFFF385C;
            case 4: return 0xFF38E8FF;
            case 5: return 0xFFFFC845;
            default: return UiTheme.accent();
        }
    }
    public int blockCustomR() { return blockUseCustomRgb ? blockCustomR : ((blockOverlayRgb() >>> 16) & 0xFF); }
    public int blockCustomG() { return blockUseCustomRgb ? blockCustomG : ((blockOverlayRgb() >>> 8) & 0xFF); }
    public int blockCustomB() { return blockUseCustomRgb ? blockCustomB : (blockOverlayRgb() & 0xFF); }
    public void setBlockCustomR(int v) { blockUseCustomRgb = true; blockCustomR = Math.max(0, Math.min(255, v)); }
    public void setBlockCustomG(int v) { blockUseCustomRgb = true; blockCustomG = Math.max(0, Math.min(255, v)); }
    public void setBlockCustomB(int v) { blockUseCustomRgb = true; blockCustomB = Math.max(0, Math.min(255, v)); }
    public float blockOverlayLineWidth() { return mix.client.ornithe.mods.ForgeModules.blockOverlayOutlineWidth != null ? mix.client.ornithe.mods.ForgeModules.blockOverlayOutlineWidth.get() : blockOverlayLineWidth; }
    public void setBlockOverlayLineWidth(float v) { blockOverlayLineWidth = Math.max(1.0f, Math.min(6.0f, v)); }
    public float blockOverlayAlpha() { return mix.client.ornithe.mods.ForgeModules.blockOverlayOutlineAlpha != null ? mix.client.ornithe.mods.ForgeModules.blockOverlayOutlineAlpha.get() : blockOverlayAlpha; }
    public void setBlockOverlayAlpha(float v) { blockOverlayAlpha = Math.max(0.15f, Math.min(1.0f, v)); }
    public boolean blockOverlayFill() { return mix.client.ornithe.mods.ForgeModules.blockOverlayFill != null ? mix.client.ornithe.mods.ForgeModules.blockOverlayFill.get() : blockOverlayFill; }
    public void setBlockOverlayFill(boolean v) { blockOverlayFill = v; save(); }
    public float blockOverlayFillAlpha() { return mix.client.ornithe.mods.ForgeModules.blockOverlayFillAlpha != null ? mix.client.ornithe.mods.ForgeModules.blockOverlayFillAlpha.get() : blockOverlayFillAlpha; }
    public void setBlockOverlayFillAlpha(float v) { blockOverlayFillAlpha = Math.max(0.05f, Math.min(0.60f, v)); }
    public boolean blockOverlayAlwaysPass() { return mix.client.ornithe.mods.ForgeModules.blockOverlayDepth != null ? !mix.client.ornithe.mods.ForgeModules.blockOverlayDepth.get() : blockOverlayAlwaysPass; }
    public void setBlockOverlayAlwaysPass(boolean v) { blockOverlayAlwaysPass = v; save(); }
    public float blockOverlayChromaSpeed() { return blockOverlayChromaSpeed; }
    public void setBlockOverlayChromaSpeed(float v) { blockOverlayChromaSpeed = Math.max(0.25f, Math.min(4.0f, v)); }

    public boolean clock24Hour() { return clock24Hour; }
    public void setClock24Hour(boolean v) { clock24Hour = v; save(); }

    public float guiBlurAlpha() { return guiBlurAlpha; }
    public void setGuiBlurAlpha(float v) { guiBlurAlpha = Math.max(0.10f, Math.min(0.85f, v)); }
    public int guiBlurTintArgb() { return (Math.round(guiBlurAlpha * 255.0f) << 24) | 0x00080A10; }

    public float damageTintThreshold() { return mix.client.ornithe.mods.ForgeModules.damageTintHealth != null ? (mix.client.ornithe.mods.ForgeModules.damageTintHealth.get() / 20.0f) : damageTintThreshold; }
    public void setDamageTintThreshold(float v) { damageTintThreshold = Math.max(0.15f, Math.min(0.70f, v)); }

    public float damageTintIntensity() { return damageTintIntensity; }
    public void setDamageTintIntensity(float v) { damageTintIntensity = Math.max(0.20f, Math.min(1.0f, v)); }

    public float lowFireOffset() { return lowFireOffset; }
    public void setLowFireOffset(float v) { lowFireOffset = Math.max(-0.50f, Math.min(0.0f, v)); }

    public int exploitMaxParticles() { return exploitMaxParticles; }
    public void setExploitMaxParticles(int v) { exploitMaxParticles = Math.max(200, Math.min(5000, v)); }

    public boolean chatTimestamp24h() { return chatTimestamp24h; }
    public void setChatTimestamp24h(boolean v) { chatTimestamp24h = v; save(); }

    public boolean screenshotClipboard() { return mix.client.ornithe.mods.ForgeModules.screenshotClipboard != null ? mix.client.ornithe.mods.ForgeModules.screenshotClipboard.get() : screenshotClipboard; }
    public void setScreenshotClipboard(boolean v) { screenshotClipboard = v; save(); }

    public int customTextPreset() { return customTextPreset; }
    public void cycleCustomTextPreset() { customTextPreset = (customTextPreset + 1) % 4; save(); }

    public String equippedCapeId() { return equippedCapeId; }
    public String equippedWingsId() { return equippedWingsId; }
    public void setEquippedWingsId(String id) { equippedWingsId = (id == null || id.isEmpty()) ? "none" : id; save(); }
    public float wingsScale() { return wingsScale; }
    public void setWingsScale(float v) { wingsScale = Math.max(0.6f, Math.min(1.6f, v)); save(); }

    public int clientBadgeStyle() { return clientBadgeStyle; }
    public void cycleClientBadgeStyle() { clientBadgeStyle = (clientBadgeStyle + 1) % 3; save(); }
    public String clientBadgeStyleLabel() {
        switch (clientBadgeStyle) {
            case 1: return "Accent M";
            case 2: return "Founder Gold M";
            default: return "Mono White M";
        }
    }
    public int clientBadgeRgb() {
        switch (clientBadgeStyle) {
            case 1: return UiTheme.accent();
            case 2: return 0xFFF5D061;
            default: return 0xFFFFFFFF;
        }
    }

    public boolean mediaShowCover() { return mediaShowCover; }
    public void setMediaShowCover(boolean v) { mediaShowCover = v; save(); }
    public boolean mediaRotateCover() { return mediaRotateCover; }
    public void setMediaRotateCover(boolean v) { mediaRotateCover = v; save(); }
    public boolean mediaShowProgress() { return mediaShowProgress; }
    public void setMediaShowProgress(boolean v) { mediaShowProgress = v; save(); }
    public int mediaPlayPauseKey() { return mediaPlayPauseKey; }
    public void setMediaPlayPauseKey(int k) { mediaPlayPauseKey = Math.max(0, k); save(); }
    public int mediaNextKey() { return mediaNextKey; }
    public void setMediaNextKey(int k) { mediaNextKey = Math.max(0, k); save(); }
    public int mediaPrevKey() { return mediaPrevKey; }
    public void setMediaPrevKey(int k) { mediaPrevKey = Math.max(0, k); save(); }
    public int lyricsOffsetMs() { return lyricsOffsetMs; }
    public void setLyricsOffsetMs(int ms) { lyricsOffsetMs = Math.max(-3000, Math.min(3000, ms)); }
    public boolean lyricsMultiLine() { return lyricsMultiLine; }
    public void setLyricsMultiLine(boolean v) { lyricsMultiLine = v; save(); }
    public boolean lyricsKaraoke() { return lyricsKaraoke; }
    public void setLyricsKaraoke(boolean v) { lyricsKaraoke = v; save(); }
    public int mediaPlayerStyle() { return mediaPlayerStyle; }
    public void cycleMediaPlayerStyle() { mediaPlayerStyle = (mediaPlayerStyle + 1) % 3; save(); }
    public String mediaPlayerStyleLabel() {
        switch (mediaPlayerStyle) {
            case 1: return "Card";
            case 2: return "Both";
            default: return "Island";
        }
    }
    public boolean mediaIslandTime() { return mediaIslandTime; }
    public void setMediaIslandTime(boolean v) { mediaIslandTime = v; save(); }
    public boolean mediaIslandPing() { return mediaIslandPing; }
    public void setMediaIslandPing(boolean v) { mediaIslandPing = v; save(); }
    public boolean mediaIslandLyrics() { return mediaIslandLyrics; }
    public void setMediaIslandLyrics(boolean v) { mediaIslandLyrics = v; save(); }
    public boolean infoPillFps() { return infoPillFps; }
    public void setInfoPillFps(boolean v) { infoPillFps = v; save(); }
    public boolean infoPillBps() { return infoPillBps; }
    public void setInfoPillBps(boolean v) { infoPillBps = v; save(); }
    public boolean infoPillPing() { return infoPillPing; }
    public void setInfoPillPing(boolean v) { infoPillPing = v; save(); }
    public boolean infoPillCps() { return infoPillCps; }
    public void setInfoPillCps(boolean v) { infoPillCps = v; save(); }
    public boolean infoPillCoords() { return infoPillCoords; }
    public void setInfoPillCoords(boolean v) { infoPillCoords = v; save(); }
    public boolean infoPillServer() { return infoPillServer; }
    public void setInfoPillServer(boolean v) { infoPillServer = v; save(); }
    public boolean mediaBarsSynced() { return mediaBarsSynced; }
    public void cycleMediaBarsMode() { mediaBarsSynced = !mediaBarsSynced; save(); }
    public String mediaBarsModeLabel() { return mediaBarsSynced ? "Synced" : "Static"; }
    public boolean inGameShaders() { return inGameShaders; }
    public void setInGameShaders(boolean v) { inGameShaders = v; UiTheme.setInGameShaders(v); save(); }
    public boolean fastEntityShadows() { return fastEntityShadows; }
    public void setFastEntityShadows(boolean v) { fastEntityShadows = v; save(); }
    public boolean entityCulling() { return entityCulling; }
    public void setEntityCulling(boolean v) { entityCulling = v; save(); }
    public float entityCullDist() { return entityCullDist; }
    public void setEntityCullDist(float v) { entityCullDist = Math.max(16.0f, Math.min(96.0f, v)); save(); }
    public boolean particleLimiter() { return particleLimiter; }
    public void setParticleLimiter(boolean v) { particleLimiter = v; save(); }
    public int maxParticles() { return maxParticles; }
    public void setMaxParticles(int v) { maxParticles = Math.max(50, Math.min(1000, v)); save(); }
    public boolean floatingScreenLyrics() { return floatingScreenLyrics; }
    public void setFloatingScreenLyrics(boolean v) { floatingScreenLyrics = v; save(); }
    public float floatingLyricsScale() { return floatingLyricsScale; }
    public void setFloatingLyricsScale(float v) { floatingLyricsScale = Math.max(0.60f, Math.min(2.00f, v)); }

    private static final String[] LYRICS_PRESET_LABELS = {
            "Clean", "Neon", "Music Video", "Rainbow Wave", "Karaoke",
            "Sunset", "Retro", "Elegant", "Dreamy", "Poster", "PvP"
    };
    private static final String[] LYRICS_SPOT_LABELS = { "Bottom", "Top", "Center", "Left", "Right" };
    private static final String[] LYRICS_LAYOUT_LABELS = { "Lines", "Words", "Scatter" };
    private static final String[] LYRICS_APPEAR_LABELS = { "Fade", "Pop", "Rise", "Wave", "Typewriter" };
    private static final String[] LYRICS_IDLE_LABELS = { "None", "Float", "Pulse", "Sway", "Wave" };
    private static final String[] LYRICS_COLOR_MODE_LABELS = { "Solid", "Gradient", "Rainbow Flow", "Album Cover" };
    private static final String[] LYRICS_PALETTE_LABELS = {
            "Cream", "Ice", "Orchid", "Honey", "Coral", "Mint", "Lavender", "Blush", "Sage", "Slate"
    };
    /* Exact RGB hex values from ShowTheLyrics 2.2.2 AccentColor.paletteColor */
    public static final int[] LYRICS_PALETTE_RGB = {
            0xF6E7C1, 0x8FC9F2, 0xDB9BE0, 0xF2B33D, 0xFF8360,
            0x7FE0BD, 0xB3A5F0, 0xF2879B, 0xAFC9A0, 0xC6D0DB
    };
    private static final String[] LYRICS_GLOW_LABELS = { "Off", "Soft", "Strong" };

    public int lyricsPreset() { return lyricsPreset; }
    public String lyricsPresetLabel() { return LYRICS_PRESET_LABELS[Math.max(0, Math.min(LYRICS_PRESET_LABELS.length - 1, lyricsPreset))]; }
    public void cycleLyricsPreset() { applyLyricsPreset((lyricsPreset + 1) % LYRICS_PRESET_LABELS.length); }
    public void applyLyricsPreset(int idx) {
        lyricsPreset = Math.max(0, Math.min(LYRICS_PRESET_LABELS.length - 1, idx));
        lyricsOutline = false;
        lyricsSparkle = false;
        switch (lyricsPreset) {
            case 0: // Clean
                lyricsAppearAnim = 0; lyricsIdleAnim = 0; lyricsLayoutMode = 0;
                lyricsColorMode = 0; lyricsAccentPalette = 1; lyricsGlowMode = 0;
                lyricsUppercase = false; lyricsDropShadow = true; break;
            case 1: // Neon
                lyricsAppearAnim = 1; lyricsIdleAnim = 2; lyricsLayoutMode = 0;
                lyricsColorMode = 0; lyricsAccentPalette = 2; lyricsGlowMode = 2;
                lyricsUppercase = false; lyricsDropShadow = false; break;
            case 2: // Music Video
                lyricsAppearAnim = 1; lyricsIdleAnim = 1; lyricsLayoutMode = 1;
                lyricsColorMode = 0; lyricsAccentPalette = 0; lyricsGlowMode = 1;
                lyricsUppercase = true; lyricsDropShadow = true; break;
            case 3: // Rainbow Wave
                lyricsAppearAnim = 3; lyricsIdleAnim = 4; lyricsLayoutMode = 0;
                lyricsColorMode = 2; lyricsAccentPalette = 1; lyricsGlowMode = 0;
                lyricsUppercase = false; lyricsDropShadow = true; break;
            case 4: // Karaoke
                lyricsAppearAnim = 0; lyricsIdleAnim = 0; lyricsLayoutMode = 0;
                lyricsColorMode = 0; lyricsAccentPalette = 3; lyricsGlowMode = 0;
                lyricsUppercase = false; lyricsDropShadow = false; lyricsOutline = true; break;
            case 5: // Sunset
                lyricsAppearAnim = 2; lyricsIdleAnim = 1; lyricsLayoutMode = 0;
                lyricsColorMode = 1; lyricsAccentPalette = 4; lyricsGlowMode = 1;
                lyricsUppercase = false; lyricsDropShadow = true; break;
            case 6: // Retro
                lyricsAppearAnim = 4; lyricsIdleAnim = 0; lyricsLayoutMode = 0;
                lyricsColorMode = 0; lyricsAccentPalette = 5; lyricsGlowMode = 0;
                lyricsUppercase = true; lyricsDropShadow = true; break;
            case 7: // Elegant
                lyricsAppearAnim = 0; lyricsIdleAnim = 3; lyricsLayoutMode = 0;
                lyricsColorMode = 0; lyricsAccentPalette = 0; lyricsGlowMode = 1;
                lyricsUppercase = false; lyricsDropShadow = true; break;
            case 8: // Dreamy
                lyricsAppearAnim = 3; lyricsIdleAnim = 1; lyricsLayoutMode = 0;
                lyricsColorMode = 0; lyricsAccentPalette = 6; lyricsGlowMode = 1;
                lyricsUppercase = false; lyricsDropShadow = false; lyricsSparkle = true; break;
            case 9: // Poster
                lyricsAppearAnim = 1; lyricsIdleAnim = 2; lyricsLayoutMode = 1;
                lyricsColorMode = 0; lyricsAccentPalette = 3; lyricsGlowMode = 0;
                lyricsUppercase = true; lyricsDropShadow = false; lyricsOutline = true; break;
            default: // 10: PvP
                lyricsAppearAnim = 1; lyricsIdleAnim = 0; lyricsLayoutMode = 2;
                lyricsColorMode = 0; lyricsAccentPalette = 0; lyricsGlowMode = 0;
                lyricsUppercase = true; lyricsDropShadow = true; break;
        }
        save();
    }

    public int lyricsHudSpot() { return lyricsHudSpot; }
    public String lyricsHudSpotLabel() { return LYRICS_SPOT_LABELS[Math.max(0, Math.min(4, lyricsHudSpot))]; }
    public void cycleLyricsHudSpot() { lyricsHudSpot = (lyricsHudSpot + 1) % LYRICS_SPOT_LABELS.length; save(); }

    public int lyricsLayoutMode() { return lyricsLayoutMode; }
    public String lyricsLayoutModeLabel() { return LYRICS_LAYOUT_LABELS[Math.max(0, Math.min(2, lyricsLayoutMode))]; }
    public void cycleLyricsLayoutMode() { lyricsLayoutMode = (lyricsLayoutMode + 1) % LYRICS_LAYOUT_LABELS.length; save(); }

    public int lyricsAppearAnim() { return lyricsAppearAnim; }
    public String lyricsAppearAnimLabel() { return LYRICS_APPEAR_LABELS[Math.max(0, Math.min(4, lyricsAppearAnim))]; }
    public void cycleLyricsAppearAnim() { lyricsAppearAnim = (lyricsAppearAnim + 1) % LYRICS_APPEAR_LABELS.length; save(); }

    public int lyricsIdleAnim() { return lyricsIdleAnim; }
    public String lyricsIdleAnimLabel() { return LYRICS_IDLE_LABELS[Math.max(0, Math.min(4, lyricsIdleAnim))]; }
    public void cycleLyricsIdleAnim() { lyricsIdleAnim = (lyricsIdleAnim + 1) % LYRICS_IDLE_LABELS.length; save(); }

    public int lyricsColorMode() { return lyricsColorMode; }
    public String lyricsColorModeLabel() { return LYRICS_COLOR_MODE_LABELS[Math.max(0, Math.min(3, lyricsColorMode))]; }
    public void cycleLyricsColorMode() { lyricsColorMode = (lyricsColorMode + 1) % LYRICS_COLOR_MODE_LABELS.length; save(); }

    public int lyricsAccentPalette() { return lyricsAccentPalette; }
    public String lyricsAccentPaletteLabel() { return LYRICS_PALETTE_LABELS[Math.max(0, Math.min(9, lyricsAccentPalette))]; }
    public void cycleLyricsAccentPalette() { lyricsAccentPalette = (lyricsAccentPalette + 1) % LYRICS_PALETTE_LABELS.length; save(); }
    public int lyricsPrimaryRgb() { return LYRICS_PALETTE_RGB[Math.max(0, Math.min(9, lyricsAccentPalette))]; }
    public int lyricsSecondaryRgb() {
        if (lyricsAccentPalette == 4) return LYRICS_PALETTE_RGB[3];
        return LYRICS_PALETTE_RGB[(lyricsAccentPalette + 2) % LYRICS_PALETTE_RGB.length];
    }

    public int lyricsGlowMode() { return lyricsGlowMode; }
    public String lyricsGlowModeLabel() { return LYRICS_GLOW_LABELS[Math.max(0, Math.min(2, lyricsGlowMode))]; }
    public void cycleLyricsGlowMode() { lyricsGlowMode = (lyricsGlowMode + 1) % LYRICS_GLOW_LABELS.length; save(); }

    public boolean lyricsUppercase() { return lyricsUppercase; }
    public void setLyricsUppercase(boolean v) { lyricsUppercase = v; save(); }
    public boolean lyricsDropShadow() { return lyricsDropShadow; }
    public void setLyricsDropShadow(boolean v) { lyricsDropShadow = v; save(); }
    public boolean lyricsOutline() { return lyricsOutline; }
    public void setLyricsOutline(boolean v) { lyricsOutline = v; save(); }
    public boolean lyricsSparkle() { return lyricsSparkle; }
    public void setLyricsSparkle(boolean v) { lyricsSparkle = v; save(); }
    public boolean lyricsAlternateSides() { return lyricsAlternateSides; }
    public void setLyricsAlternateSides(boolean v) { lyricsAlternateSides = v; save(); }
    public void setEquippedCapeId(String id) {
        equippedCapeId = (id == null || id.isEmpty()) ? "none" : id;
        save();
    }
    public net.minecraft.util.ResourceLocation equippedCapeLocation() {
        if ("founder_gold".equalsIgnoreCase(equippedCapeId)) {
            return CAPE_FOUNDER_GOLD;
        }
        return null;
    }
    public String customTextLabel() {
        switch (customTextPreset) {
            case 1: return "OneClient Edition";
            case 2: return "PvP Mode";
            case 3: return "GLHF";
            default: return "Mix Client";
        }
    }

    public static String keyName(int keyCode) {
        String name = Keyboard.getKeyName(keyCode);
        return name != null ? name : ("KEY_" + keyCode);
    }

    /* ---------------- HUD Positions ---------------- */

    public int widgetX(Module module) {
        Integer value = hudX.get(module);
        return value != null ? value : module.defaultX;
    }

    public int widgetY(Module module) {
        Integer value = hudY.get(module);
        return value != null ? value : module.defaultY;
    }

    public void setWidgetPos(Module module, int x, int y) {
        if (!module.hudWidget) return;
        hudX.put(module, Math.max(2, x));
        hudY.put(module, Math.max(2, y));
    }

    public float widgetScale(Module module) {
        Float v = hudScale.get(module);
        return v != null ? v : 1.0f;
    }

    public float effectiveWidgetScale(Module module) {
        /* Grim 1:1 DPI-normalized HUD scale with cached guiScale (zero per-frame ScaledResolution allocation) */
        Minecraft mc = Minecraft.getMinecraft();
        int guiScale = 2;
        if (mc != null) {
            int dw = mc.displayWidth, dh = mc.displayHeight;
            int gs = mc.gameSettings != null ? mc.gameSettings.guiScale : 0;
            if (dw != cachedHudScaleW || dh != cachedHudScaleH || gs != cachedHudScaleGs) {
                cachedHudScaleW = dw;
                cachedHudScaleH = dh;
                cachedHudScaleGs = gs;
                cachedHudScaleVal = Math.max(1, new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor());
            }
            guiScale = cachedHudScaleVal;
        }
        float dpiNorm = Math.min(1.0f, 2.0f / (float) guiScale);
        return Math.max(0.35f, Math.min(2.20f, widgetScale(module) * globalHudScale * 0.85f * dpiNorm));
    }

    public void setWidgetScale(Module module, float scale) {
        if (!module.hudWidget) return;
        /* Grim 1:1 UI.java range: 50%..200% with 1% precision */
        float clamped = Math.max(0.50f, Math.min(2.00f, Math.round(scale * 100.0f) / 100.0f));
        hudScale.put(module, clamped);
    }

    public void resetWidget(Module module) {
        if (!module.hudWidget) return;
        hudX.put(module, module.defaultX);
        hudY.put(module, module.defaultY);
        hudScale.put(module, 1.0f);
    }

    public void resetHudLayout() {
        for (Module module : Module.values()) {
            if (module.hudWidget) {
                hudX.put(module, module.defaultX);
                hudY.put(module, module.defaultY);
                hudScale.put(module, 1.0f);
            }
        }
        save();
    }

    /* ---------------- 12 HUD & UI Utility Settings ---------------- */
    private static final String[] SCRIPT_TEMPLATES = {
            "{fps} FPS | {cps} CPS | {ping}",
            "{user} | XYZ {x} {y} {z} | {hp} HP",
            "{server} | {fps} FPS | {time}"
    };
    private static final String[] SCRIPT_LABELS = { "PvP Bar", "Coords & HP", "Server Clock" };
    private static final String[] TR_LANG_CODES = { "vi", "en", "ja", "ko", "zh-CN" };
    private static final String[] TR_LANG_LABELS = { "Vietnamese", "English", "Japanese", "Korean", "Chinese" };
    private static final String[] NAMETAG_BG_LABELS = { "Normal", "Transparent", "Dark Solid" };

    public int minimapZoom() { return minimapZoom; }
    public void cycleMinimapZoom() { minimapZoom = (minimapZoom % 3) + 1; save(); }

    public int scriptHudPreset() { return scriptHudPreset; }
    public String scriptHudLabel() { return SCRIPT_LABELS[Math.max(0, Math.min(SCRIPT_LABELS.length - 1, scriptHudPreset))]; }
    public String scriptHudTemplate() { return SCRIPT_TEMPLATES[Math.max(0, Math.min(SCRIPT_TEMPLATES.length - 1, scriptHudPreset))]; }
    public void cycleScriptHudPreset() { scriptHudPreset = (scriptHudPreset + 1) % SCRIPT_TEMPLATES.length; save(); }

    public String chatTranslateLangCode() { return TR_LANG_CODES[Math.max(0, Math.min(TR_LANG_CODES.length - 1, chatTranslateLang))]; }
    public String chatTranslateLangLabel() { return TR_LANG_LABELS[Math.max(0, Math.min(TR_LANG_LABELS.length - 1, chatTranslateLang))]; }
    public void cycleChatTranslateLang() { chatTranslateLang = (chatTranslateLang + 1) % TR_LANG_CODES.length; save(); }

    public boolean tabNumericPing() { return tabNumericPing; }
    public void setTabNumericPing(boolean v) { tabNumericPing = v; save(); }
    public boolean tabHideHeaderFooter() { return tabHideHeaderFooter; }
    public void setTabHideHeaderFooter(boolean v) { tabHideHeaderFooter = v; save(); }

    public int nametagBgMode() { return nametagBgMode; }
    public String nametagBgLabel() { return NAMETAG_BG_LABELS[Math.max(0, Math.min(NAMETAG_BG_LABELS.length - 1, nametagBgMode))]; }
    public void cycleNametagBgMode() { nametagBgMode = (nametagBgMode + 1) % NAMETAG_BG_LABELS.length; save(); }
    public boolean nametagShadow() { return nametagShadow; }
    public void setNametagShadow(boolean v) { nametagShadow = v; save(); }

    public boolean inventoryCleanBg() { return inventoryCleanBg; }
    public void setInventoryCleanBg(boolean v) { inventoryCleanBg = v; save(); }

    /* ---------------- 9 System, Utility & Server Settings ---------------- */
    private static final String[] MECH_PROFILES = { "Cherry MX Blue", "Cherry MX Brown", "Cherry MX Red", "Topre Thock" };
    private static final String[] VIA_LABELS = { "1.8.9 (47)", "1.12.2 (340)", "1.16.5 (754)", "1.20.4 (765)", "1.21.4 (769)" };
    private static final String[] BRAND_LABELS = { "Vanilla", "Lunar Client", "Badlion", "Fabric", "Mix Client" };
    private static final String[] BRAND_STRINGS = { "vanilla", "lunarclient:v2.16.0", "badlion", "fabric", "mixclient" };

    public boolean discordShowServer() { return discordShowServer; }
    public void setDiscordShowServer(boolean v) { discordShowServer = v; save(); }

    public int mechvibesProfile() { return mechvibesProfile; }
    public String mechvibesProfileLabel() { return MECH_PROFILES[Math.max(0, Math.min(MECH_PROFILES.length - 1, mechvibesProfile))]; }
    public void cycleMechvibesProfile() { mechvibesProfile = (mechvibesProfile + 1) % MECH_PROFILES.length; save(); }
    public float mechvibesVolume() { return mechvibesVolume; }
    public void setMechvibesVolume(float v) { mechvibesVolume = Math.max(0.05f, Math.min(1.0f, v)); save(); }

    public float rawInputScale() { return rawInputScale; }
    public void setRawInputScale(float v) { rawInputScale = Math.max(0.50f, Math.min(2.00f, v)); save(); }

    public int webBrowserKey() { return webBrowserKey; }
    public void setWebBrowserKey(int k) { webBrowserKey = k; save(); }

    public String viaVersionLabel() { return VIA_LABELS[Math.max(0, Math.min(VIA_LABELS.length - 1, viaVersionPreset))]; }
    public void cycleViaVersion() { viaVersionPreset = (viaVersionPreset + 1) % VIA_LABELS.length; save(); }

    public String spoofedBrandLabel() { return BRAND_LABELS[Math.max(0, Math.min(BRAND_LABELS.length - 1, spoofBrandPreset))]; }
    public String spoofedBrandString() { return BRAND_STRINGS[Math.max(0, Math.min(BRAND_STRINGS.length - 1, spoofBrandPreset))]; }
    public void cycleSpoofedBrand() { spoofBrandPreset = (spoofBrandPreset + 1) % BRAND_LABELS.length; save(); }

    public boolean skinProtectSteve() { return skinProtectSteve; }
    public void setSkinProtectSteve(boolean v) { skinProtectSteve = v; save(); }
    public boolean skinProtectAll() { return skinProtectAll; }
    public void setSkinProtectAll(boolean v) { skinProtectAll = v; save(); }

    public int quickPlayKey() { return quickPlayKey; }
    public void setQuickPlayKey(int k) { quickPlayKey = k; save(); }

    public boolean minemenAutoGf() { return minemenAutoGf; }
    public void setMinemenAutoGf(boolean v) { minemenAutoGf = v; save(); }

    /* ---------------- 18 Visuals & 3D PvP Settings ---------------- */
    public float colorSaturationStrength() { return colorSaturationStrength; }
    public void setColorSaturationStrength(float v) { colorSaturationStrength = Math.max(1.0f, Math.min(1.8f, v)); save(); }
    public float motionBlurStrength() { return motionBlurStrength; }
    public void setMotionBlurStrength(float v) { motionBlurStrength = Math.max(0.10f, Math.min(1.0f, v)); save(); }
    public float uhcOverlayScale() { return uhcOverlayScale; }
    public void setUhcOverlayScale(float v) { uhcOverlayScale = Math.max(1.2f, Math.min(2.5f, v)); save(); }
    public float overlayTintAlpha() { return overlayTintAlpha; }
    public void setOverlayTintAlpha(float v) { overlayTintAlpha = Math.max(0.0f, Math.min(0.40f, v)); save(); }

    public EntityLivingBase activeTarget() {
        if (lastTargetEntity != null && System.currentTimeMillis() - lastHitMs <= 4500L) {
            return lastTargetEntity;
        }
        return null;
    }

    public String pingText(Minecraft mc) { return formatPing(mc); }

    public void saveConfig() {
        save();
        ToastManager.push(ToastManager.Type.SUCCESS, "Profile Saved", "Saved " + profileName, 1800L);
    }

    /* ---------------- CPS & Combat ---------------- */

    public void recordLeftClick() {
        long now = System.currentTimeMillis();
        leftClicks.addLast(now);
        pruneClicks(leftClicks, now);
        lastClickFxMs = now;
    }

    public void recordRightClick() {
        long now = System.currentTimeMillis();
        rightClicks.addLast(now);
        pruneClicks(rightClicks, now);
        lastClickFxMs = now;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.thePlayer != null && mc.thePlayer.getHeldItem() != null
                && mc.thePlayer.getHeldItem().getItem() == net.minecraft.init.Items.ender_pearl) {
            lastPearlThrowMs = now;
        }
    }

    public int leftCps() {
        long now = System.currentTimeMillis();
        pruneClicks(leftClicks, now);
        return leftClicks.size();
    }

    public int rightCps() {
        long now = System.currentTimeMillis();
        pruneClicks(rightClicks, now);
        return rightClicks.size();
    }

    private static void pruneClicks(Deque<Long> queue, long now) {
        while (!queue.isEmpty() && now - queue.peekFirst() > 1000L) {
            queue.pollFirst();
        }
    }

    public void recordAttack(EntityPlayer player, Entity target) {
        long now = System.currentTimeMillis();
        if (target.getEntityId() == lastTargetId && now - lastHitMs <= 3500L) {
            comboCount++;
        } else {
            lastTargetId = target.getEntityId();
            comboCount = 1;
        }
        sessionHits++;
        if (comboCount > maxComboCount) maxComboCount = comboCount;
        if (target instanceof EntityLivingBase) {
            lastTargetEntity = (EntityLivingBase) target;
        }
        lastHitMs = now;
        lastReachBlocks = computeReach(player, target);
        mix.client.ornithe.visuals.Visuals3DSuite.onAttack(Minecraft.getMinecraft(), target);
    }

    private static double computeReach(EntityPlayer player, Entity target) {
        Vec3 eyes = player.getPositionEyes(1.0F);
        AxisAlignedBB box = target.getEntityBoundingBox();
        if (box == null) {
            return eyes.distanceTo(new Vec3(target.posX, target.posY + target.getEyeHeight() * 0.5D, target.posZ));
        }
        double cx = Math.max(box.minX, Math.min(eyes.xCoord, box.maxX));
        double cy = Math.max(box.minY, Math.min(eyes.yCoord, box.maxY));
        double cz = Math.max(box.minZ, Math.min(eyes.zCoord, box.maxZ));
        return eyes.distanceTo(new Vec3(cx, cy, cz));
    }

    public int currentCombo() {
        if (comboCount > 0 && System.currentTimeMillis() - lastHitMs > 3500L) comboCount = 0;
        return comboCount;
    }

    public double lastReach() {
        if (lastReachBlocks > 0D && System.currentTimeMillis() - lastHitMs > 4500L) lastReachBlocks = 0D;
        return lastReachBlocks;
    }

    /* ---------------- Freelook & Zoom ---------------- */

    public boolean isFreelookActive() { return freelookActive; }

    public void updateFreelookSmoothing() {
        long now = System.nanoTime();
        float dt = (lastFreelookNs == 0L) ? 0.016F : Math.min(0.05F, Math.max(0.0005F, (now - lastFreelookNs) / 1.0E9F));
        lastFreelookNs = now;
        if (freelookSmoothCamera || freelookCinematic > 0) {
            float speed = freelookCinematic > 0 ? Math.max(3.5F, 24.0F * (1.0F - freelookCinematic / 112.0F)) : 24.0F;
            float alpha = 1.0F - (float) Math.exp(-speed * dt);
            freelookYaw += (freelookTargetYaw - freelookYaw) * alpha;
            freelookPitch += (freelookTargetPitch - freelookPitch) * alpha;
        } else {
            freelookYaw = freelookTargetYaw;
            freelookPitch = freelookTargetPitch;
        }
    }

    public float freelookYaw() {
        return freelookYaw;
    }

    public float freelookPitch() {
        return freelookPitch;
    }

    public void turnFreelook(float yawDelta, float pitchDelta) {
        float sens = freelookSensitivity / 100.0F;
        freelookTargetYaw += yawDelta * 0.15F * sens;
        if (freelookPitchEnabled) {
            float sign = freelookInvertPitch ? 0.15F : -0.15F;
            float next = freelookTargetPitch + pitchDelta * sign * sens;
            freelookTargetPitch = freelookLockPitch ? MathHelper.clamp_float(next, -90.0F, 90.0F) : next;
        }
        if (!freelookSmoothCamera && freelookCinematic == 0) {
            freelookYaw = freelookTargetYaw;
            freelookPitch = freelookTargetPitch;
        }
    }

    private void releaseFreelook(Minecraft mc) {
        if (freelookActive && mc != null && mc.gameSettings != null) {
            mc.gameSettings.thirdPersonView = savedThirdPersonView;
        }
        freelookActive = false;
    }

    private void startFreelook(Minecraft mc) {
        if (mc == null || mc.thePlayer == null) return;
        freelookActive = true;
        freelookYaw = mc.thePlayer.rotationYaw;
        freelookPitch = mc.thePlayer.rotationPitch;
        freelookTargetYaw = freelookYaw;
        freelookTargetPitch = freelookPitch;
        if (mc.gameSettings != null) {
            savedThirdPersonView = mc.gameSettings.thirdPersonView;
            freelookAppliedView = FREELOOK_PERSP_VIEWS[Math.max(0, Math.min(2, freelookPerspective))];
            mc.gameSettings.thirdPersonView = freelookAppliedView;
        }
    }

    public float zoomFovMultiplier() {
        long now = System.nanoTime();
        float dt = (lastZoomNs == 0L) ? 0.016F : Math.min(0.05F, Math.max(0.0005F, (now - lastZoomNs) / 1.0E9F));
        lastZoomNs = now;
        float activeZoom = zoomScrollAdjust ? zoomDynamicStrength : zoomStrength;
        float target = zoomActive ? (1.0f / Math.max(1.5f, activeZoom)) : (bowZooming ? 0.72f : 1.0f);
        if (zoomSmoothTransition) {
            float alpha = 1.0F - (float) Math.exp(-16.0F * dt);
            zoomFactor += (target - zoomFactor) * alpha;
            if (Math.abs(target - zoomFactor) < 0.001f) zoomFactor = target;
        } else {
            zoomFactor = target;
        }
        return zoomFactor;
    }

    public String enabledSummary() {
        StringBuilder out = new StringBuilder();
        for (Module module : Module.values()) {
            if (isEnabled(module) && isMenuVisible(module)) {
                if (out.length() > 0) out.append(", ");
                out.append(module.label);
            }
        }
        return out.length() == 0 ? "none" : out.toString();
    }

    /** Called once per client tick from the Minecraft mixin. */
    public void tick() {
        init();
        ticks++;
        Minecraft mc = Minecraft.getMinecraft();

        /* Custom Mod Menu keybind in world */
        boolean down = isKeyHeld(modMenuKey);
        if (down && !modMenuKeyDown && mc.currentScreen == null && mc.theWorld != null) {
            mc.displayGuiScreen(new GuiModMenuLite());
        }
        modMenuKeyDown = down;

        mix.client.ornithe.system.SystemUtilitySuite.tickSystem(mc);
        mix.client.ornithe.visuals.Visuals3DSuite.tick(mc);
        boolean qpDown = isEnabled(Module.HYPIXEL_QUICK_PLAY) && isKeyHeld(quickPlayKey);
        if (qpDown && !quickPlayDown && mc.currentScreen == null && mc.theWorld != null) {
            mc.displayGuiScreen(new mix.client.ornithe.gui.GuiQuickPlayLite());
        }
        quickPlayDown = qpDown;

        boolean wbDown = isEnabled(Module.WEB_BROWSER) && isKeyHeld(webBrowserKey);
        if (wbDown && !webBrowserDown && mc.currentScreen == null && mc.theWorld != null) {
            mc.displayGuiScreen(new mix.client.ornithe.gui.GuiQuickBrowserLite());
        }
        webBrowserDown = wbDown;

        if (mc.thePlayer != null && mc.thePlayer.hurtTime > 0) {
            if (comboCount > 0) comboCount = 0;
            lastHurtMs = System.currentTimeMillis();
        }

        if (mc.thePlayer != null && mc.currentScreen == null && isEnabled(Module.TOGGLE_SPRINT)) {
            GameSettings gs = mc.gameSettings;
            if (toggleSprintAlways && gs != null && gs.keyBindSprint != null) {
                KeyBinding.setKeyBindState(gs.keyBindSprint.getKeyCode(), true);
            }
            if (toggleSprintFlyBoost && mc.thePlayer.capabilities != null && mc.thePlayer.capabilities.isFlying) {
                float baseFly = 0.05F;
                mc.thePlayer.capabilities.setFlySpeed(mc.thePlayer.isSprinting() ? (baseFly * toggleSprintFlySpeed) : baseFly);
            }
        }

        if (isEnabled(Module.OLD_ANIMATIONS) && oldAnimBlockhit && mc.thePlayer != null && mc.currentScreen == null
                && mc.thePlayer.isUsingItem() && mc.gameSettings != null
                && mc.gameSettings.keyBindAttack.isKeyDown()
                && mc.objectMouseOver != null
                && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            mc.thePlayer.swingItem();
        }

        if (mc.gameSettings != null) {
            if (isEnabled(Module.FULLBRIGHT)) {
                if (savedGamma == null) savedGamma = mc.gameSettings.gammaSetting;
                mc.gameSettings.gammaSetting = fullbrightGamma;
            } else if (savedGamma != null) {
                restoreGamma(mc);
            }
        }

        boolean wantZoom = isEnabled(Module.ZOOM) && mc.theWorld != null
                && mc.currentScreen == null && isKeyHeld(zoomKey);
        if (wantZoom && !zoomActive) {
            zoomActive = true;
            zoomDynamicStrength = zoomStrength;
            if (mc.gameSettings != null) {
                savedSmoothCamera = mc.gameSettings.smoothCamera;
                if (zoomSmoothCamera) mc.gameSettings.smoothCamera = true;
            }
        } else if (wantZoom && zoomActive && zoomScrollAdjust) {
            int wheel = Mouse.getDWheel();
            if (wheel != 0) {
                zoomDynamicStrength = Math.max(1.5f, Math.min(12.0f, zoomDynamicStrength + (wheel > 0 ? 0.6f : -0.6f)));
            }
        } else if (!wantZoom && zoomActive) {
            releaseZoom(mc);
        }

        boolean canFreelook = isEnabled(Module.FREELOOK) && mc.thePlayer != null
                && mc.theWorld != null && mc.currentScreen == null;
        boolean keyNow = canFreelook && isKeyHeld(freelookKey);
        if (!canFreelook) {
            if (freelookActive) releaseFreelook(mc);
            freelookKeyPrevDown = false;
        } else {
            long nowMs = System.currentTimeMillis();
            if (freelookPressMode == 0) { // Hold
                if (keyNow && !freelookActive) startFreelook(mc);
                else if (!keyNow && freelookActive) releaseFreelook(mc);
            } else if (freelookPressMode == 1) { // Toggle
                if (keyNow && !freelookKeyPrevDown) {
                    if (freelookActive) releaseFreelook(mc);
                    else startFreelook(mc);
                }
            } else { // Smart (Tap < threshold = Toggle, Hold >= threshold = Hold)
                if (keyNow && !freelookKeyPrevDown) {
                    freelookKeyDownMs = nowMs;
                    if (freelookActive) releaseFreelook(mc);
                    else startFreelook(mc);
                } else if (!keyNow && freelookKeyPrevDown && freelookActive) {
                    if (nowMs - freelookKeyDownMs >= freelookHoldThreshold) {
                        releaseFreelook(mc);
                    }
                }
            }
            freelookKeyPrevDown = keyNow;

            /* On Cycle Change: stop Freelook if player presses F5 to switch perspective */
            if (freelookActive && freelookOnCycleChange == 0 && mc.gameSettings != null
                    && mc.gameSettings.thirdPersonView != freelookAppliedView) {
                freelookActive = false;
            }
        }

        /* Taplook: tap key to cycle 3rd person camera */
        boolean tapDown = isEnabled(Module.TAPLOOK) && mc.theWorld != null && mc.currentScreen == null && isKeyHeld(taplookKey);
        if (tapDown && !taplookKeyDown && mc.gameSettings != null) {
            mc.gameSettings.thirdPersonView = (mc.gameSettings.thirdPersonView + 1) % 3;
        }
        taplookKeyDown = tapDown;

        /* Bow Zoom: smooth zoom while pulling bow */
        bowZooming = isEnabled(Module.BOW_ZOOM) && mc.thePlayer != null && mc.thePlayer.isUsingItem()
                && mc.thePlayer.getItemInUse() != null && mc.thePlayer.getItemInUse().getItem() instanceof ItemBow;

        /* Stopwatch controls: B start/pause, N reset */
        if (isEnabled(Module.STOPWATCH_HUD) && mc.theWorld != null && mc.currentScreen == null) {
            boolean toggleKey = Keyboard.isKeyDown(Keyboard.KEY_B);
            if (toggleKey && !stopwatchToggleDown) {
                if (stopwatchRunning) {
                    stopwatchAccumMs += System.currentTimeMillis() - stopwatchLastStartMs;
                    stopwatchRunning = false;
                } else {
                    stopwatchLastStartMs = System.currentTimeMillis();
                    stopwatchRunning = true;
                }
            }
            stopwatchToggleDown = toggleKey;

            boolean resetKey = Keyboard.isKeyDown(Keyboard.KEY_N);
            if (resetKey && !stopwatchResetDown) {
                stopwatchRunning = false;
                stopwatchAccumMs = 0L;
            }
            stopwatchResetDown = resetKey;
        }

        /* AutoText macro hotkey (default G -> "glhf!") */
        boolean atDown = isEnabled(Module.AUTO_TEXT) && mc.thePlayer != null && mc.currentScreen == null && isKeyHeld(autoTextKey);
        if (atDown && !autoTextDown) {
            mc.thePlayer.sendChatMessage("glhf!");
        }
        autoTextDown = atDown;

        /* Quick Switch: swap hotbar slot 0 and 1 */
        boolean qsDown = isEnabled(Module.QUICK_SWITCH) && mc.thePlayer != null && mc.thePlayer.inventory != null
                && mc.currentScreen == null && isKeyHeld(quickSwitchKey);
        if (qsDown && !quickSwitchDown) {
            mc.thePlayer.inventory.currentItem = (mc.thePlayer.inventory.currentItem == 0) ? 1 : 0;
        }
        quickSwitchDown = qsDown;

        /* OneClient HyChatter: share XYZ coords in chat */
        boolean ccDown = isEnabled(Module.HY_CHAT_COORDS) && mc.thePlayer != null && mc.currentScreen == null && isKeyHeld(chatCoordsKey);
        if (ccDown && !chatCoordsDown) {
            BlockPos bp = mc.thePlayer.getPosition();
            mc.thePlayer.sendChatMessage("My coords: " + bp.getX() + " " + bp.getY() + " " + bp.getZ());
        }
        chatCoordsDown = ccDown;

        /* OneClient HyLobby: quick /l hotkey */
        boolean qlDown = isEnabled(Module.HY_LOBBY_QUICK) && mc.thePlayer != null && mc.currentScreen == null && isKeyHeld(quickLobbyKey);
        if (qlDown && !quickLobbyDown) {
            mc.thePlayer.sendChatMessage("/l");
        }
        quickLobbyDown = qlDown;

        /* Live Windows Media SMTC + lrclib Synced Lyrics bridge */
        if (isEnabled(Module.MEDIA_PLAYER_HUD) || isEnabled(Module.LYRICS_HUD)) {
            mix.client.ornithe.media.MediaBridge.ensureStarted();
            if (mc.currentScreen == null) {
                boolean mt = mediaPlayPauseKey > 0 && isKeyHeld(mediaPlayPauseKey);
                if (mt && !mediaToggleDown) {
                    mix.client.ornithe.media.MediaBridge.sendCommand("toggle");
                }
                mediaToggleDown = mt;
                boolean mn = mediaNextKey > 0 && isKeyHeld(mediaNextKey);
                if (mn && !mediaNextDown) {
                    mix.client.ornithe.media.MediaBridge.sendCommand("next");
                }
                mediaNextDown = mn;
                boolean mp = mediaPrevKey > 0 && isKeyHeld(mediaPrevKey);
                if (mp && !mediaPrevDown) {
                    mix.client.ornithe.media.MediaBridge.sendCommand("prev");
                }
                mediaPrevDown = mp;
            }
        }

        /* OneClient Tipper: auto /tip all on Hypixel every 15 minutes */
        if (isEnabled(Module.AUTO_TIP) && mc.thePlayer != null && !mc.isSingleplayer()
                && mc.getCurrentServerData() != null && mc.getCurrentServerData().serverIP != null
                && mc.getCurrentServerData().serverIP.toLowerCase(Locale.ROOT).contains("hypixel")) {
            long nowMs = System.currentTimeMillis();
            if (lastAutoTipMs == 0L || nowMs - lastAutoTipMs >= 900_000L) {
                lastAutoTipMs = nowMs;
                mc.thePlayer.sendChatMessage("/tip all");
            }
        }

        /* Hitboxes sync */
        if (isEnabled(Module.HITBOX) && mc.getRenderManager() != null && !mc.getRenderManager().isDebugBoundingBox()) {
            mc.getRenderManager().setDebugBoundingBox(true);
        }

        /* Kill Sounds: entity death trigger */
        if (isEnabled(Module.KILL_SOUNDS) && mc.thePlayer != null && lastTargetEntity != null
                && (lastTargetEntity.isDead || lastTargetEntity.getHealth() <= 0f)
                && lastTargetEntity.getEntityId() != lastKillEntityId
                && System.currentTimeMillis() - lastHitMs <= 5000L) {
            lastKillEntityId = lastTargetEntity.getEntityId();
            lastKillSoundMs = System.currentTimeMillis();
            mc.thePlayer.playSound("random.orb", 0.85F, 1.35F);
        }

        /* Mouse Strokes smooth velocity decay */
        if (isEnabled(Module.MOUSE_STROKES_HUD) && mc.currentScreen == null) {
            mouseStrokeX = Math.max(-14f, Math.min(14f, mouseStrokeX * 0.65f + mouseStrokeDeltaX * 0.12f));
            mouseStrokeY = Math.max(-14f, Math.min(14f, mouseStrokeY * 0.65f - mouseStrokeDeltaY * 0.12f));
        } else {
            mouseStrokeX *= 0.7f;
            mouseStrokeY *= 0.7f;
        }
        mouseStrokeDeltaX = mouseStrokeDeltaY = 0.0F;
    }

    /** Observe the camera's existing sample; never consume LWJGL's delta getters here. */
    public void recordMouseMovement(int deltaX, int deltaY) {
        if (!isEnabled(Module.MOUSE_STROKES_HUD)) return;
        mouseStrokeDeltaX += deltaX;
        mouseStrokeDeltaY += deltaY;
    }

    private static boolean isKeyHeld(int keyCode) {
        return keyCode > 0 && Keyboard.isKeyDown(keyCode);
    }

    private void restoreGamma(Minecraft mc) {
        if (savedGamma != null && mc != null && mc.gameSettings != null) {
            mc.gameSettings.gammaSetting = savedGamma;
        }
        savedGamma = null;
    }

    private void releaseZoom(Minecraft mc) {
        if (zoomActive && mc != null && mc.gameSettings != null) {
            mc.gameSettings.smoothCamera = savedSmoothCamera;
        }
        zoomActive = false;
    }

    public int ticks() { return ticks; }

    /* ---------------- HUD Rendering ---------------- */

    public void drawHud(Minecraft mc) {
        if (mc.thePlayer == null || mc.fontRendererObj == null) return;
        init();
        if (mc.currentScreen instanceof GuiEditHudLite) return;
        if (mc.gameSettings != null && mc.gameSettings.showDebugInfo) return;
        if (zoomActive && zoomHideHud) return;

        /* Capture live screen backdrop once per HUD frame for true GPU Blur / Liquid Glass when In-Game Shaders is ON */
        if (UiTheme.inGameShaders() && UiTheme.surfaceStyle() != UiTheme.STYLE_SOLID) {
            renderer.setScissorTransform(0.0F, 0.0F, 1.0F);
            renderer.captureBackdrop();
        }

        long frameNow = System.nanoTime();
        if (lastFrameNanos > 0L) {
            float rawMs = Math.max(0.2f, Math.min(200.0f, (frameNow - lastFrameNanos) / 1_000_000.0f));
            smoothedFrameMs = smoothedFrameMs * 0.90f + rawMs * 0.10f;
        }
        lastFrameNanos = frameNow;

        if (isEnabled(Module.DAMAGE_TINT) && mc.thePlayer != null) {
            float ratio = mc.thePlayer.getHealth() / Math.max(1.0f, mc.thePlayer.getMaxHealth());
            if (ratio < damageTintThreshold) {
                float intensity = Math.min(1.0f, (damageTintThreshold - ratio) / Math.max(0.05f, damageTintThreshold)) * damageTintIntensity;
                int edge = UiTheme.withAlpha(0xFFFF1E38, Math.round(intensity * 135f));
                int w = renderer.width();
                int h = renderer.height();
                renderer.gradient(0, 0, w, 26, edge, 0x00FF1E38);
                renderer.gradient(0, h - 26, w, 26, 0x00FF1E38, edge);
                renderer.hGradient(0, 0, 26, h, edge, 0x00FF1E38);
                renderer.hGradient(w - 26, 0, 26, h, 0x00FF1E38, edge);
            }
        }
        for (Module module : Module.values()) {
            if (module.hudWidget && isEnabled(module)) {
                drawWidget(mc, module, false, false);
            }
        }
        if (isEnabled(Module.CROSSHAIR)) {
            drawCustomCrosshair();
        }
        if (isEnabled(Module.CLICK_EFFECT)) {
            long age = System.currentTimeMillis() - lastClickFxMs;
            if (age >= 0L && age < 220L) {
                float p = age / 220.0f;
                int rad = Math.round(4 + p * 12);
                int alpha = Math.round((1.0f - p) * 190f);
                int cx = renderer.width() / 2;
                int cy = renderer.height() / 2;
                renderer.roundedOutline(cx - rad, cy - rad, rad * 2, rad * 2, rad, UiTheme.withAlpha(UiTheme.accent(), alpha));
            }
        }
        if (isEnabled(Module.MODERN_HOTBAR) && mc.thePlayer != null && mc.thePlayer.inventory != null) {
            int slot = mc.thePlayer.inventory.currentItem;
            if (!hotbarSpringInit) {
                hotbarSlotSpring.snap(slot);
                hotbarSpringInit = true;
            }
            float smoothSlot = hotbarSlotSpring.target(slot).update();
            int barX = renderer.width() / 2 - 91;
            int barY = renderer.height() - 22;
            renderer.roundedHGradient(barX + smoothSlot * 20.0f + 2.0f, barY + 19.0f, 18.0f, 2.2f, 1.1f,
                    UiTheme.accent(), UiTheme.accentSecondary());
        }
        if ((isEnabled(Module.MEDIA_PLAYER_HUD) || isEnabled(Module.LYRICS_HUD)) && floatingScreenLyrics) {
            mix.client.ornithe.media.NeonLyricsOverlay.drawShowTheLyricsScreen(
                    mc, renderer, renderer.width(), renderer.height(), lyricsOffsetMs, floatingLyricsScale,
                    lyricsHudSpot, lyricsLayoutMode, lyricsAppearAnim, lyricsIdleAnim,
                    lyricsColorMode, lyricsPrimaryRgb(), lyricsSecondaryRgb(),
                    lyricsGlowMode, lyricsUppercase, lyricsDropShadow, lyricsOutline,
                    lyricsSparkle, lyricsAlternateSides);
        }
        mix.client.ornithe.visuals.Visuals3DSuite.renderScreenOverlays(mc, renderer);
        ToastManager.render(renderer);
        net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.renderer.GlStateManager.enableTexture2D();
        net.minecraft.client.renderer.GlStateManager.enableAlpha();
        net.minecraft.client.renderer.GlStateManager.disableBlend();
        net.minecraft.client.renderer.GlStateManager.enableDepth();
        SelfCheck.noteHudDrawn();
    }

    private void drawCustomCrosshair() {
        UiRenderer r = renderer;
        int cx = r.width() / 2;
        int cy = r.height() / 2;
        int color = crosshairAccent ? UiTheme.accent() : 0xFFFFFFFF;
        int outline = 0xAA000000;
        int len = crosshairSize;
        int thick = crosshairThickness;
        int halfT = thick / 2;
        int dynExtra = 0;
        if (crosshairDynamicGap) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.thePlayer != null) {
                if (!mc.thePlayer.onGround) dynExtra += 3;
                else if (mc.thePlayer.isSprinting()) dynExtra += 2;
            }
        }
        int gap = crosshairGap + dynExtra;

        if (crosshairStyle == 1) { // Circle
            int rad = Math.max(3, gap + len / 2);
            if (crosshairOutline) r.roundedOutline(cx - rad - 1, cy - rad - 1, (rad + 1) * 2, (rad + 1) * 2, rad + 1, outline);
            r.roundedOutline(cx - rad, cy - rad, rad * 2, rad * 2, rad, color);
        } else if (crosshairStyle == 2) { // Square
            int rad = Math.max(3, gap + len / 2);
            if (crosshairOutline) r.outline(cx - rad - 1, cy - rad - 1, (rad + 1) * 2, (rad + 1) * 2, outline);
            r.outline(cx - rad, cy - rad, rad * 2, rad * 2, color);
        } else if (crosshairStyle == 0) { // Cross
            if (crosshairOutline) {
                r.rect(cx - gap - len - 1, cy - halfT - 1, len + 2, thick + 2, outline);
                r.rect(cx + gap, cy - halfT - 1, len + 2, thick + 2, outline);
                r.rect(cx - halfT - 1, cy - gap - len - 1, thick + 2, len + 2, outline);
                r.rect(cx - halfT - 1, cy + gap, thick + 2, len + 2, outline);
            }
            r.rect(cx - gap - len, cy - halfT, len, thick, color);
            r.rect(cx + gap + 1, cy - halfT, len, thick, color);
            r.rect(cx - halfT, cy - gap - len, thick, len, color);
            r.rect(cx - halfT, cy + gap + 1, thick, len, color);
        }
        if (crosshairDot || crosshairStyle == 3) {
            if (crosshairOutline) r.rect(cx - halfT - 1, cy - halfT - 1, thick + 2, thick + 2, outline);
            r.rect(cx - halfT, cy - halfT, thick, thick, color);
        }
    }

    public int[] measureWidget(Minecraft mc, Module module) {
        int[] base = measureWidgetUnscaled(mc, module);
        float sc = effectiveWidgetScale(module);
        if (Math.abs(sc - 1.0f) < 0.005f || base[0] <= 0 || base[1] <= 0) return base;
        return new int[] { Math.max(8, Math.round(base[0] * sc)), Math.max(8, Math.round(base[1] * sc)) };
    }

    private int[] measureWidgetUnscaled(Minecraft mc, Module module) {
        UiRenderer r = renderer;
        boolean editing = mc.currentScreen instanceof GuiEditHudLite;
        switch (module) {
            case WATERMARK: {
                int w = r.textWidth(NAME) + r.smallWidth("SODIUM") + 22;
                return new int[] { w, 16 };
            }
            case FPS:
                return new int[] { r.textWidth(formatFps()) + 12, 14 };
            case COORDINATES:
                return new int[] { r.textWidth(formatCoords(mc)) + 12, 14 };
            case CPS:
                return new int[] { r.textWidth("CPS " + leftCps() + " | " + rightCps()) + 12, 14 };
            case PING:
                return new int[] { r.textWidth(formatPing(mc)) + 12, 14 };
            case COMBO_REACH_HUD:
                return new int[] { r.textWidth(formatComboReach()) + 12, 14 };
            case CLOCK:
                return new int[] { r.textWidth(LocalTime.now().format(CLOCK_FMT)) + 12, 14 };
            case KEYSTROKES:
                return new int[] { 61, 40 + (keystrokesMouse ? 20 : 0) + (keystrokesSpace ? 12 : 0) };
            case TOGGLE_SPRINT:
                if (!editing && mix.client.ornithe.mods.ForgeModules.toggleSprintHud != null
                        && !mix.client.ornithe.mods.ForgeModules.toggleSprintHud.get()) {
                    return new int[] { 0, 0 };
                }
                return new int[] { r.textWidth(formatSprint(mc)) + 12, 14 };
            case ARMOR_HUD: {
                List<ArmorLine> lines = collectArmor(mc, editing);
                if (lines.isEmpty()) return new int[] { 0, 0 };
                int maxW = 76;
                for (ArmorLine line : lines) {
                    maxW = Math.max(maxW, r.smallWidth(line.label) + r.smallWidth(line.value) + 20);
                }
                return new int[] { maxW, 8 + lines.size() * 14 };
            }
            case POTION_HUD: {
                List<PotionLine> lines = collectPotions(mc, editing);
                if (lines.isEmpty()) return new int[] { 0, 0 };
                int maxW = 84;
                for (PotionLine line : lines) {
                    maxW = Math.max(maxW, r.textWidth(line.name) + r.smallWidth(line.duration) + 20);
                }
                return new int[] { maxW, 8 + lines.size() * 13 };
            }
            case COMPASS_HUD:
                return new int[] { 132, 18 };
            case SPEEDOMETER_HUD:
                return new int[] { r.textWidth(formatSpeed(mc)) + 12, 14 };
            case MEMORY_HUD:
                return new int[] { r.textWidth(formatMemory()) + 12, 14 };
            case SERVER_IP_HUD:
                return new int[] { r.textWidth(formatServerIp(mc)) + 12, 14 };
            case DAY_COUNTER_HUD:
                return new int[] { r.textWidth(formatDay(mc)) + 12, 14 };
            case HEALTH_HUD:
                return new int[] { r.textWidth(formatHealth(mc)) + 12, 14 };
            case PLAYER_COUNTER_HUD:
                return new int[] { r.textWidth(formatPlayers(mc)) + 12, 14 };
            case PLAYTIME_HUD:
                return new int[] { r.textWidth(formatPlaytime()) + 12, 14 };
            case POTION_COUNTER_HUD:
                return new int[] { r.textWidth(formatPotCount(mc)) + 12, 14 };
            case BIOME_HUD:
                return new int[] { r.textWidth(formatBiome(mc)) + 12, 14 };
            case YAW_HUD:
                return new int[] { r.textWidth(formatYaw(mc)) + 12, 14 };
            case PITCH_HUD:
                return new int[] { r.textWidth(formatPitch(mc)) + 12, 14 };
            case STOPWATCH_HUD:
                return new int[] { r.textWidth(formatStopwatch()) + 12, 14 };
            case GAMEMODE_HUD:
                return new int[] { r.textWidth(formatGameMode(mc)) + 12, 14 };
            case PACK_DISPLAY_HUD:
                return new int[] { r.textWidth(formatPack(mc)) + 12, 14 };
            case CALENDAR_HUD:
                return new int[] { r.textWidth(LocalDate.now().format(DATE_HUD_FMT)) + 12, 14 };
            case WEATHER_HUD:
                return new int[] { r.textWidth(formatWeather(mc)) + 12, 14 };
            case ITEM_INFO_HUD:
                return new int[] { r.textWidth(formatHeldItem(mc)) + 12, 14 };
            case BLOCK_INFO_HUD:
                return new int[] { r.textWidth(formatTargetBlock(mc)) + 12, 14 };
            case REACH_HUD:
                return new int[] { r.textWidth(String.format(Locale.ROOT, "Reach %.2fb", lastReach())) + 12, 14 };
            case INVENTORY_HUD:
                return new int[] { r.textWidth(formatInventory(mc)) + 12, 14 };
            case TARGET_INFO_HUD: {
                if (!editing && !hasActiveTarget()) return new int[] { 0, 0 };
                return new int[] { 126, 30 };
            }
            case ARRAYLIST_HUD: {
                List<String> active = collectArrayList();
                if (active.isEmpty()) return new int[] { 0, 0 };
                int maxW = 54;
                for (String s : active) maxW = Math.max(maxW, r.smallWidth(s) + 12);
                return new int[] { maxW, 6 + active.size() * 11 };
            }
            case HORSE_STATS_HUD:
                return new int[] { r.textWidth(formatHorse(mc)) + 12, 14 };
            case NAME_DISPLAY_HUD:
                return new int[] { r.textWidth(formatPlayerDisplay(mc)) + 12, 14 };
            case SESSION_INFO_HUD:
                return new int[] { r.textWidth(formatSessionInfo()) + 12, 14 };
            case JUMP_RESET_HUD:
                return new int[] { r.textWidth(formatJumpReset()) + 12, 14 };
            case BOSS_HEALTH_HUD:
                if (!editing && (BossStatus.bossName == null || BossStatus.statusBarTime <= 0)) return new int[] { 0, 0 };
                return new int[] { 150, 22 };
            case MOUSE_STROKES_HUD:
                return new int[] { 42, 42 };
            case APPLE_SKIN_HUD:
                return new int[] { r.textWidth(formatAppleSkin(mc)) + 12, 14 };
            case GODBRIDGE_HUD:
                return new int[] { r.textWidth(formatGodbridge(mc)) + 12, 14 };
            case HY_BEDWARS_HUD:
                return new int[] { r.textWidth(formatBedwarsRes(mc)) + 12, 14 };
            case HY_BRIDGE_HUD:
                return new int[] { r.textWidth(formatBridgeHeight(mc)) + 12, 14 };
            case XP_LEVEL_HUD:
                return new int[] { r.textWidth(formatXpLevel(mc)) + 12, 14 };
            case ENTITY_COUNTER_HUD:
                return new int[] { r.textWidth(formatEntityCounter(mc)) + 12, 14 };
            case C_COUNTER_HUD:
                return new int[] { r.textWidth(formatCCounter(mc)) + 12, 14 };
            case FRAME_TIME_HUD:
                return new int[] { r.textWidth(formatFrameTime()) + 12, 14 };
            case TPS_HUD:
                return new int[] { r.textWidth(formatTps(mc)) + 12, 14 };
            case FACING_HUD:
                return new int[] { r.textWidth(formatFacingAxis(mc)) + 12, 14 };
            case INGAME_TIME_HUD:
                return new int[] { r.textWidth(formatInGameTime(mc)) + 12, 14 };
            case BLOCK_ABOVE_HUD:
                return new int[] { r.textWidth(formatBlockAbove(mc)) + 12, 14 };
            case CHUNK_COORDS_HUD:
                return new int[] { r.textWidth(formatChunkCoords(mc)) + 12, 14 };
            case LIGHT_LEVEL_HUD:
                return new int[] { r.textWidth(formatLightLevel(mc)) + 12, 14 };
            case ARROW_COUNTER_HUD:
                return new int[] { r.textWidth(formatItemCount(mc, net.minecraft.init.Items.arrow, "Arrows")) + 12, 14 };
            case GAPPLE_COUNTER_HUD:
                return new int[] { r.textWidth(formatItemCount(mc, net.minecraft.init.Items.golden_apple, "Gapples")) + 12, 14 };
            case PEARL_COUNTER_HUD:
                return new int[] { r.textWidth(formatItemCount(mc, net.minecraft.init.Items.ender_pearl, "Pearls")) + 12, 14 };
            case LORE_HUD:
                return new int[] { r.textWidth(formatItemLore(mc)) + 12, 14 };
            case SERVER_BRAND_HUD:
                return new int[] { r.textWidth(formatServerBrand(mc)) + 12, 14 };
            case SATURATION_HUD:
                return new int[] { r.textWidth(formatSaturation(mc)) + 12, 14 };
            case CUSTOM_TEXT_HUD:
                return new int[] { r.textWidth(customTextLabel()) + 12, 14 };
            case COOLDOWN_HUD:
                return new int[] { r.textWidth(formatPearlCooldown()) + 12, 14 };
            case KDR_HUD:
                return new int[] { r.textWidth(formatSessionKdr()) + 12, 14 };
            case DIRECTION_DEG_HUD:
                return new int[] { r.textWidth(formatHeadingDeg(mc)) + 12, 14 };
            case ARMOR_POINTS_HUD:
                return new int[] { r.textWidth(formatArmorPoints(mc)) + 12, 14 };
            case MEDIA_PLAYER_HUD:
                return new int[] { 156, mediaShowProgress ? 68 : 54 };
            case LYRICS_HUD:
                return new int[] { 206, lyricsMultiLine ? 44 : 18 };
            case GRIM_INFO_PILL:
                return new int[] { measureGrimInfoPillWidth(mc, r), 15 };
            case MINIMAP_HUD:
                return new int[] { 78, 78 };
            case WAYPOINT_HUD:
                return new int[] { 116, Math.max(28, 18 + Math.min(4, mix.client.ornithe.hud.HudUtilitySuite.waypoints().size()) * 10) };
            case REARVIEW_HUD:
                return new int[] { 92, 54 };
            case PLAYER_DISPLAY_HUD:
                return new int[] { 52, 74 };
            case IMAGE_DISPLAY_HUD:
                return new int[] { 60, 60 };
            case SCRIPT_HUD:
                return new int[] { r.textWidth(mix.client.ornithe.hud.HudUtilitySuite.resolveScriptHud(mc, this)) + 12, 14 };
            case SOUND_SUBTITLES_HUD:
                return new int[] { 126, 20 };
            case PLAYER_LIST_HUD:
                return new int[] { 124, 58 };
            case COOLDOWNS_PANEL_HUD:
                return new int[] { 122, 46 };
            case KEYBIND_PANEL_HUD:
                return new int[] { 122, 68 };
            default:
                return new int[] { 0, 0 };
        }
    }

    public void drawWidget(Minecraft mc, Module module, boolean selected, boolean hovered) {
        int[] unscaled = measureWidgetUnscaled(mc, module);
        int w = unscaled[0];
        int h = unscaled[1];
        if (w <= 0 || h <= 0) return;

        float sc = effectiveWidgetScale(module);
        int scaledW = Math.max(8, Math.round(w * sc));
        int scaledH = Math.max(8, Math.round(h * sc));
        int screenW = Math.max(scaledW + 4, renderer.width());
        int screenH = Math.max(scaledH + 4, renderer.height());
        int x = Math.max(2, Math.min(screenW - scaledW - 2, widgetX(module)));
        int y = Math.max(2, Math.min(screenH - scaledH - 2, widgetY(module)));
        if (module == Module.MEDIA_PLAYER_HUD && widgetX(module) == module.defaultX && widgetY(module) == module.defaultY) {
            /* Grim 1:1 default: Music Card centered directly beneath the top-center Island */
            x = Math.max(2, (screenW - scaledW) / 2);
            y = Math.round(6.0F + 21.0F * sc);
        }

        /* Grim Island is top-centered independently; scale cleanly around top-center */
        if (module == Module.MEDIA_PLAYER_HUD && (mediaPlayerStyle == 0 || mediaPlayerStyle == 2)) {
            float islandSc = effectiveWidgetScale(Module.MEDIA_PLAYER_HUD);
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            float cx = renderer.width() * 0.5F;
            net.minecraft.client.renderer.GlStateManager.translate(cx, 6.0F, 0.0F);
            net.minecraft.client.renderer.GlStateManager.scale(islandSc, islandSc, 1.0F);
            net.minecraft.client.renderer.GlStateManager.translate(-cx, -6.0F, 0.0F);
            renderer.setScissorTransform(cx * (1.0F - islandSc), 6.0F * (1.0F - islandSc), islandSc);
            try {
                mix.client.ornithe.media.NeonLyricsOverlay.drawGrimIsland(
                        mc, renderer, renderer.width(), 6,
                        mediaShowCover, mediaIslandTime, mediaIslandPing, mediaIslandLyrics,
                        mediaBarsSynced, mc.currentScreen instanceof GuiEditHudLite, lyricsOffsetMs, hudOpacity);
            } finally {
                renderer.setScissorTransform(0.0F, 0.0F, 1.0F);
                net.minecraft.client.renderer.GlStateManager.popMatrix();
            }
            if (mediaPlayerStyle == 0) return;
        }

        boolean applyScale = Math.abs(sc - 1.0f) >= 0.005f;
        if (applyScale) {
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.translate(x, y, 0.0f);
            net.minecraft.client.renderer.GlStateManager.scale(sc, sc, 1.0f);
            net.minecraft.client.renderer.GlStateManager.translate(-x, -y, 0.0f);
            renderer.setScissorTransform(x * (1.0F - sc), y * (1.0F - sc), sc);
        }
        try {
            drawWidgetContent(mc, module, x, y, w, h, selected, hovered);
        } finally {
            if (applyScale) {
                renderer.setScissorTransform(0.0F, 0.0F, 1.0F);
                net.minecraft.client.renderer.GlStateManager.popMatrix();
            }
        }
    }

    private void drawWidgetContent(Minecraft mc, Module module, int x, int y, int w, int h, boolean selected, boolean hovered) {
        UiRenderer r = renderer;
        boolean editing = mc.currentScreen instanceof GuiEditHudLite;
        boolean showBg = hudBackground || editing;
        boolean shadow = hudTextShadow || !hudBackground;

        if (module == Module.WATERMARK) {
            if (showBg) drawHudPanel(r, x, y, w, h, hovered, selected);
            r.roundedRect(x + 2, y + 3, 2, h - 6, 1f, UiTheme.accent());
            r.text(NAME, x + 7, y + 4, UiTheme.TEXT, shadow);
            int badgeX = x + 11 + r.textWidth(NAME);
            int badgeW = r.smallWidth("SODIUM") + 6;
            r.roundedRect(badgeX, y + 3, badgeW, h - 6, 2f, UiTheme.accentSoft());
            r.smallText("SODIUM", badgeX + 3, y + 5, UiTheme.accent(), false);
            return;
        }

        if (module == Module.KEYSTROKES) {
            drawKeystrokes(mc, r, x, y, selected, hovered);
            return;
        }

        if (module == Module.ARMOR_HUD) {
            drawArmorHud(mc, r, x, y, w, h, selected, hovered, editing, showBg, shadow);
            return;
        }

        if (module == Module.POTION_HUD) {
            drawPotionHud(mc, r, x, y, w, h, selected, hovered, editing, showBg, shadow);
            return;
        }

        if (module == Module.COMPASS_HUD) {
            drawCompassHud(mc, r, x, y, w, h, selected, hovered, showBg, shadow);
            return;
        }

        if (module == Module.TARGET_INFO_HUD) {
            drawTargetInfoHud(r, x, y, w, h, selected, hovered, editing, showBg, shadow);
            return;
        }

        if (module == Module.ARRAYLIST_HUD) {
            drawArrayListHud(r, x, y, w, h, selected, hovered, showBg, shadow);
            return;
        }

        if (module == Module.BOSS_HEALTH_HUD) {
            drawBossHealthHud(r, x, y, w, h, selected, hovered, editing, showBg, shadow);
            return;
        }

        if (module == Module.MOUSE_STROKES_HUD) {
            drawMouseStrokesHud(r, x, y, w, h, selected, hovered, showBg);
            return;
        }

        String text;
        int textColor = UiTheme.TEXT;
        boolean active = selected;
        switch (module) {
            case FPS: text = formatFps(); break;
            case COORDINATES: text = formatCoords(mc); break;
            case CPS: text = "CPS " + leftCps() + " | " + rightCps(); break;
            case PING: text = formatPing(mc); break;
            case COMBO_REACH_HUD:
                text = formatComboReach();
                if (currentCombo() > 0) { textColor = UiTheme.accent(); active = true; }
                break;
            case CLOCK: text = LocalTime.now().format(CLOCK_FMT); break;
            case TOGGLE_SPRINT:
                text = formatSprint(mc);
                textColor = (sneakToggled || isEnabled(Module.TOGGLE_SPRINT)) ? UiTheme.accent() : UiTheme.TEXT_MUTED;
                break;
            case SPEEDOMETER_HUD: text = formatSpeed(mc); break;
            case MEMORY_HUD: text = formatMemory(); break;
            case SERVER_IP_HUD: text = formatServerIp(mc); break;
            case DAY_COUNTER_HUD: text = formatDay(mc); break;
            case HEALTH_HUD:
                text = formatHealth(mc);
                if (mc.thePlayer != null && mc.thePlayer.getHealth() <= 6.0f) textColor = 0xFFFF6B7A;
                break;
            case PLAYER_COUNTER_HUD: text = formatPlayers(mc); break;
            case PLAYTIME_HUD: text = formatPlaytime(); break;
            case POTION_COUNTER_HUD: text = formatPotCount(mc); break;
            case BIOME_HUD: text = formatBiome(mc); break;
            case YAW_HUD: text = formatYaw(mc); break;
            case PITCH_HUD: text = formatPitch(mc); break;
            case STOPWATCH_HUD:
                text = formatStopwatch();
                if (stopwatchRunning) textColor = UiTheme.accent();
                break;
            case GAMEMODE_HUD: text = formatGameMode(mc); break;
            case PACK_DISPLAY_HUD: text = formatPack(mc); break;
            case CALENDAR_HUD: text = LocalDate.now().format(DATE_HUD_FMT); break;
            case WEATHER_HUD: text = formatWeather(mc); break;
            case ITEM_INFO_HUD: text = formatHeldItem(mc); break;
            case BLOCK_INFO_HUD: text = formatTargetBlock(mc); break;
            case REACH_HUD: text = String.format(Locale.ROOT, "Reach %.2fb", lastReach()); break;
            case INVENTORY_HUD: text = formatInventory(mc); break;
            case HORSE_STATS_HUD: text = formatHorse(mc); break;
            case NAME_DISPLAY_HUD: text = formatPlayerDisplay(mc); break;
            case SESSION_INFO_HUD: text = formatSessionInfo(); break;
            case JUMP_RESET_HUD:
                text = formatJumpReset();
                if (System.currentTimeMillis() - lastHurtMs < 350L) { textColor = UiTheme.accent(); active = true; }
                break;
            case APPLE_SKIN_HUD:
                text = formatAppleSkin(mc);
                break;
            case GODBRIDGE_HUD:
                text = formatGodbridge(mc);
                if (isGodbridgeAligned(mc)) { textColor = 0xFF4BE2A1; active = true; }
                break;
            case HY_BEDWARS_HUD:
                text = formatBedwarsRes(mc);
                break;
            case HY_BRIDGE_HUD:
                text = formatBridgeHeight(mc);
                if (mc.thePlayer != null && mc.thePlayer.posY >= 99.0D) textColor = 0xFFFF6B7A;
                break;
            case XP_LEVEL_HUD:
                text = formatXpLevel(mc);
                break;
            case ENTITY_COUNTER_HUD:
                text = formatEntityCounter(mc);
                break;
            case C_COUNTER_HUD:
                text = formatCCounter(mc);
                break;
            case FRAME_TIME_HUD:
                text = formatFrameTime();
                break;
            case TPS_HUD:
                text = formatTps(mc);
                break;
            case FACING_HUD:
                text = formatFacingAxis(mc);
                break;
            case INGAME_TIME_HUD:
                text = formatInGameTime(mc);
                break;
            case BLOCK_ABOVE_HUD:
                text = formatBlockAbove(mc);
                break;
            case CHUNK_COORDS_HUD:
                text = formatChunkCoords(mc);
                break;
            case LIGHT_LEVEL_HUD:
                text = formatLightLevel(mc);
                break;
            case ARROW_COUNTER_HUD:
                text = formatItemCount(mc, net.minecraft.init.Items.arrow, "Arrows");
                break;
            case GAPPLE_COUNTER_HUD:
                text = formatItemCount(mc, net.minecraft.init.Items.golden_apple, "Gapples");
                break;
            case PEARL_COUNTER_HUD:
                text = formatItemCount(mc, net.minecraft.init.Items.ender_pearl, "Pearls");
                break;
            case LORE_HUD:
                text = formatItemLore(mc);
                break;
            case SERVER_BRAND_HUD:
                text = formatServerBrand(mc);
                break;
            case SATURATION_HUD:
                text = formatSaturation(mc);
                break;
            case CUSTOM_TEXT_HUD:
                text = customTextLabel();
                break;
            case COOLDOWN_HUD:
                text = formatPearlCooldown();
                if (System.currentTimeMillis() - lastPearlThrowMs < 16000L) active = true;
                break;
            case KDR_HUD:
                text = formatSessionKdr();
                break;
            case DIRECTION_DEG_HUD:
                text = formatHeadingDeg(mc);
                break;
            case ARMOR_POINTS_HUD:
                text = formatArmorPoints(mc);
                break;
            case MEDIA_PLAYER_HUD:
                drawMediaPlayerHud(mc, r, x, y, w, h, selected, hovered, editing, showBg, shadow);
                return;
            case LYRICS_HUD:
                drawSyncedLyricsHud(mc, r, x, y, w, h, selected, hovered, editing, showBg, shadow);
                return;
            case GRIM_INFO_PILL:
                drawGrimInfoPill(mc, r, x, y, w, h, selected, hovered, showBg, shadow);
                return;
            case MINIMAP_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawMinimap(mc, r, x, y, w, minimapZoom);
                return;
            case WAYPOINT_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawWaypointsHud(mc, r, x, y, w, h);
                return;
            case REARVIEW_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawRearview(mc, r, x, y, w, h);
                return;
            case PLAYER_DISPLAY_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawPlayerDisplay(mc, r, x, y, w, h);
                return;
            case IMAGE_DISPLAY_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawImageDisplay(mc, r, x, y, w);
                return;
            case SCRIPT_HUD:
                text = mix.client.ornithe.hud.HudUtilitySuite.resolveScriptHud(mc, this);
                break;
            case SOUND_SUBTITLES_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawSoundSubtitles(mc, r, x, y, w, h);
                return;
            case PLAYER_LIST_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawNearbyPlayerList(mc, r, x, y, w, h);
                return;
            case COOLDOWNS_PANEL_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawCooldownsPanel(mc, r, this, x, y, w, h, editing);
                return;
            case KEYBIND_PANEL_HUD:
                mix.client.ornithe.hud.HudUtilitySuite.drawKeybindPanel(r, this, x, y, w, h);
                return;
            default: return;
        }

        if (showBg) {
            drawHudPanel(r, x, y, w, h, hovered, selected);
            if (active) r.rect(x + 1, y + 3, 2, h - 6, UiTheme.accent());
        }
        int sp = text.indexOf(' ');
        if (sp > 0 && sp < text.length() - 1 && textColor == UiTheme.TEXT && !text.startsWith("[")) {
            String lbl = text.substring(0, sp + 1);
            String val = text.substring(sp + 1);
            r.text(lbl, x + 6, y + 3, UiTheme.TEXT_MUTED, true);
            r.text(val, x + 6 + r.textWidth(lbl), y + 3, 0xFFFFFFFF, true);
        } else {
            r.text(text, x + 6, y + 3, textColor, true);
        }
    }

    private static final class ArmorLine {
        final String label;
        final String value;
        final float ratio;
        ArmorLine(String label, String value, float ratio) { this.label = label; this.value = value; this.ratio = ratio; }
    }

    private static final class PotionLine {
        final String name;
        final String duration;
        PotionLine(String name, String duration) { this.name = name; this.duration = duration; }
    }

    private List<ArmorLine> collectArmor(Minecraft mc, boolean editing) {
        List<ArmorLine> lines = new ArrayList<>();
        if (mc.thePlayer != null && mc.thePlayer.inventory != null) {
            ItemStack[] armor = mc.thePlayer.inventory.armorInventory;
            for (int i = 3; i >= 0; i--) {
                ItemStack stack = armor[i];
                if (stack == null || stack.getItem() == null) continue;
                lines.add(toArmorLine(ARMOR_TAGS[i], stack));
            }
            ItemStack held = mc.thePlayer.inventory.getCurrentItem();
            if (held != null && held.getItem() != null && held.isItemStackDamageable()) {
                lines.add(toArmorLine("HAND", held));
            }
        }
        if (lines.isEmpty() && editing) {
            lines.add(new ArmorLine("HELM", "363/363", 1.0f));
            lines.add(new ArmorLine("CHST", "420/528", 0.79f));
            lines.add(new ArmorLine("HAND", "1561/1561", 1.0f));
        }
        return lines;
    }

    private static ArmorLine toArmorLine(String tag, ItemStack stack) {
        int max = Math.max(1, stack.getMaxDamage());
        int rem = Math.max(0, max - stack.getItemDamage());
        return new ArmorLine(tag, rem + "/" + max, Math.max(0f, Math.min(1f, rem / (float) max)));
    }

    private void drawArmorHud(Minecraft mc, UiRenderer r, int x, int y, int w, int h,
                              boolean selected, boolean hovered, boolean editing, boolean showBg, boolean shadow) {
        List<ArmorLine> lines = collectArmor(mc, editing);
        if (lines.isEmpty()) return;
        if (showBg) r.glassCard(x, y, w, h, 4f, hovered, selected, hudOpacity);
        int cy = y + 4;
        for (ArmorLine line : lines) {
            int barColor = line.ratio > 0.6f ? 0xFF4BE2A1 : (line.ratio > 0.25f ? 0xFFFFC15E : 0xFFFF6B7A);
            r.smallText(line.label, x + 6, cy + 1, UiTheme.TEXT_MUTED, shadow);
            r.smallText(line.value, x + w - 6 - r.smallWidth(line.value), cy + 1, barColor, shadow);
            int barW = w - 12;
            r.rect(x + 6, cy + 10, barW, 2, 0x26FFFFFF);
            r.rect(x + 6, cy + 10, Math.max(1, Math.round(barW * line.ratio)), 2, barColor);
            cy += 14;
        }
    }

    private List<PotionLine> collectPotions(Minecraft mc, boolean editing) {
        List<PotionLine> lines = new ArrayList<>();
        if (mc.thePlayer != null) {
            Collection<PotionEffect> effects = mc.thePlayer.getActivePotionEffects();
            if (effects != null) {
                for (PotionEffect effect : effects) {
                    Potion potion = Potion.potionTypes[effect.getPotionID()];
                    if (potion == null) continue;
                    String name = I18n.format(potion.getName());
                    int amp = effect.getAmplifier();
                    if (amp == 1) name += " II";
                    else if (amp == 2) name += " III";
                    else if (amp == 3) name += " IV";
                    else if (amp > 3) name += " " + (amp + 1);
                    lines.add(new PotionLine(name, Potion.getDurationString(effect)));
                }
            }
        }
        if (lines.isEmpty() && editing) {
            lines.add(new PotionLine("Speed II", "1:24"));
            lines.add(new PotionLine("Fire Res", "4:12"));
        }
        return lines;
    }

    private void drawPotionHud(Minecraft mc, UiRenderer r, int x, int y, int w, int h,
                               boolean selected, boolean hovered, boolean editing, boolean showBg, boolean shadow) {
        List<PotionLine> lines = collectPotions(mc, editing);
        if (lines.isEmpty()) return;
        if (showBg) r.glassCard(x, y, w, h, 4f, hovered, selected, hudOpacity);
        int cy = y + 4;
        for (PotionLine line : lines) {
            r.text(line.name, x + 6, cy, UiTheme.TEXT, shadow);
            r.smallText(line.duration, x + w - 6 - r.smallWidth(line.duration), cy + 1, UiTheme.accent(), shadow);
            cy += 13;
        }
    }

    private void drawKeystrokes(Minecraft mc, UiRenderer r, int x, int y, boolean selected, boolean hovered) {
        GameSettings gs = mc.gameSettings;
        int key = 19;
        int gap = 2;
        drawKeyCap(r, x + key + gap, y, key, key, "W", null, gs != null && gs.keyBindForward.isKeyDown());
        drawKeyCap(r, x, y + key + gap, key, key, "A", null, gs != null && gs.keyBindLeft.isKeyDown());
        drawKeyCap(r, x + key + gap, y + key + gap, key, key, "S", null, gs != null && gs.keyBindBack.isKeyDown());
        drawKeyCap(r, x + (key + gap) * 2, y + key + gap, key, key, "D", null, gs != null && gs.keyBindRight.isKeyDown());

        int curY = y + (key + gap) * 2;
        int totalW = key * 3 + gap * 2;
        if (keystrokesMouse) {
            int mouseW = (totalW - gap) / 2;
            String lSub = keystrokesCps ? (leftCps() + " CPS") : null;
            String rSub = keystrokesCps ? (rightCps() + " CPS") : null;
            drawKeyCap(r, x, curY, mouseW, 18, "LMB", lSub, Mouse.isButtonDown(0));
            drawKeyCap(r, x + mouseW + gap, curY, mouseW, 18, "RMB", rSub, Mouse.isButtonDown(1));
            curY += 18 + gap;
        }
        if (keystrokesSpace) {
            drawKeyCap(r, x, curY, totalW, 10, "SPACE_DASH", null, gs != null && gs.keyBindJump.isKeyDown());
            curY += 10 + gap;
        }
        int totalH = Math.max(40, curY - y);
        if (selected || hovered) {
            r.roundedOutline(x - 1, y - 1, totalW + 2, totalH + 2, 5f, selected ? UiTheme.accent() : 0x55FFFFFF);
        }
    }

    private void drawKeyCap(UiRenderer r, int x, int y, int w, int h, String label, String subLabel, boolean pressed) {
        String keyId = label.length() >= 3 ? label.substring(0, 3) : label;
        mix.client.ornithe.ui.Spring sp = keyCapSprings.computeIfAbsent(keyId,
                k -> new mix.client.ornithe.ui.Spring(pressed ? 1.0F : 0.0F, 560.0F, 38.0F));
        float t = Math.max(0.0F, Math.min(1.0F, sp.target(pressed ? 1.0F : 0.0F).update()));
        int restText = keystrokesChroma
                ? (0xFF000000 | (java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 3000L) / 3000.0F, 0.72F, 1.0F) & 0x00FFFFFF))
                : 0xFFE8EDF6;
        float rad = Math.min(4.5f, Math.max(3.0f, hudCornerRadius));
        drawHudPanel(r, x, y, w, h, false, false);
        if (t > 0.02F) {
            r.roundedRect(x, y, w, h, rad,
                    UiTheme.withAlpha(UiTheme.accent(), Math.round(t * 225.0F)));
        }
        int textCol = UiTheme.blend(restText, UiTheme.onAccent(), t);
        if ("SPACE_DASH".equals(label)) {
            float dashW = Math.min(18.0f, w * 0.32f);
            r.roundedRect(x + (w - dashW) * 0.5f, y + (h - 1.5f) * 0.5f, dashW, 1.5f, 0.75f, textCol);
        } else if (subLabel != null) {
            int subCol = UiTheme.blend(0xFFB4BCCB, UiTheme.onAccent(), t);
            r.smallCentered(label, x + w * 0.5f, y + 2.5f, subCol, false);
            r.smallCentered(subLabel, x + w * 0.5f, y + 9.5f, textCol, false);
        } else {
            r.smallCentered(label, x + w * 0.5f, y + (h - r.smallHeight()) * 0.5f + 0.5f, textCol, false);
        }
    }

    private static String formatCoords(Minecraft mc) {
        if (mc.thePlayer == null) return "XYZ 0 64 0 | N";
        EntityPlayer player = mc.thePlayer;
        BlockPos pos = player.getPosition();
        int idx = MathHelper.floor_double((player.rotationYaw * 8.0F / 360.0F) + 0.5D) & 7;
        return "XYZ " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " | " + CARDINALS[idx];
    }

    private static String formatPing(Minecraft mc) {
        if (mc.isSingleplayer() || mc.thePlayer == null) return "Ping Local";
        NetHandlerPlayClient net = mc.getNetHandler();
        if (net == null) return "Ping --";
        NetworkPlayerInfo info = net.getPlayerInfo(mc.thePlayer.getUniqueID());
        return info == null ? "Ping --" : ("Ping " + info.getResponseTime() + " ms");
    }

    private String formatComboReach() {
        int c = currentCombo();
        String rStr = String.format(Locale.ROOT, "%.2fb", lastReach());
        return c > 0 ? ("Combo " + c + " | " + rStr) : ("No Combo | " + rStr);
    }

    private void drawCompassHud(Minecraft mc, UiRenderer r, int x, int y, int w, int h,
                                boolean selected, boolean hovered, boolean showBg, boolean shadow) {
        if (showBg) r.glassCard(x, y, w, h, 4f, hovered, selected, hudOpacity);
        float yaw = mc.thePlayer != null ? MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw) : 0f;
        float norm = ((yaw % 360f) + 360f) % 360f;
        int centerX = x + w / 2;
        r.pushScissor(x + 3, y, w - 6, h);
        for (int i = 0; i < CARDINALS.length; i++) {
            float targetDeg = i * 45f;
            float diff = targetDeg - norm;
            while (diff > 180f) diff -= 360f;
            while (diff < -180f) diff += 360f;
            float px = centerX + diff * 0.95f;
            if (px < x - 12 || px > x + w + 12) continue;
            boolean major = (i % 2 == 0);
            int color = Math.abs(diff) < 12f ? UiTheme.accent() : (major ? UiTheme.TEXT : UiTheme.TEXT_MUTED);
            if (major) {
                r.textCentered(CARDINALS[i], px, y + 4, color, shadow);
            } else {
                r.smallCentered(CARDINALS[i], px, y + 5, color, shadow);
            }
        }
        r.popScissor();
        r.rect(centerX, y + 1, 1, 3, UiTheme.accent());
        r.rect(centerX, y + h - 4, 1, 3, UiTheme.accent());
    }

    private static String formatSpeed(Minecraft mc) {
        if (mc.thePlayer == null) return "0.00 b/s";
        double dx = mc.thePlayer.posX - mc.thePlayer.prevPosX;
        double dz = mc.thePlayer.posZ - mc.thePlayer.prevPosZ;
        double bps = Math.sqrt(dx * dx + dz * dz) * 20.0D;
        return String.format(Locale.ROOT, "%.2f b/s", bps);
    }

    private static String formatMemory() {
        Runtime rt = Runtime.getRuntime();
        long max = Math.max(1L, rt.maxMemory());
        long used = Math.max(0L, rt.totalMemory() - rt.freeMemory());
        int pct = (int) Math.min(100L, (used * 100L) / max);
        long usedMb = used / (1024L * 1024L);
        return "Mem " + pct + "% (" + usedMb + " MB)";
    }

    private static String formatServerIp(Minecraft mc) {
        if (mc.isSingleplayer() || mc.getCurrentServerData() == null) return "Singleplayer";
        String ip = mc.getCurrentServerData().serverIP;
        return (ip == null || ip.trim().isEmpty()) ? "Multiplayer" : ip.trim();
    }

    private static String formatDay(Minecraft mc) {
        if (mc.theWorld == null) return "Day 0";
        long day = Math.max(0L, mc.theWorld.getWorldTime() / 24000L);
        return "Day " + day;
    }

    private static String formatHealth(Minecraft mc) {
        if (mc.thePlayer == null) return "HP 20.0";
        float hp = mc.thePlayer.getHealth();
        float abs = mc.thePlayer.getAbsorptionAmount();
        if (abs > 0.1f) {
            return String.format(Locale.ROOT, "HP %.1f (+%.1f)", hp, abs);
        }
        return String.format(Locale.ROOT, "HP %.1f / %.0f", hp, mc.thePlayer.getMaxHealth());
    }

    private static String formatPlayers(Minecraft mc) {
        if (mc.isSingleplayer() || mc.getNetHandler() == null) return "Players 1";
        Collection<NetworkPlayerInfo> map = mc.getNetHandler().getPlayerInfoMap();
        return "Players " + (map == null ? 1 : map.size());
    }

    private String formatPlaytime() {
        long sec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        return String.format(Locale.ROOT, "Session %02d:%02d:%02d", h, m, s);
    }

    private static String formatPotCount(Minecraft mc) {
        if (mc.thePlayer == null || mc.thePlayer.inventory == null) return "Pots 0";
        int pots = 0;
        for (ItemStack stack : mc.thePlayer.inventory.mainInventory) {
            if (stack == null || stack.getItem() == null) continue;
            if (stack.getItem() == Items.mushroom_stew) {
                pots += stack.stackSize;
            } else if (stack.getItem() instanceof ItemPotion && ItemPotion.isSplash(stack.getMetadata())) {
                List<PotionEffect> effects = Items.potionitem.getEffects(stack);
                if (effects != null) {
                    for (PotionEffect eff : effects) {
                        if (eff.getPotionID() == Potion.heal.id) {
                            pots += stack.stackSize;
                            break;
                        }
                    }
                }
            }
        }
        return "Pots " + pots;
    }

    private static String formatBiome(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return "Biome Plains";
        BlockPos pos = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        Chunk chunk = mc.theWorld.getChunkFromBlockCoords(pos);
        if (chunk == null) return "Biome Unknown";
        return "Biome " + chunk.getBiome(pos, mc.theWorld.getWorldChunkManager()).biomeName;
    }

    private static String formatYaw(Minecraft mc) {
        if (mc.thePlayer == null) return "Yaw 0.0\u00B0 (S)";
        float yaw = MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw);
        int idx = MathHelper.floor_double((mc.thePlayer.rotationYaw * 8.0F / 360.0F) + 0.5D) & 7;
        return String.format(Locale.ROOT, "Yaw %.1f\u00B0 (%s)", yaw, CARDINALS[idx]);
    }

    private static String formatPitch(Minecraft mc) {
        if (mc.thePlayer == null) return "Pitch 0.0\u00B0";
        return String.format(Locale.ROOT, "Pitch %.1f\u00B0", mc.thePlayer.rotationPitch);
    }

    private String formatStopwatch() {
        long elapsed = stopwatchAccumMs + (stopwatchRunning ? (System.currentTimeMillis() - stopwatchLastStartMs) : 0L);
        long mins = elapsed / 60000L;
        long secs = (elapsed % 60000L) / 1000L;
        long tenths = (elapsed % 1000L) / 100L;
        return String.format(Locale.ROOT, "Timer %02d:%02d.%d", mins, secs, tenths);
    }

    private static String formatGameMode(Minecraft mc) {
        if (mc.playerController == null || mc.playerController.getCurrentGameType() == null) return "Mode Survival";
        String n = mc.playerController.getCurrentGameType().getName();
        if (n == null || n.isEmpty()) return "Mode Survival";
        return "Mode " + Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private static String formatPack(Minecraft mc) {
        ResourcePackRepository repo = mc.getResourcePackRepository();
        if (repo != null) {
            List<ResourcePackRepository.Entry> entries = repo.getRepositoryEntries();
            if (entries != null && !entries.isEmpty()) {
                String name = entries.get(entries.size() - 1).getResourcePackName();
                if (name != null && !name.isEmpty()) return "Pack " + name;
            }
        }
        return "Pack Default";
    }

    private static String formatWeather(Minecraft mc) {
        if (mc.theWorld == null) return "Weather Clear";
        if (mc.theWorld.isThundering()) return "Weather Storm";
        if (mc.theWorld.isRaining()) return "Weather Rain";
        return "Weather Clear";
    }

    private static String formatHeldItem(Minecraft mc) {
        if (mc.thePlayer == null) return "Hand Empty";
        ItemStack stack = mc.thePlayer.getHeldItem();
        if (stack == null || stack.getItem() == null) return "Hand Empty";
        return stack.getDisplayName();
    }

    private static String formatTargetBlock(Minecraft mc) {
        if (mc.theWorld == null || mc.objectMouseOver == null
                || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return "Block Air";
        }
        BlockPos pos = mc.objectMouseOver.getBlockPos();
        if (pos == null) return "Block Air";
        return mc.theWorld.getBlockState(pos).getBlock().getLocalizedName();
    }

    private static String formatInventory(Minecraft mc) {
        if (mc.thePlayer == null || mc.thePlayer.inventory == null) return "Inv 0/36";
        int used = 0;
        for (ItemStack s : mc.thePlayer.inventory.mainInventory) {
            if (s != null) used++;
        }
        return "Inv " + used + "/36";
    }

    private boolean hasActiveTarget() {
        return lastTargetEntity != null && !lastTargetEntity.isDead
                && System.currentTimeMillis() - lastHitMs <= 5000L;
    }

    private void drawTargetInfoHud(UiRenderer r, int x, int y, int w, int h,
                                   boolean selected, boolean hovered, boolean editing, boolean showBg, boolean shadow) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityLivingBase target = null;
        if (targetHudFollow && hasActiveTarget()) {
            target = lastTargetEntity;
        } else if (targetHudLook && mc != null && mc.objectMouseOver != null
                && mc.objectMouseOver.entityHit instanceof EntityLivingBase) {
            target = (EntityLivingBase) mc.objectMouseOver.entityHit;
        }

        boolean visible = editing || target != null;
        float pop = Math.max(0.0F, Math.min(1.0F, targetHudSpring.target(visible ? 1.0F : 0.0F).update()));
        if (pop <= 0.04F && !editing) return;

        String name = target != null ? target.getName() : "Target";
        float hp = target != null ? Math.max(0f, target.getHealth()) : 16.5f;
        float maxHp = target != null ? Math.max(1f, target.getMaxHealth()) : 20.0f;
        int armorVal = target != null ? target.getTotalArmorValue() : 14;
        float targetRatio = Math.max(0f, Math.min(1f, hp / maxHp));
        float smoothRatio = Math.max(0f, Math.min(1f, targetHpSpring.target(targetRatio).update()));

        float sc = 0.86F + 0.14F * pop;
        int extraH = (targetHudArmorMode == 2) ? 6 : (targetHudArmorMode == 3 ? 13 : 0);
        int totalH = Math.max(32, h + extraH);
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(x + w * 0.5F, y + totalH * 0.5F, 0.0F);
        net.minecraft.client.renderer.GlStateManager.scale(sc, sc, 1.0F);
        net.minecraft.client.renderer.GlStateManager.translate(-(x + w * 0.5F), -(y + totalH * 0.5F), 0.0F);

        if (showBg) drawHudPanel(r, x, y, w, totalH, hovered, selected);
        /* Grim TargetCard 1:1: Live 3D Full-Body Player Entity Preview on the left */
        EntityLivingBase previewEnt = target != null ? target : (mc != null ? mc.thePlayer : null);
        if (previewEnt != null) {
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            net.minecraft.client.gui.inventory.GuiInventory.drawEntityOnScreen(
                    x + 15, y + totalH - 4, 14, -22.0F, -6.0F, previewEnt);
            net.minecraft.client.renderer.GlStateManager.popMatrix();
            net.minecraft.client.renderer.GlStateManager.disableLighting();
            net.minecraft.client.renderer.GlStateManager.disableDepth();
            net.minecraft.client.renderer.GlStateManager.enableBlend();
            net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            r.playerHead(name, x + 6, y + 6, 16, pop);
        }

        int contentLeft = x + 28;
        int contentW = Math.max(40, w - 34);
        r.text(UiTheme.fit(r, name, contentW - 36, false), contentLeft, y + 4, UiTheme.TEXT, shadow);
        String hpText = targetHudPercent
                ? (Math.round(targetRatio * 100.0f) + "%")
                : String.format(Locale.ROOT, "%.1f", hp);
        if (targetHudArmorMode == 1) {
            hpText = hpText + " | " + armorVal + "A";
        }
        r.smallText(hpText, x + w - 6 - r.smallWidth(hpText), y + 5, UiTheme.accent(), shadow);
        r.roundedRect(contentLeft, y + 17, contentW, 5, 2.5f, 0xFF262B3A);
        r.roundedHGradient(contentLeft, y + 17, Math.max(3, Math.round(contentW * smoothRatio)), 5, 2.5f,
                UiTheme.accent(), UiTheme.accentSecondary());
        if (targetHudArmorMode == 2) {
            float armRatio = Math.max(0f, Math.min(1f, armorVal / 20.0f));
            r.roundedRect(contentLeft, y + 25, contentW, 3, 1.5f, 0xFF262B3A);
            r.roundedRect(contentLeft, y + 25, Math.max(2, Math.round(contentW * armRatio)), 3, 1.5f, 0xFF60A5FA);
        } else if (targetHudArmorMode == 3 && mc != null && mc.getRenderItem() != null) {
            /* Grim TargetCard Armor Display Mode: Icon (renders real armor pieces) */
            net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
            int ix = contentLeft;
            int iy = y + 24;
            for (int slot = 3; slot >= 0; slot--) {
                ItemStack piece = (target instanceof EntityPlayer)
                        ? ((EntityPlayer) target).inventory.armorItemInSlot(slot)
                        : (target != null ? target.getEquipmentInSlot(slot + 1) : null);
                if (piece != null) {
                    net.minecraft.client.renderer.GlStateManager.pushMatrix();
                    net.minecraft.client.renderer.GlStateManager.translate(ix, iy, 0.0F);
                    net.minecraft.client.renderer.GlStateManager.scale(0.68F, 0.68F, 1.0F);
                    mc.getRenderItem().renderItemAndEffectIntoGUI(piece, 0, 0);
                    net.minecraft.client.renderer.GlStateManager.popMatrix();
                    ix += 13;
                }
            }
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        }
        net.minecraft.client.renderer.GlStateManager.popMatrix();
    }

    /**
     * Grim 1:1 ScoreboardPanel (ported from {@code ScoreboardPanel.java}):
     * replaces vanilla sidebar with a sleek rounded Grim charcoal/Liquid Glass card,
     * centered 14px title row, clean left/right rows, respecting Clean Scoreboard.
     */
    public void drawGrimScoreboard(Minecraft mc, net.minecraft.scoreboard.ScoreObjective objective,
                                   net.minecraft.client.gui.ScaledResolution sr) {
        if (mc == null || objective == null || objective.getScoreboard() == null) return;
        /* Rebuilding rows (sorted scores, team formatting, glyph measurement) every
           frame is pure GC pressure: scoreboards change far slower than 250 ms. */
        long nowMs = System.currentTimeMillis();
        if (objective != scoreboardCacheObjective || nowMs - scoreboardCacheMs >= 250L) {
            rebuildScoreboardCache(objective);
        }
        if (scoreboardCacheRows == 0) return;

        int padX = 7;
        int titleH = 14;
        int rowH = 10;
        int boxW = scoreboardCacheMaxW + padX * 2;
        int boxH = titleH + scoreboardCacheRows * rowH + 6;
        int x = sr.getScaledWidth() - boxW - 6;
        int y = (sr.getScaledHeight() - boxH) / 2;

        if (UiTheme.inGameShaders() && UiTheme.surfaceStyle() != UiTheme.STYLE_SOLID) {
            renderer.setScissorTransform(0.0F, 0.0F, 1.0F);
            renderer.captureBackdrop();
        }
        drawHudPanel(renderer, x, y, boxW, boxH, false, false);
        int titleW = measureFormattedSmall(renderer, scoreboardCacheTitle);
        drawFormattedSmall(renderer, scoreboardCacheTitle, x + (boxW - titleW) * 0.5F, y + 4.0F, 0xFFFFFFFF);
        float curY = y + titleH + 2.0F;
        for (int i = 0; i < scoreboardCacheRows; i++) {
            drawFormattedSmall(renderer, scoreboardCacheLefts.get(i), x + padX, curY, 0xFFE8ECF6);
            String num = scoreboardCacheRights.get(i);
            if (!num.isEmpty()) {
                int nw = renderer.smallWidth(num);
                renderer.smallText(num, x + boxW - padX - nw, curY, 0xFFFF5555, false);
            }
            curY += rowH;
        }
        net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void rebuildScoreboardCache(net.minecraft.scoreboard.ScoreObjective objective) {
        net.minecraft.scoreboard.Scoreboard sb = objective.getScoreboard();
        java.util.Collection<net.minecraft.scoreboard.Score> all = sb.getSortedScores(objective);
        java.util.List<net.minecraft.scoreboard.Score> rows = new ArrayList<>();
        for (net.minecraft.scoreboard.Score s : all) {
            if (s.getPlayerName() != null && !s.getPlayerName().startsWith("#")) {
                rows.add(s);
            }
        }
        if (rows.size() > 15) {
            rows = rows.subList(rows.size() - 15, rows.size());
        }

        boolean hideNums = isEnabled(Module.HIDE_SCOREBOARD_NUMS);
        String title = objective.getDisplayName();
        int maxW = measureFormattedSmall(renderer, title);
        List<String> lefts = new ArrayList<>(rows.size());
        List<String> rights = new ArrayList<>(rows.size());
        for (int i = rows.size() - 1; i >= 0; i--) {
            net.minecraft.scoreboard.Score sc = rows.get(i);
            net.minecraft.scoreboard.ScorePlayerTeam team = sb.getPlayersTeam(sc.getPlayerName());
            String line = net.minecraft.scoreboard.ScorePlayerTeam.formatPlayerName(team, sc.getPlayerName());
            String num = hideNums ? "" : String.valueOf(sc.getScorePoints());
            lefts.add(line);
            rights.add(num);
            int rw = measureFormattedSmall(renderer, line) + (num.isEmpty() ? 0 : (10 + renderer.smallWidth(num)));
            if (rw > maxW) maxW = rw;
        }
        scoreboardCacheObjective = objective;
        scoreboardCacheMs = System.currentTimeMillis();
        scoreboardCacheRows = rows.size();
        scoreboardCacheTitle = title;
        scoreboardCacheLefts = lefts;
        scoreboardCacheRights = rights;
        scoreboardCacheMaxW = maxW;
    }

    private static final int[] MC_COLOR_TABLE = {
            0xFF000000, 0xFF0000AA, 0xFF00AA00, 0xFF00AAAA,
            0xFFAA0000, 0xFFAA00AA, 0xFFFFAA00, 0xFFAAAAAA,
            0xFF555555, 0xFF5555FF, 0xFF55FF55, 0xFF55FFFF,
            0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55, 0xFFFFFFFF
    };

    private static int measureFormattedSmall(UiRenderer r, String s) {
        if (s == null || s.isEmpty()) return 0;
        StringBuilder plain = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00A7' && i + 1 < s.length()) { i++; continue; }
            plain.append(c);
        }
        return r.smallWidth(plain.toString());
    }

    private static void drawFormattedSmall(UiRenderer r, String s, float x, float y, int defaultArgb) {
        if (s == null || s.isEmpty()) return;
        int curCol = defaultArgb;
        float penX = x;
        StringBuilder seg = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00A7' && i + 1 < s.length()) {
                if (seg.length() > 0) {
                    String part = seg.toString();
                    r.smallText(part, penX, y, curCol, false);
                    penX += r.smallWidth(part);
                    seg.setLength(0);
                }
                char code = Character.toLowerCase(s.charAt(++i));
                int idx = "0123456789abcdef".indexOf(code);
                if (idx >= 0) curCol = MC_COLOR_TABLE[idx];
                else if (code == 'r') curCol = defaultArgb;
            } else {
                seg.append(c);
            }
        }
        if (seg.length() > 0) {
            r.smallText(seg.toString(), penX, y, curCol, false);
        }
    }

    private List<String> collectArrayList() {
        List<String> list = new ArrayList<>();
        for (Module m : Module.values()) {
            if (!m.hudWidget && isMenuVisible(m) && isEnabled(m)) {
                list.add(m.label);
            }
        }
        list.sort((a, b) -> Integer.compare(renderer.smallWidth(b), renderer.smallWidth(a)));
        if (list.size() > 10) return list.subList(0, 10);
        return list;
    }

    private void drawArrayListHud(UiRenderer r, int x, int y, int w, int h,
                                  boolean selected, boolean hovered, boolean showBg, boolean shadow) {
        List<String> items = collectArrayList();
        if (items.isEmpty()) return;
        boolean alignRight = (x + w * 0.5f) > (r.width() * 0.5f);
        float rowH = 13.5f;
        float gap = 2.0f;
        float cy = y;
        long nowMs = System.currentTimeMillis();
        for (int i = 0; i < items.size(); i++) {
            String item = items.get(i);
            int tw = r.smallWidth(item);
            float pillW = tw + 14.0f;
            float px = alignRight ? (x + w - pillW) : x;
            /* Grim FeatureList 1:1 rounded capsule pill per module + flowing accent gradient */
            if (showBg) {
                drawHudPanel(r, px, cy, pillW, rowH, hovered, selected);
            }
            float phase = ((nowMs % 3200L) / 3200.0f + i * 0.08f) % 1.0f;
            float wave = 0.5f + 0.5f * (float) Math.sin(phase * Math.PI * 2.0);
            int textCol = UiTheme.blend(UiTheme.accent(), UiTheme.accentSecondary(), wave);
            r.smallText(item, px + 7.0f, cy + (rowH - r.smallHeight()) * 0.5f + 0.5f, textCol, shadow);
            cy += rowH + gap;
        }
    }

    private static String formatHorse(Minecraft mc) {
        if (mc.thePlayer != null && mc.thePlayer.ridingEntity instanceof EntityHorse) {
            EntityHorse horse = (EntityHorse) mc.thePlayer.ridingEntity;
            double speed = horse.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue() * 43.17D;
            double jump = horse.getHorseJumpStrength();
            double jumpBlocks = -0.1817584952D * jump * jump * jump + 3.689713992D * jump * jump + 2.128599134D * jump - 0.343930367D;
            return String.format(Locale.ROOT, "Horse %.1fb/s | %.1fm", speed, jumpBlocks);
        }
        return "Horse None";
    }

    private String formatPlayerDisplay(Minecraft mc) {
        if (isEnabled(Module.NAME_PROTECT)) return "MixPlayer";
        if (mc.getSession() != null && mc.getSession().getUsername() != null) return mc.getSession().getUsername();
        return "Player";
    }

    private String formatSessionInfo() {
        return "Hits " + sessionHits + " | Best " + maxComboCount + "x";
    }

    private String formatJumpReset() {
        return (System.currentTimeMillis() - lastHurtMs < 350L) ? "JUMP NOW!" : "Jump Reset Ready";
    }

    private String formatFps() {
        int raw = Minecraft.getDebugFPS();
        int shown = isEnabled(Module.FPS_SPOOFER) ? Math.round(raw * fpsMultiplier) : raw;
        return "FPS " + shown;
    }

    private void drawBossHealthHud(UiRenderer r, int x, int y, int w, int h,
                                   boolean selected, boolean hovered, boolean editing, boolean showBg, boolean shadow) {
        String name = (BossStatus.bossName != null && BossStatus.statusBarTime > 0) ? BossStatus.bossName : "Ender Dragon";
        float ratio = (BossStatus.bossName != null && BossStatus.statusBarTime > 0) ? Math.max(0f, Math.min(1f, BossStatus.healthScale)) : 0.72f;
        if (BossStatus.bossName == null || BossStatus.statusBarTime <= 0) {
            if (!editing) return;
        }
        if (showBg) r.glassCard(x, y, w, h, 4f, hovered, selected, hudOpacity);
        r.smallCentered(name, x + w / 2f, y + 3, UiTheme.TEXT, shadow);
        int barW = w - 12;
        r.roundedRect(x + 6, y + 13, barW, 4, 2f, 0xFF262B3A);
        r.roundedRect(x + 6, y + 13, Math.max(3, Math.round(barW * ratio)), 4, 2f, UiTheme.accent());
    }

    private void drawMouseStrokesHud(UiRenderer r, int x, int y, int w, int h,
                                     boolean selected, boolean hovered, boolean showBg) {
        if (showBg) r.glassCard(x, y, w, h, 5f, hovered, selected, hudOpacity);
        int cx = x + w / 2;
        int cy = y + h / 2;
        r.rect(cx, y + 5, 1, h - 10, 0x22FFFFFF);
        r.rect(x + 5, cy, w - 10, 1, 0x22FFFFFF);
        int dx = Math.round(cx + mouseStrokeX) - 3;
        int dy = Math.round(cy + mouseStrokeY) - 3;
        r.roundedRect(dx, dy, 6, 6, 3f, UiTheme.accent());
    }

    private static String formatAppleSkin(Minecraft mc) {
        if (mc.thePlayer == null || mc.thePlayer.getFoodStats() == null) return "Food 20 | Sat 5.0";
        int food = mc.thePlayer.getFoodStats().getFoodLevel();
        float sat = mc.thePlayer.getFoodStats().getSaturationLevel();
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held != null && held.getItem() instanceof ItemFood) {
            int heal = ((ItemFood) held.getItem()).getHealAmount(held);
            return String.format(Locale.ROOT, "Food %d (+%d) | Sat %.1f", food, heal, sat);
        }
        return String.format(Locale.ROOT, "Food %d | Sat %.1f", food, sat);
    }

    private static boolean isGodbridgeAligned(Minecraft mc) {
        if (mc.thePlayer == null) return false;
        float pitch = mc.thePlayer.rotationPitch;
        float yawMod = Math.abs(MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw)) % 90.0f;
        return pitch >= 74.0f && pitch <= 83.0f && Math.abs(yawMod - 45.0f) <= 6.5f;
    }

    private static String formatGodbridge(Minecraft mc) {
        if (mc.thePlayer == null) return "Bridge 0.0\u00B0";
        float pitch = mc.thePlayer.rotationPitch;
        return isGodbridgeAligned(mc)
                ? String.format(Locale.ROOT, "Bridge OK (%.1f\u00B0)", pitch)
                : String.format(Locale.ROOT, "Bridge %.1f\u00B0", pitch);
    }

    private static String formatBedwarsRes(Minecraft mc) {
        int iron = 0, gold = 0, dia = 0, em = 0;
        if (mc.thePlayer != null && mc.thePlayer.inventory != null) {
            for (ItemStack s : mc.thePlayer.inventory.mainInventory) {
                if (s == null || s.getItem() == null) continue;
                if (s.getItem() == Items.iron_ingot) iron += s.stackSize;
                else if (s.getItem() == Items.gold_ingot) gold += s.stackSize;
                else if (s.getItem() == Items.diamond) dia += s.stackSize;
                else if (s.getItem() == Items.emerald) em += s.stackSize;
            }
        }
        return "BW Fe:" + iron + " Au:" + gold + " Di:" + dia + " Em:" + em;
    }

    private static String formatBridgeHeight(Minecraft mc) {
        int y = mc.thePlayer != null ? (int) Math.floor(mc.thePlayer.posY) : 64;
        return "Height Y " + y + " / 100";
    }

    private static String formatXpLevel(Minecraft mc) {
        if (mc.thePlayer == null) return "XP Lv 0 (0%)";
        int pct = Math.max(0, Math.min(100, Math.round(mc.thePlayer.experience * 100.0f)));
        return "XP Lv " + mc.thePlayer.experienceLevel + " (" + pct + "%)";
    }

    private static String formatEntityCounter(Minecraft mc) {
        if (mc.theWorld == null) return "E: 0";
        return "E: " + mc.theWorld.loadedEntityList.size();
    }

    private static String formatCCounter(Minecraft mc) {
        if (mc.renderGlobal == null) return "C: 0";
        String dbg = mc.renderGlobal.getDebugInfoRenders();
        if (dbg != null && dbg.startsWith("C: ")) {
            int sp = dbg.indexOf(' ', 3);
            if (sp > 3) return dbg.substring(0, sp);
        }
        return "C: " + (mc.gameSettings != null ? mc.gameSettings.renderDistanceChunks : 8) + "ch";
    }

    private String formatFrameTime() {
        return String.format(Locale.ROOT, "Frame %.1fms", smoothedFrameMs);
    }

    private static String formatTps(Minecraft mc) {
        return mc.isSingleplayer() ? "TPS 20.0" : "TPS 20.0";
    }

    private static String formatFacingAxis(Minecraft mc) {
        if (mc.thePlayer == null) return "Facing South (+Z)";
        float yaw = MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw);
        if (yaw >= -45 && yaw < 45) return "Facing South (+Z)";
        if (yaw >= 45 && yaw < 135) return "Facing West (-X)";
        if (yaw >= -135 && yaw < -45) return "Facing East (+X)";
        return "Facing North (-Z)";
    }

    private String formatInGameTime(Minecraft mc) {
        long t = mc.theWorld != null ? (mc.theWorld.getWorldTime() % 24000L) : 6000L;
        int totalMin = (int) (((t + 6000L) % 24000L) * 1440L / 24000L);
        int h24 = (totalMin / 60) % 24;
        int min = totalMin % 60;
        if (clock24Hour) return String.format(Locale.ROOT, "World %02d:%02d", h24, min);
        int h12 = h24 % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.ROOT, "World %d:%02d %s", h12, min, h24 >= 12 ? "PM" : "AM");
    }

    private static String formatBlockAbove(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return "Above Open Sky";
        BlockPos pos = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + 2.2D, mc.thePlayer.posZ);
        net.minecraft.block.Block blk = mc.theWorld.getBlockState(pos).getBlock();
        if (blk == null || blk == net.minecraft.init.Blocks.air) return "Above Open Sky";
        return "Above " + blk.getLocalizedName();
    }

    private static String formatChunkCoords(Minecraft mc) {
        if (mc.thePlayer == null) return "Chunk 0, 0";
        return "Chunk " + (MathHelper.floor_double(mc.thePlayer.posX) >> 4) + ", " + (MathHelper.floor_double(mc.thePlayer.posZ) >> 4);
    }

    private static String formatLightLevel(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return "Light 15";
        BlockPos pos = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        int combined = mc.theWorld.getLight(pos);
        return "Light " + combined;
    }

    private static String formatItemCount(Minecraft mc, net.minecraft.item.Item item, String label) {
        int count = 0;
        if (mc.thePlayer != null && mc.thePlayer.inventory != null) {
            for (ItemStack s : mc.thePlayer.inventory.mainInventory) {
                if (s != null && s.getItem() == item) count += s.stackSize;
            }
        }
        return label + " " + count;
    }

    private static String formatItemLore(Minecraft mc) {
        if (mc.thePlayer == null || mc.thePlayer.getHeldItem() == null) return "Lore Empty Hand";
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held.isItemEnchanted()) {
            return "Lore " + held.getDisplayName() + " (Ench)";
        }
        return "Lore " + held.getDisplayName();
    }

    private static String formatServerBrand(Minecraft mc) {
        if (mc.thePlayer != null && mc.thePlayer.getClientBrand() != null && !mc.thePlayer.getClientBrand().isEmpty()) {
            String b = mc.thePlayer.getClientBrand();
            int sp = b.indexOf(' ');
            return "Brand " + (sp > 0 ? b.substring(0, sp) : b);
        }
        return mc.isSingleplayer() ? "Brand Integrated" : "Brand Vanilla";
    }

    private static String formatSaturation(Minecraft mc) {
        if (mc.thePlayer == null) return "Sat 20.0";
        return String.format(Locale.ROOT, "Sat %.1f", mc.thePlayer.getFoodStats().getSaturationLevel());
    }

    private String formatPearlCooldown() {
        long rem = 16000L - (System.currentTimeMillis() - lastPearlThrowMs);
        if (rem <= 0L) return "Pearl Ready";
        return String.format(Locale.ROOT, "Pearl %.1fs", rem / 1000.0f);
    }

    private String formatSessionKdr() {
        float kdr = sessionDeaths == 0 ? (float) sessionKills : (float) sessionKills / (float) sessionDeaths;
        return String.format(Locale.ROOT, "K/D %d/%d (%.2f)", sessionKills, sessionDeaths, kdr);
    }

    private static String formatHeadingDeg(Minecraft mc) {
        if (mc.thePlayer == null) return "Yaw 0.0\u00B0";
        float deg = ((mc.thePlayer.rotationYaw % 360.0f) + 360.0f) % 360.0f;
        return String.format(Locale.ROOT, "Yaw %.1f\u00B0", deg);
    }

    private static String formatArmorPoints(Minecraft mc) {
        int pts = mc.thePlayer != null ? mc.thePlayer.getTotalArmorValue() : 0;
        return "Armor " + pts + "/20";
    }

    private static boolean hasNonAscii(String s) {
        return !mix.client.ornithe.ui.GlFontRenderer.supportsText(s);
    }

    private static int measureUnicodeText(Minecraft mc, UiRenderer r, String s, boolean small) {
        if (s == null || s.isEmpty()) return 0;
        if (hasNonAscii(s) && mc != null && mc.fontRendererObj != null) {
            return Math.round(mc.fontRendererObj.getStringWidth(s) * (small ? 0.85f : 1.0f));
        }
        return small ? r.smallWidth(s) : r.textWidth(s);
    }

    private static String trimUnicodeText(Minecraft mc, UiRenderer r, String s, int maxW, boolean small) {
        if (s == null) return "";
        if (measureUnicodeText(mc, r, s, small) <= maxW) return s;
        int end = s.length();
        while (end > 1 && measureUnicodeText(mc, r, s.substring(0, end) + "..", small) > maxW) end--;
        return s.substring(0, Math.max(1, end)) + "..";
    }

    private static void drawUnicodeText(Minecraft mc, UiRenderer r, String s, float x, float y, int color, boolean shadow, boolean small) {
        if (s == null || s.isEmpty()) return;
        if (hasNonAscii(s) && mc != null && mc.fontRendererObj != null) {
            if (small) {
                net.minecraft.client.renderer.GlStateManager.pushMatrix();
                net.minecraft.client.renderer.GlStateManager.translate(x, y, 0.0f);
                net.minecraft.client.renderer.GlStateManager.scale(0.85f, 0.85f, 1.0f);
                mc.fontRendererObj.drawString(s, 0.0f, 0.0f, color, shadow);
                net.minecraft.client.renderer.GlStateManager.popMatrix();
            } else {
                mc.fontRendererObj.drawString(s, x, y, color, shadow);
            }
            net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        } else if (small) {
            r.smallText(s, x, y, color, shadow);
        } else {
            r.text(s, x, y, color, shadow);
        }
    }

    private static String formatClockMs(long ms) {
        if (ms < 0L) return "0:00";
        long sec = ms / 1000L;
        return (sec / 60L) + ":" + String.format(Locale.ROOT, "%02d", sec % 60L);
    }

    private void drawMediaPlayerHud(Minecraft mc, UiRenderer r, int x, int y, int w, int h,
                                    boolean selected, boolean hovered, boolean editing, boolean showBg, boolean shadow) {
        if (mediaPlayerStyle == 1 || mediaPlayerStyle == 2) {
            mix.client.ornithe.media.NeonLyricsOverlay.drawGrimCard(
                    mc, r, x, y, w, h,
                    mediaShowCover, mediaShowProgress, mediaIslandLyrics,
                    mediaBarsSynced, selected, hovered, editing, lyricsOffsetMs, hudOpacity);
        }
    }

    private List<String[]> buildGrimInfoPillParts(Minecraft mc) {
        List<String[]> parts = new ArrayList<>();
        int rawFps = Minecraft.getDebugFPS();
        infoPillSmoothFps += (rawFps - infoPillSmoothFps) * 0.14f;
        double rawBps = 0.0D;
        if (mc != null && mc.thePlayer != null) {
            double dx = mc.thePlayer.posX - mc.thePlayer.lastTickPosX;
            double dz = mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ;
            rawBps = Math.sqrt(dx * dx + dz * dz) * 20.0D;
        }
        infoPillSmoothBps += ((float) rawBps - infoPillSmoothBps) * 0.16f;

        if (infoPillFps) parts.add(new String[] { "FPS", String.valueOf(Math.max(0, Math.round(infoPillSmoothFps))) });
        if (infoPillBps) parts.add(new String[] { "BPS", String.format(Locale.ROOT, "%.1f", Math.max(0.0f, infoPillSmoothBps)) });
        if (infoPillPing) {
            int p = -1;
            if (mc != null && mc.thePlayer != null && mc.getNetHandler() != null) {
                net.minecraft.client.network.NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
                if (info != null) p = info.getResponseTime();
            }
            parts.add(new String[] { "Ping", p >= 0 ? (p + "ms") : "Local" });
        }
        if (infoPillCps) parts.add(new String[] { "CPS", leftCps() + "|" + rightCps() });
        if (infoPillCoords && mc != null && mc.thePlayer != null) {
            parts.add(new String[] { "XYZ", (int) Math.floor(mc.thePlayer.posX) + " "
                    + (int) Math.floor(mc.thePlayer.posY) + " " + (int) Math.floor(mc.thePlayer.posZ) });
        }
        if (infoPillServer) {
            String srv = (mc != null && mc.getCurrentServerData() != null && mc.getCurrentServerData().serverIP != null)
                    ? mc.getCurrentServerData().serverIP : "Singleplayer";
            parts.add(new String[] { "", srv });
        }
        if (parts.isEmpty()) {
            parts.add(new String[] { "FPS", String.valueOf(Math.max(0, Math.round(infoPillSmoothFps))) });
        }
        return parts;
    }

    private int measureGrimInfoPillWidth(Minecraft mc, UiRenderer r) {
        List<String[]> parts = buildGrimInfoPillParts(mc);
        int w = 12;
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) w += 10;
            String lbl = parts.get(i)[0];
            String val = parts.get(i)[1];
            if (!lbl.isEmpty()) w += r.smallWidth(lbl) + 3;
            w += r.smallWidth(val);
        }
        return Math.max(44, w);
    }

    private void drawGrimInfoPill(Minecraft mc, UiRenderer r, int x, int y, int w, int h,
                                  boolean selected, boolean hovered, boolean showBg, boolean shadow) {
        if (showBg) {
            drawHudPanel(r, x, y, w, h, hovered, selected);
        }
        List<String[]> parts = buildGrimInfoPillParts(mc);
        float cx = x + 6.0F;
        float ty = y + (h - r.smallHeight()) * 0.5F + 0.5F;
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                r.roundedRect(cx + 3.5F, y + h * 0.5F - 1.0F, 2.0F, 2.0F, 1.0F, 0x55CBD5E1);
                cx += 10.0F;
            }
            String lbl = parts.get(i)[0];
            String val = parts.get(i)[1];
            if (!lbl.isEmpty()) {
                r.smallText(lbl, cx, ty, 0xFF94A3B8, shadow);
                cx += r.smallWidth(lbl) + 3.0F;
            }
            r.smallText(val, cx, ty, 0xFFF5F7FB, shadow);
            cx += r.smallWidth(val);
        }
    }

    private void drawSyncedLyricsHud(Minecraft mc, UiRenderer r, int x, int y, int w, int h,
                                     boolean selected, boolean hovered, boolean editing, boolean showBg, boolean shadow) {
        mix.client.ornithe.media.MediaBridge.TrackState ts = mix.client.ornithe.media.MediaBridge.current();
        List<mix.client.ornithe.media.MediaBridge.LyricLine> lines = mix.client.ornithe.media.MediaBridge.lyrics();
        if (ts == null && !editing) return;
        if (ts != null && lines.isEmpty() && !editing) return;

        if (showBg) r.glassCard(x, y, w, h, 6f, hovered, selected, hudOpacity);

        String prevLine = "";
        String curLine = editing && lines.isEmpty() ? "Synced Lyrics Preview" : "";
        String nextLine = editing && lines.isEmpty() ? "Plays live from Spotify / YouTube..." : "";
        float lineProgress = 0.5f;

        if (ts != null && !lines.isEmpty()) {
            long pos = ts.livePositionMs() + lyricsOffsetMs;
            int idx = -1;
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).timeMs <= pos) idx = i;
                else break;
            }
            if (idx < 0) {
                curLine = lines.get(0).text;
                if (lines.size() > 1) nextLine = lines.get(1).text;
                lineProgress = 0.0f;
            } else {
                if (idx > 0) prevLine = lines.get(idx - 1).text;
                curLine = lines.get(idx).text;
                if (idx + 1 < lines.size()) nextLine = lines.get(idx + 1).text;
                long start = lines.get(idx).timeMs;
                long end = (idx + 1 < lines.size()) ? lines.get(idx + 1).timeMs : (start + 4500L);
                lineProgress = Math.max(0f, Math.min(1f, (pos - start) / (float) Math.max(400L, end - start)));
            }
        }

        int maxW = w - 14;
        if (lyricsMultiLine) {
            if (!prevLine.isEmpty()) {
                String pTrim = trimUnicodeText(mc, r, prevLine, maxW, true);
                int pw = measureUnicodeText(mc, r, pTrim, true);
                drawUnicodeText(mc, r, pTrim, x + (w - pw) * 0.5f, y + 5, 0x70CBD5E1, shadow, true);
            }
            drawKaraokeLine(mc, r, curLine, x, y + 17, w, maxW, lineProgress, shadow);
            if (!nextLine.isEmpty()) {
                String nTrim = trimUnicodeText(mc, r, nextLine, maxW, true);
                int nw = measureUnicodeText(mc, r, nTrim, true);
                drawUnicodeText(mc, r, nTrim, x + (w - nw) * 0.5f, y + 30, 0x88CBD5E1, shadow, true);
            }
        } else {
            drawKaraokeLine(mc, r, curLine, x, y + 5, w, maxW, lineProgress, shadow);
        }
    }

    private void drawKaraokeLine(Minecraft mc, UiRenderer r, String raw, int x, int y, int w, int maxW, float progress, boolean shadow) {
        String trimmed = trimUnicodeText(mc, r, raw, maxW, false);
        int totalW = measureUnicodeText(mc, r, trimmed, false);
        float startX = x + (w - totalW) * 0.5f;
        if (!lyricsKaraoke || trimmed.isEmpty()) {
            drawUnicodeText(mc, r, trimmed, startX, y, 0xFFFFFFFF, shadow, false);
            return;
        }
        int split = Math.max(0, Math.min(trimmed.length(), Math.round(trimmed.length() * progress)));
        String sung = trimmed.substring(0, split);
        String rest = trimmed.substring(split);
        if (!sung.isEmpty()) {
            drawUnicodeText(mc, r, sung, startX, y, UiTheme.accent(), shadow, false);
        }
        if (!rest.isEmpty()) {
            int sungW = measureUnicodeText(mc, r, sung, false);
            drawUnicodeText(mc, r, rest, startX + sungW, y, 0xFFD8DEE9, shadow, false);
        }
    }

    private String formatSprint(Minecraft mc) {
        if (sneakToggled) return "[Sneaking (Toggled)]";
        if (mc.thePlayer != null && mc.thePlayer.isSneaking()) return "[Sneaking]";
        if (isEnabled(Module.TOGGLE_SPRINT)) return "[Sprinting (Toggled)]";
        if (mc.thePlayer != null && mc.thePlayer.isSprinting()) return "[Sprinting]";
        return "[Standing]";
    }

    public String moduleCountLabel() {
        int on = 0;
        int total = 0;
        for (Module module : Module.values()) {
            if (!isMenuVisible(module)) continue;
            total++;
            if (isEnabled(module)) on++;
        }
        return on + "/" + total + " modules";
    }

    public UiRenderer renderer() { return renderer; }

    /* ---------------- Persistence ---------------- */

    private void loadFrom(File file) {
        if (file == null || !file.isFile()) return;
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            props.load(in);
        } catch (Exception error) {
            MixClientOrnithe.LOGGER.warn("[MixClient] could not read {}", file, error);
            return;
        }
        favorites.clear();
        for (Module module : Module.values()) {
            String value = props.getProperty("module." + module.name());
            if (isForced(module)) modules.put(module, true);
            else if (value != null) modules.put(module, Boolean.parseBoolean(value));
            if (parseBool(props.getProperty("fav." + module.name()), false)) favorites.add(module);
            if (module.hudWidget) {
                hudX.put(module, parseInt(props.getProperty("hud." + module.name() + ".x"), module.defaultX, 2, 4000));
                hudY.put(module, parseInt(props.getProperty("hud." + module.name() + ".y"), module.defaultY, 2, 4000));
                hudScale.put(module, parseFloat(props.getProperty("hud." + module.name() + ".scale"), 1.0f, 0.5f, 2.5f));
            }
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.getRenderManager() != null) {
            mc.getRenderManager().setDebugBoundingBox(isEnabled(Module.HITBOX));
        }
        hudBackground = parseBool(props.getProperty("setting.hudBackground"), true);
        UiTheme.setSmoothFont(parseBool(props.getProperty("setting.smoothFont"), true));
        String savedAccent = props.getProperty("setting.accentTheme");
        if (savedAccent != null && !savedAccent.trim().isEmpty()) {
            UiTheme.applyAccent(savedAccent);
        }
        hudTextShadow = parseBool(props.getProperty("setting.hudTextShadow"), false);
        hudOpacity = parseFloat(props.getProperty("setting.hudOpacity"), 0.85f, 0.25f, 1.0f);
        uiSurfaceStyle = UiTheme.STYLE_SOLID;
        UiTheme.setSurfaceStyle(uiSurfaceStyle);
        if (props.getProperty("setting.uiFontStyle") != null) {
            int loadedFont = parseInt(props.getProperty("setting.uiFontStyle"), UiTheme.FONT_GRIM_ROUNDED, 0, 4);
            uiFontStyle = (loadedFont == UiTheme.FONT_MINECRAFT) ? UiTheme.FONT_MINECRAFT : UiTheme.FONT_GRIM_ROUNDED;
            UiTheme.setFontStyle(uiFontStyle);
        } else {
            uiFontStyle = UiTheme.FONT_GRIM_ROUNDED;
            UiTheme.setFontStyle(uiFontStyle);
        }
        menuScale = parseFloat(props.getProperty("setting.menuScale"), 1.0f, 0.65f, 1.35f);
        globalHudScale = parseFloat(props.getProperty("setting.globalHudScale"), 1.0f, 0.50f, 2.00f);
        hudStyle = parseInt(props.getProperty("setting.hudStyle"), 0, 0, 2);
        hudCornerRadius = parseFloat(props.getProperty("setting.hudCornerRadius"), 6.0f, 0.0f, 12.0f);
        zoomStrength = parseFloat(props.getProperty("setting.zoomStrength"), 4.0f, 2.0f, 8.0f);
        zoomSmoothCamera = parseBool(props.getProperty("setting.zoomSmoothCamera"), true);
        zoomSmoothTransition = parseBool(props.getProperty("setting.zoomSmoothTransition"), true);
        zoomScrollAdjust = parseBool(props.getProperty("setting.zoomScrollAdjust"), true);
        zoomHideHand = parseBool(props.getProperty("setting.zoomHideHand"), false);
        zoomHideHud = parseBool(props.getProperty("setting.zoomHideHud"), false);
        toggleSprintAlways = parseBool(props.getProperty("setting.toggleSprintAlways"), true);
        toggleSprintFlyBoost = parseBool(props.getProperty("setting.toggleSprintFlyBoost"), false);
        toggleSprintFlySpeed = parseFloat(props.getProperty("setting.toggleSprintFlySpeed"), 2.0f, 1.2f, 4.0f);
        oldAnimBlockhit = parseBool(props.getProperty("setting.oldAnimBlockhit"), true);
        oldAnimRod = parseBool(props.getProperty("setting.oldAnimRod"), true);
        oldAnimEat = parseBool(props.getProperty("setting.oldAnimEat"), true);
        customWorldTime = parseInt(props.getProperty("setting.customWorldTime"), 6000, 0, 24000);
        fastDaySpeed = parseInt(props.getProperty("setting.fastDaySpeed"), 4, 1, 20);
        crosshairStyle = parseInt(props.getProperty("setting.crosshairStyle"), 0, 0, 3);
        crosshairThickness = parseInt(props.getProperty("setting.crosshairThickness"), 1, 1, 3);
        crosshairOutline = parseBool(props.getProperty("setting.crosshairOutline"), true);
        crosshairDynamicGap = parseBool(props.getProperty("setting.crosshairDynamicGap"), false);
        fullbrightGamma = parseFloat(props.getProperty("setting.fullbrightGamma"), 12.0f, 1.0f, 15.0f);
        keystrokesMouse = parseBool(props.getProperty("setting.keystrokesMouse"), true);
        keystrokesSpace = parseBool(props.getProperty("setting.keystrokesSpace"), true);
        keystrokesCps = parseBool(props.getProperty("setting.keystrokesCps"), true);
        keystrokesChroma = parseBool(props.getProperty("setting.keystrokesChroma"), false);
        dynamicFov = parseBool(props.getProperty("setting.dynamicFov"), true);
        targetHudLook = parseBool(props.getProperty("setting.targetHudLook"), true);
        targetHudFollow = parseBool(props.getProperty("setting.targetHudFollow"), true);
        targetHudPercent = parseBool(props.getProperty("setting.targetHudPercent"), false);
        targetHudArmorMode = parseInt(props.getProperty("setting.targetHudArmorMode"), 1, 0, 3);
        zoomKey = parseInt(props.getProperty("setting.zoomKey"), Keyboard.KEY_C, 1, 255);
        freelookKey = parseInt(props.getProperty("setting.freelookKey"), Keyboard.KEY_LMENU, 1, 255);
        freelookPerspective = parseInt(props.getProperty("setting.freelookPerspective"), 0, 0, 2);
        freelookPressMode = parseInt(props.getProperty("setting.freelookPressMode"), 0, 0, 2);
        freelookHoldThreshold = parseInt(props.getProperty("setting.freelookHoldThreshold"), 300, 50, 1000);
        freelookOnCycleChange = parseInt(props.getProperty("setting.freelookOnCycleChange"), 0, 0, 1);
        freelookSmoothCamera = parseBool(props.getProperty("setting.freelookSmoothCamera"), true);
        freelookSensitivity = parseInt(props.getProperty("setting.freelookSensitivity"), 100, 10, 250);
        freelookCinematic = parseInt(props.getProperty("setting.freelookCinematic"), 0, 0, 100);
        freelookPitchEnabled = parseBool(props.getProperty("setting.freelookPitchEnabled"), true);
        freelookInvertPitch = parseBool(props.getProperty("setting.freelookInvertPitch"), false);
        freelookLockPitch = parseBool(props.getProperty("setting.freelookLockPitch"), true);
        modMenuKey = parseInt(props.getProperty("setting.modMenuKey"), Keyboard.KEY_RSHIFT, 1, 255);
        taplookKey = parseInt(props.getProperty("setting.taplookKey"), Keyboard.KEY_V, 1, 255);
        autoTextKey = parseInt(props.getProperty("setting.autoTextKey"), Keyboard.KEY_G, 1, 255);
        fovScale = parseFloat(props.getProperty("setting.fovScale"), 1.0f, 0.75f, 1.35f);
        farCameraDist = parseFloat(props.getProperty("setting.farCameraDist"), 5.5f, 4.0f, 8.5f);
        heldItemScale = parseFloat(props.getProperty("setting.heldItemScale"), 0.85f, 0.55f, 1.25f);
        fpsMultiplier = parseFloat(props.getProperty("setting.fpsMultiplier"), 2.0f, 1.0f, 5.0f);
        quickSwitchKey = parseInt(props.getProperty("setting.quickSwitchKey"), Keyboard.KEY_R, 1, 255);
        crosshairSize = parseInt(props.getProperty("setting.crosshairSize"), 5, 2, 12);
        crosshairGap = parseInt(props.getProperty("setting.crosshairGap"), 2, 0, 8);
        crosshairDot = parseBool(props.getProperty("setting.crosshairDot"), true);
        crosshairAccent = parseBool(props.getProperty("setting.crosshairAccent"), true);
        worldTimePreset = parseInt(props.getProperty("setting.worldTimePreset"), 1, 0, TIME_LABELS.length - 1);
        weatherPreset = parseInt(props.getProperty("setting.weatherPreset"), 0, 0, WEATHER_LABELS.length - 1);
        hitColorMode = parseInt(props.getProperty("setting.hitColorMode"), 0, 0, HIT_COLOR_LABELS.length - 1);
        hitColorAlpha = parseFloat(props.getProperty("setting.hitColorAlpha"), 0.42f, 0.15f, 0.80f);
        glintColorMode = parseInt(props.getProperty("setting.glintColorMode"), 0, 0, GLINT_LABELS.length - 1);
        mountOpacity = parseFloat(props.getProperty("setting.mountOpacity"), 0.35f, 0.10f, 1.0f);
        droppedItemScale = parseFloat(props.getProperty("setting.droppedItemScale"), 1.25f, 0.60f, 1.80f);
        particleMultiplier = parseInt(props.getProperty("setting.particleMultiplier"), 2, 1, 5);
        chatCoordsKey = parseInt(props.getProperty("setting.chatCoordsKey"), Keyboard.KEY_H, 1, 255);
        quickLobbyKey = parseInt(props.getProperty("setting.quickLobbyKey"), Keyboard.KEY_J, 1, 255);
        vanillaScrollSpeed = parseFloat(props.getProperty("setting.vanillaScrollSpeed"), 1.20f, 0.50f, 2.50f);
        hurtCamScale = parseFloat(props.getProperty("setting.hurtCamScale"), 0.45f, 0.0f, 2.0f);
        noNauseaShake = parseBool(props.getProperty("setting.noNauseaShake"), true);
        mutePortalSound = parseBool(props.getProperty("setting.mutePortalSound"), true);
        muteWeatherSound = parseBool(props.getProperty("setting.muteWeatherSound"), false);
        muteExplosionSound = parseBool(props.getProperty("setting.muteExplosionSound"), false);
        autoWhoCommand = parseBool(props.getProperty("setting.autoWhoCommand"), false);
        blockOverlayColorMode = parseInt(props.getProperty("setting.blockOverlayColorMode"), 0, 0, 5);
        blockOverlayLineWidth = parseFloat(props.getProperty("setting.blockOverlayLineWidth"), 2.5f, 1.0f, 6.0f);
        blockOverlayAlpha = parseFloat(props.getProperty("setting.blockOverlayAlpha"), 0.85f, 0.15f, 1.0f);
        blockOverlayFill = parseBool(props.getProperty("setting.blockOverlayFill"), true);
        blockOverlayFillAlpha = parseFloat(props.getProperty("setting.blockOverlayFillAlpha"), 0.18f, 0.05f, 0.60f);
        blockOverlayAlwaysPass = parseBool(props.getProperty("setting.blockOverlayAlwaysPass"), false);
        blockOverlayChromaSpeed = parseFloat(props.getProperty("setting.blockOverlayChromaSpeed"), 1.0f, 0.25f, 4.0f);
        clock24Hour = parseBool(props.getProperty("setting.clock24Hour"), false);
        guiBlurAlpha = parseFloat(props.getProperty("setting.guiBlurAlpha"), 0.43f, 0.10f, 0.85f);
        damageTintThreshold = parseFloat(props.getProperty("setting.damageTintThreshold"), 0.40f, 0.15f, 0.70f);
        damageTintIntensity = parseFloat(props.getProperty("setting.damageTintIntensity"), 0.65f, 0.20f, 1.0f);
        lowFireOffset = parseFloat(props.getProperty("setting.lowFireOffset"), -0.30f, -0.50f, 0.0f);
        exploitMaxParticles = parseInt(props.getProperty("setting.exploitMaxParticles"), 1000, 200, 5000);
        chatTimestamp24h = parseBool(props.getProperty("setting.chatTimestamp24h"), true);
        screenshotClipboard = parseBool(props.getProperty("setting.screenshotClipboard"), true);
        customTextPreset = parseInt(props.getProperty("setting.customTextPreset"), 0, 0, 3);
        String savedCape = props.getProperty("setting.equippedCapeId");
        equippedCapeId = (savedCape == null || savedCape.trim().isEmpty()) ? "founder_gold" : savedCape.trim();
        String savedWings = props.getProperty("setting.equippedWingsId");
        equippedWingsId = (savedWings == null || savedWings.trim().isEmpty()) ? "founder_gold" : savedWings.trim();
        wingsScale = parseFloat(props.getProperty("setting.wingsScale"), 1.0f, 0.6f, 1.6f);
        clientBadgeStyle = parseInt(props.getProperty("setting.clientBadgeStyle"), 0, 0, 2);
        hitUseCustomRgb = parseBool(props.getProperty("setting.hitUseCustomRgb"), false);
        hitCustomR = parseInt(props.getProperty("setting.hitCustomR"), 255, 0, 255);
        hitCustomG = parseInt(props.getProperty("setting.hitCustomG"), 42, 0, 255);
        hitCustomB = parseInt(props.getProperty("setting.hitCustomB"), 69, 0, 255);
        glintUseCustomRgb = parseBool(props.getProperty("setting.glintUseCustomRgb"), false);
        glintCustomR = parseInt(props.getProperty("setting.glintCustomR"), 138, 0, 255);
        glintCustomG = parseInt(props.getProperty("setting.glintCustomG"), 72, 0, 255);
        glintCustomB = parseInt(props.getProperty("setting.glintCustomB"), 255, 0, 255);
        blockUseCustomRgb = parseBool(props.getProperty("setting.blockUseCustomRgb"), false);
        blockCustomR = parseInt(props.getProperty("setting.blockCustomR"), 255, 0, 255);
        blockCustomG = parseInt(props.getProperty("setting.blockCustomG"), 255, 0, 255);
        blockCustomB = parseInt(props.getProperty("setting.blockCustomB"), 255, 0, 255);
        mediaShowCover = parseBool(props.getProperty("setting.mediaShowCover"), true);
        mediaRotateCover = parseBool(props.getProperty("setting.mediaRotateCover"), true);
        mediaShowProgress = parseBool(props.getProperty("setting.mediaShowProgress"), true);
        mediaPlayPauseKey = parseInt(props.getProperty("setting.mediaPlayPauseKey"), 0, 0, 255);
        mediaNextKey = parseInt(props.getProperty("setting.mediaNextKey"), 0, 0, 255);
        mediaPrevKey = parseInt(props.getProperty("setting.mediaPrevKey"), 0, 0, 255);
        lyricsOffsetMs = parseInt(props.getProperty("setting.lyricsOffsetMs"), 0, -3000, 3000);
        lyricsMultiLine = parseBool(props.getProperty("setting.lyricsMultiLine"), true);
        lyricsKaraoke = parseBool(props.getProperty("setting.lyricsKaraoke"), true);
        mediaPlayerStyle = parseInt(props.getProperty("setting.mediaPlayerStyle"), 2, 0, 2);
        mediaIslandTime = parseBool(props.getProperty("setting.mediaIslandTime"), true);
        mediaIslandPing = parseBool(props.getProperty("setting.mediaIslandPing"), true);
        mediaIslandLyrics = parseBool(props.getProperty("setting.mediaIslandLyrics"), true);
        infoPillFps = parseBool(props.getProperty("setting.infoPillFps"), true);
        infoPillBps = parseBool(props.getProperty("setting.infoPillBps"), true);
        infoPillPing = parseBool(props.getProperty("setting.infoPillPing"), true);
        infoPillCps = parseBool(props.getProperty("setting.infoPillCps"), false);
        infoPillCoords = parseBool(props.getProperty("setting.infoPillCoords"), false);
        infoPillServer = parseBool(props.getProperty("setting.infoPillServer"), false);
        mediaBarsSynced = parseBool(props.getProperty("setting.mediaBarsSynced"), false);
        inGameShaders = parseBool(props.getProperty("setting.inGameShaders"), false);
        UiTheme.setInGameShaders(inGameShaders);
        fastEntityShadows = parseBool(props.getProperty("setting.fastEntityShadows"), true);
        entityCulling = parseBool(props.getProperty("setting.entityCulling"), true);
        entityCullDist = parseFloat(props.getProperty("setting.entityCullDist"), 48.0f, 16.0f, 96.0f);
        particleLimiter = parseBool(props.getProperty("setting.particleLimiter"), true);
        maxParticles = parseInt(props.getProperty("setting.maxParticles"), 300, 50, 1000);
        floatingScreenLyrics = parseBool(props.getProperty("setting.floatingScreenLyrics"), true);
        floatingLyricsScale = parseFloat(props.getProperty("setting.floatingLyricsScale"), 1.15f, 0.60f, 2.00f);
        lyricsPreset = parseInt(props.getProperty("setting.lyricsPreset"), 10, 0, 10);
        lyricsHudSpot = parseInt(props.getProperty("setting.lyricsHudSpot"), 0, 0, 4);
        lyricsLayoutMode = parseInt(props.getProperty("setting.lyricsLayoutMode"), 2, 0, 2);
        lyricsAppearAnim = parseInt(props.getProperty("setting.lyricsAppearAnim"), 1, 0, 4);
        lyricsIdleAnim = parseInt(props.getProperty("setting.lyricsIdleAnim"), 0, 0, 4);
        lyricsColorMode = parseInt(props.getProperty("setting.lyricsColorMode"), 0, 0, 3);
        lyricsAccentPalette = parseInt(props.getProperty("setting.lyricsAccentPalette"), 0, 0, 9);
        lyricsGlowMode = parseInt(props.getProperty("setting.lyricsGlowMode"), 0, 0, 2);
        lyricsUppercase = parseBool(props.getProperty("setting.lyricsUppercase"), true);
        lyricsDropShadow = parseBool(props.getProperty("setting.lyricsDropShadow"), true);
        lyricsOutline = parseBool(props.getProperty("setting.lyricsOutline"), false);
        lyricsSparkle = parseBool(props.getProperty("setting.lyricsSparkle"), false);
        lyricsAlternateSides = parseBool(props.getProperty("setting.lyricsAlternateSides"), false);
        minimapZoom = parseInt(props.getProperty("setting.minimapZoom"), 2, 1, 3);
        scriptHudPreset = parseInt(props.getProperty("setting.scriptHudPreset"), 0, 0, SCRIPT_TEMPLATES.length - 1);
        chatTranslateLang = parseInt(props.getProperty("setting.chatTranslateLang"), 0, 0, TR_LANG_CODES.length - 1);
        tabNumericPing = parseBool(props.getProperty("setting.tabNumericPing"), true);
        tabHideHeaderFooter = parseBool(props.getProperty("setting.tabHideHeaderFooter"), false);
        nametagBgMode = parseInt(props.getProperty("setting.nametagBgMode"), 0, 0, NAMETAG_BG_LABELS.length - 1);
        nametagShadow = parseBool(props.getProperty("setting.nametagShadow"), false);
        inventoryCleanBg = parseBool(props.getProperty("setting.inventoryCleanBg"), true);
        discordShowServer = parseBool(props.getProperty("setting.discordShowServer"), true);
        mechvibesProfile = parseInt(props.getProperty("setting.mechvibesProfile"), 0, 0, MECH_PROFILES.length - 1);
        mechvibesVolume = parseFloat(props.getProperty("setting.mechvibesVolume"), 0.55f, 0.05f, 1.0f);
        rawInputScale = parseFloat(props.getProperty("setting.rawInputScale"), 1.0f, 0.50f, 2.00f);
        webBrowserKey = parseInt(props.getProperty("setting.webBrowserKey"), Keyboard.KEY_B, 0, 255);
        viaVersionPreset = parseInt(props.getProperty("setting.viaVersionPreset"), 0, 0, VIA_LABELS.length - 1);
        spoofBrandPreset = parseInt(props.getProperty("setting.spoofBrandPreset"), 0, 0, BRAND_LABELS.length - 1);
        skinProtectSteve = parseBool(props.getProperty("setting.skinProtectSteve"), true);
        skinProtectAll = parseBool(props.getProperty("setting.skinProtectAll"), false);
        quickPlayKey = parseInt(props.getProperty("setting.quickPlayKey"), Keyboard.KEY_P, 0, 255);
        minemenAutoGf = parseBool(props.getProperty("setting.minemenAutoGf"), true);
        colorSaturationStrength = parseFloat(props.getProperty("setting.colorSaturationStrength"), 1.25f, 1.0f, 1.8f);
        motionBlurStrength = parseFloat(props.getProperty("setting.motionBlurStrength"), 0.45f, 0.10f, 1.0f);
        uhcOverlayScale = parseFloat(props.getProperty("setting.uhcOverlayScale"), 1.80f, 1.2f, 2.5f);
        overlayTintAlpha = parseFloat(props.getProperty("setting.overlayTintAlpha"), 0.08f, 0.0f, 0.40f);
    }

    private void save() {
        if (config == null) return;
        Properties props = new Properties();
        for (Module module : Module.values()) {
            props.setProperty("module." + module.name(), Boolean.toString(isEnabled(module)));
            if (favorites.contains(module)) props.setProperty("fav." + module.name(), "true");
            if (module.hudWidget) {
                props.setProperty("hud." + module.name() + ".x", Integer.toString(widgetX(module)));
                props.setProperty("hud." + module.name() + ".y", Integer.toString(widgetY(module)));
                props.setProperty("hud." + module.name() + ".scale", String.format(Locale.ROOT, "%.2f", widgetScale(module)));
            }
        }
        props.setProperty("setting.hudBackground", Boolean.toString(hudBackground));
        props.setProperty("setting.smoothFont", Boolean.toString(UiTheme.smoothFont()));
        props.setProperty("setting.accentTheme", UiTheme.accentId());
        props.setProperty("setting.hudTextShadow", Boolean.toString(hudTextShadow));
        props.setProperty("setting.hudOpacity", String.format(Locale.ROOT, "%.2f", hudOpacity));
        props.setProperty("setting.uiSurfaceStyle", Integer.toString(uiSurfaceStyle));
        props.setProperty("setting.uiFontStyle", Integer.toString(uiFontStyle));
        props.setProperty("setting.menuScale", String.format(Locale.ROOT, "%.2f", menuScale));
        props.setProperty("setting.globalHudScale", String.format(Locale.ROOT, "%.2f", globalHudScale));
        props.setProperty("setting.hudStyle", Integer.toString(hudStyle));
        props.setProperty("setting.hudCornerRadius", String.format(Locale.ROOT, "%.1f", hudCornerRadius));
        props.setProperty("setting.zoomStrength", String.format(Locale.ROOT, "%.2f", zoomStrength));
        props.setProperty("setting.zoomSmoothCamera", Boolean.toString(zoomSmoothCamera));
        props.setProperty("setting.zoomSmoothTransition", Boolean.toString(zoomSmoothTransition));
        props.setProperty("setting.zoomScrollAdjust", Boolean.toString(zoomScrollAdjust));
        props.setProperty("setting.zoomHideHand", Boolean.toString(zoomHideHand));
        props.setProperty("setting.zoomHideHud", Boolean.toString(zoomHideHud));
        props.setProperty("setting.toggleSprintAlways", Boolean.toString(toggleSprintAlways));
        props.setProperty("setting.toggleSprintFlyBoost", Boolean.toString(toggleSprintFlyBoost));
        props.setProperty("setting.toggleSprintFlySpeed", String.format(Locale.ROOT, "%.1f", toggleSprintFlySpeed));
        props.setProperty("setting.oldAnimBlockhit", Boolean.toString(oldAnimBlockhit));
        props.setProperty("setting.oldAnimRod", Boolean.toString(oldAnimRod));
        props.setProperty("setting.oldAnimEat", Boolean.toString(oldAnimEat));
        props.setProperty("setting.customWorldTime", Integer.toString(customWorldTime));
        props.setProperty("setting.fastDaySpeed", Integer.toString(fastDaySpeed));
        props.setProperty("setting.crosshairStyle", Integer.toString(crosshairStyle));
        props.setProperty("setting.crosshairThickness", Integer.toString(crosshairThickness));
        props.setProperty("setting.crosshairOutline", Boolean.toString(crosshairOutline));
        props.setProperty("setting.crosshairDynamicGap", Boolean.toString(crosshairDynamicGap));
        props.setProperty("setting.fullbrightGamma", String.format(Locale.ROOT, "%.1f", fullbrightGamma));
        props.setProperty("setting.keystrokesMouse", Boolean.toString(keystrokesMouse));
        props.setProperty("setting.keystrokesSpace", Boolean.toString(keystrokesSpace));
        props.setProperty("setting.keystrokesCps", Boolean.toString(keystrokesCps));
        props.setProperty("setting.keystrokesChroma", Boolean.toString(keystrokesChroma));
        props.setProperty("setting.dynamicFov", Boolean.toString(dynamicFov));
        props.setProperty("setting.targetHudLook", Boolean.toString(targetHudLook));
        props.setProperty("setting.targetHudFollow", Boolean.toString(targetHudFollow));
        props.setProperty("setting.targetHudPercent", Boolean.toString(targetHudPercent));
        props.setProperty("setting.targetHudArmorMode", Integer.toString(targetHudArmorMode));
        props.setProperty("setting.zoomKey", Integer.toString(zoomKey));
        props.setProperty("setting.freelookKey", Integer.toString(freelookKey));
        props.setProperty("setting.freelookPerspective", Integer.toString(freelookPerspective));
        props.setProperty("setting.freelookPressMode", Integer.toString(freelookPressMode));
        props.setProperty("setting.freelookHoldThreshold", Integer.toString(freelookHoldThreshold));
        props.setProperty("setting.freelookOnCycleChange", Integer.toString(freelookOnCycleChange));
        props.setProperty("setting.freelookSmoothCamera", Boolean.toString(freelookSmoothCamera));
        props.setProperty("setting.freelookSensitivity", Integer.toString(freelookSensitivity));
        props.setProperty("setting.freelookCinematic", Integer.toString(freelookCinematic));
        props.setProperty("setting.freelookPitchEnabled", Boolean.toString(freelookPitchEnabled));
        props.setProperty("setting.freelookInvertPitch", Boolean.toString(freelookInvertPitch));
        props.setProperty("setting.freelookLockPitch", Boolean.toString(freelookLockPitch));
        props.setProperty("setting.modMenuKey", Integer.toString(modMenuKey));
        props.setProperty("setting.taplookKey", Integer.toString(taplookKey));
        props.setProperty("setting.autoTextKey", Integer.toString(autoTextKey));
        props.setProperty("setting.fovScale", String.format(Locale.ROOT, "%.2f", fovScale));
        props.setProperty("setting.farCameraDist", String.format(Locale.ROOT, "%.1f", farCameraDist));
        props.setProperty("setting.heldItemScale", String.format(Locale.ROOT, "%.2f", heldItemScale));
        props.setProperty("setting.fpsMultiplier", String.format(Locale.ROOT, "%.1f", fpsMultiplier));
        props.setProperty("setting.quickSwitchKey", Integer.toString(quickSwitchKey));
        props.setProperty("setting.crosshairSize", Integer.toString(crosshairSize));
        props.setProperty("setting.crosshairGap", Integer.toString(crosshairGap));
        props.setProperty("setting.crosshairDot", Boolean.toString(crosshairDot));
        props.setProperty("setting.crosshairAccent", Boolean.toString(crosshairAccent));
        props.setProperty("setting.worldTimePreset", Integer.toString(worldTimePreset));
        props.setProperty("setting.weatherPreset", Integer.toString(weatherPreset));
        props.setProperty("setting.hitColorMode", Integer.toString(hitColorMode));
        props.setProperty("setting.hitColorAlpha", String.format(Locale.ROOT, "%.2f", hitColorAlpha));
        props.setProperty("setting.glintColorMode", Integer.toString(glintColorMode));
        props.setProperty("setting.mountOpacity", String.format(Locale.ROOT, "%.2f", mountOpacity));
        props.setProperty("setting.droppedItemScale", String.format(Locale.ROOT, "%.2f", droppedItemScale));
        props.setProperty("setting.particleMultiplier", Integer.toString(particleMultiplier));
        props.setProperty("setting.chatCoordsKey", Integer.toString(chatCoordsKey));
        props.setProperty("setting.quickLobbyKey", Integer.toString(quickLobbyKey));
        props.setProperty("setting.vanillaScrollSpeed", String.format(Locale.ROOT, "%.2f", vanillaScrollSpeed));
        props.setProperty("setting.hurtCamScale", String.format(Locale.ROOT, "%.2f", hurtCamScale));
        props.setProperty("setting.noNauseaShake", Boolean.toString(noNauseaShake));
        props.setProperty("setting.mutePortalSound", Boolean.toString(mutePortalSound));
        props.setProperty("setting.muteWeatherSound", Boolean.toString(muteWeatherSound));
        props.setProperty("setting.muteExplosionSound", Boolean.toString(muteExplosionSound));
        props.setProperty("setting.autoWhoCommand", Boolean.toString(autoWhoCommand));
        props.setProperty("setting.blockOverlayColorMode", Integer.toString(blockOverlayColorMode));
        props.setProperty("setting.blockOverlayLineWidth", String.format(Locale.ROOT, "%.2f", blockOverlayLineWidth));
        props.setProperty("setting.blockOverlayAlpha", String.format(Locale.ROOT, "%.2f", blockOverlayAlpha));
        props.setProperty("setting.blockOverlayFill", Boolean.toString(blockOverlayFill));
        props.setProperty("setting.blockOverlayFillAlpha", String.format(Locale.ROOT, "%.2f", blockOverlayFillAlpha));
        props.setProperty("setting.blockOverlayAlwaysPass", Boolean.toString(blockOverlayAlwaysPass));
        props.setProperty("setting.blockOverlayChromaSpeed", String.format(Locale.ROOT, "%.2f", blockOverlayChromaSpeed));
        props.setProperty("setting.clock24Hour", Boolean.toString(clock24Hour));
        props.setProperty("setting.guiBlurAlpha", String.format(Locale.ROOT, "%.2f", guiBlurAlpha));
        props.setProperty("setting.damageTintThreshold", String.format(Locale.ROOT, "%.2f", damageTintThreshold));
        props.setProperty("setting.damageTintIntensity", String.format(Locale.ROOT, "%.2f", damageTintIntensity));
        props.setProperty("setting.lowFireOffset", String.format(Locale.ROOT, "%.2f", lowFireOffset));
        props.setProperty("setting.exploitMaxParticles", Integer.toString(exploitMaxParticles));
        props.setProperty("setting.chatTimestamp24h", Boolean.toString(chatTimestamp24h));
        props.setProperty("setting.screenshotClipboard", Boolean.toString(screenshotClipboard));
        props.setProperty("setting.customTextPreset", Integer.toString(customTextPreset));
        props.setProperty("setting.equippedCapeId", equippedCapeId == null ? "none" : equippedCapeId);
        props.setProperty("setting.equippedWingsId", equippedWingsId == null ? "none" : equippedWingsId);
        props.setProperty("setting.wingsScale", String.format(Locale.ROOT, "%.2f", wingsScale));
        props.setProperty("setting.clientBadgeStyle", Integer.toString(clientBadgeStyle));
        props.setProperty("setting.hitUseCustomRgb", Boolean.toString(hitUseCustomRgb));
        props.setProperty("setting.hitCustomR", Integer.toString(hitCustomR));
        props.setProperty("setting.hitCustomG", Integer.toString(hitCustomG));
        props.setProperty("setting.hitCustomB", Integer.toString(hitCustomB));
        props.setProperty("setting.glintUseCustomRgb", Boolean.toString(glintUseCustomRgb));
        props.setProperty("setting.glintCustomR", Integer.toString(glintCustomR));
        props.setProperty("setting.glintCustomG", Integer.toString(glintCustomG));
        props.setProperty("setting.glintCustomB", Integer.toString(glintCustomB));
        props.setProperty("setting.blockUseCustomRgb", Boolean.toString(blockUseCustomRgb));
        props.setProperty("setting.blockCustomR", Integer.toString(blockCustomR));
        props.setProperty("setting.blockCustomG", Integer.toString(blockCustomG));
        props.setProperty("setting.blockCustomB", Integer.toString(blockCustomB));
        props.setProperty("setting.mediaShowCover", Boolean.toString(mediaShowCover));
        props.setProperty("setting.minimapZoom", Integer.toString(minimapZoom));
        props.setProperty("setting.scriptHudPreset", Integer.toString(scriptHudPreset));
        props.setProperty("setting.chatTranslateLang", Integer.toString(chatTranslateLang));
        props.setProperty("setting.tabNumericPing", Boolean.toString(tabNumericPing));
        props.setProperty("setting.tabHideHeaderFooter", Boolean.toString(tabHideHeaderFooter));
        props.setProperty("setting.nametagBgMode", Integer.toString(nametagBgMode));
        props.setProperty("setting.nametagShadow", Boolean.toString(nametagShadow));
        props.setProperty("setting.inventoryCleanBg", Boolean.toString(inventoryCleanBg));
        props.setProperty("setting.discordShowServer", Boolean.toString(discordShowServer));
        props.setProperty("setting.mechvibesProfile", Integer.toString(mechvibesProfile));
        props.setProperty("setting.mechvibesVolume", String.format(Locale.ROOT, "%.2f", mechvibesVolume));
        props.setProperty("setting.rawInputScale", String.format(Locale.ROOT, "%.2f", rawInputScale));
        props.setProperty("setting.webBrowserKey", Integer.toString(webBrowserKey));
        props.setProperty("setting.viaVersionPreset", Integer.toString(viaVersionPreset));
        props.setProperty("setting.spoofBrandPreset", Integer.toString(spoofBrandPreset));
        props.setProperty("setting.skinProtectSteve", Boolean.toString(skinProtectSteve));
        props.setProperty("setting.skinProtectAll", Boolean.toString(skinProtectAll));
        props.setProperty("setting.quickPlayKey", Integer.toString(quickPlayKey));
        props.setProperty("setting.minemenAutoGf", Boolean.toString(minemenAutoGf));
        props.setProperty("setting.colorSaturationStrength", String.format(Locale.ROOT, "%.2f", colorSaturationStrength));
        props.setProperty("setting.motionBlurStrength", String.format(Locale.ROOT, "%.2f", motionBlurStrength));
        props.setProperty("setting.uhcOverlayScale", String.format(Locale.ROOT, "%.2f", uhcOverlayScale));
        props.setProperty("setting.overlayTintAlpha", String.format(Locale.ROOT, "%.2f", overlayTintAlpha));
        props.setProperty("setting.mediaRotateCover", Boolean.toString(mediaRotateCover));
        props.setProperty("setting.mediaShowProgress", Boolean.toString(mediaShowProgress));
        props.setProperty("setting.mediaPlayPauseKey", Integer.toString(mediaPlayPauseKey));
        props.setProperty("setting.mediaNextKey", Integer.toString(mediaNextKey));
        props.setProperty("setting.mediaPrevKey", Integer.toString(mediaPrevKey));
        props.setProperty("setting.lyricsOffsetMs", Integer.toString(lyricsOffsetMs));
        props.setProperty("setting.lyricsMultiLine", Boolean.toString(lyricsMultiLine));
        props.setProperty("setting.lyricsKaraoke", Boolean.toString(lyricsKaraoke));
        props.setProperty("setting.mediaPlayerStyle", Integer.toString(mediaPlayerStyle));
        props.setProperty("setting.mediaIslandTime", Boolean.toString(mediaIslandTime));
        props.setProperty("setting.mediaIslandPing", Boolean.toString(mediaIslandPing));
        props.setProperty("setting.mediaIslandLyrics", Boolean.toString(mediaIslandLyrics));
        props.setProperty("setting.infoPillFps", Boolean.toString(infoPillFps));
        props.setProperty("setting.infoPillBps", Boolean.toString(infoPillBps));
        props.setProperty("setting.infoPillPing", Boolean.toString(infoPillPing));
        props.setProperty("setting.infoPillCps", Boolean.toString(infoPillCps));
        props.setProperty("setting.infoPillCoords", Boolean.toString(infoPillCoords));
        props.setProperty("setting.infoPillServer", Boolean.toString(infoPillServer));
        props.setProperty("setting.mediaBarsSynced", Boolean.toString(mediaBarsSynced));
        props.setProperty("setting.inGameShaders", Boolean.toString(inGameShaders));
        props.setProperty("setting.fastEntityShadows", Boolean.toString(fastEntityShadows));
        props.setProperty("setting.entityCulling", Boolean.toString(entityCulling));
        props.setProperty("setting.entityCullDist", String.format(Locale.ROOT, "%.0f", entityCullDist));
        props.setProperty("setting.particleLimiter", Boolean.toString(particleLimiter));
        props.setProperty("setting.maxParticles", Integer.toString(maxParticles));
        props.setProperty("setting.floatingScreenLyrics", Boolean.toString(floatingScreenLyrics));
        props.setProperty("setting.floatingLyricsScale", String.format(Locale.ROOT, "%.2f", floatingLyricsScale));
        props.setProperty("setting.lyricsPreset", Integer.toString(lyricsPreset));
        props.setProperty("setting.lyricsHudSpot", Integer.toString(lyricsHudSpot));
        props.setProperty("setting.lyricsLayoutMode", Integer.toString(lyricsLayoutMode));
        props.setProperty("setting.lyricsAppearAnim", Integer.toString(lyricsAppearAnim));
        props.setProperty("setting.lyricsIdleAnim", Integer.toString(lyricsIdleAnim));
        props.setProperty("setting.lyricsColorMode", Integer.toString(lyricsColorMode));
        props.setProperty("setting.lyricsAccentPalette", Integer.toString(lyricsAccentPalette));
        props.setProperty("setting.lyricsGlowMode", Integer.toString(lyricsGlowMode));
        props.setProperty("setting.lyricsUppercase", Boolean.toString(lyricsUppercase));
        props.setProperty("setting.lyricsDropShadow", Boolean.toString(lyricsDropShadow));
        props.setProperty("setting.lyricsOutline", Boolean.toString(lyricsOutline));
        props.setProperty("setting.lyricsSparkle", Boolean.toString(lyricsSparkle));
        props.setProperty("setting.lyricsAlternateSides", Boolean.toString(lyricsAlternateSides));
        try {
            File parent = config.getParentFile();
            if (parent != null) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(config)) {
                props.store(out, "Mix Client (Ornithe) — Profile: " + profileName);
            }
        } catch (Exception error) {
            MixClientOrnithe.LOGGER.warn("[MixClient] could not write {}", config, error);
        }
    }

    private static boolean parseBool(String raw, boolean def) {
        return raw == null ? def : Boolean.parseBoolean(raw.trim());
    }

    private static int parseInt(String raw, int def, int min, int max) {
        if (raw == null) return def;
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(raw.trim())));
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    private static float parseFloat(String raw, float def, float min, float max) {
        if (raw == null) return def;
        try {
            return Math.max(min, Math.min(max, Float.parseFloat(raw.trim())));
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    public int scaleFactor() {
        return new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
    }
}
