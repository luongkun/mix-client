package mix.client.mixui.management.music.audio;

/* A source of 16-bit PCM audio: one open file or stream, played start to
   finish. The engine owns the thread; implementations only decode. */
public interface PcmDecoder {

    int getSampleRate();

    int getChannels();

    /** Length in seconds, or -1 when the source cannot tell (a stream without a length). */
    float getDurationSeconds();

    /**
     * Decodes into {@code out} (interleaved 16-bit samples).
     *
     * @return samples written, or -1 once the source is exhausted
     */
    int readPcm(short[] out) throws Exception;

    /** Moves the playhead so the next {@link #readPcm} continues at {@code seconds}. */
    void seekTo(float seconds) throws Exception;

    void close();
}
