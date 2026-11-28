package mix.client.mixui.management.music.audio;

import java.io.File;
import java.io.IOException;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

/**
 * Anything Java Sound reads natively (WAV, AIFF, AU) as 16-bit PCM.
 *
 * <p>MP3 is not among those: the JDK has no decoder for it, which is why
 * {@link Mp3Decoder} exists. A file neither of them opens is simply not
 * playable and the library says so instead of staying silent.</p>
 */
public final class WavDecoder implements PcmDecoder {

    private final File file;
    private final AudioFormat target;
    private final int sampleRate;
    private final int channels;
    private final float duration;

    private AudioInputStream in;
    private byte[] scratch;

    public WavDecoder(File file) throws IOException {
        this.file = file;
        try (AudioInputStream raw = AudioSystem.getAudioInputStream(file)) {
            AudioFormat format = raw.getFormat();
            sampleRate = Math.round(format.getSampleRate());
            channels = format.getChannels();
            target = new AudioFormat(sampleRate, 16, channels, true, false);
            duration = raw.getFrameLength() == AudioSystem.NOT_SPECIFIED ? -1F : raw.getFrameLength() / (float) sampleRate;
        } catch (UnsupportedAudioFileException exception) {
            throw new IOException("Unsupported audio format: " + file.getName(), exception);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Unsupported audio format: " + file.getName(), exception);
        }
        seekTo(0F);
    }

    @Override
    public int getSampleRate() {
        return sampleRate;
    }

    @Override
    public int getChannels() {
        return channels;
    }

    @Override
    public float getDurationSeconds() {
        return duration;
    }

    @Override
    public int readPcm(short[] out) throws IOException {
        if (in == null) {
            return -1;
        }
        if (scratch == null || scratch.length < out.length * 2) {
            scratch = new byte[out.length * 2];
        }
        int wanted = out.length * 2;
        int read = 0;
        while (read < wanted) {
            int count = in.read(scratch, read, wanted - read);
            if (count < 0) {
                break;
            }
            read += count;
        }
        for (int i = 0; i < read / 2; i += 1) {
            /* little endian, as declared by the target format */
            out[i] = (short) ((scratch[2 * i] & 0xFF) | (scratch[2 * i + 1] << 8));
        }
        return read == 0 ? -1 : read / 2;
    }

    @Override
    public void seekTo(float seconds) throws IOException {
        close();
        try {
            in = AudioSystem.getAudioInputStream(target, AudioSystem.getAudioInputStream(file));
        } catch (UnsupportedAudioFileException exception) {
            throw new IOException("Unsupported audio format: " + file.getName(), exception);
        }
        long skip = (long) (Math.max(0F, seconds) * sampleRate) * channels * 2L;
        if (scratch == null) {
            scratch = new byte[8192];
        }
        /* skip() is not guaranteed to move a converted stream, so read instead */
        while (skip > 0L) {
            int count = in.read(scratch, 0, (int) Math.min(scratch.length, skip));
            if (count < 0) {
                break;
            }
            skip -= count;
        }
    }

    @Override
    public void close() {
        if (in != null) {
            try {
                in.close();
            } catch (IOException ignored) {
                /* the file is being dropped either way */
            }
            in = null;
        }
    }
}
