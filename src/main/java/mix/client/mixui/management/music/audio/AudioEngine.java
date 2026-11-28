package mix.client.mixui.management.music.audio;

import java.util.Arrays;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays {@link PcmDecoder PcmDecoders} on one dedicated thread through Java
 * Sound, which every JRE ships — no JavaFX, no third-party player.
 *
 * <p>Callers hand a decoder over with {@link #play} and get control back at
 * once; opening the audio line and decoding happen off the calling thread.
 * A second {@code play} (or {@link #stop}) replaces the current decoder: the
 * thread notices through a generation counter and the old line is closed
 * under it, which also unblocks a pending write.</p>
 */
public final class AudioEngine implements Runnable {

    /* 4096 frames is about 90 ms at 44.1 kHz: small enough for a seek to land
       quickly, large enough to keep the decoder ahead of the line */
    private static final int CHUNK_FRAMES = 4096;

    private final Object lock = new Object();
    private final Spectrum spectrum = new Spectrum(1024);

    private PcmDecoder queued;
    private float queuedStart;
    private Runnable queuedEnd;
    private int generation;

    private volatile boolean alive = true;
    private volatile boolean paused;
    private volatile float volume = 0.8F;
    private volatile boolean seekRequested;
    private volatile float seekTarget;

    /* state of the decoder that is playing, written only by the audio thread */
    private volatile SourceDataLine activeLine;
    private volatile float duration = -1F;
    private volatile float baseSeconds;
    private volatile float writtenFrames;

    private Thread thread;
    private volatile String lastError;
    private volatile boolean finished;

    public AudioEngine() {
        thread = new Thread(this, "MixClient-Audio");
        thread.setDaemon(true);
        thread.start();
    }

    /** Plays {@code decoder} from {@code startSeconds}; {@code onEnd} runs on the audio thread when it plays out. */
    public void play(PcmDecoder decoder, float startSeconds, Runnable onEnd) {
        synchronized (lock) {
            generation += 1;
            finished = false;
            lastError = null;
            queued = decoder;
            queuedStart = Math.max(0F, startSeconds);
            queuedEnd = onEnd;
            lock.notifyAll();
        }
    }

    /** Stops and forgets the current decoder without reporting an end. */
    public void stop() {
        synchronized (lock) {
            generation += 1;
            queued = null;
            queuedEnd = null;
            closeLine();
            lock.notifyAll();
        }
    }

    public void setPaused(boolean value) {
        paused = value;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setVolume(float value) {
        volume = Math.max(0F, Math.min(1F, value));
    }

    public float getVolume() {
        return volume;
    }

    public void seek(float seconds) {
        seekTarget = Math.max(0F, seconds);
        seekRequested = true;
    }

    /** True while a decoder is loaded, playing or paused. */
    public boolean isActive() {
        synchronized (lock) {
            return queued != null || activeLine != null;
        }
    }

    public boolean isFinished() {
        return finished;
    }

    /** Playhead in seconds into the current decoder, 0 when nothing is loaded. */
    public float position() {
        SourceDataLine line = activeLine;
        if (line == null) {
            return 0F;
        }
        float queuedFrames = (line.getBufferSize() - line.available()) / (float) (line.getFormat().getFrameSize());
        return Math.max(0F, baseSeconds + (writtenFrames - queuedFrames) / line.getFormat().getSampleRate());
    }

    public float duration() {
        return duration;
    }

    public String getLastError() {
        return lastError;
    }

    public Spectrum getSpectrum() {
        return spectrum;
    }

    /** Shuts the thread down for good; the engine cannot be reused afterwards. */
    public void shutdown() {
        synchronized (lock) {
            alive = false;
            generation += 1;
            queued = null;
            closeLine();
            lock.notifyAll();
        }
    }

    @Override
    public void run() {
        while (alive) {
            PcmDecoder decoder;
            float start;
            int own;
            Runnable onEnd;
            synchronized (lock) {
                while (alive && queued == null) {
                    try {
                        lock.wait();
                    } catch (InterruptedException interrupted) {
                        return;
                    }
                }
                if (!alive) {
                    return;
                }
                decoder = queued;
                start = queuedStart;
                own = generation;
                onEnd = queuedEnd;
                queued = null;
            }
            try {
                play(decoder, start, own, onEnd);
            } catch (Throwable error) {
                if (own == generation && alive) {
                    lastError = String.valueOf(error.getMessage() == null ? error : error.getMessage());
                }
            } finally {
                decoder.close();
            }
        }
    }

    private void play(PcmDecoder decoder, float start, int own, Runnable onEnd) throws Exception {
        SourceDataLine line = null;
        boolean completed = false;
        boolean reportEnd = false;
        try {
            if (start > 0F) {
                decoder.seekTo(start);
            }
            if (own != generation) {
                return;
            }
            AudioFormat format = new AudioFormat(decoder.getSampleRate(), 16, decoder.getChannels(), true, false);
            line = AudioSystem.getSourceDataLine(format);
            /* a third of a second of headroom keeps playback smooth under load */
            line.open(format, Math.max(4096, decoder.getSampleRate() * decoder.getChannels() * 2 / 3));
            line.start();
            activeLine = line;
            duration = decoder.getDurationSeconds();
            baseSeconds = start;
            writtenFrames = 0F;
            spectrum.setSampleRate(decoder.getSampleRate());

            short[] pcm = new short[CHUNK_FRAMES * decoder.getChannels()];
            byte[] bytes = new byte[pcm.length * 2];
            while (alive && own == generation) {
                if (seekRequested) {
                    float target = seekTarget;
                    seekRequested = false;
                    decoder.seekTo(target);
                    if (own != generation) {
                        return;
                    }
                    line.flush();
                    baseSeconds = target;
                    writtenFrames = 0F;
                }
                if (paused) {
                    Thread.sleep(15L);
                    continue;
                }
                int samples = decoder.readPcm(pcm);
                if (samples < 0) {
                    completed = true;
                    break;
                }
                applyVolume(pcm, samples);
                spectrum.push(pcm, samples, decoder.getChannels());
                for (int i = 0; i < samples; i += 1) {
                    bytes[2 * i] = (byte) pcm[i];
                    bytes[2 * i + 1] = (byte) (pcm[i] >> 8);
                }
                int offset = 0;
                while (offset < samples * 2) {
                    /* blocks while the line's buffer is full; closing the line
                       from stop() is what gets a blocked write out */
                    offset += line.write(bytes, offset, samples * 2 - offset);
                    if (own != generation || !alive) {
                        return;
                    }
                }
                writtenFrames += samples / decoder.getChannels();
            }
            if (completed && alive && own == generation) {
                /* let the last of the buffer reach the speakers before the next track */
                line.drain();
                reportEnd = true;
                finished = true;
            }
        } finally {
            if (activeLine == line) {
                activeLine = null;
            }
            if (line != null) {
                try {
                    line.stop();
                    line.close();
                } catch (Throwable ignored) {
                    /* already closed by stop() */
                }
            }
            if (reportEnd && onEnd != null) {
                try {
                    onEnd.run();
                } catch (Throwable ignored) {
                    /* a listener must not take the audio thread down */
                }
            }
        }
    }

    /* Volume is applied to the samples themselves: a SourceDataLine is not
       required to offer a gain control, and this way every output device
       behaves the same. Squared, because hearing is logarithmic. */
    private void applyVolume(short[] pcm, int samples) {
        float gain = volume * volume;
        if (gain >= 0.999F) {
            return;
        }
        if (gain <= 0.001F) {
            Arrays.fill(pcm, 0, samples, (short) 0);
            return;
        }
        for (int i = 0; i < samples; i += 1) {
            float value = pcm[i] * gain;
            pcm[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, value));
        }
    }

    private void closeLine() {
        SourceDataLine line = activeLine;
        if (line != null) {
            try {
                line.stop();
                line.close();
            } catch (Throwable ignored) {
                /* closed twice, or already gone */
            }
        }
    }

    /** So callers can tell "no speaker device" from a broken file. */
    public static boolean audioAvailable() {
        try {
            SourceDataLine.Info info = new SourceDataLine.Info(SourceDataLine.class, new AudioFormat(44100F, 16, 2, true, false));
            return AudioSystem.isLineSupported(info);
        } catch (Throwable error) {
            return false;
        }
    }
}
