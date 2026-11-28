package mix.client.mixui.management.music.audio;

import java.io.IOException;
import java.io.InputStream;

import mix.client.mixui.mp3.decoder.Bitstream;
import mix.client.mixui.mp3.decoder.Decoder;
import mix.client.mixui.mp3.decoder.Header;
import mix.client.mixui.mp3.decoder.SampleBuffer;

/**
 * MPEG audio (MP3) decoded to PCM through the bundled JLayer decoder.
 *
 * <p>The source is a factory rather than a stream because seeking reopens it:
 * an MP3 has no index, so the only way to land on a time is to start over and
 * drop frames. The same class therefore serves a file and an HTTP stream.</p>
 */
public final class Mp3Decoder implements PcmDecoder {

    /** Opens the source again; each call must return a fresh stream at its start. */
    public interface StreamFactory {
        InputStream open() throws IOException;
    }

    private final StreamFactory factory;
    private final long lengthBytes;

    private Bitstream bits;
    private Decoder decoder;
    private Header pending;
    private boolean ended;

    private int sampleRate;
    private int channels;
    private int frameSamples;
    private float duration = -1F;

    public Mp3Decoder(StreamFactory factory, long lengthBytes) throws IOException {
        this.factory = factory;
        this.lengthBytes = lengthBytes;
        try {
            openStream();
        } catch (IOException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IOException("Not an MP3 stream: " + exception.getMessage(), exception);
        }
        sampleRate = pending.frequency();
        channels = pending.mode() == Header.SINGLE_CHANNEL ? 1 : 2;
        frameSamples = pending.version() == Header.MPEG1 ? 1152 : 576;
        /* bitrate() is bits per second, so the length in seconds falls straight
           out of it — for a constant-bitrate file */
        if (lengthBytes > 0L && pending.bitrate() > 0) {
            duration = lengthBytes * 8F / pending.bitrate();
        }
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

    /** Counts every frame of the source: exact where the bitrate estimate is not (VBR files). */
    public void measureDuration() throws Exception {
        Bitstream scan = new Bitstream(factory.open());
        try {
            float seconds = 0F;
            Header header;
            while ((header = scan.readFrame()) != null) {
                seconds += (header.version() == Header.MPEG1 ? 1152F : 576F) / header.frequency();
                scan.closeFrame();
            }
            duration = seconds;
        } finally {
            scan.close();
        }
    }

    @Override
    public int readPcm(short[] out) throws Exception {
        if (ended) {
            return -1;
        }
        int written = 0;
        /* whole frames only, so a frame is never split across two calls */
        while (pending != null && written + frameSamples * channels <= out.length) {
            Header header = pending;
            pending = null;
            SampleBuffer buffer = (SampleBuffer) decoder.decodeFrame(header, bits);
            bits.closeFrame();
            int count = Math.min(buffer.getBufferLength(), out.length - written);
            System.arraycopy(buffer.getBuffer(), 0, out, written, count);
            written += count;
            pending = bits.readFrame();
        }
        if (pending == null) {
            ended = true;
        }
        return written == 0 ? -1 : written;
    }

    @Override
    public void seekTo(float seconds) throws Exception {
        long target = (long) (Math.max(0F, seconds) * sampleRate / frameSamples);
        /* A frame borrows audio from the frames before it (the bit reservoir).
           Start a little earlier and throw that output away, or the first
           quarter second after a seek crackles. */
        long start = Math.max(0L, target - 10L);
        openStream();
        long skipped = 0L;
        while (pending != null && skipped < start) {
            bits.closeFrame();
            pending = bits.readFrame();
            skipped += 1L;
        }
        decoder = new Decoder();
        while (pending != null && skipped < target) {
            decoder.decodeFrame(pending, bits);
            bits.closeFrame();
            pending = bits.readFrame();
            skipped += 1L;
        }
    }

    private void openStream() throws Exception {
        closeStream();
        bits = new Bitstream(factory.open());
        decoder = new Decoder();
        ended = false;
        pending = bits.readFrame();
        if (pending == null) {
            closeStream();
            throw new IOException("No MPEG audio frames found");
        }
    }

    private void closeStream() throws Exception {
        if (bits != null) {
            bits.close();
            bits = null;
        }
        pending = null;
    }

    @Override
    public void close() {
        try {
            closeStream();
        } catch (Exception ignored) {
            /* closing a source that is already gone */
        }
    }
}
