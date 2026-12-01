package mix.client.mixui.utils.animation;

/**
 * Ported verbatim from Adapt+ (dev.adapt.v3.util.animation.Spring): a
 * stiffness/damping spring integrated in fixed 4 ms substeps, so the menu's
 * hover, highlight and entrance motion uses the same numbers as its source.
 */
public final class Spring {
    public float value;
    public float velocity;
    public float target;
    public float stiffness;
    public float damping;
    public long lastNanos = -1L;

    public Spring(float value, float stiffness, float damping) {
        this.value = value;
        this.target = value;
        this.stiffness = stiffness;
        this.damping = damping;
    }

    public static Spring smooth(float value) {
        return new Spring(value, 220.0F, 22.0F);
    }

    public static Spring snappy(float value) {
        return new Spring(value, 900.0F, 60.0F);
    }

    public static Spring bouncy(float value) {
        return new Spring(value, 260.0F, 14.0F);
    }

    public static Spring gentle(float value) {
        return new Spring(value, 90.0F, 16.0F);
    }

    public Spring target(float value) {
        this.target = value;
        return this;
    }

    public float update() {
        long now = System.nanoTime();
        if (this.lastNanos < 0L) {
            this.lastNanos = now;
            return this.value;
        }

        float delta = (float) (now - this.lastNanos) / 1.0E9F;
        this.lastNanos = now;
        if (delta > 0.05F) {
            delta = 0.05F;
        }

        int steps = Math.max(1, (int) Math.ceil(delta / 0.004F));
        float step = delta / steps;

        for (int i = 0; i < steps; i++) {
            float force = -this.stiffness * (this.value - this.target) - this.damping * this.velocity;
            this.velocity += force * step;
            this.value = this.value + this.velocity * step;
        }

        if (Math.abs(this.value - this.target) < 5.0E-4F && Math.abs(this.velocity) < 5.0E-4F) {
            this.value = this.target;
            this.velocity = 0.0F;
        }

        return this.value;
    }

    public float get() {
        return this.value;
    }

    public float getTarget() {
        return this.target;
    }

    public void snap(float value) {
        this.value = value;
        this.target = value;
        this.velocity = 0.0F;
    }

    public void impulse(float value) {
        this.velocity += value;
    }

    public boolean isSettled() {
        return this.value == this.target && this.velocity == 0.0F;
    }
}
