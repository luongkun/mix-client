package mix.client.mixui.utils.animation;

public final class Motion {

    private float value;
    private float target;
    private float velocity;

    public Motion(float initial) {
        this.value = initial;
        this.target = initial;
    }

    public void target(float target) {
        this.target = target;
    }

    public float update(float dt, float stiffness, float damping) {
        dt = Math.min(0.05F, Math.max(0.001F, dt));
        velocity += (target - value) * stiffness * dt;
        velocity *= (float) Math.exp(-damping * dt);
        value += velocity * dt;
        if (Math.abs(target - value) < 0.001F && Math.abs(velocity) < 0.001F) {
            value = target;
            velocity = 0.0F;
        }
        return value;
    }
}
