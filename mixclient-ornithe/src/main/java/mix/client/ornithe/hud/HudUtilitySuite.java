package mix.client.ornithe.hud;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.chunk.Chunk;
import org.lwjgl.opengl.GL11;

/**
 * Ported Forge HUD & UI Utility suite for Mix Client (Ornithe Fabric):
 * Minimap, Waypoints, Rearview Radar, 3D Paper Doll (Player Display),
 * Custom Image Display, Script HUD, 1.9+ Sound Subtitles, Nearby Player List,
 * and Async Chat Translate.
 */
public final class HudUtilitySuite {

    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    /* ---------------- 1. Minimap State ---------------- */
    private static final int MAP_TEX_SIZE = 64;
    private static DynamicTexture minimapDyn;
    private static ResourceLocation minimapLoc;
    private static long lastMapUpdateMs;
    private static int lastMapCx = Integer.MIN_VALUE;
    private static int lastMapCz = Integer.MIN_VALUE;
    private static int lastMapZoom = -1;

    /* ---------------- 2. Waypoints State ---------------- */
    public static final class Waypoint {
        public final String name;
        public final int x, y, z;
        public final int color;

        public Waypoint(String name, int x, int y, int z, int color) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
        }
    }

    private static final List<Waypoint> WAYPOINTS = new CopyOnWriteArrayList<>();

    public static List<Waypoint> waypoints() {
        return WAYPOINTS;
    }

    public static void addWaypointHere(Minecraft mc) {
        if (mc == null || mc.thePlayer == null) return;
        int x = MathHelper.floor_double(mc.thePlayer.posX);
        int y = MathHelper.floor_double(mc.thePlayer.posY);
        int z = MathHelper.floor_double(mc.thePlayer.posZ);
        int idx = WAYPOINTS.size() + 1;
        WAYPOINTS.add(new Waypoint("WP #" + idx, x, y, z, UiTheme.accent()));
        if (WAYPOINTS.size() > 16) WAYPOINTS.remove(0);
    }

    public static void clearWaypoints() {
        WAYPOINTS.clear();
    }

    /* ---------------- 3. Sound Subtitles State ---------------- */
    private static final class SubtitleEntry {
        final String label;
        final double sx, sy, sz;
        final boolean positioned;
        long timestampMs;

        SubtitleEntry(String label, double sx, double sy, double sz, boolean positioned, long now) {
            this.label = label;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.positioned = positioned;
            this.timestampMs = now;
        }
    }

    private static final List<SubtitleEntry> SUBTITLES = new ArrayList<>();

    public static void onSoundPlayed(ISound sound) {
        if (sound == null || !MixLite.get().isEnabled(MixLite.Module.SOUND_SUBTITLES_HUD)) return;
        ResourceLocation loc = sound.getSoundLocation();
        if (loc == null) return;
        String label = friendlySoundName(loc.getResourcePath());
        if (label == null) return;
        long now = System.currentTimeMillis();
        boolean pos = sound.getAttenuationType() != ISound.AttenuationType.NONE;
        synchronized (SUBTITLES) {
            for (SubtitleEntry e : SUBTITLES) {
                if (e.label.equals(label)) {
                    e.timestampMs = now;
                    return;
                }
            }
            SUBTITLES.add(new SubtitleEntry(label, sound.getXPosF(), sound.getYPosF(), sound.getZPosF(), pos, now));
            if (SUBTITLES.size() > 6) SUBTITLES.remove(0);
        }
    }

    private static String friendlySoundName(String path) {
        if (path == null || path.isEmpty()) return null;
        String p = path.toLowerCase(Locale.ROOT);
        if (p.contains("gui.button")) return null;
        if (p.contains("step.")) return "Footsteps";
        if (p.contains("random.explode")) return "Explosion";
        if (p.contains("random.bow")) return "Arrow fired";
        if (p.contains("random.bowhit")) return "Arrow hits";
        if (p.contains("game.player.hurt") || p.contains("game.neutral.hurt")) return "Player hurts";
        if (p.contains("game.hostile.hurt")) return "Mob hurts";
        if (p.contains("random.chestopen")) return "Chest opens";
        if (p.contains("random.chestclosed")) return "Chest closes";
        if (p.contains("random.door")) return "Door creaks";
        if (p.contains("random.eat") || p.contains("random.burp")) return "Eating";
        if (p.contains("random.drink")) return "Drinking";
        if (p.contains("random.glass")) return "Glass breaks";
        if (p.contains("random.splash") || p.contains("game.player.swim")) return "Splashing";
        if (p.contains("random.orb") || p.contains("random.levelup")) return "XP chime";
        if (p.contains("mob.endermen.portal")) return "Ender Pearl";
        if (p.contains("mob.creeper")) return "Creeper hisses";
        if (p.contains("mob.zombie")) return "Zombie groans";
        if (p.contains("mob.skeleton")) return "Skeleton rattles";
        if (p.contains("dig.")) return "Block broken";
        if (p.contains("fire.ignite")) return "Flint & Steel";
        if (p.contains("portal.")) return "Portal whooshes";
        int dot = p.lastIndexOf('.');
        String leaf = dot >= 0 ? p.substring(dot + 1) : p;
        if (leaf.length() < 2) return null;
        return Character.toUpperCase(leaf.charAt(0)) + leaf.substring(1).replace('_', ' ');
    }

    /* ---------------- 4. Custom Image Display State ---------------- */
    private static ResourceLocation customImageLoc;
    private static int customImageW = 64;
    private static int customImageH = 64;
    private static boolean customImageScanned;

    private static void ensureCustomImage(Minecraft mc) {
        if (customImageScanned || mc == null || mc.getTextureManager() == null) return;
        customImageScanned = true;
        try {
            File dir = new File(mc.mcDataDir, "mixclient/images");
            if (!dir.exists()) dir.mkdirs();
            File[] files = dir.listFiles((d, n) -> {
                String l = n.toLowerCase(Locale.ROOT);
                return l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg");
            });
            if (files != null && files.length > 0) {
                BufferedImage img = ImageIO.read(files[0]);
                if (img != null) {
                    customImageW = img.getWidth();
                    customImageH = img.getHeight();
                    DynamicTexture dyn = new DynamicTexture(img);
                    customImageLoc = mc.getTextureManager().getDynamicTextureLocation("mixclient_custom_hud_img", dyn);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void reloadCustomImage() {
        customImageScanned = false;
        customImageLoc = null;
    }

    /* ---------------- 5. Async Chat Translate ---------------- */
    private static final ExecutorService TRANSLATE_POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MixClient-ChatTranslate");
        t.setDaemon(true);
        return t;
    });
    private static final Pattern TR_SEG = Pattern.compile("\\[\\[\\[\"((?:\\\\.|[^\"\\\\])*)\"");

    public static void maybeTranslateChat(String rawMessage) {
        MixLite mix = MixLite.get();
        if (!mix.isEnabled(MixLite.Module.CHAT_TRANSLATE) || rawMessage == null) return;
        String clean = rawMessage.replaceAll("\u00A7[0-9a-fk-or]", "").trim();
        if (clean.length() < 3 || clean.length() > 220 || clean.startsWith("[TR]")) return;
        String targetLang = mix.chatTranslateLangCode();
        TRANSLATE_POOL.submit(() -> {
            try {
                String q = URLEncoder.encode(clean, "UTF-8");
                URL url = new URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl="
                        + targetLang + "&dt=t&q=" + q);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(2500);
                conn.setReadTimeout(2500);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                if (conn.getResponseCode() != 200) return;
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                Matcher m = TR_SEG.matcher(sb.toString());
                if (!m.find()) return;
                String translated = unescapeJson(m.group(1)).trim();
                if (translated.isEmpty() || translated.equalsIgnoreCase(clean)) return;
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null) {
                    mc.addScheduledTask(() -> {
                        if (mc.ingameGUI != null && mc.ingameGUI.getChatGUI() != null) {
                            mc.ingameGUI.getChatGUI().printChatMessage(
                                    new ChatComponentText("\u00A7b[TR] \u00A7f" + translated));
                        }
                    });
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private static String unescapeJson(String s) {
        return s.replace("\\n", " ").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    /* ---------------- HUD Renderers ---------------- */

    public static void drawMinimap(Minecraft mc, UiRenderer r, int x, int y, int size, int zoom) {
        r.glassCard(x, y, size, size, 6.0f, false, false, 0.90f);
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) return;

        int cx = MathHelper.floor_double(mc.thePlayer.posX);
        int cz = MathHelper.floor_double(mc.thePlayer.posZ);
        long now = System.currentTimeMillis();
        int step = Math.max(1, zoom);
        if (minimapDyn == null) {
            minimapDyn = new DynamicTexture(MAP_TEX_SIZE, MAP_TEX_SIZE);
            minimapLoc = mc.getTextureManager().getDynamicTextureLocation("mixclient_minimap", minimapDyn);
        }
        if (now - lastMapUpdateMs > 180L || Math.abs(cx - lastMapCx) >= 2 || Math.abs(cz - lastMapCz) >= 2 || step != lastMapZoom) {
            lastMapUpdateMs = now;
            lastMapCx = cx;
            lastMapCz = cz;
            lastMapZoom = step;
            int[] px = minimapDyn.getTextureData();
            int half = MAP_TEX_SIZE / 2;
            BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
            for (int gz = 0; gz < MAP_TEX_SIZE; gz++) {
                int wz = cz + (gz - half) * step;
                for (int gx = 0; gx < MAP_TEX_SIZE; gx++) {
                    int wx = cx + (gx - half) * step;
                    Chunk ch = mc.theWorld.getChunkFromBlockCoords(mp.set(wx, 64, wz));
                    int col = 0xFF141821;
                    if (ch != null && ch.isLoaded()) {
                        int topY = Math.max(1, ch.getHeightValue(wx & 15, wz & 15) - 1);
                        IBlockState st = ch.getBlockState(mp.set(wx, topY, wz));
                        if (st != null && st.getBlock() != null) {
                            MapColor mcCol = st.getBlock().getMapColor(st);
                            if (mcCol != null && mcCol.colorValue != 0) {
                                int rgb = mcCol.colorValue;
                                float shade = 0.78f + 0.22f * Math.max(0f, Math.min(1f, (topY - 40) / 80.0f));
                                int rr = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * shade));
                                int gg = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * shade));
                                int bb = Math.min(255, Math.round((rgb & 0xFF) * shade));
                                col = 0xFF000000 | (rr << 16) | (gg << 8) | bb;
                            }
                        }
                    }
                    px[gz * MAP_TEX_SIZE + gx] = col;
                }
            }
            minimapDyn.updateDynamicTexture();
        }

        int pad = 3;
        float mx = x + pad;
        float my = y + pad;
        float mw = size - pad * 2;
        drawTexturedQuad(mc, minimapLoc, mx, my, mw, mw, 0xEEFFFFFF);

        /* Nearby entities */
        float centerX = mx + mw * 0.5f;
        float centerY = my + mw * 0.5f;
        float pxPerBlock = mw / (float) (MAP_TEX_SIZE * step);
        for (Entity e : mc.theWorld.loadedEntityList) {
            if (e == mc.thePlayer || !(e instanceof EntityLivingBase)) continue;
            float dx = (float) (e.posX - mc.thePlayer.posX) * pxPerBlock;
            float dz = (float) (e.posZ - mc.thePlayer.posZ) * pxPerBlock;
            if (Math.abs(dx) > mw * 0.46f || Math.abs(dz) > mw * 0.46f) continue;
            int dotCol = (e instanceof EntityPlayer) ? 0xFF38BDF8 : ((e instanceof IMob) ? 0xFFEF4444 : 0xFFA3E635);
            r.roundedRect(centerX + dx - 1.5f, centerY + dz - 1.5f, 3.0f, 3.0f, 1.5f, dotCol);
        }

        /* Player center dot + facing indicator */
        double rad = Math.toRadians(mc.thePlayer.rotationYaw + 90.0D);
        float fx = (float) Math.cos(rad) * 4.5f;
        float fy = (float) Math.sin(rad) * 4.5f;
        r.roundedRect(centerX + fx - 1.0f, centerY + fy - 1.0f, 2.0f, 2.0f, 1.0f, UiTheme.accent());
        r.roundedRect(centerX - 2.0f, centerY - 2.0f, 4.0f, 4.0f, 2.0f, 0xFFFFFFFF);
        r.smallCentered("N", centerX, my + 1.5f, 0xFFEF4444, true);
    }

    public static void drawWaypointsHud(Minecraft mc, UiRenderer r, int x, int y, int w, int h) {
        r.glassCard(x, y, w, h, 5.0f, false, false, 0.88f);
        r.smallText("WAYPOINTS", x + 6, y + 4, UiTheme.accent(), true);
        if (WAYPOINTS.isEmpty()) {
            r.smallText("None (Settings -> Add)", x + 6, y + 15, UiTheme.TEXT_MUTED, true);
            return;
        }
        int rowY = y + 15;
        int shown = 0;
        for (Waypoint wp : WAYPOINTS) {
            if (shown >= 4) break;
            String distStr = "";
            if (mc != null && mc.thePlayer != null) {
                double dx = wp.x - mc.thePlayer.posX;
                double dz = wp.z - mc.thePlayer.posZ;
                int dist = (int) Math.round(Math.hypot(dx, dz));
                distStr = dist + "m";
            }
            r.roundedRect(x + 6, rowY + 2, 4, 4, 2, wp.color);
            r.smallText(UiTheme.fit(r, wp.name, w - 42, true), x + 13, rowY, UiTheme.TEXT, true);
            int dw = r.smallWidth(distStr);
            r.smallText(distStr, x + w - dw - 6, rowY, UiTheme.TEXT_MUTED, true);
            rowY += 10;
            shown++;
        }
    }

    public static void drawRearview(Minecraft mc, UiRenderer r, int x, int y, int w, int h) {
        r.glassCard(x, y, w, h, 5.0f, false, false, 0.90f);
        r.smallCentered("REARVIEW", x + w * 0.5f, y + 3.5f, UiTheme.TEXT_MUTED, true);
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) return;

        float cx = x + w * 0.5f;
        float cy = y + h - 8.0f;
        float radius = Math.min(w * 0.44f, h - 18.0f);
        r.roundedOutline(cx - radius, cy - radius, radius * 2, radius * 2, radius, 0x33FFFFFF);

        double rearYaw = Math.toRadians(mc.thePlayer.rotationYaw + 180.0D);
        double sin = Math.sin(rearYaw);
        double cos = Math.cos(rearYaw);
        boolean threatClose = false;
        int behindCount = 0;

        for (Entity e : mc.theWorld.loadedEntityList) {
            if (e == mc.thePlayer || !(e instanceof EntityLivingBase)) continue;
            double wx = e.posX - mc.thePlayer.posX;
            double wz = e.posZ - mc.thePlayer.posZ;
            double dist = Math.hypot(wx, wz);
            if (dist > 28.0D) continue;
            // Transform into player-rear-facing coordinates
            double forward = -wx * sin + wz * cos;
            double right = wx * cos + wz * sin;
            if (forward < 0.0D) continue;
            behindCount++;
            if (dist < 7.0D) threatClose = true;
            float norm = (float) (radius / 28.0D);
            float px = cx + (float) (right * norm);
            float py = cy - (float) (forward * norm);
            int col = (e instanceof EntityPlayer) ? 0xFFEF4444 : 0xFFF59E0B;
            r.roundedRect(px - 2.0f, py - 2.0f, 4.0f, 4.0f, 2.0f, col);
        }
        r.roundedRect(cx - 2.0f, cy - 2.0f, 4.0f, 4.0f, 2.0f, UiTheme.accent());
        if (threatClose) {
            r.roundedOutline(x, y, w, h, 5.0f, 0xCCEF4444);
        }
        String badge = behindCount == 0 ? "Clear" : (behindCount + " behind");
        r.smallCentered(badge, cx, y + h - 10.0f, threatClose ? 0xFFEF4444 : UiTheme.TEXT_MUTED, true);
    }

    public static void drawPlayerDisplay(Minecraft mc, UiRenderer r, int x, int y, int w, int h) {
        r.glassCard(x, y, w, h, 5.0f, false, false, 0.84f);
        if (mc == null || mc.thePlayer == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        int scale = Math.max(14, Math.min(28, h / 2 - 4));
        GuiInventory.drawEntityOnScreen(x + w / 2, y + h - 7, scale, 18.0F, -6.0F, mc.thePlayer);
        GlStateManager.popMatrix();
        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void drawImageDisplay(Minecraft mc, UiRenderer r, int x, int y, int size) {
        ensureCustomImage(mc);
        r.glassCard(x, y, size, size, 6.0f, false, false, 0.85f);
        int pad = 4;
        if (customImageLoc != null) {
            float aspect = customImageH > 0 ? (customImageW / (float) customImageH) : 1.0f;
            float dw = size - pad * 2;
            float dh = dw / Math.max(0.25f, aspect);
            if (dh > size - pad * 2) {
                dh = size - pad * 2;
                dw = dh * aspect;
            }
            float ix = x + (size - dw) * 0.5f;
            float iy = y + (size - dh) * 0.5f;
            drawTexturedQuad(mc, customImageLoc, ix, iy, dw, dh, 0xFFFFFFFF);
        } else {
            r.brandAppIcon(x + pad, y + pad, size - pad * 2, 0.95f);
        }
    }

    public static String resolveScriptHud(Minecraft mc, MixLite mix) {
        String tpl = mix.scriptHudTemplate();
        if (tpl == null || tpl.isEmpty()) tpl = "{fps} FPS | {cps} CPS | {ping}";
        int fps = Minecraft.getDebugFPS();
        String ping = mix.pingText(mc);
        String user = (mc != null && mc.thePlayer != null) ? mc.thePlayer.getName() : "Player";
        String x = (mc != null && mc.thePlayer != null) ? String.valueOf(MathHelper.floor_double(mc.thePlayer.posX)) : "0";
        String y = (mc != null && mc.thePlayer != null) ? String.valueOf(MathHelper.floor_double(mc.thePlayer.posY)) : "64";
        String z = (mc != null && mc.thePlayer != null) ? String.valueOf(MathHelper.floor_double(mc.thePlayer.posZ)) : "0";
        String hp = (mc != null && mc.thePlayer != null) ? String.format(Locale.ROOT, "%.1f", mc.thePlayer.getHealth()) : "20.0";
        String srv = (mc != null && mc.getCurrentServerData() != null) ? mc.getCurrentServerData().serverIP : "Singleplayer";
        return tpl
                .replace("{fps}", String.valueOf(fps))
                .replace("{cps}", String.valueOf(mix.leftCps()))
                .replace("{ping}", ping)
                .replace("{user}", user)
                .replace("{x}", x)
                .replace("{y}", y)
                .replace("{z}", z)
                .replace("{hp}", hp)
                .replace("{server}", srv)
                .replace("{time}", LocalTime.now().format(CLOCK_FMT));
    }

    public static void drawSoundSubtitles(Minecraft mc, UiRenderer r, int x, int y, int w, int h) {
        long now = System.currentTimeMillis();
        List<SubtitleEntry> active = new ArrayList<>();
        synchronized (SUBTITLES) {
            Iterator<SubtitleEntry> it = SUBTITLES.iterator();
            while (it.hasNext()) {
                SubtitleEntry e = it.next();
                if (now - e.timestampMs > 3000L) it.remove();
                else active.add(e);
            }
        }
        if (active.isEmpty()) {
            r.glassCard(x, y, w, h, 5.0f, false, false, 0.78f);
            r.smallCentered("Sound Subtitles", x + w * 0.5f, y + (h - 8) * 0.5f, UiTheme.TEXT_MUTED, true);
            return;
        }
        int rowH = 12;
        int totalH = Math.max(h, active.size() * rowH + 6);
        r.glassCard(x, y, w, totalH, 5.0f, false, false, 0.86f);
        int ry = y + 4;
        for (SubtitleEntry e : active) {
            float fade = Math.max(0.25f, 1.0f - (now - e.timestampMs) / 3000.0f);
            int a = Math.round(fade * 255.0f);
            int col = (a << 24) | 0x00F1F5F9;
            String dirL = "";
            String dirR = "";
            if (e.positioned && mc != null && mc.thePlayer != null) {
                double dx = e.sx - mc.thePlayer.posX;
                double dz = e.sz - mc.thePlayer.posZ;
                if (dx * dx + dz * dz > 1.5D) {
                    double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
                    double right = dx * Math.cos(yaw) + dz * Math.sin(yaw);
                    if (right < -0.35D) dirL = "< ";
                    else if (right > 0.35D) dirR = " >";
                }
            }
            r.smallCentered(dirL + e.label + dirR, x + w * 0.5f, ry, col, true);
            ry += rowH;
        }
    }

    public static void drawNearbyPlayerList(Minecraft mc, UiRenderer r, int x, int y, int w, int h) {
        r.glassCard(x, y, w, h, 5.0f, false, false, 0.88f);
        r.smallText("NEARBY PLAYERS", x + 6, y + 4, UiTheme.accent(), true);
        List<EntityPlayer> nearby = new ArrayList<>();
        if (mc != null && mc.theWorld != null && mc.thePlayer != null) {
            for (EntityPlayer p : mc.theWorld.playerEntities) {
                if (p == mc.thePlayer || p.isInvisible()) continue;
                if (p.getDistanceToEntity(mc.thePlayer) <= 64.0F) nearby.add(p);
            }
            nearby.sort(Comparator.comparingDouble(p -> p.getDistanceToEntity(mc.thePlayer)));
        }
        if (nearby.isEmpty()) {
            r.smallText("No players nearby", x + 6, y + 15, UiTheme.TEXT_MUTED, true);
            return;
        }
        int ry = y + 15;
        int count = 0;
        for (EntityPlayer p : nearby) {
            if (count >= 4) break;
            int dist = Math.round(p.getDistanceToEntity(mc.thePlayer));
            int hp = Math.round(p.getHealth());
            String info = dist + "m  " + hp + "HP";
            r.smallText(UiTheme.fit(r, p.getName(), w - 58, true), x + 6, ry, UiTheme.TEXT, true);
            int iw = r.smallWidth(info);
            r.smallText(info, x + w - iw - 6, ry, hp <= 8 ? 0xFFEF4444 : UiTheme.TEXT_MUTED, true);
            ry += 10;
            count++;
        }
    }

    /* ---------------- 6. Grim 1:1 500ms Real Pixel Background Brightness Sampler (IslandWidget.java) ---------------- */
    private static long lastContrastSampleMs;
    private static boolean sampledBrightBg;

    /**
     * Ported from Grim {@code IslandWidget.o()}, but sampled from the world instead of
     * the framebuffer: a 1x1 {@code glReadPixels} readback stalls the driver in the
     * middle of the HUD pass, and the sky/sun estimate below is what the old code
     * already fell back to. Same dark/light palette decision, no GPU sync.
     */
    public static boolean isBrightBackground(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - lastContrastSampleMs < 500L) return sampledBrightBg;
        lastContrastSampleMs = now;
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            sampledBrightBg = false;
            return false;
        }
        float sun = mc.theWorld.getSunBrightness(1.0F);
        sampledBrightBg = mc.theWorld.canSeeSky(mc.thePlayer.getPosition())
                && mc.thePlayer.rotationPitch < 22.0F && sun > 0.65F;
        return sampledBrightBg;
    }

    /* ---------------- 7. Multi-Cooldowns Panel HUD ---------------- */
    private static long lastGappleMs;

    public static void noteGappleUsed() {
        lastGappleMs = System.currentTimeMillis();
    }

    public static void drawCooldownsPanel(Minecraft mc, UiRenderer r, MixLite mix, int x, int y, int w, int h, boolean editing) {
        long now = System.currentTimeMillis();
        List<String[]> rows = new ArrayList<>();
        // 1. Ender Pearl (16s)
        long pearlRem = 16000L - (now - mix.lastPearlThrowMs());
        if (pearlRem > 0L) {
            rows.add(new String[] { "Ender Pearl", String.format(Locale.ROOT, "%.1fs", pearlRem / 1000.0F), String.valueOf(pearlRem / 16000.0F) });
        }
        // 2. Golden Apple (4s)
        long gapRem = 4000L - (now - lastGappleMs);
        if (gapRem > 0L) {
            rows.add(new String[] { "Golden Apple", String.format(Locale.ROOT, "%.1fs", gapRem / 1000.0F), String.valueOf(gapRem / 4000.0F) });
        }
        // 3. Combat Tag (15s)
        long combatRem = 15000L - (now - mix.lastCombatMs());
        if (combatRem > 0L) {
            rows.add(new String[] { "Combat Tag", String.format(Locale.ROOT, "%.1fs", combatRem / 1000.0F), String.valueOf(combatRem / 15000.0F) });
        }
        if (rows.isEmpty()) {
            if (!editing) return;
            rows.add(new String[] { "Ender Pearl", "9.4s", "0.58" });
            rows.add(new String[] { "Combat Tag", "11.2s", "0.75" });
        }
        int totalH = 18 + rows.size() * 14;
        mix.drawHudPanel(r, x, y, w, totalH, false, false);
        r.smallText("COOLDOWNS", x + 6, y + 4, UiTheme.accent(), true);
        int ry = y + 16;
        for (String[] row : rows) {
            r.smallText(row[0], x + 6, ry, UiTheme.TEXT, true);
            int tw = r.smallWidth(row[1]);
            r.smallText(row[1], x + w - tw - 6, ry, UiTheme.TEXT_MUTED, true);
            float frac = Math.max(0.0F, Math.min(1.0F, Float.parseFloat(row[2])));
            r.roundedRect(x + 6, ry + 9.5f, w - 12, 2.0f, 1.0f, 0x33FFFFFF);
            r.roundedHGradient(x + 6, ry + 9.5f, Math.max(3.0f, (w - 12) * frac), 2.0f, 1.0f,
                    UiTheme.accent(), UiTheme.accentSecondary());
            ry += 14;
        }
    }

    /* ---------------- 8. Active Keybinds Panel HUD ---------------- */
    public static void drawKeybindPanel(UiRenderer r, MixLite mix, int x, int y, int w, int h) {
        List<String[]> binds = new ArrayList<>();
        binds.add(new String[] { "Mod Menu", MixLite.keyName(mix.modMenuKey()) });
        if (mix.isEnabled(MixLite.Module.ZOOM)) binds.add(new String[] { "Zoom", MixLite.keyName(mix.zoomKey()) });
        if (mix.isEnabled(MixLite.Module.FREELOOK)) binds.add(new String[] { "Freelook", MixLite.keyName(mix.freelookKey()) });
        if (mix.isEnabled(MixLite.Module.HYPIXEL_QUICK_PLAY)) binds.add(new String[] { "Quick Play", MixLite.keyName(mix.quickPlayKey()) });
        if (mix.isEnabled(MixLite.Module.TAPLOOK)) binds.add(new String[] { "Taplook", MixLite.keyName(mix.taplookKey()) });
        if (mix.isEnabled(MixLite.Module.WEB_BROWSER)) binds.add(new String[] { "Browser", MixLite.keyName(mix.webBrowserKey()) });

        int shown = Math.min(5, binds.size());
        int totalH = Math.max(26, 17 + shown * 10);
        mix.drawHudPanel(r, x, y, w, totalH, false, false);
        r.smallText("KEYBINDS", x + 6, y + 4, UiTheme.accent(), true);
        int ry = y + 15;
        for (int i = 0; i < shown; i++) {
            String[] b = binds.get(i);
            r.smallText(b[0], x + 6, ry, UiTheme.TEXT, true);
            String tag = "[" + b[1] + "]";
            int tw = r.smallWidth(tag);
            r.smallText(tag, x + w - tw - 6, ry, UiTheme.TEXT_MUTED, true);
            ry += 10;
        }
    }

    private static void drawTexturedQuad(Minecraft mc, ResourceLocation loc, float x, float y, float w, float h, int argb) {
        if (loc == null) return;
        mc.getTextureManager().bindTexture(loc);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int a = (argb >>> 24) & 0xFF;
        int rr = (argb >>> 16) & 0xFF;
        int gg = (argb >>> 8) & 0xFF;
        int bb = argb & 0xFF;
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        wr.pos(x, y + h, 0.0D).tex(0.0D, 1.0D).color(rr, gg, bb, a).endVertex();
        wr.pos(x + w, y + h, 0.0D).tex(1.0D, 1.0D).color(rr, gg, bb, a).endVertex();
        wr.pos(x + w, y, 0.0D).tex(1.0D, 0.0D).color(rr, gg, bb, a).endVertex();
        wr.pos(x, y, 0.0D).tex(0.0D, 0.0D).color(rr, gg, bb, a).endVertex();
        tess.draw();
        GlStateManager.enableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
