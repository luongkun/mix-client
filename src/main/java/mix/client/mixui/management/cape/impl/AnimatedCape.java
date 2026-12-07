package mix.client.mixui.management.cape.impl;

import mix.client.mixui.management.cape.CapeCategory;
import net.minecraft.util.ResourceLocation;

/**
 * Frame-sequence Animated Cape (CM-Pack style): swaps pre-baked PNG frames on a lightweight
 * timer with zero shader overhead. Extends {@link NormalCape} so Wardrobe cards and both
 * in-game & 3D preview cape renderers animate automatically.
 */
public class AnimatedCape extends NormalCape {

    private final ResourceLocation[] frames;
    private final long frameDurationMs;

    public AnimatedCape(String name, ResourceLocation sample, ResourceLocation[] frames,
                        long frameDurationMs, boolean premium, CapeCategory category) {
        super(name, sample, (frames != null && frames.length > 0) ? frames[0] : null, premium, category);
        this.frames = frames;
        this.frameDurationMs = Math.max(25L, frameDurationMs);
    }

    @Override
    public ResourceLocation getCape() {
        if (frames == null || frames.length == 0) {
            return super.getCape();
        }
        int idx = (int) ((System.currentTimeMillis() / frameDurationMs) % frames.length);
        return frames[idx];
    }
}
