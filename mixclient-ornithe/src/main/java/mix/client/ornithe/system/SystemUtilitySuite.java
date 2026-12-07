package mix.client.ornithe.system;

import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.ToastManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;

/**
 * Ported Forge System, Utility & Server suite for Mix Client (Ornithe Fabric):
 * <ul>
 *   <li><b>Discord RPC</b>: Pure-Java Windows Named Pipe Discord IPC v1 client (zero native DLLs).</li>
 *   <li><b>Mechvibes</b>: Procedural mechanical keyboard switch audio synth (MX Blue/Brown/Red/Topre).</li>
 *   <li><b>Minemen Helper</b>: Practice PvP win-streak tracker, match alerts &amp; auto-gf.</li>
 * </ul>
 */
public final class SystemUtilitySuite {

    /* ---------------- 1. Pure-Java Windows Discord IPC ---------------- */
    private static final String DISCORD_APP_ID = "1217492817264984125";
    private static volatile boolean rpcStarted;
    private static volatile long sessionStartEpochSec = System.currentTimeMillis() / 1000L;
    private static volatile String lastRpcState = "";

    public static void tickSystem(Minecraft mc) {
        MixLite mix = MixLite.get();
        if (mix.isEnabled(MixLite.Module.DISCORD_RPC) && !rpcStarted) {
            startDiscordRpcThread();
        }
        if (mix.isEnabled(MixLite.Module.MECHVIBES)) {
            pollMechvibesKeys();
        }
    }

    private static synchronized void startDiscordRpcThread() {
        if (rpcStarted) return;
        rpcStarted = true;
        Thread t = new Thread(SystemUtilitySuite::discordRpcLoop, "MixClient-DiscordRPC");
        t.setDaemon(true);
        t.start();
    }

    private static void discordRpcLoop() {
        RandomAccessFile pipe = null;
        while (true) {
            try {
                MixLite mix = MixLite.get();
                if (!mix.isEnabled(MixLite.Module.DISCORD_RPC)) {
                    if (pipe != null) {
                        try { pipe.close(); } catch (Throwable ignored) {}
                        pipe = null;
                        lastRpcState = "";
                    }
                    Thread.sleep(2500L);
                    continue;
                }
                if (pipe == null) {
                    pipe = openDiscordPipe();
                    if (pipe == null) {
                        Thread.sleep(8000L);
                        continue;
                    }
                    sendIpcFrame(pipe, 0, "{\"v\":1,\"client_id\":\"" + DISCORD_APP_ID + "\"}");
                    readIpcFrameQuiet(pipe);
                    lastRpcState = "";
                }

                String details = "Mix Client 1.8.9 (Argentum)";
                String state = buildPresenceState(mix.discordShowServer());
                if (!state.equals(lastRpcState)) {
                    lastRpcState = state;
                    String payload = "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + getPid()
                            + ",\"activity\":{\"details\":\"" + escapeJson(details)
                            + "\",\"state\":\"" + escapeJson(state)
                            + "\",\"timestamps\":{\"start\":" + sessionStartEpochSec + "}}}"
                            + ",\"nonce\":\"mix-" + System.nanoTime() + "\"}";
                    sendIpcFrame(pipe, 1, payload);
                    readIpcFrameQuiet(pipe);
                }
                Thread.sleep(5000L);
            } catch (Throwable err) {
                if (pipe != null) {
                    try { pipe.close(); } catch (Throwable ignored) {}
                    pipe = null;
                }
                try { Thread.sleep(8000L); } catch (InterruptedException ignored) { return; }
            }
        }
    }

    private static RandomAccessFile openDiscordPipe() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) return null;
        for (int i = 0; i < 10; i++) {
            try {
                return new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void sendIpcFrame(RandomAccessFile pipe, int opcode, String json) throws Exception {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(opcode);
        hdr.putInt(data.length);
        pipe.write(hdr.array());
        pipe.write(data);
    }

    private static void readIpcFrameQuiet(RandomAccessFile pipe) {
        try {
            byte[] hdr = new byte[8];
            pipe.readFully(hdr);
            ByteBuffer bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
            bb.getInt();
            int len = bb.getInt();
            if (len > 0 && len < 65536) {
                byte[] skip = new byte[len];
                pipe.readFully(skip);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String buildPresenceState(boolean showServer) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) return "In Main Menu";
        if (mc.isSingleplayer()) return "Playing Singleplayer";
        if (showServer && mc.getCurrentServerData() != null && mc.getCurrentServerData().serverIP != null) {
            return "Playing on " + mc.getCurrentServerData().serverIP;
        }
        return "Playing Multiplayer";
    }

    private static long getPid() {
        try {
            String jvm = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
            int at = jvm.indexOf('@');
            return at > 0 ? Long.parseLong(jvm.substring(0, at)) : 1000L;
        } catch (Throwable ignored) {
            return 1000L;
        }
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /* ---------------- 2. Mechvibes Procedural Keyboard Synth ---------------- */
    private static final int[] TRACKED_KEYS = {
            Keyboard.KEY_W, Keyboard.KEY_A, Keyboard.KEY_S, Keyboard.KEY_D,
            Keyboard.KEY_SPACE, Keyboard.KEY_LSHIFT, Keyboard.KEY_LCONTROL,
            Keyboard.KEY_1, Keyboard.KEY_2, Keyboard.KEY_3, Keyboard.KEY_4,
            Keyboard.KEY_5, Keyboard.KEY_6, Keyboard.KEY_7, Keyboard.KEY_8, Keyboard.KEY_9,
            Keyboard.KEY_E, Keyboard.KEY_Q, Keyboard.KEY_R, Keyboard.KEY_F, Keyboard.KEY_C, Keyboard.KEY_T
    };
    private static final boolean[] KEY_PREV = new boolean[TRACKED_KEYS.length];
    private static final int VOICE_COUNT = 4;
    private static final Clip[] VOICES = new Clip[VOICE_COUNT];
    private static int bakedProfile = -1;
    private static int voiceCursor = 0;
    private static boolean audioBroken = false;

    private static void pollMechvibesKeys() {
        if (audioBroken || !Keyboard.isCreated()) return;
        for (int i = 0; i < TRACKED_KEYS.length; i++) {
            boolean down = Keyboard.isKeyDown(TRACKED_KEYS[i]);
            if (down && !KEY_PREV[i]) {
                playKeyClick(MixLite.get().mechvibesProfile(), MixLite.get().mechvibesVolume());
            }
            KEY_PREV[i] = down;
        }
    }

    private static void playKeyClick(int profile, float volume) {
        if (audioBroken || volume <= 0.02f) return;
        try {
            if (bakedProfile != profile || VOICES[0] == null) {
                bakeSwitchClips(profile);
                bakedProfile = profile;
            }
            Clip clip = VOICES[voiceCursor];
            voiceCursor = (voiceCursor + 1) % VOICE_COUNT;
            if (clip == null) return;
            if (clip.isRunning()) clip.stop();
            clip.setFramePosition(0);
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                float dB = (float) (20.0 * Math.log10(Math.max(0.05, volume)));
                gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), dB)));
            }
            clip.start();
        } catch (Throwable err) {
            audioBroken = true;
        }
    }

    private static void bakeSwitchClips(int profile) throws Exception {
        // 0=MX Blue (sharp clicky), 1=MX Brown (tactile thock), 2=MX Red (deep linear), 3=Topre (soft thock)
        float sampleRate = 22050.0f;
        int samples = (int) (sampleRate * 0.032f); // 32ms crisp transient
        byte[] pcm = new byte[samples * 2];
        double baseFreq = profile == 0 ? 1850.0 : (profile == 1 ? 920.0 : (profile == 2 ? 520.0 : 410.0));
        double clickMix = profile == 0 ? 0.65 : (profile == 1 ? 0.35 : (profile == 2 ? 0.18 : 0.12));
        double decay = profile == 0 ? 180.0 : (profile == 1 ? 140.0 : 120.0);
        long seed = 1337L + profile * 97L;
        for (int i = 0; i < samples; i++) {
            double t = i / (double) sampleRate;
            double env = Math.exp(-t * decay);
            seed = seed * 6364136223846793005L + 1L;
            double noise = (((seed >>> 33) & 0xFFFF) / 32768.0 - 1.0);
            double tone = Math.sin(2.0 * Math.PI * baseFreq * t) * 0.55
                    + Math.sin(2.0 * Math.PI * (baseFreq * 0.42) * t) * 0.45;
            double v = (tone * (1.0 - clickMix) + noise * clickMix) * env * 0.72;
            short s = (short) Math.max(-32767, Math.min(32767, Math.round(v * 32767.0)));
            pcm[i * 2] = (byte) (s & 0xFF);
            pcm[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        AudioFormat fmt = new AudioFormat(sampleRate, 16, 1, true, false);
        for (int v = 0; v < VOICE_COUNT; v++) {
            if (VOICES[v] != null) {
                try { VOICES[v].close(); } catch (Throwable ignored) {}
            }
            Clip c = AudioSystem.getClip();
            c.open(fmt, pcm, 0, pcm.length);
            VOICES[v] = c;
        }
    }

    /* ---------------- 3. Minemen Club / Practice Helper ---------------- */
    private static int practiceWinStreak = 0;
    private static long lastPracticeMsgMs = 0L;

    public static int practiceWinStreak() {
        return practiceWinStreak;
    }

    public static void onPracticeChat(String raw) {
        MixLite mix = MixLite.get();
        if (!mix.isEnabled(MixLite.Module.MINEMEN) || raw == null) return;
        String clean = raw.replaceAll("\u00A7[0-9a-fk-or]", "").trim();
        String low = clean.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (low.contains("opponent:") || low.contains("starting duel against")) {
            ToastManager.push(ToastManager.Type.INFO, "Minemen Match", clean);
            return;
        }
        if (now - lastPracticeMsgMs < 4000L) return;
        Minecraft mc = Minecraft.getMinecraft();
        String self = (mc != null && mc.thePlayer != null) ? mc.thePlayer.getName().toLowerCase(Locale.ROOT) : "";
        if (!self.isEmpty() && (low.contains("winner: " + self) || low.contains(self + " won the match"))) {
            practiceWinStreak++;
            lastPracticeMsgMs = now;
            ToastManager.push(ToastManager.Type.SUCCESS, "Victory!", "Win Streak: " + practiceWinStreak);
            if (mix.minemenAutoGf() && mc.thePlayer != null) {
                mc.thePlayer.sendChatMessage("gf");
            }
        } else if (low.contains("winner:") && !self.isEmpty() && !low.contains(self)) {
            practiceWinStreak = 0;
            lastPracticeMsgMs = now;
            if (mix.minemenAutoGf() && mc.thePlayer != null) {
                mc.thePlayer.sendChatMessage("gf");
            }
        }
    }
}
