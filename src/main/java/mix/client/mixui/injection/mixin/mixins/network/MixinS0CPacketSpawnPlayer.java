package mix.client.mixui.injection.mixin.mixins.network;

import java.util.Collections;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.entity.DataWatcher;
import net.minecraft.network.play.server.S0CPacketSpawnPlayer;

/**
 * Guards against malformed S0CPacketSpawnPlayer packets on 1.8.9 Practice/BedFight servers
 * where both watcher and field_148958_j are null, preventing 250+ synchronous NPE stack-trace
 * flushes on the Client render thread (frame stutter).
 */
@Mixin(S0CPacketSpawnPlayer.class)
public abstract class MixinS0CPacketSpawnPlayer {

    @Shadow
    private DataWatcher watcher;

    @Shadow
    private List<DataWatcher.WatchableObject> field_148958_j;

    @Inject(method = "func_148944_c", at = @At("HEAD"), cancellable = true)
    private void mixclient$guardNullWatcher(CallbackInfoReturnable<List<DataWatcher.WatchableObject>> cir) {
        if (this.field_148958_j == null && this.watcher == null) {
            cir.setReturnValue(Collections.<DataWatcher.WatchableObject>emptyList());
        }
    }
}
