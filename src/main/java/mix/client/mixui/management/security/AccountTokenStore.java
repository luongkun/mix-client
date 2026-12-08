package mix.client.mixui.management.security;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Only OS-protected credentials may be serialized into Account.json. */
public final class AccountTokenStore {
    private static final String PREFIX = "dpapi:v1:";
    private final Protector protector;
    private final Consumer<String> warning;
    private boolean warned;
    private final Map<String, String> cache = new LinkedHashMap<String, String>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> entry) {
            return size() > 64;
        }
    };

    public interface Protector {
        String protect(String token) throws Exception;
        String unprotect(String protectedToken) throws Exception;
    }

    public AccountTokenStore(Consumer<String> warning) {
        this(new PlatformCredentialProtector(), warning);
    }

    public AccountTokenStore(Protector protector, Consumer<String> warning) {
        this.protector = protector;
        this.warning = warning;
    }

    public synchronized String protect(String token) {
        if (token == null || token.isEmpty() || "0".equals(token)) return "";
        String existing = cache.get(token);
        if (existing != null) return existing;
        try {
            String value = protector.protect(token);
            if (value == null || value.isEmpty()) throw new IllegalStateException();
            String sealed = PREFIX + value;
            cache.put(token, sealed);
            return sealed;
        } catch (Exception exception) {
            warn();
            return "";
        }
    }

    public synchronized String unprotect(String value) {
        if (value == null || !value.startsWith(PREFIX)) return "";
        try {
            String token = protector.unprotect(value.substring(PREFIX.length()));
            if (token == null || token.isEmpty()) throw new IllegalStateException();
            cache.put(token, value);
            return token;
        } catch (Exception exception) {
            warn();
            return "";
        }
    }

    private void warn() {
        if (!warned) {
            warned = true;
            warning.accept("OS credential protection is unavailable. New in-game sign-ins will not be saved to disk.");
        }
    }

    public synchronized boolean hasWarning() {
        return warned;
    }
}
