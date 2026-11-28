package mix.client.mixui.management.music.audio;

/**
 * Spectrum of the audio being played, for the visualisers.
 *
 * <p>Decoded samples are pushed in on the audio thread and turned into
 * log-spaced bands in decibels; the render thread only reads {@link #level}.
 * The scale matches what the old JavaFX visualiser fed the HUD (roughly
 * -60 dB to 0), so the existing bars keep their proportions.</p>
 */
public final class Spectrum {

    public static final int BANDS = 100;
    private static final float FLOOR_DB = -60F;
    private static final float CEILING_DB = 2F;
    private static final float LOW_HZ = 45F;
    private static final float HIGH_HZ = 15500F;

    private final int size;
    private final float[] window;
    private final float[] real;
    private final float[] imag;
    private final float[] mono;
    private int filled;
    private final int[] firstBin = new int[BANDS];
    private final int[] lastBin = new int[BANDS];
    private final float[] levels = new float[BANDS];
    private long lastAnalysisNanos;
    private final float[] cos;
    private final float[] sin;
    private final int[] reverse;

    public Spectrum(int size) {
        this.size = size;
        window = new float[size];
        real = new float[size];
        imag = new float[size];
        mono = new float[size];
        cos = new float[size / 2];
        sin = new float[size / 2];
        reverse = new int[size];
        for (int i = 0; i < size; i += 1) {
            window[i] = 0.5F - 0.5F * (float) Math.cos(2.0 * Math.PI * i / size);
        }
        int bits = Integer.numberOfTrailingZeros(size);
        for (int i = 0; i < size; i += 1) {
            int value = i;
            int result = 0;
            for (int bit = 0; bit < bits; bit += 1) {
                result = (result << 1) | (value & 1);
                value >>>= 1;
            }
            reverse[i] = result;
        }
        for (int i = 0; i < size / 2; i += 1) {
            cos[i] = (float) Math.cos(-2.0 * Math.PI * i / size);
            sin[i] = (float) Math.sin(-2.0 * Math.PI * i / size);
        }
        java.util.Arrays.fill(levels, FLOOR_DB);
    }

    /** Sets the band edges once the sample rate of the source is known. */
    public synchronized void setSampleRate(int sampleRate) {
        float top = Math.min(HIGH_HZ, sampleRate / 2F);
        for (int band = 0; band < BANDS; band += 1) {
            float low = LOW_HZ * (float) Math.pow(top / LOW_HZ, band / (double) BANDS);
            float high = LOW_HZ * (float) Math.pow(top / LOW_HZ, (band + 1) / (double) BANDS);
            firstBin[band] = Math.max(1, Math.round(low * size / sampleRate));
            lastBin[band] = Math.max(firstBin[band], Math.round(high * size / sampleRate) - 1);
        }
    }

    /** Feeds interleaved samples; called on the audio thread. */
    public synchronized void push(short[] pcm, int samples, int channels) {
        int frames = samples / Math.max(1, channels);
        for (int frame = 0; frame < frames; frame += 1) {
            int sum = 0;
            for (int channel = 0; channel < channels; channel += 1) {
                sum += pcm[frame * channels + channel];
            }
            if (filled == size) {
                analyze();
                filled = 0;
            }
            mono[filled] = sum / (float) (channels * 32768F);
            filled += 1;
        }
    }

    /** Lets the bars fall when nothing is being pushed; called on the render thread. */
    public synchronized void release(float seconds) {
        fall(seconds);
    }

    /** A band's level in decibels, FLOOR_DB..CEILING_DB. */
    public synchronized float level(int band) {
        return levels[band];
    }

    public synchronized float peak() {
        float peak = FLOOR_DB;
        for (float level : levels) {
            peak = Math.max(peak, level);
        }
        return peak;
    }

    /* one full window per pass; at 44.1 kHz and 1024 samples that is 43 a second */
    private void analyze() {
        long now = System.nanoTime();
        fall(lastAnalysisNanos == 0L ? 0.02F : (now - lastAnalysisNanos) / 1.0E9F);
        lastAnalysisNanos = now;
        for (int i = 0; i < size; i += 1) {
            real[i] = mono[i] * window[i];
            imag[i] = 0F;
        }
        for (int i = 0; i < size; i += 1) {
            int j = reverse[i];
            if (j > i) {
                float value = real[i];
                real[i] = real[j];
                real[j] = value;
            }
        }
        for (int block = 2; block <= size; block <<= 1) {
            int half = block >> 1;
            int step = size / block;
            for (int start = 0; start < size; start += block) {
                for (int k = 0; k < half; k += 1) {
                    int a = start + k;
                    int b = a + half;
                    float tre = real[b] * cos[k * step] - imag[b] * sin[k * step];
                    float tim = real[b] * sin[k * step] + imag[b] * cos[k * step];
                    real[b] = real[a] - tre;
                    imag[b] = imag[a] - tim;
                    real[a] += tre;
                    imag[a] += tim;
                }
            }
        }
        /* a full-scale sine under the Hann window reads size/4; bands are
           averaged, and quiet music sits well below, hence the gentle lift */
        float reference = size / 4F;
        for (int band = 0; band < BANDS; band += 1) {
            float sum = 0F;
            for (int bin = firstBin[band]; bin <= lastBin[band]; bin += 1) {
                sum += (float) Math.sqrt(real[bin] * real[bin] + imag[bin] * imag[bin]);
            }
            float magnitude = sum / Math.max(1, lastBin[band] - firstBin[band] + 1);
            float decibels = (float) (20.0 * Math.log10(magnitude / reference + 1.0E-9)) + 14F;
            levels[band] = Math.max(Math.min(CEILING_DB, decibels), levels[band]);
        }
    }

    /* Bars rise at once and take about a second to fall back to the floor. */
    private void fall(float seconds) {
        float drop = Math.max(0F, seconds) * 60F;
        for (int band = 0; band < BANDS; band += 1) {
            levels[band] = Math.max(FLOOR_DB, levels[band] - drop);
        }
    }
}
