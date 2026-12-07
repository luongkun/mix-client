package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S2APacketParticles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code Exploint}:
 * client-side safety guard against malicious server crash packets
 * (oversized particle floods and NaN / extreme explosion knockback).
 */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinNetHandlerPlayClient {

    @Inject(method = "handleParticles", at = @At("HEAD"), cancellable = true)
    private void mixclient$guardParticleFlood(S2APacketParticles packetIn, CallbackInfo ci) {
        if (!MixLite.get().isEnabled(MixLite.Module.ANTI_EXPLOIT) || packetIn == null) return;
        if (packetIn.getParticleCount() > MixLite.get().exploitMaxParticles() || packetIn.getParticleCount() < 0
                || !Double.isFinite(packetIn.getXCoordinate())
                || !Double.isFinite(packetIn.getYCoordinate())
                || !Double.isFinite(packetIn.getZCoordinate())) {
            ci.cancel();
        }
    }

    @Inject(method = "handleExplosion", at = @At("HEAD"), cancellable = true)
    private void mixclient$guardExplosionCrash(S27PacketExplosion packetIn, CallbackInfo ci) {
        if (!MixLite.get().isEnabled(MixLite.Module.ANTI_EXPLOIT) || packetIn == null) return;
        float vx = packetIn.m_40370179();
        float vy = packetIn.m_03717471();
        float vz = packetIn.m_62577504();
        if (!Float.isFinite(vx) || !Float.isFinite(vy) || !Float.isFinite(vz)
                || Math.abs(vx) > 500.0F || Math.abs(vy) > 500.0F || Math.abs(vz) > 500.0F) {
            ci.cancel();
        }
    }
}
