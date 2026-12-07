package mix.client.ornithe.gui;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.hud.HudUtilitySuite;
import mix.client.ornithe.gui.LiteBackend;
import mix.client.ornithe.mods.ForgeSettingStore;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.Session;

/**
 * Ornithe Fabric + Argentum/OpenGL adapter connecting {@link MixLite} (all 31 modules,
 * per-mod settings, per-profile persistence, Accent Theme, and GuiEditHudLite)
 * to the single unified {@code GuiMixMainMenuLite} & {@code GuiModMenuLite}.
 */
public final class OrnitheClientBridge implements LiteBackend {

    private static final OrnitheClientBridge INSTANCE = new OrnitheClientBridge();

    private OrnitheClientBridge() {
    }

    public static OrnitheClientBridge get() {
        return INSTANCE;
    }

    @Override
    public String clientName() {
        return MixLite.NAME;
    }

    @Override
    public String clientVersion() {
        return MixLite.VERSION;
    }

    @Override
    public String loaderTag() {
        return "Sodium";
    }

    @Override
    public String profileName() {
        return MixLite.get().profileName();
    }

    @Override
    public String playerName() {
        if (MixLite.get().isEnabled(MixLite.Module.NAME_PROTECT)) {
            return "MixPlayer";
        }
        Session session = Minecraft.getMinecraft().getSession();
        if (session != null && session.getUsername() != null && !session.getUsername().trim().isEmpty()) {
            return session.getUsername().trim();
        }
        return "Player";
    }

    @Override
    public boolean isOnlineSession() {
        Session session = Minecraft.getMinecraft().getSession();
        return session != null && session.getToken() != null && session.getToken().length() > 8;
    }

    @Override
    public int modMenuKeyCode() {
        return MixLite.get().modMenuKey();
    }

    @Override
    public void setModMenuKeyCode(int keyCode) {
        MixLite.get().setModMenuKey(keyCode);
    }

    @Override
    public List<ModuleEntry> modules() {
        List<ModuleEntry> out = new ArrayList<>();
        for (final MixLite.Module m : MixLite.Module.values()) {
            if (!MixLite.isMenuVisible(m)) continue;
            out.add(wrapModule(m));
        }
        return out;
    }

    private ModuleEntry wrapModule(final MixLite.Module m) {
        return new ModuleEntry() {
            @Override public String id() { return m.name(); }
            @Override public String name() { return m.label; }
            @Override public String description() { return m.description; }
            @Override public String icon() { return m.icon; }
            @Override public ModGroup group() { return mapGroup(m); }
            @Override public boolean isHud() { return m.hudWidget; }
            @Override public boolean isEnabled() { return MixLite.get().isEnabled(m); }
            @Override public void toggle() { MixLite.get().toggle(m); }
            @Override public boolean hasSettings() { return MixLite.get().hasSettings(m); }
            @Override public List<SettingEntry> settings() { return buildModuleSettings(m); }
            @Override public boolean isFavorite() { return MixLite.get().isFavorite(m); }
            @Override public void toggleFavorite() { MixLite.get().toggleFavorite(m); }
        };
    }

    private static ModGroup mapGroup(MixLite.Module m) {
        if (m.hudWidget) return ModGroup.HUD;
        if (m == MixLite.Module.TIME_CHANGER || m == MixLite.Module.WEATHER_CHANGER) return ModGroup.WORLD;
        if (m == MixLite.Module.FULLBRIGHT || m == MixLite.Module.HIT_COLOR
                || m == MixLite.Module.OLD_ANIMATIONS || m == MixLite.Module.SLOW_SWING
                || m == MixLite.Module.NO_HURT_CAM || m == MixLite.Module.MINIMAL_VIEW_BOBBING
                || m == MixLite.Module.HIDE_SCOREBOARD || m == MixLite.Module.FOV_MODIFIER
                || m == MixLite.Module.FAR_CAMERA || m == MixLite.Module.CLEAR_WATER
                || m == MixLite.Module.BLOCK_OVERLAY || m == MixLite.Module.CROSSHAIR
                || m == MixLite.Module.CHAT_CLEAR_BG || m == MixLite.Module.NO_PUMPKIN_BLUR
                || m == MixLite.Module.NAMETAG_SELF || m == MixLite.Module.LOW_FIRE
                || m == MixLite.Module.CUSTOM_HELD_ITEMS || m == MixLite.Module.DAMAGE_TINT
                || m == MixLite.Module.FPS_SPOOFER || m == MixLite.Module.CLICK_EFFECT
                || m == MixLite.Module.MODERN_HOTBAR || m == MixLite.Module.HITBOX
                || m == MixLite.Module.GLINT_COLORIZER || m == MixLite.Module.VIGNETTE_TWEAKS
                || m == MixLite.Module.ITEM_PHYSICS || m == MixLite.Module.MOUNT_OPACITY
                || m == MixLite.Module.NUMERICAL_ENCHANTMENTS || m == MixLite.Module.TNT_COUNTDOWN
                || m == MixLite.Module.DROPPED_ITEM_SCALE || m == MixLite.Module.PARTICLE_MULTIPLIER
                || m == MixLite.Module.TEXT_SHADOW_CLEAN || m == MixLite.Module.SMOOTH_SKIES
                || m == MixLite.Module.BETTER_SCREENS || m == MixLite.Module.NO_BEACON_BEAM
                || m == MixLite.Module.NO_BLINDNESS || m == MixLite.Module.GUI_BG_BLUR
                || m == MixLite.Module.BETTER_NIGHT_VISION || m == MixLite.Module.SHAKE_TWEAKS
                || m == MixLite.Module.HIDE_SCOREBOARD_NUMS || m == MixLite.Module.CLIENT_BADGE) {
            return ModGroup.RENDER;
        }
        return ModGroup.PVP;
    }

    private List<SettingEntry> buildModuleSettings(MixLite.Module m) {
        List<SettingEntry> list = new ArrayList<>();
        final MixLite mix = MixLite.get();

        // Master Enable toggle at the top of EVERY module (exact OneClient "General -> Enabled" pattern)
        final String enableTab = (m == MixLite.Module.BLOCK_OVERLAY) ? "Outline" : "General";
        list.add(new SettingEntry() {
            @Override public String id() { return "enable_" + m.name(); }
            @Override public String name() { return "Enable " + m.label; }
            @Override public String description() { return m.description; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public String tab() { return enableTab; }
            @Override public String section() { return "General"; }
            @Override public boolean boolValue() { return mix.isEnabled(m); }
            @Override public void setBool(boolean v) {
                if (mix.isEnabled(m) != v) mix.toggle(m);
            }
        });

        if (m.hudWidget) {
            list.add(new SettingEntry() {
                @Override public String id() { return "widgetSize_" + m.name(); }
                @Override public String name() { return "Size"; }
                @Override public String description() { return "Grim 1:1 widget scale (50% - 200%, 1% step)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Appearance"; }
                @Override public String section() { return "Layout & Size"; }
                @Override public float sliderValue() { return mix.widgetScale(m); }
                @Override public float sliderMin() { return 0.50f; }
                @Override public float sliderMax() { return 2.00f; }
                @Override public void setSlider(float v) { mix.setWidgetScale(m, v); mix.saveConfig(); }
                @Override public String sliderText() { return Math.round(mix.widgetScale(m) * 100.0f) + "%"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hudBg"; }
                @Override public String name() { return "Show Background"; }
                @Override public String description() { return "Frosted matte card behind HUD widgets"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public String tab() { return "Appearance"; }
                @Override public String section() { return "Background & Text"; }
                @Override public boolean boolValue() { return mix.hudBackground(); }
                @Override public void setBool(boolean v) { mix.setHudBackground(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hudShadow"; }
                @Override public String name() { return "Text Shadow"; }
                @Override public String description() { return "Drop shadow behind HUD text (OneClient default ON)"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public String tab() { return "Appearance"; }
                @Override public String section() { return "Background & Text"; }
                @Override public boolean boolValue() { return mix.hudTextShadow(); }
                @Override public void setBool(boolean v) { mix.setHudTextShadow(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hudOpacity"; }
                @Override public String name() { return "Background Opacity"; }
                @Override public String description() { return "Transparency of HUD card surfaces"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Appearance"; }
                @Override public String section() { return "Background & Text"; }
                @Override public float sliderValue() { return mix.hudOpacity(); }
                @Override public float sliderMin() { return 0.25f; }
                @Override public float sliderMax() { return 1.0f; }
                @Override public void setSlider(float v) { mix.setHudOpacity(v); }
                @Override public String sliderText() { return Math.round(mix.hudOpacity() * 100) + "%"; }
            });
            if (m != MixLite.Module.MEDIA_PLAYER_HUD
                    && m != MixLite.Module.LYRICS_HUD
                    && m != MixLite.Module.GRIM_INFO_PILL
                    && m != MixLite.Module.TARGET_INFO_HUD
                    && ForgeSettingStore.hasSettings(m)) {
                list.addAll(ForgeSettingStore.entriesFor(m));
                return list;
            }
            if (m == MixLite.Module.CLOCK || m == MixLite.Module.INGAME_TIME_HUD) {
                list.add(new SettingEntry() {
                    @Override public String id() { return "clock24Hour"; }
                    @Override public String name() { return "24-Hour Clock"; }
                    @Override public String description() { return "Use 24-hour time instead of 12-hour AM/PM"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Format"; }
                    @Override public boolean boolValue() { return mix.clock24Hour(); }
                    @Override public void setBool(boolean v) { mix.setClock24Hour(v); }
                });
            } else if (m == MixLite.Module.CUSTOM_TEXT_HUD) {
                list.add(new SettingEntry() {
                    @Override public String id() { return "customTextPreset"; }
                    @Override public String name() { return "Banner Text Preset"; }
                    @Override public String description() { return "Cycle displayed Custom Text HUD label"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Content"; }
                    @Override public String choiceLabel() { return mix.customTextLabel(); }
                    @Override public void cycleChoice() { mix.cycleCustomTextPreset(); }
                });
            } else if (m == MixLite.Module.GRIM_INFO_PILL) {
                list.add(new SettingEntry() {
                    @Override public String id() { return "infoPillFps"; }
                    @Override public String name() { return "Show FPS"; }
                    @Override public String description() { return "Include smoothed FPS counter in Info Pill"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Elements"; }
                    @Override public boolean boolValue() { return mix.infoPillFps(); }
                    @Override public void setBool(boolean v) { mix.setInfoPillFps(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "infoPillBps"; }
                    @Override public String name() { return "Show BPS"; }
                    @Override public String description() { return "Include smoothed movement speed (blocks/sec)"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Elements"; }
                    @Override public boolean boolValue() { return mix.infoPillBps(); }
                    @Override public void setBool(boolean v) { mix.setInfoPillBps(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "infoPillPing"; }
                    @Override public String name() { return "Show Ping"; }
                    @Override public String description() { return "Include live server latency"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Elements"; }
                    @Override public boolean boolValue() { return mix.infoPillPing(); }
                    @Override public void setBool(boolean v) { mix.setInfoPillPing(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "infoPillCps"; }
                    @Override public String name() { return "Show CPS"; }
                    @Override public String description() { return "Include left & right CPS counter"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Elements"; }
                    @Override public boolean boolValue() { return mix.infoPillCps(); }
                    @Override public void setBool(boolean v) { mix.setInfoPillCps(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "infoPillCoords"; }
                    @Override public String name() { return "Show Coordinates"; }
                    @Override public String description() { return "Include live XYZ coordinates"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Elements"; }
                    @Override public boolean boolValue() { return mix.infoPillCoords(); }
                    @Override public void setBool(boolean v) { mix.setInfoPillCoords(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "infoPillServer"; }
                    @Override public String name() { return "Show Server"; }
                    @Override public String description() { return "Include connected server address"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Elements"; }
                    @Override public boolean boolValue() { return mix.infoPillServer(); }
                    @Override public void setBool(boolean v) { mix.setInfoPillServer(v); }
                });
            } else if (m == MixLite.Module.MEDIA_PLAYER_HUD) {
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaPlayerStyle"; }
                    @Override public String name() { return "Player Style"; }
                    @Override public String description() { return "Grim Island, Grim Card, or Both simultaneously"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Player Style"; }
                    @Override public String choiceLabel() { return mix.mediaPlayerStyleLabel(); }
                    @Override public void cycleChoice() { mix.cycleMediaPlayerStyle(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaBarsMode"; }
                    @Override public String name() { return "Bars Color Mode"; }
                    @Override public String description() { return "Static white/accent or Synced to live album cover color (Grim 1:1)"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Player Style"; }
                    @Override public String choiceLabel() { return mix.mediaBarsModeLabel(); }
                    @Override public void cycleChoice() { mix.cycleMediaBarsMode(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaIslandTime"; }
                    @Override public String name() { return "Island Show Time"; }
                    @Override public String description() { return "Display live clock (HH:mm) on the left side of the Island"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Island Status"; }
                    @Override public boolean boolValue() { return mix.mediaIslandTime(); }
                    @Override public void setBool(boolean v) { mix.setMediaIslandTime(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaIslandPing"; }
                    @Override public String name() { return "Island Show Ping"; }
                    @Override public String description() { return "Display 5-bar signal strength icon on the right side of the Island"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Island Status"; }
                    @Override public boolean boolValue() { return mix.mediaIslandPing(); }
                    @Override public void setBool(boolean v) { mix.setMediaIslandPing(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaIslandLyrics"; }
                    @Override public String name() { return "Show Synced Lyrics"; }
                    @Override public String description() { return "Display live synced lyrics inside the Island & Card"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Lyrics"; }
                    @Override public boolean boolValue() { return mix.mediaIslandLyrics(); }
                    @Override public void setBool(boolean v) { mix.setMediaIslandLyrics(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "floatingScreenLyrics"; }
                    @Override public String name() { return "Screen Lyrics"; }
                    @Override public String description() { return "Show live synced lyrics directly on screen (ShowTheLyrics 2.2.2 engine)"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public boolean boolValue() { return mix.floatingScreenLyrics(); }
                    @Override public void setBool(boolean v) { mix.setFloatingScreenLyrics(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsPreset"; }
                    @Override public String name() { return "Lyrics Preset"; }
                    @Override public String description() { return "11 built-in ShowTheLyrics presets (Clean, Neon, Music Video, Rainbow Wave, Karaoke, Sunset, Retro, Elegant, Dreamy, Poster, PvP)"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsPresetLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsPreset(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsLayoutMode"; }
                    @Override public String name() { return "Layout Mode"; }
                    @Override public String description() { return "Lines (full lyric line), Words (punchy active chunks), or Scatter (PvP floating words)"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsLayoutModeLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsLayoutMode(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsHudSpot"; }
                    @Override public String name() { return "Screen Spot"; }
                    @Override public String description() { return "Where on-screen lyrics appear (Bottom, Top, Center, Left, Right)"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsHudSpotLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsHudSpot(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsAppearAnim"; }
                    @Override public String name() { return "Appear Animation"; }
                    @Override public String description() { return "Line entrance style: Fade, Pop, Rise, Wave, or Typewriter"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsAppearAnimLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsAppearAnim(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsIdleAnim"; }
                    @Override public String name() { return "Idle Motion"; }
                    @Override public String description() { return "Subtle motion while held: None, Float, Pulse, Sway, or Wave"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsIdleAnimLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsIdleAnim(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsColorMode"; }
                    @Override public String name() { return "Color Mode"; }
                    @Override public String description() { return "Solid palette, 2-color Gradient, Rainbow Flow, or Album Cover color"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsColorModeLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsColorMode(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsAccentPalette"; }
                    @Override public String name() { return "Accent Palette"; }
                    @Override public String description() { return "ShowTheLyrics curated colors (Cream, Ice, Orchid, Honey, Coral, Mint, Lavender, Blush, Sage, Slate)"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsAccentPaletteLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsAccentPalette(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsGlowMode"; }
                    @Override public String name() { return "Glow Effect"; }
                    @Override public String description() { return "Off, Soft aura, or Strong neon glow behind lyrics"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public String choiceLabel() { return mix.lyricsGlowModeLabel(); }
                    @Override public void cycleChoice() { mix.cycleLyricsGlowMode(); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsUppercase"; }
                    @Override public String name() { return "Uppercase"; }
                    @Override public String description() { return "Render on-screen lyrics in ALL CAPS (Music Video / Poster / PvP)"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public boolean boolValue() { return mix.lyricsUppercase(); }
                    @Override public void setBool(boolean v) { mix.setLyricsUppercase(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsOutline"; }
                    @Override public String name() { return "Text Outline"; }
                    @Override public String description() { return "Crisp dark 4-way outline around lyrics (Karaoke / Poster)"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public boolean boolValue() { return mix.lyricsOutline(); }
                    @Override public void setBool(boolean v) { mix.setLyricsOutline(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsSparkle"; }
                    @Override public String name() { return "Text Sparkles"; }
                    @Override public String description() { return "Twinkling star glints around active lyrics (Dreamy preset)"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public boolean boolValue() { return mix.lyricsSparkle(); }
                    @Override public void setBool(boolean v) { mix.setLyricsSparkle(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsAlternateSides"; }
                    @Override public String name() { return "Alternate Sides"; }
                    @Override public String description() { return "Alternate each new lyric line between Left and Right side of screen"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public boolean boolValue() { return mix.lyricsAlternateSides(); }
                    @Override public void setBool(boolean v) { mix.setLyricsAlternateSides(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "floatingLyricsScale"; }
                    @Override public String name() { return "Screen Lyrics Scale"; }
                    @Override public String description() { return "Size of on-screen lyrics (0.60x - 2.00x)"; }
                    @Override public SettingKind kind() { return SettingKind.SLIDER; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Screen Lyrics"; }
                    @Override public float sliderValue() { return mix.floatingLyricsScale(); }
                    @Override public float sliderMin() { return 0.60f; }
                    @Override public float sliderMax() { return 2.00f; }
                    @Override public void setSlider(float v) { mix.setFloatingLyricsScale(v); }
                    @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.floatingLyricsScale()); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaShowCover"; }
                    @Override public String name() { return "Show Album Cover"; }
                    @Override public String description() { return "Display live rounded album artwork in Island & Card"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Player Display"; }
                    @Override public boolean boolValue() { return mix.mediaShowCover(); }
                    @Override public void setBool(boolean v) { mix.setMediaShowCover(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaShowProgress"; }
                    @Override public String name() { return "Show Progress Bar"; }
                    @Override public String description() { return "Display elapsed / remaining timeline bar on the Card"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Player Display"; }
                    @Override public boolean boolValue() { return mix.mediaShowProgress(); }
                    @Override public void setBool(boolean v) { mix.setMediaShowProgress(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaPlayPauseKey"; }
                    @Override public String name() { return "Play / Pause Keybind"; }
                    @Override public String description() { return "Toggle media playback in-game"; }
                    @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                    @Override public String tab() { return "Controls"; }
                    @Override public String section() { return "Media Hotkeys"; }
                    @Override public int keyCode() { return mix.mediaPlayPauseKey(); }
                    @Override public void setKeyCode(int k) { mix.setMediaPlayPauseKey(k); }
                    @Override public String keyName() { return mix.mediaPlayPauseKey() <= 0 ? "NONE" : MixLite.keyName(mix.mediaPlayPauseKey()); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaNextKey"; }
                    @Override public String name() { return "Next Track Keybind"; }
                    @Override public String description() { return "Skip to next song in-game"; }
                    @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                    @Override public String tab() { return "Controls"; }
                    @Override public String section() { return "Media Hotkeys"; }
                    @Override public int keyCode() { return mix.mediaNextKey(); }
                    @Override public void setKeyCode(int k) { mix.setMediaNextKey(k); }
                    @Override public String keyName() { return mix.mediaNextKey() <= 0 ? "NONE" : MixLite.keyName(mix.mediaNextKey()); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "mediaPrevKey"; }
                    @Override public String name() { return "Previous Track Keybind"; }
                    @Override public String description() { return "Return to previous song in-game"; }
                    @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                    @Override public String tab() { return "Controls"; }
                    @Override public String section() { return "Media Hotkeys"; }
                    @Override public int keyCode() { return mix.mediaPrevKey(); }
                    @Override public void setKeyCode(int k) { mix.setMediaPrevKey(k); }
                    @Override public String keyName() { return mix.mediaPrevKey() <= 0 ? "NONE" : MixLite.keyName(mix.mediaPrevKey()); }
                });
            } else if (m == MixLite.Module.LYRICS_HUD) {
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsOffsetMs"; }
                    @Override public String name() { return "Sync Offset"; }
                    @Override public String description() { return "Shift synced lyrics timing earlier or later"; }
                    @Override public SettingKind kind() { return SettingKind.SLIDER; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Lyrics Timing"; }
                    @Override public float sliderValue() { return mix.lyricsOffsetMs(); }
                    @Override public float sliderMin() { return -3000f; }
                    @Override public float sliderMax() { return 3000f; }
                    @Override public void setSlider(float v) { mix.setLyricsOffsetMs(Math.round(v / 50.0f) * 50); }
                    @Override public String sliderText() {
                        int ms = mix.lyricsOffsetMs();
                        return String.format(Locale.ROOT, "%+.2fs", ms / 1000.0f);
                    }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsMultiLine"; }
                    @Override public String name() { return "Show Prev / Next Lines"; }
                    @Override public String description() { return "Display 3-line scrolling lyrics instead of 1 line"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Lyrics Display"; }
                    @Override public boolean boolValue() { return mix.lyricsMultiLine(); }
                    @Override public void setBool(boolean v) { mix.setLyricsMultiLine(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "lyricsKaraoke"; }
                    @Override public String name() { return "Karaoke Highlight"; }
                    @Override public String description() { return "Smoothly highlight active line with Accent color"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Lyrics Display"; }
                    @Override public boolean boolValue() { return mix.lyricsKaraoke(); }
                    @Override public void setBool(boolean v) { mix.setLyricsKaraoke(v); }
                });
            } else if (m == MixLite.Module.TARGET_INFO_HUD) {
                list.add(new SettingEntry() {
                    @Override public String id() { return "targetHudLook"; }
                    @Override public String name() { return "Look Mode"; }
                    @Override public String description() { return "Show Target HUD for the player/mob under your crosshair"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Targeting"; }
                    @Override public boolean boolValue() { return mix.targetHudLook(); }
                    @Override public void setBool(boolean v) { mix.setTargetHudLook(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "targetHudFollow"; }
                    @Override public String name() { return "Follow Target"; }
                    @Override public String description() { return "Keep tracking the last player you hit in combat"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Targeting"; }
                    @Override public boolean boolValue() { return mix.targetHudFollow(); }
                    @Override public void setBool(boolean v) { mix.setTargetHudFollow(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "targetHudPercent"; }
                    @Override public String name() { return "Percentage HP"; }
                    @Override public String description() { return "Display target health as percentage instead of HP value"; }
                    @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Display"; }
                    @Override public boolean boolValue() { return mix.targetHudPercent(); }
                    @Override public void setBool(boolean v) { mix.setTargetHudPercent(v); }
                });
                list.add(new SettingEntry() {
                    @Override public String id() { return "targetHudArmorMode"; }
                    @Override public String name() { return "Armor Display"; }
                    @Override public String description() { return "Show target armor as None, Value, or secondary Bar"; }
                    @Override public SettingKind kind() { return SettingKind.CHOICE; }
                    @Override public String tab() { return "General"; }
                    @Override public String section() { return "Display"; }
                    @Override public String choiceLabel() { return mix.targetHudArmorLabel(); }
                    @Override public void cycleChoice() { mix.cycleTargetHudArmor(); }
                });
            }
            return list;
        }
        if (ForgeSettingStore.hasSettings(m)) {
            list.addAll(ForgeSettingStore.entriesFor(m));
            return list;
        }
        if (m == MixLite.Module.ZOOM) {
            list.add(new SettingEntry() {
                @Override public String id() { return "zoomStrength"; }
                @Override public String name() { return "Zoom Strength"; }
                @Override public String description() { return "Optical magnification"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.zoomStrength(); }
                @Override public float sliderMin() { return 2.0f; }
                @Override public float sliderMax() { return 8.0f; }
                @Override public void setSlider(float v) { mix.setZoomStrength(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.1fx", mix.zoomStrength()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "zoomSmooth"; }
                @Override public String name() { return "Smooth Camera"; }
                @Override public String description() { return "Cinematic mouse smoothing while zooming"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.zoomSmoothCamera(); }
                @Override public void setBool(boolean v) { mix.setZoomSmoothCamera(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "zoomSmoothTrans"; }
                @Override public String name() { return "Smooth Transition"; }
                @Override public String description() { return "Smoothly animate FOV zoom in and out"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.zoomSmoothTransition(); }
                @Override public void setBool(boolean v) { mix.setZoomSmoothTransition(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "zoomScroll"; }
                @Override public String name() { return "Scroll Zoom"; }
                @Override public String description() { return "Use mouse wheel while zooming to adjust zoom depth"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.zoomScrollAdjust(); }
                @Override public void setBool(boolean v) { mix.setZoomScrollAdjust(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "zoomHideHand"; }
                @Override public String name() { return "Hide Hand"; }
                @Override public String description() { return "Hide first-person hand & held item while zooming"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.zoomHideHand(); }
                @Override public void setBool(boolean v) { mix.setZoomHideHand(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "zoomHideHud"; }
                @Override public String name() { return "Hide HUD"; }
                @Override public String description() { return "Hide HUD overlays while zooming"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.zoomHideHud(); }
                @Override public void setBool(boolean v) { mix.setZoomHideHud(v); }
            });
            list.add(zoomKeySetting(mix));
        } else if (m == MixLite.Module.FREELOOK) {
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookKey"; }
                @Override public String name() { return "Activate Freelook"; }
                @Override public String description() { return "Keybind to activate 360-degree Freelook"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.freelookKey(); }
                @Override public void setKeyCode(int k) { mix.setFreelookKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.freelookKey()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookPerspective"; }
                @Override public String name() { return "Perspective Type"; }
                @Override public String description() { return "Camera view used while Freelook is active"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.freelookPerspectiveLabel(); }
                @Override public void cycleChoice() { mix.cycleFreelookPerspective(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookPressMode"; }
                @Override public String name() { return "Press Mode"; }
                @Override public String description() { return "Hold, Toggle, or Smart (tap=toggle, hold=hold)"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.freelookPressModeLabel(); }
                @Override public void cycleChoice() { mix.cycleFreelookPressMode(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookHoldThreshold"; }
                @Override public String name() { return "Hold Threshold"; }
                @Override public String description() { return "Milliseconds before Smart mode acts as Hold"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.freelookHoldThreshold(); }
                @Override public float sliderMin() { return 50f; }
                @Override public float sliderMax() { return 1000f; }
                @Override public void setSlider(float v) { mix.setFreelookHoldThreshold(Math.round(v)); }
                @Override public String sliderText() { return mix.freelookHoldThreshold() + " ms"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookOnCycle"; }
                @Override public String name() { return "On Cycle Change"; }
                @Override public String description() { return "Behavior when pressing F5 during Freelook"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.freelookOnCycleLabel(); }
                @Override public void cycleChoice() { mix.cycleFreelookOnCycle(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookSmooth"; }
                @Override public String name() { return "Smooth Camera"; }
                @Override public String description() { return "Smooth spring interpolation when panning camera"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.freelookSmoothCamera(); }
                @Override public void setBool(boolean v) { mix.setFreelookSmoothCamera(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookSensitivity"; }
                @Override public String name() { return "Sensitivity (%)"; }
                @Override public String description() { return "Freelook mouse panning speed percentage"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.freelookSensitivity(); }
                @Override public float sliderMin() { return 10f; }
                @Override public float sliderMax() { return 250f; }
                @Override public void setSlider(float v) { mix.setFreelookSensitivity(Math.round(v)); }
                @Override public String sliderText() { return mix.freelookSensitivity() + "%"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookCinematic"; }
                @Override public String name() { return "Cinematic Camera (%)"; }
                @Override public String description() { return "Extra inertia damping for cinematic pans"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.freelookCinematic(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 100f; }
                @Override public void setSlider(float v) { mix.setFreelookCinematic(Math.round(v)); }
                @Override public String sliderText() { return mix.freelookCinematic() + "%"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookPitch"; }
                @Override public String name() { return "Pitch"; }
                @Override public String description() { return "Allow vertical camera pitch movement in Freelook"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.freelookPitchEnabled(); }
                @Override public void setBool(boolean v) { mix.setFreelookPitchEnabled(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookInvert"; }
                @Override public String name() { return "Invert Pitch"; }
                @Override public String description() { return "Invert vertical camera look during Freelook"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.freelookInvertPitch(); }
                @Override public void setBool(boolean v) { mix.setFreelookInvertPitch(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "freelookLockPitch"; }
                @Override public String name() { return "Lock Pitch"; }
                @Override public String description() { return "Clamp vertical pitch within -90 to +90 degrees"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.freelookLockPitch(); }
                @Override public void setBool(boolean v) { mix.setFreelookLockPitch(v); }
            });
        } else if (m == MixLite.Module.TAPLOOK) {
            list.add(new SettingEntry() {
                @Override public String id() { return "taplookKey"; }
                @Override public String name() { return "Taplook Keybind"; }
                @Override public String description() { return "Tap to cycle 3rd person camera"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.taplookKey(); }
                @Override public void setKeyCode(int k) { mix.setTaplookKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.taplookKey()); }
            });
        } else if (m == MixLite.Module.FOV_MODIFIER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "fovScale"; }
                @Override public String name() { return "FOV Multiplier"; }
                @Override public String description() { return "Custom field-of-view scale"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.fovScale(); }
                @Override public float sliderMin() { return 0.75f; }
                @Override public float sliderMax() { return 1.35f; }
                @Override public void setSlider(float v) { mix.setFovScale(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.fovScale()); }
            });
        } else if (m == MixLite.Module.FAR_CAMERA) {
            list.add(new SettingEntry() {
                @Override public String id() { return "farCameraDist"; }
                @Override public String name() { return "Camera Distance"; }
                @Override public String description() { return "Third-person camera distance in blocks"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.farCameraDistance(); }
                @Override public float sliderMin() { return 4.0f; }
                @Override public float sliderMax() { return 8.5f; }
                @Override public void setSlider(float v) { mix.setFarCameraDistance(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.1fb", mix.farCameraDistance()); }
            });
        } else if (m == MixLite.Module.CUSTOM_HELD_ITEMS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "heldItemScale"; }
                @Override public String name() { return "Held Item Scale"; }
                @Override public String description() { return "First-person held item size"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.heldItemScale(); }
                @Override public float sliderMin() { return 0.55f; }
                @Override public float sliderMax() { return 1.25f; }
                @Override public void setSlider(float v) { mix.setHeldItemScale(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.heldItemScale()); }
            });
        } else if (m == MixLite.Module.AUTO_TEXT) {
            list.add(new SettingEntry() {
                @Override public String id() { return "autoTextKey"; }
                @Override public String name() { return "Macro Keybind"; }
                @Override public String description() { return "Press key to send glhf!"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.autoTextKey(); }
                @Override public void setKeyCode(int k) { mix.setAutoTextKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.autoTextKey()); }
            });
        } else if (m == MixLite.Module.FPS_SPOOFER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "fpsMultiplier"; }
                @Override public String name() { return "FPS Multiplier"; }
                @Override public String description() { return "Displayed FPS scale factor"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.fpsMultiplier(); }
                @Override public float sliderMin() { return 1.0f; }
                @Override public float sliderMax() { return 5.0f; }
                @Override public void setSlider(float v) { mix.setFpsMultiplier(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.1fx", mix.fpsMultiplier()); }
            });
        } else if (m == MixLite.Module.QUICK_SWITCH) {
            list.add(new SettingEntry() {
                @Override public String id() { return "quickSwitchKey"; }
                @Override public String name() { return "Switch Keybind"; }
                @Override public String description() { return "Tap to swap hotbar slot 1 & 2"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.quickSwitchKey(); }
                @Override public void setKeyCode(int k) { mix.setQuickSwitchKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.quickSwitchKey()); }
            });
        } else if (m == MixLite.Module.CROSSHAIR) {
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairStyle"; }
                @Override public String name() { return "Crosshair Style"; }
                @Override public String description() { return "Cross, Circle, Square, or Dot Only"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.crosshairStyleLabel(); }
                @Override public void cycleChoice() { mix.cycleCrosshairStyle(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairSize"; }
                @Override public String name() { return "Crosshair Size"; }
                @Override public String description() { return "Arm length in pixels"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.crosshairSize(); }
                @Override public float sliderMin() { return 2f; }
                @Override public float sliderMax() { return 12f; }
                @Override public void setSlider(float v) { mix.setCrosshairSize(Math.round(v)); }
                @Override public String sliderText() { return mix.crosshairSize() + "px"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairThickness"; }
                @Override public String name() { return "Thickness"; }
                @Override public String description() { return "Line stroke thickness in pixels"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.crosshairThickness(); }
                @Override public float sliderMin() { return 1f; }
                @Override public float sliderMax() { return 3f; }
                @Override public void setSlider(float v) { mix.setCrosshairThickness(Math.round(v)); }
                @Override public String sliderText() { return mix.crosshairThickness() + "px"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairGap"; }
                @Override public String name() { return "Center Gap"; }
                @Override public String description() { return "Spacing from center point"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.crosshairGap(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 8f; }
                @Override public void setSlider(float v) { mix.setCrosshairGap(Math.round(v)); }
                @Override public String sliderText() { return mix.crosshairGap() + "px"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairDot"; }
                @Override public String name() { return "Center Dot"; }
                @Override public String description() { return "Draw center precision dot"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.crosshairDot(); }
                @Override public void setBool(boolean v) { mix.setCrosshairDot(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairOutline"; }
                @Override public String name() { return "Dark Outline"; }
                @Override public String description() { return "Draw crisp 1px contrast border"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.crosshairOutline(); }
                @Override public void setBool(boolean v) { mix.setCrosshairOutline(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairDynamicGap"; }
                @Override public String name() { return "Dynamic Gap"; }
                @Override public String description() { return "Expand gap slightly while sprinting or jumping"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.crosshairDynamicGap(); }
                @Override public void setBool(boolean v) { mix.setCrosshairDynamicGap(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "crosshairAccent"; }
                @Override public String name() { return "Accent Color"; }
                @Override public String description() { return "Tint crosshair with active Accent Theme"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.crosshairAccent(); }
                @Override public void setBool(boolean v) { mix.setCrosshairAccent(v); }
            });
        } else if (m == MixLite.Module.TIME_CHANGER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "worldTime"; }
                @Override public String name() { return "Time Mode"; }
                @Override public String description() { return "Sunrise, Noon, Sunset, Midnight, Custom, or Fast Day"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.worldTimeLabel(); }
                @Override public void cycleChoice() { mix.cycleWorldTime(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "customWorldTime"; }
                @Override public String name() { return "Custom Time (Ticks)"; }
                @Override public String description() { return "Exact sky time when Time Mode = Custom (0-24000)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.customWorldTime(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 24000f; }
                @Override public void setSlider(float v) { mix.setCustomWorldTime(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.customWorldTime()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "fastDaySpeed"; }
                @Override public String name() { return "Fast Day Speed"; }
                @Override public String description() { return "Cycle speed when Time Mode = Fast Day"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.fastDaySpeed(); }
                @Override public float sliderMin() { return 1f; }
                @Override public float sliderMax() { return 20f; }
                @Override public void setSlider(float v) { mix.setFastDaySpeed(Math.round(v)); }
                @Override public String sliderText() { return mix.fastDaySpeed() + "x"; }
            });
        } else if (m == MixLite.Module.TOGGLE_SPRINT) {
            list.add(new SettingEntry() {
                @Override public String id() { return "toggleSprintAlways"; }
                @Override public String name() { return "Always Sprint"; }
                @Override public String description() { return "Automatically hold sprint while moving forward"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.toggleSprintAlways(); }
                @Override public void setBool(boolean v) { mix.setToggleSprintAlways(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "toggleSprintFlyBoost"; }
                @Override public String name() { return "Creative Fly Boost"; }
                @Override public String description() { return "Boost flying speed while sprinting in Creative"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.toggleSprintFlyBoost(); }
                @Override public void setBool(boolean v) { mix.setToggleSprintFlyBoost(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "toggleSprintFlySpeed"; }
                @Override public String name() { return "Fly Boost Multiplier"; }
                @Override public String description() { return "Creative sprint flight speed multiplier"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.toggleSprintFlySpeed(); }
                @Override public float sliderMin() { return 1.2f; }
                @Override public float sliderMax() { return 4.0f; }
                @Override public void setSlider(float v) { mix.setToggleSprintFlySpeed(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.1fx", mix.toggleSprintFlySpeed()); }
            });
        } else if (m == MixLite.Module.OLD_ANIMATIONS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "oldAnimBlockhit"; }
                @Override public String name() { return "1.7 Blockhit"; }
                @Override public String description() { return "Swing sword while blocking (classic 1.7 PvP)"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.oldAnimBlockhit(); }
                @Override public void setBool(boolean v) { mix.setOldAnimBlockhit(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "oldAnimRod"; }
                @Override public String name() { return "1.7 Rod & Tool Scale"; }
                @Override public String description() { return "Classic 1.7 fishing rod and 2D tool posture"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.oldAnimRod(); }
                @Override public void setBool(boolean v) { mix.setOldAnimRod(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "oldAnimEat"; }
                @Override public String name() { return "1.7 Eat / Drink Swing"; }
                @Override public String description() { return "Allow punch animation while eating or drinking"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.oldAnimEat(); }
                @Override public void setBool(boolean v) { mix.setOldAnimEat(v); }
            });
        } else if (m == MixLite.Module.FULLBRIGHT) {
            list.add(new SettingEntry() {
                @Override public String id() { return "fullbrightGamma"; }
                @Override public String name() { return "Brightness Level"; }
                @Override public String description() { return "Adjust gamma boost from 100% to 1500%"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.fullbrightGamma(); }
                @Override public float sliderMin() { return 1.0f; }
                @Override public float sliderMax() { return 15.0f; }
                @Override public void setSlider(float v) { mix.setFullbrightGamma(v); }
                @Override public String sliderText() { return Math.round(mix.fullbrightGamma() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.KEYSTROKES) {
            list.add(new SettingEntry() {
                @Override public String id() { return "keystrokesMouse"; }
                @Override public String name() { return "Show Mouse Buttons"; }
                @Override public String description() { return "Display LMB and RMB row under WASD"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.keystrokesMouse(); }
                @Override public void setBool(boolean v) { mix.setKeystrokesMouse(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "keystrokesCps"; }
                @Override public String name() { return "Show Live CPS"; }
                @Override public String description() { return "Render live clicks-per-second inside LMB/RMB keys"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.keystrokesCps(); }
                @Override public void setBool(boolean v) { mix.setKeystrokesCps(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "keystrokesSpace"; }
                @Override public String name() { return "Show Spacebar"; }
                @Override public String description() { return "Display SPACE bar under mouse buttons"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.keystrokesSpace(); }
                @Override public void setBool(boolean v) { mix.setKeystrokesSpace(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "keystrokesChroma"; }
                @Override public String name() { return "Chroma Key Labels"; }
                @Override public String description() { return "Animated rainbow keycap typography"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.keystrokesChroma(); }
                @Override public void setBool(boolean v) { mix.setKeystrokesChroma(v); }
            });
        } else if (m == MixLite.Module.WEATHER_CHANGER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "weatherPreset"; }
                @Override public String name() { return "Weather Preset"; }
                @Override public String description() { return "Client-side visual rain & thunder override"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.weatherLabel(); }
                @Override public void cycleChoice() { mix.cycleWeatherPreset(); }
            });
        } else if (m == MixLite.Module.HIT_COLOR) {
            list.add(new SettingEntry() {
                @Override public String id() { return "hitColorPicker"; }
                @Override public String name() { return "Live Color Picker"; }
                @Override public String description() { return "Click a swatch or drag the hue spectrum bar"; }
                @Override public SettingKind kind() { return SettingKind.COLOR; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public int colorRgb() { return mix.hitColorRgb(); }
                @Override public void setColorRgb(int rgb) { mix.setHitCustomRgb(rgb); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hitColorMode"; }
                @Override public String name() { return "Color Preset / Hex"; }
                @Override public String description() { return "Click to cycle presets, or drag RGB sliders below"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public String choiceLabel() { return mix.hitColorLabel(); }
                @Override public void cycleChoice() { mix.cycleHitColorMode(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hitCustomR"; }
                @Override public String name() { return "Red"; }
                @Override public String description() { return "Custom red channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public float sliderValue() { return mix.hitCustomR(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setHitCustomR(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.hitCustomR()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hitCustomG"; }
                @Override public String name() { return "Green"; }
                @Override public String description() { return "Custom green channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public float sliderValue() { return mix.hitCustomG(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setHitCustomG(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.hitCustomG()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hitCustomB"; }
                @Override public String name() { return "Blue"; }
                @Override public String description() { return "Custom blue channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public float sliderValue() { return mix.hitCustomB(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setHitCustomB(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.hitCustomB()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hitColorAlpha"; }
                @Override public String name() { return "Flash Opacity"; }
                @Override public String description() { return "Damage tint intensity"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public float sliderValue() { return mix.hitColorAlpha(); }
                @Override public float sliderMin() { return 0.15f; }
                @Override public float sliderMax() { return 0.80f; }
                @Override public void setSlider(float v) { mix.setHitColorAlpha(v); }
                @Override public String sliderText() { return Math.round(mix.hitColorAlpha() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.GLINT_COLORIZER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "glintColorPicker"; }
                @Override public String name() { return "Live Color Picker"; }
                @Override public String description() { return "Click a swatch or drag the hue spectrum bar"; }
                @Override public SettingKind kind() { return SettingKind.COLOR; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public int colorRgb() { return mix.glintColorRgb(); }
                @Override public void setColorRgb(int rgb) { mix.setGlintCustomRgb(rgb); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "glintStyle"; }
                @Override public String name() { return "Glint Preset / Hex"; }
                @Override public String description() { return "Click to cycle presets, or drag RGB sliders below"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public String choiceLabel() { return mix.glintColorLabel(); }
                @Override public void cycleChoice() { mix.cycleGlintColorMode(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "glintCustomR"; }
                @Override public String name() { return "Red"; }
                @Override public String description() { return "Custom red channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public float sliderValue() { return mix.glintCustomR(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setGlintCustomR(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.glintCustomR()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "glintCustomG"; }
                @Override public String name() { return "Green"; }
                @Override public String description() { return "Custom green channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public float sliderValue() { return mix.glintCustomG(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setGlintCustomG(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.glintCustomG()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "glintCustomB"; }
                @Override public String name() { return "Blue"; }
                @Override public String description() { return "Custom blue channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "General"; }
                @Override public String section() { return "Color"; }
                @Override public float sliderValue() { return mix.glintCustomB(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setGlintCustomB(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.glintCustomB()); }
            });
        } else if (m == MixLite.Module.MOUNT_OPACITY) {
            list.add(new SettingEntry() {
                @Override public String id() { return "mountOpacity"; }
                @Override public String name() { return "Mount Opacity"; }
                @Override public String description() { return "Transparency while riding a mount"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.mountOpacity(); }
                @Override public float sliderMin() { return 0.10f; }
                @Override public float sliderMax() { return 1.0f; }
                @Override public void setSlider(float v) { mix.setMountOpacity(v); }
                @Override public String sliderText() { return Math.round(mix.mountOpacity() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.DROPPED_ITEM_SCALE) {
            list.add(new SettingEntry() {
                @Override public String id() { return "droppedItemScale"; }
                @Override public String name() { return "Dropped Item Scale"; }
                @Override public String description() { return "Scale factor for dropped ground items"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.droppedItemScale(); }
                @Override public float sliderMin() { return 0.60f; }
                @Override public float sliderMax() { return 1.80f; }
                @Override public void setSlider(float v) { mix.setDroppedItemScale(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.droppedItemScale()); }
            });
        } else if (m == MixLite.Module.PARTICLE_MULTIPLIER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "particleMultiplier"; }
                @Override public String name() { return "Particle Multiplier"; }
                @Override public String description() { return "Critical hit particle density"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.particleMultiplier(); }
                @Override public float sliderMin() { return 1f; }
                @Override public float sliderMax() { return 5f; }
                @Override public void setSlider(float v) { mix.setParticleMultiplier(Math.round(v)); }
                @Override public String sliderText() { return mix.particleMultiplier() + "x"; }
            });
        } else if (m == MixLite.Module.HY_CHAT_COORDS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "chatCoordsKey"; }
                @Override public String name() { return "Share Coords Key"; }
                @Override public String description() { return "Press key to post XYZ in chat"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.chatCoordsKey(); }
                @Override public void setKeyCode(int k) { mix.setChatCoordsKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.chatCoordsKey()); }
            });
        } else if (m == MixLite.Module.HY_LOBBY_QUICK) {
            list.add(new SettingEntry() {
                @Override public String id() { return "quickLobbyKey"; }
                @Override public String name() { return "Quick Lobby Key"; }
                @Override public String description() { return "Press key to send /l"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.quickLobbyKey(); }
                @Override public void setKeyCode(int k) { mix.setQuickLobbyKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.quickLobbyKey()); }
            });
        } else if (m == MixLite.Module.SMOOTH_VANILLA_SCROLL) {
            list.add(new SettingEntry() {
                @Override public String id() { return "vanillaScrollSpeed"; }
                @Override public String name() { return "Scroll Speed"; }
                @Override public String description() { return "Smooth scroll multiplier for vanilla lists"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.vanillaScrollSpeed(); }
                @Override public float sliderMin() { return 0.50f; }
                @Override public float sliderMax() { return 2.50f; }
                @Override public void setSlider(float v) { mix.setVanillaScrollSpeed(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.vanillaScrollSpeed()); }
            });
        } else if (m == MixLite.Module.SHAKE_TWEAKS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "noNauseaShake"; }
                @Override public String name() { return "Disable Portal / Nausea Wobble"; }
                @Override public String description() { return "Remove dizzying portal & nausea distortion"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.noNauseaShake(); }
                @Override public void setBool(boolean v) { mix.setNoNauseaShake(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "hurtCamScale"; }
                @Override public String name() { return "Hurt Shake Scale"; }
                @Override public String description() { return "0% disables hurt shake even if NoHurtCam is off"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.hurtCamScale(); }
                @Override public float sliderMin() { return 0.0f; }
                @Override public float sliderMax() { return 2.0f; }
                @Override public void setSlider(float v) { mix.setHurtCamScale(v); }
                @Override public String sliderText() { return Math.round(mix.hurtCamScale() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.SOUND_TWEAKS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "mutePortalSound"; }
                @Override public String name() { return "Mute Portal Sounds"; }
                @Override public String description() { return "Silence loud Nether portal whoosh"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.mutePortalSound(); }
                @Override public void setBool(boolean v) { mix.setMutePortalSound(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "muteWeatherSound"; }
                @Override public String name() { return "Mute Rain & Thunder"; }
                @Override public String description() { return "Silence rain & thunder ambience"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.muteWeatherSound(); }
                @Override public void setBool(boolean v) { mix.setMuteWeatherSound(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "muteExplosionSound"; }
                @Override public String name() { return "Mute Explosions"; }
                @Override public String description() { return "Silence TNT & creeper explosions"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.muteExplosionSound(); }
                @Override public void setBool(boolean v) { mix.setMuteExplosionSound(v); }
            });
        } else if (m == MixLite.Module.BLOCK_OVERLAY) {
            list.add(new SettingEntry() {
                @Override public String id() { return "blockColorPicker"; }
                @Override public String name() { return "Live Color Picker"; }
                @Override public String description() { return "Click a swatch or drag the hue spectrum bar"; }
                @Override public SettingKind kind() { return SettingKind.COLOR; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Color"; }
                @Override public int colorRgb() { return mix.blockOverlayRgb(); }
                @Override public void setColorRgb(int rgb) { mix.setBlockCustomRgb(rgb); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockOverlayColor"; }
                @Override public String name() { return "Color Preset / Hex"; }
                @Override public String description() { return "Click to cycle presets, or drag RGB sliders below"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Primary Layer · Color"; }
                @Override public String choiceLabel() { return mix.blockOverlayColorLabel(); }
                @Override public void cycleChoice() { mix.cycleBlockOverlayColorMode(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockCustomR"; }
                @Override public String name() { return "Red"; }
                @Override public String description() { return "Custom red channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Primary Layer · Color"; }
                @Override public float sliderValue() { return mix.blockCustomR(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setBlockCustomR(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.blockCustomR()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockCustomG"; }
                @Override public String name() { return "Green"; }
                @Override public String description() { return "Custom green channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Primary Layer · Color"; }
                @Override public float sliderValue() { return mix.blockCustomG(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setBlockCustomG(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.blockCustomG()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockCustomB"; }
                @Override public String name() { return "Blue"; }
                @Override public String description() { return "Custom blue channel (0-255)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Primary Layer · Color"; }
                @Override public float sliderValue() { return mix.blockCustomB(); }
                @Override public float sliderMin() { return 0f; }
                @Override public float sliderMax() { return 255f; }
                @Override public void setSlider(float v) { mix.setBlockCustomB(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.blockCustomB()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockOverlayLineWidth"; }
                @Override public String name() { return "Line Width"; }
                @Override public String description() { return "Thickness of block selection lines"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Primary Layer · Shape"; }
                @Override public float sliderValue() { return mix.blockOverlayLineWidth(); }
                @Override public float sliderMin() { return 1.0f; }
                @Override public float sliderMax() { return 6.0f; }
                @Override public void setSlider(float v) { mix.setBlockOverlayLineWidth(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2f", mix.blockOverlayLineWidth()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockOverlayAlpha"; }
                @Override public String name() { return "Outline Opacity"; }
                @Override public String description() { return "Opacity of the primary outline layer"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Primary Layer · Shape"; }
                @Override public float sliderValue() { return mix.blockOverlayAlpha(); }
                @Override public float sliderMin() { return 0.15f; }
                @Override public float sliderMax() { return 1.0f; }
                @Override public void setSlider(float v) { mix.setBlockOverlayAlpha(v); }
                @Override public String sliderText() { return Math.round(mix.blockOverlayAlpha() * 100) + "%"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockOverlayAlwaysPass"; }
                @Override public String name() { return "Depth Test: Always Pass"; }
                @Override public String description() { return "Draw block highlight cleanly over edges without z-clipping"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public String tab() { return "Outline"; }
                @Override public String section() { return "Primary Layer · Shape"; }
                @Override public boolean boolValue() { return mix.blockOverlayAlwaysPass(); }
                @Override public void setBool(boolean v) { mix.setBlockOverlayAlwaysPass(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockOverlayFill"; }
                @Override public String name() { return "Enable Fill Layer"; }
                @Override public String description() { return "Render translucent fill over all 6 faces of the block"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public String tab() { return "Fill"; }
                @Override public String section() { return "Fill Layer"; }
                @Override public boolean boolValue() { return mix.blockOverlayFill(); }
                @Override public void setBool(boolean v) { mix.setBlockOverlayFill(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockOverlayFillAlpha"; }
                @Override public String name() { return "Fill Opacity"; }
                @Override public String description() { return "Opacity of the filled block faces"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Fill"; }
                @Override public String section() { return "Fill Layer"; }
                @Override public float sliderValue() { return mix.blockOverlayFillAlpha(); }
                @Override public float sliderMin() { return 0.05f; }
                @Override public float sliderMax() { return 0.60f; }
                @Override public void setSlider(float v) { mix.setBlockOverlayFillAlpha(v); }
                @Override public String sliderText() { return Math.round(mix.blockOverlayFillAlpha() * 100) + "%"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "blockOverlayChromaSpeed"; }
                @Override public String name() { return "Chroma Cycle Speed"; }
                @Override public String description() { return "Animation speed when Highlight Color is Rainbow Chroma"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public String tab() { return "Visuals"; }
                @Override public String section() { return "Animation"; }
                @Override public float sliderValue() { return mix.blockOverlayChromaSpeed(); }
                @Override public float sliderMin() { return 0.25f; }
                @Override public float sliderMax() { return 4.0f; }
                @Override public void setSlider(float v) { mix.setBlockOverlayChromaSpeed(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.blockOverlayChromaSpeed()); }
            });
        } else if (m == MixLite.Module.GUI_BG_BLUR) {
            list.add(new SettingEntry() {
                @Override public String id() { return "guiBlurAlpha"; }
                @Override public String name() { return "Blur Dim Opacity"; }
                @Override public String description() { return "Background tint behind blurred vanilla menus"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.guiBlurAlpha(); }
                @Override public float sliderMin() { return 0.10f; }
                @Override public float sliderMax() { return 0.85f; }
                @Override public void setSlider(float v) { mix.setGuiBlurAlpha(v); }
                @Override public String sliderText() { return Math.round(mix.guiBlurAlpha() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.DAMAGE_TINT) {
            list.add(new SettingEntry() {
                @Override public String id() { return "damageTintThreshold"; }
                @Override public String name() { return "Health Threshold"; }
                @Override public String description() { return "Show red edge vignette below this HP %"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.damageTintThreshold(); }
                @Override public float sliderMin() { return 0.15f; }
                @Override public float sliderMax() { return 0.70f; }
                @Override public void setSlider(float v) { mix.setDamageTintThreshold(v); }
                @Override public String sliderText() { return Math.round(mix.damageTintThreshold() * 100) + "%"; }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "damageTintIntensity"; }
                @Override public String name() { return "Tint Intensity"; }
                @Override public String description() { return "Strength of the low-health red vignette"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.damageTintIntensity(); }
                @Override public float sliderMin() { return 0.20f; }
                @Override public float sliderMax() { return 1.0f; }
                @Override public void setSlider(float v) { mix.setDamageTintIntensity(v); }
                @Override public String sliderText() { return Math.round(mix.damageTintIntensity() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.LOW_FIRE) {
            list.add(new SettingEntry() {
                @Override public String id() { return "lowFireOffset"; }
                @Override public String name() { return "Fire Height Offset"; }
                @Override public String description() { return "Lower first-person fire overlay height"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.lowFireOffset(); }
                @Override public float sliderMin() { return -0.50f; }
                @Override public float sliderMax() { return 0.0f; }
                @Override public void setSlider(float v) { mix.setLowFireOffset(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2f", mix.lowFireOffset()); }
            });
        } else if (m == MixLite.Module.ANTI_EXPLOIT) {
            list.add(new SettingEntry() {
                @Override public String id() { return "exploitMaxParticles"; }
                @Override public String name() { return "Max Particles / Packet"; }
                @Override public String description() { return "Drop particle packets above this threshold"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.exploitMaxParticles(); }
                @Override public float sliderMin() { return 200f; }
                @Override public float sliderMax() { return 5000f; }
                @Override public void setSlider(float v) { mix.setExploitMaxParticles(Math.round(v)); }
                @Override public String sliderText() { return String.valueOf(mix.exploitMaxParticles()); }
            });
        } else if (m == MixLite.Module.SCREENSHOT_COPY) {
            list.add(new SettingEntry() {
                @Override public String id() { return "screenshotClipboard"; }
                @Override public String name() { return "Copy to Clipboard"; }
                @Override public String description() { return "Automatically copy F2 screenshots to clipboard"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.screenshotClipboard(); }
                @Override public void setBool(boolean v) { mix.setScreenshotClipboard(v); }
            });
        } else if (m == MixLite.Module.CHAT_TIMESTAMPS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "chatTimestamp24h"; }
                @Override public String name() { return "24-Hour Format"; }
                @Override public String description() { return "Use [HH:mm] instead of 12-hour [hh:mm AM/PM]"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.chatTimestamp24h(); }
                @Override public void setBool(boolean v) { mix.setChatTimestamp24h(v); }
            });
        } else if (m == MixLite.Module.CLIENT_BADGE) {
            list.add(new SettingEntry() {
                @Override public String id() { return "clientBadgeStyle"; }
                @Override public String name() { return "Badge Style"; }
                @Override public String description() { return "Logo style beside your nametag & Tab list"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.clientBadgeStyleLabel(); }
                @Override public void cycleChoice() { mix.cycleClientBadgeStyle(); }
            });
        } else if (m == MixLite.Module.AUTO_WHO) {
            list.add(new SettingEntry() {
                @Override public String id() { return "autoWhoCommand"; }
                @Override public String name() { return "Send /who on Match Start"; }
                @Override public String description() { return "Auto-run /who when a Hypixel match starts"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.autoWhoCommand(); }
                @Override public void setBool(boolean v) { mix.setAutoWhoCommand(v); }
            });
        } else if (m == MixLite.Module.MINIMAP_HUD) {
            list.add(new SettingEntry() {
                @Override public String id() { return "minimapZoom"; }
                @Override public String name() { return "Map Zoom"; }
                @Override public String description() { return "Blocks per pixel (1x Close, 2x Medium, 3x Wide)"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.minimapZoom() + "x"; }
                @Override public void cycleChoice() { mix.cycleMinimapZoom(); }
            });
        } else if (m == MixLite.Module.WAYPOINT_HUD) {
            list.add(new SettingEntry() {
                @Override public String id() { return "addWaypoint"; }
                @Override public String name() { return "Add Waypoint Here"; }
                @Override public String description() { return "Save your current XYZ coordinates as a waypoint"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return "+ Save XYZ (" + HudUtilitySuite.waypoints().size() + ")"; }
                @Override public void cycleChoice() { HudUtilitySuite.addWaypointHere(Minecraft.getMinecraft()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "clearWaypoints"; }
                @Override public String name() { return "Clear Waypoints"; }
                @Override public String description() { return "Remove all saved waypoints"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return "Clear All"; }
                @Override public void cycleChoice() { HudUtilitySuite.clearWaypoints(); }
            });
        } else if (m == MixLite.Module.IMAGE_DISPLAY_HUD) {
            list.add(new SettingEntry() {
                @Override public String id() { return "reloadImage"; }
                @Override public String name() { return "Reload Custom Image"; }
                @Override public String description() { return "Loads first PNG/JPG in mixclient/images/"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return "Reload"; }
                @Override public void cycleChoice() { HudUtilitySuite.reloadCustomImage(); }
            });
        } else if (m == MixLite.Module.SCRIPT_HUD) {
            list.add(new SettingEntry() {
                @Override public String id() { return "scriptHudPreset"; }
                @Override public String name() { return "Template Preset"; }
                @Override public String description() { return "Switch dynamic HUD token template"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.scriptHudLabel(); }
                @Override public void cycleChoice() { mix.cycleScriptHudPreset(); }
            });
        } else if (m == MixLite.Module.CHAT_TRANSLATE) {
            list.add(new SettingEntry() {
                @Override public String id() { return "chatTranslateLang"; }
                @Override public String name() { return "Target Language"; }
                @Override public String description() { return "Auto-translate incoming chat to selected language"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.chatTranslateLangLabel(); }
                @Override public void cycleChoice() { mix.cycleChatTranslateLang(); }
            });
        } else if (m == MixLite.Module.TAB_EDITOR) {
            list.add(new SettingEntry() {
                @Override public String id() { return "tabNumericPing"; }
                @Override public String name() { return "Numeric Ping (ms)"; }
                @Override public String description() { return "Show color-coded ping numbers in Tab list"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.tabNumericPing(); }
                @Override public void setBool(boolean v) { mix.setTabNumericPing(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "tabHideHeaderFooter"; }
                @Override public String name() { return "Hide Header & Footer"; }
                @Override public String description() { return "Strip cluttered server Tab banners"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.tabHideHeaderFooter(); }
                @Override public void setBool(boolean v) { mix.setTabHideHeaderFooter(v); }
            });
        } else if (m == MixLite.Module.NAMETAGS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "nametagBgMode"; }
                @Override public String name() { return "Background Style"; }
                @Override public String description() { return "Normal, Transparent, or Dark Solid nametag box"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.nametagBgLabel(); }
                @Override public void cycleChoice() { mix.cycleNametagBgMode(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "nametagShadow"; }
                @Override public String name() { return "Text Drop Shadow"; }
                @Override public String description() { return "Add crisp shadow under 3D nametag text"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.nametagShadow(); }
                @Override public void setBool(boolean v) { mix.setNametagShadow(v); }
            });
        } else if (m == MixLite.Module.INVENTORY_TWEAKS) {
            list.add(new SettingEntry() {
                @Override public String id() { return "inventoryCleanBg"; }
                @Override public String name() { return "Clean Translucent Backdrop"; }
                @Override public String description() { return "Replace heavy vanilla dark tint behind inventories"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.inventoryCleanBg(); }
                @Override public void setBool(boolean v) { mix.setInventoryCleanBg(v); }
            });
        } else if (m == MixLite.Module.DISCORD_RPC) {
            list.add(new SettingEntry() {
                @Override public String id() { return "discordShowServer"; }
                @Override public String name() { return "Show Server IP"; }
                @Override public String description() { return "Display active multiplayer server in Discord status"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.discordShowServer(); }
                @Override public void setBool(boolean v) { mix.setDiscordShowServer(v); }
            });
        } else if (m == MixLite.Module.MECHVIBES) {
            list.add(new SettingEntry() {
                @Override public String id() { return "mechvibesProfile"; }
                @Override public String name() { return "Switch Profile"; }
                @Override public String description() { return "Mechanical keyboard switch sound type"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.mechvibesProfileLabel(); }
                @Override public void cycleChoice() { mix.cycleMechvibesProfile(); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "mechvibesVolume"; }
                @Override public String name() { return "Click Volume"; }
                @Override public String description() { return "Output volume for synthesized key switches"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.mechvibesVolume(); }
                @Override public float sliderMin() { return 0.05f; }
                @Override public float sliderMax() { return 1.00f; }
                @Override public void setSlider(float v) { mix.setMechvibesVolume(v); }
                @Override public String sliderText() { return Math.round(mix.mechvibesVolume() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.RAW_INPUT) {
            list.add(new SettingEntry() {
                @Override public String id() { return "rawInputScale"; }
                @Override public String name() { return "Mouse Delta Scale"; }
                @Override public String description() { return "Sensitivity multiplier without rounding small movements"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.rawInputScale(); }
                @Override public float sliderMin() { return 0.50f; }
                @Override public float sliderMax() { return 2.00f; }
                @Override public void setSlider(float v) { mix.setRawInputScale(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.rawInputScale()); }
            });
        } else if (m == MixLite.Module.WEB_BROWSER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "webBrowserKey"; }
                @Override public String name() { return "Browser Keybind"; }
                @Override public String description() { return "Open in-game Quick Browser overlay"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.webBrowserKey(); }
                @Override public void setKeyCode(int k) { mix.setWebBrowserKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.webBrowserKey()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "openWebBrowser"; }
                @Override public String name() { return "Launch Quick Browser"; }
                @Override public String description() { return "Open browser overlay immediately"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return "Open Now"; }
                @Override public void cycleChoice() { Minecraft.getMinecraft().displayGuiScreen(new GuiQuickBrowserLite()); }
            });
        } else if (m == MixLite.Module.VIA_VERSION) {
            list.add(new SettingEntry() {
                @Override public String id() { return "viaVersionPreset"; }
                @Override public String name() { return "Target Protocol"; }
                @Override public String description() { return "Selected Minecraft protocol profile"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.viaVersionLabel(); }
                @Override public void cycleChoice() { mix.cycleViaVersion(); }
            });
        } else if (m == MixLite.Module.CLIENT_SPOOFER) {
            list.add(new SettingEntry() {
                @Override public String id() { return "spoofBrandPreset"; }
                @Override public String name() { return "Client Brand"; }
                @Override public String description() { return "Brand string sent in MC|Brand handshake"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return mix.spoofedBrandLabel(); }
                @Override public void cycleChoice() { mix.cycleSpoofedBrand(); }
            });
        } else if (m == MixLite.Module.SKIN_PROTECT) {
            list.add(new SettingEntry() {
                @Override public String id() { return "skinProtectSteve"; }
                @Override public String name() { return "Use Steve Model"; }
                @Override public String description() { return "ON = Steve skin, OFF = Alex skin"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.skinProtectSteve(); }
                @Override public void setBool(boolean v) { mix.setSkinProtectSteve(v); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "skinProtectAll"; }
                @Override public String name() { return "Mask All Players"; }
                @Override public String description() { return "Also hide other players' skins locally"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.skinProtectAll(); }
                @Override public void setBool(boolean v) { mix.setSkinProtectAll(v); }
            });
        } else if (m == MixLite.Module.HYPIXEL_QUICK_PLAY) {
            list.add(new SettingEntry() {
                @Override public String id() { return "quickPlayKey"; }
                @Override public String name() { return "Quick Play Keybind"; }
                @Override public String description() { return "Open 1-click minigame launcher"; }
                @Override public SettingKind kind() { return SettingKind.KEYBIND; }
                @Override public int keyCode() { return mix.quickPlayKey(); }
                @Override public void setKeyCode(int k) { mix.setQuickPlayKey(k); }
                @Override public String keyName() { return MixLite.keyName(mix.quickPlayKey()); }
            });
            list.add(new SettingEntry() {
                @Override public String id() { return "openQuickPlay"; }
                @Override public String name() { return "Launch Quick Play"; }
                @Override public String description() { return "Open minigame menu immediately"; }
                @Override public SettingKind kind() { return SettingKind.CHOICE; }
                @Override public String choiceLabel() { return "Open Now"; }
                @Override public void cycleChoice() { Minecraft.getMinecraft().displayGuiScreen(new GuiQuickPlayLite()); }
            });
        } else if (m == MixLite.Module.MINEMEN) {
            list.add(new SettingEntry() {
                @Override public String id() { return "minemenAutoGf"; }
                @Override public String name() { return "Auto 'gf' After Match"; }
                @Override public String description() { return "Send polite gf automatically on Practice duel end"; }
                @Override public SettingKind kind() { return SettingKind.TOGGLE; }
                @Override public boolean boolValue() { return mix.minemenAutoGf(); }
                @Override public void setBool(boolean v) { mix.setMinemenAutoGf(v); }
            });
        } else if (m == MixLite.Module.COLOR_SATURATION) {
            list.add(new SettingEntry() {
                @Override public String id() { return "colorSaturationStrength"; }
                @Override public String name() { return "Vibrancy Strength"; }
                @Override public String description() { return "Adjust screen color vibrancy boost"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.colorSaturationStrength(); }
                @Override public float sliderMin() { return 1.00f; }
                @Override public float sliderMax() { return 1.80f; }
                @Override public void setSlider(float v) { mix.setColorSaturationStrength(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.2fx", mix.colorSaturationStrength()); }
            });
        } else if (m == MixLite.Module.MOTION_BLUR) {
            list.add(new SettingEntry() {
                @Override public String id() { return "motionBlurStrength"; }
                @Override public String name() { return "Motion Blur Amount"; }
                @Override public String description() { return "Directional camera-turn motion streak intensity"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.motionBlurStrength(); }
                @Override public float sliderMin() { return 0.10f; }
                @Override public float sliderMax() { return 1.00f; }
                @Override public void setSlider(float v) { mix.setMotionBlurStrength(v); }
                @Override public String sliderText() { return Math.round(mix.motionBlurStrength() * 100) + "%"; }
            });
        } else if (m == MixLite.Module.UHC_OVERLAY) {
            list.add(new SettingEntry() {
                @Override public String id() { return "uhcOverlayScale"; }
                @Override public String name() { return "UHC Item Scale"; }
                @Override public String description() { return "Scale multiplier for Gold, Gapples, Diamonds & Heads"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.uhcOverlayScale(); }
                @Override public float sliderMin() { return 1.20f; }
                @Override public float sliderMax() { return 2.50f; }
                @Override public void setSlider(float v) { mix.setUhcOverlayScale(v); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.1fx", mix.uhcOverlayScale()); }
            });
        } else if (m == MixLite.Module.OVERLAY_EDITOR) {
            list.add(new SettingEntry() {
                @Override public String id() { return "overlayTintAlpha"; }
                @Override public String name() { return "Atmosphere Tint"; }
                @Override public String description() { return "Accent tint intensity across the screen overlay"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.overlayTintAlpha(); }
                @Override public float sliderMin() { return 0.00f; }
                @Override public float sliderMax() { return 0.40f; }
                @Override public void setSlider(float v) { mix.setOverlayTintAlpha(v); }
                @Override public String sliderText() { return Math.round(mix.overlayTintAlpha() * 100) + "%"; }
            });
        }
        if (m.hudWidget) {
            list.add(new SettingEntry() {
                @Override public String id() { return "widgetScale"; }
                @Override public String name() { return "Widget Scale"; }
                @Override public String description() { return "Resize this HUD element (or scroll in Edit HUD)"; }
                @Override public SettingKind kind() { return SettingKind.SLIDER; }
                @Override public float sliderValue() { return mix.widgetScale(m); }
                @Override public float sliderMin() { return 0.5f; }
                @Override public float sliderMax() { return 2.5f; }
                @Override public void setSlider(float v) { mix.setWidgetScale(m, v); mix.saveConfig(); }
                @Override public String sliderText() { return String.format(Locale.ROOT, "%.1fx", mix.widgetScale(m)); }
            });
        }
        return list;
    }

    @Override
    public List<SettingEntry> globalSettings() {
        final MixLite mix = MixLite.get();
        List<SettingEntry> out = new ArrayList<>();
        out.add(new SettingEntry() {
            @Override public String id() { return "fastEntityShadows"; }
            @Override public String name() { return "Fast Entity Shadows"; }
            @Override public String description() { return "Skip vanilla block-scanning entity shadows for major lobby FPS boost"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() { return mix.fastEntityShadows(); }
            @Override public void setBool(boolean v) { mix.setFastEntityShadows(v); }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "entityCulling"; }
            @Override public String name() { return "Entity Distance Culling"; }
            @Override public String description() { return "Skip rendering distant mobs, dropped items & armor stands"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() { return mix.entityCulling(); }
            @Override public void setBool(boolean v) { mix.setEntityCulling(v); }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "entityCullDist"; }
            @Override public String name() { return "Entity Render Distance"; }
            @Override public String description() { return "Max render distance for entities (16 - 96 blocks)"; }
            @Override public SettingKind kind() { return SettingKind.SLIDER; }
            @Override public float sliderValue() { return mix.entityCullDist(); }
            @Override public float sliderMin() { return 16.0f; }
            @Override public float sliderMax() { return 96.0f; }
            @Override public void setSlider(float v) { mix.setEntityCullDist(v); }
            @Override public String sliderText() { return Math.round(mix.entityCullDist()) + " blocks"; }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "particleLimiter"; }
            @Override public String name() { return "Particle Limiter"; }
            @Override public String description() { return "Cap excess particles during explosions, rain & heavy PvP (boosts 1% Low FPS)"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() { return mix.particleLimiter(); }
            @Override public void setBool(boolean v) { mix.setParticleLimiter(v); }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "uiFontStyle"; }
            @Override public String name() { return "UI Font Style"; }
            @Override public String description() { return "Grim Rnd (default) or Pixel (Minecraft)"; }
            @Override public SettingKind kind() { return SettingKind.CHOICE; }
            @Override public String choiceLabel() { return mix.uiFontStyleLabel(); }
            @Override public void cycleChoice() { mix.cycleUiFontStyle(); }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "menuScale"; }
            @Override public String name() { return "Menu Scale"; }
            @Override public String description() { return "Smoothly resize the ClickGUI window (65% - 135%)"; }
            @Override public SettingKind kind() { return SettingKind.SLIDER; }
            @Override public float sliderValue() { return mix.menuScale(); }
            @Override public float sliderMin() { return 0.65f; }
            @Override public float sliderMax() { return 1.35f; }
            @Override public void setSlider(float v) { mix.setMenuScale(Math.round(v * 20.0f) / 20.0f); }
            @Override public String sliderText() { return Math.round(mix.menuScale() * 100.0f) + "%"; }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "globalHudScale"; }
            @Override public String name() { return "Global HUD Size"; }
            @Override public String description() { return "Scale all Grim HUD overlay widgets together (50% - 200%)"; }
            @Override public SettingKind kind() { return SettingKind.SLIDER; }
            @Override public float sliderValue() { return mix.globalHudScale(); }
            @Override public float sliderMin() { return 0.50f; }
            @Override public float sliderMax() { return 2.00f; }
            @Override public void setSlider(float v) { mix.setGlobalHudScale(v); }
            @Override public String sliderText() { return Math.round(mix.globalHudScale() * 100.0f) + "%"; }
        });
        out.add(hudBgSetting(mix));
        out.add(new SettingEntry() {
            @Override public String id() { return "smoothFont"; }
            @Override public String name() { return "Smooth Sans Font"; }
            @Override public String description() { return "Switch between Minecraft pixel font and Smooth Sans"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() { return mix.smoothFont(); }
            @Override public void setBool(boolean v) { mix.setSmoothFont(v); }
        });
        out.add(hudShadowSetting(mix));
        out.add(hudOpacitySetting(mix));
        out.add(new SettingEntry() {
            @Override public String id() { return "hudStyle"; }
            @Override public String name() { return "HUD Theme Preset"; }
            @Override public String description() { return "Matte Glass, Minimal Borderless, or Chroma Outline"; }
            @Override public SettingKind kind() { return SettingKind.CHOICE; }
            @Override public String choiceLabel() { return mix.hudStyleLabel(); }
            @Override public void cycleChoice() { mix.cycleHudStyle(); }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "hudCornerRadius"; }
            @Override public String name() { return "HUD Corner Radius"; }
            @Override public String description() { return "Global rounded corner radius for HUD cards"; }
            @Override public SettingKind kind() { return SettingKind.SLIDER; }
            @Override public float sliderValue() { return mix.hudCornerRadius(); }
            @Override public float sliderMin() { return 0.0f; }
            @Override public float sliderMax() { return 10.0f; }
            @Override public void setSlider(float v) { mix.setHudCornerRadius(Math.round(v)); }
            @Override public String sliderText() { return Math.round(mix.hudCornerRadius()) + "px"; }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "viewBobbing"; }
            @Override public String name() { return "View Bobbing"; }
            @Override public String description() { return "Toggle camera walk bobbing (synced with Video Settings)"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() {
                Minecraft mc = Minecraft.getMinecraft();
                return mc != null && mc.gameSettings != null && mc.gameSettings.viewBobbing;
            }
            @Override public void setBool(boolean v) {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null && mc.gameSettings != null) {
                    mc.gameSettings.viewBobbing = v;
                    mc.gameSettings.saveOptions();
                }
            }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "dynamicFov"; }
            @Override public String name() { return "Dynamic FOV"; }
            @Override public String description() { return "Toggle sprint and speed-potion FOV scaling"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() { return mix.dynamicFov(); }
            @Override public void setBool(boolean v) { mix.setDynamicFov(v); }
        });
        out.add(new SettingEntry() {
            @Override public String id() { return "modMenuKey"; }
            @Override public String name() { return "Mod Menu Keybind"; }
            @Override public String description() { return "Open Mod Menu in-game"; }
            @Override public SettingKind kind() { return SettingKind.KEYBIND; }
            @Override public int keyCode() { return mix.modMenuKey(); }
            @Override public void setKeyCode(int k) { mix.setModMenuKey(k); }
            @Override public String keyName() { return MixLite.keyName(mix.modMenuKey()); }
        });
        out.add(zoomKeySetting(mix));
        out.add(freelookKeySetting(mix));
        return out;
    }

    private static SettingEntry hudBgSetting(final MixLite mix) {
        return new SettingEntry() {
            @Override public String id() { return "hudBg"; }
            @Override public String name() { return "HUD background"; }
            @Override public String description() { return "Show widget panels"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() { return mix.hudBackground(); }
            @Override public void setBool(boolean v) { mix.setHudBackground(v); }
        };
    }

    private static SettingEntry hudShadowSetting(final MixLite mix) {
        return new SettingEntry() {
            @Override public String id() { return "hudShadow"; }
            @Override public String name() { return "HUD Text Shadow"; }
            @Override public String description() { return "Add subtle drop shadow under HUD labels"; }
            @Override public SettingKind kind() { return SettingKind.TOGGLE; }
            @Override public boolean boolValue() { return mix.hudTextShadow(); }
            @Override public void setBool(boolean v) { mix.setHudTextShadow(v); }
        };
    }

    private static SettingEntry hudOpacitySetting(final MixLite mix) {
        return new SettingEntry() {
            @Override public String id() { return "hudOpacity"; }
            @Override public String name() { return "HUD opacity"; }
            @Override public String description() { return "Background transparency"; }
            @Override public SettingKind kind() { return SettingKind.SLIDER; }
            @Override public float sliderValue() { return mix.hudOpacity(); }
            @Override public float sliderMin() { return 0.25f; }
            @Override public float sliderMax() { return 1.0f; }
            @Override public void setSlider(float v) { mix.setHudOpacity(v); }
            @Override public String sliderText() { return Math.round(mix.hudOpacity() * 100) + "%"; }
        };
    }

    private static SettingEntry zoomKeySetting(final MixLite mix) {
        return new SettingEntry() {
            @Override public String id() { return "zoomKey"; }
            @Override public String name() { return "Zoom Keybind"; }
            @Override public String description() { return "Hold to zoom"; }
            @Override public SettingKind kind() { return SettingKind.KEYBIND; }
            @Override public int keyCode() { return mix.zoomKey(); }
            @Override public void setKeyCode(int k) { mix.setZoomKey(k); }
            @Override public String keyName() { return MixLite.keyName(mix.zoomKey()); }
        };
    }

    private static SettingEntry freelookKeySetting(final MixLite mix) {
        return new SettingEntry() {
            @Override public String id() { return "freelookKey"; }
            @Override public String name() { return "Freelook Keybind"; }
            @Override public String description() { return "Hold for 360 camera"; }
            @Override public SettingKind kind() { return SettingKind.KEYBIND; }
            @Override public int keyCode() { return mix.freelookKey(); }
            @Override public void setKeyCode(int k) { mix.setFreelookKey(k); }
            @Override public String keyName() { return MixLite.keyName(mix.freelookKey()); }
        };
    }

    @Override
    public List<String> profiles() {
        return MixLite.get().listProfiles();
    }

    @Override
    public void selectProfile(String name) {
        MixLite.get().switchProfile(name);
    }

    @Override
    public void saveProfile() {
        MixLite.get().saveConfig();
    }

    @Override
    public String activeAccentId() {
        return UiTheme.accentId();
    }

    @Override
    public void applyAccent(String accentId) {
        UiTheme.applyAccent(accentId);
        MixLite.get().saveConfig();
    }

    @Override
    public File screenshotsDir() {
        return new File(Minecraft.getMinecraft().mcDataDir, "screenshots");
    }

    @Override
    public void openEditHud(GuiScreen returnScreen) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiEditHudLite(returnScreen));
    }

    @Override
    public boolean supportsAccountsScreen() {
        return false;
    }

    @Override
    public void openAccountsScreen(GuiScreen returnScreen) {
    }

    @Override
    public boolean supportsWardrobeScreen() {
        return false;
    }

    @Override
    public void openWardrobeScreen(GuiScreen returnScreen) {
    }

    @Override
    public boolean supportsBackgroundScreen() {
        return false;
    }

    @Override
    public void openBackgroundScreen(GuiScreen returnScreen) {
    }
}
