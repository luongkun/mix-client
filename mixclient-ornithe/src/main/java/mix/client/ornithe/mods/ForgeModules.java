package mix.client.ornithe.mods;

import mix.client.ornithe.MixLite.Module;
import mix.client.ornithe.mods.ForgeSettingStore.BoolSetting;
import mix.client.ornithe.mods.ForgeSettingStore.ColorSetting;
import mix.client.ornithe.mods.ForgeSettingStore.ComboSetting;
import mix.client.ornithe.mods.ForgeSettingStore.KeySetting;
import mix.client.ornithe.mods.ForgeSettingStore.NumSetting;
import org.lwjgl.input.Keyboard;

/**
 * 1:1 Forge-parity Settings & Module Logic Registry for Ornithe Fabric.
 * Every setting below mirrors its exact counterpart in
 * {@code src/main/java/mix/client/mixui/management/mods/impl/*Mod.java}
 * (excluding Forge SpotifyMod — Fabric's Media Player / Dynamic Island / ShowTheLyrics is preserved).
 */
public final class ForgeModules {

    private static boolean initialized = false;

    /* ==================== PHASE 2: PvP & MOVEMENT ==================== */

    // ZoomMod
    public static BoolSetting zoomScroll;
    public static BoolSetting zoomSmooth;
    public static NumSetting zoomSpeed;
    public static NumSetting zoomFactor;
    public static BoolSetting zoomSmoothCamera;
    public static KeySetting zoomKeybind;

    // BowZoomMod
    public static NumSetting bowZoomFactor;

    // ToggleSprintMod
    public static BoolSetting toggleSprintHud;
    public static BoolSetting toggleSprintAlways;

    // FreelookMod
    public static BoolSetting freelookInvertYaw;
    public static BoolSetting freelookInvertPitch;
    public static ComboSetting freelookMode; // Hold / Toggle
    public static KeySetting freelookKeybind;

    // TaplookMod
    public static ComboSetting taplookPerspective; // Front / Back
    public static KeySetting taplookKeybind;

    // OldAnimationsMod
    public static BoolSetting oldAnimBlockHit;
    public static BoolSetting oldAnimPushing;
    public static BoolSetting oldAnimPushingParticles;
    public static BoolSetting oldAnimSneak;
    public static BoolSetting oldAnimHealth;
    public static BoolSetting oldAnimArmorDamage;
    public static BoolSetting oldAnimItemSwitch;
    public static BoolSetting oldAnimRod;

    // SlowSwingMod
    public static NumSetting slowSwingDelay;

    // SnapTapMod
    public static BoolSetting snapTapAD;
    public static BoolSetting snapTapWS;

    // NoJumpDelayMod
    public static BoolSetting noJumpDelayOnGround;

    // FovModifierMod
    public static NumSetting fovSprinting;
    public static NumSetting fovBow;
    public static NumSetting fovSpeed;
    public static NumSetting fovSlowness;

    // FarCameraMod
    public static NumSetting farCameraRange;

    // MinimalDamageShakeMod / ShakeTweaks
    public static NumSetting damageShakeIntensity;

    // QuickSwitchMod
    public static KeySetting qsSword;
    public static KeySetting qsBlock;
    public static KeySetting qsRod;
    public static KeySetting qsAxe;
    public static KeySetting qsPickaxe;
    public static KeySetting qsBow;

    // JumpResetIndicatorMod
    public static NumSetting jumpResetDuration;

    /* ==================== PHASE 3: VISUALS, RENDER & PERFORMANCE ==================== */

    // BlockOverlayMod
    public static BoolSetting blockOverlayAnim;
    public static BoolSetting blockOverlayFill;
    public static BoolSetting blockOverlayOutline;
    public static NumSetting blockOverlayFillAlpha;
    public static NumSetting blockOverlayOutlineAlpha;
    public static NumSetting blockOverlayOutlineWidth;
    public static BoolSetting blockOverlayDepth;
    public static BoolSetting blockOverlayCustomColor;
    public static ColorSetting blockOverlayFillColor;
    public static ColorSetting blockOverlayOutlineColor;

    // HitBoxMod
    public static BoolSetting hitboxBoundingBox;
    public static BoolSetting hitboxEyeHeight;
    public static BoolSetting hitboxLookVector;
    public static NumSetting hitboxLineWidth;

    // CrosshairMod
    public static BoolSetting crosshairHideThirdPerson;
    public static BoolSetting crosshairCustom;
    public static NumSetting crosshairType;
    public static NumSetting crosshairScale;

    // CustomHeldItemsMod
    public static NumSetting heldX, heldY, heldZ;
    public static NumSetting heldScaleX, heldScaleY, heldScaleZ;

    // TimeChangerMod & WeatherChangerMod
    public static NumSetting timeChangerHour;
    public static ComboSetting weatherType;
    public static NumSetting weatherRain;
    public static NumSetting weatherThunder;

    // GlintColorMod
    public static ComboSetting glintType;
    public static ColorSetting glintColor;

    // ClearGlassMod
    public static BoolSetting clearGlassNormal;
    public static BoolSetting clearGlassStained;

    // DamageTintMod
    public static NumSetting damageTintHealth;

    // OverlayEditorMod
    public static BoolSetting overlayHidePumpkin;
    public static BoolSetting overlayHideFire;

    // ItemPhysicsMod & ChunkAnimatorMod
    public static NumSetting itemPhysicsSpeed;
    public static NumSetting chunkAnimatorDuration;

    // ParticleCustomizerMod / BloodParticlesMod
    public static BoolSetting partAlwaysSharp;
    public static BoolSetting partAlwaysCrit;
    public static BoolSetting partSharp;
    public static BoolSetting partCrit;
    public static NumSetting partSharpAmount;
    public static NumSetting partCritAmount;
    public static NumSetting bloodAmount;
    public static BoolSetting bloodSound;

    // BreadcrumbsMod / ReachCirclesMod / TargetIndicatorMod / ProjectileTrailMod
    public static BoolSetting breadcrumbsCustomColor;
    public static ColorSetting breadcrumbsColor;
    public static BoolSetting breadcrumbsTimeout;
    public static NumSetting breadcrumbsTime;
    public static NumSetting reachCirclesWidth;
    public static BoolSetting targetIndCustomColor;
    public static ColorSetting targetIndColor;
    public static ComboSetting projectileTrailType;

    // ColorSaturationMod / MotionBlurMod / UHCOverlayMod / MoBendsMod / TNTTimerMod
    public static NumSetting satHue, satBright, satContrast, satSaturation;
    public static ComboSetting motionBlurType;
    public static NumSetting motionBlurAmount;
    public static NumSetting uhcGoldIngot, uhcGoldNugget, uhcGoldOre, uhcGapple, uhcSkull;
    public static BoolSetting mobendsCustomColor;
    public static ColorSetting mobendsColor;
    public static ComboSetting tntTimerType;

    // NametagsMod
    public static NumSetting nametagsScale;
    public static BoolSetting nametagsHealth;
    public static BoolSetting nametagsDistance;
    public static BoolSetting nametagsPing;
    public static BoolSetting nametagsBackground;
    public static BoolSetting nametagsOwnName;

    // FPSLimiterMod
    public static BoolSetting fpsLimitMax;
    public static NumSetting fpsMaxValue;
    public static BoolSetting fpsLimitGui;
    public static NumSetting fpsGuiValue;

    // FPSSpooferMod
    public static NumSetting fpsSpoofMultiplier;

    /* ==================== PHASE 4: HUD WIDGETS ==================== */

    public static ComboSetting armorMode;
    public static BoolSetting armorValue;
    public static BoolSetting arraylistBg, arraylistHud, arraylistRender, arraylistPlayer, arraylistOther;
    public static ComboSetting arraylistAlign;
    public static ComboSetting clockDesign;
    public static ComboSetting compassDesign;
    public static NumSetting compassWidth;
    public static ComboSetting coordsDesign;
    public static BoolSetting cpsRightClick;
    public static BoolSetting keystrokesSpace;
    public static BoolSetting keystrokesUnmarked;
    public static ComboSetting memoryDesign;
    public static NumSetting minimapW, minimapH, minimapAlpha;
    public static ComboSetting modernHotbarDesign;
    public static BoolSetting modernHotbarSmooth;
    public static ComboSetting nameDisplayPrefix;
    public static BoolSetting packDisplayCompact;
    public static NumSetting playerDisplayYaw;
    public static NumSetting playerListMax;
    public static BoolSetting potionStatusCompact;
    public static NumSetting rearviewW, rearviewH, rearviewFps, rearviewFov, rearviewAlpha;
    public static BoolSetting rearviewLockCam;
    public static BoolSetting scoreboardBg, scoreboardNums, scoreboardShadow;
    public static NumSetting scriptHudScale, scriptHudSpacing;
    public static BoolSetting scriptHudBg, scriptHudIcon;
    public static KeySetting scriptHudReload;
    public static NumSetting soundSubtitlesMax;
    public static BoolSetting speedometerGraph;
    public static KeySetting stopwatchKey;
    public static BoolSetting targetInfoRing, targetInfoHitFx, targetInfoFollow;
    public static NumSetting targetInfoScale;
    public static KeySetting waypointKey;
    public static NumSetting imageRadius, imageAlpha;
    public static BoolSetting imageShadow;
    public static BoolSetting itemInfoPotionColor;

    /* ==================== PHASE 5: UTILITY, CHAT, TAB & INTEGRATION ==================== */

    // ChatMod / ChatTranslateMod
    public static BoolSetting chatSmooth, chatHead, chatInfinity, chatBg, chatCompact;
    public static NumSetting chatSmoothSpeed;
    public static ComboSetting chatTranslateLang;

    // TabEditorMod
    public static BoolSetting tabBg, tabHead;

    // InventoryMod
    public static BoolSetting invAnim, invBg, invPreventPotionShift, invParticle;
    public static ComboSetting invAnimType;

    // ClientSpooferMod
    public static ComboSetting clientSpooferType;

    // HypixelMod (AUTO_GG) & HypixelQuickPlayMod & MinemenMod
    public static BoolSetting hypixelAutoGG, hypixelAutoPlay, hypixelAutoTip, hypixelAntiL;
    public static NumSetting hypixelAutoGGDelay, hypixelAutoPlayDelay;
    public static KeySetting quickPlayKey;
    public static BoolSetting minemenAutoPlay;

    // KillSoundsMod / MechvibesMod / SoundModifierMod
    public static NumSetting killSoundVol;
    public static BoolSetting killSoundCustom;
    public static BoolSetting mechKeyboard, mechMouse;
    public static ComboSetting mechKeyType;
    public static NumSetting mechKeyVol, mechMouseVol;
    public static NumSetting sndNote, sndTnt, sndPortal, sndStep, sndMobs, sndRecords, sndFireworks;

    // AsyncScreenshotMod / WebBrowserMod
    public static BoolSetting screenshotMsg, screenshotClipboard;
    public static NumSetting browserW, browserH, browserAlpha;
    public static KeySetting browserKey;

    private ForgeModules() {
    }

    public static synchronized void initAll() {
        if (initialized) return;
        initialized = true;

        /* ---- PHASE 2: PvP & Movement ---- */
        zoomScroll = ForgeSettingStore.bool(Module.ZOOM, "scroll", "Scroll Zoom", "Adjust zoom factor with mouse wheel", "Zoom", false);
        zoomSmooth = ForgeSettingStore.bool(Module.ZOOM, "smoothZoom", "Smooth Zoom", "Interpolate FOV smoothly on zoom", "Zoom", false);
        zoomSpeed = ForgeSettingStore.num(Module.ZOOM, "zoomSpeed", "Zoom Speed", "Smooth zoom interpolation speed", "Zoom", 14, 5, 20, true, "");
        zoomFactor = ForgeSettingStore.num(Module.ZOOM, "factor", "Zoom Factor", "Optical zoom magnification", "Zoom", 4, 2, 15, true, "x");
        zoomSmoothCamera = ForgeSettingStore.bool(Module.ZOOM, "smoothCamera", "Smooth Camera", "Enable cinematic camera while zoomed", "Zoom", true);
        zoomKeybind = ForgeSettingStore.key(Module.ZOOM, "keybind", "Zoom Key", "Hold key to zoom", "Zoom", Keyboard.KEY_C);

        bowZoomFactor = ForgeSettingStore.num(Module.BOW_ZOOM, "factor", "Factor", "Bow draw zoom magnification", "Bow Zoom", 5, 1, 15, true, "x");

        toggleSprintHud = ForgeSettingStore.bool(Module.TOGGLE_SPRINT, "hud", "Show HUD", "Show ToggleSprint status on HUD", "ToggleSprint", true);
        toggleSprintAlways = ForgeSettingStore.bool(Module.TOGGLE_SPRINT, "always", "Always Sprint", "Keep sprinting active automatically", "ToggleSprint", true);

        freelookInvertYaw = ForgeSettingStore.bool(Module.FREELOOK, "invertYaw", "Invert Yaw", "Invert horizontal freelook", "Freelook", false);
        freelookInvertPitch = ForgeSettingStore.bool(Module.FREELOOK, "invertPitch", "Invert Pitch", "Invert vertical freelook", "Freelook", false);
        freelookMode = ForgeSettingStore.combo(Module.FREELOOK, "mode", "Mode", "Hold key or toggle freelook", "Freelook", 0, "Keydown", "Toggle");
        freelookKeybind = ForgeSettingStore.key(Module.FREELOOK, "keybind", "Keybind", "Freelook activation key", "Freelook", Keyboard.KEY_LMENU);

        taplookPerspective = ForgeSettingStore.combo(Module.TAPLOOK, "perspective", "Perspective", "Camera angle while holding Taplook", "Taplook", 0, "Front", "Back");
        taplookKeybind = ForgeSettingStore.key(Module.TAPLOOK, "keybind", "Keybind", "Hold key to switch perspective", "Taplook", Keyboard.KEY_P);

        oldAnimBlockHit = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "blockHit", "Block Hit", "1.7 sword block-hitting animation", "1.7 Animations", true);
        oldAnimPushing = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "pushing", "Pushing", "1.7 bow/rod/item swing while using", "1.7 Animations", true);
        oldAnimPushingParticles = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "pushingParticles", "Pushing Particles", "Block breaking particles while blocking", "1.7 Animations", true);
        oldAnimSneak = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "sneak", "Smooth Sneak", "1.7 smooth eye-height sneak transition", "1.7 Animations", true);
        oldAnimHealth = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "health", "Health Flash", "1.7 heart flash animation", "1.7 Animations", true);
        oldAnimArmorDamage = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "armorDamage", "Armor Damage", "1.7 red armor flash on hit", "1.7 Animations", false);
        oldAnimItemSwitch = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "itemSwitch", "Item Switch", "1.7 instant item switch equip", "1.7 Animations", false);
        oldAnimRod = ForgeSettingStore.bool(Module.OLD_ANIMATIONS, "rod", "Fishing Rod", "1.7 fishing rod scale & position", "1.7 Animations", false);

        slowSwingDelay = ForgeSettingStore.num(Module.SLOW_SWING, "delay", "Swing Delay", "Hand swing animation duration", "SlowSwing", 14, 2, 20, true, "");

        snapTapAD = ForgeSettingStore.bool(Module.SNAP_TAP, "ad", "A / D Priority", "Last-key priority for left/right strafing", "SnapTap", true);
        snapTapWS = ForgeSettingStore.bool(Module.SNAP_TAP, "ws", "W / S Priority", "Last-key priority for forward/back", "SnapTap", false);

        noJumpDelayOnGround = ForgeSettingStore.bool(Module.NO_JUMP_DELAY, "onGround", "On Ground Only", "Only remove jump cooldown when grounded", "NoJumpDelay", true);

        fovSprinting = ForgeSettingStore.num(Module.FOV_MODIFIER, "sprinting", "Sprinting FOV", "Sprint FOV multiplier", "FOV Modifier", 1.0f, -5.0f, 5.0f, false, "x");
        fovBow = ForgeSettingStore.num(Module.FOV_MODIFIER, "bow", "Bow FOV", "Bow draw FOV multiplier", "FOV Modifier", 1.0f, -5.0f, 5.0f, false, "x");
        fovSpeed = ForgeSettingStore.num(Module.FOV_MODIFIER, "speed", "Speed Potion FOV", "Speed effect FOV multiplier", "FOV Modifier", 1.0f, -5.0f, 5.0f, false, "x");
        fovSlowness = ForgeSettingStore.num(Module.FOV_MODIFIER, "slowness", "Slowness FOV", "Slowness effect FOV multiplier", "FOV Modifier", 1.0f, -5.0f, 5.0f, false, "x");

        farCameraRange = ForgeSettingStore.num(Module.FAR_CAMERA, "range", "Camera Distance", "Third-person camera distance", "FarCamera", 8, 4, 24, true, "b");

        damageShakeIntensity = ForgeSettingStore.num(Module.SHAKE_TWEAKS, "intensity", "Shake Intensity", "Hurt camera shake percentage", "Damage Shake", 0, 0, 100, true, "%");

        qsSword = ForgeSettingStore.key(Module.QUICK_SWITCH, "sword", "Sword Key", "Switch to sword slot", "QuickSwitch", Keyboard.KEY_NONE);
        qsBlock = ForgeSettingStore.key(Module.QUICK_SWITCH, "block", "Block Key", "Switch to blocks slot", "QuickSwitch", Keyboard.KEY_NONE);
        qsRod = ForgeSettingStore.key(Module.QUICK_SWITCH, "rod", "Rod Key", "Switch to fishing rod slot", "QuickSwitch", Keyboard.KEY_NONE);
        qsAxe = ForgeSettingStore.key(Module.QUICK_SWITCH, "axe", "Axe Key", "Switch to axe slot", "QuickSwitch", Keyboard.KEY_NONE);
        qsPickaxe = ForgeSettingStore.key(Module.QUICK_SWITCH, "pickaxe", "Pickaxe Key", "Switch to pickaxe slot", "QuickSwitch", Keyboard.KEY_NONE);
        qsBow = ForgeSettingStore.key(Module.QUICK_SWITCH, "bow", "Bow Key", "Switch to bow slot", "QuickSwitch", Keyboard.KEY_NONE);

        jumpResetDuration = ForgeSettingStore.num(Module.JUMP_RESET_HUD, "duration", "Indicator Duration", "How long jump reset feedback stays visible", "Jump Reset", 900, 300, 3000, true, "ms");

        /* ---- PHASE 3: Visuals, Render & Performance ---- */
        blockOverlayAnim = ForgeSettingStore.bool(Module.BLOCK_OVERLAY, "animation", "Smooth Animation", "Slide highlight smoothly between blocks", "BlockOverlay", false);
        blockOverlayFill = ForgeSettingStore.bool(Module.BLOCK_OVERLAY, "fill", "Fill", "Draw translucent fill on targeted block", "BlockOverlay", true);
        blockOverlayOutline = ForgeSettingStore.bool(Module.BLOCK_OVERLAY, "outline", "Outline", "Draw crisp outline on targeted block", "BlockOverlay", true);
        blockOverlayFillAlpha = ForgeSettingStore.num(Module.BLOCK_OVERLAY, "fillAlpha", "Fill Alpha", "Block fill opacity", "BlockOverlay", 0.15f, 0.0f, 1.0f, false, "");
        blockOverlayOutlineAlpha = ForgeSettingStore.num(Module.BLOCK_OVERLAY, "outlineAlpha", "Outline Alpha", "Block outline opacity", "BlockOverlay", 0.55f, 0.0f, 1.0f, false, "");
        blockOverlayOutlineWidth = ForgeSettingStore.num(Module.BLOCK_OVERLAY, "outlineWidth", "Outline Width", "Outline thickness", "BlockOverlay", 2.5f, 1.0f, 10.0f, false, "px");
        blockOverlayDepth = ForgeSettingStore.bool(Module.BLOCK_OVERLAY, "depth", "Through Walls", "Disable depth test on block overlay", "BlockOverlay", false);
        blockOverlayCustomColor = ForgeSettingStore.bool(Module.BLOCK_OVERLAY, "customColor", "Custom Color", "Use custom colors instead of theme accent", "BlockOverlay", false);
        blockOverlayFillColor = ForgeSettingStore.color(Module.BLOCK_OVERLAY, "fillColor", "Fill Color", "Custom block fill color", "BlockOverlay", 0xFFFF3B30);
        blockOverlayOutlineColor = ForgeSettingStore.color(Module.BLOCK_OVERLAY, "outlineColor", "Outline Color", "Custom block outline color", "BlockOverlay", 0xFFFF3B30);

        hitboxBoundingBox = ForgeSettingStore.bool(Module.HITBOX, "boundingBox", "Bounding Box", "Draw entity hitbox wireframe", "HitBox", true);
        hitboxEyeHeight = ForgeSettingStore.bool(Module.HITBOX, "eyeHeight", "Eye Height", "Draw red eye-level ring", "HitBox", true);
        hitboxLookVector = ForgeSettingStore.bool(Module.HITBOX, "lookVector", "Look Vector", "Draw blue entity look vector", "HitBox", true);
        hitboxLineWidth = ForgeSettingStore.num(Module.HITBOX, "lineWidth", "Line Width", "Hitbox wireframe width", "HitBox", 2, 1, 5, true, "px");

        crosshairHideThirdPerson = ForgeSettingStore.bool(Module.CROSSHAIR, "hideThirdPerson", "Hide in 3rd Person", "Hide crosshair in F5 view", "Crosshair", false);
        crosshairCustom = ForgeSettingStore.bool(Module.CROSSHAIR, "custom", "Custom Crosshair", "Replace vanilla crosshair", "Crosshair", true);
        crosshairType = ForgeSettingStore.num(Module.CROSSHAIR, "type", "Style", "Crosshair shape preset (0-5)", "Crosshair", 1, 0, 5, true, "");
        crosshairScale = ForgeSettingStore.num(Module.CROSSHAIR, "scale", "Scale", "Crosshair size multiplier", "Crosshair", 1.0f, 0.3f, 2.0f, false, "x");

        heldX = ForgeSettingStore.num(Module.CUSTOM_HELD_ITEMS, "x", "Offset X", "Held item horizontal offset", "Held Items", 0.0f, -1.0f, 1.0f, false, "");
        heldY = ForgeSettingStore.num(Module.CUSTOM_HELD_ITEMS, "y", "Offset Y", "Held item vertical offset", "Held Items", 0.0f, -1.0f, 1.0f, false, "");
        heldZ = ForgeSettingStore.num(Module.CUSTOM_HELD_ITEMS, "z", "Offset Z", "Held item depth offset", "Held Items", 0.0f, -1.0f, 1.0f, false, "");
        heldScaleX = ForgeSettingStore.num(Module.CUSTOM_HELD_ITEMS, "scaleX", "Scale X", "Held item X scale", "Held Items", 1.0f, 0.2f, 1.5f, false, "x");
        heldScaleY = ForgeSettingStore.num(Module.CUSTOM_HELD_ITEMS, "scaleY", "Scale Y", "Held item Y scale", "Held Items", 1.0f, 0.2f, 1.5f, false, "x");
        heldScaleZ = ForgeSettingStore.num(Module.CUSTOM_HELD_ITEMS, "scaleZ", "Scale Z", "Held item Z scale", "Held Items", 1.0f, 0.2f, 1.5f, false, "x");

        timeChangerHour = ForgeSettingStore.num(Module.TIME_CHANGER, "time", "World Time", "Visual time of day (0-24h)", "TimeChanger", 12.0f, 0.0f, 24.0f, false, "h");
        weatherType = ForgeSettingStore.combo(Module.WEATHER_CHANGER, "weather", "Weather", "Client-side weather override", "WeatherChanger", 0, "Clear", "Rain", "Storm", "Snow");
        weatherRain = ForgeSettingStore.num(Module.WEATHER_CHANGER, "rainStrength", "Rain Strength", "Rain intensity", "WeatherChanger", 1.0f, 0.0f, 1.0f, false, "");
        weatherThunder = ForgeSettingStore.num(Module.WEATHER_CHANGER, "thunderStrength", "Thunder Strength", "Thunder intensity", "WeatherChanger", 1.0f, 0.0f, 1.0f, false, "");

        glintType = ForgeSettingStore.combo(Module.GLINT_COLORIZER, "type", "Color Mode", "Sync with theme, Custom, or Rainbow", "GlintColor", 0, "Sync", "Custom", "Rainbow");
        glintColor = ForgeSettingStore.color(Module.GLINT_COLORIZER, "color", "Custom Color", "Custom enchantment glint color", "GlintColor", 0xFFFF3B30);

        clearGlassNormal = ForgeSettingStore.bool(Module.CLEAR_GLASS, "normal", "Normal Glass", "Clean borders on normal glass", "ClearGlass", true);
        clearGlassStained = ForgeSettingStore.bool(Module.CLEAR_GLASS, "stained", "Stained Glass", "Clean borders on stained glass", "ClearGlass", true);

        damageTintHealth = ForgeSettingStore.num(Module.DAMAGE_TINT, "health", "Health Threshold", "Trigger low-health red vignette below HP", "DamageTint", 10, 5, 16, true, " HP");

        overlayHidePumpkin = ForgeSettingStore.bool(Module.OVERLAY_EDITOR, "hidePumpkin", "Hide Pumpkin", "Remove pumpkin helmet overlay", "OverlayEditor", false);
        overlayHideFire = ForgeSettingStore.bool(Module.OVERLAY_EDITOR, "hideFire", "Hide Fire", "Hide/lower first-person fire overlay", "OverlayEditor", false);

        itemPhysicsSpeed = ForgeSettingStore.num(Module.ITEM_PHYSICS, "speed", "Rotation Speed", "Dropped item spin speed", "ItemPhysics", 1.0f, 0.5f, 4.0f, false, "x");
        chunkAnimatorDuration = ForgeSettingStore.num(Module.CHUNK_ANIMATOR, "duration", "Duration", "Chunk fade-in duration (seconds)", "ChunkAnimator", 1, 0, 5, true, "s");

        partAlwaysSharp = ForgeSettingStore.bool(Module.PARTICLE_MULTIPLIER, "alwaysSharp", "Always Sharpness", "Spawn sharpness particles on every hit", "Particles", false);
        partAlwaysCrit = ForgeSettingStore.bool(Module.PARTICLE_MULTIPLIER, "alwaysCrit", "Always Criticals", "Spawn critical particles on every hit", "Particles", false);
        partSharp = ForgeSettingStore.bool(Module.PARTICLE_MULTIPLIER, "sharpness", "Multiply Sharpness", "Multiply sharpness particle count", "Particles", true);
        partCrit = ForgeSettingStore.bool(Module.PARTICLE_MULTIPLIER, "criticals", "Multiply Criticals", "Multiply critical particle count", "Particles", false);
        partSharpAmount = ForgeSettingStore.num(Module.PARTICLE_MULTIPLIER, "sharpAmount", "Sharpness Amount", "Sharpness particle multiplier", "Particles", 2, 1, 10, true, "x");
        partCritAmount = ForgeSettingStore.num(Module.PARTICLE_MULTIPLIER, "critAmount", "Criticals Amount", "Critical particle multiplier", "Particles", 2, 1, 10, true, "x");

        bloodAmount = ForgeSettingStore.num(Module.BLOOD_PARTICLES, "amount", "Amount", "Blood burst particle intensity", "BloodParticles", 2, 1, 10, true, "x");
        bloodSound = ForgeSettingStore.bool(Module.BLOOD_PARTICLES, "sound", "Hit Sound", "Play subtle crunch sound on hit", "BloodParticles", true);

        breadcrumbsCustomColor = ForgeSettingStore.bool(Module.BREADCRUMBS, "customColor", "Custom Color", "Use custom trail color", "Breadcrumbs", false);
        breadcrumbsColor = ForgeSettingStore.color(Module.BREADCRUMBS, "color", "Trail Color", "Breadcrumb line color", "Breadcrumbs", 0xFFFF3B30);
        breadcrumbsTimeout = ForgeSettingStore.bool(Module.BREADCRUMBS, "timeout", "Auto Timeout", "Fade old trail points over time", "Breadcrumbs", true);
        breadcrumbsTime = ForgeSettingStore.num(Module.BREADCRUMBS, "time", "Lifetime", "Trail point lifetime (seconds)", "Breadcrumbs", 15, 1, 150, true, "s");

        reachCirclesWidth = ForgeSettingStore.num(Module.REACH_CIRCLES, "lineWidth", "Line Width", "Reach ring thickness", "ReachCircles", 2, 1, 5, true, "px");

        targetIndCustomColor = ForgeSettingStore.bool(Module.TARGET_INDICATOR, "customColor", "Custom Color", "Use custom halo color", "TargetIndicator", false);
        targetIndColor = ForgeSettingStore.color(Module.TARGET_INDICATOR, "color", "Halo Color", "Target indicator ring color", "TargetIndicator", 0xFFFF3B30);

        projectileTrailType = ForgeSettingStore.combo(Module.PROJECTILE_TRAIL, "type", "Trail Type", "Particle trail behind arrows & pearls", "ProjectileTrail", 0, "Hearts", "Flames", "Criticals", "Sparkles", "Line");

        satHue = ForgeSettingStore.num(Module.COLOR_SATURATION, "hue", "Hue", "Color hue shift", "Saturation", 0.0f, 0.0f, 1.0f, false, "");
        satBright = ForgeSettingStore.num(Module.COLOR_SATURATION, "brightness", "Brightness", "Screen brightness", "Saturation", 0.5f, 0.0f, 1.0f, false, "");
        satContrast = ForgeSettingStore.num(Module.COLOR_SATURATION, "contrast", "Contrast", "Screen contrast", "Saturation", 0.5f, 0.0f, 1.0f, false, "");
        satSaturation = ForgeSettingStore.num(Module.COLOR_SATURATION, "saturation", "Saturation", "Color vibrancy", "Saturation", 0.5f, 0.0f, 1.0f, false, "");

        motionBlurType = ForgeSettingStore.combo(Module.MOTION_BLUR, "type", "Mode", "Motion blur render method", "MotionBlur", 0, "Shader", "Accum");
        motionBlurAmount = ForgeSettingStore.num(Module.MOTION_BLUR, "amount", "Strength", "Motion blur intensity", "MotionBlur", 0.5f, 0.1f, 0.9f, false, "");

        uhcGoldIngot = ForgeSettingStore.num(Module.UHC_OVERLAY, "goldIngot", "Gold Ingot Scale", "Enlarge dropped gold ingots", "UHC Overlay", 1.5f, 1.0f, 5.0f, false, "x");
        uhcGoldNugget = ForgeSettingStore.num(Module.UHC_OVERLAY, "goldNugget", "Gold Nugget Scale", "Enlarge dropped gold nuggets", "UHC Overlay", 1.5f, 1.0f, 5.0f, false, "x");
        uhcGoldOre = ForgeSettingStore.num(Module.UHC_OVERLAY, "goldOre", "Gold Ore Scale", "Enlarge dropped gold ore", "UHC Overlay", 1.5f, 1.0f, 5.0f, false, "x");
        uhcGapple = ForgeSettingStore.num(Module.UHC_OVERLAY, "goldApple", "Golden Apple Scale", "Enlarge dropped gapples", "UHC Overlay", 1.5f, 1.0f, 5.0f, false, "x");
        uhcSkull = ForgeSettingStore.num(Module.UHC_OVERLAY, "skull", "Player Head Scale", "Enlarge dropped player heads", "UHC Overlay", 1.5f, 1.0f, 5.0f, false, "x");

        mobendsCustomColor = ForgeSettingStore.bool(Module.MO_BENDS, "customColor", "Custom Trail Color", "Custom sword swing trail color", "MoBends", false);
        mobendsColor = ForgeSettingStore.color(Module.MO_BENDS, "color", "Trail Color", "Sword swing trail tint", "MoBends", 0xFFFF3B30);

        tntTimerType = ForgeSettingStore.combo(Module.TNT_COUNTDOWN, "type", "Display Mode", "Show TNT fuse as overhead tag or HUD", "TNTTimer", 0, "Tag", "HUD");

        nametagsScale = ForgeSettingStore.num(Module.NAMETAGS, "scale", "Scale", "Nametag size multiplier", "Nametags", 1.0f, 1.0f, 6.0f, false, "x");
        nametagsHealth = ForgeSettingStore.bool(Module.NAMETAGS, "health", "Show Health", "Display HP next to player names", "Nametags", true);
        nametagsDistance = ForgeSettingStore.bool(Module.NAMETAGS, "distance", "Show Distance", "Display distance in blocks", "Nametags", true);
        nametagsPing = ForgeSettingStore.bool(Module.NAMETAGS, "ping", "Show Ping", "Display player ping", "Nametags", true);
        nametagsBackground = ForgeSettingStore.bool(Module.NAMETAGS, "background", "Background", "Draw dark box behind nametag", "Nametags", true);
        nametagsOwnName = ForgeSettingStore.bool(Module.NAMETAGS, "ownName", "Show Own Name", "Render your own nametag in F5", "Nametags", false);

        fpsLimitMax = ForgeSettingStore.bool(Module.FPS_LIMITER, "limitMax", "Limit Max FPS", "Cap maximum framerate in-game", "FPS Limiter", false);
        fpsMaxValue = ForgeSettingStore.num(Module.FPS_LIMITER, "maxFps", "Max FPS", "Maximum framerate target", "FPS Limiter", 480, 120, 1440, true, " FPS");
        fpsLimitGui = ForgeSettingStore.bool(Module.FPS_LIMITER, "limitGui", "Limit Unfocused FPS", "Cap FPS when Alt-Tabbed / unfocused", "FPS Limiter", true);
        fpsGuiValue = ForgeSettingStore.num(Module.FPS_LIMITER, "guiFps", "Unfocused FPS", "Framerate when window is inactive", "FPS Limiter", 30, 1, 240, true, " FPS");

        fpsSpoofMultiplier = ForgeSettingStore.num(Module.FPS_SPOOFER, "multiplier", "Multiplier", "Displayed FPS multiplier", "FPS Spoofer", 2, 1, 30, true, "x");

        /* ---- PHASE 4: HUD Widgets ---- */
        armorMode = ForgeSettingStore.combo(Module.ARMOR_HUD, "mode", "Layout", "Horizontal or Vertical armor bar", "ArmorStatus", 0, "Horizontal", "Vertical");
        armorValue = ForgeSettingStore.bool(Module.ARMOR_HUD, "value", "Show Durability", "Show numeric durability values", "ArmorStatus", false);

        arraylistBg = ForgeSettingStore.bool(Module.ARRAYLIST_HUD, "background", "Background", "Draw dark box behind entries", "ArrayList", true);
        arraylistHud = ForgeSettingStore.bool(Module.ARRAYLIST_HUD, "hud", "Include HUD", "Show HUD widgets in ArrayList", "ArrayList", false);
        arraylistRender = ForgeSettingStore.bool(Module.ARRAYLIST_HUD, "render", "Include Render", "Show Render mods in ArrayList", "ArrayList", true);
        arraylistPlayer = ForgeSettingStore.bool(Module.ARRAYLIST_HUD, "player", "Include Player", "Show Player/PvP mods in ArrayList", "ArrayList", true);
        arraylistOther = ForgeSettingStore.bool(Module.ARRAYLIST_HUD, "other", "Include Other", "Show Utility mods in ArrayList", "ArrayList", false);
        arraylistAlign = ForgeSettingStore.combo(Module.ARRAYLIST_HUD, "align", "Alignment", "Align list to Right or Left", "ArrayList", 0, "Right", "Left");

        clockDesign = ForgeSettingStore.combo(Module.CLOCK, "design", "Design", "Simple digital or Fancy format", "Clock", 0, "Simple", "Fancy");
        compassDesign = ForgeSettingStore.combo(Module.COMPASS_HUD, "design", "Design", "Simple or Detailed compass bar", "Compass", 0, "Simple", "Fancy");
        compassWidth = ForgeSettingStore.num(Module.COMPASS_HUD, "width", "Width", "Compass bar width", "Compass", 180, 50, 450, true, "px");
        coordsDesign = ForgeSettingStore.combo(Module.COORDINATES, "design", "Design", "Single-line or Multi-line XYZ", "Coords", 0, "Simple", "Fancy");
        cpsRightClick = ForgeSettingStore.bool(Module.CPS, "rightClick", "Show Right Click", "Include RMB CPS alongside LMB", "CPS", true);
        keystrokesSpace = ForgeSettingStore.bool(Module.KEYSTROKES, "space", "Show Spacebar", "Include Spacebar keycap", "Keystrokes", true);
        keystrokesUnmarked = ForgeSettingStore.bool(Module.KEYSTROKES, "unmarked", "Unmarked Keys", "Hide letters on keycaps", "Keystrokes", false);
        memoryDesign = ForgeSettingStore.combo(Module.MEMORY_HUD, "design", "Design", "Simple text or Fancy bar", "Memory", 0, "Simple", "Fancy");
        minimapW = ForgeSettingStore.num(Module.MINIMAP_HUD, "width", "Width", "Minimap width", "Minimap", 110, 40, 180, true, "px");
        minimapH = ForgeSettingStore.num(Module.MINIMAP_HUD, "height", "Height", "Minimap height", "Minimap", 70, 40, 180, true, "px");
        minimapAlpha = ForgeSettingStore.num(Module.MINIMAP_HUD, "alpha", "Opacity", "Minimap transparency", "Minimap", 1.0f, 0.1f, 1.0f, false, "");
        modernHotbarDesign = ForgeSettingStore.combo(Module.MODERN_HOTBAR, "design", "Design", "Normal or Minimal hotbar", "ModernHotbar", 0, "Normal", "Chill", "Minimal");
        modernHotbarSmooth = ForgeSettingStore.bool(Module.MODERN_HOTBAR, "smooth", "Smooth Selection", "Spring-animate active hotbar slot", "ModernHotbar", true);
        nameDisplayPrefix = ForgeSettingStore.combo(Module.NAME_DISPLAY_HUD, "prefix", "Prefix", "Prefix label before player name", "NameDisplay", 0, "Name", "IGN", "None");
        packDisplayCompact = ForgeSettingStore.bool(Module.PACK_DISPLAY_HUD, "compact", "Compact Mode", "Hide resource pack description", "PackDisplay", false);
        playerDisplayYaw = ForgeSettingStore.num(Module.PLAYER_DISPLAY_HUD, "yawOffset", "Yaw Offset", "Preview model rotation angle", "PlayerDisplay", 0, -90, 120, true, "deg");
        playerListMax = ForgeSettingStore.num(Module.PLAYER_LIST_HUD, "max", "Max Players", "Max nearby players listed", "PlayerList", 16, 1, 100, true, "");
        potionStatusCompact = ForgeSettingStore.bool(Module.POTION_HUD, "compact", "Compact Mode", "Hide effect names and show timers only", "PotionStatus", false);
        rearviewW = ForgeSettingStore.num(Module.REARVIEW_HUD, "width", "Width", "Rearview mirror width", "Rearview", 190, 40, 500, true, "px");
        rearviewH = ForgeSettingStore.num(Module.REARVIEW_HUD, "height", "Height", "Rearview mirror height", "Rearview", 100, 40, 500, true, "px");
        rearviewFps = ForgeSettingStore.num(Module.REARVIEW_HUD, "fps", "Update FPS", "Rearview mirror refresh rate", "Rearview", 60, 1, 120, true, " FPS");
        rearviewFov = ForgeSettingStore.num(Module.REARVIEW_HUD, "fov", "Mirror FOV", "Rearview camera field of view", "Rearview", 70, 30, 120, true, "");
        rearviewLockCam = ForgeSettingStore.bool(Module.REARVIEW_HUD, "lockCamera", "Lock Pitch", "Keep rearview camera level", "Rearview", true);
        rearviewAlpha = ForgeSettingStore.num(Module.REARVIEW_HUD, "alpha", "Opacity", "Rearview transparency", "Rearview", 1.0f, 0.1f, 1.0f, false, "");
        scoreboardBg = ForgeSettingStore.bool(Module.GRIM_SCOREBOARD, "background", "Background", "Draw dark box behind scoreboard", "Scoreboard", true);
        scoreboardNums = ForgeSettingStore.bool(Module.GRIM_SCOREBOARD, "numbers", "Show Numbers", "Display red score numbers on right", "Scoreboard", true);
        scoreboardShadow = ForgeSettingStore.bool(Module.GRIM_SCOREBOARD, "shadow", "Text Shadow", "Draw shadow under scoreboard text", "Scoreboard", false);
        scriptHudScale = ForgeSettingStore.num(Module.SCRIPT_HUD, "scale", "Scale", "Script HUD text scale", "ScriptHUD", 1.0f, 0.5f, 2.5f, false, "x");
        scriptHudSpacing = ForgeSettingStore.num(Module.SCRIPT_HUD, "spacing", "Line Spacing", "Vertical gap between lines", "ScriptHUD", 1.0f, 0.0f, 4.0f, false, "");
        scriptHudBg = ForgeSettingStore.bool(Module.SCRIPT_HUD, "background", "Background", "Draw dark box behind script HUD", "ScriptHUD", true);
        scriptHudIcon = ForgeSettingStore.bool(Module.SCRIPT_HUD, "icon", "Show Icons", "Display icons next to script lines", "ScriptHUD", true);
        scriptHudReload = ForgeSettingStore.key(Module.SCRIPT_HUD, "reloadKey", "Reload Key", "Hot-reload script HUD file", "ScriptHUD", Keyboard.KEY_NONE);
        soundSubtitlesMax = ForgeSettingStore.num(Module.SOUND_SUBTITLES_HUD, "max", "Max Subtitles", "Max concurrent sound subtitles", "Subtitles", 3, 1, 10, true, "");
        speedometerGraph = ForgeSettingStore.bool(Module.SPEEDOMETER_HUD, "graph", "Speed Graph", "Show live speed history graph", "Speedometer", true);
        stopwatchKey = ForgeSettingStore.key(Module.STOPWATCH_HUD, "keybind", "Start / Pause Key", "Toggle stopwatch timer", "Stopwatch", Keyboard.KEY_P);
        targetInfoRing = ForgeSettingStore.bool(Module.TARGET_INFO_HUD, "ring", "Health Ring", "Show circular HP indicator", "TargetInfo", true);
        targetInfoHitFx = ForgeSettingStore.bool(Module.TARGET_INFO_HUD, "hitEffect", "Hit Effect", "Pulse card on melee hit", "TargetInfo", true);
        targetInfoFollow = ForgeSettingStore.bool(Module.TARGET_INFO_HUD, "follow", "Follow Target", "Track last attacked player", "TargetInfo", true);
        targetInfoScale = ForgeSettingStore.num(Module.TARGET_INFO_HUD, "scale", "Preview Scale", "Target card scale multiplier", "TargetInfo", 2.5f, 1.0f, 6.0f, false, "x");
        waypointKey = ForgeSettingStore.key(Module.WAYPOINT_HUD, "keybind", "Add Waypoint Key", "Quickly add waypoint at player pos", "Waypoint", Keyboard.KEY_B);
        imageRadius = ForgeSettingStore.num(Module.IMAGE_DISPLAY_HUD, "radius", "Corner Radius", "Image corner rounding", "ImageDisplay", 6, 0, 64, true, "px");
        imageAlpha = ForgeSettingStore.num(Module.IMAGE_DISPLAY_HUD, "alpha", "Opacity", "Image transparency", "ImageDisplay", 1.0f, 0.0f, 1.0f, false, "");
        imageShadow = ForgeSettingStore.bool(Module.IMAGE_DISPLAY_HUD, "shadow", "Shadow", "Draw subtle border/shadow", "ImageDisplay", false);
        itemInfoPotionColor = ForgeSettingStore.bool(Module.ITEM_INFO_HUD, "potionColor", "Potion Tint", "Color text by potion effect", "ItemInfo", false);

        /* ---- PHASE 5: Utility, Chat, Tab & Integration ---- */
        chatSmooth = ForgeSettingStore.bool(Module.CHAT_CLEAR_BG, "smooth", "Smooth Chat", "Slide incoming chat messages smoothly", "Chat", true);
        chatSmoothSpeed = ForgeSettingStore.num(Module.CHAT_CLEAR_BG, "smoothSpeed", "Smooth Speed", "Chat slide animation speed", "Chat", 4, 1, 10, true, "");
        chatHead = ForgeSettingStore.bool(Module.CHAT_CLEAR_BG, "head", "Player Heads", "Show player avatar next to chat messages", "Chat", false);
        chatInfinity = ForgeSettingStore.bool(Module.CHAT_CLEAR_BG, "infinity", "Infinite History", "Keep unlimited chat history", "Chat", false);
        chatBg = ForgeSettingStore.bool(Module.CHAT_CLEAR_BG, "background", "Chat Background", "Show dark box behind chat lines", "Chat", false);
        chatCompact = ForgeSettingStore.bool(Module.CHAT_CLEAR_BG, "compact", "Compact Duplicates", "Combine repeated chat messages [x2]", "Chat", false);

        chatTranslateLang = ForgeSettingStore.combo(Module.CHAT_TRANSLATE, "language", "Target Language", "Language to translate chat into", "ChatTranslate", 0, "Vietnamese", "English", "Japanese", "Korean", "Chinese");

        tabBg = ForgeSettingStore.bool(Module.TAB_EDITOR, "background", "Tab Background", "Show background behind player tab list", "TabEditor", true);
        tabHead = ForgeSettingStore.bool(Module.TAB_EDITOR, "head", "Player Heads", "Show player faces in tab list", "TabEditor", true);

        invAnim = ForgeSettingStore.bool(Module.INVENTORY_TWEAKS, "animation", "Open Animation", "Animate inventory opening", "Inventory", false);
        invAnimType = ForgeSettingStore.combo(Module.INVENTORY_TWEAKS, "animType", "Animation Type", "Inventory open transition style", "Inventory", 0, "Normal", "BackInOut");
        invBg = ForgeSettingStore.bool(Module.INVENTORY_TWEAKS, "background", "Dark Background", "Dim screen behind inventory", "Inventory", true);
        invPreventPotionShift = ForgeSettingStore.bool(Module.INVENTORY_TWEAKS, "preventPotionShift", "Prevent Potion Shift", "Keep inventory centered when potions are active", "Inventory", true);
        invParticle = ForgeSettingStore.bool(Module.INVENTORY_TWEAKS, "particle", "Background Particles", "Subtle particles in inventory screen", "Inventory", false);

        clientSpooferType = ForgeSettingStore.combo(Module.CLIENT_SPOOFER, "type", "Brand", "Client brand sent to servers", "ClientSpoofer", 0, "Vanilla", "Forge", "Lunar", "Badlion");

        hypixelAutoGG = ForgeSettingStore.bool(Module.AUTO_GG, "autogg", "Auto GG", "Send GG automatically when game ends", "Hypixel", true);
        hypixelAutoGGDelay = ForgeSettingStore.num(Module.AUTO_GG, "autoggDelay", "Auto GG Delay", "Seconds before sending GG", "Hypixel", 3, 0, 5, true, "s");
        hypixelAutoPlay = ForgeSettingStore.bool(Module.AUTO_GG, "autoPlay", "Auto Play", "Queue next game automatically", "Hypixel", false);
        hypixelAutoPlayDelay = ForgeSettingStore.num(Module.AUTO_GG, "autoPlayDelay", "Auto Play Delay", "Seconds before queueing next game", "Hypixel", 3, 0, 5, true, "s");
        hypixelAutoTip = ForgeSettingStore.bool(Module.AUTO_GG, "autoTip", "Auto Tip", "Automatically tip active boosters", "Hypixel", true);
        hypixelAntiL = ForgeSettingStore.bool(Module.AUTO_GG, "antiL", "Anti-L Filter", "Hide toxic 'L' messages in chat", "Hypixel", false);

        quickPlayKey = ForgeSettingStore.key(Module.HYPIXEL_QUICK_PLAY, "keybind", "Quick Play Key", "Open Quick Play menu", "QuickPlay", Keyboard.KEY_N);
        minemenAutoPlay = ForgeSettingStore.bool(Module.MINEMEN, "autoPlay", "Auto Play", "Re-queue Minemen duels automatically", "Minemen", false);

        killSoundVol = ForgeSettingStore.num(Module.KILL_SOUNDS, "volume", "Volume", "Kill sound effect volume", "KillSounds", 0.5f, 0.0f, 1.0f, false, "");
        killSoundCustom = ForgeSettingStore.bool(Module.KILL_SOUNDS, "customSound", "Custom Sound", "Use custom kill sound file", "KillSounds", false);

        mechKeyboard = ForgeSettingStore.bool(Module.MECHVIBES, "keyboard", "Keyboard Sound", "Play mechanical switch sound on key press", "Mechvibes", true);
        mechKeyType = ForgeSettingStore.combo(Module.MECHVIBES, "keyType", "Switch Type", "Mechanical key switch acoustic profile", "Mechvibes", 0, "NK Cream", "MX Blue", "MX Brown", "MX Red", "Topre");
        mechKeyVol = ForgeSettingStore.num(Module.MECHVIBES, "keyVol", "Keyboard Volume", "Key switch sound volume", "Mechvibes", 0.5f, 0.0f, 1.0f, false, "");
        mechMouse = ForgeSettingStore.bool(Module.MECHVIBES, "mouse", "Mouse Sound", "Play click sound on mouse press", "Mechvibes", true);
        mechMouseVol = ForgeSettingStore.num(Module.MECHVIBES, "mouseVol", "Mouse Volume", "Mouse click sound volume", "Mechvibes", 0.5f, 0.0f, 1.0f, false, "");

        sndNote = ForgeSettingStore.num(Module.SOUND_TWEAKS, "note", "Note Blocks", "Note block volume", "SoundModifier", 100, 0, 100, true, "%");
        sndTnt = ForgeSettingStore.num(Module.SOUND_TWEAKS, "tnt", "TNT & Explosions", "Explosion volume", "SoundModifier", 100, 0, 100, true, "%");
        sndPortal = ForgeSettingStore.num(Module.SOUND_TWEAKS, "portal", "Nether Portals", "Portal hum volume", "SoundModifier", 100, 0, 100, true, "%");
        sndStep = ForgeSettingStore.num(Module.SOUND_TWEAKS, "step", "Footsteps", "Footstep sound volume", "SoundModifier", 100, 0, 100, true, "%");
        sndMobs = ForgeSettingStore.num(Module.SOUND_TWEAKS, "mobs", "Mobs", "Mob sound volume", "SoundModifier", 100, 0, 100, true, "%");
        sndRecords = ForgeSettingStore.num(Module.SOUND_TWEAKS, "records", "Music Discs", "Jukebox record volume", "SoundModifier", 100, 0, 100, true, "%");
        sndFireworks = ForgeSettingStore.num(Module.SOUND_TWEAKS, "fireworks", "Fireworks", "Firework blast volume", "SoundModifier", 100, 0, 100, true, "%");

        screenshotMsg = ForgeSettingStore.bool(Module.SCREENSHOT_COPY, "message", "Chat Message", "Show screenshot saved message in chat", "Screenshot", true);
        screenshotClipboard = ForgeSettingStore.bool(Module.SCREENSHOT_COPY, "clipboard", "Copy to Clipboard", "Copy screenshot directly to system clipboard", "Screenshot", true);

        browserW = ForgeSettingStore.num(Module.WEB_BROWSER, "width", "Width", "Quick browser panel width", "WebBrowser", 190, 60, 500, true, "px");
        browserH = ForgeSettingStore.num(Module.WEB_BROWSER, "height", "Height", "Quick browser panel height", "WebBrowser", 100, 60, 500, true, "px");
        browserAlpha = ForgeSettingStore.num(Module.WEB_BROWSER, "alpha", "Opacity", "Quick browser transparency", "WebBrowser", 1.0f, 0.2f, 1.0f, false, "");
        browserKey = ForgeSettingStore.key(Module.WEB_BROWSER, "keybind", "Open Key", "Key to open Quick Browser", "WebBrowser", Keyboard.KEY_J);
    }
}
