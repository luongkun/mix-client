package mix.client.ornithe.ui;

/**
 * Damped harmonic oscillator spring animation ported from OpenAdapt 3.1.
 * Uses 4ms fixed substeps for frame-rate independent, silky-smooth UI physics.
 */
public final class Spring {

    public float value;
    public float velocity;
    public float target;
    public float stiffness;
    public float damping;
    public long lastNanos = -1L;

    public Spring(float initial, float stiffness, float damping) {
        this.value = initial;
        this.target = initial;
        this.stiffness = stiffness;
        this.damping = damping;
    }

    public static Spring smooth(float initial) {
        return new Spring(initial, 220.0F, 22.0F);
    }

    public static Spring snappy(float initial) {
        return new Spring(initial, 900.0F, 60.0F);
    }

    public static Spring bouncy(float initial) {
        return new Spring(initial, 260.0F, 14.0F);
    }

    public static Spring gentle(float initial) {
        return new Spring(initial, 90.0F, 16.0F);
    }

    public Spring target(float nextTarget) {
        this.target = nextTarget;
        return this;
    }

    public float update() {
        long now = System.nanoTime();
        if (this.lastNanos < 0L) {
            this.lastNanos = now;
            return this.value;
        }

        float dt = (float) (now - this.lastNanos) / 1.0E9F;
        this.lastNanos = now;
        if (dt > 0.05F) {
            dt = 0.05F;
        }

        int steps = Math.max(1, (int) Math.ceil(dt / 0.002F));
        float step = dt / steps;
        for (int i = 0; i < steps; i++) {
            float accel = -this.stiffness * (this.value - this.target) - this.damping * this.velocity;
            this.velocity += accel * step;
            this.value += this.velocity * step;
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

    public void snap(float nextValue) {
        this.value = nextValue;
        this.target = nextValue;
        this.velocity = 0.0F;
        this.lastNanos = System.nanoTime();
    }

    public void impulse(float deltaVelocity) {
        this.velocity += deltaVelocity;
    }

    public boolean isSettled() {
        return this.value == this.target && this.velocity == 0.0F;
    }
}
