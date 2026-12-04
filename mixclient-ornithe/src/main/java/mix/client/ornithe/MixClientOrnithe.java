package mix.client.ornithe;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric-side entrypoint for the Ornithe 1.8.9 build.
 *
 * <p>Phase 2.1 only wires the loader, the MCP-mapped mixin pipeline and the
 * shared layer; the MixUI managers are ported on top of this in Phase 2.3.</p>
 */
public final class MixClientOrnithe implements ClientModInitializer {

    public static final String MOD_ID = "mixclient";
    public static final Logger LOGGER = LoggerFactory.getLogger("MixClient");

    @Override
    public void onInitializeClient() {
        /* Touch the shared layer so a broken extraction fails here, not at first use. */
        String probe = mix.client.shared.ProfileNames.normalize("Default");
        LOGGER.info("[MixClient] Ornithe client entrypoint ready (shared profile layer: {})", probe);
    }
}
